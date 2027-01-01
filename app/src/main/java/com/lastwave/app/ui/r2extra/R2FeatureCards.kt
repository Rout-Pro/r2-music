package com.lastwave.app.ui.r2extra

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DataSaverOn
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun DataSaverCard(viewModel: R2ExtrasViewModel) {
    val enabled by viewModel.dataSaverMode.collectAsStateWithLifecycle()
    ExtrasCard(
        icon = Icons.Rounded.DataSaverOn,
        title = "Data saver mode",
        subtitle = "Streams at 96 kbps and stops canvas videos to save mobile data",
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (enabled) "On - low data streaming" else "Off - full quality streaming",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = enabled, onCheckedChange = viewModel::setDataSaverMode)
        }
    }
}

@Composable
internal fun VolumeGestureCard(viewModel: R2ExtrasViewModel) {
    val enabled by viewModel.volumeGestureEnabled.collectAsStateWithLifecycle()
    ExtrasCard(
        icon = Icons.Rounded.VolumeUp,
        title = "Volume gesture",
        subtitle = "Swipe up or down on the right edge of the player to change volume",
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (enabled) "On - edge swipe controls volume" else "Off",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = enabled, onCheckedChange = viewModel::setVolumeGestureEnabled)
        }
    }
}

@Composable
internal fun SmartPlaylistCard(viewModel: R2ExtrasViewModel) {
    val state by viewModel.smartPlaylist.collectAsStateWithLifecycle()
    ExtrasCard(
        icon = Icons.Rounded.LibraryMusic,
        title = "Smart playlist",
        subtitle = "Auto-builds a playlist from your most played songs",
    ) {
        when (val s = state) {
            is R2ExtrasViewModel.SmartPlaylistState.Working -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(
                        progress = { if (s.total == 0) 0f else s.done.toFloat() / s.total },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Matching your top songs online... ${s.done} of ${s.total}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            is R2ExtrasViewModel.SmartPlaylistState.Done -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Done - ${s.trackCount} songs saved as \"Smart Playlist - Most Played\" " +
                            "in the Playlists tab. Generate again anytime to refresh it.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = viewModel::generateSmartPlaylist,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Refresh smart playlist") }
                }
            }
            is R2ExtrasViewModel.SmartPlaylistState.Failed -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.message, style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = viewModel::generateSmartPlaylist,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Try again") }
                }
            }
            R2ExtrasViewModel.SmartPlaylistState.Idle -> {
                Button(
                    onClick = viewModel::generateSmartPlaylist,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Generate smart playlist") }
            }
        }
    }
}

