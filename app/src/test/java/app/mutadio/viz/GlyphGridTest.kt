package app.mutadio.viz

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GlyphGridTest {

    @Test
    fun `default grid is 48 by 22 with the nine step ramp`() {
        val grid = GlyphGrid()

        assertThat(grid.cols).isEqualTo(48)
        assertThat(grid.rows).isEqualTo(22)
        assertThat(grid.ramp).isEqualTo(" ·:-=+*#%@")
    }

    @Test
    fun `put at the top left with full level renders the head glyph`() {
        val grid = GlyphGrid()

        grid.put(0, 0, 1f)

        assertThat(grid.toAscii().first()).isEqualTo('@')
    }

    @Test
    fun `putSafe ignores out of bounds writes`() {
        val grid = GlyphGrid()

        grid.putSafe(-1, 0, 1f)
        grid.putSafe(48, 0, 1f)
        grid.putSafe(0, -1, 1f)
        grid.putSafe(0, 22, 1f)

        assertThat(grid.toAscii()).isEqualTo(blankGrid())
    }

    @Test
    fun `put clamps out of bounds writes to the nearest cell`() {
        val grid = GlyphGrid()

        grid.put(-3, -4, 1f)
        grid.put(500, 500, 1f)

        val lines = grid.toAscii().lines()
        assertThat(lines.first().first()).isEqualTo('@')
        assertThat(lines.last().last()).isEqualTo('@')
    }

    @Test
    fun `put clamps the level to the ramp`() {
        val grid = GlyphGrid()

        grid.put(0, 0, 9f)
        grid.put(1, 0, -2f)

        val firstLine = grid.toAscii().lines().first()
        assertThat(firstLine[0]).isEqualTo('@')
        assertThat(firstLine[1]).isEqualTo(' ')
    }

    @Test
    fun `toAscii has exactly rows lines of cols characters`() {
        val grid = GlyphGrid()
        grid.putSafe(47, 21, 0.5f)

        val ascii = grid.toAscii()
        val lines = ascii.lines()

        assertThat(lines).hasSize(22)
        assertThat(lines.all { it.length == 48 }).isTrue()
        assertThat(ascii.endsWith('\n')).isFalse()
    }

    @Test
    fun `level zero renders a space`() {
        val grid = GlyphGrid()
        grid.put(7, 3, 0f)

        assertThat(grid.toAscii().lines()[3][7]).isEqualTo(' ')
        assertThat(grid.charAt(7, 3)).isEqualTo(' ')
    }

    @Test
    fun `ramp density is strictly increasing`() {
        val grid = GlyphGrid()
        val rendered = (0..9).map { step ->
            grid.put(0, 0, step / 9f)
            grid.charAt(0, 0)
        }

        assertThat(rendered).containsExactlyElementsIn(" ·:-=+*#%@".toList()).inOrder()
    }

    @Test
    fun `non finite levels are neutralised instead of reaching rounding`() {
        val grid = GlyphGrid()

        grid.put(0, 0, Float.NaN)
        grid.put(1, 0, Float.POSITIVE_INFINITY)
        grid.putSafe(2, 0, Float.NEGATIVE_INFINITY)

        assertThat(grid.levelAt(0, 0)).isEqualTo(0f)
        assertThat(grid.levelAt(1, 0)).isEqualTo(0f)
        assertThat(grid.toAscii()).isEqualTo(blankGrid())
    }

    @Test
    fun `clear forgets every cell`() {
        val grid = GlyphGrid()
        grid.put(7, 3, 1f)
        grid.put(20, 20, 0.7f)

        grid.clear()

        assertThat(grid.toAscii()).isEqualTo(blankGrid())
    }

    @Test
    fun `charAt and levelAt are safe outside the grid`() {
        val grid = GlyphGrid()

        assertThat(grid.charAt(-1, 0)).isEqualTo(' ')
        assertThat(grid.charAt(0, 22)).isEqualTo(' ')
        assertThat(grid.levelAt(48, 0)).isEqualTo(0f)
    }

    private fun blankGrid(): String =
        List(22) { " ".repeat(48) }.joinToString("\n")
}
