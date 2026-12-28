package com.codeguyakash.openwrtvpn.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

class MainScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Test
  fun loginTitle_isDisplayedWhenUnauthenticated() {
    composeTestRule.setContent {
      MainScreen(onItemClick = {})
    }
    composeTestRule.onNodeWithText("OpenWrt Router Login").assertExists()
  }
}
