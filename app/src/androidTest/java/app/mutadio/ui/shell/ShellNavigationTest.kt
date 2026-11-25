package app.mutadio.ui.shell

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.mutadio.MainActivity
import org.junit.Rule
import org.junit.Test

class ShellNavigationTest {

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun tabs_switch_destinations() {
        rule.onNodeWithTag("tab-library").performClick()
        rule.onNodeWithText("NO SIGNALS SAVED").assertIsDisplayed()
        rule.onNodeWithTag("tab-explore").performClick()
        rule.onNodeWithText("SEARCH STATIONS").assertIsDisplayed()
    }
}
