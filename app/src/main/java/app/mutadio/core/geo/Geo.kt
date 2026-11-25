package app.mutadio.core.geo

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Android-free spherical helpers. [project] is the equirectangular projection
 * used by the dot-matrix map; [haversineKm] orders stations by great-circle
 * distance.
 */
object Geo {

    private const val EARTH_RADIUS_KM = 6371.0

    fun project(p: LatLon): Pair<Float, Float> {
        val x = ((p.lon + 180.0) / 360.0).coerceIn(0.0, 1.0)
        val y = ((90.0 - p.lat) / 180.0).coerceIn(0.0, 1.0)
        return x.toFloat() to y.toFloat()
    }

    fun haversineKm(a: LatLon, b: LatLon): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val latA = Math.toRadians(a.lat)
        val latB = Math.toRadians(b.lat)
        val h = sin(dLat / 2).let { it * it } +
            cos(latA) * cos(latB) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS_KM * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
}
