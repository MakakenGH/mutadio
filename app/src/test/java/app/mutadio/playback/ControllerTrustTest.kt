package app.mutadio.playback

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ControllerTrustTest {

    @Test
    fun `system and notification listener controllers are privileged`() {
        assertThat(
            ControllerTrust.isPrivileged(
                isTrusted = true,
                packageName = "com.android.systemui",
                uid = 1000,
                appPackageName = "app.mutadio",
                appUid = 10123,
            ),
        ).isTrue()
    }

    @Test
    fun `the app's own controller is privileged despite isTrusted being false`() {
        assertThat(
            ControllerTrust.isPrivileged(
                isTrusted = false,
                packageName = "app.mutadio",
                uid = 10123,
                appPackageName = "app.mutadio",
                appUid = 10123,
            ),
        ).isTrue()
    }

    @Test
    fun `third-party apps are not privileged`() {
        assertThat(
            ControllerTrust.isPrivileged(
                isTrusted = false,
                packageName = "com.example.remote",
                uid = 10456,
                appPackageName = "app.mutadio",
                appUid = 10123,
            ),
        ).isFalse()
    }

    @Test
    fun `same package with a different uid is not privileged`() {
        assertThat(
            ControllerTrust.isPrivileged(
                isTrusted = false,
                packageName = "app.mutadio",
                uid = 10456,
                appPackageName = "app.mutadio",
                appUid = 10123,
            ),
        ).isFalse()
    }

    @Test
    fun `a spoofed package with a different uid is not privileged`() {
        assertThat(
            ControllerTrust.isPrivileged(
                isTrusted = false,
                packageName = "com.example.remote",
                uid = 10123,
                appPackageName = "app.mutadio",
                appUid = 10123,
            ),
        ).isFalse()
    }
}
