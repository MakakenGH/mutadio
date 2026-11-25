package app.mutadio.playback

/**
 * Applies a service snapshot to the UI state. State kind changes always apply;
 * an Idle snapshot is never suppressed, even when the controller is idle too.
 * A missing track title is filled from the previous state only when the same
 * station is still playing/paused, so a metadata race does not blank the line.
 */
internal object PlaybackStateReducer {

    fun apply(current: PlaybackUiState, next: PlaybackUiState): PlaybackUiState = when {
        next is PlaybackUiState.Playing &&
            next.trackTitle == null &&
            current is PlaybackUiState.Playing &&
            current.station.id == next.station.id -> next.copy(trackTitle = current.trackTitle)

        next is PlaybackUiState.Paused &&
            next.trackTitle == null &&
            current is PlaybackUiState.Paused &&
            current.station.id == next.station.id -> next.copy(trackTitle = current.trackTitle)

        else -> next
    }
}
