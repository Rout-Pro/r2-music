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
    fun startDjMoodMix(mood: String, query: String) {
        if (_djMix.value is DjMixState.Working) return
        _djMix.value = DjMixState.Working(mood)
        viewModelScope.launch {
            val searched = runCatching { innerTube.searchSongs(query, limit = 24) }
                .getOrDefault(emptyList())
            val topArtists = runCatching { listeningHistoryDao.getTrackSummaries() }
                .getOrDefault(emptyList())
                .groupBy { it.artist }
                .entries.sortedByDescending { entry -> entry.value.sumOf { it.playCount } }
                .take(2).map { it.key }
            val personal = topArtists.flatMap { artist ->
                runCatching { innerTube.searchSongs("$artist $query", limit = 6) }
                    .getOrDefault(emptyList())
            }
            val queue = (searched + personal)
                .distinctBy { it.videoId }
                .shuffled()
                .map { it.toPlayableTrack() }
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

    fun saveAlarm(config: R2ExtrasStore.AlarmConfig) {
        R2ExtrasStore.saveAlarm(context, config)
        if (config.enabled) SmartAlarm.schedule(context) else SmartAlarm.cancel(context)
    }
}
