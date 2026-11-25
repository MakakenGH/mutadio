package app.mutadio.playback

/**
 * Decides whether resuming a [PlaybackUiState.Paused] station can call
 * `play()` or must re-tune it first.
 *
 * A live paused stream is ready and resumes with `play()`. A service restore
 * has no media item, and the retry-held pause path leaves the controller in
 * `STATE_IDLE` with a media item: `play()` is a no-op in both cases, so the
 * station has to be prepared again through `tune()`.
 */
object PlaybackResumePolicy {

    fun requiresTune(mediaItemCount: Int, playerIdle: Boolean): Boolean =
        mediaItemCount == 0 || playerIdle
}
