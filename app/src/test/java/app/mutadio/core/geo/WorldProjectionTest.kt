package app.mutadio.core.geo

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WorldProjectionTest {

    @Test
    fun `zoom one shows the whole world with the dateline at the edges`() {
        val viewport = MapViewport()

        assertThat(WorldProjection.normalized(viewport, 0.0, -180.0).first)
            .isWithin(1e-6f).of(0f)
        assertThat(WorldProjection.normalized(viewport, 0.0, 180.0).first)
            .isWithin(1e-6f).of(1f)
        assertThat(WorldProjection.normalized(viewport, 90.0, 0.0).second)
            .isWithin(1e-6f).of(0f)
        assertThat(WorldProjection.normalized(viewport, -90.0, 0.0).second)
            .isWithin(1e-6f).of(1f)
    }

    @Test
    fun `zoom two around zero shows a 180 degree longitude span`() {
        val viewport = MapViewport(zoom = 2f)

        assertThat(WorldProjection.normalized(viewport, 0.0, -90.0).first)
            .isWithin(1e-6f).of(0f)
        assertThat(WorldProjection.normalized(viewport, 0.0, 90.0).first)
            .isWithin(1e-6f).of(1f)
        assertThat(WorldProjection.normalized(viewport, 0.0, -91.0).first)
            .isGreaterThan(1f)
        assertThat(WorldProjection.normalized(viewport, 0.0, 91.0).first)
            .isLessThan(0f)
    }

    @Test
    fun `longitudes wrap around the viewport centre`() {
        val viewport = MapViewport(centerLon = 179f, zoom = 2f)

        val (x, _) = WorldProjection.normalized(viewport, 0.0, -179.0)

        assertThat(x).isWithin(1e-6f).of(0.5111111f)
    }

    @Test
    fun `latitude input is clamped to the poles`() {
        val viewport = MapViewport(zoom = 2f)

        assertThat(WorldProjection.normalized(viewport, 120.0, 0.0).second)
            .isWithin(1e-6f).of(WorldProjection.normalized(viewport, 90.0, 0.0).second)
        assertThat(WorldProjection.normalized(viewport, -120.0, 0.0).second)
            .isWithin(1e-6f).of(WorldProjection.normalized(viewport, -90.0, 0.0).second)
    }

    @Test
    fun `cell degrees follow the zoom and clamp to half a degree`() {
        assertThat(WorldProjection.cellDeg(1f)).isEqualTo(12.0)
        assertThat(WorldProjection.cellDeg(4f)).isEqualTo(3.0)
        assertThat(WorldProjection.cellDeg(8f)).isEqualTo(1.5)
        assertThat(WorldProjection.cellDeg(100f)).isEqualTo(0.5)
        assertThat(WorldProjection.cellDeg(0.5f)).isEqualTo(12.0)
    }

    @Test
    fun `panning clamps latitude and wraps longitude`() {
        val panned = WorldProjection.pan(MapViewport(), dxFraction = 0f, dyFraction = 1f)
        assertThat(panned.centerLat).isEqualTo(85f)

        val west = WorldProjection.pan(
            MapViewport(centerLon = 170f, zoom = 2f),
            dxFraction = -0.1f,
            dyFraction = 0f,
        )
        assertThat(west.centerLon).isWithin(1e-4f).of(-172f)

        val limit = WorldProjection.pan(MapViewport(), dxFraction = 0f, dyFraction = -1f)
        assertThat(limit.centerLat).isEqualTo(-85f)
    }

    @Test
    fun `sanitize keeps the viewport inside its contract`() {
        val viewport = WorldProjection.sanitize(
            MapViewport(centerLon = 540f, centerLat = 120f, zoom = 42f),
        )

        assertThat(viewport.centerLon).isEqualTo(180f)
        assertThat(viewport.centerLat).isEqualTo(85f)
        assertThat(viewport.zoom).isEqualTo(8f)
    }

    @Test
    fun `inverse projection round trips a coordinate`() {
        val viewport = MapViewport(centerLon = 10f, centerLat = 40f, zoom = 2.5f)
        val (x, y) = WorldProjection.normalized(viewport, 35.0, 28.0)

        val point = WorldProjection.unproject(viewport, x, y)

        assertThat(point.lat).isWithin(1e-5).of(35.0)
        assertThat(point.lon).isWithin(1e-5).of(28.0)
    }

    @Test
    fun `zooming around a focus keeps that point fixed`() {
        val before = MapViewport(centerLon = 10f, centerLat = 20f, zoom = 2f)
        val focusX = 0.3f
        val focusY = 0.7f
        val focused = WorldProjection.unproject(before, focusX, focusY)

        val after = WorldProjection.zoomAround(before, factor = 2f, focusX = focusX, focusY = focusY)
        val (x, y) = WorldProjection.normalized(after, focused.lat, focused.lon)

        assertThat(after.zoom).isEqualTo(4f)
        assertThat(x).isWithin(1e-5f).of(focusX)
        assertThat(y).isWithin(1e-5f).of(focusY)
    }
}
