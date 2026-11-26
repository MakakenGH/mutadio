package app.mutadio.viz

/**
 * One animated receiver style. Receivers are Android-free and deterministic
 * after [reset]: the same seed and frame times always produce the same grid.
 *
 * [frame] runs once per visualizer tick and must only write through
 * [GlyphGrid.putSafe], because a future smaller grid must never throw.
 */
interface Receiver {
    val id: String
    val label: String

    /** Restarts the animation from [seed]. */
    fun reset(seed: Long)

    fun frame(grid: GlyphGrid, spectrum: Spectrum, nowMs: Long)
}
