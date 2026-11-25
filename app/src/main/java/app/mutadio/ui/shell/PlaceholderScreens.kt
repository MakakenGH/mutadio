package app.mutadio.ui.shell

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

@Composable
internal fun NowPlaceholder() {
    PaddedPlaceholder("NOW")
}

@Composable
internal fun MapPlaceholder() {
    PaddedPlaceholder("MAP")
}

@Composable
private fun PaddedPlaceholder(title: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        PlaceholderTitle(title)
    }
}

@Composable
private fun PlaceholderTitle(title: String) {
    val palette = LocalMutadioPalette.current

    Text(
        text = title,
        style = MutadioType.title,
        color = palette.bright,
    )
}
