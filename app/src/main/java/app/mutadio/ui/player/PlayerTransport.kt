package app.mutadio.ui.player

import app.mutadio.playback.PlaybackUiState

/**
 * What the transport control shows for a playback state. Tuning, buffering,
 * retrying and playing all have a live attempt that can be paused, so they all
 * present Pause rather than a misleading Play triangle.
 */
internal enum class TransportMode {
    NONE,
    PLAY,
    PAUSE,
    UNAVAILABLE,
}

internal fun PlaybackUiState.transportMode(): TransportMode = when (this) {
    PlaybackUiState.Idle -> TransportMode.NONE
    is PlaybackUiState.Tuning,
    is PlaybackUiState.Buffering,
    is PlaybackUiState.Retrying,
    is PlaybackUiState.Playing,
    -> TransportMode.PAUSE
    is PlaybackUiState.Paused -> TransportMode.PLAY
    is PlaybackUiState.Failed -> TransportMode.UNAVAILABLE
}

internal fun PlaybackUiState.transportStateDescription(): String = when (this) {
    PlaybackUiState.Idle -> "Idle"
    is PlaybackUiState.Tuning -> "Tuning"
    is PlaybackUiState.Buffering -> "Buffering"
    is PlaybackUiState.Retrying -> "Retrying"
    is PlaybackUiState.Playing -> "Playing"
    is PlaybackUiState.Paused -> "Paused"
    is PlaybackUiState.Failed -> "Signal lost"
}
