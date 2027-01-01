package com.lastwave.app.ui.r2extra

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastwave.app.playback.R2FxSettings
import com.lastwave.app.playback.SleepTimerMode
import com.lastwave.app.ui.common.GlassTabItem
import com.lastwave.app.ui.common.GlassTabSwitch
import com.lastwave.app.ui.common.PlaylistCover
import com.lastwave.app.ui.player.R2VisualizerBars
import com.lastwave.app.ui.player.R2VisualizerPrefs
import kotlin.math.roundToInt

/**
 * Pro pack cards (v2.6.7): Smart Shuffle Pro, Lyrics Karaoke, Visualizer
 * Pro, Sleep Timer Fade, Playlist AI Cover and Offline Smart Download.
 * Crossfade Beat Match and Widget Pro upgrade their existing cards
 * (Pro264Cards / R2FeatureCards) - no duplicate screens or engines.
 * Every control writes a real engine setting; limits are labelled in-card.
 */

@Composable
private fun ProStatusText(text: String, isError: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (isError) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

@Composable
internal fun SmartShuffleProCard(viewModel: R2ExtrasViewModel) {
    val state by viewModel.smartShuffle.collectAsStateWithLifecycle()
    val playerState by viewModel.musicPlayer.stateWithoutProgress.collectAsStateWithLifecycle()
    var modeIndex by remember { mutableStateOf(0) }
    val modes = listOf("spread", "favourites", "fresh")
    val upcoming = (playerState.queue.size - playerState.currentIndex - 1).coerceAtLeast(0)
    ExtrasCard(
        icon = Icons.Rounded.Shuffle,
        title = "Smart Shuffle Pro",
        subtitle = "Ek hi artist back-to-back nahi - queue smart order mein",
    ) {
        GlassTabSwitch(
            items = listOf(
                GlassTabItem("Artist-spread"),
                GlassTabItem("Favourites first"),
                GlassTabItem("Fresh mix"),
            ),
            selectedIndex = modeIndex,
            onSelect = { modeIndex = it },
            modifier = Modifier.fillMaxWidth(),
            scrollable = true,
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { viewModel.applySmartShufflePro(modes[modeIndex]) },
            enabled = state !is R2ExtrasViewModel.SmartShuffleState.Working,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                when {
                    state is R2ExtrasViewModel.SmartShuffleState.Working -> "Smart order lag raha hai..."
                    upcoming >= 3 -> "Smart Shuffle lagao ($upcoming gaane aage)"
                    else -> "Smart Shuffle lagao"
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        when (val s = state) {
            is R2ExtrasViewModel.SmartShuffleState.Done -> ProStatusText(s.message)
            is R2ExtrasViewModel.SmartShuffleState.Failed -> ProStatusText(s.message, isError = true)
            else -> ProStatusText(
                "Playing gaana nahi hilta, sirf aage ki queue reorder hoti hai. " +
                    "Favourites first aapke sabse zyada sune gaane aage lata hai, Fresh mix " +
                    "kam sune hue. Random shuffle iske saath off ho jata hai, warna player " +
                    "apna order chalata. Radio se baad mein judne wale gaane ismein nahi aate.",
            )
        }
    }
}

@Composable
internal fun LyricsKaraokeCard(viewModel: R2ExtrasViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { R2FxSettings.init(context) }
    val fx by R2FxSettings.state.collectAsStateWithLifecycle()
    val settings by viewModel.premiumSettings.collectAsStateWithLifecycle()
    val karaokeOn = fx.vocals < 0.45f
    ExtrasCard(
        icon = Icons.Rounded.Lyrics,
        title = "Lyrics Karaoke",
        subtitle = "Singer ki awaaz kam, aap gao - word-by-word lyrics ke saath",
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Karaoke mode (vocal kam)", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (karaokeOn) "On - singer peeche, music aage"
                    else "Off - normal awaaz",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = karaokeOn,
                onCheckedChange = { on ->
                    R2FxSettings.update {
                        it.copy(vocals = if (on) 0.1f else 0.5f, preset = "Custom")
                    }
                },
            )
        }
        if (karaokeOn) {
            ProSliderRow(
                label = "Singer voice",
                value = (fx.vocals * 2f).coerceIn(0f, 1f),
                valueText = "${(fx.vocals * 200).roundToInt()}%",
            ) { value ->
                R2FxSettings.update { it.copy(vocals = value * 0.5f, preset = "Custom") }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Word-by-word lyrics", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Player mein har shabd gaane ke saath rangta hai",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = settings?.wordByWordLyrics ?: true,
                onCheckedChange = { viewModel.setWordByWordLyrics(it) },
            )
        }
        Spacer(Modifier.height(6.dp))
        ProStatusText(
            "Sach ye hai: ye centre-vocal kam karne wali technique hai, AI se singer " +
                "alag nahi hota - goonj wali awaaz thodi reh sakti hai, aur mono gaano " +
                "par asar kam hoga. Lyrics player khol ke dekho, shabd saath-saath chalenge " +
                "jahan timing mili ho.",
        )
    }
}

@Composable
internal fun VisualizerProCard(viewModel: R2ExtrasViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { R2VisualizerPrefs.init(context) }
    val enabled by R2VisualizerPrefs.enabled.collectAsState()
    val style by R2VisualizerPrefs.style.collectAsState()
    val playerState by viewModel.musicPlayer.stateWithoutProgress.collectAsStateWithLifecycle()
    var permissionDenied by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionDenied = !granted
        if (granted) R2VisualizerPrefs.setEnabled(context, true)
    }
    val styles = listOf("bars", "wave", "dots")
    ExtrasCard(
        icon = Icons.Rounded.GraphicEq,
        title = "Visualizer Pro",
        subtitle = "Gaane ki beat par nachti bars, wave ya dots - player mein",
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Visualizer", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (enabled) "On - player aur Mixer mein dikhega" else "Off",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { on ->
                    if (!on) {
                        R2VisualizerPrefs.setEnabled(context, false)
                    } else if (R2VisualizerPrefs.hasPermission(context)) {
                        permissionDenied = false
                        R2VisualizerPrefs.setEnabled(context, true)
                    } else {
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
            )
        }
        Spacer(Modifier.height(10.dp))
        GlassTabSwitch(
            items = listOf(GlassTabItem("Bars"), GlassTabItem("Wave"), GlassTabItem("Dots")),
            selectedIndex = styles.indexOf(style).coerceAtLeast(0),
            onSelect = { R2VisualizerPrefs.setStyle(context, styles[it]) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (enabled && R2VisualizerPrefs.hasPermission(context)) {
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                R2VisualizerBars(
                    isPlaying = playerState.isPlaying,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                )
            }
            Spacer(Modifier.height(6.dp))
            ProStatusText(
                if (playerState.isPlaying) {
                    "Live preview - yahi style player mein chalega."
                } else {
                    "Preview flat hai kyunki gaana band hai - play karte hi beat par chalega."
                },
            )
        } else if (permissionDenied) {
            Spacer(Modifier.height(6.dp))
            ProStatusText(
                "Microphone permission chahiye visualizer ke liye - ye sirf awaaz ki " +
                    "beat padhta hai, record kuch nahi hota.",
                isError = true,
            )
        } else {
            Spacer(Modifier.height(6.dp))
            ProStatusText(
                "Style chun lo, phir on karo. Kuch outputs (jaise bit-perfect USB) par " +
                    "beat tap nahi hoti, wahan bars flat rahengi - crash nahi hoga.",
            )
        }
    }
}

