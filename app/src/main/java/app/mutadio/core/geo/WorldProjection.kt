package app.mutadio.core.geo

import kotlin.math.ceil
import kotlin.math.floor

/**
 * Equirectangular world projection used by the dot map. Screen coordinates are
 * normalised 0..1 with north at the top; values outside that range mean the
 * point is outside the current view and the canvas should clip it.
 *
 * The world is a 2:1 equirectangular field: at zoom 1 the full 360 x 180
 * degree world is visible, at zoom 2 a 180 degree longitude span is visible
 * around the centre, and so on. Longitudes wrap; the viewport latitude is
 * clamped to +/-85 degrees so the poles stay reachable without letting the
 * camera fall over the edge.
 */
object WorldProjection {

    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 8f
    const val MAX_LAT = 85f

    /** Projection of [lat]/[lon] into the view, in 0..1 screen fractions. */
    fun normalized(viewport: MapViewport, lat: Double, lon: Double): Pair<Float, Float> {
        val view = sanitize(viewport)
        val zoom = view.zoom.toDouble()
        val halfLonSpan = 180.0 / zoom
        val deltaLon = wrapDelta(lon - view.centerLon, halfLonSpan)
        val x = 0.5 + deltaLon / (halfLonSpan * 2.0)

        val halfLatSpan = 90.0 / zoom
        val clampedLat = lat.coerceIn(-90.0, 90.0)
        val y = 0.5 + (view.centerLat - clampedLat) / (halfLatSpan * 2.0)
        return x.toFloat() to y.toFloat()
    }

    /** Geographic coordinate under a normalised tap position. */
    fun unproject(viewport: MapViewport, x: Float, y: Float): LatLon {
        val view = sanitize(viewport)
        val lon = wrapLon(
            (view.centerLon + (x - 0.5f) * 360f / view.zoom).toFloat(),
        )
        val lat = (view.centerLat + (0.5f - y) * 180f / view.zoom)
            .toDouble()
            .coerceIn(-90.0, 90.0)
        return LatLon(lat, lon.toDouble())
    }

    /** Cluster cell size in degrees: 12 at zoom 1, 3 at zoom 4, floor 0.5. */
    fun cellDeg(zoom: Float): Double = (12.0 / zoom).coerceIn(0.5, 12.0)

    /** Clamps zoom/latitude, wraps longitude and normalises non-finite input. */
    fun sanitize(viewport: MapViewport): MapViewport = MapViewport(
        centerLon = wrapLon(viewport.centerLon),
        centerLat = viewport.centerLat
            .takeIf { it.isFinite() }
            ?.coerceIn(-MAX_LAT, MAX_LAT)
            ?: 0f,
        zoom = viewport.zoom
            .takeIf { it.isFinite() }
            ?.coerceIn(MIN_ZOOM, MAX_ZOOM)
            ?: MIN_ZOOM,
    )

    /** Wraps a longitude into -180..180, keeping the exact edges. */
    fun wrapLon(lon: Float): Float {
        if (!lon.isFinite()) return 0f
        var wrapped = lon % 360f
        if (wrapped < -180f) wrapped += 360f
        if (wrapped > 180f) wrapped -= 360f
        return if (wrapped == -0f) 0f else wrapped
    }

    /**
     * Pans by a fraction of the screen. Positive [dxFraction] moves the map
     * content right (west), positive [dyFraction] moves it down (north).
     * Latitude clamps to +/-85 and longitude wraps.
     */
    fun pan(viewport: MapViewport, dxFraction: Float, dyFraction: Float): MapViewport {
        val view = sanitize(viewport)
        val spanLon = 360f / view.zoom
        val spanLat = 180f / view.zoom
        return sanitize(
            view.copy(
                centerLon = view.centerLon - dxFraction * spanLon,
                centerLat = view.centerLat + dyFraction * spanLat,
            ),
        )
    }

    /**
     * Multiplies zoom by [factor] around a normalised screen focus, keeping
     * the geographic point under the focus fixed while it is inside the map.
     */
    fun zoomAround(
        viewport: MapViewport,
        factor: Float,
        focusX: Float,
        focusY: Float,
    ): MapViewport {
        val view = sanitize(viewport)
        val targetZoom = (view.zoom * factor)
            .takeIf { it.isFinite() }
            ?.coerceIn(MIN_ZOOM, MAX_ZOOM)
            ?: view.zoom
        val focus = unproject(view, focusX, focusY)
        val spanLon = 360f / targetZoom
        val spanLat = 180f / targetZoom
        return sanitize(
            MapViewport(
                centerLon = (focus.lon - (focusX - 0.5f) * spanLon).toFloat(),
                centerLat = (focus.lat + (focusY - 0.5f) * spanLat).toFloat(),
                zoom = targetZoom,
            ),
        )
    }

    /**
     * Moves [value] by whole turns into the half-open interval centred on
     * zero, except that the positive edge is kept when [value] sits exactly on
     * it. That preserves the documented zoom-1 edges: -180 -> 0, +180 -> 1.
     */
    private fun wrapDelta(value: Double, halfSpan: Double): Double {
        var delta = value
        if (delta > halfSpan) {
            delta -= ceil((delta - halfSpan) / 360.0) * 360.0
        } else if (delta < -halfSpan) {
            delta += ceil((-halfSpan - delta) / 360.0) * 360.0
        }
        return delta
    }
}
