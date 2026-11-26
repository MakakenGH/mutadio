package app.mutadio.playback

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The audio renderer must keep playing even if the visualizer tap throws.
 */
class TapPublishGuardTest {

    @Test
    fun `reports the first failure once and never rethrows`() {
        val failures = mutableListOf<Throwable>()
        val guard = TapPublishGuard { failures += it }

        guard.run { throw IllegalStateException("first") }
        guard.run { throw IllegalArgumentException("second") }
        guard.run { throw RuntimeException("third") }

        assertThat(failures).hasSize(1)
        assertThat(failures.single()).hasMessageThat().isEqualTo("first")
    }

    @Test
    fun `passes successful calls through`() {
        var calls = 0
        var failures = 0
        val guard = TapPublishGuard { failures += 1 }

        guard.run { calls += 1 }
        guard.run { calls += 1 }

        assertThat(calls).isEqualTo(2)
        assertThat(failures).isEqualTo(0)
    }
}
