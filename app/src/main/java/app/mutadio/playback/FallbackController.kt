package app.mutadio.playback

sealed interface FallbackAction {
    data class Retry(val delayMs: Long) : FallbackAction
    data object NextCandidate : FallbackAction
    data object GiveUp : FallbackAction
}

/**
 * Pure retry policy for a station with [candidateCount] stream URLs. Each
 * candidate gets one retry per backoff entry; after those are exhausted the
 * next candidate is selected, and after the final candidate the controller
 * gives up. [reset] must be called before a fresh tune (and again whenever the
 * remaining candidate count changes).
 */
class FallbackController(
    private val backoffMs: LongArray = longArrayOf(500, 1_500),
) {

    private var candidateCount = 0
    private var candidateIndex = 0
    private var attemptIndex = 0

    fun reset(candidateCount: Int) {
        this.candidateCount = candidateCount.coerceAtLeast(0)
        candidateIndex = 0
        attemptIndex = 0
    }

    fun onError(): FallbackAction {
        if (attemptIndex < backoffMs.size) {
            return FallbackAction.Retry(backoffMs[attemptIndex++])
        }
        if (candidateIndex + 1 < candidateCount) {
            candidateIndex += 1
            attemptIndex = 0
            return FallbackAction.NextCandidate
        }
        return FallbackAction.GiveUp
    }
}
