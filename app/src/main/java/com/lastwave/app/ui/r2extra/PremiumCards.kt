package com.lastwave.app.ui.r2extra

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lastwave.app.ui.common.GlassTabItem
import com.lastwave.app.ui.common.GlassTabSwitch

/**
 * Premium cards (v2.6.2) at the top of R2 Extras. Every control writes a
 * real setting or starts a real queue; labels stay honest about source
 * limits (Hi-Res/lossless = best the source has, never relabelled).
 * One shared settings collector feeds all toggles, so the section adds
 * no per-card polling and no scroll cost beyond the cards themselves.
 */

@Composable
private fun PremiumToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
internal fun HiResAudioCard(viewModel: R2ExtrasViewModel) {
    val settings by viewModel.premiumSettings.collectAsStateWithLifecycle()
    val enabled = settings?.preferLosslessStreaming == true &&
        (settings?.wifiStreamingQuality ?: 0) >= 27
    ExtrasCard(
        icon = Icons.Rounded.HighQuality,
        title = "Hi-Res audio mode",
        subtitle = "Best available stream quality (up to 24-bit/192 kHz)",
    ) {
        PremiumToggleRow(
            label = if (enabled) "On - Hi-Res first" else "Off - normal streaming",
            checked = enabled,
            onCheckedChange = viewModel::setHiResMode,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Songs with a Hi-Res/lossless source play from it; songs without " +
                "one fall back to the normal stream. Nothing is upscaled or " +
                "given a fake Hi-Res label - the player badge shows the real quality.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun AiDjMoodMixCard(viewModel: R2ExtrasViewModel) {
    val djMix by viewModel.djMix.collectAsStateWithLifecycle()
    val moods = listOf(
        "Chill" to "chill relaxing songs",
        "Party" to "party dance hits",
        "Romantic" to "romantic love songs",
        "Sad" to "sad emotional songs",
        "Workout" to "workout energy songs",
        "Focus" to "focus instrumental lofi",
    )
    ExtrasCard(
        icon = Icons.Rounded.AutoAwesome,
        title = "AI DJ mood mix",
        subtitle = "Pick a mood - a queue mixes in, blended with your top artists",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            moods.chunked(3).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { (mood, query) ->
                        Button(
                            onClick = { viewModel.startDjMoodMix(mood, query) },
                            enabled = djMix !is R2ExtrasViewModel.DjMixState.Working,
                            modifier = Modifier.weight(1f),
                        ) { Text(mood) }
                    }
                }
            }
            Text(
                when (val state = djMix) {
                    is R2ExtrasViewModel.DjMixState.Working -> "Mixing your ${state.mood} queue..."
                    is R2ExtrasViewModel.DjMixState.Done ->
                        "${state.mood} mix playing - ${state.trackCount} songs queued, radio keeps it going."
                    is R2ExtrasViewModel.DjMixState.Failed -> state.message
                    R2ExtrasViewModel.DjMixState.Idle ->
                        "Mood search plus your most-played artists, shuffled into one queue."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun GlassThemeCard(viewModel: R2ExtrasViewModel) {
    val style by viewModel.glassTheme.collectAsStateWithLifecycle()
    val styles = listOf("default" to "Default", "crystal" to "Crystal", "gold" to "Gold", "obsidian" to "Obsidian")
    ExtrasCard(
        icon = Icons.Rounded.Diamond,
        title = "Premium glass themes",
        subtitle = "Crystal, Gold or Obsidian accent over your White/Dark/Auto base",
    ) {
        GlassTabSwitch(
            items = styles.map { GlassTabItem(it.second) },
            selectedIndex = styles.indexOfFirst { it.first == style }.coerceAtLeast(0),
            onSelect = { index -> viewModel.setGlassTheme(styles[index].first) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Only the accent changes; your light/dark base and the liquid " +
                "glass material stay exactly as they are. Default returns to " +
                "the dynamic wallpaper accent.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun HeadTrackingSpatialCard(viewModel: R2ExtrasViewModel) {
    val settings by viewModel.premiumSettings.collectAsStateWithLifecycle()
    val enabled = settings?.headTrackingSpatialEnabled == true
    ExtrasCard(
        icon = Icons.Rounded.SurroundSound,
        title = "Spatial head-tracking effect",
        subtitle = "Sound stage stays anchored as you turn the phone",
    ) {
        PremiumToggleRow(
            label = if (enabled) "On - turn the phone, stage holds" else "Off",
            checked = enabled,
            onCheckedChange = viewModel::setHeadTrackingSpatial,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Uses the phone's rotation sensor to pan the existing spatial " +
                "engine against your turn. It tracks the phone, not earbud " +
                "head movement. Best with earbuds; combine with 3D/8D/16D in the mixer.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SmartEqAutoCard(viewModel: R2ExtrasViewModel) {
    val settings by viewModel.premiumSettings.collectAsStateWithLifecycle()
    val enabled = settings?.smartEqAutoEnabled == true
    ExtrasCard(
        icon = Icons.Rounded.Tune,
        title = "Smart EQ auto",
        subtitle = "Profile switches by output: speaker, earbuds/wired, USB DAC",
    ) {
        PremiumToggleRow(
            label = if (enabled) "On - auto by output device" else "Off - manual profile",
            checked = enabled,
            onCheckedChange = viewModel::setSmartEqAuto,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Connect earbuds or a DAC and the clarity profile follows; " +
                "disconnect and it returns to the speaker profile. The " +
                "current profile is shown in Settings -> Audio.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun MusicVideoModeCard(viewModel: R2ExtrasViewModel) {
    val settings by viewModel.premiumSettings.collectAsStateWithLifecycle()
    val enabled = settings?.musicVideoEnabled == true
    ExtrasCard(
        icon = Icons.Rounded.Movie,
        title = "Music video mode",
        subtitle = "Play the official video in the player when one exists",
    ) {
        PremiumToggleRow(
            label = if (enabled) "On - video when available" else "Off - audio only",
            checked = enabled,
            onCheckedChange = viewModel::setMusicVideoMode,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Songs with a music video show it in the player; audio-only " +
                "songs keep the artwork. Uses more data than audio.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun WrappedStatsCard(onOpenWrapped: () -> Unit) {
    ExtrasCard(
        icon = Icons.Rounded.BarChart,
        title = "Wrapped stats card",
        subtitle = "Your listening stats as a shareable card",
    ) {
        Button(onClick = onOpenWrapped, modifier = Modifier.fillMaxWidth()) {
            Text("Open my Wrapped")
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Top songs, artists and listening time from your real history, " +
                "with a share card at the end.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun LosslessDownloadNote(viewModel: R2ExtrasViewModel) {
    val settings by viewModel.premiumSettings.collectAsStateWithLifecycle()
    val best = (settings?.downloadQuality ?: 0) >= 27
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "Lossless download (best source)",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                if (best) {
                    "On - downloads ask for the best file (up to 24-bit/192 kHz). " +
                        "If a song's source is only lossy, that file downloads as-is - never relabelled lossless."
                } else {
                    "Off - turn on to download the best file the source has (up to 24-bit/192 kHz)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = best,
            onCheckedChange = { if (it) viewModel.setBestDownloadQuality() else viewModel.setDownloadKbps(320) },
        )
    }
}

