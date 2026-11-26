package app.mutadio.viz

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import kotlin.math.sqrt
import org.junit.Test

class ReceiverGoldenTest {

    @Test
    fun `the catalogue is the five receivers in cycle order`() {
        assertThat(Receivers.all.map { it.id })
            .containsExactly("matrix", "starfield", "tunnel", "skyline", "spectrum")
            .inOrder()
        assertThat(Receivers.all.map { it.label })
            .containsExactly("MATRIX", "STARFIELD", "TUNNEL", "SKYLINE", "SPECTRUM")
            .inOrder()
        assertThat(Receivers.byId("tunnel").id).isEqualTo("tunnel")
        assertThat(Receivers.byId("not-a-receiver").id).isEqualTo("matrix")
    }

    @Test
    fun `every receiver draws a deterministic 48 by 22 frame`() {
        Receivers.all.forEach { receiver ->
            val first = run(receiver, frames = 75)
            val second = run(receiver, frames = 75)

            assertThat(second).isEqualTo(first)
            val lines = first.lines()
            assertThat(lines).hasSize(22)
            assertThat(lines.all { it.length == 48 }).isTrue()
        }
    }

    @Test
    fun `every receiver refuses to write outside a small grid`() {
        Receivers.all.forEach { receiver ->
            val grid = GlyphGrid(cols = 7, rows = 3)
            receiver.reset(SEED)
            var frame = 0
            repeat(40) {
                frame += 1
                receiver.frame(grid, fixedSpectrum(frame), frame * FRAME_MS)
            }

            val lines = grid.toAscii().lines()
            assertThat(lines).hasSize(3)
            assertThat(lines.all { it.length == 7 }).isTrue()
        }
    }

    @Test
    fun `matrix matches the 10 45 and 90 frame goldens`() = verifyGolden("matrix")

    @Test
    fun `starfield matches the 10 45 and 90 frame goldens`() = verifyGolden("starfield")

    @Test
    fun `tunnel matches the 10 45 and 90 frame goldens`() = verifyGolden("tunnel")

    @Test
    fun `skyline matches the 10 45 and 90 frame goldens`() = verifyGolden("skyline")

    @Test
    fun `spectrum matches the 10 45 and 90 frame goldens`() = verifyGolden("spectrum")

    private fun verifyGolden(id: String) {
        val receiver = Receivers.byId(id)
        val grid = GlyphGrid()
        receiver.reset(SEED)

        var frame = 0
        for (target in MILESTONES) {
            while (frame < target) {
                frame += 1
                receiver.frame(grid, fixedSpectrum(frame), frame * FRAME_MS)
            }
            val actual = grid.toAscii()
            val golden = File(goldenDirectory(), "$id-$target.txt")
            if (updateGoldens()) {
                golden.parentFile?.mkdirs()
                golden.writeText(actual)
            } else {
                assertWithMessage(
                    "missing golden ${golden.path}; run with -Dmutadio.updateGoldens=true",
                ).that(golden.isFile).isTrue()
                assertThat(actual).isEqualTo(golden.readText())
            }
        }
    }

    private fun run(receiver: Receiver, frames: Int): String {
        val grid = GlyphGrid()
        receiver.reset(SEED)
        for (frame in 1..frames) {
            receiver.frame(grid, fixedSpectrum(frame), frame * FRAME_MS)
        }
        return grid.toAscii()
    }

    /**
     * A synthetic frame built only from integer arithmetic, so the goldens are
     * identical on every JVM. The tilt keeps high bands quieter, as on a real
     * mix, while bass, mid and treble average their band groups.
     */
    private fun fixedSpectrum(frame: Int): Spectrum {
        val bands = FloatArray(BANDS)
        var bassSum = 0f
        var midSum = 0f
        var trebleSum = 0f
        var squareSum = 0f
        var bassCount = 0
        var midCount = 0
        var trebleCount = 0

        for (band in 0 until BANDS) {
            val saw = ((frame * 7 + band * 11) % 31) / 30f
            val grain = ((frame * 3 + band * 5) % 13) / 12f
            val tilt = 1f - 0.45f * band / (BANDS - 1)
            val value = (0.1f + 0.68f * saw * (0.55f + 0.45f * grain)) * tilt
            val level = value.coerceIn(0f, 1f)
            bands[band] = level

            val position = band.toFloat() / (BANDS - 1)
            when {
                position < 0.2f -> {
                    bassSum += level
                    bassCount += 1
                }

                position < 0.65f -> {
                    midSum += level
                    midCount += 1
                }

                else -> {
                    trebleSum += level
                    trebleCount += 1
                }
            }
            squareSum += level * level
        }

        return Spectrum(
            bands = bands,
            bass = if (bassCount > 0) bassSum / bassCount else 0f,
            mid = if (midCount > 0) midSum / midCount else 0f,
            treble = if (trebleCount > 0) trebleSum / trebleCount else 0f,
            energy = sqrt(squareSum / BANDS),
            isSynthetic = true,
        )
    }

    private fun goldenDirectory(): File {
        val working = File(System.getProperty("user.dir") ?: ".")
        val module = if (File(working, "src/test/resources").isDirectory) {
            working
        } else {
            File(working, "app")
        }
        return File(module, "src/test/resources/goldens")
    }

    private fun updateGoldens(): Boolean =
        (System.getProperty("mutadio.updateGoldens") ?: "false") == "true"

    private companion object {
        const val SEED = 9_731L
        const val FRAME_MS = 33L
        const val BANDS = 48
        val MILESTONES = listOf(10, 45, 90)
    }
}
