package app.mutadio.playback

import app.mutadio.core.model.Station
import kotlinx.coroutines.flow.StateFlow

/**
 * The playback commands and flows the UI depends on. [PlaybackRepository] is
 * the Android/Media3 implementation; keeping this seam Android-free lets the
 * ViewModel be tested on the JVM with a scripted source.
 */
interface PlaybackSource {
    val state: StateFlow<PlaybackUiState>
    val sleepRemainingMs: StateFlow<Long>
    val isSleepActive: StateFlow<Boolean>

    fun tune(station: Station, queue: List<Station> = emptyList())

    fun toggle()

    fun next()

    fun stop()

    fun setSleepTimer(minutes: Int?)

    fun cancelSleepTimer(): Boolean
}
