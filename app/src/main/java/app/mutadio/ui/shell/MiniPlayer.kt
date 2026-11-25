package app.mutadio.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import app.mutadio.ui.theme.LocalMutadioPalette

/**
 * Reserved 56 dp slot above the tab bar on Explore and Library. Task 7 replaces
 * the empty body with the live mini player; the row and divider stay put either way.
 */
@Composable
fun MiniPlayerSlot(modifier: Modifier = Modifier) {
    val palette = LocalMutadioPalette.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(palette.surface)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawLine(
                    color = palette.line,
                    start = Offset(0f, stroke / 2f),
                    end = Offset(size.width, stroke / 2f),
                    strokeWidth = stroke,
                )
            },
    )
}
