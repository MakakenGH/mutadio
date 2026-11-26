package app.mutadio.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import app.mutadio.MainActivity
import app.mutadio.MutadioApplication
import app.mutadio.R
import app.mutadio.core.data.LibraryRepository
import app.mutadio.core.data.SettingsRepository
import app.mutadio.core.model.Station
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Background radio playback. ExoPlayer and the MediaSession live here so
 * playback survives the activity; the UI only talks to a MediaController.
 *
 * Retry/fallback state cannot be represented by the standard MediaController
 * player events, so every state change is mirrored to connected controllers as
 * a JSON [PlaybackSnapshot] custom command. Controllers can request the current
 * snapshot and send tune/next/stop/sleep commands back.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var player: ExoPlayer
    private var session: MediaSession? = null
    private lateinit var library: LibraryRepository
    private lateinit var settings: SettingsRepository
    private lateinit var pcmTap: PcmTap

    private val playbackQueue = PlaybackQueue()
    private val fallback = FallbackController()
    private val recovery = FallbackRecoveryPolicy()

    private var currentStation: Station? = null
    private var candidates: List<StreamCandidate> = emptyList()
    private var candidateIndex = 0
    private var trackTitle: String? = null
    private var retryAttempt = 0
    private var fallbackActive = false
    private var retryJob: Job? = null
    private var recoveryJob: Job? = null
    private var sleepTimer: SleepTimer? = null
    private var uiState: PlaybackUiState = PlaybackUiState.Idle

    private val stateCommand = SessionCommand(ACTION_STATE, Bundle.EMPTY)

    private val customCommands = listOf(
        ACTION_TUNE,
        ACTION_NEXT,
        ACTION_STOP,
        ACTION_SLEEP,
        ACTION_CANCEL_SLEEP,
        ACTION_REQUEST_STATE,
        ACTION_RESTORE_PAUSED,
    ).map { SessionCommand(it, Bundle.EMPTY) }

    override fun onCreate() {
        super.onCreate()
        val graph = (application as MutadioApplication).graph
        library = graph.libraryRepository
        settings = graph.settingsRepository
        pcmTap = graph.pcmTap

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setChannelName(R.string.playback_channel_name)
                .build()
                .apply { setSmallIcon(R.drawable.ic_stat_mutadio) },
        )

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        player = ExoPlayer.Builder(this)
            .setRenderersFactory(TapRenderersFactory(this, pcmTap))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(playerListener)

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                // The notification must reveal the existing task instead of
                // stacking a second MainActivity on its Explore start route.
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setCallback(sessionCallback)
            .build()

        sleepTimer = SleepTimer(
            scope = serviceScope,
            onFade = { player.volume = it },
            onStop = { finishSleep() },
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (player.isPlaying) {
            Log.i(TAG, "task removed while playing; keeping playback")
        } else {
            stopSelf()
        }
    }

    override fun onDestroy() {
        retryJob?.cancel()
        recoveryJob?.cancel()
        sleepTimer?.cancel()
        serviceScope.cancel()
        session?.release()
        session = null
        player.release()
        super.onDestroy()
    }

    private val sessionCallback = object : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val privileged = isPrivilegedController(controller)
            val sessionCommands = if (privileged) {
                MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .apply { customCommands.forEach(::add) }
                    .build()
            } else {
                MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
            }
            // Untrusted apps must not get the standard setMediaItem/prepare/play
            // path either; that would bypass the custom-command check above.
            val playerCommands = if (privileged) {
                Player.Commands.Builder().addAllCommands().build()
            } else {
                Player.Commands.Builder().build()
            }
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(playerCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (!isPrivilegedController(controller)) {
                return Futures.immediateFuture(
                    SessionResult(SessionError.ERROR_NOT_SUPPORTED),
                )
            }
            val result = when (customCommand.customAction) {
                ACTION_TUNE -> tuneFromCommand(args)
                ACTION_NEXT -> {
                    playNext()
                    SessionResult.RESULT_SUCCESS
                }
                ACTION_STOP -> {
                    stopPlayback()
                    SessionResult.RESULT_SUCCESS
                }
                ACTION_SLEEP -> {
                    val minutes = args.getInt(ARG_MINUTES, 0)
                    if (minutes > 0) {
                        player.volume = 1f
                        sleepTimer?.start(minutes)
                        SessionResult.RESULT_SUCCESS
                    } else {
                        SessionResult.RESULT_ERROR_BAD_VALUE
                    }
                }
                ACTION_CANCEL_SLEEP -> {
                    cancelSleep()
                    SessionResult.RESULT_SUCCESS
                }
                ACTION_REQUEST_STATE -> {
                    sendSnapshot(controller)
                    SessionResult.RESULT_SUCCESS
                }
                ACTION_RESTORE_PAUSED -> restorePausedFromCommand(args)
                else -> SessionResult.RESULT_ERROR_NOT_SUPPORTED
            }
            return Futures.immediateFuture(SessionResult(result))
        }
    }

    private val playerListener = object : Player.Listener {

        override fun onPlaybackStateChanged(playbackState: Int) {
            val station = currentStation ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    if (fallbackActive || uiState is PlaybackUiState.Failed) return
                    if (uiState is PlaybackUiState.Buffering) return
                    publish(PlaybackUiState.Buffering(station))
                }
                Player.STATE_READY -> {
                    // READY is only a blip for a flapping stream: never reset
                    // the retry budget or candidate index here. Sustained
                    // playback does that in scheduleRecoveryRefresh().
                    fallbackActive = false
                    persistLastStation(station)
                    if (player.isPlaying) {
                        publishPlaying(station)
                    } else if (!player.playWhenReady && uiState !is PlaybackUiState.Failed) {
                        publish(PlaybackUiState.Paused(station, trackTitle))
                    }
                }
                Player.STATE_ENDED -> {
                    if (uiState !is PlaybackUiState.Failed) fail(station)
                }
                Player.STATE_IDLE -> {
                    if (uiState is PlaybackUiState.Failed ||
                        fallbackActive ||
                        retryJob?.isActive == true
                    ) {
                        return
                    }
                    if (currentStation == null) return
                    Log.i(TAG, "external stop; presenting Idle")
                    retryJob?.cancel()
                    retryJob = null
                    sleepTimer?.cancel()
                    player.volume = 1f
                    currentStation = null
                    candidates = emptyList()
                    trackTitle = null
                    playbackQueue.reset(emptyList())
                    player.clearMediaItems()
                    publish(PlaybackUiState.Idle)
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val station = currentStation ?: return
            if (isPlaying) {
                if (recovery.onPlayingChanged(true, SystemClock.elapsedRealtime())) {
                    scheduleRecoveryRefresh()
                }
                publishPlaying(station)
                return
            }
            recovery.onPlayingChanged(false, SystemClock.elapsedRealtime())
            recoveryJob?.cancel()
            recoveryJob = null
            if (fallbackActive || uiState is PlaybackUiState.Failed || uiState is PlaybackUiState.Idle) {
                return
            }
            if (!player.playWhenReady) {
                publish(PlaybackUiState.Paused(station, trackTitle))
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            handlePlayerError(error)
        }

        override fun onMetadata(metadata: Metadata) {
            val icyTitle = icyTitle(metadata) ?: return
            if (icyTitle == trackTitle) return
            trackTitle = icyTitle
            val station = currentStation ?: return
            when (uiState) {
                is PlaybackUiState.Playing -> publish(PlaybackUiState.Playing(station, icyTitle))
                is PlaybackUiState.Paused -> publish(PlaybackUiState.Paused(station, icyTitle))
                else -> Unit
            }
        }
    }

    private fun tuneFromCommand(args: Bundle): Int {
        val station = PlaybackSnapshotCodec.decodeStation(args.getString(ARG_STATION))
            ?: return SessionResult.RESULT_ERROR_BAD_VALUE
        val queue = PlaybackSnapshotCodec.decodeStations(args.getString(ARG_QUEUE))
        if (!startStation(station, queue, resetQueue = true)) {
            return SessionResult.RESULT_ERROR_BAD_VALUE
        }
        return SessionResult.RESULT_SUCCESS
    }

    private fun restorePausedFromCommand(args: Bundle): Int {
        if (player.playbackState != Player.STATE_IDLE || currentStation != null) {
            return SessionResult.RESULT_SUCCESS
        }
        val station = PlaybackSnapshotCodec.decodeStation(args.getString(ARG_STATION))
            ?: return SessionResult.RESULT_ERROR_BAD_VALUE
        if (httpCandidates(station).isEmpty()) {
            Log.w(TAG, "rejected paused restore for ${station.name}: no http(s) stream")
            return SessionResult.RESULT_ERROR_BAD_VALUE
        }

        retryJob?.cancel()
        retryJob = null
        player.pause()
        currentStation = station
        candidates = emptyList()
        candidateIndex = 0
        trackTitle = null
        fallbackActive = false
        retryAttempt = 0
        recovery.reset()
        playbackQueue.reset(listOf(station))
        Log.i(TAG, "restored ${station.name} as paused")
        publish(PlaybackUiState.Paused(station, null))
        return SessionResult.RESULT_SUCCESS
    }

    private fun startStation(
        station: Station,
        queue: List<Station>,
        resetQueue: Boolean,
    ): Boolean {
        val streamCandidates = httpCandidates(station)
        if (streamCandidates.isEmpty()) {
            Log.w(TAG, "rejected ${station.name}: no http(s) stream candidate")
            rejectStation(station)
            return false
        }

        retryJob?.cancel()
        retryJob = null
        currentStation = station
        candidates = streamCandidates
        candidateIndex = 0
        fallback.reset(candidates.size)
        recovery.reset()
        fallbackActive = false
        retryAttempt = 0
        trackTitle = null

        if (resetQueue) {
            playbackQueue.reset(
                listOf(station) + queue.filter {
                    it.id != station.id && httpCandidates(it).isNotEmpty()
                },
            )
        }

        if (!isEphemeral(station)) {
            library.recordPlayed(station)
        }

        Log.i(TAG, "tuning ${station.name} (${candidates[candidateIndex].url})")
        publish(PlaybackUiState.Tuning(station))
        startCandidate()
        return true
    }

    private fun startCandidate() {
        val station = currentStation ?: return
        val candidate = candidates.getOrNull(candidateIndex) ?: run {
            fail(station)
            return
        }

        player.setMediaItem(mediaItem(station, candidate))
        player.prepare()
        player.play()
    }

    private fun mediaItem(station: Station, candidate: StreamCandidate): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(station.name)
            .apply { trackTitle?.let { setArtist(it) } }
            .apply { station.faviconUrl?.let { setArtworkUri(Uri.parse(it)) } }
            .build()
        return MediaItem.Builder()
            .setMediaId(station.id)
            .setUri(candidate.url)
            .setMediaMetadata(metadata)
            .apply { if (candidate.isHls) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()
    }

    private fun handlePlayerError(error: PlaybackException) {
        val station = currentStation ?: return
        Log.w(TAG, "playback error for ${station.name}: ${error.errorCodeName}")
        recoveryJob?.cancel()
        recoveryJob = null
        recovery.onPlayingChanged(false, SystemClock.elapsedRealtime())
        fallbackActive = true

        when (val action = fallback.onError()) {
            is FallbackAction.Retry -> {
                retryAttempt += 1
                publish(PlaybackUiState.Retrying(station, retryAttempt))
                Log.i(TAG, "retrying ${station.name} in ${action.delayMs} ms")
                retryJob?.cancel()
                retryJob = serviceScope.launch {
                    delay(action.delayMs)
                    if (currentStation?.id != station.id) return@launch
                    if (!player.playWhenReady) {
                        Log.i(TAG, "retry held because playback is paused")
                        publish(PlaybackUiState.Paused(station, trackTitle))
                    } else {
                        startCandidate()
                    }
                }
            }
            FallbackAction.NextCandidate -> {
                candidateIndex += 1
                retryAttempt = 1
                fallback.reset((candidates.size - candidateIndex).coerceAtLeast(1))
                Log.i(TAG, "switching to stream candidate ${candidateIndex + 1} for ${station.name}")
                publish(PlaybackUiState.Retrying(station, retryAttempt))
                startCandidate()
            }
            FallbackAction.GiveUp -> fail(station)
        }
    }

    private fun publishPlaying(station: Station) {
        // A brief READY/playing blip must not restore the whole retry budget;
        // only scheduleRecoveryRefresh() may do that after sustained playback.
        fallbackActive = false
        persistLastStation(station)
        val current = uiState
        if (current is PlaybackUiState.Playing &&
            current.station.id == station.id &&
            current.trackTitle == trackTitle
        ) {
            return
        }
        publish(PlaybackUiState.Playing(station, trackTitle))
    }

    /**
     * One continuous playing span earns one refresh of the *current* stream
     * candidate's retry budget. The candidate index and the rest of the queue
     * stay put, so a later error retries the URL that actually worked instead
     * of falling back to the known-dead primary.
     */
    private fun scheduleRecoveryRefresh() {
        recoveryJob?.cancel()
        recoveryJob = serviceScope.launch {
            delay(recovery.thresholdMs)
            if (!player.isPlaying) return@launch
            if (!recovery.consumeSustainedRefresh(SystemClock.elapsedRealtime())) return@launch
            val station = currentStation ?: return@launch
            if (candidates.isEmpty()) return@launch
            fallback.reset((candidates.size - candidateIndex).coerceAtLeast(1))
            retryAttempt = 0
            Log.i(
                TAG,
                "sustained playback; refreshed retry budget for " +
                    "${station.name} candidate ${candidateIndex + 1}",
            )
        }
    }

    private fun persistLastStation(station: Station) {
        if (isEphemeral(station)) return
        if (settings.settings.value.lastStationId == station.id) return
        settings.update { it.copy(lastStationId = station.id) }
    }

    /**
     * A rejected tune must not leave the previous station's audio running
     * under a Failed screen. Clear the player, media item and queue before
     * publishing the truthful terminal state.
     */
    private fun rejectStation(station: Station) {
        retryJob?.cancel()
        retryJob = null
        recoveryJob?.cancel()
        recoveryJob = null
        sleepTimer?.cancel()
        player.volume = 1f
        currentStation = station
        candidates = emptyList()
        candidateIndex = 0
        trackTitle = null
        fallbackActive = false
        retryAttempt = 0
        recovery.reset()
        playbackQueue.reset(emptyList())
        publish(PlaybackUiState.Failed(station, null))
        player.pause()
        player.stop()
        player.clearMediaItems()
    }

    private fun isEphemeral(station: Station): Boolean =
        station.id == DEBUG_TEST_STATION_ID

    private fun fail(station: Station) {
        retryJob?.cancel()
        retryJob = null
        recoveryJob?.cancel()
        recoveryJob = null
        recovery.onPlayingChanged(false, SystemClock.elapsedRealtime())
        fallbackActive = false
        retryAttempt = 0
        val next = playbackQueue.advance()
        Log.w(TAG, "giving up on ${station.name}; next=${next?.name}")
        publish(PlaybackUiState.Failed(station, next))
        player.stop()
    }

    private fun playNext() {
        val failedNext = (uiState as? PlaybackUiState.Failed)?.next
        val next = failedNext ?: playbackQueue.advance()
        if (next == null) {
            stopPlayback()
            return
        }
        if (!startStation(next, queue = emptyList(), resetQueue = false)) {
            stopPlayback()
        }
    }

    private fun stopPlayback() {
        retryJob?.cancel()
        retryJob = null
        recoveryJob?.cancel()
        recoveryJob = null
        sleepTimer?.cancel()
        player.volume = 1f
        currentStation = null
        candidates = emptyList()
        trackTitle = null
        fallbackActive = false
        recovery.reset()
        player.pause()
        player.stop()
        player.clearMediaItems()
        publish(PlaybackUiState.Idle)
        stopSelf()
    }

    private fun finishSleep() {
        Log.i(TAG, "sleep timer elapsed; pausing")
        player.pause()
        player.volume = 1f
        val station = currentStation ?: return
        if (uiState !is PlaybackUiState.Failed && uiState !is PlaybackUiState.Idle) {
            publish(PlaybackUiState.Paused(station, trackTitle))
        }
    }

    private fun cancelSleep() {
        sleepTimer?.cancel()
        player.volume = 1f
    }

    private fun publish(state: PlaybackUiState) {
        uiState = state
        Log.i(TAG, "state ${state.describe()}")
        session?.broadcastCustomCommand(stateCommand, snapshotBundle())
    }

    private fun sendSnapshot(controller: MediaSession.ControllerInfo) {
        session?.sendCustomCommand(controller, stateCommand, snapshotBundle())
    }

    private fun snapshotBundle(): Bundle = Bundle().apply {
        putString(KEY_STATE, PlaybackSnapshotCodec.encode(uiState))
    }

    private fun icyTitle(metadata: Metadata): String? {
        for (index in 0 until metadata.length()) {
            val entry = metadata.get(index)
            if (entry is IcyInfo) {
                entry.title?.trim()?.takeIf(String::isNotEmpty)?.let { return it }
            }
        }
        return null
    }

    private fun httpCandidates(station: Station): List<StreamCandidate> =
        StreamResolver.candidates(station).filter { candidate ->
            candidate.url.startsWith("http://", ignoreCase = true) ||
                candidate.url.startsWith("https://", ignoreCase = true)
        }

    /**
     * Trusted/system controllers and the app's own controller get the custom
     * commands and the full standard player command set. Every other app is
     * restricted in both channels: no custom commands, and an empty
     * [Player.Commands] set so it cannot call setMediaItem/prepare/play.
     *
     * Media3 1.5.1's [MediaSession.ControllerInfo.isTrusted] only covers
     * system and notification-listener controllers; the app's own
     * MediaController is not "trusted" by that flag, so same-package/same-UID
     * is admitted explicitly.
     */
    private fun isPrivilegedController(controller: MediaSession.ControllerInfo): Boolean =
        ControllerTrust.isPrivileged(
            isTrusted = controller.isTrusted,
            packageName = controller.packageName,
            uid = controller.uid,
            appPackageName = packageName,
            appUid = Process.myUid(),
        )

    private fun PlaybackUiState.describe(): String = when (this) {
        PlaybackUiState.Idle -> "Idle"
        is PlaybackUiState.Tuning -> "Tuning(${station.name})"
        is PlaybackUiState.Buffering -> "Buffering(${station.name})"
        is PlaybackUiState.Playing -> "Playing(${station.name}, track=$trackTitle)"
        is PlaybackUiState.Paused -> "Paused(${station.name}, track=$trackTitle)"
        is PlaybackUiState.Retrying -> "Retrying(${station.name}, attempt=$attempt)"
        is PlaybackUiState.Failed -> "Failed(${station.name}, next=${next?.name})"
    }

    companion object {
        private const val TAG = "PlaybackService"
        private const val CHANNEL_ID = "mutadio_playback"

        const val ACTION_TUNE = "app.mutadio.playback.TUNE"
        const val ACTION_NEXT = "app.mutadio.playback.NEXT"
        const val ACTION_STOP = "app.mutadio.playback.STOP"
        const val ACTION_SLEEP = "app.mutadio.playback.SLEEP"
        const val ACTION_CANCEL_SLEEP = "app.mutadio.playback.CANCEL_SLEEP"
        const val ACTION_REQUEST_STATE = "app.mutadio.playback.REQUEST_STATE"
        const val ACTION_RESTORE_PAUSED = "app.mutadio.playback.RESTORE_PAUSED"
        const val ACTION_STATE = "app.mutadio.playback.STATE"

        /**
         * Reserved id for the debug background-check station. Its plays are
         * ephemeral: the service never records it in the library or persists
         * it as the last station, so scripts cannot pollute user data.
         */
        const val DEBUG_TEST_STATION_ID = "app.mutadio.debug-background-test"

        const val ARG_STATION = "station"
        const val ARG_QUEUE = "queue"
        const val ARG_MINUTES = "minutes"
        const val KEY_STATE = "state"
    }
}
