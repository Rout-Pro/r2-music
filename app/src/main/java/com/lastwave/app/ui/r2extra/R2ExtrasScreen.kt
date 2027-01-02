package com.lastwave.app.ui.r2extra

import com.lastwave.app.ui.common.GlassAlertDialog

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastwave.app.data.r2extra.R2ExtrasStore
import com.lastwave.app.data.r2extra.SmartAlarm
import com.lastwave.app.ui.common.ExpressiveHeader
import com.lastwave.app.ui.common.GlassTabItem
import com.lastwave.app.ui.common.GlassTabSwitch
import com.lastwave.app.ui.common.glassCard
import com.lastwave.app.ui.recognition.MusicRecognitionButton
import java.util.Locale

/**
 * R2 Extras: share the app, concert mode, smart alarm, download quality,
 * lyrics translation language, playlist PIN locks and song recognition.
 * New surfaces use the same glass material as the rest of the app through
 * [glassCard] / [GlassTabSwitch] (safeSheetGlassBackdrop inside, so inline
 * controls never sample their own capture layer).
 */
@Composable
fun R2ExtrasScreen(
    onBack: () -> Unit,
    onOpenWrapped: () -> Unit = {},
    viewModel: R2ExtrasViewModel = hiltViewModel(),
) {
    var showConcert by remember { mutableStateOf(false) }
    if (showConcert) {
        ConcertMode(musicPlayer = viewModel.musicPlayer, onExit = { showConcert = false })
        return
    }
    var showCarMode by remember { mutableStateOf(false) }
    if (showCarMode) {
        CarMode(musicPlayer = viewModel.musicPlayer, onExit = { showCarMode = false })
        return
    }

    val context = LocalContext.current
    var showShare by remember { mutableStateOf(false) }
    if (showShare) {
        ShareR2MusicDialog(onDismiss = { showShare = false })
    }

    Column(Modifier.fillMaxSize()) {
        ExpressiveHeader(
            title = "R2 Extras",
            subtitle = "Smart Shuffle, Karaoke, Visualizer, Beat Match, Widget Pro and more",
            onBack = onBack,
        )
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            // Last card must scroll clear of the floating dock/mini-player.
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                bottom = com.lastwave.app.ui.shell.FloatingNavDefaults.contentBottomPadding(),
            ),
        ) {
            item(key = "extras_Spacer", contentType = "extras_card") { Spacer(Modifier.height(2.dp)) }

            item(key = "extras_HiResAudioCard", contentType = "extras_card") { HiResAudioCard(viewModel) }

            item(key = "extras_AiDjMoodMixCard", contentType = "extras_card") { AiDjMoodMixCard(viewModel) }

            item(key = "extras_GlassThemeCard", contentType = "extras_card") { GlassThemeCard(viewModel) }

            item(key = "extras_HeadTrackingSpatialCard", contentType = "extras_card") { HeadTrackingSpatialCard(viewModel) }

            item(key = "extras_SmartEqAutoCard", contentType = "extras_card") { SmartEqAutoCard(viewModel) }

            item(key = "extras_MusicVideoModeCard", contentType = "extras_card") { MusicVideoModeCard(viewModel) }

            item(key = "extras_WrappedStatsCard", contentType = "extras_card") { WrappedStatsCard(onOpenWrapped) }

            item(key = "extras_AiDjVoiceCard", contentType = "extras_card") { AiDjVoiceCard(viewModel) }
            item(key = "extras_StudioMasteringCard", contentType = "extras_card") { StudioMasteringCard() }
            item(key = "extras_EqGraphCard", contentType = "extras_card") { EqGraphCard() }
            item(key = "extras_MoodRoomCard", contentType = "extras_card") { MoodRoomCard() }
            item(key = "extras_LyricsStoryCard", contentType = "extras_card") { LyricsStoryCard(viewModel) }
            item(key = "extras_FamilyRoomCard", contentType = "extras_card") { FamilyRoomCard() }
            item(key = "extras_LosslessProCard", contentType = "extras_card") { LosslessProCard() }
            item(key = "extras_BassRingCard", contentType = "extras_card") { BassRingCard() }
            item(key = "extras_DuplicateCleanerCard", contentType = "extras_card") { DuplicateCleanerCard(viewModel) }
            item(key = "extras_BackupRestoreCard", contentType = "extras_card") { BackupRestoreCard() }

            item(key = "extras_SmartShuffleProCard", contentType = "extras_card") { SmartShuffleProCard(viewModel) }

            item(key = "extras_LyricsKaraokeCard", contentType = "extras_card") { LyricsKaraokeCard(viewModel) }

            item(key = "extras_VisualizerProCard", contentType = "extras_card") { VisualizerProCard(viewModel) }

            item(key = "extras_SmartCrossfadeProCard", contentType = "extras_card") { SmartCrossfadeProCard(viewModel) }

            item(key = "extras_OfflineSmartDownloadCard", contentType = "extras_card") { OfflineSmartDownloadCard(viewModel) }


            item(key = "extras_SleepTimerFadeCard", contentType = "extras_card") { SleepTimerFadeCard(viewModel) }

            item(key = "extras_SleepSoundStudioCard", contentType = "extras_card") { SleepSoundStudioCard(viewModel) }

            item(key = "extras_card", contentType = "extras_card") {
                ExtrasCard(
                    icon = Icons.Rounded.Share,
                    title = "Share R2 Music",
                    subtitle = "Send the APK file itself, or the permanent download link",
                ) {
                    Button(
                        onClick = { showShare = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Share R2 Music") }
                }
            }

            item(key = "extras_ConcertLiveCard", contentType = "extras_card") { ConcertLiveCard(viewModel) { showConcert = true } }

            item(key = "extras_SongWallpaperCard", contentType = "extras_card") { SongWallpaperCard() }

            item(key = "extras_SmartAlarmCard", contentType = "extras_card") { SmartAlarmCard(viewModel) }

            item(key = "extras_DownloadQualityCard", contentType = "extras_card") { DownloadQualityCard(viewModel) }

            item(key = "extras_LyricsTranslateCard", contentType = "extras_card") { LyricsTranslateCard(viewModel) }

            item(key = "extras_PlaylistAiCoverCard", contentType = "extras_card") { PlaylistAiCoverCard(viewModel) }

            item(key = "extras_PlaylistLockCard", contentType = "extras_card") { PlaylistLockCard(viewModel) }

            item(key = "extras_RecentlyDeletedCard", contentType = "extras_card") { RecentlyDeletedCard(viewModel) }

            item(key = "extras_card2", contentType = "extras_card") {
                ExtrasCard(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Concert finder",
                    subtitle = "Live shows near you",
                ) {
                    Text(
                        "NOT CONFIGURED: R2 Music has no concert data source yet, " +
                            "so no shows are shown instead of fake listings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "extras_SmartPlaylistCard", contentType = "extras_card") { SmartPlaylistCard(viewModel) }

            item(key = "extras_HistoryCalendarCard", contentType = "extras_card") { HistoryCalendarCard(viewModel) }

            item(key = "extras_CarModeCard", contentType = "extras_card") { CarModeCard { showCarMode = true } }

            item(key = "extras_GlassWidgetCard", contentType = "extras_card") { GlassWidgetCard() }

            item(key = "extras_DataSaverCard", contentType = "extras_card") { DataSaverCard(viewModel) }

            item(key = "extras_VolumeGestureCard", contentType = "extras_card") { VolumeGestureCard(viewModel) }

            item(key = "extras_VoicePlayCard", contentType = "extras_card") { VoicePlayCard() }

            item(key = "extras_BassConcertCard", contentType = "extras_card") { BassConcertCard() }

            item(key = "extras_SongPosterCard", contentType = "extras_card") { SongPosterCard() }

            item(key = "extras_LockscreenArtworkCard", contentType = "extras_card") { LockscreenArtworkCard() }

            item(key = "extras_card3", contentType = "extras_card") {
                ExtrasCard(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Gaana pehchano (recognize a song)",
                    subtitle = "Tap the mic and let R2 Music listen to the song playing around you",
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Listen and identify",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        MusicRecognitionButton(key = "recognition_extras")
                    }
                }
            }

            item(key = "extras_Spacer2", contentType = "extras_card") { Spacer(Modifier.height(28.dp)) }
        }
    }
}

@Composable
internal fun ExtrasCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .glassCard(RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceContainer)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

// ---------------------------------------------------------------------------
// Song wallpaper
// ---------------------------------------------------------------------------

@Composable
private fun SongWallpaperCard() {
    val context = LocalContext.current
    var enabled by remember {
        mutableStateOf(com.lastwave.app.data.r2extra.SongWallpaper.isEnabled(context))
    }
    ExtrasCard(
        icon = Icons.Rounded.GraphicEq,
        title = "Song wallpaper",
        subtitle = "Playing song's cover becomes your home wallpaper",
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Blurred cover as wallpaper",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = enabled,
                onCheckedChange = { value ->
                    enabled = value
                    com.lastwave.app.data.r2extra.SongWallpaper.setEnabled(context, value)
                    Toast.makeText(
                        context,
                        if (value) {
                            "Song wallpaper on - play a song and go home"
                        } else {
                            "Song wallpaper off"
                        },
                        Toast.LENGTH_SHORT,
                    ).show()
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "While a song plays, its cover (blurred and slightly darkened) " +
                "becomes the home and lock wallpaper and changes with each track. " +
                "Your own wallpaper is saved first, and pausing or stopping " +
                "the music (or turning this off) restores exactly that saved " +
                "wallpaper. " +
                if (com.lastwave.app.data.r2extra.SongWallpaper.originalUnreadable(context)) {
                    "Note: Android is not sharing your current wallpaper with " +
                        "the app, so restore can only return to the system " +
                        "default wallpaper on this phone."
                } else {
                    "If Android ever blocks reading your wallpaper, restore " +
                        "falls back to the system default and this note will say so."
                },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// Smart alarm
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartAlarmCard(viewModel: R2ExtrasViewModel) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(R2ExtrasStore.alarm(context)) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var songQuery by remember { mutableStateOf("") }
    val searchResults by viewModel.alarmSearchResults.collectAsStateWithLifecycle()
    val searching by viewModel.alarmSearching.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val exactAllowed = remember { SmartAlarm.canScheduleExact(context) }

    fun save(updated: R2ExtrasStore.AlarmConfig) {
        config = updated
        viewModel.saveAlarm(updated)
    }

    ExtrasCard(
        icon = Icons.Rounded.Alarm,
        title = "Smart alarm",
        subtitle = "Wake up to your song or playlist, volume rising gently",
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    String.format(Locale.US, "%02d:%02d", config.hour, config.minute),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { showTimePicker = true },
                )
                Text(
                    when {
                        config.hasPlaylist -> "Playlist: ${config.playlistTitle}"
                        config.hasTrack -> "Song: ${config.trackTitle} - ${config.trackArtist}"
                        else -> "Pick a song or playlist below"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = config.enabled,
                onCheckedChange = { enabled ->
                    if (enabled && !config.hasTrack && !config.hasPlaylist) {
                        Toast.makeText(
                            context,
                            "Pehle ek song ya playlist choose karo",
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        save(config.copy(enabled = enabled))
                        if (enabled) {
                            Toast.makeText(context, "Alarm set", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { showTimePicker = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            ) { Text("Set time") }
            OutlinedButton(
                onClick = { showPlaylistPicker = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            ) { Text("Choose playlist") }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = songQuery,
                onValueChange = { songQuery = it },
                placeholder = { Text("Search wake-up song") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = { viewModel.searchAlarmSong(songQuery) },
                enabled = songQuery.isNotBlank() && !searching,
                shape = RoundedCornerShape(14.dp),
            ) { Text(if (searching) "Searching" else "Search") }
        }
        searchResults.forEach { result ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(result.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    Text(
                        result.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                TextButton(onClick = {
                    save(
                        config.copy(
                            trackTitle = result.title,
                            trackArtist = result.artist,
                            trackVideoId = result.videoId,
                            trackArtworkUrl = result.artworkUrl.orEmpty(),
                            playlistId = 0L,
                            playlistTitle = "",
                        ),
                    )
                    viewModel.clearAlarmSearch()
                    songQuery = ""
                    Toast.makeText(context, "Wake-up song set", Toast.LENGTH_SHORT).show()
                }) { Text("Use", fontWeight = FontWeight.Bold) }
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Repeat every day", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = config.repeatDaily,
                onCheckedChange = { save(config.copy(repeatDaily = it)) },
            )
        }

        if (!exactAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Exact-alarm permission is off. The alarm will still fire on time, " +
                    "but you can allow exact alarms for best results.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:${context.packageName}"),
                            ),
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Allow exact alarms") }
        }
    }

    if (showTimePicker) {
        val timeState = rememberTimePickerState(
            initialHour = config.hour,
            initialMinute = config.minute,
            is24Hour = false,
        )
        GlassAlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Alarm time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    save(config.copy(hour = timeState.hour, minute = timeState.minute))
                    showTimePicker = false
                }) { Text("Set", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            },
        )
    }

    if (showPlaylistPicker) {
        GlassAlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            title = { Text("Wake up to a playlist") },
            text = {
                Column {
                    if (playlists.isEmpty()) {
                        Text("No playlists yet. Create one in the Playlists tab first.")
                    }
                    playlists.take(12).forEach { playlist ->
                        TextButton(
                            onClick = {
                                save(
                                    config.copy(
                                        playlistId = playlist.id,
                                        playlistTitle = playlist.title,
                                    ),
                                )
                                showPlaylistPicker = false
                                Toast.makeText(context, "Wake-up playlist set", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "${playlist.title} (${playlist.tracks.size} songs)",
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPlaylistPicker = false }) { Text("Close") }
            },
        )
    }
}

// ---------------------------------------------------------------------------
// Download quality
// ---------------------------------------------------------------------------

@Composable
private fun DownloadQualityCard(viewModel: R2ExtrasViewModel) {
    val context = LocalContext.current
    var kbps by remember { mutableStateOf(R2ExtrasStore.downloadKbps(context)) }
    ExtrasCard(
        icon = Icons.Rounded.Download,
        title = "Download quality + lossless",
        subtitle = "Applies to new downloads - best source file, honestly labelled",
    ) {
        GlassTabSwitch(
            items = listOf(GlassTabItem("128 kbps"), GlassTabItem("320 kbps")),
            selectedIndex = if (kbps >= 320) 1 else 0,
            onSelect = { index ->
                kbps = if (index == 1) 320 else 128
                viewModel.setDownloadKbps(kbps)
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        LosslessDownloadNote(viewModel)
        Spacer(Modifier.height(8.dp))
        Text(
            if (kbps >= 320) {
                "320 kbps: best quality downloads, bigger files."
            } else {
                "128 kbps saver: smaller files. The download source has no exact " +
                    "128 kbps tier, so this uses its 96 kbps data-saver quality."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// Lyrics translation
// ---------------------------------------------------------------------------

@Composable
private fun LyricsTranslateCard(viewModel: R2ExtrasViewModel) {
    val language by viewModel.translationLanguage.collectAsStateWithLifecycle()
    ExtrasCard(
        icon = Icons.Rounded.Translate,
        title = "Live lyrics translation",
        subtitle = "Translated lines live in the player lyrics",
    ) {
        GlassTabSwitch(
            items = listOf(
                GlassTabItem("Hindi"),
                GlassTabItem("English"),
                GlassTabItem("App language"),
            ),
            selectedIndex = when (language) {
                "hi" -> 0
                "en" -> 1
                else -> 2
            },
            onSelect = { index ->
                viewModel.setLyricsLanguage(
                    when (index) {
                        0 -> "hi"
                        1 -> "en"
                        else -> ""
                    },
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Open a song's lyrics and turn on Translate; lines translate live in the " +
                "language picked here. Songs already in that language stay as they are.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---------------------------------------------------------------------------
// Playlist PIN locks
// ---------------------------------------------------------------------------

@Composable
private fun PlaylistLockCard(viewModel: R2ExtrasViewModel) {
    val context = LocalContext.current
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    var pinTarget by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var refresh by remember { mutableStateOf(0) }

    ExtrasCard(
        icon = Icons.Rounded.Lock,
        title = "Playlist lock",
        subtitle = "PIN-protect a playlist; it asks for the PIN when opened",
    ) {
        if (playlists.isEmpty()) {
            Text(
                "No playlists yet. Create one in the Playlists tab first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        playlists.forEach { playlist ->
            val locked = remember(playlist.id, refresh) {
                R2ExtrasStore.isPlaylistLocked(context, playlist.id)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = if (locked) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.size(10.dp))
                Text(
                    playlist.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { pinTarget = playlist.id to playlist.title }) {
                    Text(
                        if (locked) "Change / remove" else "Set PIN",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }

    pinTarget?.let { (playlistId, title) ->
        PlaylistPinDialog(
            playlistTitle = title,
            alreadyLocked = R2ExtrasStore.isPlaylistLocked(context, playlistId),
            onDismiss = { pinTarget = null },
            onSetPin = { currentPin, pin ->
                if (R2ExtrasStore.isPlaylistLocked(context, playlistId) &&
                    !R2ExtrasStore.checkPlaylistPin(context, playlistId, currentPin)
                ) {
                    false
                } else {
                    R2ExtrasStore.setPlaylistPin(context, playlistId, pin)
                    refresh++
                    pinTarget = null
                    Toast.makeText(context, "Playlist locked", Toast.LENGTH_SHORT).show()
                    true
                }
            },
            onRemovePin = { currentPin ->
                if (R2ExtrasStore.checkPlaylistPin(context, playlistId, currentPin)) {
                    R2ExtrasStore.removePlaylistPin(context, playlistId)
                    refresh++
                    pinTarget = null
                    Toast.makeText(context, "Playlist lock removed", Toast.LENGTH_SHORT).show()
                    true
                } else {
                    false
                }
            },
        )
    }
}

@Composable
private fun PlaylistPinDialog(
    playlistTitle: String,
    alreadyLocked: Boolean,
    onDismiss: () -> Unit,
    onSetPin: (String, String) -> Boolean,
    onRemovePin: (String) -> Boolean,
) {
    var currentPin by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (alreadyLocked) "Change PIN" else "Set PIN") },
        text = {
            Column {
                Text(
                    "Playlist: $playlistTitle",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                if (alreadyLocked) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { currentPin = it.filter(Char::isDigit).take(8) },
                        label = { Text("Current PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                    label = { Text(if (alreadyLocked) "New PIN (4-8 digits)" else "PIN (4-8 digits)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter(Char::isDigit).take(8) },
                    label = { Text("Confirm PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                if (alreadyLocked) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "To remove the lock instead, tap Remove lock.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    pin.length < 4 -> error = "PIN must be at least 4 digits"
                    pin != confirm -> error = "PINs do not match"
                    !onSetPin(currentPin, pin) -> error = "Current PIN is wrong"
                }
            }) { Text("Save PIN", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (alreadyLocked) {
                    TextButton(onClick = {
                        if (!onRemovePin(currentPin)) error = "Current PIN is wrong"
                    }) { Text("Remove lock") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/**
 * Gate shown before a PIN-locked playlist opens. Unlock lasts for this app
 * session; killing the app locks it again.
 */
@Composable
fun PlaylistLockGate(playlistId: Long, onBack: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var unlocked by remember(playlistId) {
        mutableStateOf(
            !R2ExtrasStore.isPlaylistLocked(context, playlistId) ||
                playlistId in R2ExtrasStore.sessionUnlocked,
        )
    }
    if (unlocked) {
        content()
        return
    }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        ExpressiveHeader(title = "Playlist locked", subtitle = "Enter the PIN to open it", onBack = onBack)
        Column(Modifier.fillMaxWidth().padding(24.dp)) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                label = { Text("PIN") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            error?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (R2ExtrasStore.checkPlaylistPin(context, playlistId, pin)) {
                        R2ExtrasStore.sessionUnlocked.add(playlistId)
                        unlocked = true
                    } else {
                        error = "Wrong PIN"
                        pin = ""
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Unlock playlist") }
        }
    }
}

// ---------------------------------------------------------------------------
// Recently deleted playlists (30-day restore)
// ---------------------------------------------------------------------------

@Composable
private fun RecentlyDeletedCard(viewModel: R2ExtrasViewModel) {
    val deleted by viewModel.recentlyDeleted.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadRecentlyDeleted() }
    ExtrasCard(
        icon = Icons.Rounded.DeleteOutline,
        title = "Recently deleted",
        subtitle = "Deleted playlists stay here for 30 days",
    ) {
        if (deleted.isEmpty()) {
            Text(
                "Nothing deleted recently.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        deleted.forEach { playlist ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    playlist.title,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { viewModel.restoreDeleted(playlist.id) }) {
                    Text("Restore", fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = { viewModel.permanentlyDelete(playlist.id) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
