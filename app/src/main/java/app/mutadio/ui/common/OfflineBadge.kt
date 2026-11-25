package app.mutadio.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

/** A warning-coloured chip explaining that results came from the local cache. */
@Composable
fun OfflineBadge(modifier: Modifier = Modifier) {
    val palette = LocalMutadioPalette.current

    Box(
        modifier = modifier
            .border(width = 1.dp, color = palette.warning)
            .background(palette.warning.copy(alpha = 0.06f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = "DIRECTORY UNREACHABLE · SHOWING CACHED",
            style = MutadioType.micro,
            color = palette.warning,
        )
    }
}
