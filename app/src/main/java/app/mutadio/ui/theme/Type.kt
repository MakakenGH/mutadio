package app.mutadio.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.mutadio.R

/**
 * The type scale is size / tracking in sp (display 28/1.8, title 18/1.6,
 * body 14/1.4, meta 12/1.2, micro 10/1.0) with a shared 1.35 line height.
 */
private const val LineHeightScale = 1.35f

val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

private fun terminalStyle(
    sizeSp: Float,
    trackingSp: Float,
    weight: FontWeight = FontWeight.Normal,
): TextStyle = TextStyle(
    fontFamily = JetBrainsMono,
    fontWeight = weight,
    fontSize = sizeSp.sp,
    lineHeight = (sizeSp * LineHeightScale).sp,
    letterSpacing = trackingSp.sp,
)

/** Semantic names for the five type steps; all labels are upper-case at call sites. */
object MutadioType {
    val display: TextStyle = terminalStyle(28f, 1.8f, FontWeight.Medium)
    val title: TextStyle = terminalStyle(18f, 1.6f, FontWeight.Medium)
    val body: TextStyle = terminalStyle(14f, 1.4f)
    val meta: TextStyle = terminalStyle(12f, 1.2f)
    val micro: TextStyle = terminalStyle(10f, 1.0f)
}

/** Every Material slot resolves to the bundled family, so nothing falls back to Roboto. */
val MutadioTypography = Typography(
    displayLarge = MutadioType.display,
    displayMedium = MutadioType.display,
    displaySmall = MutadioType.display,
    headlineLarge = MutadioType.title,
    headlineMedium = MutadioType.title,
    headlineSmall = MutadioType.title,
    titleLarge = MutadioType.title,
    titleMedium = MutadioType.title,
    titleSmall = MutadioType.title,
    bodyLarge = MutadioType.body,
    bodyMedium = MutadioType.body,
    bodySmall = MutadioType.meta,
    labelLarge = MutadioType.body,
    labelMedium = MutadioType.meta,
    labelSmall = MutadioType.micro,
)
