package app.mutadio.playback

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FallbackControllerTest {

    private val controller = FallbackController(longArrayOf(500, 1_500))

    @Test
    fun `two candidates retry twice each before giving up`() {
        controller.reset(candidateCount = 2)

        val actions = (1..6).map { controller.onError() }

        assertThat(actions).containsExactly(
            FallbackAction.Retry(500),
            FallbackAction.Retry(1_500),
            FallbackAction.NextCandidate,
            FallbackAction.Retry(500),
            FallbackAction.Retry(1_500),
            FallbackAction.GiveUp,
        ).inOrder()
    }

    @Test
    fun `a single candidate retries then gives up`() {
        controller.reset(candidateCount = 1)

        val actions = (1..3).map { controller.onError() }

        assertThat(actions).containsExactly(
            FallbackAction.Retry(500),
            FallbackAction.Retry(1_500),
            FallbackAction.GiveUp,
        ).inOrder()
    }

    @Test
    fun `reset clears attempt and candidate state`() {
        controller.reset(candidateCount = 2)
        controller.onError()
        controller.onError()
        assertThat(controller.onError()).isEqualTo(FallbackAction.NextCandidate)

        controller.reset(candidateCount = 1)

        assertThat(controller.onError()).isEqualTo(FallbackAction.Retry(500))
        assertThat(controller.onError()).isEqualTo(FallbackAction.Retry(1_500))
        assertThat(controller.onError()).isEqualTo(FallbackAction.GiveUp)
    }
}
