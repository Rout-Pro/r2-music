package com.lastwave.app.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.lastwave.app.ui.theme.Backdrop
import com.lastwave.app.ui.theme.LocalLiquidGlass
import com.lastwave.app.ui.theme.LocalLiquidGlassBackdrop
import com.lastwave.app.ui.theme.headerLiquidGlass
import com.lastwave.app.ui.theme.isDeviceGlassCapable
import com.lastwave.app.ui.theme.isLiquidGlassBackdropSupported

/**
 * Liquid-glass material for modal bottom sheets (song menu, sleep timer,
 * Audio & Playback, Mixer, track details, ...).
 *
 * A ModalBottomSheet lives in its own dialog window, so there is no sibling
 * layer inside the sheet to capture. Two sanctioned paths, in order:
 *
 * 1. Backdrop glass — when the sheet is opened from the full player, the
 *    player's artwork backdrop is already provided through
 *    [LocalLiquidGlassBackdrop] (the same capture the volume slider's glass
 *    samples). The sheet redraws that capture through the header recipe
 *    (24dp blur, saturation 1.6, tint, sheen, 1dp specular rim, capped lens),
 *    which is the large-surface variant of the liquid-glass recipe; the pill
 *    recipe's lens scales with minDimension and would distort a full sheet.
 * 2. Window-blur glass — opened from lists, there is no backdrop capture, so
 *    the container goes translucent over the dialog window's blur-behind
 *    (see [EdgeToEdgeDialogWindow]), showing the blurred page/artwork behind.
 *
 * Low-end devices, API < 31, no hardware acceleration, or menu blur turned
 * off keep the exact opaque container colour the sheet had before.
 */

/** True while composing inside a glass sheet; inner tiles go translucent. */
val LocalSheetGlass = staticCompositionLocalOf { false }

/**
 * True while composing INSIDE the captured backdrop source layer itself
 * (the shell content box PlayerHost wraps in liquidGlassSource). Drawing
 * that same backdrop from inside its own capture is self-referential and
 * crashed the app on launch in v2.2.3 (home mood chips sampled the layer
 * they were part of). Controls inside the source must use the translucent
 * fallback; sheets live in a separate dialog window, so GlassSheetContent
 * resets this to false and sheet glass keeps sampling as before.
 */
val LocalInsideBackdropSource = staticCompositionLocalOf { false }

/** The player artwork backdrop, when liquid glass is on and supported. */
@Composable
fun sheetGlassBackdrop(): Backdrop? =
    if (LocalLiquidGlass.current && isLiquidGlassBackdropSupported()) {
        LocalLiquidGlassBackdrop.current
    } else {
        null
    }

/**
 * Backdrop for inline glass controls (tab switches, cards): null inside
 * the captured source layer, where sampling it would recurse. Callers
 * already fall back to the translucent tint material on null.
 */
@Composable
fun safeSheetGlassBackdrop(): Backdrop? =
    if (LocalInsideBackdropSource.current) null else sheetGlassBackdrop()

/** Whether the translucent window-blur path may run on this device. */
@Composable
fun sheetWindowBlurSupported(): Boolean = isDeviceGlassCapable()

/**
 * Sheet container colour for the chosen material: transparent when the
 * backdrop glass draws the surface itself, translucent over window blur,
 * otherwise the sheet's original opaque colour.
 */
fun sheetContainerColor(opaque: Color, backdrop: Backdrop?, windowBlur: Boolean): Color = when {
    backdrop != null -> Color.Transparent
    windowBlur -> opaque.copy(alpha = 0.78f)
    else -> opaque
}

/**
 * Wraps sheet content in the glass surface. The drag handle moves inside the
 * glass (same size and padding as before) so no transparent strip is left
 * above the sheet's top edge. Layout, items and order are untouched — only
 * the material behind them changes.
 */
@Composable
fun GlassSheetContent(
    shape: Shape,
    backdrop: Backdrop?,
    windowBlur: Boolean,
    dragHandle: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glassModifier = if (backdrop != null) {
        Modifier.fillMaxWidth().headerLiquidGlass(backdrop, shape)
    } else {
        Modifier.fillMaxWidth()
    }
    CompositionLocalProvider(
        LocalSheetGlass provides (backdrop != null || windowBlur),
        // A sheet is a separate dialog window, never inside the capture.
        LocalInsideBackdropSource provides false,
    ) {
        Column(glassModifier) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                dragHandle()
            }
            content()
        }
    }
}

/**
 * Glass material shared by every dialog, menu and sheet in the app.
 *
 * Sheets and dialogs live in their own dialog window, so they can use the
 * two sanctioned paths from the top of this file: sample the player artwork
 * backdrop when it is provided, otherwise go translucent over the dialog
 * window's blur-behind. Dropdown menus live in a popup window with no
 * blur-behind, so they get the translucent tint + specular rim over
 * whatever is behind them; from the player they sample the artwork
 * backdrop through the same header recipe. Inside the captured backdrop
 * source layer nothing samples it (v2.2.3 crash class) — the translucent
 * fallback carries those surfaces.
 *
 * When liquid glass is off, or the device cannot do it, every wrapper
 * below renders exactly the opaque surface it replaced.
 */
