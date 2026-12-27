package com.lastwave.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lastwave.app.R
import com.lastwave.app.data.local.MiscSettings

/**
 * Settings -> Playback extras: island lyrics, shake-to-next, earphone
 * button action and per-song fade in/out.
 */
@Composable
internal fun PlaybackExtrasSection(
    misc: MiscSettings,
    viewModel: SettingsViewModel,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(stringResource(R.string.settings_playback_extras))
        SettingsGroup(rowCount = 4) { index, position ->
            when (index) {
                0 -> SettingsToggleCard(
                    icon = Icons.Rounded.Lyrics,
                    iconContainer = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    title = stringResource(R.string.settings_island_lyrics),
                    subtitle = stringResource(R.string.settings_island_lyrics_sub),
                    checked = misc.islandLyricsEnabled,
                    onCheckedChange = viewModel::setIslandLyricsEnabled,
                    position = position,
                )
                1 -> SettingsToggleCard(
                    icon = Icons.Rounded.Vibration,
                    iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                    iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                    title = stringResource(R.string.settings_shake_next),
                    subtitle = stringResource(R.string.settings_shake_next_sub),
                    checked = misc.shakeNextEnabled,
                    onCheckedChange = viewModel::setShakeNextEnabled,
                    position = position,
                )
                2 -> SettingsActionCard(
                    icon = Icons.Rounded.Headphones,
                    iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                    iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                    title = stringResource(R.string.settings_headset_button),
                    subtitle = stringResource(
                        when (misc.headsetButtonAction) {
                            1 -> R.string.settings_headset_button_next
                            2 -> R.string.settings_headset_button_like
                            else -> R.string.settings_headset_button_play_pause
                        },
                    ),
                    onClick = {
                        viewModel.setHeadsetButtonAction(
                            (misc.headsetButtonAction + 1) % 3,
                        )
                    },
                    position = position,
                )
                else -> SettingsToggleCard(
                    icon = Icons.Rounded.VolumeDown,
                    iconContainer = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                    title = stringResource(R.string.settings_song_fade),
                    subtitle = stringResource(R.string.settings_song_fade_sub),
                    checked = misc.songFadeEnabled,
                    onCheckedChange = viewModel::setSongFadeEnabled,
                    position = position,
                )
            }
        }
    }
}
