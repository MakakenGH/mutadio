package app.mutadio.playback

import app.mutadio.core.model.Station
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** What the player surface shows. Owned by the playback service/repository. */
sealed interface PlaybackUiState {
    data object Idle : PlaybackUiState

    data class Tuning(val station: Station) : PlaybackUiState

    data class Buffering(val station: Station) : PlaybackUiState

    data class Playing(val station: Station, val trackTitle: String?) : PlaybackUiState

    /** Last station is presented in NOW without autoplaying. */
    data class Paused(val station: Station, val trackTitle: String?) : PlaybackUiState

    data class Retrying(val station: Station, val attempt: Int) : PlaybackUiState

    data class Failed(val station: Station, val next: Station?) : PlaybackUiState
}

/** The station this state presents, or null while idle. */
val PlaybackUiState.stationOrNull: Station?
    get() = when (this) {
        PlaybackUiState.Idle -> null
        is PlaybackUiState.Tuning -> station
        is PlaybackUiState.Buffering -> station
        is PlaybackUiState.Playing -> station
        is PlaybackUiState.Paused -> station
        is PlaybackUiState.Retrying -> station
        is PlaybackUiState.Failed -> station
    }

/**
 * Transport DTO for [PlaybackUiState] across a MediaController custom command.
 * MediaController cannot forward Kotlin sealed states, and losing retry/failure
 * state when the UI is backgrounded would hide a dead stream.
 */
@Serializable
data class PlaybackSnapshot(
    val kind: String,
    val station: Station? = null,
    val trackTitle: String? = null,
    val attempt: Int = 0,
    val next: Station? = null,
)

object PlaybackSnapshotCodec {

    private const val KIND_IDLE = "idle"
    private const val KIND_TUNING = "tuning"
    private const val KIND_BUFFERING = "buffering"
    private const val KIND_PLAYING = "playing"
    private const val KIND_PAUSED = "paused"
    private const val KIND_RETRYING = "retrying"
    private const val KIND_FAILED = "failed"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(state: PlaybackUiState): String = json.encodeToString(
        PlaybackSnapshot.serializer(),
        when (state) {
            PlaybackUiState.Idle -> PlaybackSnapshot(KIND_IDLE)
            is PlaybackUiState.Tuning -> PlaybackSnapshot(KIND_TUNING, station = state.station)
            is PlaybackUiState.Buffering -> PlaybackSnapshot(KIND_BUFFERING, station = state.station)
            is PlaybackUiState.Playing -> PlaybackSnapshot(
                KIND_PLAYING,
                station = state.station,
                trackTitle = state.trackTitle,
            )
            is PlaybackUiState.Paused -> PlaybackSnapshot(
                KIND_PAUSED,
                station = state.station,
                trackTitle = state.trackTitle,
            )
            is PlaybackUiState.Retrying -> PlaybackSnapshot(
                KIND_RETRYING,
                station = state.station,
                attempt = state.attempt,
            )
            is PlaybackUiState.Failed -> PlaybackSnapshot(
                KIND_FAILED,
                station = state.station,
                next = state.next,
            )
        },
    )

    fun decode(text: String): PlaybackUiState? {
        val snapshot = try {
            json.decodeFromString(PlaybackSnapshot.serializer(), text)
        } catch (_: Exception) {
            return null
        }
        return when (snapshot.kind) {
            KIND_IDLE -> PlaybackUiState.Idle
            KIND_TUNING -> snapshot.station?.let(PlaybackUiState::Tuning)
            KIND_BUFFERING -> snapshot.station?.let(PlaybackUiState::Buffering)
            KIND_PLAYING -> snapshot.station?.let {
                PlaybackUiState.Playing(it, snapshot.trackTitle)
            }
            KIND_PAUSED -> snapshot.station?.let {
                PlaybackUiState.Paused(it, snapshot.trackTitle)
            }
            KIND_RETRYING -> snapshot.station?.let {
                PlaybackUiState.Retrying(it, snapshot.attempt)
            }
            KIND_FAILED -> snapshot.station?.let {
                PlaybackUiState.Failed(it, snapshot.next)
            }
            else -> null
        }
    }

    fun encodeStation(station: Station): String =
        json.encodeToString(Station.serializer(), station)

    fun decodeStation(text: String?): Station? {
        if (text.isNullOrBlank()) return null
        return try {
            json.decodeFromString(Station.serializer(), text)
        } catch (_: Exception) {
            null
        }
    }

    fun encodeStations(stations: List<Station>): String =
        json.encodeToString(ListSerializer(Station.serializer()), stations)

    fun decodeStations(text: String?): List<Station> {
        if (text.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString(ListSerializer(Station.serializer()), text)
        } catch (_: Exception) {
            emptyList()
        }
    }
}
