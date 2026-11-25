package app.mutadio.core.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Raw directory JSON bodies on disk. Entries are keyed by the SHA-1 of the
 * request URL so a mirror change reuses the same cache entry.
 */
class DirectoryCache(
    private val directory: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val json = Json { ignoreUnknownKeys = true }

    fun write(key: String, body: String) {
        val entry = CacheEntry(savedAtMs = clock(), body = body)
        writeFileAtomically(fileFor(key), json.encodeToString(entry))
    }

    /** Returns the body only while it is younger than [ttlMs]. */
    fun read(key: String, ttlMs: Long): String? {
        val entry = readEntry(key) ?: return null
        val age = clock() - entry.savedAtMs
        return entry.body.takeIf { age <= ttlMs }
    }

    /**
     * Returns a previously stored body for outage fallback. When [maxAgeMs] is
     * set, the body is returned only while it is within that offline-reuse
     * horizon; beyond it the entry is too old to present as current. Passing
     * null disables the age check.
     */
    fun readStale(key: String, maxAgeMs: Long? = null): String? {
        val entry = readEntry(key) ?: return null
        if (maxAgeMs == null) return entry.body
        val age = clock() - entry.savedAtMs
        return entry.body.takeIf { age <= maxAgeMs }
    }

    private fun readEntry(key: String): CacheEntry? {
        val text = readFileOrNull(fileFor(key)) ?: return null
        return try {
            json.decodeFromString<CacheEntry>(text)
        } catch (_: Exception) {
            null
        }
    }

    private fun fileFor(key: String): File =
        File(directory, sha1(key) + ".json")

    private fun sha1(value: String): String =
        MessageDigest.getInstance("SHA-1")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte ->
                (byte.toInt() and 0xff).toString(16).padStart(2, '0')
            }
}

@Serializable
private data class CacheEntry(val savedAtMs: Long, val body: String)
