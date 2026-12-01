package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.example.ui.theme.RamsesTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OpeningSplashRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `OpeningSplashContent raises app icon into upper portion and displays Ahmed Tarck credit underneath`() {
        composeTestRule.setContent {
            RamsesTheme {
                OpeningSplashContent()
            }
        }

        composeTestRule.waitForIdle()

        val rootBounds = composeTestRule.onNodeWithTag("opening_logo_splash")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        val iconBounds = composeTestRule.onNodeWithTag("opening_app_icon")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        val creditBounds = composeTestRule.onNodeWithTag("opening_developer_credit")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot

        val rootCenterY = (rootBounds.top + rootBounds.bottom) / 2f
        val iconCenterY = (iconBounds.top + iconBounds.bottom) / 2f

        assertTrue(
            "Expected app icon center ($iconCenterY) to be raised above vertical screen center ($rootCenterY)",
            iconCenterY < rootCenterY
        )
        assertTrue(
            "Expected developer credit top (${creditBounds.top}) to appear cleanly below app icon bottom (${iconBounds.bottom})",
            creditBounds.top >= iconBounds.bottom
        )
    }
}
