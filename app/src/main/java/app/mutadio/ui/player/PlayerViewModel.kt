package app.mutadio.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.mutadio.core.data.LibraryRepository
import app.mutadio.core.data.SettingsRepository
import app.mutadio.core.model.Station
import app.mutadio.playback.PlaybackSource
import app.mutadio.playback.PlaybackUiState
import app.mutadio.playback.stationOrNull
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Everything the Now Playing surface and the mini player need at once. */
data class PlayerUiState(
    val playback: PlaybackUiState = PlaybackUiState.Idle,
    val isFavourite: Boolean = false,
    val receiverId: String = PlayerReceivers.all.first().id,
    val sleepActive: Boolean = false,
    val sleepRemainingMs: Long = 0L,
) {
    val station: Station? get() = playback.stationOrNull

    val statusLine: String? get() = playback.statusLine()

    val trackTitle: String? get() = playback.presentedTrackTitle()

    /** ICY metadata prefixed for the Now Playing line. */
    val trackLine: String? get() = playback.trackLine()

    val failed: PlaybackUiState.Failed? get() = playback as? PlaybackUiState.Failed

    /** The failed state offers a next station only when the queue has one. */
    val canTryNext: Boolean get() = failed?.next != null
}

/**
 * Projects playback, the local library and settings into one screen state and
 * forwards transport, sleep, favourite and receiver actions. The playback
 * dependency is the Android-free [PlaybackSource] seam.
 */
class PlayerViewModel(
    private val playback: PlaybackSource,
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    val state: StateFlow<PlayerUiState> = combine(
        playback.state,
        library.library,
        settings.settings,
        playback.isSleepActive,
        playback.sleepRemainingMs,
    ) { playbackState, libraryState, settingsState, sleepActive, sleepRemaining ->
        val stationId = playbackState.stationOrNull?.id
        PlayerUiState(
            playback = playbackState,
            isFavourite = stationId != null &&
                libraryState.favourites.any { it.station.id == stationId },
            receiverId = PlayerReceivers.byId(settingsState.receiverId).id,
            sleepActive = sleepActive,
            sleepRemainingMs = sleepRemaining,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = currentState(),
    )

    /** Play/pause, or the next-station action while the signal is lost. */
    fun togglePlay() {
        if (playback.state.value is PlaybackUiState.Failed) {
            playback.next()
        } else {
            playback.toggle()
        }
    }

    fun toggleFavourite() {
        playback.state.value.stationOrNull?.let(library::toggleFavourite)
    }

    /** 15/30/60 minutes, or null for off. */
    fun setSleep(minutes: Int?) {
        playback.setSleepTimer(minutes)
    }

    fun nextReceiver() {
        val next = PlayerReceivers.next(settings.settings.value.receiverId)
        settings.update { it.copy(receiverId = next.id) }
    }

    private fun currentState(): PlayerUiState {
        val playbackState = playback.state.value
        val stationId = playbackState.stationOrNull?.id
        return PlayerUiState(
            playback = playbackState,
            isFavourite = stationId != null &&
                library.library.value.favourites.any { it.station.id == stationId },
            receiverId = PlayerReceivers.byId(settings.settings.value.receiverId).id,
            sleepActive = playback.isSleepActive.value,
            sleepRemainingMs = playback.sleepRemainingMs.value,
        )
    }
}

internal fun PlaybackUiState.statusLine(): String? = when (this) {
    is PlaybackUiState.Tuning -> "TUNING…"
    is PlaybackUiState.Buffering -> "BUFFERING…"
    is PlaybackUiState.Retrying -> "RETRYING…"
    else -> null
}

internal fun PlaybackUiState.presentedTrackTitle(): String? = when (this) {
    is PlaybackUiState.Playing -> trackTitle
    is PlaybackUiState.Paused -> trackTitle
    else -> null
}?.takeIf { it.isNotBlank() }

internal fun PlaybackUiState.trackLine(): String? =
    presentedTrackTitle()?.let { "▸ $it" }

/**
 * The receiver is an honest signal display: it only animates while audio is
 * actually playing and the user has not asked for reduced motion.
 */
internal fun shouldAnimateReceiver(
    reduceMotion: Boolean,
    playback: PlaybackUiState,
): Boolean = !reduceMotion && playback is PlaybackUiState.Playing
