package app.mutadio.core.geo

import kotlin.math.ceil
import kotlin.math.floor

/** One land dot in normalised screen coordinates. */
data class MapSample(val x: Float, val y: Float)

/**
 * Walks the visible part of the baked dot field and returns land samples in
 * view coordinates. Larger views use a coarser stride so the number of drawn
 * dots stays bounded (roughly 16,000 candidate cells) while zooming in adds
 * detail instead of noise. Samples are produced once per world cell, so the
 * dateline seam cannot draw duplicates.
 */
object MapSampler {

    private const val CELL_DEG = 0.5

    /** 4 at zoom 1-1.9, 2 at 2-3.9, 1 above. */
    fun stride(zoom: Float): Int = when {
        zoom < 2f -> 4
        zoom < 4f -> 2
        else -> 1
    }

    fun sample(
        dots: WorldDots,
        viewport: MapViewport,
        stride: Int = stride(viewport.zoom),
    ): List<MapSample> {
        val view = WorldProjection.sanitize(viewport)
        val step = stride.coerceAtLeast(1)
        val zoom = view.zoom.toDouble()
        val spanLon = 360.0 / zoom
        val spanLat = 180.0 / zoom

        val startColumn = floor((view.centerLon - spanLon / 2.0 + 180.0) / CELL_DEG)
            .toInt()
        val columnCount = ceil(spanLon / CELL_DEG).toInt().coerceIn(1, dots.width)
        val firstColumn = nextStrideIndex(startColumn, step)
        val lastColumnExclusive = startColumn + columnCount

        val north = (view.centerLat + spanLat / 2.0).coerceAtMost(90.0)
        val south = (view.centerLat - spanLat / 2.0).coerceAtLeast(-90.0)
        val startRow = floor((90.0 - north) / CELL_DEG).toInt()
            .coerceIn(0, dots.height - 1)
        val endRow = ceil((90.0 - south) / CELL_DEG).toInt()
            .coerceIn(startRow + 1, dots.height)
        val firstRow = nextStrideIndex(startRow, step)

        val samples = ArrayList<MapSample>((columnCount / step + 1) * ((endRow - startRow) / step + 1))
        for (row in firstRow until endRow step step) {
            val lat = 90.0 - (row + 0.5) * CELL_DEG
            for (unwrapped in firstColumn until lastColumnExclusive step step) {
                val column = Math.floorMod(unwrapped, dots.width)
                if (!dots.isLand(column, row)) continue
                val lon = -180.0 + (unwrapped + 0.5) * CELL_DEG
                val (x, y) = WorldProjection.normalized(view, lat, lon)
                if (x !in 0f..1f || y !in 0f..1f) continue
                samples += MapSample(x, y)
            }
        }
        return samples
    }

    private fun nextStrideIndex(start: Int, stride: Int): Int =
        start + (stride - Math.floorMod(start, stride)) % stride
}