@Composable
fun glassSurfaceEnabled(): Boolean =
    LocalLiquidGlass.current && isDeviceGlassCapable()

/** Translucent version of [opaque] for glass dialogs/menus, else [opaque]. */
@Composable
fun glassContainerColor(opaque: Color): Color =
    if (glassSurfaceEnabled()) opaque.copy(alpha = opaque.alpha * 0.82f) else opaque

/**
 * ModalBottomSheet with the glass sheet material applied. Same parameters
 * and layout as the Material sheet it replaces; the drag handle moves
 * inside the glass so no transparent strip is left above the top edge.
 */
@androidx.compose.material3.ExperimentalMaterial3Api
@Composable
fun GlassModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: androidx.compose.material3.SheetState =
        androidx.compose.material3.rememberModalBottomSheetState(),
    shape: Shape = androidx.compose.material3.BottomSheetDefaults.ExpandedShape,
    containerColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
    tonalElevation: androidx.compose.ui.unit.Dp = 0.dp,
    scrimColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f),
    dragHandle: (@Composable () -> Unit)? = {
        androidx.compose.material3.BottomSheetDefaults.DragHandle()
    },
    contentWindowInsets: @Composable () -> androidx.compose.foundation.layout.WindowInsets = {
        androidx.compose.material3.BottomSheetDefaults.windowInsets
    },
    content: @Composable ColumnScope.() -> Unit,
) {
    val glassBackdrop = sheetGlassBackdrop()
    val windowBlur = glassBackdrop == null && glassSurfaceEnabled()
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = sheetContainerColor(containerColor, glassBackdrop, windowBlur),
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        dragHandle = {},
        contentWindowInsets = contentWindowInsets,
    ) {
        EdgeToEdgeDialogWindow(blurBehind = windowBlur, dimAmount = 0.28f)
        GlassSheetContent(
            shape = shape,
            backdrop = glassBackdrop,
            windowBlur = windowBlur,
            dragHandle = { dragHandle?.invoke() },
            content = content,
        )
    }
}

/**
 * AlertDialog with the glass material: translucent container over the
 * dialog window's blur-behind, specular rim on the edge. Layout, buttons
 * and text are exactly the caller's.
 */
@Composable
fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
    containerColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh,
    iconContentColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.secondary,
    titleContentColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
    textContentColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
    tonalElevation: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val glass = glassSurfaceEnabled()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        modifier = modifier.then(
            if (glass) {
                Modifier.border(
                    1.dp,
                    androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = 0.45f),
                            Color.White.copy(alpha = 0.08f),
                            Color.White.copy(alpha = 0.28f),
                        ),
                    ),
                    shape,
                )
            } else {
                Modifier
            },
        ),
        dismissButton = dismissButton,
        icon = icon,
        title = title,
        text = {
            // Invisible: turns on the dialog window's blur-behind so the
            // translucent container frosts the page behind it.
            EdgeToEdgeDialogWindow(blurBehind = glass, dimAmount = 0.28f)
            text?.invoke()
        },
        shape = shape,
        containerColor = glassContainerColor(containerColor),
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = tonalElevation,
    )
}

/**
 * DropdownMenu with the glass material: translucent container, specular
 * rim, and — when opened from the player — the artwork backdrop sampled
 * through the header recipe. Menus opened inside the captured source
 * layer never sample it; they keep the translucent tint.
 */
@Composable
fun GlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: androidx.compose.ui.unit.DpOffset = androidx.compose.ui.unit.DpOffset(0.dp, 0.dp),
    scrollState: androidx.compose.foundation.ScrollState =
        androidx.compose.foundation.rememberScrollState(),
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    containerColor: Color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation: androidx.compose.ui.unit.Dp = 0.dp,
    shadowElevation: androidx.compose.ui.unit.Dp = 8.dp,
    border: androidx.compose.foundation.BorderStroke? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = glassSurfaceEnabled()
    val backdrop = if (glass) safeSheetGlassBackdrop() else null
    val glassModifier = when {
        backdrop != null -> Modifier.headerLiquidGlass(backdrop, shape)
        glass -> Modifier.border(
            1.dp,
            androidx.compose.ui.graphics.Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = 0.45f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.28f),
                ),
            ),
            shape,
        )
        else -> Modifier
    }
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.then(glassModifier),
        offset = offset,
        scrollState = scrollState,
        shape = shape,
        containerColor = if (backdrop != null) Color.Transparent else glassContainerColor(containerColor),
        tonalElevation = tonalElevation,
        shadowElevation = shadowElevation,
        border = border,
        content = content,
    )
}
