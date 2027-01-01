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
    private val trackDownloadManager: com.lastwave.app.data.download.TrackDownloadManager,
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

    /** Lyrics Karaoke word-by-word wipe in the player (existing engine). */
    fun setWordByWordLyrics(enabled: Boolean) {
        viewModelScope.launch { settingsPreferences.setWordByWordLyrics(enabled) }
    }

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


    // ---- Pro pack (v2.6.7): Smart Shuffle Pro, Offline Smart Download,
    // Playlist AI Cover. Crossfade Beat Match / Sleep Timer Fade /
    // Visualizer / Karaoke vocals / Widget Pro extend their existing
    // engines from the cards - no duplicate engines here.

    sealed interface SmartShuffleState {
        data object Idle : SmartShuffleState
        data object Working : SmartShuffleState
        data class Done(val message: String) : SmartShuffleState
        data class Failed(val message: String) : SmartShuffleState
    }

    private val _smartShuffle = MutableStateFlow<SmartShuffleState>(SmartShuffleState.Idle)
    val smartShuffle: StateFlow<SmartShuffleState> = _smartShuffle.asStateFlow()

    /**
     * Smart Shuffle Pro: reorders only the upcoming queue (the playing song
     * never moves) so the same artist does not repeat back-to-back.
     * "favourites" also pulls your most-played songs earlier, "fresh" pulls
     * the least-played earlier, "spread" is pure artist-spread shuffle.
     * Random shuffle is switched off first, otherwise the player would play
     * its own shuffled order and ignore this one. Honest limit: only songs
     * already in the queue are reordered; radio songs added later are not.
     */
    fun applySmartShufflePro(mode: String) {
        if (_smartShuffle.value is SmartShuffleState.Working) return
        _smartShuffle.value = SmartShuffleState.Working
        viewModelScope.launch {
            val before = musicPlayer.state.value
            if (before.isCasting) {
                _smartShuffle.value = SmartShuffleState.Failed(
                    "Cast par Smart Shuffle nahi lagta - phone par play karke try karo.",
                )
                return@launch
            }
            if (before.isCrossfading) {
                _smartShuffle.value = SmartShuffleState.Failed(
                    "Gaana badal raha hai - 2 second ruk ke phir tap karo.",
                )
                return@launch
            }
            if (before.currentIndex < 0 || before.queue.size - before.currentIndex - 1 < 3) {
                _smartShuffle.value = SmartShuffleState.Failed(
                    "Queue mein aage kam se kam 3 gaane chahiye. Pehle ek playlist ya album play karo.",
                )
                return@launch
            }
            val playingKey = before.current?.let { "${it.title}|${it.artist}" }
            if (before.shuffleEnabled) {
                // Disabling one-time shuffle restores the original queue
                // order on the player, so reorder only after that settles
                // and re-read the queue we are about to move.
                musicPlayer.setShuffleEnabled(false)
                kotlinx.coroutines.delay(180)
            }
            val snapshot = musicPlayer.state.value
            val currentIndex = snapshot.currentIndex
            if (currentIndex < 0 ||
                snapshot.current?.let { "${it.title}|${it.artist}" } != playingKey ||
                snapshot.queue.size - currentIndex - 1 < 3
            ) {
                _smartShuffle.value = SmartShuffleState.Failed(
                    "Queue badal gaya - phir se tap karo.",
                )
                return@launch
            }
            val taste = runCatching { listeningHistoryDao.getTrackSummaries() }
                .getOrDefault(emptyList())
                .associate { "${it.title.lowercase()}|${it.artist.lowercase()}" to it.playCount }
            fun plays(index: Int): Long {
                val track = snapshot.queue[index]
                return taste["${track.title.lowercase()}|${track.artist.lowercase()}"] ?: 0L
            }
            val remaining = (currentIndex + 1 until snapshot.queue.size).toMutableList()
            val ordered = mutableListOf<Int>()
            var lastArtist = snapshot.current?.artist?.lowercase().orEmpty()
            val random = kotlin.random.Random(System.nanoTime())
            while (remaining.isNotEmpty()) {
                val spread = remaining.filter {
                    snapshot.queue[it].artist.lowercase() != lastArtist
                }.ifEmpty { remaining }
                val pick = when (mode) {
                    "favourites" -> spread.sortedByDescending { plays(it) }
                        .take(3).random(random)
                    "fresh" -> spread.sortedBy { plays(it) }
                        .take(3).random(random)
                    else -> spread.random(random)
                }
                remaining.remove(pick)
                ordered += pick
                lastArtist = snapshot.queue[pick].artist.lowercase()
            }
            // Apply with the player's own move (same path as queue drag):
            // current song and playback position are untouched.
            val working = snapshot.queue.indices.toMutableList()
            ordered.forEachIndexed { offset, desiredIndex ->
                val targetPos = currentIndex + 1 + offset
                val fromPos = working.indexOf(desiredIndex)
                if (fromPos >= 0 && fromPos != targetPos) {
                    musicPlayer.moveQueueItem(fromPos, targetPos)
                    working.removeAt(fromPos)
                    working.add(targetPos, desiredIndex)
                }
            }
            val label = when (mode) {
                "favourites" -> "Favourites first"
                "fresh" -> "Fresh mix"
                else -> "Artist-spread"
            }
            _smartShuffle.value = SmartShuffleState.Done(
                "$label lag gaya - aage ke ${ordered.size} gaane smart order mein hain, " +
                    "ek hi artist back-to-back nahi aayega. Random shuffle off hai.",
            )
        }
    }

    sealed interface SmartDownloadState {
        data object Idle : SmartDownloadState
        data object Working : SmartDownloadState
        data class Done(val message: String) : SmartDownloadState
        data class Failed(val message: String) : SmartDownloadState
    }

    private val _smartDownload = MutableStateFlow<SmartDownloadState>(SmartDownloadState.Idle)
    val smartDownload: StateFlow<SmartDownloadState> = _smartDownload.asStateFlow()

    /**
     * Offline Smart Download: queues your most-played songs that are not
     * downloaded yet through the existing download engine (same quality
     * setting as manual downloads). Honest limit: it needs internet now to
     * fetch them; afterwards they play fully offline.
     */
    fun smartDownloadTopSongs(wifiOnly: Boolean, limit: Int = 20) {
        if (_smartDownload.value is SmartDownloadState.Working) return
        _smartDownload.value = SmartDownloadState.Working
        viewModelScope.launch {
            if (wifiOnly && !isOnWifi()) {
                _smartDownload.value = SmartDownloadState.Failed(
                    "Wi-Fi only on hai aur abhi Wi-Fi par nahi ho - Wi-Fi se connect karke phir tap karo, " +
                        "ya Wi-Fi only off kar do.",
                )
                return@launch
            }
            val summaries = runCatching { listeningHistoryDao.getTrackSummaries() }
                .getOrDefault(emptyList())
                .filter { it.title.isNotBlank() && it.artist.isNotBlank() }
                .sortedWith(
                    compareByDescending<com.lastwave.app.data.local.db.ListeningTrackSummary> { it.playCount }
                        .thenByDescending { it.lastPlayedAtMillis },
                )
            if (summaries.isEmpty()) {
                _smartDownload.value = SmartDownloadState.Failed(
                    "Abhi listening history nahi hai - kuch gaane play karo, phir smart download " +
                        "aapke top songs khud chunega.",
                )
                return@launch
            }
            val downloadedKeys = runCatching { downloadedTrackDao.getAllList() }
                .getOrDefault(emptyList())
                .map { "${it.title.lowercase()}|${it.artist.lowercase()}" }
                .toSet()
            val candidates = summaries
                .filter { "${it.title.lowercase()}|${it.artist.lowercase()}" !in downloadedKeys }
                .take(limit.coerceIn(1, 50))
            if (candidates.isEmpty()) {
                _smartDownload.value = SmartDownloadState.Done(
                    "Aapke top songs pehle se downloaded hain - offline ready hai.",
                )
                return@launch
            }
            candidates.forEach { summary ->
                trackDownloadManager.downloadTrack(
                    title = summary.title,
                    artist = summary.artist,
                    album = summary.album.takeIf { it.isNotBlank() },
                )
            }
            _smartDownload.value = SmartDownloadState.Done(
                "${candidates.size} top songs download queue mein lag gaye. " +
                    "Progress Downloads mein dikhega; ho jaane par bina net chalenge.",
            )
        }
    }

    private fun isOnWifi(): Boolean = runCatching {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager ?: return@runCatching false
        val network = manager.activeNetwork ?: return@runCatching false
        val caps = manager.getNetworkCapabilities(network) ?: return@runCatching false
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
    }.getOrDefault(false)

    sealed interface AiCoverState {
        data object Idle : AiCoverState
        data object Working : AiCoverState
        data class Done(val message: String) : AiCoverState
        data class Failed(val message: String) : AiCoverState
    }

    private val _aiCover = MutableStateFlow<AiCoverState>(AiCoverState.Idle)
    val aiCover: StateFlow<AiCoverState> = _aiCover.asStateFlow()

    /**
     * Playlist AI Cover: renders a cover on the phone from the playlist
     * name + its artists (deterministic palette, gradient, equalizer bars,
     * title) and sets it as the playlist's custom cover. Honest limit:
     * there is no cloud image-AI model configured, so this is generated
     * artwork on-device - no internet, no fake "AI photo" claim in-card.
     */
    fun generatePlaylistAiCover(playlist: SavedPlaylist, style: String) {
        if (_aiCover.value is AiCoverState.Working) return
        _aiCover.value = AiCoverState.Working
        viewModelScope.launch {
            val uri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { renderPlaylistCover(playlist, style) }.getOrNull()
            }
            if (uri == null) {
                _aiCover.value = AiCoverState.Failed(
                    "Cover ban nahi paya - phir se try karo.",
                )
                return@launch
            }
            val saved = runCatching { playlistRepository.setCustomCover(playlist.id, uri) }
                .getOrNull()
            _aiCover.value = if (saved != null) {
                AiCoverState.Done(
                    "\"${playlist.title}\" ka naya cover lag gaya - Playlists mein dekho.",
                )
            } else {
                AiCoverState.Failed("Cover save nahi hua - playlist shayad delete ho gayi hai.")
            }
        }
    }

    fun removePlaylistAiCover(playlist: SavedPlaylist) {
        viewModelScope.launch {
            runCatching { playlistRepository.setCustomCover(playlist.id, null) }
            _aiCover.value = AiCoverState.Done(
                "\"${playlist.title}\" ka cover hata diya - ab pehle gaane ki photo dikhegi.",
            )
        }
    }

    private fun renderPlaylistCover(playlist: SavedPlaylist, style: String): String {
        val size = 1024
        val seedText = playlist.title + "|" +
            playlist.tracks.take(12).joinToString(",") { it.artist }
        val seed = seedText.hashCode()
        val random = kotlin.random.Random(seed.toLong())
        val baseHue = ((seed % 360) + 360) % 360f
        fun hsv(hue: Float, sat: Float, value: Float): Int =
            android.graphics.Color.HSVToColor(
                floatArrayOf(((hue % 360f) + 360f) % 360f, sat, value),
            )
        val bitmap = android.graphics.Bitmap.createBitmap(
            size, size, android.graphics.Bitmap.Config.ARGB_8888,
        )
        try {
            val canvas = android.graphics.Canvas(bitmap)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            when (style) {
                "neon" -> {
                    canvas.drawColor(hsv(baseHue, 0.55f, 0.10f))
                    paint.style = android.graphics.Paint.Style.STROKE
                    for (ring in 0 until 5) {
                        paint.strokeWidth = 10f - ring
                        paint.color = hsv(baseHue + ring * 36f, 0.85f, 0.95f)
                        paint.alpha = 200 - ring * 32
                        val r = 150f + ring * 78f
                        canvas.drawCircle(size * 0.72f, size * 0.30f, r, paint)
                    }
                    paint.style = android.graphics.Paint.Style.FILL
                }
                "minimal" -> {
                    canvas.drawColor(hsv(baseHue, 0.35f, 0.16f))
                    paint.style = android.graphics.Paint.Style.STROKE
                    paint.strokeWidth = 6f
                    paint.color = hsv(baseHue, 0.45f, 0.92f)
                    paint.alpha = 220
                    canvas.drawCircle(size / 2f, size * 0.38f, 190f, paint)
                    paint.style = android.graphics.Paint.Style.FILL
                    paint.alpha = 255
                    canvas.drawCircle(size / 2f, size * 0.38f, 26f, paint)
                }
                else -> {
                    paint.shader = android.graphics.LinearGradient(
                        0f, 0f, size.toFloat(), size.toFloat(),
                        intArrayOf(
                            hsv(baseHue, 0.78f, 0.62f),
                            hsv(baseHue + 55f, 0.82f, 0.42f),
                            hsv(baseHue + 120f, 0.70f, 0.24f),
                        ),
                        null,
                        android.graphics.Shader.TileMode.CLAMP,
                    )
                    canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
                    paint.shader = null
                    for (blob in 0 until 6) {
                        paint.color = hsv(baseHue + blob * 42f, 0.65f, 0.9f)
                        paint.alpha = 46
                        canvas.drawCircle(
                            random.nextFloat() * size,
                            random.nextFloat() * size * 0.7f,
                            120f + random.nextFloat() * 260f,
                            paint,
                        )
                    }
                    paint.alpha = 255
                }
            }
            // Equalizer bars along the bottom, heights from the same seed so
            // a playlist always regenerates its own cover.
            paint.color = android.graphics.Color.WHITE
            val bars = 28
            val barWidth = size.toFloat() / bars
            for (bar in 0 until bars) {
                val level = 0.25f + random.nextFloat() * 0.75f
                paint.alpha = 90 + (level * 120).toInt()
                val barHeight = 60f + level * 170f
                canvas.drawRoundRect(
                    bar * barWidth + barWidth * 0.22f,
                    size - barHeight,
                    (bar + 1) * barWidth - barWidth * 0.22f,
                    size.toFloat(),
                    18f, 18f, paint,
                )
            }
            paint.alpha = 255
            // Title, wrapped to at most two lines.
            paint.color = android.graphics.Color.WHITE
            paint.typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD,
            )
            paint.textSize = 96f
            val maxWidth = size - 140f
            val words = playlist.title.trim().ifBlank { "My Playlist" }.split(" ")
            val lines = mutableListOf<String>()
            var line = ""
            for (word in words) {
                val candidate = if (line.isEmpty()) word else "$line $word"
                if (paint.measureText(candidate) <= maxWidth || line.isEmpty()) {
                    line = candidate
                } else {
                    lines += line
                    line = word
                    if (lines.size == 2) break
                }
            }
            if (lines.size < 2 && line.isNotEmpty()) lines += line
            var textY = if (style == "minimal") size * 0.68f else size * 0.58f
            lines.take(2).forEach { titleLine ->
                var drawn = titleLine
                while (paint.measureText(drawn) > maxWidth && drawn.length > 4) {
                    drawn = drawn.dropLast(2)
                }
                if (drawn != titleLine) drawn = drawn.trimEnd() + "..."
                canvas.drawText(drawn, 70f, textY, paint)
                textY += 112f
            }
            paint.typeface = android.graphics.Typeface.DEFAULT
            paint.textSize = 42f
            paint.alpha = 215
            val songCount = playlist.tracks.size
            canvas.drawText(
                "$songCount songs - R2 Music",
                72f, textY + 6f, paint,
            )
            val dir = java.io.File(context.filesDir, "playlist_covers").apply { mkdirs() }
            // Seed in the name: same playlist+style regenerates the same
            // file (cache stays correct), changed tracks get a fresh URI
            // so Coil never shows the stale cover.
            val file = java.io.File(
                dir,
                "cover_${playlist.id}_${style}_${seed.toUInt().toString(16)}.png",
            )
            java.io.FileOutputStream(file).use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            }
            return android.net.Uri.fromFile(file).toString()
        } finally {
            bitmap.recycle()
        }
    }

    fun saveAlarm(config: R2ExtrasStore.AlarmConfig) {
        R2ExtrasStore.saveAlarm(context, config)
        if (config.enabled) SmartAlarm.schedule(context) else SmartAlarm.cancel(context)
    }
}

/** Control-flow marker: first playlists emission captured, stop collecting. */
private object OfflineSnapshotDone : Exception()
