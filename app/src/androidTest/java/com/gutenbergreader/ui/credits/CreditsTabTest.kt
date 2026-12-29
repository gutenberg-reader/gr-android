package com.gutenbergreader.ui.credits

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gutenbergreader.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Credits tab in the running app, next to Library and Gutenberg. */
@RunWith(AndroidJUnit4::class)
class CreditsTabTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun theCreditsTabOpensTheCredits() {
        // The startup message covers the app for a few seconds.
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("Readers for Readers", substring = true).fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodes(hasText("Credits")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Credits").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(AppInfo.MOTTO).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(AppInfo.MOTTO).assertIsDisplayed()
        // The tab is selected (the screen title reads "Credits" too, but isn't selectable).
        compose.onNode(hasText("Credits") and isSelectable()).assertIsSelected()
    }
}
