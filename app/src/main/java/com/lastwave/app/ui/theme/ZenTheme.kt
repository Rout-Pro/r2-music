package com.lastwave.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * R2 Music Zen (Preview v10, approved by Gyan): the only two colour schemes.
 * White = Sumi-e Paper, Dark = charcoal night; Auto follows the system.
 * Values are the preview's own tokens so the app matches what was approved.
 */
object ZenTheme {
    val Burgundy = Color(0xFF951E3C)

    val White = lightColorScheme(
        primary = Burgundy,
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF3DCE3),
        onPrimaryContainer = Color(0xFF4A1024),
        inversePrimary = Color(0xFFFFB2C4),
        secondary = Color(0xFF3E6B5C),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFDCE9E2),
        onSecondaryContainer = Color(0xFF14524C),
        tertiary = Color(0xFF4A4A8C),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFE2E2F2),
        onTertiaryContainer = Color(0xFF2B2A6E),
        background = Color(0xFFF4F3EF),
        onBackground = Color(0xFF1A1A1C),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1A1A1C),
        surfaceVariant = Color(0xFFECEAE3),
        onSurfaceVariant = Color(0xFF7A7A72),
        surfaceTint = Burgundy,
        inverseSurface = Color(0xFF232327),
        inverseOnSurface = Color(0xFFF4F3EF),
        error = Color(0xFFBA1A1A),
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF93000A),
        outline = Color(0xFFC9C6BC),
        outlineVariant = Color(0xFFE3E1D9),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFFFFFFFF),
        surfaceDim = Color(0xFFE8E6DE),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFBFAF6),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFFFFFFF),
        surfaceContainerHighest = Color(0xFFECEAE3),
    )

    val Dark = darkColorScheme(
        primary = Color(0xFFE8573E),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFF4A1024),
        onPrimaryContainer = Color(0xFFFFD9E0),
        inversePrimary = Burgundy,
        secondary = Color(0xFF7FB8A8),
        onSecondary = Color(0xFF0B2E28),
        secondaryContainer = Color(0xFF14524C),
        onSecondaryContainer = Color(0xFFCDEAE2),
        tertiary = Color(0xFFA8A8E0),
        onTertiary = Color(0xFF1E1D4A),
        tertiaryContainer = Color(0xFF2B2A6E),
        onTertiaryContainer = Color(0xFFDFDFF5),
        background = Color(0xFF101013),
        onBackground = Color(0xFFECE9E2),
        surface = Color(0xFF1B1B20),
        onSurface = Color(0xFFECE9E2),
        surfaceVariant = Color(0xFF24242B),
        onSurfaceVariant = Color(0xFF9A9AA3),
        surfaceTint = Color(0xFFE8573E),
        inverseSurface = Color(0xFFECE9E2),
        inverseOnSurface = Color(0xFF1A1A1C),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF4A4A54),
        outlineVariant = Color(0xFF2E2E36),
        scrim = Color(0xFF000000),
        surfaceBright = Color(0xFF2A2A32),
        surfaceDim = Color(0xFF101013),
        surfaceContainerLowest = Color(0xFF0B0B10),
        surfaceContainerLow = Color(0xFF16161B),
        surfaceContainer = Color(0xFF1B1B20),
        surfaceContainerHigh = Color(0xFF212129),
        surfaceContainerHighest = Color(0xFF24242B),
    )
}
