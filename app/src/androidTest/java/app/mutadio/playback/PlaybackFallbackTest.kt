package app.mutadio.playback

import android.content.ComponentName
import android.os.Bundle
import android.os.Looper
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.mutadio.MutadioApplication
import app.mutadio.core.model.Station
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Exercises the service's stop and restore paths without live radio: a refused
 * connection is retried through the fallback controller, and a restored paused
 * station has no media item until the repository's toggle re-tunes it.
 */
@RunWith(AndroidJUnit4::class)
class PlaybackFallbackTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val application = instrumentation.targetContext
        .applicationContext as MutadioApplication
    private val repository = application.graph.playbackRepository
    private val library = application.graph.libraryRepository
    private val settings = application.graph.settingsRepository

    @Test
    fun dead_stream_retries_then_next_at_end_goes_idle() {
        val station = deadStation("dead-stream-test")
        val originalLibrary = library.exportJson()
        val originalLastStation = settings.settings.value.lastStationId
        val seen = CopyOnWriteArrayList<PlaybackUiState>()

        try {
            runBlocking {
                val collector = launch(Dispatchers.Unconfined) {
                    repository.state.collect { seen += it }
                }
                try {
                    instrumentation.runOnMainSync {
                        repository.connect()
                        repository.tune(station)
                    }

                    val failed = withTimeout(20_000) {
                        repository.state.first { it is PlaybackUiState.Failed }
                    } as PlaybackUiState.Failed

                    assertEquals(station.id, failed.station.id)
                    assertNull(failed.next)
                    assertTrue(
                        seen.filterIsInstance<PlaybackUiState.Retrying>().isNotEmpty(),
                    )

                    instrumentation.runOnMainSync { repository.next() }

                    val idle = withTimeout(10_000) {
                        repository.state.first { it is PlaybackUiState.Idle }
                    }
                    assertEquals(PlaybackUiState.Idle, idle)
                } finally {
                    collector.cancel()
                }
            }
        } finally {
            stopRepository()
            library.importJson(originalLibrary)
            settings.update { it.copy(lastStationId = originalLastStation) }
        }
    }

    @Test
    fun restored_pause_does_not_autoplay_and_toggle_retunes() {
        val station = deadStation("restore-toggle-test")
        val originalLibrary = library.exportJson()
        val originalLastStation = settings.settings.value.lastStationId
        var controller: MediaController? = null

        try {
            runBlocking {
                controller = buildController()
                instrumentation.runOnMainSync { repository.stop() }
                waitForServiceIdle(controller!!)

                instrumentation.runOnMainSync {
                    controller?.sendCustomCommand(
                        SessionCommand(PlaybackService.ACTION_RESTORE_PAUSED, Bundle.EMPTY),
                        Bundle().apply {
                            putString(
                                PlaybackService.ARG_STATION,
                                PlaybackSnapshotCodec.encodeStation(station),
                            )
                        },
                    )
                }

                val paused = withTimeout(5_000) {
                    repository.state.first { it is PlaybackUiState.Paused }
                } as PlaybackUiState.Paused
                assertEquals(station.id, paused.station.id)

                delay(750)
                assertEquals(paused, repository.state.value)

                instrumentation.runOnMainSync { repository.toggle() }

                val attempted = withTimeout(10_000) {
                    repository.state.first {
                        it is PlaybackUiState.Tuning ||
                            it is PlaybackUiState.Buffering ||
                            it is PlaybackUiState.Retrying ||
                            it is PlaybackUiState.Failed
                    }
                }
                val attemptedStation = when (attempted) {
                    is PlaybackUiState.Tuning -> attempted.station
                    is PlaybackUiState.Buffering -> attempted.station
                    is PlaybackUiState.Retrying -> attempted.station
                    is PlaybackUiState.Failed -> attempted.station
                    else -> error("unreachable")
                }
                assertEquals(station.id, attemptedStation.id)
            }
        } finally {
            instrumentation.runOnMainSync {
                controller?.release()
                repository.stop()
            }
            library.importJson(originalLibrary)
            settings.update { it.copy(lastStationId = originalLastStation) }
        }
    }

    @Test
    fun rejected_tune_publishes_failed_instead_of_staying_tuning() {
        val station = deadStation("rejected-tune-test").copy(
            url = "ftp://127.0.0.1/never.mp3",
            resolvedUrl = null,
        )
        val originalLibrary = library.exportJson()
        val originalLastStation = settings.settings.value.lastStationId

        try {
            runBlocking {
                instrumentation.runOnMainSync {
                    repository.connect()
                    repository.tune(station)
                }

                val failed = withTimeout(10_000) {
                    repository.state.first { it is PlaybackUiState.Failed }
                } as PlaybackUiState.Failed

                assertEquals(station.id, failed.station.id)
                assertNull(failed.next)
            }
        } finally {
            stopRepository()
            library.importJson(originalLibrary)
            settings.update { it.copy(lastStationId = originalLastStation) }
        }
    }

    private fun buildController(): MediaController {
        val context = application.applicationContext
        return MediaController.Builder(
            context,
            SessionToken(context, ComponentName(context, PlaybackService::class.java)),
        )
            .setApplicationLooper(Looper.getMainLooper())
            .buildAsync()
            .get(10, TimeUnit.SECONDS)
    }

    private suspend fun waitForServiceIdle(controller: MediaController) {
        withTimeout(5_000) {
            while (true) {
                val idle = AtomicBoolean(false)
                instrumentation.runOnMainSync {
                    idle.set(
                        controller.playbackState == Player.STATE_IDLE &&
                            controller.mediaItemCount == 0,
                    )
                }
                if (idle.get()) return@withTimeout
                delay(50)
            }
        }
    }

    private fun stopRepository() {
        instrumentation.runOnMainSync { repository.stop() }
    }

    private fun deadStation(id: String): Station = Station(
        id = id,
        name = "Dead Stream Test",
        url = "http://127.0.0.1:1/never.mp3",
        resolvedUrl = null,
        homepage = null,
        faviconUrl = null,
        tags = emptyList(),
        country = "Test",
        countryCode = "ZZ",
        languages = emptyList(),
        votes = 0,
        codec = "MP3",
        bitrateKbps = 128,
        isHls = false,
        lastCheckOk = false,
        clickTrend = 0,
        latitude = null,
        longitude = null,
    )
}
