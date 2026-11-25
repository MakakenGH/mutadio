package app.mutadio.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType
import coil.compose.AsyncImage

/**
 * A 32 dp station avatar. The `◍` glyph is always underneath the Coil image,
 * so loading, missing and error states share the same box with no layout gap.
 * HTTP-only favicons fail quietly; the glyph remains.
 */
@Composable
fun Favicon(url: String?, modifier: Modifier = Modifier) {
    val palette = LocalMutadioPalette.current

    Box(
        modifier = modifier
            .size(32.dp)
            .background(palette.surface)
            .border(width = 1.dp, color = palette.line)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "◍",
            style = MutadioType.body,
            color = palette.dim,
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}
