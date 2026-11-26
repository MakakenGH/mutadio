package app.mutadio.ui.player

import app.mutadio.viz.Receivers

/** One receiver style offered by the Now Playing corner label. */
data class PlayerReceiver(val id: String, val label: String)

/**
 * The screen-facing view of [Receivers.all]. Keeping the ids and labels here
 * means the Now Playing label, receiver cycling and the renderer cannot drift
 * apart, while the visualizer itself stays Android-free.
 */
object PlayerReceivers {

    val all: List<PlayerReceiver> = Receivers.all.map {
        PlayerReceiver(id = it.id, label = it.label)
    }

    fun byId(id: String): PlayerReceiver =
        all.firstOrNull { it.id == id } ?: all.first()

    fun next(id: String): PlayerReceiver {
        val current = all.indexOfFirst { it.id == id }
        return all[(current + 1).mod(all.size)]
    }
}
