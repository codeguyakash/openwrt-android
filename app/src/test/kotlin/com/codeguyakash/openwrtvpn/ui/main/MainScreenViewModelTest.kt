package com.codeguyakash.openwrtvpn.ui.main

import com.codeguyakash.openwrtvpn.data.RouterCredentials
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainScreenViewModelTest {
  @Test
  fun defaultCredentials_useOpenWrtDefaults() {
    val creds = RouterCredentials()
    assertEquals("192.168.10.1", creds.routerIp)
    assertEquals("root", creds.username)
    assertTrue(creds.rememberCredentials)
  }

  @Test
  fun initialUiState_startsOnHomeTabAndUnauthenticated() {
    val state = MainUiState()
    assertEquals(RouterTab.HOME, state.selectedTab)
    assertFalse(state.isAuthenticated)
    assertFalse(state.isLoading)
  }
}
