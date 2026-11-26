package app.mutadio.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mutadio.core.geo.MapViewport
import app.mutadio.core.geo.WorldDots
import app.mutadio.core.model.Station
import app.mutadio.ui.common.OfflineBadge
import app.mutadio.ui.common.terminalClickable
import app.mutadio.ui.shell.StationQueues
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType
import java.util.Locale

/**
 * Full-screen world map. The shell deliberately removes its safe-drawing
 * padding on this route, so the screen owns its insets: the top bar pads for
 * the status bar, the hint pads for the navigation bar, and the sheet uses the
 * navigation-bar inset for its content.
 */
@Composable
fun MapScreen(
    state: MapUiState,
    dots: WorldDots,
    onLoad: () -> Unit,
    onViewportChange: (MapViewport) -> Unit,
    onSelect: (Double, Double) -> Unit,
    onClearSelection: () -> Unit,
    onOpenStation: (Station, List<Station>) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalMutadioPalette.current

    LaunchedEffect(Unit) { onLoad() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("map-screen"),
    ) {
        WorldMapCanvas(
            dots = dots,
            clusters = state.clusters,
            viewport = state.viewport,
            onViewportChange = onViewportChange,
            onTapCluster = { cluster ->
                if (cluster == null) {
                    onClearSelection()
                } else {
                    onSelect(cluster.centerLat, cluster.centerLon)
                }
            },
            selected = state.selected,
            modifier = Modifier.fillMaxSize(),
        )

        MapTopBar(
            state = state,
            onClose = onClose,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        Text(
            text = "PINCH TO ZOOM · TAP A CLUSTER",
            style = MutadioType.micro,
            color = palette.dim,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                    ),
                )
                .padding(bottom = 14.dp),
        )

        state.selected?.let { cluster ->
            StationSheet(
                cluster = cluster,
                onDismiss = onClearSelection,
                onOpenStation = { station ->
                    onOpenStation(
                        station,
                        StationQueues.map(
                            stations = cluster.stations,
                            centerLat = cluster.centerLat,
                            centerLon = cluster.centerLon,
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun MapTopBar(
    state: MapUiState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMutadioPalette.current
    val subtitle = when {
        state.loading -> "LOADING SIGNALS…"
        state.error != null -> "SIGNAL LOST · ${state.clusters.size} CLUSTERS"
        state.stations.isEmpty() -> "NO GEO SIGNALS"
        else -> "${state.stations.size} STATIONS · ${state.clusters.size} CLUSTERS · " +
            "Z ${formatZoom(state.viewport.zoom)}"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(palette.background)
            // The bar is opaque chrome; eat taps so a title tap cannot fall
            // through to a cluster hidden underneath (landscape full-bleed).
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                    ),
                )
                .heightIn(min = 56.dp)
                .testTag("map-top-bar")
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "WORLD MAP",
                    style = MutadioType.title,
                    color = palette.bright,
                )
                Text(
                    text = subtitle,
                    style = MutadioType.micro,
                    color = if (state.loading) palette.mid else palette.dim,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = "Close map" }
                    .terminalClickable(onClick = onClose)
                    .testTag("map-close"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "✕",
                    style = MutadioType.title,
                    color = palette.mid,
                )
            }
        }

        if (state.fromCache) {
            OfflineBadge(
                modifier = Modifier.padding(start = 16.dp, bottom = 8.dp),
            )
        }
        state.error?.let { error ->
            Text(
                text = "! $error",
                style = MutadioType.meta,
                color = palette.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }
}

private fun formatZoom(zoom: Float): String = String.format(Locale.US, "%.1f", zoom)
