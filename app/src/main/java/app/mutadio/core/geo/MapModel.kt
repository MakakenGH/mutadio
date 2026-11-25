package app.mutadio.core.geo

import app.mutadio.core.model.Station

/** A geographic coordinate in decimal degrees. */
data class LatLon(val lat: Double, val lon: Double)

/** Stations grouped into one map cell, centred on the mean member position. */
data class StationCluster(
    val centerLat: Double,
    val centerLon: Double,
    val stations: List<Station>,
) {
    val count: Int get() = stations.size
}