@Composable
internal fun HistoryCalendarCard(viewModel: R2ExtrasViewModel) {
    val days by viewModel.calendarDays.collectAsStateWithLifecycle()
    val loaded by viewModel.calendarLoaded.collectAsStateWithLifecycle()
    var expanded by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf<LocalDate?>(null) }

    LaunchedEffect(expanded) { if (expanded && !loaded) viewModel.loadCalendar() }

    ExtrasCard(
        icon = Icons.Rounded.CalendarMonth,
        title = "Listening history calendar",
        subtitle = "See which days you listened, and what played",
    ) {
        Button(
            onClick = { expanded = !expanded },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (expanded) "Hide calendar" else "Open calendar") }

        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column {
                Spacer(Modifier.height(14.dp))
                if (!loaded) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(28.dp))
                    }
                } else {
                    val byDate = remember(days) { days.associateBy { it.date } }
                    val maxCount = remember(days) { days.maxOfOrNull { it.songs.size } ?: 1 }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(onClick = { month = month.minusMonths(1) }) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month")
                        }
                        Text(
                            month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        IconButton(
                            onClick = { month = month.plusMonths(1) },
                            enabled = month < YearMonth.now(),
                        ) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month")
                        }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        listOf("S", "M", "T", "W", "T", "F", "S").forEach { label ->
                            Text(
                                label,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val firstDay = month.atDay(1)
                    val leadBlanks = firstDay.dayOfWeek.value % 7 // Sunday-first
                    val cells = leadBlanks + month.lengthOfMonth()
                    val rows = (cells + 6) / 7
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (row in 0 until rows) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                for (col in 0 until 7) {
                                    val dayNumber = row * 7 + col - leadBlanks + 1
                                    if (dayNumber !in 1..month.lengthOfMonth()) {
                                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                                    } else {
                                        val date = month.atDay(dayNumber)
                                        val count = byDate[date]?.songs?.size ?: 0
                                        val heat = if (count == 0) 0f
                                        else 0.25f + 0.75f * (count.toFloat() / maxCount)
                                        val isSelected = selected == date
                                        Box(
                                            Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSelected -> MaterialTheme.colorScheme.primary
                                                        count > 0 -> MaterialTheme.colorScheme.primary
                                                            .copy(alpha = heat * 0.55f)
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                            .copy(alpha = 0.05f)
                                                    },
                                                )
                                                .clickable { selected = date },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                dayNumber.toString(),
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    val selectedDay = selected?.let { byDate[it] }
                    Spacer(Modifier.height(12.dp))
                    when {
                        selected == null -> Text(
                            "Tap a day to see what played. Darker days had more listening.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        selectedDay == null -> Text(
                            "No listening recorded on ${selected!!.format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH))}.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        else -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${selectedDay.songs.size} plays on " +
                                    selectedDay.date.format(
                                        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH),
                                    ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            selectedDay.songs.take(12).forEach { song ->
                                Text(
                                    song,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (selectedDay.songs.size > 12) {
                                Text(
                                    "and ${selectedDay.songs.size - 12} more",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CarModeCard(onOpen: () -> Unit) {
    ExtrasCard(
        icon = Icons.Rounded.DirectionsCar,
        title = "Car mode",
        subtitle = "Huge buttons and big artwork for driving, screen stays on",
    ) {
        Button(
            onClick = onOpen,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Open car mode") }
    }
}

@Composable
internal fun GlassWidgetCard() {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun pinWidget(providerClass: Class<*>, label: String) {
        val manager = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context, providerClass)
        val requested = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.isRequestPinAppWidgetSupported &&
            runCatching { manager.requestPinAppWidget(provider, null, null) }
                .getOrDefault(false)
        if (!requested) {
            Toast.makeText(
                context,
                "Home screen long-press karo, Widgets tap karo, R2 Music ka $label widget chuno",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    ExtrasCard(
        icon = Icons.Rounded.Widgets,
        title = "Widget Pro",
        subtitle = "Glass, Strip, Circular, Library aur Lyrics - 5 home-screen widgets",
    ) {
        val widgets = listOf(
            "Glass widget" to com.lastwave.app.widget.wave.WaveGlassWidgetProvider::class.java,
            "Strip widget" to com.lastwave.app.widget.wave.WaveStripWidgetProvider::class.java,
            "Circular widget" to com.lastwave.app.widget.wave.WaveCircularWidgetProvider::class.java,
            "Library widget" to com.lastwave.app.widget.wave.WaveLibraryWidgetProvider::class.java,
            "Lyrics widget" to com.lastwave.app.widget.wave.WaveLyricsWidgetProvider::class.java,
        )
        widgets.forEachIndexed { index, (label, providerClass) ->
            if (index == 0) {
                Button(
                    onClick = { pinWidget(providerClass, label) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Add $label") }
            } else {
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedButton(
                    onClick = { pinWidget(providerClass, label) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Add $label") }
            }
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedButton(
            onClick = {
                scope.launch {
                    runCatching {
                        com.lastwave.app.widget.wave.WaveWidgetUpdater.refresh(context)
                    }
                }
                Toast.makeText(context, "Widgets refresh ho gaye", Toast.LENGTH_SHORT).show()
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Widgets refresh karo") }
        Spacer(Modifier.height(8.dp))
        Text(
            "Har widget gaana, cover aur play/pause home screen se chalata hai. " +
                "Kuch launchers direct add nahi karne dete - tab upar wala lamba " +
                "tareeka (long-press, Widgets) kaam karega. Widget ka size launcher " +
                "mein kheench ke badal sakte ho.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun VoicePlayCard() {
    ExtrasCard(
        icon = Icons.Rounded.Mic,
        title = "Voice play command",
        subtitle = "Say it, R2 Music plays it",
    ) {
        Text(
            "Open the Search tab, tap the mic, and say \"play\" plus the song name " +
                "(for example: \"play Kesariya\"), or the song name plus \"bajao\". " +
                "The top match starts playing right away. Saying just a song name " +
                "runs a normal voice search.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun LockscreenArtworkCard() {
    ExtrasCard(
        icon = Icons.Rounded.Wallpaper,
        title = "Lock screen artwork",
        subtitle = "Big song cover on the lock screen",
    ) {
        Text(
            "While music plays, the song cover is sent to Android at the largest " +
                "size the system accepts, so the lock screen and notification show " +
                "the big artwork automatically. Nothing to turn on - just play a " +
                "song and lock the phone. How large it renders depends on your " +
                "phone's lock screen style.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun SongPosterCard() {
    ExtrasCard(
        icon = Icons.Rounded.Share,
        title = "Song poster share card",
        subtitle = "Share the playing song as a poster",
    ) {
        Text(
            "Open the full player, tap the three-dot menu, and choose the share " +
                "card option to send a poster of the song - cover, title and " +
                "artist - to WhatsApp, Instagram or anywhere else. Lyrics can be " +
                "shared as a poster too from the lyrics screen.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun BassConcertCard() {
    ExtrasCard(
        icon = Icons.Rounded.GraphicEq,
        title = "Bass boost and Concert Hall",
        subtitle = "One-tap sound pills in the player",
    ) {
        Text(
            "Open the full player and tap the audio controls (tune icon). The " +
                "\"Bass Boost\" and \"Concert Hall\" pills at the top switch the " +
                "sound instantly; tap again to return to flat. The full Mixer " +
                "with vocals, bass, reverb, echo and 3D/8D/16D is in the same sheet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
