package app.mutadio.playback

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import app.mutadio.core.data.LibraryRepository
import app.mutadio.core.data.SettingsRepository
import app.mutadio.core.model.Station
import app.mutadio.core.net.Directory
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * App-side facade over the playback service's MediaSession. The controller is
 * built asynchronously; commands are forwarded as JSON-encoded custom commands
 * and the service mirrors its full [PlaybackUiState] back the same way, so
 * retry and failure states survive the UI being backgrounded.
 */
class PlaybackRepository(
    private val context: Context,
    private val scope: CoroutineScope,
    private val directory: Directory,
    private val settings: SettingsRepository,
    private val library: LibraryRepository,
) {

    private val mutableState = MutableStateFlow<PlaybackUiState>(PlaybackUiState.Idle)
    val state: StateFlow<PlaybackUiState> = mutableState.asStateFlow()

    private val mutableSleepRemainingMs = MutableStateFlow(0L)
    val sleepRemainingMs: StateFlow<Long> = mutableSleepRemainingMs.asStateFlow()

    private val mutableSleepActive = MutableStateFlow(false)
    val isSleepActive: StateFlow<Boolean> = mutableSleepActive.asStateFlow()

    private var controller: MediaController? = null
    private var connecting = false
    private var pendingTune: Pair<Station, List<Station>>? = null
    private var sleepJob: Job? = null

    private val controllerListener = object : MediaController.Listener {
        override fun onCustomCommand(
            controller: MediaController,
            command: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (command.customAction == PlaybackService.ACTION_STATE) {
                args.getString(PlaybackService.KEY_STATE)
                    ?.let(PlaybackSnapshotCodec::decode)
                    ?.let(::applySnapshot)
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onDisconnected(controller: MediaController) {
            if (this@PlaybackRepository.controller === controller) {
                this@PlaybackRepository.controller = null
                if (mutableState.value !is PlaybackUiState.Idle) {
                    mutableState.value = PlaybackUiState.Idle
                }
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMetadata(metadata: Metadata) {
            for (index in 0 until metadata.length()) {
                val entry = metadata.get(index)
                if (entry is IcyInfo) {
                    entry.title?.trim()
                        ?.takeIf(String::isNotEmpty)
                        ?.let(::updateTrackTitle)
                    return
                }
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            val artist = mediaMetadata.artist?.toString()?.trim()
            if (!artist.isNullOrEmpty()) updateTrackTitle(artist)
        }
    }

    /** Connects once; never starts playback. */
    fun connect() {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java),
        )
        val future = MediaController.Builder(context, token)
            .setApplicationLooper(Looper.getMainLooper())
            .setListener(controllerListener)
            .buildAsync()
        future.addListener(
            {
                connecting = false
                val connected = try {
                    future.get()
                } catch (_: Exception) {
                    null
                }
                if (connected != null) {
                    controller = connected
                    connected.addListener(playerListener)
                    pendingTune?.let { (station, queue) ->
                        pendingTune = null
                        sendTune(station, queue)
                    }
                    send(PlaybackService.ACTION_REQUEST_STATE)
                    resolveLastStation()
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun tune(station: Station, queue: List<Station> = emptyList()) {
        mutableState.value = PlaybackUiState.Tuning(station)
        library.recordPlayed(station)
        if (controller == null) {
            pendingTune = station to queue
            connect()
        } else {
            sendTune(station, queue)
        }
    }

    fun toggle() {
        val current = mutableState.value
        val connected = controller
        if (connected == null) {
            if (current is PlaybackUiState.Paused) tune(current.station)
            return
        }
        if (current is PlaybackUiState.Paused && connected.playbackState == Player.STATE_IDLE) {
            tune(current.station)
        } else if (connected.isPlaying || connected.playWhenReady) {
            connected.pause()
        } else {
            connected.play()
        }
    }

    fun next() {
        send(PlaybackService.ACTION_NEXT)
    }

    fun stop() {
        send(PlaybackService.ACTION_STOP)
        sleepJob?.cancel()
        sleepJob = null
        mutableSleepActive.value = false
        mutableSleepRemainingMs.value = 0L
        mutableState.value = PlaybackUiState.Idle
    }

    fun setSleepTimer(minutes: Int?) {
        if (minutes == null || minutes <= 0) {
            cancelSleepTimer()
            return
        }
        send(
            PlaybackService.ACTION_SLEEP,
            Bundle().apply { putInt(PlaybackService.ARG_MINUTES, minutes) },
        )
        startSleepCountdown(minutes)
    }

    fun cancelSleepTimer(): Boolean {
        val wasActive = mutableSleepActive.value
        if (wasActive) send(PlaybackService.ACTION_CANCEL_SLEEP)
        sleepJob?.cancel()
        sleepJob = null
        mutableSleepActive.value = false
        mutableSleepRemainingMs.value = 0L
        return wasActive
    }

    private fun sendTune(station: Station, queue: List<Station>) {
        send(
            PlaybackService.ACTION_TUNE,
            Bundle().apply {
                putString(
                    PlaybackService.ARG_STATION,
                    PlaybackSnapshotCodec.encodeStation(station),
                )
                putString(
                    PlaybackService.ARG_QUEUE,
                    PlaybackSnapshotCodec.encodeStations(queue),
                )
            },
        )
    }

    private fun send(action: String, args: Bundle = Bundle.EMPTY) {
        controller?.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
    }

    private fun applySnapshot(next: PlaybackUiState) {
        val current = mutableState.value
        if (next is PlaybackUiState.Idle &&
            current is PlaybackUiState.Paused &&
            controller?.playbackState == Player.STATE_IDLE
        ) {
            return
        }
        mutableState.value = preserveTrackTitle(next, current)
    }

    private fun preserveTrackTitle(
        next: PlaybackUiState,
        current: PlaybackUiState,
    ): PlaybackUiState = when {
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

    private fun updateTrackTitle(title: String) {
        mutableState.update { current ->
            when (current) {
                is PlaybackUiState.Playing ->
                    if (title.equals(current.station.name, ignoreCase = true)) {
                        current
                    } else {
                        current.copy(trackTitle = title)
                    }

                is PlaybackUiState.Paused ->
                    if (title.equals(current.station.name, ignoreCase = true)) {
                        current
                    } else {
                        current.copy(trackTitle = title)
                    }

                else -> current
            }
        }
    }

    private fun startSleepCountdown(minutes: Int) {
        sleepJob?.cancel()
        var remaining = minutes.coerceAtLeast(0) * 60_000L
        mutableSleepActive.value = true
        mutableSleepRemainingMs.value = remaining
        sleepJob = scope.launch {
            while (remaining > 0) {
                delay(1_000L)
                remaining = (remaining - 1_000L).coerceAtLeast(0L)
                mutableSleepRemainingMs.value = remaining
            }
            mutableSleepActive.value = false
            sleepJob = null
        }
    }

    private fun resolveLastStation() {
        scope.launch {
            if (mutableState.value !is PlaybackUiState.Idle) return@launch
            if (controller?.playbackState != Player.STATE_IDLE) return@launch
            val id = settings.settings.value.lastStationId ?: return@launch
            val station = try {
                directory.station(id).data
            } catch (_: Exception) {
                null
            } ?: return@launch
            if (mutableState.value is PlaybackUiState.Idle &&
                controller?.playbackState == Player.STATE_IDLE
            ) {
                mutableState.value = PlaybackUiState.Paused(station, trackTitle = null)
                Log.i(TAG, "restored ${station.name} as paused")
            }
        }
    }

    private companion object {
        const val TAG = "PlaybackRepository"
    }
}
