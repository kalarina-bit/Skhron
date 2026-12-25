package cc.skysparkle.skhron

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real MainActivity: forward, back and interrupted transitions end on the right screen. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w400dp-h860dp")
class NavigationTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun forwardAndBack() {
        rule.onNodeWithText("List").performClick()
        rule.onNodeWithText("Nothing found").assertIsDisplayed()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("New place").assertIsDisplayed()
        rule.onNodeWithText("SIGN IN").performClick()
        rule.onNodeWithText("Insiders only").assertExists()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Favourites").performClick()
        rule.onNodeWithText("Tap the heart on a place").assertIsDisplayed()
    }

    @Test fun interruptedTransitions() {
        rule.mainClock.autoAdvance = false
        repeat(6) {
            rule.onNodeWithText("List").performClick()
            rule.mainClock.advanceTimeBy(90)
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            rule.mainClock.advanceTimeBy(700)
        }
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("New place").assertIsDisplayed()
    }
}
