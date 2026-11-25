package app.mutadio.ui.player

/** One receiver style offered by the Now Playing corner label. */
data class PlayerReceiver(val id: String, val label: String)

/**
 * The receiver catalogue until Task 9 introduces the real `Receivers.all`.
 * Keeping the ids and labels in one place means the screen, the settings
 * cycling and the eventual receiver panel cannot drift apart.
 */
object PlayerReceivers {

    val all: List<PlayerReceiver> = listOf(
        PlayerReceiver(id = "matrix", label = "MATRIX"),
        PlayerReceiver(id = "starfield", label = "STARFIELD"),
        PlayerReceiver(id = "tunnel", label = "TUNNEL"),
        PlayerReceiver(id = "skyline", label = "SKYLINE"),
        PlayerReceiver(id = "spectrum", label = "SPECTRUM"),
    )

    fun byId(id: String): PlayerReceiver =
        all.firstOrNull { it.id == id } ?: all.first()

    fun next(id: String): PlayerReceiver {
        val current = all.indexOfFirst { it.id == id }
        return all[(current + 1).mod(all.size)]
    }
}
