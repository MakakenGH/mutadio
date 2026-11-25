package app.mutadio.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import app.mutadio.core.model.Accent

val LocalMutadioPalette = staticCompositionLocalOf { GreenPalette }

private val MutadioShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(2.dp),
    large = RoundedCornerShape(2.dp),
    extraLarge = RoundedCornerShape(2.dp),
)

@Suppress("DEPRECATION")
@Composable
fun MutadioTheme(
    accent: Accent = Accent.GREEN,
    content: @Composable () -> Unit,
) {
    val palette = paletteFor(accent)
    val view = LocalView.current

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = palette.background.toArgb()
            window.decorView.setBackgroundColor(palette.background.toArgb())
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }

    CompositionLocalProvider(LocalMutadioPalette provides palette) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = palette.accent,
                onPrimary = palette.background,
                primaryContainer = palette.surface,
                onPrimaryContainer = palette.bright,
                inversePrimary = palette.mid,
                secondary = palette.mid,
                onSecondary = palette.background,
                secondaryContainer = palette.surface,
                onSecondaryContainer = palette.bright,
                tertiary = palette.bright,
                onTertiary = palette.background,
                tertiaryContainer = palette.surface,
                onTertiaryContainer = palette.bright,
                background = palette.background,
                onBackground = palette.bright,
                surface = palette.surface,
                onSurface = palette.bright,
                surfaceVariant = palette.surface,
                onSurfaceVariant = palette.mid,
                surfaceTint = palette.accent,
                inverseSurface = palette.bright,
                inverseOnSurface = palette.background,
                outline = palette.line,
                outlineVariant = palette.line,
                error = palette.error,
                onError = palette.background,
                errorContainer = palette.surface,
                onErrorContainer = palette.error,
                scrim = palette.background,
                surfaceBright = palette.surface,
                surfaceContainer = palette.surface,
                surfaceContainerHigh = palette.surface,
                surfaceContainerHighest = palette.surface,
                surfaceContainerLow = palette.surface,
                surfaceContainerLowest = palette.background,
                surfaceDim = palette.background,
            ),
            typography = MutadioTypography,
            shapes = MutadioShapes,
            content = content,
        )
    }
}
