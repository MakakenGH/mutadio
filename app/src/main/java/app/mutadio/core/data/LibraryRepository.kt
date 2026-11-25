package app.mutadio.core.data

import app.mutadio.core.model.Station
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File

/** A station and the moment it was saved, used for both favourites and recents. */
@Serializable
data class SavedStation(val station: Station, val savedAtMs: Long)

/** Favourites and listening history persisted together as one JSON file. */
@Serializable
data class LibrarySnapshot(
    val favourites: List<SavedStation> = emptyList(),
    val recents: List<SavedStation> = emptyList(),
)

/**
 * Local favourites and recently played stations.
 *
 * The API is synchronous, so mutations are serialised with a JVM monitor
 * instead of a coroutine [kotlinx.coroutines.sync.Mutex]; a mutex could not
 * guard these calls without blocking bridges. Each read-modify-write is
 * persisted atomically before the new snapshot is published to [library].
 * Favourites are newest-first; recents hold at most [MAX_RECENTS] unique
 * stations, also newest-first.
 */
class LibraryRepository(
    file: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val store = JsonStore(file)
    private val lock = Any()
    private val mutableLibrary = MutableStateFlow(load())

    val library: StateFlow<LibrarySnapshot> = mutableLibrary.asStateFlow()

    fun isFavourite(id: String): Boolean =
        library.value.favourites.any { it.station.id == id }

    fun toggleFavourite(station: Station) {
        synchronized(lock) {
            val current = mutableLibrary.value
            val favourites = if (current.favourites.any { it.station.id == station.id }) {
                current.favourites.filterNot { it.station.id == station.id }
            } else {
                listOf(SavedStation(station, clock())) + current.favourites
            }
            commit(current.copy(favourites = favourites))
        }
    }

    fun recordPlayed(station: Station) {
        synchronized(lock) {
            val current = mutableLibrary.value
            val recents = (
                listOf(SavedStation(station, clock())) +
                    current.recents.filterNot { it.station.id == station.id }
                ).take(MAX_RECENTS)
            commit(current.copy(recents = recents))
        }
    }

    fun exportJson(): String = synchronized(lock) {
        localJson.encodeToString(mutableLibrary.value)
    }

    /**
     * Replaces the library with [json] only when it parses, contains no
     * duplicate station ids, and is written to disk successfully. Any failure
     * leaves both the in-memory library and the previous file untouched.
     */
    fun importJson(json: String): Result<Unit> = synchronized(lock) {
        val candidate = try {
            localJson.decodeFromString<LibrarySnapshot>(json)
        } catch (exception: Exception) {
            return@synchronized Result.failure(exception)
        }
        val validated = validate(candidate)
            ?: return@synchronized Result.failure(
                IllegalArgumentException("Library snapshot contains duplicate station ids"),
            )
        try {
            store.write(localJson.encodeToString(validated))
        } catch (exception: Exception) {
            return@synchronized Result.failure(exception)
        }
        mutableLibrary.value = validated
        Result.success(Unit)
    }

    private fun commit(snapshot: LibrarySnapshot) {
        try {
            store.write(localJson.encodeToString(snapshot))
        } catch (_: Exception) {
            // Keep the newest state in memory when the disk write fails; the
            // synchronous API has no failure channel.
        }
        mutableLibrary.value = snapshot
    }

    private fun load(): LibrarySnapshot {
        val text = store.read() ?: return LibrarySnapshot()
        val parsed = try {
            localJson.decodeFromString<LibrarySnapshot>(text)
        } catch (_: Exception) {
            return LibrarySnapshot()
        }
        return validate(parsed) ?: LibrarySnapshot()
    }

    private fun validate(snapshot: LibrarySnapshot): LibrarySnapshot? {
        val favouriteIds = snapshot.favourites.map { it.station.id }
        if (favouriteIds.size != favouriteIds.toSet().size) return null
        val recentIds = snapshot.recents.map { it.station.id }
        if (recentIds.size != recentIds.toSet().size) return null
        return snapshot.copy(recents = snapshot.recents.take(MAX_RECENTS))
    }

    private companion object {
        const val MAX_RECENTS = 30
    }
}
