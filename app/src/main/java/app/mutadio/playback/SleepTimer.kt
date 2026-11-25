package app.mutadio.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Sleep timer for the playback service. Playback fades during the final ten
 * seconds: the first callback is 1.0 at fade start, then 0.9 down to 0.0 at
 * one-second intervals, followed by [onStop] exactly when the total duration
 * elapses. Starting a new timer replaces the previous one.
 */
class SleepTimer(
    private val scope: CoroutineScope,
    private val onFade: (Float) -> Unit,
    private val onStop: () -> Unit,
) {

    private var job: Job? = null

    fun start(minutes: Int) {
        job?.cancel()
        val totalMs = minutes.coerceAtLeast(0) * 60_000L
        job = scope.launch {
            delay((totalMs - FADE_MS).coerceAtLeast(0L))
            onFade(1f)
            for (step in 1..FADE_STEPS) {
                delay(FADE_MS / FADE_STEPS)
                onFade((FADE_STEPS - step) / FADE_STEPS.toFloat())
            }
            onStop()
        }
    }

    /** @return true when a timer was running and has now been cancelled. */
    fun cancel(): Boolean {
        val running = job?.isActive == true
        job?.cancel()
        job = null
        return running
    }

    private companion object {
        const val FADE_STEPS = 10
        const val FADE_MS = 10_000L
    }
}
