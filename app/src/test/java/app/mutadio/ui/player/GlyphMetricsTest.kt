package app.mutadio.ui.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The panel must measure a monospace advance with zero letter spacing before
 * it computes the spacing that makes each character occupy exactly one cell.
 */
class GlyphMetricsTest {

    @Test
    fun `zero-spacing advance is expanded to exactly one cell`() {
        val metrics = GlyphMetrics.compute(cellPx = 10f, advanceAtZeroSpacingPx = 6f)

        assertThat(metrics.textSizePx).isWithin(1e-6f).of(10.5f)
        assertThat(metrics.glyphInsetPx).isWithin(1e-6f).of(2f)
        assertThat(metrics.letterSpacingEm).isWithin(1e-6f).of(4f / 10.5f)
        assertThat(
            6f + metrics.letterSpacingEm * metrics.textSizePx,
        ).isWithin(1e-5f).of(10f)
    }

    @Test
    fun `a resized cell uses its own zero-spacing advance`() {
        val small = GlyphMetrics.compute(cellPx = 10f, advanceAtZeroSpacingPx = 6f)
        val large = GlyphMetrics.compute(cellPx = 20f, advanceAtZeroSpacingPx = 12.6f)

        assertThat(6f + small.letterSpacingEm * small.textSizePx)
            .isWithin(1e-5f)
            .of(10f)
        assertThat(12.6f + large.letterSpacingEm * large.textSizePx)
            .isWithin(1e-5f)
            .of(20f)
        assertThat(small.glyphInsetPx).isWithin(1e-6f).of(2f)
        assertThat(large.glyphInsetPx).isWithin(1e-6f).of(3.7f)
    }

    @Test
    fun `an advance wider than the cell never pulls glyphs backwards`() {
        val metrics = GlyphMetrics.compute(cellPx = 10f, advanceAtZeroSpacingPx = 12f)

        assertThat(metrics.letterSpacingEm).isEqualTo(0f)
        assertThat(metrics.glyphInsetPx).isEqualTo(0f)
    }
}
