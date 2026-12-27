package com.lastwave.app.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lastwave.app.R
import com.lastwave.app.data.local.MiscSettings
import com.lastwave.app.ui.common.glassCard
import kotlin.math.roundToInt

/**
 * Settings -> Now Playing -> Floating Island customization: size, position
 * (left/right, up/down) and the show-over-other-apps overlay. The same
 * values drive the in-app island and the background overlay island.
 */
@Composable
internal fun IslandCustomizeSection(
    misc: MiscSettings,
    viewModel: SettingsViewModel,
) {
    val context = LocalContext.current
    var canDrawOverlays by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    // Re-check the grant when returning from the system settings screen.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(stringResource(R.string.settings_island_customize))
        IslandPreview(misc)
        SettingsGroup(rowCount = 6) { index, position ->
            when (index) {
                0 -> SettingsToggleCard(
                    icon = Icons.Rounded.Layers,
                    iconContainer = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    title = stringResource(R.string.settings_island_overlay),
                    subtitle = stringResource(
                        when {
                            !misc.islandOverlayEnabled -> R.string.settings_island_overlay_off
                            canDrawOverlays -> R.string.settings_island_overlay_on
                            else -> R.string.settings_island_overlay_no_permission
                        },
                    ),
                    checked = misc.islandOverlayEnabled,
                    onCheckedChange = viewModel::setIslandOverlayEnabled,
                    position = position,
                )
                1 -> SettingsActionCard(
                    icon = if (canDrawOverlays) Icons.Rounded.CheckCircle else Icons.Rounded.Layers,
                    iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = stringResource(
                        if (canDrawOverlays) {
                            R.string.settings_island_overlay_permission_granted
                        } else {
                            R.string.settings_island_overlay_permission
                        },
                    ),
                    subtitle = stringResource(
                        if (canDrawOverlays) {
                            R.string.settings_island_overlay_permission_granted_sub
                        } else {
                            R.string.settings_island_overlay_permission_sub
                        },
                    ),
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                ),
                            )
                        }.onFailure {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                                )
                            }
                        }
                    },
                    position = position,
                )
                2 -> IslandSliderCard(
                    title = stringResource(R.string.settings_island_size),
                    valueLabel = "${(misc.floatingIslandScale * 100).roundToInt()}%",
                    value = misc.floatingIslandScale,
                    valueRange = 0.7f..1.4f,
                    onValueChange = viewModel::setFloatingIslandScale,
                    position = position,
                )
                3 -> IslandSliderCard(
                    title = stringResource(R.string.settings_island_position_x),
                    valueLabel = when {
                        misc.floatingIslandOffsetXDp < -1f ->
                            stringResource(
                                R.string.settings_island_position_left,
                                (-misc.floatingIslandOffsetXDp).roundToInt(),
                            )
                        misc.floatingIslandOffsetXDp > 1f ->
                            stringResource(
                                R.string.settings_island_position_right,
                                misc.floatingIslandOffsetXDp.roundToInt(),
                            )
                        else -> stringResource(R.string.settings_island_position_centre)
                    },
                    value = misc.floatingIslandOffsetXDp,
                    valueRange = -160f..160f,
                    onValueChange = viewModel::setFloatingIslandOffsetXDp,
                    position = position,
                )
                4 -> IslandSliderCard(
                    title = stringResource(R.string.settings_island_position_y),
                    valueLabel = stringResource(
                        R.string.settings_island_position_down,
                        misc.floatingIslandOffsetYDp.roundToInt(),
                    ),
                    value = misc.floatingIslandOffsetYDp,
                    valueRange = -12f..320f,
                    onValueChange = viewModel::setFloatingIslandOffsetYDp,
                    position = position,
                )
                else -> SettingsActionCard(
                    icon = Icons.Rounded.RestartAlt,
                    iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                    title = stringResource(R.string.settings_island_reset),
                    subtitle = stringResource(R.string.settings_island_reset_sub),
                    onClick = viewModel::resetFloatingIslandCustomization,
                    position = position,
                )
            }
        }
    }
}

/** Live size/position preview of the pill at the chosen customization. */
@Composable
private fun IslandPreview(misc: MiscSettings) {
    val shape = RoundedCornerShape(24.dp)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .glassCard(shape, MaterialTheme.colorScheme.surfaceContainer, backdropBlur = false)
            .clip(shape),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(104.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            // Camera / punch-hole marker the island anchors around.
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)),
            )
            val scale = misc.floatingIslandScale.coerceIn(0.7f, 1.4f)
            Row(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .offset(
                        x = misc.floatingIslandOffsetXDp.dp,
                        // Preview compresses the vertical travel so the pill
                        // stays in the card at large offsets.
                        y = (misc.floatingIslandOffsetYDp / 4f).coerceIn(-3f, 52f).dp,
                    )
                    .width((196f * scale).dp)
                    .height((38f * scale).dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xE60A0A0E))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size((18f * scale).dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = stringResource(R.string.app_name),
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = (12f * scale).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    Icons.Rounded.BubbleChart,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.size((16f * scale).dp),
                )
            }
            Text(
                text = stringResource(R.string.settings_island_preview),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun IslandSliderCard(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    position: GroupPosition,
) {
    val shape = groupShape(position)
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .glassCard(shape, MaterialTheme.colorScheme.surfaceContainer, backdropBlur = false)
            .clip(shape),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    valueLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
                onValueChange = onValueChange,
                valueRange = valueRange,
            )
        }
    }
}
