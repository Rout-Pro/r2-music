package com.lastwave.app.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sleep Sound Studio + Concert Live crowd (v2.6.4).
 *
 * Every layer is generated on-device with filtered noise - no audio files,
 * no network, works fully offline:
 *  - rain:  bright noise, gentle stereo patter
 *  - wind:  dark noise swelling slowly
 *  - ocean: dark noise with a slow wave swell
 *  - fire:  low rumble plus random crackle pops
 *  - crowd: band-passed noise with slow cheering swells (Concert Live)
 *
 * One streaming [AudioTrack] on its own thread mixes the layers under the
 * music (it never touches the music player's buffer chain). Gains glide, the
 * master fades in, and a sleep timer fades everything out in the last
 * 20 seconds before stopping.
 */
object AmbientStudio {

    data class State(
        val running: Boolean = false,
        val rain: Float = 0f,
        val wind: Float = 0f,
        val ocean: Float = 0f,
        val fire: Float = 0f,
        val crowd: Float = 0f,
        val timerMinutes: Int = 0,
        val endsAtElapsedMs: Long = 0L,
    ) {
        val anyLayer: Boolean get() = rain > 0.01f || wind > 0.01f || ocean > 0.01f ||
            fire > 0.01f || crowd > 0.01f
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile private var stopRequested = false
    @Volatile private var fadeOutStartedAtMs = 0L
    private var thread: Thread? = null
    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = _state.value.copy(
            rain = prefs.getFloat("rain", 0.5f),
            wind = prefs.getFloat("wind", 0f),
            ocean = prefs.getFloat("ocean", 0.3f),
            fire = prefs.getFloat("fire", 0f),
        )
    }

    /** layer: "rain" | "wind" | "ocean" | "fire" | "crowd", value 0..1. */
    fun setLayer(layer: String, value: Float) {
        val v = value.coerceIn(0f, 1f)
        _state.value = when (layer) {
            "rain" -> _state.value.copy(rain = v)
            "wind" -> _state.value.copy(wind = v)
            "ocean" -> _state.value.copy(ocean = v)
            "fire" -> _state.value.copy(fire = v)
            "crowd" -> _state.value.copy(crowd = v)
            else -> _state.value
        }
        if (layer != "crowd") {
            appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                ?.edit()?.putFloat(layer, v)?.apply()
        }
        // Turning the last layer to zero while running stops cleanly.
        if (_state.value.running && !_state.value.anyLayer) stop()
    }

    fun setTimerMinutes(minutes: Int) {
        val m = minutes.coerceIn(0, 240)
        _state.value = _state.value.copy(
            timerMinutes = m,
            endsAtElapsedMs = if (m > 0 && _state.value.running) {
                SystemClock.elapsedRealtime() + m * 60_000L
            } else {
                0L
            },
        )
    }

    @Synchronized
    fun start() {
        if (_state.value.running) return
        if (!_state.value.anyLayer) {
            _state.value = _state.value.copy(rain = 0.5f, ocean = 0.3f)
        }
        stopRequested = false
        fadeOutStartedAtMs = 0L
        val minutes = _state.value.timerMinutes
        _state.value = _state.value.copy(
            running = true,
            endsAtElapsedMs = if (minutes > 0) {
                SystemClock.elapsedRealtime() + minutes * 60_000L
            } else {
                0L
            },
        )
        thread = Thread({ runLoop() }, "r2-ambient-studio").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
            start()
        }
    }

    /** Fades out over ~1.2 s, then the thread releases the track. */
    fun stop() {
        if (!_state.value.running) return
        if (fadeOutStartedAtMs == 0L) fadeOutStartedAtMs = SystemClock.elapsedRealtime()
        stopRequested = true
    }

    private fun runLoop() {
        val sampleRate = 44_100
        val minBuffer = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT,
        ).coerceAtLeast(16_384)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuffer * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull()
        if (track == null || track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track?.release() }
            _state.value = _state.value.copy(running = false, endsAtElapsedMs = 0L)
            return
        }

        val random = Random(System.nanoTime())
        val frames = 1024
        val buffer = FloatArray(frames * 2)
        // One-pole low-pass states per layer/ear.
        var rainLpL = 0f; var rainLpR = 0f
        var windLpL = 0f; var windLpR = 0f
        var oceanLpL = 0f; var oceanLpR = 0f
        var crowdLpFast = 0f; var crowdLpSlow = 0f
        var fireLp = 0f; var crackle = 0f
        // Smoothed gains so slider moves never click.
        var gRain = 0f; var gWind = 0f; var gOcean = 0f; var gFire = 0f; var gCrowd = 0f
        var phase = 0.0
        val startedAt = SystemClock.elapsedRealtime()

        runCatching { track.play() }
        try {
            while (true) {
                val now = SystemClock.elapsedRealtime()
                val s = _state.value
                // Sleep timer: fade the last 20 s, then stop.
                if (s.endsAtElapsedMs > 0L && now >= s.endsAtElapsedMs - 20_000L &&
                    fadeOutStartedAtMs == 0L
                ) {
                    fadeOutStartedAtMs = now
                    stopRequested = true
                }
                val fadeIn = ((now - startedAt) / 1500f).coerceIn(0f, 1f)
                val fadeOut = if (fadeOutStartedAtMs > 0L) {
                    val total = if (s.endsAtElapsedMs > 0L) 20_000f else 1_200f
                    (1f - (now - fadeOutStartedAtMs) / total).coerceIn(0f, 1f)
                } else {
                    1f
                }
                if (stopRequested && fadeOut <= 0f) break
                val master = fadeIn * fadeOut * 0.55f

                val glide = 0.02f
                gRain += (s.rain - gRain) * glide
                gWind += (s.wind - gWind) * glide
                gOcean += (s.ocean - gOcean) * glide
                gFire += (s.fire - gFire) * glide
                gCrowd += (s.crowd - gCrowd) * glide

                for (i in 0 until frames) {
                    phase += 1.0 / sampleRate
                    val t = phase
                    var l = 0f
                    var r = 0f

                    if (gRain > 0.001f) {
                        val nL = random.nextFloat() * 2f - 1f
                        val nR = random.nextFloat() * 2f - 1f
                        rainLpL += 0.32f * (nL - rainLpL)
                        rainLpR += 0.32f * (nR - rainLpR)
                        // Bright part = rain hiss; low part = soft body.
                        l += (nL * 0.45f + rainLpL * 0.55f) * gRain * 0.30f
                        r += (nR * 0.45f + rainLpR * 0.55f) * gRain * 0.30f
                    }
                    if (gWind > 0.001f) {
                        val swell = 0.45f + 0.55f *
                            (0.5f + 0.5f * sin(2 * PI * 0.07 * t + 1.3 * sin(2 * PI * 0.013 * t)).toFloat())
                        windLpL += 0.012f * ((random.nextFloat() * 2f - 1f) - windLpL)
                        windLpR += 0.012f * ((random.nextFloat() * 2f - 1f) - windLpR)
                        l += windLpL * swell * gWind * 1.15f
                        r += windLpR * swell * gWind * 1.15f
                    }
                    if (gOcean > 0.001f) {
                        val swell = 0.25f + 0.75f *
                            (0.5f + 0.5f * sin(2 * PI * 0.09 * t)).toFloat()
                                .let { it * it }
                        oceanLpL += 0.045f * ((random.nextFloat() * 2f - 1f) - oceanLpL)
                        oceanLpR += 0.045f * ((random.nextFloat() * 2f - 1f) - oceanLpR)
                        l += oceanLpL * swell * gOcean * 0.85f
                        r += oceanLpR * swell * gOcean * 0.85f
                    }
                    if (gFire > 0.001f) {
                        fireLp += 0.008f * ((random.nextFloat() * 2f - 1f) - fireLp)
                        if (random.nextFloat() < 0.00035f) {
                            crackle = (random.nextFloat() * 0.9f + 0.3f) *
                                if (random.nextBoolean()) 1f else -1f
                        }
                        crackle *= 0.92f
                        val v = (fireLp * 0.8f + crackle * 0.5f) * gFire
                        l += v * 0.5f
                        r += v * 0.46f
                    }
                    if (gCrowd > 0.001f) {
                        val n = random.nextFloat() * 2f - 1f
                        crowdLpFast += 0.18f * (n - crowdLpFast)
                        crowdLpSlow += 0.015f * (n - crowdLpSlow)
                        val cheer = 0.55f + 0.45f *
                            sin(2 * PI * 0.05 * t + 2.0 * sin(2 * PI * 0.011 * t)).toFloat()
                        val v = (crowdLpFast - crowdLpSlow) * cheer * gCrowd * 0.55f
                        l += v
                        r += v * 0.92f
                    }

                    buffer[i * 2] = (l * master).coerceIn(-0.95f, 0.95f)
                    buffer[i * 2 + 1] = (r * master).coerceIn(-0.95f, 0.95f)
                }
                val written = runCatching {
                    track.write(buffer, 0, buffer.size, AudioTrack.WRITE_BLOCKING)
                }.getOrDefault(-1)
                if (written < 0) break
            }
        } finally {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.release() }
            _state.value = _state.value.copy(running = false, endsAtElapsedMs = 0L)
            stopRequested = false
            fadeOutStartedAtMs = 0L
        }
    }

    private const val PREFS = "r2_ambient_studio"
}
