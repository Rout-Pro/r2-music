package com.lastwave.app.ui.r2extra

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Nightlife
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastwave.app.playback.AmbientStudio
import com.lastwave.app.ui.common.GlassTabItem
import com.lastwave.app.ui.common.GlassTabSwitch
import kotlin.math.roundToInt

/**
 * Pro pack cards (v2.6.4): Smart Crossfade Pro, Offline AI Playlist,
 * Sleep Sound Studio and the Concert Live stadium toggle. AI DJ Pro,
 * 3D Spatial Pro, Glass Theme Studio, Headphone Tuning and Wrapped Film
 * extend their existing cards in PremiumCards.kt - no duplicate screens.
 * Every control writes a real engine setting; limits are labelled in-card.
 */

@Composable
internal fun ProSliderRow(
    label: String,
    value: Float,
    valueText: String,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onChangeFinished: (() -> Unit)? = null,
    onChange: (Float) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.size(width = 92.dp, height = 20.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onChangeFinished,
            valueRange = valueRange,
            modifier = Modifier.weight(1f),
        )
        Text(
            valueText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(width = 44.dp, height = 20.dp),
        )
    }
}

@Composable
internal fun SmartCrossfadeProCard(viewModel: R2ExtrasViewModel) {
    val autoMix by viewModel.autoMixSettings.collectAsStateWithLifecycle()
    val settings by viewModel.premiumSettings.collectAsStateWithLifecycle()
    val beatMatch = autoMix.autoMixEnabled
    val smooth = settings?.crossfadeEnabled == true
    var seconds by remember(beatMatch, smooth) {
        mutableFloatStateOf(
            if (beatMatch) autoMix.targetDurationSeconds.toFloat()
            else (settings?.crossfadeSeconds ?: 5).toFloat(),
        )
    }
    ExtrasCard(
        icon = Icons.Rounded.SwapHoriz,
        title = "Crossfade Beat Match Pro",
        subtitle = "Beat mila ke gaana badle - DJ-style blends between songs",
    ) {
        GlassTabSwitch(
            items = listOf(GlassTabItem("Off"), GlassTabItem("Beat-match"), GlassTabItem("Smooth")),
            selectedIndex = when {
                beatMatch -> 1
                smooth -> 2
                else -> 0
            },
            onSelect = { index ->
                when (index) {
                    0 -> viewModel.setSmartCrossfadeOff()
                    1 -> viewModel.setSmartCrossfadePro(beatMatch = true, seconds = seconds.roundToInt().coerceIn(12, 30))
                    else -> viewModel.setSmartCrossfadePro(beatMatch = false, seconds = seconds.roundToInt().coerceIn(1, 12))
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (beatMatch || smooth) {
            Spacer(Modifier.height(8.dp))
            // Local state while dragging; the engine setting (DataStore)
            // is written once on release instead of on every slider tick,
            // which used to stutter the whole card during a drag.
            ProSliderRow(
                label = "Blend length",
                value = seconds,
                valueText = "${seconds.roundToInt()}s",
                valueRange = if (beatMatch) 12f..30f else 1f..12f,
                onChangeFinished = {
                    viewModel.setSmartCrossfadePro(beatMatch, seconds.roundToInt())
                },
            ) { value ->
                seconds = value
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                beatMatch -> "Beat-match on: the AutoMix engine analyses each song's tempo " +
                    "and key and blends on the beat with filter sweeps. Long blends need " +
                    "the next song buffered, so the first transition after opening the app " +
                    "can be shorter."
                smooth -> "Smooth on: classic crossfade over ${seconds.roundToInt()} seconds."
                else -> "Off: songs cut straight to the next track. Beat-match is the DJ " +
                    "mode; Smooth is a simple fade."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun OfflineAiPlaylistCard(viewModel: R2ExtrasViewModel) {
    val state by viewModel.offlinePlaylist.collectAsStateWithLifecycle()
    ExtrasCard(
        icon = Icons.Rounded.CloudDownload,
        title = "Offline AI Playlist",
        subtitle = "Bina net, aapke taste se - downloads + device songs ranked",
    ) {
        Button(
            onClick = { viewModel.buildOfflineAiPlaylist(playNow = true) },
            enabled = state !is R2ExtrasViewModel.OfflinePlaylistState.Working,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (state is R2ExtrasViewModel.OfflinePlaylistState.Working) {
                    "Building from your taste..."
                } else {
                    "Build + play offline playlist"
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            when (val s = state) {
                is R2ExtrasViewModel.OfflinePlaylistState.Done ->
                    "${s.trackCount} offline songs queued by taste" +
                        if (s.saved) " and saved as \"Offline AI Playlist\" in Playlists." else "."
                is R2ExtrasViewModel.OfflinePlaylistState.Failed -> s.message
                else -> "Uses only files already on the phone (downloads and device songs " +
                    "in your playlists), ranked by how much you actually play them. " +
                    "Zero data, works in aeroplane mode."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SleepSoundStudioCard(viewModel: R2ExtrasViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { AmbientStudio.init(context) }
    val ambient by AmbientStudio.state.collectAsStateWithLifecycle()
    var timer by remember { mutableIntStateOf(ambient.timerMinutes) }
    ExtrasCard(
        icon = Icons.Rounded.Bedtime,
        title = "Sleep Sound Studio",
        subtitle = "Baarish, hawa, samundar, aag - apna mix banao, bina net",
    ) {
        ProSliderRow("Rain (baarish)", ambient.rain, "${(ambient.rain * 100).roundToInt()}%") {
            AmbientStudio.setLayer("rain", it)
        }
        ProSliderRow("Wind (hawa)", ambient.wind, "${(ambient.wind * 100).roundToInt()}%") {
            AmbientStudio.setLayer("wind", it)
        }
        ProSliderRow("Ocean (samundar)", ambient.ocean, "${(ambient.ocean * 100).roundToInt()}%") {
            AmbientStudio.setLayer("ocean", it)
        }
        ProSliderRow("Fire (aag)", ambient.fire, "${(ambient.fire * 100).roundToInt()}%") {
            AmbientStudio.setLayer("fire", it)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Sleep timer (music + sounds dono band)",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(6.dp))
        val timers = listOf(0, 15, 30, 60)
        GlassTabSwitch(
            items = timers.map { GlassTabItem(if (it == 0) "Off" else "$it min") },
            selectedIndex = timers.indexOf(timer).coerceAtLeast(0),
            onSelect = { index ->
                timer = timers[index]
                AmbientStudio.setTimerMinutes(timer)
                if (ambient.running) viewModel.musicPlayer.setSleepTimerMinutes(timer)
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        if (ambient.running) {
            OutlinedButton(
                onClick = { AmbientStudio.stop() },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Stop sounds") }
        } else {
            Button(
                onClick = {
                    AmbientStudio.setTimerMinutes(timer)
                    AmbientStudio.start()
                    if (timer > 0) viewModel.musicPlayer.setSleepTimerMinutes(timer)
                    Toast.makeText(context, "Sleep sounds on", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Start sleep sounds") }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Sounds are generated live on the phone (no files, no data) and mix " +
                "under your music, or play alone. With a timer they fade out gently " +
                "in the last 20 seconds.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun ConcertLiveCard(viewModel: R2ExtrasViewModel, onOpenStage: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { AmbientStudio.init(context) }
    val ambient by AmbientStudio.state.collectAsStateWithLifecycle()
    val stadiumOn = ambient.crowd > 0.01f
    ExtrasCard(
        icon = Icons.Rounded.Nightlife,
        title = "Concert Live - stadium sound",
        subtitle = "Stadium goonj + crowd, full-screen colour stage ke saath",
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Stadium sound + crowd", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (stadiumOn) "On - hall reverb, wide stage, crowd under the song"
                    else "Off - normal sound",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = stadiumOn,
                onCheckedChange = { viewModel.setConcertLive(it) },
            )
        }
        if (stadiumOn) {
            ProSliderRow("Crowd", ambient.crowd, "${(ambient.crowd * 100).roundToInt()}%") {
                AmbientStudio.setLayer("crowd", it)
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onOpenStage,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Open Concert stage") }
        Spacer(Modifier.height(6.dp))
        Text(
            "Crowd is generated live on the phone and sits under the music; " +
                "the stadium echo uses the Mixer's hall reverb. Best with earbuds.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Current output device label for Headphone Tuning (real AudioManager read). */
internal fun currentOutputLabel(context: Context): String {
    val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ?: return "Phone speaker"
    val devices = runCatching { manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
        .getOrDefault(emptyArray())
    val types = devices.map { it.type }.toSet()
    return when {
        AudioDeviceInfo.TYPE_USB_HEADSET in types ||
            AudioDeviceInfo.TYPE_USB_DEVICE in types -> "USB DAC / headset connected"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP in types ||
            AudioDeviceInfo.TYPE_BLE_HEADSET in types -> "Bluetooth earbuds connected"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES in types ||
            AudioDeviceInfo.TYPE_WIRED_HEADSET in types -> "Wired earphones connected"
        else -> "Phone speaker"
    }
}

@Composable
internal fun TintSwatchRow(selectedHue: Float, onPick: (Float) -> Unit) {
    val hues = listOf(210f, 265f, 320f, 0f, 25f, 45f, 130f, 175f)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        hues.forEach { hue ->
            val color = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.72f, 0.85f)))
            val selected = kotlin.math.abs(hue - selectedHue) < 1f
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        shape = CircleShape,
                    )
                    .clickable { onPick(hue) },
            )
        }
    }
}
