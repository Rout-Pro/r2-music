package com.lastwave.app.ui.r2extra

import android.content.Context
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lastwave.app.playback.R2FxSettings
import java.util.Locale

/** Flagship pack v2.6.8. Offline AI Mix is deliberately NOT included. */
private val EQ_LABELS = listOf("60 Hz", "250 Hz", "1 kHz", "4 kHz", "12 kHz")
private fun prefs(c: Context) = c.getSharedPreferences("r2_flagship", Context.MODE_PRIVATE)

@Composable
private fun FlagToggle(key: String, label: String, note: String) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(prefs(context).getBoolean(key, false)) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = { on = it; prefs(context).edit().putBoolean(key, it).apply() })
    }
}

@Composable
internal fun AiDjVoiceCard(viewModel: R2ExtrasViewModel) {
    val context = LocalContext.current
    val state by viewModel.musicPlayer.stateWithoutProgress.collectAsStateWithLifecycle()
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) { onDispose { tts?.shutdown() } }
    ExtrasCard(Icons.Rounded.AutoAwesome, "AI DJ Voice Host", "Voice intro for the playing song") {
        FlagToggle("dj_voice", "DJ voice intros", "Uses the phone voice engine; quality depends on the device.")
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            val track = state.current
            val line = if (track != null) "Now playing ${track.title} by ${track.artist}" else "Play a song first"
            if (tts == null) tts = TextToSpeech(context) { if (it == TextToSpeech.SUCCESS) { tts?.language = Locale.US; tts?.speak(line, TextToSpeech.QUEUE_FLUSH, null, "dj") } }
            else tts?.speak(line, TextToSpeech.QUEUE_FLUSH, null, "dj")
        }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { Text("Announce now") }
    }
}

@Composable
internal fun StudioMasteringCard() {
    val fx by R2FxSettings.state.collectAsStateWithLifecycle()
    ExtrasCard(Icons.Rounded.AutoAwesome, "Studio Mastering", "Compressor and limiter polish") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Mastering chain", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = fx.compEnabled && fx.limiterEnabled, onCheckedChange = { on ->
                R2FxSettings.update { it.copy(compEnabled = on, limiterEnabled = on, compThresholdDb = -18f, compRatio = 3f, limiterCeilingDb = -1f) }
            })
        }
        Text("Approximate on-device mastering, not a studio render.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun EqGraphCard() {
    val fx by R2FxSettings.state.collectAsStateWithLifecycle()
    ExtrasCard(Icons.Rounded.AutoAwesome, "Pro Equalizer Graph", "Five-band parametric EQ") {
        val labels = EQ_LABELS
        labels.forEachIndexed { i, label ->
            var v by remember(fx.peqGainsDb) { mutableFloatStateOf(fx.peqGainsDb.getOrElse(i) { 0f }) }
            Text("$label  ${"%.0f".format(v)} dB", style = MaterialTheme.typography.bodySmall)
            Slider(value = v, onValueChange = { v = it }, onValueChangeFinished = {
                R2FxSettings.update { s -> s.copy(peqEnabled = true, peqGainsDb = s.peqGainsDb.mapIndexed { j, g -> if (j == i) v else g }) }
            }, valueRange = -12f..12f)
        }
    }
}

@Composable
internal fun MoodRoomCard() {
    ExtrasCard(Icons.Rounded.AutoAwesome, "Mood Room", "Room ambience by mood") {
        listOf("Calm", "Focus", "Party", "Night").forEach { mood ->
            OutlinedButton(onClick = {
                R2FxSettings.update { it.copy(reverb = when (mood) { "Party" -> 0.7f; "Night" -> 0.5f; "Focus" -> 0.15f; else -> 0.35f }) }
            }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(mood) }
        }
        Text("Mood is your pick; the room effect is approximate.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun LyricsStoryCard(viewModel: R2ExtrasViewModel) {
    val context = LocalContext.current
    val state by viewModel.musicPlayer.stateWithoutProgress.collectAsStateWithLifecycle()
    ExtrasCard(Icons.Rounded.AutoAwesome, "Smart Lyrics Story", "Share the story of this song") {
        Button(onClick = {
            val t = state.current
            val text = if (t != null) "${t.title} by ${t.artist} — shared from R2 Music" else "R2 Music"
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share song story"))
        }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { Text("Share song story") }
        Text("Full lyrics meaning needs an internet lyrics source.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun FamilyRoomCard() {
    ExtrasCard(Icons.Rounded.AutoAwesome, "Family Room Sync", "Listen together with family") {
        Text("NOT CONFIGURED: live family sync needs a server, so it is not faked. Jam Room stays available in Settings.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun LosslessProCard() {
    ExtrasCard(Icons.Rounded.AutoAwesome, "Lossless Pro", "Best available source quality") {
        FlagToggle("lossless_pro", "Prefer lossless", "Honest limit: only when the source actually offers it; otherwise best available stream.")
    }
}

@Composable
internal fun BassRingCard() {
    val fx by R2FxSettings.state.collectAsStateWithLifecycle()
    var v by remember(fx.bass) { mutableFloatStateOf(fx.bass) }
    ExtrasCard(Icons.Rounded.AutoAwesome, "Bass Ring", "Deep bass control") {
        Text("Bass ${"%.0f".format(v * 100)}%", style = MaterialTheme.typography.bodySmall)
        Slider(value = v, onValueChange = { v = it }, onValueChangeFinished = { R2FxSettings.update { it.copy(bass = v) } }, valueRange = 0f..1f)
        Text("Small speakers may distort at high bass.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun DuplicateCleanerCard(viewModel: R2ExtrasViewModel) {
    val state by viewModel.musicPlayer.stateWithoutProgress.collectAsStateWithLifecycle()
    var msg by remember { mutableStateOf("") }
    ExtrasCard(Icons.Rounded.AutoAwesome, "Duplicate Cleaner", "Find repeated songs in the queue") {
        Button(onClick = {
            val titles = state.queue.map { it.title.lowercase() }
            val dup = titles.size - titles.toSet().size
            msg = if (dup > 0) "$dup duplicate song(s) in the current queue." else "No duplicates in the current queue."
        }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { Text("Scan queue") }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun BackupRestoreCard() {
    val context = LocalContext.current
    var msg by remember { mutableStateOf("") }
    ExtrasCard(Icons.Rounded.AutoAwesome, "Backup and Restore", "Save your R2 Music settings") {
        Button(onClick = {
            val code = runCatching { R2FxSettings.exportCode() }.getOrDefault("")
            if (code.isNotEmpty()) {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code), "Backup settings"))
                msg = "Backup code ready to save."
            } else msg = "Nothing to back up yet."
        }, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) { Text("Back up settings") }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
