package com.lastwave.app.ui.player

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lastwave.app.playback.PEQ_BANDS
import com.lastwave.app.playback.R2FxSettings
import com.lastwave.app.playback.R2FxState
import com.lastwave.app.playback.R2ReverbType
import com.lastwave.app.playback.usb.UsbBitPerfectDriver
import com.lastwave.app.playback.usb.UsbExclusivePrefs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ProAccent = Color(0xFFA8C7FA)
private val ProOnAccent = Color(0xFF0B1F3A)

private enum class ProSection(val label: String) {
    PEQ("PEQ Pro"),
    DYNAMICS("Comp + Limiter"),
    IMAGER("Imager + Bass"),
    REVERB("Reverb Studio"),
    VOCAL("Vocal Remover"),
    METER("Loudness Meter"),
    PRESETS("Preset Studio"),
    USB("Bit-Perfect USB"),
}

/**
 * Pro Studio (v2.6.3) inside the existing Mixer sheet: parametric EQ,
 * compressor + limiter, stereo imager + bass management, reverb studio,
 * vocal remover (approximate, labelled), loudness meter, preset
 * save/share/import and bit-perfect USB driver controls. Every control
 * writes the real DSP state in [R2FxSettings] / [UsbExclusivePrefs].
 */
@Composable
internal fun R2ProStudioSection(fx: R2FxState) {
    var open by remember { mutableStateOf(ProSection.PEQ) }
    Text(
        text = "Pro Studio",
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    com.lastwave.app.ui.common.GlassTabSwitch(
        items = ProSection.entries.map { com.lastwave.app.ui.common.GlassTabItem(it.label) },
        selectedIndex = ProSection.entries.indexOf(open),
        onSelect = { open = ProSection.entries[it] },
        scrollable = true,
        accent = ProAccent,
        onAccent = ProOnAccent,
    )
    ProCard {
        when (open) {
            ProSection.PEQ -> PeqPro(fx)
            ProSection.DYNAMICS -> DynamicsPro(fx)
            ProSection.IMAGER -> ImagerPro(fx)
            ProSection.REVERB -> ReverbStudio(fx)
            ProSection.VOCAL -> VocalRemoverPro(fx)
            ProSection.METER -> LoudnessMeter()
            ProSection.PRESETS -> PresetStudio(fx)
            ProSection.USB -> BitPerfectUsbPro()
        }
    }
}

@Composable
private fun ProCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (com.lastwave.app.ui.common.LocalSheetGlass.current) {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) { content() }
    }
}

@Composable
private fun ProToggle(label: String, note: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (note != null) {
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ProOnAccent,
                checkedTrackColor = ProAccent,
            ),
        )
    }
}

