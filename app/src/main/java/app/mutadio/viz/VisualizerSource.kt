package app.mutadio.viz

import app.mutadio.playback.PcmTap

/**
 * Single source for visualizer frames. Fresh tap audio is analysed; when no
 * frame has arrived for two seconds (or none ever arrived) the clock-driven
 * synthetic spectrum takes over and says so with `isSynthetic`.
 *
 * Expected to be called from the UI thread. The analyser is rebuilt only when
 * the tap reports a different sample rate, so per-frame work does not allocate.
 */
class VisualizerSource(
    private val tap: PcmTap,
    private val synthetic: SyntheticSpectrum,
) {

    private var analyzer: SpectrumAnalyzer? = null
    private var analyzerRateHz = 0

    fun spectrum(nowMs: Long, playing: Boolean): Spectrum {
        val frame = tap.snapshot(nowMs)
            ?: return synthetic.next(nowMs, playing)

        val ageMs = nowMs - frame.capturedAtMs
        if (ageMs > MAX_REAL_AGE_MS) {
            return synthetic.next(nowMs, playing)
        }

        val current = analyzer
        if (current == null || analyzerRateHz != frame.sampleRateHz) {
            analyzer = SpectrumAnalyzer(frame.sampleRateHz)
            analyzerRateHz = frame.sampleRateHz
            return analyzer!!.analyze(frame, nowMs)
        }
        return current.analyze(frame, nowMs)
    }

    private companion object {
        const val MAX_REAL_AGE_MS = 2_000L
    }
}
