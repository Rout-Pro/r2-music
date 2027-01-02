package com.lastwave.app.ui.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lastwave.app.R
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lastwave.app.data.feed.FeedQuickTile
import com.lastwave.app.data.generate.GeneratedTrack
import com.lastwave.app.ui.common.ArtworkImage
import com.lastwave.app.ui.common.ExpressiveGroupTrackRow
import com.lastwave.app.ui.common.groupPositionFor
import com.lastwave.app.ui.player.PlayingWaveBars
import com.lastwave.app.ui.playlist.checkAudioPermission
import com.lastwave.app.ui.playlist.requiredAudioPermission

/**
 * Offline home in the exact online Home layout: the same hero card, quick
 * access tiles, shelf cards and track rows, filled with device songs and
 * their covers instead of online shelves. The floating header, dock and
 * droplet live outside this branch and never change. When the network
 * returns the online feed takes over again; playback is never touched.
 */
@Composable
internal fun OfflineHomeContent(
    tracks: List<GeneratedTrack>,
    topInset: androidx.compose.ui.unit.Dp,
    currentTitle: String?,
    currentArtist: String?,
    isPlaying: Boolean,
    onPlayTrack: (Int) -> Unit,
    onPlayAll: (Boolean) -> Unit,
    onOpenDeviceSongs: () -> Unit,
    onOpenDownloads: () -> Unit,
    onPermissionGranted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var hasAudioPermission by remember { mutableStateOf(checkAudioPermission(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasAudioPermission = granted || checkAudioPermission(context)
        if (hasAudioPermission) onPermissionGranted()
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAudioPermission = checkAudioPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val listState = rememberLazyListState()
    val firstCover = remember(tracks) {
        tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
    }
    val quickTiles = remember(tracks.size, firstCover) {
        listOf(
            FeedQuickTile(
                title = "Device Songs",
                subtitle = if (tracks.isNotEmpty()) "${tracks.size} songs on this device" else "Music stored on this phone",
                artworkUrl = firstCover,
                collection = "device_songs",
            ),
            FeedQuickTile(
                title = "Downloads",
                subtitle = "Downloaded songs, no internet needed",
                collection = "downloads",
            ),
        )
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            bottom = com.lastwave.app.ui.shell.FloatingNavDefaults.contentBottomPadding(),
            top = 8.dp + topInset,
        ),
        verticalArrangement = Arrangement.Top,
    ) {
        item(key = "offline_hero", contentType = "infinite_radio") {
            InfiniteRadioHero(
                quickPicks = emptyList(),
                onPlay = { onPlayAll(false) },
                title = "Device Songs",
                subtitle = if (tracks.isNotEmpty()) {
                    "You're offline. ${tracks.size} songs on this phone are ready to play."
                } else {
                    "You're offline. Songs stored on this phone will appear here."
                },
                heroArtOverride = firstCover,
                playEnabled = tracks.isNotEmpty(),
            )
        }

        if (!hasAudioPermission) {
            item(key = "offline_permission", contentType = "shelf") {
                HomeContainerSection(shape = RoundedCornerShape(0.dp)) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "Allow access to your music",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "R2 Music needs permission to show and play songs stored on this phone. Your music stays on your device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                runCatching { permissionLauncher.launch(requiredAudioPermission()) }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier.height(44.dp),
                        ) {
                            Text("Allow access", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item(key = "offline_quick_tiles", contentType = "quick_tiles") {
            HomeContainerSection(shape = RoundedCornerShape(0.dp)) {
                FeedSectionHeader(
                    title = "Quick Access",
                    subtitle = "Works without internet",
                )
                Spacer(Modifier.height(12.dp))
                QuickTilesGrid(
                    tiles = quickTiles,
                    onTileClick = { tile ->
                        if (tile.collection == "downloads") onOpenDownloads() else onOpenDeviceSongs()
                    },
                )
                Spacer(Modifier.height(14.dp))
            }
        }

        if (tracks.isNotEmpty()) {
            item(key = "offline_shelf", contentType = "shelf") {
                HomeContainerSection(shape = RoundedCornerShape(0.dp)) {
                    FeedSectionHeader(
                        title = "On This Device",
                        subtitle = "Your songs, with covers",
                        onShuffleClick = { onPlayAll(true) },
                    )
                    FeedMediaRow(
                        content = {
                            itemsIndexed(
                                tracks.take(12),
                                key = { index, track -> "offline_card_${track.url}_$index" },
                                contentType = { _, _ -> "feed_shelf_card" },
                            ) { index, track ->
                                FeedMediaCard(
                                    title = track.name,
                                    subtitle = track.artist,
                                    artworkUrl = track.artworkUrl,
                                    fallbackIcon = Icons.Rounded.Album,
                                    badgeText = "DEVICE",
                                    onClick = { onPlayTrack(index) },
                                    onPlayClick = { onPlayTrack(index) },
                                )
                            }
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                }
            }

            item(key = "offline_all_header", contentType = "shelf") {
                HomeContainerSection(
                    shape = RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                ) {
                    FeedSectionHeader(
                        title = "All Device Songs",
                        subtitle = "${tracks.size} songs",
                        onShuffleClick = { onPlayAll(true) },
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }

            itemsIndexed(
                tracks,
                key = { index, track -> "offline_track_${track.url}_$index" },
                contentType = { _, _ -> "music_track" },
            ) { index, track ->
                val isCurrent = track.name == currentTitle && track.artist == currentArtist
                ExpressiveGroupTrackRow(
                    title = track.name,
                    isExplicit = track.isExplicit,
                    subtitle = track.artist,
                    position = groupPositionFor(index, tracks.size),
                    isPlaying = isCurrent,
                    onClick = { onPlayTrack(index) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 1.5.dp),
                    leading = {
                        Box(Modifier.size(48.dp)) {
                            ArtworkImage(
                                zenKanjiFallback = true,
                                name = track.name,
                                artist = track.artist,
                                embeddedUrl = track.artworkUrl,
                                fallbackIcon = Icons.Rounded.MusicNote,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                            )
                            if (isCurrent && isPlaying) {
                                PlayingWaveBars(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(2.dp)
                                        .size(24.dp, 18.dp),
                                )
                            }
                        }
                    },
                )
            }
        } else if (hasAudioPermission) {
            item(key = "offline_empty", contentType = "shelf") {
                HomeContainerSection(
                    shape = RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = 28.dp, bottomEnd = 28.dp),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            "No songs found on this device yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "Open Device Songs to scan your folders, or play your downloaded songs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onOpenDeviceSongs,
                            shape = CircleShape,
                            modifier = Modifier.height(44.dp),
                        ) {
                            Text("Open Device Songs", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        item(key = "offline_footer", contentType = "feed_footer") {
            Spacer(Modifier.height(16.dp))
        }
    }
}
