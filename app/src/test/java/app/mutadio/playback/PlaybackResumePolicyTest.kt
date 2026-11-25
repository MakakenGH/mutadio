package app.mutadio.playback

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The retry-held pause path leaves the controller in STATE_IDLE with a media
 * item present; play() is a no-op there, so the repository must re-tune.
 */
class PlaybackResumePolicyTest {

    @Test
    fun `a paused station without a media item retunes`() {
        assertThat(
            PlaybackResumePolicy.requiresTune(mediaItemCount = 0, playerIdle = false),
        ).isTrue()
    }

    @Test
    fun `a paused station on an idle player retunes even with a media item`() {
        assertThat(
            PlaybackResumePolicy.requiresTune(mediaItemCount = 1, playerIdle = true),
        ).isTrue()
    }

    @Test
    fun `a paused live stream resumes with play`() {
        assertThat(
            PlaybackResumePolicy.requiresTune(mediaItemCount = 1, playerIdle = false),
        ).isFalse()
    }
}