@Composable
private fun ProSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    steps: Int = 0,
    enabled: Boolean = true,
    onChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Surface(shape = RoundedCornerShape(8.dp), color = ProAccent.copy(alpha = 0.16f)) {
                Text(
                    valueText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ProAccent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = ProAccent,
                activeTrackColor = ProAccent,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun fmtDb(v: Float): String =
    String.format(java.util.Locale.US, "%+.1f dB", v)

private fun fmtHz(v: Float): String =
    if (v >= 1000f) String.format(java.util.Locale.US, "%.1f kHz", v / 1000f)
    else "${v.roundToInt()} Hz"

@Composable
private fun PeqPro(fx: R2FxState) {
    ProToggle(
        "Parametric EQ Pro",
        "5 peaking bands - gain, frequency and Q, on top of the 15-band EQ",
        fx.peqEnabled,
    ) { on -> R2FxSettings.update { it.copy(peqEnabled = on, preset = "Custom") } }
    for (band in 0 until PEQ_BANDS) {
        ProSlider(
            label = "Band ${band + 1} gain",
            value = fx.peqGainsDb[band],
            range = -12f..12f,
            valueText = fmtDb(fx.peqGainsDb[band]),
            enabled = fx.peqEnabled,
        ) { v ->
            R2FxSettings.update {
                it.copy(
                    peqGainsDb = it.peqGainsDb.toMutableList().also { list -> list[band] = v },
                    preset = "Custom",
                )
            }
        }
        // Log-scale frequency slider so the low end gets real travel.
        val logMin = ln(30f)
        val logMax = ln(16000f)
        ProSlider(
            label = "Band ${band + 1} frequency",
            value = ln(fx.peqFreqsHz[band].coerceIn(30f, 16000f)),
            range = logMin..logMax,
            valueText = fmtHz(fx.peqFreqsHz[band]),
            enabled = fx.peqEnabled,
        ) { v ->
            val hz = exp(v).coerceIn(30f, 16000f)
            R2FxSettings.update {
                it.copy(
                    peqFreqsHz = it.peqFreqsHz.toMutableList().also { list -> list[band] = hz },
                    preset = "Custom",
                )
            }
        }
    }
    ProSlider(
        label = "Q (band width)",
        value = fx.peqQ,
        range = 0.4f..4f,
        valueText = String.format(java.util.Locale.US, "%.2f", fx.peqQ),
        enabled = fx.peqEnabled,
    ) { v -> R2FxSettings.update { it.copy(peqQ = v, preset = "Custom") } }
}

@Composable
private fun DynamicsPro(fx: R2FxState) {
    ProToggle(
        "Compressor",
        "Linked-stereo feedforward compression, 3 ms attack / 180 ms release",
        fx.compEnabled,
    ) { on -> R2FxSettings.update { it.copy(compEnabled = on, preset = "Custom") } }
    ProSlider(
        "Threshold", fx.compThresholdDb, -36f..0f, fmtDb(fx.compThresholdDb),
        enabled = fx.compEnabled,
    ) { v -> R2FxSettings.update { it.copy(compThresholdDb = v, preset = "Custom") } }
    ProSlider(
        "Ratio", fx.compRatio, 1f..20f,
        String.format(java.util.Locale.US, "%.1f : 1", fx.compRatio),
        enabled = fx.compEnabled,
    ) { v -> R2FxSettings.update { it.copy(compRatio = v, preset = "Custom") } }
    ProSlider(
        "Makeup gain", fx.compMakeupDb, 0f..12f, fmtDb(fx.compMakeupDb),
        enabled = fx.compEnabled,
    ) { v -> R2FxSettings.update { it.copy(compMakeupDb = v, preset = "Custom") } }
    ProToggle(
        "Limiter",
        "Soft-knee ceiling so peaks never clip harshly",
        fx.limiterEnabled,
    ) { on -> R2FxSettings.update { it.copy(limiterEnabled = on, preset = "Custom") } }
    ProSlider(
        "Ceiling", fx.limiterCeilingDb, -6f..0f, fmtDb(fx.limiterCeilingDb),
        enabled = fx.limiterEnabled,
    ) { v -> R2FxSettings.update { it.copy(limiterCeilingDb = v, preset = "Custom") } }
}

@Composable
private fun ImagerPro(fx: R2FxState) {
    Text(
        "Stereo width is the Width slider above. Balance and bass management live here.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ProSlider(
        "Balance", fx.balance, -1f..1f,
        when {
            fx.balance < -0.01f -> "L ${(-fx.balance * 100).roundToInt()}%"
            fx.balance > 0.01f -> "R ${(fx.balance * 100).roundToInt()}%"
            else -> "Centre"
        },
    ) { v -> R2FxSettings.update { it.copy(balance = v, preset = "Custom") } }
    ProSlider(
        "Mono bass", fx.monoBass, 0f..1f, "${(fx.monoBass * 100).roundToInt()}%",
    ) { v -> R2FxSettings.update { it.copy(monoBass = v, preset = "Custom") } }
    ProSlider(
        "Bass crossover", fx.bassCrossoverHz, 60f..250f, fmtHz(fx.bassCrossoverHz),
        enabled = fx.monoBass > 0f,
    ) { v -> R2FxSettings.update { it.copy(bassCrossoverHz = v, preset = "Custom") } }
    ProToggle(
        "Subsonic filter",
        "High-pass that removes rumble below the cutoff",
        fx.subsonicEnabled,
    ) { on -> R2FxSettings.update { it.copy(subsonicEnabled = on, preset = "Custom") } }
    ProSlider(
        "Subsonic cutoff", fx.subsonicHz, 20f..120f, fmtHz(fx.subsonicHz),
        enabled = fx.subsonicEnabled,
    ) { v -> R2FxSettings.update { it.copy(subsonicHz = v, preset = "Custom") } }
}

@Composable
private fun ReverbStudio(fx: R2FxState) {
    com.lastwave.app.ui.common.GlassTabSwitch(
        items = R2ReverbType.entries.map { com.lastwave.app.ui.common.GlassTabItem(it.label) },
        selectedIndex = R2ReverbType.entries.indexOf(fx.reverbType),
        onSelect = { index ->
            R2FxSettings.update { it.copy(reverbType = R2ReverbType.entries[index], preset = "Custom") }
        },
        accent = ProAccent,
        onAccent = ProOnAccent,
    )
    Text(
        when (fx.reverbType) {
            R2ReverbType.ROOM -> "Room: short, tight reflections."
            R2ReverbType.HALL -> "Hall: long concert decay."
            R2ReverbType.PLATE -> "Plate: bright studio plate, smooth tail."
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ProSlider(
        "Amount", fx.reverb, 0f..1f, "${(fx.reverb * 100).roundToInt()}%",
    ) { v -> R2FxSettings.update { it.copy(reverb = v, preset = "Custom") } }
    ProSlider(
        "Size", fx.reverbSize, 0f..1f, "${(fx.reverbSize * 100).roundToInt()}%",
    ) { v -> R2FxSettings.update { it.copy(reverbSize = v, preset = "Custom") } }
    ProSlider(
        "Damping", fx.reverbDamping, 0f..1f, "${(fx.reverbDamping * 100).roundToInt()}%",
    ) { v -> R2FxSettings.update { it.copy(reverbDamping = v, preset = "Custom") } }
    ProSlider(
        "Pre-delay", fx.reverbPredelayMs, 0f..120f, "${fx.reverbPredelayMs.roundToInt()} ms",
    ) { v -> R2FxSettings.update { it.copy(reverbPredelayMs = v, preset = "Custom") } }
}

@Composable
private fun VocalRemoverPro(fx: R2FxState) {
    Text(
        "Approximate karaoke-style reduction (centre-channel phase cancellation), " +
            "not AI source separation. Works best when the lead vocal sits in the centre; " +
            "some vocal will remain and wide instruments stay.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val strength = ((0.5f - fx.vocals) * 2f).coerceIn(0f, 1f)
    ProSlider(
        "Vocal removal strength", strength, 0f..1f, "${(strength * 100).roundToInt()}%",
    ) { v ->
        R2FxSettings.update { it.copy(vocals = 0.5f - v * 0.5f, preset = "Custom") }
    }
    ProSlider(
        "Protect bass below", fx.vocalProtectHz, 80f..300f, fmtHz(fx.vocalProtectHz),
    ) { v -> R2FxSettings.update { it.copy(vocalProtectHz = v, preset = "Custom") } }
}

@Composable
private fun LoudnessMeter() {
    var peak by remember { mutableFloatStateOf(-60f) }
    var rms by remember { mutableFloatStateOf(-60f) }
    var gr by remember { mutableFloatStateOf(0f) }
    var live by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        R2FxSettings.meterRequested = true
        onDispose { R2FxSettings.meterRequested = false }
    }
    LaunchedEffect(Unit) {
        while (true) {
            peak = R2FxSettings.meterPeakDb
            rms = R2FxSettings.meterRmsDb
            gr = R2FxSettings.meterGainReductionDb
            live = R2FxSettings.meterUpdatedMs > 0L &&
                android.os.SystemClock.uptimeMillis() - R2FxSettings.meterUpdatedMs < 2000L
            delay(120L)
        }
    }
    Text(
        "Approximate peak/RMS meter (not certified LUFS). " +
            if (live) "Live from the output stage." else
                "No signal yet - play a song. Bit-perfect USB bypasses this stage, so the meter stays idle there.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    MeterBar("Peak", peak)
    MeterBar("RMS", rms)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text("Compressor gain reduction", style = MaterialTheme.typography.bodyMedium)
        Text(
            String.format(java.util.Locale.US, "%.1f dB", gr),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = ProAccent,
        )
    }
}

@Composable
private fun MeterBar(label: String, db: Float) {
    val fraction = ((db + 60f) / 60f).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                String.format(java.util.Locale.US, "%.1f dBFS", db),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = ProAccent,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(
                        if (db > -3f) Color(0xFFFF8A80) else ProAccent,
                    ),
            )
        }
    }
}

@Composable
private fun PresetStudio(fx: R2FxState) {
    val context = LocalContext.current
    val userPresets by R2FxSettings.userPresets.collectAsState()
    var name by remember { mutableStateOf("") }
    var importCode by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    Text(
        "Save the whole Mixer + Pro Studio as your preset, share it as a code, " +
            "or paste a code someone shared with you.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text("Preset name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = {
                message = if (R2FxSettings.saveUserPreset(name)) {
                    "Saved \"${name.trim()}\""
                } else {
                    "Enter a preset name first"
                }
                if (message?.startsWith("Saved") == true) name = ""
            },
            modifier = Modifier.weight(1f),
        ) { Text("Save preset") }
        OutlinedButton(
            onClick = {
                val code = R2FxSettings.exportCode()
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "R2 Music preset")
                    putExtra(Intent.EXTRA_TEXT, code)
                }
                context.startActivity(Intent.createChooser(intent, "Share R2 Music preset"))
            },
            modifier = Modifier.weight(1f),
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(6.dp))
            Text("Share code")
        }
    }
    if (userPresets.isEmpty()) {
        Text(
            "No saved presets yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        userPresets.forEach { (presetName, code) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        message = if (R2FxSettings.importCode(code, presetName)) {
                            "Applied \"$presetName\""
                        } else {
                            "That preset code is invalid"
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    presetName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (fx.preset == presetName) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { R2FxSettings.deleteUserPreset(presetName) }) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Delete $presetName",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
    OutlinedTextField(
        value = importCode,
        onValueChange = { importCode = it },
        label = { Text("Paste preset code") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(
        onClick = {
            message = if (R2FxSettings.importCode(importCode)) {
                importCode = ""
                "Preset applied"
            } else {
                "Invalid code - it should start with R2MIX1"
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Import code") }
    message?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, color = ProAccent)
    }
}

@Composable
private fun BitPerfectUsbPro() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val driver by UsbExclusivePrefs.driverFlow(context)
        .collectAsState(initial = UsbBitPerfectDriver.USB_DEVFS)
    val bufferMs by UsbExclusivePrefs.bufferDurationFlow(context)
        .collectAsState(initial = UsbExclusivePrefs.DEFAULT_BUFFER_MS)
    Text(
        "Bit-perfect output bypasses the Mixer, EQ and all DSP for a bit-exact " +
            "stream to a USB DAC. Turn Bit-Perfect Mode on in Settings > Audio; " +
            "driver and buffer are controlled here and there.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    com.lastwave.app.ui.common.GlassTabSwitch(
        items = UsbBitPerfectDriver.entries.map {
            com.lastwave.app.ui.common.GlassTabItem(
                if (it == UsbBitPerfectDriver.USB_DEVFS) "Direct USB" else "Android Mixer",
            )
        },
        selectedIndex = UsbBitPerfectDriver.entries.indexOf(driver),
        onSelect = { index ->
            scope.launch { UsbExclusivePrefs.setDriver(context, UsbBitPerfectDriver.entries[index]) }
        },
        accent = ProAccent,
        onAccent = ProOnAccent,
    )
    Text(
        driver.subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    ProSlider(
        "USB buffer",
        bufferMs.toFloat(),
        UsbExclusivePrefs.MIN_BUFFER_MS.toFloat()..UsbExclusivePrefs.MAX_BUFFER_MS.toFloat(),
        "$bufferMs ms",
        steps = (UsbExclusivePrefs.MAX_BUFFER_MS - UsbExclusivePrefs.MIN_BUFFER_MS) /
            UsbExclusivePrefs.BUFFER_STEP_MS - 1,
    ) { v ->
        scope.launch { UsbExclusivePrefs.setBufferDuration(context, v.roundToInt()) }
    }
    Text(
        "Smaller buffer = lower latency, bigger buffer = fewer dropouts on busy DACs.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
