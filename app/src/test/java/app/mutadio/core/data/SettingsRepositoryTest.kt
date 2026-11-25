package app.mutadio.core.data

import app.mutadio.core.model.Accent
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val settingsFile: File
        get() = File(temporaryFolder.root, "settings.json")

    @Test
    fun `missing file yields the documented defaults`() {
        val settings = SettingsRepository(settingsFile).settings.value

        assertThat(settings).isEqualTo(Settings())
        assertThat(settings.accent).isEqualTo(Accent.GREEN)
        assertThat(settings.minBitrateKbps).isEqualTo(0)
        assertThat(settings.httpsOnly).isTrue()
        assertThat(settings.reduceMotion).isFalse()
        assertThat(settings.receiverId).isEqualTo("matrix")
        assertThat(settings.lastStationId).isNull()
        assertThat(settings.sleepDurationMinutes).isEqualTo(30)
    }

    @Test
    fun `update publishes and persists across instances`() {
        val repository = SettingsRepository(settingsFile)
        val expected = Settings(
            accent = Accent.AMBER,
            minBitrateKbps = 192,
            httpsOnly = false,
            reduceMotion = true,
            receiverId = "scope",
            lastStationId = "station-1",
            sleepDurationMinutes = 45,
        )

        repository.update { expected }

        assertThat(repository.settings.value).isEqualTo(expected)
        assertThat(SettingsRepository(settingsFile).settings.value).isEqualTo(expected)
    }

    @Test
    fun `unknown enum value falls back to defaults without crashing`() {
        settingsFile.parentFile?.mkdirs()
        settingsFile.writeText(
            """{"accent":"MAGENTA","minBitrateKbps":192,"httpsOnly":false,""" +
                """"reduceMotion":true,"receiverId":"scope","lastStationId":"x",""" +
                """"sleepDurationMinutes":45}""",
        )

        assertThat(SettingsRepository(settingsFile).settings.value).isEqualTo(Settings())
    }

    @Test
    fun `corrupt file falls back to defaults without crashing`() {
        settingsFile.parentFile?.mkdirs()
        settingsFile.writeText("{not json")

        assertThat(SettingsRepository(settingsFile).settings.value).isEqualTo(Settings())
    }

    @Test
    fun `unreadable path falls back to defaults without crashing`() {
        settingsFile.mkdirs()

        assertThat(SettingsRepository(settingsFile).settings.value).isEqualTo(Settings())
    }

    @Test
    fun `unknown keys are ignored`() {
        settingsFile.parentFile?.mkdirs()
        settingsFile.writeText(
            """{"accent":"AMBER","minBitrateKbps":256,"aFieldFromTheFuture":true}""",
        )

        val settings = SettingsRepository(settingsFile).settings.value

        assertThat(settings.accent).isEqualTo(Accent.AMBER)
        assertThat(settings.minBitrateKbps).isEqualTo(256)
        assertThat(settings.httpsOnly).isTrue()
        assertThat(settings.sleepDurationMinutes).isEqualTo(30)
    }
}
