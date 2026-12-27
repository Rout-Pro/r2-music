package com.lastwave.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.lastwave.app.ui.theme.Backdrop
import com.lastwave.app.ui.theme.LocalIsDarkTheme
import com.lastwave.app.ui.theme.LocalLiquidGlass
import com.lastwave.app.ui.theme.isLiquidGlassBackdropSupported
import com.lastwave.app.ui.theme.headerLiquidGlass
import com.lastwave.app.ui.theme.GlassEdge
import com.lastwave.app.ui.theme.hideGlassEdgeRim
import com.lastwave.app.ui.theme.liquidGlassSource
import com.lastwave.app.ui.theme.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls

/** Only the bottom corners are rounded (24dp) for smooth full-bleed top alignment. */
private val HeaderShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)

/**
 * Theme-tinted wash for the glass to blur when no content sits under the
 * header. Over the flat page colour the glass had nothing to refract and
 * read as a black bar.
 */
@Composable
internal fun headerGlassWash(): Brush {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme.primary, scheme.tertiary, scheme.secondary) {
        Brush.horizontalGradient(
            listOf(
                scheme.primary.copy(alpha = 0.20f),
                scheme.tertiary.copy(alpha = 0.08f),
                scheme.secondary.copy(alpha = 0.16f),
            ),
        )
    }
}

/**
 * The unified top container for all major screens.
 * Uses exact pure Kyant liquid glass chrome matching the navigation bar and player bar.
 * Window-inset aware: content pads for the status bar while the glass extends behind it.
 */
@Composable
fun ExpressiveHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    containerColor: Color = Color.Unspecified,
    backdrop: Backdrop? = null,
    /** Extra row drawn inside the same glass pane, under the title row
     *  (e.g. Home's chip strip), full width with no side padding. */
    bottomContent: (@Composable ColumnScope.() -> Unit)? = null,
    titleContent: (@Composable () -> Unit)? = null,
    /**
     * Floating header (Feed): no glass capsule/bar behind the title and
     * actions at all — the text and icons float over the scrolling content,
     * with only a top gradient blur/fade mask behind them so content passing
     * underneath softens and fades instead of colliding with the text.
     */
    floating: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val liquidGlass = LocalLiquidGlass.current
    val isGlass = !floating && liquidGlass && isLiquidGlassBackdropSupported()
    val isDark = LocalIsDarkTheme.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val isCustomColor = containerColor != Color.Unspecified
    val isTransparent = isCustomColor && containerColor == Color.Transparent

    // Local sibling backdrop so ExpressiveHeader is completely decoupled from
    // parent captures and never triggers HWUI render recursion.
    val headerBackdrop = rememberLayerBackdrop {
        drawRect(backgroundColor)
        drawContent()
    }

    val effectiveBackdrop = backdrop ?: headerBackdrop
    val useGlass = isGlass && !isCustomColor && effectiveBackdrop != null
    // Floating fade mask may sample the caller's content backdrop (a sibling
    // layer, never this header itself). Without one it degrades to a plain
    // gradient fade in the page colour.
    val fadeBackdrop = if (floating && liquidGlass && isLiquidGlassBackdropSupported()) backdrop else null

    val resolvedContainerColor = when {
        floating -> Color.Transparent
        isCustomColor -> containerColor
        useGlass -> Color.Transparent
        else -> MaterialTheme.colorScheme.surfaceContainer
    }

    Box(modifier.fillMaxWidth().zIndex(1f)) {
        if (floating) {
            FloatingHeaderFadeMask(backdrop = fadeBackdrop, background = backgroundColor)
        }
        if (useGlass && backdrop == null && headerBackdrop != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .clip(HeaderShape)
                    .liquidGlassSource(headerBackdrop),
            ) {
                Box(Modifier.fillMaxSize().background(headerGlassWash()))
            }
        }

        Surface(
            shape = if (isTransparent || floating) RectangleShape else HeaderShape,
            color = resolvedContainerColor,
            tonalElevation = 0.dp,
            shadowElevation = if (useGlass || isTransparent || floating) 0.dp else 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                // Let the glass side rails paint into the screen, beyond the header bounds.
                .graphicsLayer { clip = false }
                .then(
                    if (useGlass && effectiveBackdrop != null) {
                        Modifier.headerLiquidGlass(
                            backdrop = effectiveBackdrop,
                            shape = HeaderShape,
                        )
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (useGlass && !isTransparent) {
                        Modifier.hideGlassEdgeRim(GlassEdge.Top, backgroundColor)
                    } else {
                        Modifier
                    }
                ),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    )
                    .padding(bottom = if (bottomContent != null) 4.dp else 10.dp),
            ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 2.dp, bottom = if (bottomContent != null) 4.dp else 0.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onBack != null) {
                        FilledTonalIconButton(
                            onClick = onBack,
                            shapes = IconButtonDefaults.shapes(),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (useGlass) Color.White.copy(alpha = if (isDark) 0.12f else 0.20f)
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                                contentColor = if (useGlass) (if (isDark) Color.White else Color.Black)
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Spacer(Modifier.width(12.dp))
                    }

                    Column(Modifier.weight(1f)) {
                        if (titleContent != null) {
                            titleContent()
                        } else {
                            Text(
                                title,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (useGlass) (if (isDark) Color.White else Color.Black)
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        subtitle?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (useGlass) (if (isDark) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.7f))
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        actions()
                    }
                }
            }
            bottomContent?.invoke(this)
            }
        }
    }
}

