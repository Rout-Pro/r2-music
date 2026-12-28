package com.lastwave.app.ui.r2extra

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lastwave.app.data.local.SettingsPreferences
import com.lastwave.app.data.lossless.LosslessMusicApi
import com.lastwave.app.data.music.InnerTubeMusicApi
import com.lastwave.app.data.music.YouTubeMusicTrack
import com.lastwave.app.data.playlist.PlaylistRepository
import com.lastwave.app.data.playlist.SavedPlaylist
import com.lastwave.app.data.r2extra.R2ExtrasStore
import com.lastwave.app.data.r2extra.SmartAlarm
import com.lastwave.app.playback.MusicPlayer
import com.lastwave.app.playback.toPlayableTrack
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class R2ExtrasViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val musicPlayer: MusicPlayer,
    private val settingsPreferences: SettingsPreferences,
    private val playlistRepository: PlaylistRepository,
    private val innerTube: InnerTubeMusicApi,
    private val listeningHistoryDao: com.lastwave.app.data.local.db.ListeningHistoryDao,
    private val themePreferences: com.lastwave.app.data.local.ThemePreferences,
    private val autoMixPreferences: com.lastwave.app.playback.automix.api.AutoMixPreferences,
    private val downloadedTrackDao: com.lastwave.app.data.local.db.DownloadedTrackDao,
) : ViewModel() {

    val dataSaverMode: StateFlow<Boolean> = settingsPreferences.settings
        .map { it.dataSaverMode }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setDataSaverMode(enabled: Boolean) {
        viewModelScope.launch { settingsPreferences.setDataSaverMode(enabled) }
    }

    val volumeGestureEnabled: StateFlow<Boolean> = settingsPreferences.settings
        .map { it.volumeGestureEnabled }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setVolumeGestureEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsPreferences.setVolumeGestureEnabled(enabled) }
    }

    // ---- Smart playlist (most played, from real listening history) ----

    sealed interface SmartPlaylistState {
        data object Idle : SmartPlaylistState
        data class Working(val done: Int, val total: Int) : SmartPlaylistState
        data class Done(val trackCount: Int) : SmartPlaylistState
        data class Failed(val message: String) : SmartPlaylistState
    }

    private val _smartPlaylist = MutableStateFlow<SmartPlaylistState>(SmartPlaylistState.Idle)
    val smartPlaylist: StateFlow<SmartPlaylistState> = _smartPlaylist.asStateFlow()

    fun generateSmartPlaylist() {
        if (_smartPlaylist.value is SmartPlaylistState.Working) return
        viewModelScope.launch {
            val summaries = runCatching { listeningHistoryDao.getTrackSummaries() }
                .getOrDefault(emptyList())
                .sortedWith(compareByDescending<com.lastwave.app.data.local.db.ListeningTrackSummary> { it.playCount }
                    .thenByDescending { it.lastPlayedAtMillis })
                .take(30)
            if (summaries.isEmpty()) {
                _smartPlaylist.value = SmartPlaylistState.Failed(
                    "No listening history yet - play some songs first, then generate.",
                )
                return@launch
            }
            _smartPlaylist.value = SmartPlaylistState.Working(0, summaries.size)
            val tracks = mutableListOf<com.lastwave.app.data.generate.GeneratedTrack>()
            summaries.forEachIndexed { index, summary ->
                val match = runCatching {
                    innerTube.searchSongs("${summary.title} ${summary.artist}", limit = 1).firstOrNull()
                }.getOrNull()
                if (match != null) {
                    tracks += com.lastwave.app.data.generate.GeneratedTrack(
                        name = match.title,
                        artist = match.artist,
                        artworkUrl = match.artworkUrl,
                        url = "https://music.youtube.com/watch?v=${match.videoId}",
                        album = match.album,
                        durationMs = match.durationSeconds?.times(1000L),
                        isExplicit = match.isExplicit,
                    )
                }
                _smartPlaylist.value = SmartPlaylistState.Working(index + 1, summaries.size)
            }
            if (tracks.isEmpty()) {
                _smartPlaylist.value = SmartPlaylistState.Failed(
                    "Could not match your most-played songs online. Check the connection and retry.",
                )
                return@launch
            }
            // Refresh semantics: replace the previous smart playlist instead
            // of stacking "Smart Playlist 2, 3..." copies.
            runCatching {
                playlistRepository.findByTitle(SMART_PLAYLIST_TITLE)?.let {
                    playlistRepository.delete(it.id)
                }
            }
            playlistRepository.save(
                title = SMART_PLAYLIST_TITLE,
                subtitle = "Your most played songs, auto-generated",
                mode = "custom",
                tracks = tracks,
            )
            _smartPlaylist.value = SmartPlaylistState.Done(tracks.size)
        }
    }

    // ---- Listening history calendar ----

    data class CalendarDay(val date: java.time.LocalDate, val songs: List<String>)

    private val _calendarDays = MutableStateFlow<List<CalendarDay>>(emptyList())
    val calendarDays: StateFlow<List<CalendarDay>> = _calendarDays.asStateFlow()
    private val _calendarLoaded = MutableStateFlow(false)
    val calendarLoaded: StateFlow<Boolean> = _calendarLoaded.asStateFlow()

    fun loadCalendar() {
        viewModelScope.launch {
            val rows = runCatching { listeningHistoryDao.getAll() }.getOrDefault(emptyList())
            val zone = java.time.ZoneId.systemDefault()
            _calendarDays.value = rows
                .groupBy {
                    java.time.Instant.ofEpochMilli(it.listenedAtMillis).atZone(zone).toLocalDate()
                }
                .map { (date, listens) ->
                    CalendarDay(date, listens.map { "${it.title} - ${it.artist}" })
                }
                .sortedByDescending { it.date }
            _calendarLoaded.value = true
        }
    }

    private companion object {
        const val SMART_PLAYLIST_TITLE = "Smart Playlist - Most Played"
        const val OFFLINE_PLAYLIST_TITLE = "Offline AI Playlist"
    }

    val playlists: StateFlow<List<SavedPlaylist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _recentlyDeleted = MutableStateFlow<List<SavedPlaylist>>(emptyList())
    val recentlyDeleted: StateFlow<List<SavedPlaylist>> = _recentlyDeleted.asStateFlow()

    fun loadRecentlyDeleted() {
        viewModelScope.launch {
            _recentlyDeleted.value = runCatching {
                playlistRepository.recentlyDeleted()
            }.getOrDefault(emptyList())
        }
    }

    fun restoreDeleted(id: Long) {
        viewModelScope.launch {
            runCatching { playlistRepository.restoreDeleted(id) }
            loadRecentlyDeleted()
        }
    }

    fun permanentlyDelete(id: Long) {
        viewModelScope.launch {
            runCatching { playlistRepository.permanentlyDelete(id) }
            loadRecentlyDeleted()
        }
    }

    /** Lyrics translation target: "hi", "en", or "" (app language). */
    val translationLanguage: StateFlow<String> = settingsPreferences.settings
        .map { it.translationLanguage }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    fun setLyricsLanguage(code: String) {
        viewModelScope.launch { settingsPreferences.setTranslationLanguage(code) }
    }

    /**
     * 320 kbps maps to the real 320k download tier. There is no exact
     * 128 kbps source tier in the download backends, so 128 uses the
     * data-saver tier (96 kbps HE-AAC) - labelled honestly in the UI.
     */
    fun setDownloadKbps(kbps: Int) {
        R2ExtrasStore.saveDownloadKbps(context, kbps)
        viewModelScope.launch {
            settingsPreferences.setDownloadQuality(
                if (kbps >= 320) LosslessMusicApi.QUALITY_MP3_320
                else LosslessMusicApi.QUALITY_DATA_SAVER,
            )
        }
    }

    // ---- Smart alarm song search ----

    private val _alarmSearchResults = MutableStateFlow<List<YouTubeMusicTrack>>(emptyList())
    val alarmSearchResults: StateFlow<List<YouTubeMusicTrack>> = _alarmSearchResults.asStateFlow()
    private val _alarmSearching = MutableStateFlow(false)
    val alarmSearching: StateFlow<Boolean> = _alarmSearching.asStateFlow()

    fun searchAlarmSong(query: String) {
        val q = query.trim()
        if (q.isEmpty()) {
            _alarmSearchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _alarmSearching.value = true
            _alarmSearchResults.value = runCatching {
                innerTube.searchSongs(q, limit = 6)
            }.getOrDefault(emptyList())
            _alarmSearching.value = false
        }
    }

    fun clearAlarmSearch() {
        _alarmSearchResults.value = emptyList()
    }

    // ---- Premium (v2.6.2) ----

    /** Whole misc settings for the premium cards (one collector, lazy). */
    val premiumSettings: StateFlow<com.lastwave.app.data.local.MiscSettings?> =
        settingsPreferences.settings
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Hi-Res audio mode: prefer the lossless/Hi-Res source and pin Wi-Fi
     * streaming to the best tier (24-bit/192 kHz where the source has it).
     * Honest: if no Hi-Res match exists the song falls back to the normal
     * stream; nothing is upscaled or relabelled.
     */
    fun setHiResMode(enabled: Boolean) {
        viewModelScope.launch {
            settingsPreferences.setPreferLosslessStreaming(enabled)
            if (enabled) settingsPreferences.setWifiStreamingQuality(27)
        }
    }

    fun setSmartEqAuto(enabled: Boolean) {
        viewModelScope.launch { settingsPreferences.setSmartEqAutoEnabled(enabled) }
    }

    fun setHeadTrackingSpatial(enabled: Boolean) {
        viewModelScope.launch { settingsPreferences.setHeadTrackingSpatialEnabled(enabled) }
    }

    fun setMusicVideoMode(enabled: Boolean) {
        viewModelScope.launch { settingsPreferences.setMusicVideoEnabled(enabled) }
    }

    /**
     * Lossless download tier: asks the download source for its best
     * (24-bit/192 kHz) file. Honest: a song whose source only has a lossy
     * file downloads that file as-is; it is never relabelled lossless.
     */
    fun setBestDownloadQuality() {
        viewModelScope.launch { settingsPreferences.setDownloadQuality(27) }
    }

    /** Premium glass theme accent (Crystal/Gold/Obsidian) over the
     *  White/Dark/Auto base, which stays exactly as the user picked it. */
    private val _glassTheme = MutableStateFlow(
        context.getSharedPreferences("r2_premium", Context.MODE_PRIVATE)
            .getString("glass_theme", "default") ?: "default",
    )
    val glassTheme: StateFlow<String> = _glassTheme.asStateFlow()

    fun setGlassTheme(style: String) {
        _glassTheme.value = style
        context.getSharedPreferences("r2_premium", Context.MODE_PRIVATE)
            .edit().putString("glass_theme", style).apply()
        viewModelScope.launch {
            when (style) {
                "crystal" -> themePreferences.setManualAccent("#0284C7", "#7DD3FC")
                "gold" -> themePreferences.setManualAccent("#B45309", "#F5C542")
                "obsidian" -> themePreferences.setManualAccent("#374151", "#D1D5DB")
                else -> themePreferences.setMode(com.lastwave.app.data.local.AccentMode.DYNAMIC)
            }
        }
    }

    sealed interface DjMixState {
        data object Idle : DjMixState
        data class Working(val mood: String) : DjMixState
        data class Done(val mood: String, val trackCount: Int) : DjMixState
        data class Failed(val message: String) : DjMixState
    }

    private val _djMix = MutableStateFlow<DjMixState>(DjMixState.Idle)
    val djMix: StateFlow<DjMixState> = _djMix.asStateFlow()

    /**
     * AI DJ mood mix: builds a queue for the picked mood from live search
     * results blended with the user's most-played artists, shuffled, with
     * radio continuation so it keeps flowing. No fake tracks: if search
     * returns nothing, it says so.
     */
    /**
     * AI DJ Pro (v2.6.4): [arc] shapes the queue energy - "build" warms up
     * soft then peaks, "steady" keeps one level, "winddown" starts big and
     * settles. [mixTransitions] turns on the beat-matched AutoMix engine so
     * songs blend instead of cutting. Honest limit: energy is judged from
     * search wording + your taste, not from analysing each song's audio.
     */
    fun startDjMoodMix(
        mood: String,
        query: String,
        arc: String = "steady",
        mixTransitions: Boolean = false,
    ) {
        if (_djMix.value is DjMixState.Working) return
        _djMix.value = DjMixState.Working(mood)
        viewModelScope.launch {
            if (mixTransitions) {
                runCatching {
                    autoMixPreferences.setAutoMixEnabled(true)
                    autoMixPreferences.setDurationMode(
                        com.lastwave.app.playback.automix.api.TransitionDurationMode.AUTO,
                    )
                    autoMixPreferences.setSpectralFilterSweepsEnabled(true)
                    settingsPreferences.setCrossfadeEnabled(false)
                }
            }
            val arcQueries = when (arc) {
                "build" -> listOf("soft $query", query, "high energy $query")
                "winddown" -> listOf("high energy $query", query, "soft $query")
                else -> listOf(query)
            }
            val searched = arcQueries.flatMap { arcQuery ->
                runCatching { innerTube.searchSongs(arcQuery, limit = 12) }
                    .getOrDefault(emptyList())
            }
            val topArtists = runCatching { listeningHistoryDao.getTrackSummaries() }
                .getOrDefault(emptyList())
                .groupBy { it.artist }
                .entries.sortedByDescending { entry -> entry.value.sumOf { it.playCount } }
                .take(2).map { it.key }
            val personal = topArtists.flatMap { artist ->
                runCatching { innerTube.searchSongs("$artist $query", limit = 6) }
                    .getOrDefault(emptyList())
            }
            val blended = (searched + personal).distinctBy { it.videoId }
            val queue = (if (arc == "steady") {
                blended.shuffled()
            } else {
                // Keep the energy arc: shuffle only inside each third so the
                // warm-up / peak / settle shape survives.
                val third = (blended.size / 3).coerceAtLeast(1)
                blended.chunked(third).flatMap { it.shuffled() }
            }).map { it.toPlayableTrack() }
            if (queue.isEmpty()) {
                _djMix.value = DjMixState.Failed(
                    "No songs found for $mood right now. Check the connection and retry.",
                )
                return@launch
            }
            musicPlayer.playQueue(
                queue,
                sourceLabel = "AI DJ - $mood",
                enableRadioContinuation = true,
            )
            _djMix.value = DjMixState.Done(mood, queue.size)
        }
    }

    // ---- Pro pack (v2.6.4) ----

    /** Glass Theme Studio custom tint: any hue, White/Dark/Auto base untouched. */
    fun setGlassTint(hueDegrees: Float) {
        val hue = ((hueDegrees % 360f) + 360f) % 360f
        fun hex(lightness: Float): String {
            val c = android.graphics.Color.HSVToColor(
                floatArrayOf(hue, 0.72f, lightness),
            )
            return String.format("#%06X", c and 0xFFFFFF)
        }
        _glassTheme.value = "custom"
        context.getSharedPreferences("r2_premium", Context.MODE_PRIVATE)
            .edit().putString("glass_theme", "custom")
            .putFloat("glass_tint_hue", hue).apply()
        viewModelScope.launch { themePreferences.setManualAccent(hex(0.62f), hex(0.92f)) }
    }

    fun glassTintHue(): Float =
        context.getSharedPreferences("r2_premium", Context.MODE_PRIVATE)
            .getFloat("glass_tint_hue", 210f)

    /** Smart Crossfade Pro state (beat-match AutoMix engine). */
    val autoMixSettings: StateFlow<com.lastwave.app.playback.automix.api.AutoMixSettings> =
        autoMixPreferences.settings.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            com.lastwave.app.playback.automix.api.AutoMixSettings(),
        )

    /**
     * Smart Crossfade Pro. Beat-match mode = the AutoMix engine (analyses
     * tempo/key of the actual audio and blends on the beat). Smooth mode =
     * classic crossfade for songs where a long blend sounds better. The two
     * engines never run together (same rule as Settings -> Audio).
     */
    fun setSmartCrossfadePro(beatMatch: Boolean, seconds: Int) {
        viewModelScope.launch {
            if (beatMatch) {
                autoMixPreferences.setAutoMixEnabled(true)
                autoMixPreferences.setDurationMode(
                    com.lastwave.app.playback.automix.api.TransitionDurationMode.AUTO,
                )
                autoMixPreferences.setTargetDurationSeconds(seconds.coerceIn(12, 30))
                autoMixPreferences.setSpectralFilterSweepsEnabled(true)
                settingsPreferences.setCrossfadeEnabled(false)
            } else {
                autoMixPreferences.setAutoMixEnabled(false)
                settingsPreferences.setCrossfadeEnabled(true)
                settingsPreferences.setCrossfadeSeconds(seconds.coerceIn(1, 12))
            }
        }
    }

    fun setSmartCrossfadeOff() {
        viewModelScope.launch {
            autoMixPreferences.setAutoMixEnabled(false)
            settingsPreferences.setCrossfadeEnabled(false)
        }
    }

    /** 3D Spatial Pro: mode + orbit speed/depth + room, on the existing engine. */
    fun setSpatialPro(
        mode: com.lastwave.app.playback.R2SpatialMode,
        speed: Float? = null,
        intensity: Float? = null,
        effect: com.lastwave.app.playback.R2MotionEffect? = null,
    ) {
        com.lastwave.app.playback.R2FxSettings.init(context)
        com.lastwave.app.playback.R2FxSettings.update { fx ->
            fx.copy(
                spatialMode = mode,
                speed = speed ?: fx.speed,
                intensity = intensity ?: fx.intensity,
                motionEffect = effect ?: fx.motionEffect,
                preset = "Custom",
            )
        }
        viewModelScope.launch {
            settingsPreferences.setSpatialisation(
                mode != com.lastwave.app.playback.R2SpatialMode.OFF,
            )
        }
    }

    /**
     * Headphone tuning profiles: clarity preset for the output type plus a
     * gentle bass/treble/width recipe in the Mixer. "auto" re-enables Smart
     * EQ auto so the profile follows the connected device.
     */
    fun setHeadphoneProfile(profile: String) {
        com.lastwave.app.playback.R2FxSettings.init(context)
        viewModelScope.launch {
            when (profile) {
                "speaker" -> {
                    settingsPreferences.setSmartEqAutoEnabled(false)
                    settingsPreferences.setClarityPreset(1)
                    com.lastwave.app.playback.R2FxSettings.update {
                        it.copy(bass = 0.35f, treble = 0.1f, width = 0.55f, preset = "Custom")
                    }
                }
                "earbuds" -> {
                    settingsPreferences.setSmartEqAutoEnabled(false)
                    settingsPreferences.setClarityPreset(2)
                    com.lastwave.app.playback.R2FxSettings.update {
                        it.copy(bass = 0.45f, treble = 0.25f, width = 0.7f, preset = "Custom")
                    }
                }
                "wired" -> {
                    settingsPreferences.setSmartEqAutoEnabled(false)
                    settingsPreferences.setClarityPreset(2)
                    com.lastwave.app.playback.R2FxSettings.update {
                        it.copy(bass = 0.15f, treble = 0.15f, width = 0.6f, preset = "Custom")
                    }
                }
                "dac" -> {
                    settingsPreferences.setSmartEqAutoEnabled(false)
                    settingsPreferences.setClarityPreset(3)
                    com.lastwave.app.playback.R2FxSettings.update {
                        it.copy(bass = 0f, treble = 0f, width = 0.5f, preset = "Custom")
                    }
                }
                else -> settingsPreferences.setSmartEqAutoEnabled(true)
            }
        }
    }

    /** Concert Live stadium sound: hall reverb recipe + generated crowd layer. */
    fun setConcertLive(enabled: Boolean) {
        com.lastwave.app.playback.R2FxSettings.init(context)
        com.lastwave.app.playback.AmbientStudio.init(context)
        if (enabled) {
            com.lastwave.app.playback.R2FxSettings.update {
                it.copy(
                    reverb = 0.85f, echo = 0.25f, width = 0.95f,
                    bass = 0.3f, treble = 0.1f,
                    reverbType = com.lastwave.app.playback.R2ReverbType.HALL,
                    reverbSize = 0.9f, reverbPredelayMs = 45f,
                    preset = "Concert",
                )
            }
            com.lastwave.app.playback.AmbientStudio.setLayer("crowd", 0.55f)
            com.lastwave.app.playback.AmbientStudio.start()
        } else {
            com.lastwave.app.playback.AmbientStudio.setLayer("crowd", 0f)
            com.lastwave.app.playback.R2FxSettings.update {
                it.copy(reverb = 0f, echo = 0f, width = 0.5f, preset = "Flat")
            }
        }
    }

    sealed interface OfflinePlaylistState {
        data object Idle : OfflinePlaylistState
        data object Working : OfflinePlaylistState
        data class Done(val trackCount: Int, val saved: Boolean) : OfflinePlaylistState
        data class Failed(val message: String) : OfflinePlaylistState
    }

    private val _offlinePlaylist =
        MutableStateFlow<OfflinePlaylistState>(OfflinePlaylistState.Idle)
    val offlinePlaylist: StateFlow<OfflinePlaylistState> = _offlinePlaylist.asStateFlow()

    /**
     * Offline AI playlist (v2.6.4): no network at all. Downloads + device
     * songs already in your playlists are ranked by your real listening
     * taste (play count, then recency), saved as a playlist and played from
     * the local files.
     */
    fun buildOfflineAiPlaylist(playNow: Boolean = true) {
        if (_offlinePlaylist.value is OfflinePlaylistState.Working) return
        _offlinePlaylist.value = OfflinePlaylistState.Working
        viewModelScope.launch {
            val downloads = runCatching { downloadedTrackDao.getAllList() }
                .getOrDefault(emptyList())
            val savedLists = kotlinx.coroutines.withTimeoutOrNull(1500) {
                runCatching { playlistRepository.playlists.let { flow ->
                    var first: List<com.lastwave.app.data.playlist.SavedPlaylist>? = null
                    try {
                        flow.collect { lists -> first = lists; throw OfflineSnapshotDone }
                    } catch (done: OfflineSnapshotDone) {
                        // first emission captured
                    }
                    first
                } }.getOrNull()
            }.orEmpty()
            val localFromPlaylists = savedLists.flatMap { it.tracks }.filter { track ->
                track.url.startsWith("file:") || track.url.startsWith("content:") ||
                    track.url.startsWith("/")
            }
            val taste = runCatching { listeningHistoryDao.getTrackSummaries() }
                .getOrDefault(emptyList())
                .associateBy { "${it.title.lowercase()}|${it.artist.lowercase()}" }

            data class Candidate(
                val title: String, val artist: String, val album: String?,
                val artworkUrl: String?, val url: String, val durationMs: Long?,
                val score: Long,
            )

            fun score(title: String, artist: String, recency: Long): Long {
                val summary = taste["${title.lowercase()}|${artist.lowercase()}"]
                val plays = summary?.playCount ?: 0
                val lastPlayed = summary?.lastPlayedAtMillis ?: 0L
                return plays * 1_000_000_000L + lastPlayed / 1000L + recency / 1000L
            }

            val candidates = mutableListOf<Candidate>()
            downloads.forEach { track ->
                val url = track.mediaStoreUri?.takeIf { it.isNotBlank() }
                    ?: android.net.Uri.fromFile(java.io.File(track.filePath)).toString()
                candidates += Candidate(
                    track.title, track.artist, track.album.takeIf { it.isNotBlank() },
                    track.artworkUrl, url,
                    track.durationMs.takeIf { it > 0L },
                    score(track.title, track.artist, track.downloadedAtMillis),
                )
            }
            localFromPlaylists.forEach { track ->
                candidates += Candidate(
                    track.name, track.artist, track.album, track.artworkUrl,
                    track.url, track.durationMs,
                    score(track.name, track.artist, 0L),
                )
            }
            val ranked = candidates
                .distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" }
                .sortedByDescending { it.score }
                .take(40)
            if (ranked.isEmpty()) {
                _offlinePlaylist.value = OfflinePlaylistState.Failed(
                    "No downloads or device songs yet. Download a few songs first - " +
                        "this playlist is built only from files already on the phone.",
                )
                return@launch
            }
            val saved = runCatching {
                playlistRepository.findByTitle(OFFLINE_PLAYLIST_TITLE)?.let {
                    playlistRepository.delete(it.id)
                }
                playlistRepository.save(
                    title = OFFLINE_PLAYLIST_TITLE,
                    subtitle = "Offline, ranked by your taste",
                    mode = "custom",
                    tracks = ranked.map {
                        com.lastwave.app.data.generate.GeneratedTrack(
                            name = it.title, artist = it.artist,
                            artworkUrl = it.artworkUrl, url = it.url,
                            album = it.album, durationMs = it.durationMs,
                        )
                    },
                )
                true
            }.getOrDefault(false)
            if (playNow) {
                musicPlayer.playQueue(
                    ranked.map {
                        com.lastwave.app.playback.PlayableTrack(
                            title = it.title, artist = it.artist, album = it.album,
                            artworkUrl = it.artworkUrl, playbackUrl = it.url,
                            durationMs = it.durationMs,
                        )
                    },
                    sourceLabel = OFFLINE_PLAYLIST_TITLE,
                    enableRadioContinuation = false,
                )
            }
            _offlinePlaylist.value = OfflinePlaylistState.Done(ranked.size, saved)
        }
    }

    fun saveAlarm(config: R2ExtrasStore.AlarmConfig) {
        R2ExtrasStore.saveAlarm(context, config)
        if (config.enabled) SmartAlarm.schedule(context) else SmartAlarm.cancel(context)
    }
}

/** Control-flow marker: first playlists emission captured, stop collecting. */
private object OfflineSnapshotDone : Exception()
