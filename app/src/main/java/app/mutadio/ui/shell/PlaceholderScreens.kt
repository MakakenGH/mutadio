package app.mutadio.ui.shell

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

@Composable
internal fun ExplorePlaceholder() {
    val palette = LocalMutadioPalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        PlaceholderTitle("EXPLORE")
        Spacer(modifier = Modifier.height(20.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .border(width = 1.dp, color = palette.line)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = "SEARCH STATIONS",
                style = MutadioType.body,
                color = palette.dim,
            )
        }
    }
}

@Composable
internal fun LibraryPlaceholder() {
    val palette = LocalMutadioPalette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        PlaceholderTitle("LIBRARY")
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "NO SIGNALS SAVED",
                style = MutadioType.title,
                color = palette.mid,
            )
        }
    }
}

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
