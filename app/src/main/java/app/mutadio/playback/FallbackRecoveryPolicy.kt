package app.mutadio.playback

/**
 * Decides when playback has recovered enough to refresh the current stream
 * candidate's retry budget. A stream that becomes READY and drops again a
 * second later must not regain its full budget; only a continuous playing span
 * of at least [thresholdMs] earns one refresh. The candidate index itself is
 * never reset here, so a recovered fallback URL keeps being tried first.
 */
class FallbackRecoveryPolicy(
    val thresholdMs: Long = DEFAULT_THRESHOLD_MS,
) {

    private var playingSinceMs: Long? = null
    private var refreshedThisSpan = false

    /**
     * Records a playing transition. Returns true when this call starts a new
     * continuous playing span, so the caller can schedule one threshold wait.
     */
    fun onPlayingChanged(isPlaying: Boolean, nowMs: Long): Boolean {
        if (!isPlaying) {
            playingSinceMs = null
            refreshedThisSpan = false
            return false
        }
        if (playingSinceMs != null) return false
        playingSinceMs = nowMs
        refreshedThisSpan = false
        return true
    }

    /**
     * True exactly once per continuous playing span, after it has lasted at
     * least [thresholdMs]. A shorter span returns false forever.
     */
    fun consumeSustainedRefresh(nowMs: Long): Boolean {
        if (refreshedThisSpan) return false
        val since = playingSinceMs ?: return false
        if (nowMs - since < thresholdMs) return false
        refreshedThisSpan = true
        return true
    }

    fun reset() {
        playingSinceMs = null
        refreshedThisSpan = false
    }

    companion object {
        const val DEFAULT_THRESHOLD_MS = 10_000L
    }
}
