package app.mutadio.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mutadio.core.data.SavedStation
import app.mutadio.core.model.Station
import app.mutadio.ui.common.SectionHeader
import app.mutadio.ui.common.StationRow
import app.mutadio.ui.common.TerminalAction
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType

/**
 * Favourites and recents, all local. A star removes a favourite here and adds
 * a recent; export hands the whole library to the share sheet.
 */
@Composable
fun LibraryScreen(
    favourites: List<SavedStation>,
    recents: List<SavedStation>,
    onOpenStation: (Station) -> Unit,
    onToggleFavourite: (Station) -> Unit,
    onExport: () -> Unit,
) {
    val palette = LocalMutadioPalette.current
    val isEmpty = favourites.isEmpty() && recents.isEmpty()
    val favouriteIds = favourites.mapTo(HashSet()) { it.station.id }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Text(
                text = "LIBRARY",
                style = MutadioType.title.copy(fontWeight = FontWeight.Medium),
                color = palette.bright,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = if (isEmpty) {
                    "LOCAL ONLY · NOTHING LEAVES THE DEVICE"
                } else {
                    "${favourites.size} SAVED · ${recents.size} RECENTS"
                },
                style = MutadioType.micro,
                color = palette.dim,
            )
            Spacer(modifier = Modifier.height(20.dp))

            if (isEmpty) {
                EmptyLibrary()
            } else {
                SectionHeader(
                    title = "Favourites",
                    action = favourites.size.toString(),
                )
                if (favourites.isEmpty()) {
                    Text(
                        text = "NOTHING STARRED YET.",
                        style = MutadioType.meta,
                        color = palette.dim,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    StationList(
                        stations = favourites,
                        favouriteIds = favouriteIds,
                        onOpenStation = onOpenStation,
                        onToggleFavourite = onToggleFavourite,
                    )
                }

                if (recents.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    SectionHeader(
                        title = "Recents",
                        action = recents.size.toString(),
                    )
                    StationList(
                        stations = recents,
                        favouriteIds = favouriteIds,
                        onOpenStation = onOpenStation,
                        onToggleFavourite = onToggleFavourite,
                    )
                }
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            TerminalAction(
                label = "EXPORT LIBRARY",
                onClick = onExport,
                enabled = !isEmpty,
                modifier = Modifier.testTag("library-export"),
            )
        }
    }
}

@Composable
private fun StationList(
    stations: List<SavedStation>,
    favouriteIds: Set<String>,
    onOpenStation: (Station) -> Unit,
    onToggleFavourite: (Station) -> Unit,
) {
    val palette = LocalMutadioPalette.current

    stations.forEachIndexed { index, saved ->
        StationRow(
            station = saved.station,
            isFavourite = saved.station.id in favouriteIds,
            onOpen = { onOpenStation(saved.station) },
            onToggleFavourite = { onToggleFavourite(saved.station) },
        )
        if (index < stations.lastIndex) {
            HorizontalDivider(thickness = 1.dp, color = palette.line)
        }
    }
}

@Composable
private fun EmptyLibrary() {
    val palette = LocalMutadioPalette.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "NO SIGNALS SAVED",
            style = MutadioType.title.copy(fontWeight = FontWeight.Medium),
            color = palette.mid,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Star a station and it lands here.",
            style = MutadioType.meta,
            color = palette.dim,
        )
    }
}
