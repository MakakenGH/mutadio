package app.mutadio.ui.shell

import app.mutadio.core.explore.HomeFeed
import app.mutadio.core.geo.Geo
import app.mutadio.core.geo.LatLon
import app.mutadio.core.model.Station

/**
 * Builds the visible-list playback queue for every UI tune path.
 *
 * The service prepends the tuned station and drops duplicate ids, so these
 * helpers only preserve the order a listener can see: search results (or the
 * home rails when the search is empty) on Explore, favourites then recents in
 * the Library, and the distance-sorted rows of a map cell.
 */
object StationQueues {

    fun explore(
        query: String,
        results: List<Station>,
        home: HomeFeed?,
        tuned: Station,
    ): List<Station> {
        // Explore shows search results only while the query is non-blank; use
        // the same rule here so a stale result list cannot become the queue for
        // a rail that is currently on screen.
        val visible = if (query.isBlank()) {
            home?.let { feed ->
                feed.trending + feed.loved + feed.quality + feed.verified
            } ?: emptyList()
        } else {
            results
        }
        return withoutTuned(visible, tuned)
    }

    fun library(
        favourites: List<Station>,
        recents: List<Station>,
        tuned: Station,
    ): List<Station> = withoutTuned(favourites + recents, tuned)

    /**
     * The sheet's visible order: nearest station first from the cell centre.
     * The tapped station stays in the list; the service removes it when it
     * normalises the queue.
     */
    fun map(
        stations: List<Station>,
        centerLat: Double,
        centerLon: Double,
    ): List<Station> = orderedByDistance(stations, centerLat, centerLon)
        .map { it.station }

    data class StationDistance(val station: Station, val distanceKm: Double)

    fun orderedByDistance(
        stations: List<Station>,
        centerLat: Double,
        centerLon: Double,
    ): List<StationDistance> {
        val centre = LatLon(centerLat, centerLon)
        return stations
            .distinctBy { it.id }
            .map { station ->
                StationDistance(
                    station = station,
                    distanceKm = Geo.haversineKm(
                        centre,
                        LatLon(
                            station.latitude ?: centerLat,
                            station.longitude ?: centerLon,
                        ),
                    ),
                )
            }
            .sortedBy { it.distanceKm }
    }

    private fun withoutTuned(stations: List<Station>, tuned: Station): List<Station> =
        stations
            .asSequence()
            .filter { it.id != tuned.id }
            .distinctBy { it.id }
            .toList()
}
