package app.mutadio.core.net

/**
 * Rotates through the directory mirrors, remembering the last one that worked
 * so later calls do not pay for a failed attempt again.
 */
class MirrorSelector(mirrors: List<String>) {

    private val bases: List<String>
    private var index = 0

    init {
        require(mirrors.isNotEmpty()) { "at least one directory mirror is required" }
        bases = mirrors.map { mirror ->
            val trimmed = mirror.trim().trimEnd('/')
            require(trimmed.isNotEmpty()) { "directory mirror must not be blank" }
            trimmed
        }
    }

    val size: Int get() = bases.size

    @Synchronized
    fun current(): String = bases[index]

    @Synchronized
    fun advance() {
        index = (index + 1) % bases.size
    }
}
