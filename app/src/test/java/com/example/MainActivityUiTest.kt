package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.ui.CadenceUiState
import com.example.ui.TodayScreen
import com.example.ui.theme.CadenceTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityUiTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `today screen renders core sections and pause button`() {
    composeTestRule.setContent {
      CadenceTheme {
        TodayScreen(
          state = CadenceUiState(phase = 2),
          onOpenSheet = {},
          onToggleFocusTimer = {},
          onResetFocusTimer = {},
          onDismiss90MinCheck = {},
          onSaveMoodQuickLog = { _, _, _ -> },
        )
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("open_master_list_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_settings_button").assertIsDisplayed()
    composeTestRule.onNodeWithText("Today's priorities").assertIsDisplayed()
    composeTestRule.onNodeWithTag("today_list").performScrollToNode(hasTestTag("pause_button"))
    composeTestRule.onNodeWithTag("pause_button").assertIsDisplayed()
  }
}
