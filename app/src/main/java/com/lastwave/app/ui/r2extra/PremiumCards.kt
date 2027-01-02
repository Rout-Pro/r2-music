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
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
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
    var arc by remember { mutableStateOf("build") }
    var mixTransitions by remember { mutableStateOf(true) }
    ExtrasCard(
        icon = Icons.Rounded.AutoAwesome,
        title = "AI DJ Pro - mood mix",
        subtitle = "Mood samajh ke gaane mix kare, energy arc ke saath",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val arcs = listOf(
                "build" to "Warm-up to peak",
                "steady" to "Steady",
                "winddown" to "Peak to calm",
            )
            GlassTabSwitch(
                items = arcs.map { GlassTabItem(it.second) },
                selectedIndex = arcs.indexOfFirst { it.first == arc }.coerceAtLeast(0),
                onSelect = { arc = arcs[it].first },
                modifier = Modifier.fillMaxWidth(),
            )
            PremiumToggleRow(
                label = "DJ mix transitions (beat-match blend)",
                checked = mixTransitions,
                onCheckedChange = { mixTransitions = it },
            )
            moods.chunked(3).forEach { row ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { (mood, query) ->
                        Button(
                            onClick = { viewModel.startDjMoodMix(mood, query, arc, mixTransitions) },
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
                        "Mood + your top artists, ordered by the energy arc. Energy is judged " +
                            "from song wording and your taste, not audio analysis."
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
    var tintHue by remember { mutableFloatStateOf(viewModel.glassTintHue()) }
    ExtrasCard(
        icon = Icons.Rounded.Diamond,
        title = "Glass Theme Studio",
        subtitle = "Apna glass rang khud banao - White/Dark/Auto base waisa hi",
    ) {
        GlassTabSwitch(
            items = styles.map { GlassTabItem(it.second) },
            selectedIndex = styles.indexOfFirst { it.first == style }.coerceAtLeast(0),
            onSelect = { index -> viewModel.setGlassTheme(styles[index].first) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Custom glass tint",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(8.dp))
        TintSwatchRow(selectedHue = tintHue) { hue ->
            tintHue = hue
            viewModel.setGlassTint(hue)
        }
        Slider(
            value = tintHue,
            onValueChange = { tintHue = it },
            onValueChangeFinished = { viewModel.setGlassTint(tintHue) },
            valueRange = 0f..360f,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Pick a colour or slide for any shade in between. Only the glass " +
                "accent changes; your White/Dark/Auto base and the liquid glass " +
                "material stay exactly as they are. Default returns to the " +
                "dynamic wallpaper accent.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun HeadTrackingSpatialCard(viewModel: R2ExtrasViewModel) {
    val settings by viewModel.premiumSettings.collectAsStateWithLifecycle()
    val enabled = settings?.headTrackingSpatialEnabled == true
    val context = LocalContext.current
    LaunchedEffect(Unit) { com.lastwave.app.playback.R2FxSettings.init(context) }
    val fx by com.lastwave.app.playback.R2FxSettings.state.collectAsStateWithLifecycle()
    ExtrasCard(
        icon = Icons.Rounded.SurroundSound,
        title = "3D Spatial Pro",
        subtitle = "Place the sound anywhere: corners, centre, bass left or right",
    ) {
        val modes = com.lastwave.app.playback.R2SpatialMode.entries
        GlassTabSwitch(
            items = modes.map { GlassTabItem(it.label) },
            selectedIndex = modes.indexOf(fx.spatialMode).coerceAtLeast(0),
            onSelect = { viewModel.setSpatialPro(modes[it]) },
            modifier = Modifier.fillMaxWidth(),
        )
        if (fx.spatialMode != com.lastwave.app.playback.R2SpatialMode.OFF) {
            Spacer(Modifier.height(6.dp))
            ProSliderRow("Orbit speed", fx.speed, "${(fx.speed * 100).toInt()}%") {
                viewModel.setSpatialPro(fx.spatialMode, speed = it)
            }
            ProSliderRow("Depth", fx.intensity, "${(fx.intensity * 100).toInt()}%") {
                viewModel.setSpatialPro(fx.spatialMode, intensity = it)
            }
            val rooms = listOf(
                com.lastwave.app.playback.R2MotionEffect.ORBIT to "Orbit",
                com.lastwave.app.playback.R2MotionEffect.CATHEDRAL to "Cathedral",
                com.lastwave.app.playback.R2MotionEffect.CONCERT_HALL to "Concert Hall",
                com.lastwave.app.playback.R2MotionEffect.RAIN_ROOM to "Rain Room",
            )
            GlassTabSwitch(
                items = rooms.map { GlassTabItem(it.second) },
                selectedIndex = rooms.indexOfFirst { it.first == fx.motionEffect }.coerceAtLeast(0),
                onSelect = { viewModel.setSpatialPro(fx.spatialMode, effect = rooms[it].first) },
                scrollable = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Position presets",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        val presets = com.lastwave.app.playback.R2_SPATIAL_PRESETS
        GlassTabSwitch(
            items = presets.map { GlassTabItem(it.name) },
            selectedIndex = presets.indexOfFirst { it.name == fx.spatialPreset },
            onSelect = { com.lastwave.app.playback.R2FxSettings.applySpatialPreset(presets[it].name) },
            scrollable = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Sound position",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        com.lastwave.app.ui.common.SpatialPositionPad(
            x = fx.spatialX,
            y = fx.spatialY,
            onPositionChange = { nx, ny ->
                com.lastwave.app.playback.R2FxSettings.update {
                    it.copy(spatialX = nx, spatialY = ny, spatialPreset = "Custom", preset = "Custom")
                }
            },
        )
        Spacer(Modifier.height(6.dp))
        ProSliderRow(
            "Bass position",
            fx.bassPosition,
            when {
                fx.bassPosition < -0.05f -> "L ${(-fx.bassPosition * 100).toInt()}"
                fx.bassPosition > 0.05f -> "R ${(fx.bassPosition * 100).toInt()}"
                else -> "Center"
            },
            valueRange = -1f..1f,
        ) { v ->
            com.lastwave.app.playback.R2FxSettings.update {
                it.copy(bassPosition = v, spatialPreset = "Custom", preset = "Custom")
            }
        }
        ProSliderRow("Distance", fx.spatialDistance, "${(fx.spatialDistance * 100).toInt()}%") { v ->
            com.lastwave.app.playback.R2FxSettings.update {
                it.copy(spatialDistance = v, spatialPreset = "Custom", preset = "Custom")
            }
        }
        ProSliderRow("Motion range", fx.motionRange, "${(fx.motionRange * 100).toInt()}%") { v ->
            com.lastwave.app.playback.R2FxSettings.update {
                it.copy(motionRange = v, spatialPreset = "Custom", preset = "Custom")
            }
        }
        Button(
            onClick = {
                com.lastwave.app.playback.R2FxSettings.update {
                    it.copy(
                        spatialX = 0f, spatialY = 0f, bassPosition = 0f,
                        spatialDistance = 0f, motionRange = 1f,
                        spatialPreset = "Custom", preset = "Custom",
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Reset position to centre") }
        Spacer(Modifier.height(8.dp))
        PremiumToggleRow(
            label = if (enabled) "Head-tracking on - turn the phone, stage holds"
            else "Head-tracking (phone rotation)",
            checked = enabled,
            onCheckedChange = viewModel::setHeadTrackingSpatial,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Drag the dot to place the sound in any corner or the centre; " +
                "the orbit travels around that position, and bass can sit left " +
                "or right on its own. Head-tracking uses the phone's rotation " +
                "sensor to hold the stage as you turn; it tracks the phone, not " +
                "earbud head movement. Honest limit: direction is a DSP " +
                "approximation, best on headphones - a phone speaker cannot " +
                "place sound in true 3D. Same controls live in the player Mixer.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SmartEqAutoCard(viewModel: R2ExtrasViewModel) {
    val settings by viewModel.premiumSettings.collectAsStateWithLifecycle()
    val enabled = settings?.smartEqAutoEnabled == true
    val context = LocalContext.current
    var profile by remember { mutableStateOf(if (enabled) "auto" else "earbuds") }
    ExtrasCard(
        icon = Icons.Rounded.Tune,
        title = "Headphone Tuning",
        subtitle = "Tuned for your output - ${currentOutputLabel(context)}",
    ) {
        val profiles = listOf(
            "auto" to "Auto",
            "earbuds" to "Earbuds",
            "wired" to "Wired",
            "dac" to "USB DAC",
            "speaker" to "Speaker",
        )
        GlassTabSwitch(
            items = profiles.map { GlassTabItem(it.second) },
            selectedIndex = profiles.indexOfFirst { it.first == profile }.coerceAtLeast(0),
            onSelect = { index ->
                profile = profiles[index].first
                viewModel.setHeadphoneProfile(profile)
            },
            scrollable = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        PremiumToggleRow(
            label = if (enabled) "Smart EQ auto on - profile follows the device"
            else "Smart EQ auto off - manual profile above",
            checked = enabled,
            onCheckedChange = { value ->
                if (value) profile = "auto"
                viewModel.setSmartEqAuto(value)
            },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Each profile sets the clarity curve for that output plus a gentle " +
                "bass/treble/width recipe in the Mixer (DAC stays flat/reference). " +
                "Auto switches when you connect or disconnect earbuds. Honest limit: " +
                "profiles are tuned by output type, not measured for your exact " +
                "earphone model - AutoEQ in the Mixer covers named models.",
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
        title = "Wrapped Film",
        subtitle = "Saal ka sunna, film jaisa - auto-playing story slides",
    ) {
        Button(onClick = onOpenWrapped, modifier = Modifier.fillMaxWidth()) {
            Text("Play my Wrapped Film")
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Your year as a film: story slides auto-play with your top songs, " +
                "artists and listening time from real history. Tap right/left to " +
                "move, hold to pause, share card at the end.",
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

