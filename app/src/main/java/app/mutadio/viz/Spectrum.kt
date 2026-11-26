package app.mutadio.viz

/**
 * One visualizer frame. [bands] is owned by the analyser or synthetic source
 * and reused on every call; receivers must read it before requesting the next
 * frame. [isSynthetic] is true when the motion did not come from decoded audio.
 */
data class Spectrum(
    val bands: FloatArray,
    val bass: Float,
    val mid: Float,
    val treble: Float,
    val energy: Float,
    val isSynthetic: Boolean,
)
