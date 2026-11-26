package app.mutadio.ui.shell

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import app.mutadio.MainActivity
import app.mutadio.MutadioApplication
import app.mutadio.core.data.Settings
import org.junit.Rule
import org.junit.Test

class ShellNavigationTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun tabs_switch_destinations() {
        val application = InstrumentationRegistry.getInstrumentation()
            .targetContext
            .applicationContext as MutadioApplication
        val graph = application.graph

        // The suite shares one app process and the library with manual smoke
        // runs, so make the empty-library assertion self-contained.
        graph.libraryRepository.importJson("""{"favourites":[],"recents":[]}""")
        graph.settingsRepository.update { Settings() }
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            graph.playbackRepository.stop()
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            rule.onNodeWithTag("tab-library").performClick()
            rule.onNodeWithText("NO SIGNALS SAVED").assertIsDisplayed()
            rule.onNodeWithTag("tab-explore").performClick()
            rule.onNodeWithText("SEARCH STATIONS").assertIsDisplayed()

            rule.onNodeWithTag("settings-open").performClick()
            rule.onNodeWithText("HTTPS ONLY").assertIsDisplayed()
            rule.onNodeWithText("MINIMUM BITRATE").assertIsDisplayed()
            rule.onNodeWithTag("settings-about").assertIsDisplayed()
            rule.onNodeWithTag("settings-close").performClick()
        }
    }
}
