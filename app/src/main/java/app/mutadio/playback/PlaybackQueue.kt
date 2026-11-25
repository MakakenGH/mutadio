package app.mutadio.playback

import app.mutadio.core.model.Station

/**
 * The ordered station queue for the current listening session. The station
 * being tuned starts as [current]; [advance] yields the next distinct station,
 * and resetting with a new list starts over.
 */
class PlaybackQueue(stations: List<Station> = emptyList()) {

    private var stations: List<Station> = distinct(stations)
    private var index: Int = if (this.stations.isEmpty()) -1 else 0

    val current: Station?
        get() = stations.getOrNull(index)

    fun advance(): Station? {
        if (index + 1 < stations.size) {
            index += 1
        } else {
            index = stations.size
        }
        return current
    }

    fun reset(stations: List<Station>) {
        this.stations = distinct(stations)
        index = if (this.stations.isEmpty()) -1 else 0
    }

    private fun distinct(stations: List<Station>): List<Station> =
        stations.distinctBy { it.id }
}
