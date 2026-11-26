package app.mutadio.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mutadio.core.geo.Geo
import app.mutadio.core.geo.LatLon
import app.mutadio.core.geo.StationCluster
import app.mutadio.core.model.Station
import app.mutadio.ui.common.stationMeta
import app.mutadio.ui.common.terminalClickable
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType
import java.util.Locale
import kotlin.math.abs

/**
 * The distance-sorted station list for one map cell. The title repeats the
 * cell label and cluster size (`48.0°N 13.0°E · 12 STATIONS`); every row is a
 * 48 dp terminal row that tunes the station and opens NOW.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StationSheet(
    cluster: StationCluster,
    onDismiss: () -> Unit,
    onOpenStation: (Station) -> Unit,
) {
    val palette = LocalMutadioPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val centre = remember(cluster) { LatLon(cluster.centerLat, cluster.centerLon) }
    val ordered = remember(cluster) {
        cluster.stations
            .map { station ->
                station to Geo.haversineKm(
                    centre,
                    LatLon(
                        station.latitude ?: cluster.centerLat,
                        station.longitude ?: cluster.centerLon,
                    ),
                )
            }
            .sortedBy { (_, distanceKm) -> distanceKm }
    }
    val countLabel = if (cluster.count == 1) "1 STATION" else "${cluster.count} STATIONS"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
        containerColor = palette.surface,
        contentColor = palette.bright,
        tonalElevation = 0.dp,
        scrimColor = palette.background.copy(alpha = 0.82f),
        contentWindowInsets = {
            WindowInsets.safeDrawing.only(
                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
            )
        },
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(32.dp)
                        .height(1.dp)
                        .background(palette.line),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .testTag("station-sheet"),
        ) {
            Text(
                text = "${coordinate(cluster.centerLat, 'N', 'S')} " +
                    "${coordinate(cluster.centerLon, 'E', 'W')} · $countLabel",
                style = MutadioType.title.copy(letterSpacing = 0.sp),
                color = palette.accent,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "DISTANCE FROM CELL CENTRE",
                style = MutadioType.micro,
                color = palette.dim,
            )
            Spacer(modifier = Modifier.height(8.dp))

            ordered.forEachIndexed { index, (station, distanceKm) ->
                StationSheetRow(
                    station = station,
                    distance = formatDistance(distanceKm),
                    onClick = { onOpenStation(station) },
                )
                if (index < ordered.lastIndex) {
                    HorizontalDivider(thickness = 1.dp, color = palette.line)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "TAP A STATION TO TUNE",
                style = MutadioType.micro,
                color = palette.dim,
            )
        }
    }
}

@Composable
private fun StationSheetRow(
    station: Station,
    distance: String,
    onClick: () -> Unit,
) {
    val palette = LocalMutadioPalette.current
    val description = "Play ${station.name}, $distance from the cell centre"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .terminalClickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "▸",
            style = MutadioType.body,
            color = palette.accent,
            modifier = Modifier.width(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = station.name,
                style = MutadioType.body,
                color = palette.bright,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stationMeta(station),
                style = MutadioType.meta,
                color = palette.dim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = distance,
            style = MutadioType.meta,
            color = palette.mid,
            maxLines = 1,
        )
    }
}

private fun coordinate(value: Double, positive: Char, negative: Char): String {
    val hemisphere = if (value >= 0) positive else negative
    return String.format(Locale.US, "%.1f°%s", abs(value), hemisphere)
}

private fun formatDistance(distanceKm: Double): String =
    if (distanceKm < 10.0) {
        String.format(Locale.US, "%.1f KM", distanceKm)
    } else {
        String.format(Locale.US, "%.0f KM", distanceKm)
    }
