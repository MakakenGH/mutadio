package app.mutadio.playback

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FallbackRecoveryPolicyTest {

    @Test
    fun `one second of playing is not sustained recovery`() {
        val policy = FallbackRecoveryPolicy(thresholdMs = 10_000L)

        assertThat(policy.onPlayingChanged(true, nowMs = 0L)).isTrue()
        assertThat(policy.consumeSustainedRefresh(nowMs = 1_000L)).isFalse()
    }

    @Test
    fun `ten seconds of continuous playing earns exactly one refresh`() {
        val policy = FallbackRecoveryPolicy(thresholdMs = 10_000L)

        policy.onPlayingChanged(true, nowMs = 0L)
        assertThat(policy.consumeSustainedRefresh(nowMs = 9_999L)).isFalse()
        assertThat(policy.consumeSustainedRefresh(nowMs = 10_000L)).isTrue()
        assertThat(policy.consumeSustainedRefresh(nowMs = 15_000L)).isFalse()
    }

    @Test
    fun `a pause ends the span so the next play must earn a fresh threshold`() {
        val policy = FallbackRecoveryPolicy(thresholdMs = 10_000L)

        policy.onPlayingChanged(true, nowMs = 0L)
        policy.onPlayingChanged(false, nowMs = 5_000L)
        assertThat(policy.consumeSustainedRefresh(nowMs = 10_000L)).isFalse()

        policy.onPlayingChanged(true, nowMs = 20_000L)
        assertThat(policy.consumeSustainedRefresh(nowMs = 29_999L)).isFalse()
        assertThat(policy.consumeSustainedRefresh(nowMs = 30_000L)).isTrue()
    }

    @Test
    fun `repeated playing callbacks do not restart the span`() {
        val policy = FallbackRecoveryPolicy(thresholdMs = 10_000L)

        assertThat(policy.onPlayingChanged(true, nowMs = 0L)).isTrue()
        assertThat(policy.onPlayingChanged(true, nowMs = 9_000L)).isFalse()
        assertThat(policy.consumeSustainedRefresh(nowMs = 10_000L)).isTrue()
    }

    @Test
    fun `reset forgets the span and the consumed refresh`() {
        val policy = FallbackRecoveryPolicy(thresholdMs = 10_000L)

        policy.onPlayingChanged(true, nowMs = 0L)
        assertThat(policy.consumeSustainedRefresh(nowMs = 10_000L)).isTrue()

        policy.reset()
        assertThat(policy.consumeSustainedRefresh(nowMs = 20_000L)).isFalse()
        policy.onPlayingChanged(true, nowMs = 30_000L)
        assertThat(policy.consumeSustainedRefresh(nowMs = 40_000L)).isTrue()
    }
}