/**
 * A trailing action icon for [ExpressiveHeader] styled with glass-compatible translucent tonal styling
 * or solid tonal container styling when Liquid Glass is off.
 */
@Composable
fun HeaderActionIcon(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    /** Floating header: bare icon over the content, no tonal/glass circle. */
    floating: Boolean = false,
) {
    if (floating) {
        IconButton(onClick = onClick) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        return
    }
    val isGlass = LocalLiquidGlass.current && isLiquidGlassBackdropSupported()
    val isDark = LocalIsDarkTheme.current
    FilledTonalIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (isGlass) Color.White.copy(alpha = if (isDark) 0.12f else 0.20f)
            else MaterialTheme.colorScheme.surfaceContainerHighest,
            contentColor = if (isGlass) (if (isDark) Color.White else Color.Black)
            else MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Icon(icon, contentDescription = contentDescription)
    }
}

/**
 * A trailing [ExpressiveHeader] action with custom content, such as the profile
 * avatar. The label is set on the merged button so TalkBack announces it even
 * when the content itself is a decorative image.
 */
@Composable
fun HeaderActionButton(
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = label },
    ) {
        content()
    }
}

/**
 * Top gradient blur/fade mask behind a floating header. The blurred copy of
 * the scrolling content (sampled from the caller's sibling backdrop layer,
 * so it can never sample itself) is masked with a vertical gradient: full
 * strength at the very top, gone by the bottom edge, plus a page-colour
 * gradient over it for text legibility. No capsule, no rim, no lens — this
 * is a fade, not a glass bar. Without a backdrop it is the gradient alone.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.FloatingHeaderFadeMask(
    backdrop: Backdrop?,
    background: Color,
) {
    // v2.6.3: content scrolling up under the floating "R2 Music" header must
    // read clearly BLURRED (dhundhla), not merely faded. The old 18dp blur
    // under a 0.72-alpha page veil washed out to a flat fade, so the blur is
    // now deep (34dp, past the 24dp header-glass recipe) with stronger
    // saturation, the veil is roughly halved so the blurred colours/text
    // shapes stay visible through it, and the alpha mask holds near-full
    // strength through the title zone before easing out in small steps to
    // nothing at the bottom edge (no visible seam where sharp content
    // resumes). Still no capsule/bar/rim: text and icons float.
    // Brushes are remembered: this mask recomposes with the header, and
    // rebuilding three gradient shaders per recomposition was pure waste
    // on the scroll path.
    val fadeBrush = remember {
        Brush.verticalGradient(
            0f to Color.Black,
            0.45f to Color.Black.copy(alpha = 0.94f),
            0.68f to Color.Black.copy(alpha = 0.62f),
            0.86f to Color.Black.copy(alpha = 0.28f),
            1f to Color.Transparent,
        )
    }
    val veilBrush = remember(background) {
        Brush.verticalGradient(
            0f to background.copy(alpha = 0.42f),
            0.55f to background.copy(alpha = 0.20f),
            1f to background.copy(alpha = 0f),
        )
    }
    if (backdrop == null) {
        // No backdrop to blur (glass off / unsupported): a plain page-colour
        // gradient needs no offscreen layer and no DstIn mask pass.
        val fallbackBrush = remember(background) {
            Brush.verticalGradient(
                0f to background.copy(alpha = 0.94f),
                0.55f to background.copy(alpha = 0.62f),
                0.82f to background.copy(alpha = 0.28f),
                1f to background.copy(alpha = 0f),
            )
        }
        Box(Modifier.matchParentSize().background(fallbackBrush))
        return
    }
    Box(
        Modifier
            .matchParentSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(brush = fadeBrush, blendMode = BlendMode.DstIn)
            }
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedCornerShape(0.dp) },
                effects = {
                    colorControls(brightness = 0.02f, contrast = 1f, saturation = 1.45f)
                    blur(34.dp.toPx())
                },
                onDrawSurface = {
                    drawRect(brush = veilBrush)
                },
            ),
    )
}
