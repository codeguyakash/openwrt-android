package com.codeguyakash.openwrtvpn.ui.main

import com.codeguyakash.openwrtvpn.data.ClientDevice
import com.codeguyakash.openwrtvpn.data.DnsConfig
import com.codeguyakash.openwrtvpn.data.PbrPolicy
import com.codeguyakash.openwrtvpn.data.PortForward
import com.codeguyakash.openwrtvpn.data.RouterCredentials
import com.codeguyakash.openwrtvpn.data.RouterProbeResult
import com.codeguyakash.openwrtvpn.data.RouterResult
import com.codeguyakash.openwrtvpn.data.WifiRadio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MainScreenViewModelTest {
    @Test
    fun defaultCredentials_useOpenWrtDefaults() {
        val creds = RouterCredentials()
        assertEquals("192.168.10.1", creds.routerIp)
        assertEquals("root", creds.username)
        assertEquals("", creds.password)
        assertTrue(creds.rememberCredentials)
    }

    @Test
    fun initialUiState_hasExpectedDefaults() {
        val state = MainUiState()
        assertEquals(RouterTab.HOME, state.selectedTab)
        assertFalse(state.isAuthenticated)
        assertFalse(state.isLoading)
        assertFalse(state.isBusyAction)
        assertFalse(state.isProbingRouter)
        assertNull(state.isOpenWrtDetected)
        assertNull(state.dashboard)
        assertEquals("All", state.logFilter)
        assertEquals("", state.clientSearch)
    }

    @Test
    fun routerTabs_haveExpectedOrderAndLabels() {
        val labels = RouterTab.entries.map { it.label }
        assertEquals(listOf("Home", "Wi-Fi", "Speed", "Network", "System"), labels)
    }

    @Test
    fun routerResult_capturesAuthAndUnreachableFlags() {
        val authErr = RouterResult.Error("Unauthorized", isAuthError = true)
        val netErr = RouterResult.Error("Unreachable", isUnreachable = true)
        val ok = RouterResult.Success("token123")

        assertTrue(authErr.isAuthError)
        assertFalse(authErr.isUnreachable)
        assertTrue(netErr.isUnreachable)
        assertEquals("token123", ok.data)
    }

    @Test
    fun routerProbeResult_distinguishesStates() {
        val detected: RouterProbeResult = RouterProbeResult.OpenWrtDetected
        val notOpenWrt: RouterProbeResult = RouterProbeResult.NotOpenWrt
        val unreachable: RouterProbeResult = RouterProbeResult.Unreachable

        assertTrue(detected is RouterProbeResult.OpenWrtDetected)
        assertTrue(notOpenWrt is RouterProbeResult.NotOpenWrt)
        assertTrue(unreachable is RouterProbeResult.Unreachable)
    }

    @Test
    fun dataModels_holdExpectedValues() {
        val radio = WifiRadio("default_radio0", "radio0", "2g", "1", "OpenWrt_2G", "secret123", true, false, "psk2")
        val dns = DnsConfig("10.2.0.1", noresolv = true, filterAaaa = true, rebindProtection = true)
        val client = ClientDevice("192.168.10.100", "aa:bb:cc:dd:ee:ff", "Pixel")
        val pf = PortForward(0, "HTTP", "tcp", "8080", "192.168.10.50", "80", true)
        val pbr = PbrPolicy(0, "LAN via VPN", "proton0", "192.168.10.0/24", "", true)

        assertEquals("OpenWrt_2G", radio.ssid)
        assertTrue(dns.noresolv)
        assertEquals("Pixel", client.hostname)
        assertEquals("8080", pf.srcDport)
        assertEquals("proton0", pbr.iface)
    }
}
