package app.mutadio.viz

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReceiverBehaviourTest {

    @Test
    fun `matrix head brightness follows treble`() {
        val receiver = Receivers.byId("matrix")
        val quiet = GlyphGrid()
        val loud = GlyphGrid()

        receiver.reset(SEED)
        receiver.frame(quiet, spectrum(treble = 0f), nowMs = 0L)
        receiver.reset(SEED)
        receiver.frame(loud, spectrum(treble = 1f), nowMs = 0L)

        var heads = 0
        for (column in 0 until quiet.cols) {
            val quietRow = bottomMostRow(quiet, column)
            val loudRow = bottomMostRow(loud, column)

            assertThat(quietRow).isAtLeast(0)
            assertThat(loudRow).isEqualTo(quietRow)

            val quietLevel = quiet.levelAt(column, quietRow)
            val loudLevel = loud.levelAt(column, loudRow)
            assertThat(quietLevel).isWithin(1e-6f).of(0.60f)
            assertThat(loudLevel).isWithin(1e-6f).of(1f)
            assertThat(quiet.charAt(column, quietRow)).isEqualTo('+')
            assertThat(loud.charAt(column, loudRow)).isEqualTo('@')
            heads += 1
        }

        assertThat(heads).isEqualTo(quiet.cols)
        assertThat(quiet.toAscii()).isNotEqualTo(loud.toAscii())
    }

    @Test
    fun `every receiver tolerates empty bands`() {
        val empty = Spectrum(
            bands = FloatArray(0),
            bass = 0.5f,
            mid = 0.5f,
            treble = 0.5f,
            energy = 0.5f,
            isSynthetic = true,
        )

        Receivers.all.forEach { receiver ->
            val grid = GlyphGrid()
            receiver.reset(SEED)
            repeat(12) { frame ->
                receiver.frame(grid, empty, frame * 33L)
            }
            assertThat(grid.toAscii().lines()).hasSize(22)
        }
    }

    private fun bottomMostRow(grid: GlyphGrid, column: Int): Int {
        for (row in grid.rows - 1 downTo 0) {
            if (grid.levelAt(column, row) > 0f) return row
        }
        return -1
    }

    private fun spectrum(treble: Float): Spectrum = Spectrum(
        bands = FloatArray(48) { 0.5f },
        bass = 0.4f,
        mid = 0.5f,
        treble = treble,
        energy = 0.6f,
        isSynthetic = true,
    )

    private companion object {
        const val SEED = 9_731L
    }
}
