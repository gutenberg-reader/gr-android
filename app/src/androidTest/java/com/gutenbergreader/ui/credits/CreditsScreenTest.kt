package com.gutenbergreader.ui.credits

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.gutenbergreader.ui.theme.GutenbergReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The Credits screen on its own: what it says and where its links go. */
@RunWith(AndroidJUnit4::class)
class CreditsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()

    private fun showCredits() {
        compose.setContent {
            val recorder = object : UriHandler {
                override fun openUri(uri: String) { opened += uri }
            }
            CompositionLocalProvider(LocalUriHandler provides recorder) {
                GutenbergReaderTheme { CreditsScreen(versionName = "9.9") }
            }
        }
    }

    @Test
    fun showsTheMottoAuthorAndVersion() {
        showCredits()
        compose.onNodeWithText("An Ebook Reader made by Readers for Readers.").assertIsDisplayed()
        compose.onNodeWithText("Created by Oscar Fernandez.").assertIsDisplayed()
        compose.onNodeWithText("Version 9.9").assertIsDisplayed()
    }

    @Test
    fun showsTheWebsitePlaceholderUntilThereIsOne() {
        showCredits()
        if (AppInfo.WEBSITE_URL.isEmpty()) {
            compose.onNodeWithText("Coming soon.").performScrollTo().assertIsDisplayed()
        } else {
            compose.onNodeWithText(AppInfo.WEBSITE_URL).performScrollTo().performClick()
            assertEquals(listOf(AppInfo.WEBSITE_URL), opened)
        }
    }

    @Test
    fun saysItIsFreeSoftwareUnderTheGplv3AndLinksToIt() {
        showCredits()
        compose.onNodeWithText("Free and Open Source Software").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("GNU General Public License, version 3 (GPLv3)", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Read the GNU GPLv3").performScrollTo().performClick()
        assertEquals(listOf("https://www.gnu.org/licenses/gpl-3.0.html"), opened)
    }

    @Test
    fun disclaimsAnyWarrantyExpressedOrImplied() {
        showCredits()
        compose.onNodeWithText("No warranty").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("WITHOUT ANY WARRANTY, expressed or implied", substring = true).performScrollTo().assertIsDisplayed()
    }
}
