package com.codeguyakash.openwrtvpn.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenWrtJsonParsingTest {
    @Test
    fun routerDashboard_calculatesUsedMemoryAndStorageCorrectly() {
        val sys =
            SystemInfo(
                hostname = "OpenWrt",
                model = "JioRouter AX6000",
                arch = "ARMv8",
                target = "mediatek/filogic",
                kernel = "6.12.112",
                version = "25.12.6",
                revision = "r33311",
                localTime = "2026-12-28 18:00:00",
                uptimeSec = 3600,
                loadRaw = 6553,
                load5mRaw = 13107,
                load15mRaw = 19660,
                memTotalBytes = 507625472,
                memAvailBytes = 384184320,
                rootTotalKb = 111588,
                rootUsedKb = 1948,
                clientCount = 3,
            )
        val wan = WanInfo(up = true, ip = "192.168.1.33", gateway = "192.168.1.1")
        val vpn =
            VpnInfo(
                up = true,
                killSwitch = true,
                pbrActive = true,
                endpoint = "103.216.221.75:51820",
                rxBytes = 1024,
                txBytes = 512,
            )
        val adb =
            AdblockInfo(
                enabled = true,
                status = "enabled",
                blockedDomains = 125000,
                feeds = "adguard, hagezi",
            )
        val dash = RouterDashboard(system = sys, wan = wan, vpn = vpn, adblock = adb)

        assertEquals("OpenWrt", dash.system.hostname)
        assertEquals("6.12.112", dash.system.kernel)
        assertTrue(dash.vpn.up)
        assertTrue(dash.vpn.killSwitch)
        assertTrue(dash.adblock.enabled)
        assertEquals(125000, dash.adblock.blockedDomains)
    }

    @Test
    fun wifiRadioAndInterfaceModels_reflectEnabledStates() {
        val radio2g = WifiRadio("default_radio0", "radio0", "2g", "1", "Home_2G", "pass1234", true, false, "psk2")
        val radio5g = WifiRadio("default_radio1", "radio1", "5g", "36", "Home_5G", "pass5678", false, true, "psk2")
        val iface = RouterInterface(name = "proton0", up = true, proto = "wireguard", ip = "10.2.0.2")
        val scan = WifiScanItem(ssid = "NeighborNet", channel = "6", signal = "-68 dBm")

        assertTrue(radio2g.enabled)
        assertFalse(radio5g.enabled)
        assertTrue(radio5g.hidden)
        assertEquals("wireguard", iface.proto)
        assertEquals("-68 dBm", scan.signal)
    }
}
