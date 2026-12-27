package com.lastwave.app.ui.stats

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Stats share card: a generated PNG (gradient + real listening numbers)
 * shared through the system share sheet. No fake numbers — everything on
 * the card comes from the current stats state.
 */
internal suspend fun shareStatsCard(
    context: Context,
    state: ListeningStatsUiState,
): Boolean {
    val uri = withContext(Dispatchers.Default) {
        runCatching {
            val bitmap = renderStatsCard(state)
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(dir, "r2music-stats.png")
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        }.getOrNull()
    } ?: return false
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(
            Intent.EXTRA_TEXT,
            "My listening stats on R2 Music: ${state.totalListeningLabel}, " +
                "${state.totalPlays} plays",
        )
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return runCatching {
        context.startActivity(
            Intent.createChooser(send, "Share your stats")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
}

private fun renderStatsCard(state: ListeningStatsUiState): Bitmap {
    val width = 1080
    val height = 1350
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val bg = Paint().apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xFF1A0B12.toInt(), 0xFF951E3C.toInt(), 0xFF101013.toInt()),
            null,
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bg)

    fun text(value: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = false) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT,
                if (bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL,
            )
        }
        canvas.drawText(value, x, y, paint)
    }

    val white = 0xFFFFFFFF.toInt()
    val muted = 0xCCFFFFFF.toInt()
    text("R2 MUSIC", 80f, 150f, 44f, muted, bold = true)
    text("My listening stats", 80f, 250f, 76f, white, bold = true)
    text(state.selectedRange.label, 80f, 330f, 44f, muted)

    text(state.totalListeningLabel, 80f, 560f, 150f, white, bold = true)
    text("total listening time", 80f, 630f, 44f, muted)

    val rows = listOf(
        "${state.totalPlays}" to "plays",
        "${state.uniqueTracks}" to "songs",
        "${state.uniqueArtists}" to "artists",
        "${state.activeDays}" to "active days",
    )
    rows.forEachIndexed { index, (value, label) ->
        val x = if (index % 2 == 0) 80f else 580f
        val y = 800f + (index / 2) * 220f
        text(value, x, y, 92f, white, bold = true)
        text(label, x, y + 64f, 40f, muted)
    }
    state.categoryItems.firstOrNull()?.let { top ->
        text("Top: ${top.title.take(34)}", 80f, 1280f, 44f, white, bold = true)
    }
    return bitmap
}
