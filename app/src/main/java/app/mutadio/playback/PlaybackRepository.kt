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
import androidx.media3.common.util.UnstableApi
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
 *
 * The service is the single owner of playback and the paused presentation. The
 * repository only restores Settings.lastStationId by asking the idle service to
 * present it paused (RESTORE_PAUSED), and never filters service snapshots.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackRepository(
    private val context: Context,
    private val scope: CoroutineScope,
    private val directory: Directory,
    private val settings: SettingsRepository,
    @Suppress("UNUSED_PARAMETER") library: LibraryRepository,
) : PlaybackSource {

    private val mutableState = MutableStateFlow<PlaybackUiState>(PlaybackUiState.Idle)
    override val state: StateFlow<PlaybackUiState> = mutableState.asStateFlow()

    private val mutableSleepRemainingMs = MutableStateFlow(0L)
    override val sleepRemainingMs: StateFlow<Long> = mutableSleepRemainingMs.asStateFlow()

    private val mutableSleepActive = MutableStateFlow(false)
    override val isSleepActive: StateFlow<Boolean> = mutableSleepActive.asStateFlow()

    private var controller: MediaController? = null
    private var connecting = false
    private var connectionTimeout: Job? = null
    private var connectionFailureReported = false
    private var awaitingFirstSnapshot = false
    private var userTuned = false
    private var restoreJob: Job? = null
    private var releasedController: MediaController? = null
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
                    ?.let(::handleSnapshot)
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onDisconnected(controller: MediaController) {
            connectionTimeout?.cancel()
            connectionTimeout = null
            connecting = false
            if (this@PlaybackRepository.controller === controller) {
                this@PlaybackRepository.controller = null
            }
            awaitingFirstSnapshot = false
            restoreJob?.cancel()
            restoreJob = null
            if (releasedController !== controller) {
                releasedController = controller
                controller.release()
            }
            if (mutableState.value !is PlaybackUiState.Idle) {
                mutableState.value = PlaybackUiState.Idle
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
        connectionFailureReported = false
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java),
        )
        val future = MediaController.Builder(context, token)
            .setApplicationLooper(Looper.getMainLooper())
            .setListener(controllerListener)
            .buildAsync()
        connectionTimeout?.cancel()
        connectionTimeout = scope.launch {
            delay(CONNECT_TIMEOUT_MS)
            if (connecting) {
                failConnection("timed out after ${CONNECT_TIMEOUT_MS} ms")
            }
        }
        future.addListener(
            {
                connectionTimeout?.cancel()
                connectionTimeout = null
                connecting = false
                val connected = try {
                    future.get()
                } catch (_: Exception) {
                    null
                }
                if (connected == null) {
                    failConnection("MediaController build failed")
                    return@addListener
                }
                if (!connected.isConnected) {
                    if (releasedController !== connected) {
                        releasedController = connected
                        connected.release()
                    }
                    failConnection("MediaController is not connected")
                    return@addListener
                }
                controller = connected
                connected.addListener(playerListener)
                awaitingFirstSnapshot = true
                pendingTune?.let { (station, queue) ->
                    pendingTune = null
                    sendTune(station, queue)
                }
                send(PlaybackService.ACTION_REQUEST_STATE)
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    /**
     * A connection failure or timeout must not leave a tune stuck on
     * "TUNING…". The pending command is dropped and the local state becomes a
     * truthful Failed (or Idle when no tune was waiting). One log per attempt.
     */
    private fun failConnection(reason: String) {
        if (connectionFailureReported) return
        connectionFailureReported = true
        connecting = false
        connectionTimeout?.cancel()
        connectionTimeout = null
        pendingTune = null
        Log.w(TAG, "playback service connection failed: $reason")
        val current = mutableState.value
        mutableState.value = when (current) {
            is PlaybackUiState.Tuning -> PlaybackUiState.Failed(current.station, null)
            else -> PlaybackUiState.Idle
        }
    }

    override fun tune(station: Station, queue: List<Station>) {
        userTuned = true
        restoreJob?.cancel()
        restoreJob = null
        mutableState.value = PlaybackUiState.Tuning(station)
        if (controller == null) {
            pendingTune = station to queue
            connect()
        } else {
            sendTune(station, queue)
        }
    }

    override fun toggle() {
        val current = mutableState.value
        val connected = controller
        if (connected == null) {
            if (current is PlaybackUiState.Paused) tune(current.station)
            return
        }
        if (current is PlaybackUiState.Paused) {
            val playerIdle = connected.playbackState == Player.STATE_IDLE
            if (PlaybackResumePolicy.requiresTune(connected.mediaItemCount, playerIdle)) {
                tune(current.station)
            } else {
                connected.play()
            }
            return
        }
        if (connected.isPlaying || connected.playWhenReady) {
            connected.pause()
        } else {
            connected.play()
        }
    }

    override fun next() {
        send(PlaybackService.ACTION_NEXT)
    }

    override fun stop() {
        userTuned = true
        restoreJob?.cancel()
        restoreJob = null
        send(PlaybackService.ACTION_STOP)
        sleepJob?.cancel()
        sleepJob = null
        mutableSleepActive.value = false
        mutableSleepRemainingMs.value = 0L
        mutableState.value = PlaybackUiState.Idle
    }

    override fun setSleepTimer(minutes: Int?) {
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

    override fun cancelSleepTimer(): Boolean {
        val wasActive = mutableSleepActive.value
        if (wasActive) send(PlaybackService.ACTION_CANCEL_SLEEP)
        sleepJob?.cancel()
        sleepJob = null
        mutableSleepActive.value = false
        mutableSleepRemainingMs.value = 0L
        return wasActive
    }

    private fun sendTune(station: Station, queue: List<Station>) {
        val connected = controller ?: return
        val future = connected.sendCustomCommand(
            SessionCommand(PlaybackService.ACTION_TUNE, Bundle.EMPTY),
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
        future.addListener(
            {
                val result = try {
                    future.get()
                } catch (_: Exception) {
                    null
                }
                if (result == null || result.resultCode != SessionResult.RESULT_SUCCESS) {
                    rejectTune(station)
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    /**
     * A rejected TUNE (a station with no playable URL) would otherwise leave
     * the local state in Tuning forever because the service never publishes a
     * snapshot for it.
     */
    private fun rejectTune(station: Station) {
        val current = mutableState.value
        if (current is PlaybackUiState.Tuning && current.station.id == station.id) {
            Log.w(TAG, "tune rejected for ${station.name}; presenting Failed")
            mutableState.value = PlaybackUiState.Failed(station, null)
        }
    }

    private fun send(action: String, args: Bundle = Bundle.EMPTY) {
        controller?.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
    }

    private fun handleSnapshot(snapshot: PlaybackUiState) {
        mutableState.value = PlaybackStateReducer.apply(mutableState.value, snapshot)
        if (!awaitingFirstSnapshot) return
        awaitingFirstSnapshot = false
        if (snapshot is PlaybackUiState.Idle && !userTuned) {
            restoreLastStation()
        }
    }

    private fun restoreLastStation() {
        if (userTuned || restoreJob != null) return
        restoreJob = scope.launch {
            val id = settings.settings.value.lastStationId ?: return@launch
            val station = try {
                directory.station(id).data
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } ?: return@launch
            if (userTuned) return@launch
            send(
                PlaybackService.ACTION_RESTORE_PAUSED,
                Bundle().apply {
                    putString(
                        PlaybackService.ARG_STATION,
                        PlaybackSnapshotCodec.encodeStation(station),
                    )
                },
            )
            Log.i(TAG, "asked service to restore ${station.name} as paused")
        }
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

    private companion object {
        const val TAG = "PlaybackRepository"
        const val CONNECT_TIMEOUT_MS = 10_000L
    }
}
