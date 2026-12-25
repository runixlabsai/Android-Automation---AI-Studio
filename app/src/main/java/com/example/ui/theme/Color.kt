package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class VisualVariation(
    val id: String,
    val displayName: String,
    val tagline: String
) {
    CYBER_CYAN(
        id = "cyber_cyan",
        displayName = "Electric Cyan",
        tagline = "Obsidian black with razor-sharp cyan & solar yellow highlights"
    ),
    SIGNAL_AMBER(
        id = "signal_amber",
        displayName = "Signal Amber",
        tagline = "Industrial charcoal with bold amber CTAs & crisp white ink"
    ),
    TAC_LIME(
        id = "tac_lime",
        displayName = "Tactical Lime",
        tagline = "Void dark canvas with unmistakable acid-lime action surfaces"
    ),
    MONO_STARK(
        id = "mono_stark",
        displayName = "OLED Monolith",
        tagline = "Pure #000000 black with stark white-on-black active controls"
    );

    companion object {
        fun fromId(id: String?): VisualVariation =
            entries.firstOrNull { it.id == id } ?: CYBER_CYAN
    }
}

@Immutable
data class CommandPalette(
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceInset: Color,
    val border: Color,
    val borderStrong: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val info: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val warn: Color,
    val warnContainer: Color,
    val safe: Color,
    val safeContainer: Color,
    val risk: Color,
    val riskContainer: Color
)

fun paletteFor(variation: VisualVariation): CommandPalette = when (variation) {
    VisualVariation.CYBER_CYAN -> CommandPalette(
        bg = Color(0xFF05070B),
        surface = Color(0xFF0E131B),
        surfaceElevated = Color(0xFF161F2C),
        surfaceInset = Color(0xFF090D14),
        border = Color(0xFF233247),
        borderStrong = Color(0xFF00E5FF),
        accent = Color(0xFF00E5FF),
        onAccent = Color(0xFF001418),
        accentSoft = Color(0xFF082930),
        info = Color(0xFF5CE1FF),
        textPrimary = Color(0xFFF6FAFF),
        textSecondary = Color(0xFFC5D5E8),
        textMuted = Color(0xFF8AA0BC),
        warn = Color(0xFFFFE600),
        warnContainer = Color(0xFF2B2600),
        safe = Color(0xFF00F5A0),
        safeContainer = Color(0xFF002B1C),
        risk = Color(0xFFFF4D6D),
        riskContainer = Color(0xFF330C15)
    )
    VisualVariation.SIGNAL_AMBER -> CommandPalette(
        bg = Color(0xFF09090B),
        surface = Color(0xFF141418),
        surfaceElevated = Color(0xFF1F1F26),
        surfaceInset = Color(0xFF0D0D10),
        border = Color(0xFF2F2F38),
        borderStrong = Color(0xFFFFB000),
        accent = Color(0xFFFFB000),
        onAccent = Color(0xFF140D00),
        accentSoft = Color(0xFF2B1F00),
        info = Color(0xFF60A5FA),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFD4D4DC),
        textMuted = Color(0xFF9A9AA8),
        warn = Color(0xFFFACC15),
        warnContainer = Color(0xFF2C2300),
        safe = Color(0xFF22C55E),
        safeContainer = Color(0xFF082914),
        risk = Color(0xFFFF3B30),
        riskContainer = Color(0xFF330D0B)
    )
    VisualVariation.TAC_LIME -> CommandPalette(
        bg = Color(0xFF060908),
        surface = Color(0xFF101715),
        surfaceElevated = Color(0xFF182420),
        surfaceInset = Color(0xFF090E0C),
        border = Color(0xFF243830),
        borderStrong = Color(0xFFA3FF12),
        accent = Color(0xFFA3FF12),
        onAccent = Color(0xFF0B1400),
        accentSoft = Color(0xFF1A2903),
        info = Color(0xFF38BDF8),
        textPrimary = Color(0xFFF4FFF8),
        textSecondary = Color(0xFFC2DBD0),
        textMuted = Color(0xFF83A394),
        warn = Color(0xFFFFBE0B),
        warnContainer = Color(0xFF2E2200),
        safe = Color(0xFF2CF59B),
        safeContainer = Color(0xFF052B1A),
        risk = Color(0xFFFF5470),
        riskContainer = Color(0xFF340D15)
    )
    VisualVariation.MONO_STARK -> CommandPalette(
        bg = Color(0xFF000000),
        surface = Color(0xFF111111),
        surfaceElevated = Color(0xFF1C1C1C),
        surfaceInset = Color(0xFF080808),
        border = Color(0xFF333333),
        borderStrong = Color(0xFFFFFFFF),
        accent = Color(0xFFFFFFFF),
        onAccent = Color(0xFF000000),
        accentSoft = Color(0xFF242424),
        info = Color(0xFF93C5FD),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFD9D9D9),
        textMuted = Color(0xFF9E9E9E),
        warn = Color(0xFFFDE047),
        warnContainer = Color(0xFF2B2400),
        safe = Color(0xFF4ADE80),
        safeContainer = Color(0xFF072913),
        risk = Color(0xFFF87171),
        riskContainer = Color(0xFF331010)
    )
}
