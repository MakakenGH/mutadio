package app.mutadio.core.model

import kotlinx.serialization.Serializable

/**
 * The three phosphor palettes. Kept Android-free so settings and domain code can
 * use it without pulling UI types into JVM tests.
 */
@Serializable
enum class Accent {
    GREEN,
    AMBER,
    ICE,
}