@Composable
internal fun SleepTimerFadeCard(viewModel: R2ExtrasViewModel) {
    val playerState by viewModel.musicPlayer.state.collectAsStateWithLifecycle()
    val presets = listOf(0, 5, 15, 30, 45, 60, 90)
    val remainingMs = playerState.sleepTimerRemainingMs
    ExtrasCard(
        icon = Icons.Rounded.Bedtime,
        title = "Sleep Timer Fade",
        subtitle = "Neend ke time awaaz dheere-dheere band, achanak cut nahi",
    ) {
        GlassTabSwitch(
            items = presets.map { GlassTabItem(if (it == 0) "Off" else "$it min") },
            selectedIndex = when {
                playerState.sleepTimerMode != SleepTimerMode.TIMED -> 0
                remainingMs == null -> 0
                else -> presets.indexOfFirst { it > 0 && remainingMs <= it * 60_000L }
                    .takeIf { it > 0 } ?: presets.lastIndex
            },
            onSelect = { viewModel.musicPlayer.setSleepTimerMinutes(presets[it]) },
            modifier = Modifier.fillMaxWidth(),
            scrollable = true,
        )
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = { viewModel.musicPlayer.setSleepTimerEndOfTrack() },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (playerState.sleepTimerMode == SleepTimerMode.END_OF_TRACK) {
                    "End of track - on hai (gaana khatam, music band)"
                } else {
                    "End of track par band karo"
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        ProStatusText(
            when {
                playerState.sleepTimerMode == SleepTimerMode.TIMED && remainingMs != null -> {
                    val totalSeconds = (remainingMs / 1000L).coerceAtLeast(0L)
                    "Timer chal raha hai - ${totalSeconds / 60} min ${totalSeconds % 60} sec bache. " +
                        "Aakhri 10 second mein awaaz dheere-dheere zero ho jayegi."
                }
                playerState.sleepTimerMode == SleepTimerMode.END_OF_TRACK ->
                    "Ye gaana khatam hote hi music band ho jayega."
                else ->
                    "Time chun lo - aakhri 10 second mein volume smooth fade hoga, " +
                        "phir music band. Sleep sounds ke liye neeche Sleep Sound Studio hai."
            },
        )
    }
}

@Composable
internal fun PlaylistAiCoverCard(viewModel: R2ExtrasViewModel) {
    val allPlaylists by viewModel.playlists.collectAsStateWithLifecycle()
    // Remote (account-only) playlists have no local row to store a cover on.
    val playlists = remember(allPlaylists) {
        allPlaylists.filter { it.remotePlaylistId == null }
    }
    val state by viewModel.aiCover.collectAsStateWithLifecycle()
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var styleIndex by remember { mutableStateOf(0) }
    val styles = listOf("gradient", "neon", "minimal")
    val selected = playlists.firstOrNull { it.id == selectedId } ?: playlists.firstOrNull()
    ExtrasCard(
        icon = Icons.Rounded.Palette,
        title = "Playlist AI Cover",
        subtitle = "Playlist ke naam aur gaano se naya cover banao",
    ) {
        if (playlists.isEmpty() || selected == null) {
            ProStatusText(
                "Abhi koi playlist nahi hai - pehle Playlists mein ek playlist banao, " +
                    "phir uska cover yahan se banao.",
            )
            return@ExtrasCard
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            playlists.forEach { playlist ->
                val isSelected = playlist.id == selected.id
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        )
                        .clickable { selectedId = playlist.id }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        playlist.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlaylistCover(
                playlist = selected,
                modifier = Modifier.size(84.dp),
                cornerRadius = 18.dp,
            )
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    selected.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
                Text(
                    "${selected.tracks.size} songs" +
                        if (selected.customCoverUri.isNullOrBlank()) {
                            " - abhi pehle gaane ki photo hai"
                        } else {
                            " - custom cover laga hai"
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        GlassTabSwitch(
            items = listOf(GlassTabItem("Gradient"), GlassTabItem("Neon"), GlassTabItem("Minimal")),
            selectedIndex = styleIndex,
            onSelect = { styleIndex = it },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { viewModel.generatePlaylistAiCover(selected, styles[styleIndex]) },
            enabled = state !is R2ExtrasViewModel.AiCoverState.Working,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (state is R2ExtrasViewModel.AiCoverState.Working) {
                    "Cover ban raha hai..."
                } else {
                    "Naya cover banao aur lagao"
                },
            )
        }
        if (!selected.customCoverUri.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { viewModel.removePlaylistAiCover(selected) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Cover hatao") }
        }
        Spacer(Modifier.height(8.dp))
        when (val s = state) {
            is R2ExtrasViewModel.AiCoverState.Done -> ProStatusText(s.message)
            is R2ExtrasViewModel.AiCoverState.Failed -> ProStatusText(s.message, isError = true)
            else -> ProStatusText(
                "Sach ye hai: cover phone par hi banta hai - playlist ke naam aur " +
                    "artists se rang, design aur title. Cloud AI photo wala model " +
                    "configured nahi hai, isliye internet bhi nahi lagta aur har " +
                    "playlist ka cover usi ke hisaab se alag banta hai.",
            )
        }
    }
}

@Composable
internal fun OfflineSmartDownloadCard(viewModel: R2ExtrasViewModel) {
    val state by viewModel.smartDownload.collectAsStateWithLifecycle()
    var wifiOnly by remember { mutableStateOf(true) }
    var countIndex by remember { mutableStateOf(1) }
    val counts = listOf(10, 20, 40)
    ExtrasCard(
        icon = Icons.Rounded.CloudDownload,
        title = "Offline Smart Download",
        subtitle = "Top gaane khud chun ke download - bina net ke liye ready",
    ) {
        GlassTabSwitch(
            items = counts.map { GlassTabItem("Top $it") },
            selectedIndex = countIndex,
            onSelect = { countIndex = it },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Sirf Wi-Fi par download", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Mobile data bachega",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = wifiOnly, onCheckedChange = { wifiOnly = it })
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                viewModel.smartDownloadTopSongs(
                    wifiOnly = wifiOnly,
                    limit = counts[countIndex],
                )
            },
            enabled = state !is R2ExtrasViewModel.SmartDownloadState.Working,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (state is R2ExtrasViewModel.SmartDownloadState.Working) {
                    "Top gaane chun raha hai..."
                } else {
                    "Smart download shuru karo"
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        when (val s = state) {
            is R2ExtrasViewModel.SmartDownloadState.Done -> ProStatusText(s.message)
            is R2ExtrasViewModel.SmartDownloadState.Failed -> ProStatusText(s.message, isError = true)
            else -> ProStatusText(
                "Aapke sabse zyada sune gaano mein se jo download nahi hain, wahi " +
                    "queue mein lagenge - wahi quality jo Settings mein set hai. " +
                    "Abhi internet chahiye fetch karne ke liye; ho jaane par bina " +
                    "net chalenge. Neeche Offline AI Playlist unhi se playlist banata hai.",
            )
        }
    }
}
