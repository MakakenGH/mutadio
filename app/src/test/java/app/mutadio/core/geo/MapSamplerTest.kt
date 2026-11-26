package app.mutadio.core.geo

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MapSamplerTest {

    private val dots = dotsWithLandBox(latMin = -60.0, latMax = 60.0, lonMin = -60.0, lonMax = 60.0)

    @Test
    fun `stride follows the zoom bands`() {
        assertThat(MapSampler.stride(1f)).isEqualTo(4)
        assertThat(MapSampler.stride(1.9f)).isEqualTo(4)
        assertThat(MapSampler.stride(2f)).isEqualTo(2)
        assertThat(MapSampler.stride(3.9f)).isEqualTo(2)
        assertThat(MapSampler.stride(4f)).isEqualTo(1)
        assertThat(MapSampler.stride(8f)).isEqualTo(1)
    }

    @Test
    fun `sample count grows as the map zooms into land`() {
        val counts = listOf(1f, 2f, 4f).map { zoom ->
            MapSampler.sample(dots, MapViewport(zoom = zoom)).size
        }

        assertThat(counts).containsExactly(3_600, 10_800, 16_200).inOrder()
    }

    @Test
    fun `samples never repeat and stay inside the view`() {
        val viewports = listOf(
            MapViewport(),
            MapViewport(centerLon = 179f, zoom = 3f),
            MapViewport(centerLat = 84f, zoom = 5f),
        )

        viewports.forEach { viewport ->
            val samples = MapSampler.sample(dots, viewport)
            assertThat(samples.toSet()).hasSize(samples.size)
            assertThat(samples.all { it.x in 0f..1f && it.y in 0f..1f }).isTrue()
        }
    }

    @Test
    fun `only land cells are returned`() {
        val single = WorldDots(singleBit(column = 360, row = 180))

        val samples = MapSampler.sample(single, MapViewport(), stride = 1)

        assertThat(samples).hasSize(1)
        assertThat(samples.single().x).isWithin(1e-4f).of(0.5006944f)
        assertThat(samples.single().y).isWithin(1e-4f).of(0.5013889f)
    }

    @Test
    fun `an explicit stride override changes the sample count`() {
        val default = MapSampler.sample(dots, MapViewport())
        val dense = MapSampler.sample(dots, MapViewport(), stride = 2)

        assertThat(dense.size).isGreaterThan(default.size)
        assertThat(dense.toSet()).hasSize(dense.size)
    }

    private fun singleBit(column: Int, row: Int): ByteArray {
        val bits = ByteArray(720 * 360 / 8)
        val index = row * 720 + column
        bits[index / 8] = (1 shl (index % 8)).toByte()
        return bits
    }

    private fun dotsWithLandBox(
        latMin: Double,
        latMax: Double,
        lonMin: Double,
        lonMax: Double,
    ): WorldDots {
        val bits = ByteArray(720 * 360 / 8)
        for (row in 0 until 360) {
            val lat = 90.0 - (row + 0.5) * 0.5
            if (lat < latMin || lat > latMax) continue
            for (column in 0 until 720) {
                val lon = -180.0 + (column + 0.5) * 0.5
                if (lon < lonMin || lon > lonMax) continue
                val index = row * 720 + column
                bits[index / 8] = (bits[index / 8].toInt() or (1 shl (index % 8))).toByte()
            }
        }
        return WorldDots(bits)
    }
}
