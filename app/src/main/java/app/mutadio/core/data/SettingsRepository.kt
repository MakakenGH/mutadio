package app.mutadio.core.data

import app.mutadio.core.model.Accent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File

/** User preferences persisted as one JSON file. */
@Serializable
data class Settings(
    val accent: Accent = Accent.GREEN,
    val minBitrateKbps: Int = 0,
    val httpsOnly: Boolean = true,
    val reduceMotion: Boolean = false,
    val receiverId: String = "matrix",
    val lastStationId: String? = null,
    val sleepDurationMinutes: Int = 30,
)

/**
 * Local settings backed by a single JSON file.
 *
 * Reads synchronously at construction. A missing, unreadable or corrupt file
 * (including an unknown [Accent] value) falls back to [Settings] defaults
 * rather than crashing. Updates are serialised with a JVM monitor and written
 * atomically before they are published to [settings].
 */
class SettingsRepository(file: File) {
    private val store = JsonStore(file)
    private val lock = Any()
    private val mutableSettings = MutableStateFlow(load())

    val settings: StateFlow<Settings> = mutableSettings.asStateFlow()

    fun update(transform: (Settings) -> Settings) {
        synchronized(lock) {
            val next = transform(mutableSettings.value)
            try {
                store.write(localJson.encodeToString(next))
            } catch (_: Exception) {
                // Keep the newest state in memory when the disk write fails;
                // update() has no failure channel.
            }
            mutableSettings.value = next
        }
    }

    private fun load(): Settings {
        val text = store.read() ?: return Settings()
        return try {
            localJson.decodeFromString<Settings>(text)
        } catch (_: Exception) {
            Settings()
        }
    }
}
