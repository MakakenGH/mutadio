package app.mutadio.core.geo

import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Assert.assertThrows
import org.junit.Test

class WorldDotsTest {

    @Test
    fun `parse rejects short input and bad magic`() {
        assertThrows(IllegalArgumentException::class.java) {
            WorldDots.parse(ByteArray(0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WorldDots.parse(byteArrayOf('M'.code.toByte(), 'W'.code.toByte(), 'D'.code.toByte()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WorldDots.parse(header("BAD!", width = 4, height = 2))
        }
        assertThrows(IllegalArgumentException::class.java) {
            WorldDots.parse(header("MWD1", width = 4, height = 2))
        }
    }

    @Test
    fun `parse reads dimensions, bits and dot count`() {
        val bytes = header("MWD1", width = 4, height = 2) +
            byteArrayOf(0b0001_1001.toByte())

        val dots = WorldDots.parse(bytes)

        assertThat(dots.width).isEqualTo(4)
        assertThat(dots.height).isEqualTo(2)
        assertThat(dots.isLand(0, 0)).isTrue()
        assertThat(dots.isLand(3, 0)).isTrue()
        assertThat(dots.isLand(0, 1)).isTrue()
        assertThat(dots.isLand(1, 1)).isFalse()
        assertThat(dots.dotCount()).isEqualTo(3)
    }

    @Test
    fun `out of range coordinates are sea`() {
        val dots = WorldDots(ByteArray(720 * 360 / 8).also { it.fill(0xFF.toByte()) })

        assertThat(dots.isLand(-1, 0)).isFalse()
        assertThat(dots.isLand(720, 0)).isFalse()
        assertThat(dots.isLand(0, -1)).isFalse()
        assertThat(dots.isLand(0, 360)).isFalse()
        assertThat(dots.isLand(719, 359)).isTrue()
    }

    @Test
    fun `the committed asset matches the bake selftest`() {
        val file = assetFile()
        assertThat(file.isFile).isTrue()

        val dots = WorldDots.parse(file.readBytes())

        assertThat(dots.width).isEqualTo(720)
        assertThat(dots.height).isEqualTo(360)
        assertThat(dots.dotCount()).isEqualTo(85_959)
        assertThat(dots.isLand(landX(13.405), landY(52.52))).isTrue() // Berlin
        assertThat(dots.isLand(landX(10.0), landY(23.0))).isTrue() // Sahara
        assertThat(dots.isLand(landX(0.0), landY(-80.0))).isTrue() // Antarctica
        assertThat(dots.isLand(landX(-30.0), landY(0.0))).isFalse() // mid-Atlantic
        assertThat(dots.isLand(landX(-150.0), landY(0.0))).isFalse() // mid-Pacific
    }

    private fun assetFile(): File {
        val working = File(System.getProperty("user.dir") ?: ".")
        val module = if (File(working, "src/main/assets/world_dots.bin").isFile) {
            working
        } else {
            File(working, "app")
        }
        return File(module, "src/main/assets/world_dots.bin")
    }

    private fun landX(lon: Double): Int = ((lon + 180.0) / 0.5).toInt()
    private fun landY(lat: Double): Int = ((90.0 - lat) / 0.5).toInt()

    private fun header(magic: String, width: Int, height: Int): ByteArray =
        magic.toByteArray(Charsets.US_ASCII) +
            byteArrayOf(
                (width and 0xff).toByte(),
                (width shr 8).toByte(),
                (height and 0xff).toByte(),
                (height shr 8).toByte(),
            )
}
