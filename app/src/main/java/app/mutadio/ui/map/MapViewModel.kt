package app.mutadio.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mutadio.core.data.SettingsRepository
import app.mutadio.core.geo.Geo
import app.mutadio.core.geo.LatLon
import app.mutadio.core.geo.MapClusters
import app.mutadio.core.geo.MapViewport
import app.mutadio.core.geo.StationCluster
import app.mutadio.core.geo.WorldProjection
import app.mutadio.core.model.Station
import app.mutadio.core.model.StationFilters
import app.mutadio.core.net.Directory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The map surface state: the directory's geolocated stations, the cells they
 * form at the current zoom, and the selected cell whose sheet is open.
 */
data class MapUiState(
    val stations: List<Station> = emptyList(),
    val clusters: List<StationCluster> = emptyList(),
    val viewport: MapViewport = MapViewport(),
    val loading: Boolean = true,
    val fromCache: Boolean = false,
    val error: String? = null,
    val selected: StationCluster? = null,
)

/**
 * Owns the map's one directory request and its camera. The directory client
 * caches the map layer for 24 hours, so [load] is idempotent for the life of
 * the ViewModel: revisiting the map must never trigger another request.
 *
 * Clustering is recomputed only when the zoom changes; panning reuses the
 * same cells and keeps the station list untouched. [log] is a no-op by default
 * so JVM tests do not touch `android.util.Log`; the app passes a debug logger.
 */
class MapViewModel(
    private val directory: Directory,
    settings: SettingsRepository,
    private val log: (String) -> Unit = {},
) : ViewModel() {

    private val filters = StationFilters(
        minBitrateKbps = settings.settings.value.minBitrateKbps,
        httpsOnly = settings.settings.value.httpsOnly,
    )

    private val _state = MutableStateFlow(MapUiState())
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    private var loadStarted = false

    fun load() {
        if (loadStarted) return
        loadStarted = true
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val result = directory.mapLayer(filters)
                log("map layer returned ${result.data.size} stations")
                _state.update { current ->
                    current.copy(
                        stations = result.data,
                        clusters = MapClusters.cluster(
                            result.data,
                            WorldProjection.cellDeg(current.viewport.zoom),
                        ),
                        loading = false,
                        fromCache = result.fromCache,
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(loading = false, error = ERROR_UNREACHABLE) }
            }
        }
    }

    /** Applies a camera change, rebuilding cells only when the zoom moved. */
    fun setViewport(viewport: MapViewport) {
        val sanitized = WorldProjection.sanitize(viewport)
        _state.update { current ->
            val zoomChanged = sanitized.zoom != current.viewport.zoom
            current.copy(
                viewport = sanitized,
                clusters = if (zoomChanged) {
                    MapClusters.cluster(
                        current.stations,
                        WorldProjection.cellDeg(sanitized.zoom),
                    )
                } else {
                    current.clusters
                },
                selected = if (zoomChanged) null else current.selected,
            )
        }
    }

    /**
     * Selects the cell nearest [cellLat]/[cellLon]. A tap more than one cell
     * away is treated as blank space and closes the sheet.
     *
     * The canvas performs the 24 dp screen hit test and passes a cluster centre,
     * so the cutoff is effectively bypassed on the normal path. It is retained
     * deliberately as future-proofing for direct/non-canvas callers (and for
     * the giant 12-degree cells at zoom 1): an unconnected geographic point
     * must not silently select the nearest cluster on the other side of it.
     */
    fun select(cellLat: Double, cellLon: Double) {
        if (!cellLat.isFinite() || !cellLon.isFinite()) {
            clearSelection()
            return
        }
        val current = _state.value
        if (current.clusters.isEmpty()) {
            clearSelection()
            return
        }
        val target = LatLon(cellLat, cellLon)
        val nearest = current.clusters.minByOrNull { cluster ->
            Geo.haversineKm(target, LatLon(cluster.centerLat, cluster.centerLon))
        }
        val cutoffKm = WorldProjection.cellDeg(current.viewport.zoom) * KM_PER_DEGREE
        val selected = nearest?.takeIf { cluster ->
            Geo.haversineKm(target, LatLon(cluster.centerLat, cluster.centerLon)) <= cutoffKm
        }
        _state.update { it.copy(selected = selected) }
    }

    fun clearSelection() {
        _state.update { it.copy(selected = null) }
    }

    private companion object {
        const val ERROR_UNREACHABLE = "DIRECTORY UNREACHABLE"
        const val KM_PER_DEGREE = 111.32
    }
}
