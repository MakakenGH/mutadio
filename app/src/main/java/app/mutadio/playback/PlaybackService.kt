package app.mutadio.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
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
class PlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var player: ExoPlayer
    private var session: MediaSession? = null
    private lateinit var library: LibraryRepository
    private lateinit var settings: SettingsRepository

    private val playbackQueue = PlaybackQueue()
    private val fallback = FallbackController()

    private var currentStation: Station? = null
    private var candidates: List<StreamCandidate> = emptyList()
    private var candidateIndex = 0
    private var trackTitle: String? = null
    private var retryAttempt = 0
    private var fallbackActive = false
    private var retryJob: Job? = null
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
    ).map { SessionCommand(it, Bundle.EMPTY) }

    override fun onCreate() {
        super.onCreate()
        val graph = (application as MutadioApplication).graph
        library = graph.libraryRepository
        settings = graph.settingsRepository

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
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(playerListener)

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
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
            val available = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .apply { customCommands.forEach(::add) }
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(available)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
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
                    if (fallbackActive) {
                        fallbackActive = false
                        retryAttempt = 0
                        candidateIndex = 0
                        fallback.reset(candidates.size)
                    }
                    if (player.isPlaying) {
                        publishPlaying(station)
                    } else if (!player.playWhenReady && uiState !is PlaybackUiState.Failed) {
                        publish(PlaybackUiState.Paused(station, trackTitle))
                    }
                }
                Player.STATE_ENDED -> {
                    if (uiState !is PlaybackUiState.Failed) fail(station)
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val station = currentStation ?: return
            if (isPlaying) {
                publishPlaying(station)
                return
            }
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
        startStation(station, queue, resetQueue = true)
        return SessionResult.RESULT_SUCCESS
    }

    private fun startStation(station: Station, queue: List<Station>, resetQueue: Boolean) {
        retryJob?.cancel()
        retryJob = null
        currentStation = station
        candidates = StreamResolver.candidates(station)
        candidateIndex = 0
        fallback.reset(candidates.size)
        fallbackActive = false
        retryAttempt = 0
        trackTitle = null

        if (resetQueue) {
            playbackQueue.reset(
                listOf(station) + queue.filter { it.id != station.id },
            )
        }

        library.recordPlayed(station)
        settings.update { it.copy(lastStationId = station.id) }

        if (candidates.isEmpty()) {
            Log.w(TAG, "no stream candidates for ${station.name}")
            fail(station)
            return
        }

        Log.i(TAG, "tuning ${station.name} (${candidates[candidateIndex].url})")
        publish(PlaybackUiState.Tuning(station))
        startCandidate()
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
        fallbackActive = true

        when (val action = fallback.onError()) {
            is FallbackAction.Retry -> {
                retryAttempt += 1
                publish(PlaybackUiState.Retrying(station, retryAttempt))
                Log.i(TAG, "retrying ${station.name} in ${action.delayMs} ms")
                retryJob?.cancel()
                retryJob = serviceScope.launch {
                    delay(action.delayMs)
                    if (currentStation?.id == station.id) startCandidate()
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
        fallbackActive = false
        retryAttempt = 0
        candidateIndex = 0
        fallback.reset(candidates.size)
        val current = uiState
        if (current is PlaybackUiState.Playing &&
            current.station.id == station.id &&
            current.trackTitle == trackTitle
        ) {
            return
        }
        publish(PlaybackUiState.Playing(station, trackTitle))
    }

    private fun fail(station: Station) {
        retryJob?.cancel()
        retryJob = null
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
        startStation(next, queue = emptyList(), resetQueue = false)
    }

    private fun stopPlayback() {
        retryJob?.cancel()
        retryJob = null
        sleepTimer?.cancel()
        player.volume = 1f
        currentStation = null
        candidates = emptyList()
        trackTitle = null
        fallbackActive = false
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
        const val ACTION_STATE = "app.mutadio.playback.STATE"

        const val ARG_STATION = "station"
        const val ARG_QUEUE = "queue"
        const val ARG_MINUTES = "minutes"
        const val KEY_STATE = "state"
    }
}
