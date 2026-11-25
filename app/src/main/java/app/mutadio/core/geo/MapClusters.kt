package app.mutadio.core.geo

import app.mutadio.core.model.Station
import kotlin.math.floor

/**
 * Groups map stations into square latitude/longitude cells. Stations without
 * coordinates (or with coordinates outside the world) are omitted from the map
 * but the caller keeps its original station list for search and playback.
 */
object MapClusters {

    fun cluster(stations: List<Station>, cellDeg: Double): List<StationCluster> {
        if (!cellDeg.isFinite() || cellDeg <= 0.0) return emptyList()

        val groups = LinkedHashMap<Cell, MutableList<Station>>()
        for (station in stations) {
            val lat = station.latitude ?: continue
            val lon = station.longitude ?: continue
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) continue

            val cell = Cell(
                latCell = floor((lat + 90.0) / cellDeg).toInt(),
                lonCell = floor((lon + 180.0) / cellDeg).toInt(),
            )
            groups.getOrPut(cell) { mutableListOf() } += station
        }

        return groups.entries
            .sortedWith(compareBy({ it.key.latCell }, { it.key.lonCell }))
            .map { (_, members) ->
                StationCluster(
                    centerLat = members.sumOf { checkNotNull(it.latitude) } / members.size,
                    centerLon = members.sumOf { checkNotNull(it.longitude) } / members.size,
                    stations = members.toList(),
                )
            }
    }

    private data class Cell(val latCell: Int, val lonCell: Int)
}
