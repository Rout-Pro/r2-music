@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.lastwave.app.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lastwave.app.playback.R2FxSettings
import com.lastwave.app.playback.R2MotionEffect
import com.lastwave.app.playback.R2SpatialMode
import kotlin.math.roundToInt

/** Light-blue accent from the approved R2 Music preview. */
private val R2Accent = Color(0xFFA8C7FA)
private val R2OnAccent = Color(0xFF0B1F3A)

private val R2Presets = listOf("Flat", "Bass Boost", "Vocal", "Concert", "Night", "Party")

@Composable
internal fun R2FxSheet(
    onDismiss: () -> Unit,
    onOpenEqualizer: () -> Unit,
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { R2FxSettings.init(context) }
    val fx by R2FxSettings.state.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp),
            ) {}
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            R2FxHeader(
                icon = Icons.Rounded.Tune,
                title = "Mixer",
                subtitle = "Vocals, bass, reverb and stereo width",
                onDismiss = onDismiss,
            )

            // Presets
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                R2Presets.forEach { preset ->
                    R2FxChip(
                        label = preset,
                        selected = fx.preset == preset,
                        onClick = { R2FxSettings.applyPreset(preset) },
                    )
                }
                if (fx.preset == "Custom") {
                    R2FxChip(label = "Custom", selected = true, onClick = {})
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    R2FxSlider(
                        label = "Vocals",
                        value = fx.vocals,
                        valueRange = 0f..1f,
                        note = "Lower = karaoke-style vocal reduction",
                    ) { v -> R2FxSettings.update { it.copy(vocals = v, preset = "Custom") } }
                    R2FxSlider(
                        label = "Bass",
                        value = fx.bass,
                        valueRange = -1f..1f,
                        signed = true,
                    ) { v -> R2FxSettings.update { it.copy(bass = v, preset = "Custom") } }
                    R2FxSlider(
                        label = "Treble",
                        value = fx.treble,
                        valueRange = -1f..1f,
                        signed = true,
                    ) { v -> R2FxSettings.update { it.copy(treble = v, preset = "Custom") } }
                    R2FxSlider(
                        label = "Reverb",
                        value = fx.reverb,
                        valueRange = 0f..1f,
                    ) { v -> R2FxSettings.update { it.copy(reverb = v, preset = "Custom") } }
                    R2FxSlider(
                        label = "Echo",
                        value = fx.echo,
                        valueRange = 0f..1f,
                    ) { v -> R2FxSettings.update { it.copy(echo = v, preset = "Custom") } }
                    R2FxSlider(
                        label = "Width",
                        value = fx.width,
                        valueRange = 0f..1f,
                    ) { v -> R2FxSettings.update { it.copy(width = v, preset = "Custom") } }
                }
            }

            // Existing 15-band equalizer
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onOpenEqualizer),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = R2Accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Equalizer",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "15-band graphic equalizer",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            R2FxHeader(
                icon = Icons.Rounded.Headphones,
                title = "Spatial Audio",
                subtitle = "Best with headphones",
                onDismiss = null,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                R2SpatialMode.entries.forEach { mode ->
                    R2FxChip(
                        label = mode.label,
                        selected = fx.spatialMode == mode,
                        onClick = {
                            R2FxSettings.update { it.copy(spatialMode = mode, preset = "Custom") }
                        },
                    )
                }
            }

            Text(
                text = when (fx.spatialMode) {
                    R2SpatialMode.OFF -> "Spatial audio is off. Pick 3D, 8D or 16D to move the sound around you."
                    R2SpatialMode.D3 -> "3D places the music on a wide stage in front of you."
                    R2SpatialMode.D8 -> "8D makes the music circle slowly around your head."
                    R2SpatialMode.D16 -> "16D moves the music fast in many directions for a stronger effect."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(
                text = "Motion effect",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                R2MotionEffect.entries.forEach { effect ->
                    R2FxChip(
                        label = effect.label,
                        selected = fx.motionEffect == effect,
                        onClick = {
                            R2FxSettings.update { it.copy(motionEffect = effect, preset = "Custom") }
                        },
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    R2FxSlider(
                        label = "Speed",
                        value = fx.speed,
                        valueRange = 0f..1f,
                    ) { v -> R2FxSettings.update { it.copy(speed = v, preset = "Custom") } }
                    R2FxSlider(
                        label = "Intensity",
                        value = fx.intensity,
                        valueRange = 0f..1f,
                    ) { v -> R2FxSettings.update { it.copy(intensity = v, preset = "Custom") } }
                    R2FxSlider(
                        label = "Reverb",
                        value = fx.spatialReverb,
                        valueRange = 0f..1f,
                    ) { v -> R2FxSettings.update { it.copy(spatialReverb = v, preset = "Custom") } }
                }
            }

            OutlinedButton(
                onClick = {
                    R2FxSettings.applyPreset("Flat")
                    R2FxSettings.update {
                        it.copy(spatialMode = R2SpatialMode.OFF, preset = "Flat")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(text = "Reset mixer & spatial")
            }
        }
    }
}

@Composable
private fun R2FxHeader(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onDismiss: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(R2Accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = R2Accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (onDismiss != null) {
            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun R2FxChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Surface(
        shape = shape,
        color = if (selected) R2Accent
        else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
        contentColor = if (selected) R2OnAccent else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun R2FxSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    note: String? = null,
    signed: Boolean = false,
    onValueChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (note != null) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = R2Accent.copy(alpha = 0.16f),
            ) {
                val percent = (value * 100).roundToInt()
                Text(
                    text = if (signed && percent > 0) "+$percent%" else "$percent%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = R2Accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = R2Accent,
                activeTrackColor = R2Accent,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
