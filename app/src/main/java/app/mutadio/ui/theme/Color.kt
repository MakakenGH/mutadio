package app.mutadio.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import app.mutadio.core.model.Accent

/**
 * The nine phosphor tokens from the design. One palette exists per [Accent];
 * the default is green.
 */
@Immutable
data class AccentPalette(
    val background: Color,
    val surface: Color,
    val line: Color,
    val dim: Color,
    val mid: Color,
    val accent: Color,
    val bright: Color,
    val warning: Color,
    val error: Color,
)

val GreenPalette = AccentPalette(
    background = Color(0xFF0A0F0A),
    surface = Color(0xFF0E150F),
    line = Color(0xFF1E2B21),
    dim = Color(0xFF2E5B3C),
    mid = Color(0xFF4FAE6B),
    accent = Color(0xFF7CFC9A),
    bright = Color(0xFFD6FFE2),
    warning = Color(0xFFFFB454),
    error = Color(0xFFFF6B6B),
)

val AmberPalette = AccentPalette(
    background = Color(0xFF0F0B06),
    surface = Color(0xFF171008),
    line = Color(0xFF2B2114),
    dim = Color(0xFF5B432E),
    mid = Color(0xFFAE7F4F),
    accent = Color(0xFFFFB454),
    bright = Color(0xFFFFE6C8),
    warning = Color(0xFFFFB454),
    error = Color(0xFFFF6B6B),
)

val IcePalette = AccentPalette(
    background = Color(0xFF060D0F),
    surface = Color(0xFF091417),
    line = Color(0xFF142A2F),
    dim = Color(0xFF2E5B66),
    mid = Color(0xFF4F9EAE),
    accent = Color(0xFF8CD9FF),
    bright = Color(0xFFD6F4FF),
    warning = Color(0xFFFFB454),
    error = Color(0xFFFF6B6B),
)

fun paletteFor(accent: Accent): AccentPalette = when (accent) {
    Accent.GREEN -> GreenPalette
    Accent.AMBER -> AmberPalette
    Accent.ICE -> IcePalette
}
