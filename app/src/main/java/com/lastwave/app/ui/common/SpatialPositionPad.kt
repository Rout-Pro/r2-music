package com.lastwave.app.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Manual spatial position pad: drag the dot to place the sound left/right
 * and up/down (corners and centre included). The orbit motion travels
 * around this base position. Shared by R2 Extras and the player Mixer so
 * both surfaces drive the same spatial engine state.
 */
@Composable
fun SpatialPositionPad(
    x: Float,
    y: Float,
    onPositionChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.5f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), shape)
            .pointerInput(Unit) {
                fun report(offset: Offset) {
                    val nx = ((offset.x / size.width) * 2f - 1f).coerceIn(-1f, 1f)
                    val ny = (1f - (offset.y / size.height) * 2f).coerceIn(-1f, 1f)
                    // Gentle centre snap so exact centre is easy to hit.
                    onPositionChange(
                        if (kotlin.math.abs(nx) < 0.06f) 0f else nx,
                        if (kotlin.math.abs(ny) < 0.06f) 0f else ny,
                    )
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    report(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (change.positionChange() != Offset.Zero) {
                            report(change.position)
                            change.consume()
                        }
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Grid: quarters plus a stronger centre cross.
            for (f in listOf(0.25f, 0.75f)) {
                drawLine(gridColor, Offset(w * f, 0f), Offset(w * f, h), strokeWidth = 1f)
                drawLine(gridColor, Offset(0f, h * f), Offset(w, h * f), strokeWidth = 1f)
            }
            drawLine(gridColor.copy(alpha = 0.6f), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1.5f)
            drawLine(gridColor.copy(alpha = 0.6f), Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.5f)
            // Corner and centre reference dots.
            val ref = gridColor.copy(alpha = 0.8f)
            for (cx in listOf(0.06f, 0.5f, 0.94f)) {
                for (cy in listOf(0.09f, 0.5f, 0.91f)) {
                    drawCircle(ref, radius = 3f, center = Offset(w * cx, h * cy))
                }
            }
            // Position dot with a soft ring.
            val dot = Offset(w * (x.coerceIn(-1f, 1f) + 1f) / 2f, h * (1f - y.coerceIn(-1f, 1f)) / 2f)
            drawCircle(primary.copy(alpha = 0.25f), radius = 26f, center = dot)
            drawCircle(primary, radius = 13f, center = dot)
            drawCircle(Color.White, radius = 5f, center = dot)
        }
        val labelStyle = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
        val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        Text("TOP", style = labelStyle, color = labelColor,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
        Text("BOTTOM", style = labelStyle, color = labelColor,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
        Text("LEFT", style = labelStyle, color = labelColor,
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 8.dp))
        Text("RIGHT", style = labelStyle, color = labelColor,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))
        // Keep the centre label clear of the dot when it sits at centre.
        if (kotlin.math.abs(x) > 0.18f || kotlin.math.abs(y) > 0.18f) {
            Text("CENTER", style = labelStyle, color = labelColor.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.Center))
        }
    }
}
