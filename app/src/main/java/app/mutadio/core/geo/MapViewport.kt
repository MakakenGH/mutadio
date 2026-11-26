package app.mutadio.core.geo

/**
 * The map camera. [centerLon]/[centerLat] are decimal degrees and [zoom] is
 * the contract range 1 (whole world) to 8. Values are sanitised by
 * [WorldProjection.sanitize] before projection; constructing an out-of-range
 * viewport never throws.
 */
data class MapViewport(
    val centerLon: Float = 0f,
    val centerLat: Float = 0f,
    val zoom: Float = 1f,
)
