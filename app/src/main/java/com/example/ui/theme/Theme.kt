package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

val LocalCommandPalette = staticCompositionLocalOf { paletteFor(VisualVariation.CYBER_CYAN) }

val CommandColors: CommandPalette
    @Composable
    @ReadOnlyComposable
    get() = LocalCommandPalette.current

private val CommandShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(18.dp)
)

@Composable
fun AndroidAutomationTheme(
    variation: VisualVariation = VisualVariation.CYBER_CYAN,
    content: @Composable () -> Unit
) {
    val palette = paletteFor(variation)
    val scheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = palette.onAccent,
        primaryContainer = palette.accentSoft,
        onPrimaryContainer = palette.accent,
        secondary = palette.info,
        onSecondary = palette.bg,
        secondaryContainer = palette.surfaceInset,
        onSecondaryContainer = palette.textSecondary,
        tertiary = palette.warn,
        onTertiary = palette.bg,
        tertiaryContainer = palette.warnContainer,
        onTertiaryContainer = palette.warn,
        background = palette.bg,
        onBackground = palette.textPrimary,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceInset,
        onSurfaceVariant = palette.textMuted,
        outline = palette.border,
        outlineVariant = palette.borderStrong,
        error = palette.risk,
        onError = palette.bg,
        errorContainer = palette.riskContainer,
        onErrorContainer = palette.risk
    )
    CompositionLocalProvider(LocalCommandPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = CommandTypography,
            shapes = CommandShapes,
            content = content
        )
    }
}
