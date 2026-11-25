package app.mutadio.core.data

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Atomic whole-file JSON storage. Later tasks use this for the library and
 * settings snapshots; the directory cache uses the same primitives.
 */
class JsonStore(private val file: File) {

    fun read(): String? = readFileOrNull(file)

    fun write(json: String) {
        writeFileAtomically(file, json)
    }
}

internal fun readFileOrNull(file: File): String? = try {
    if (file.isFile) file.readText() else null
} catch (_: Exception) {
    null
}

internal fun writeFileAtomically(file: File, text: String) {
    file.parentFile?.mkdirs()
    val temp = File.createTempFile("json-", ".tmp", file.parentFile)
    try {
        temp.writeText(text)
        try {
            Files.move(
                temp.toPath(),
                file.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } catch (e: IOException) {
        temp.delete()
        throw e
    }
}
