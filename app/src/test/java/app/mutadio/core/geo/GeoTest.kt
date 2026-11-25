package app.mutadio.core.geo

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GeoTest {

    @Test
    fun `origin projects to the centre`() {
        assertThat(Geo.project(LatLon(0.0, 0.0))).isEqualTo(0.5f to 0.5f)
    }

    @Test
    fun `poles map to the top and bottom edges`() {
        assertThat(Geo.project(LatLon(90.0, 0.0))).isEqualTo(0.5f to 0f)
        assertThat(Geo.project(LatLon(-90.0, 0.0))).isEqualTo(0.5f to 1f)
    }

    @Test
    fun `antimeridian maps to the left and right edges`() {
        assertThat(Geo.project(LatLon(0.0, -180.0))).isEqualTo(0f to 0.5f)
        assertThat(Geo.project(LatLon(0.0, 180.0))).isEqualTo(1f to 0.5f)
    }

    @Test
    fun `out of range coordinates are clamped`() {
        assertThat(Geo.project(LatLon(100.0, 200.0))).isEqualTo(1f to 0f)
        assertThat(Geo.project(LatLon(-100.0, -200.0))).isEqualTo(0f to 1f)
    }

    @Test
    fun `berlin to paris is about 878 km`() {
        val berlin = LatLon(52.5200, 13.4050)
        val paris = LatLon(48.8566, 2.3522)

        assertThat(Geo.haversineKm(berlin, paris)).isWithin(5.0).of(878.0)
        assertThat(Geo.haversineKm(paris, berlin)).isWithin(1e-9).of(Geo.haversineKm(berlin, paris))
    }

    @Test
    fun `identical points have zero distance`() {
        val point = LatLon(35.6762, 139.6503)

        assertThat(Geo.haversineKm(point, point)).isEqualTo(0.0)
    }

    @Test
    fun `projection moves monotonically from north to south`() {
        val north = Geo.project(LatLon(60.0, 0.0)).second
        val equator = Geo.project(LatLon(0.0, 0.0)).second
        val south = Geo.project(LatLon(-60.0, 0.0)).second

        assertThat(north).isLessThan(equator)
        assertThat(equator).isLessThan(south)
        listOf(north, equator, south).forEach { y ->
            assertThat(y).isAtLeast(0f)
            assertThat(y).isAtMost(1f)
        }
    }
}
