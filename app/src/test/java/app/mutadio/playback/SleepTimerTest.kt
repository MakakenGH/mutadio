package app.mutadio.playback

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerTest {

    @Test
    fun `one minute timer fades through the last ten seconds then stops at sixty`() = runTest {
        val fades = mutableListOf<Float>()
        var stops = 0
        val timer = SleepTimer(this, onFade = { fades += it }, onStop = { stops += 1 })

        timer.start(1)

        advanceTimeBy(49_999)
        runCurrent()
        assertThat(fades).isEmpty()
        assertThat(stops).isEqualTo(0)

        for (step in 0..10) {
            advanceTimeBy(1_000)
            runCurrent()
        }

        assertThat(fades).hasSize(11)
        assertThat(fades.first()).isEqualTo(1f)
        assertThat(fades.last()).isEqualTo(0f)
        fades.forEachIndexed { index, value ->
            val expected = (10 - index) / 10f
            assertThat(abs(value - expected) < 1e-5f).isTrue()
        }
        assertThat(stops).isEqualTo(1)
    }

    @Test
    fun `cancel prevents the stop callback and reports whether a timer was running`() = runTest {
        var stops = 0
        val timer = SleepTimer(this, onFade = {}, onStop = { stops += 1 })

        timer.start(1)
        advanceTimeBy(30_000)
        runCurrent()

        assertThat(timer.cancel()).isTrue()
        advanceTimeBy(60_000)
        runCurrent()

        assertThat(stops).isEqualTo(0)
        assertThat(timer.cancel()).isFalse()
    }

    @Test
    fun `starting again replaces the previous timer`() = runTest {
        val fades = mutableListOf<Float>()
        var stops = 0
        val timer = SleepTimer(this, onFade = { fades += it }, onStop = { stops += 1 })

        timer.start(1)
        advanceTimeBy(30_000)
        runCurrent()

        timer.start(2)
        advanceTimeBy(60_000)
        runCurrent()
        assertThat(stops).isEqualTo(0)
        assertThat(fades).isEmpty()

        advanceTimeBy(60_000)
        runCurrent()

        assertThat(stops).isEqualTo(1)
        assertThat(fades).hasSize(11)
    }
}
