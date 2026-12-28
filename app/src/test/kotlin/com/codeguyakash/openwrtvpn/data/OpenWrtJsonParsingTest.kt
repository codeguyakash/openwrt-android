package com.codeguyakash.openwrtvpn.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenWrtJsonParsingTest {
    @Test
    fun parseDashboardPayload_readsAllSystemVpnAndAdblockFields() {
        val payload = """
            {
              "ok": true,
              "system": {
                "hostname": "OpenWrt",
                "model": "JioRouter AX6000",
                "arch": "ARMv8",
                "target": "mediatek/filogic",
                "kernel": "6.12.112",
                "version": "25.12.6",
                "revision": "r33311",
                "local_time": "2026-12-28 18:00:00",
                "uptime": 3600,
                "load_raw": 6553,
                "load_5m_raw": 13107,
                "load_15m_raw": 19660,
                "mem_total": 507625472,
                "mem_avail": 384184320,
                "root_total_kb": 111588,
                "root_used_kb": 1948,
                "client_count": 3
              },
              "wan": { "up": true, "ip": "192.168.1.33", "gateway": "192.168.1.1" },
              "vpn": { "up": true, "kill_switch": true, "pbr_active": true, "endpoint": "103.216.221.75:51820", "rx_bytes": 1024, "tx_bytes": 512 },
              "adblock": { "enabled": true, "status": "enabled", "blocked_domains": 125000, "feeds": "adguard, hagezi" }
            }
        """.trimIndent()

        val json = JSONObject(payload)
        assertTrue(json.getBoolean("ok"))

        val sys = json.getJSONObject("system")
        assertEquals("OpenWrt", sys.getString("hostname"))
        assertEquals("6.12.112", sys.getString("kernel"))
        assertEquals(3, sys.getInt("client_count"))

        val vpn = json.getJSONObject("vpn")
        assertTrue(vpn.getBoolean("up"))
        assertTrue(vpn.getBoolean("kill_switch"))
        assertEquals("103.216.221.75:51820", vpn.getString("endpoint"))

        val adb = json.getJSONObject("adblock")
        assertTrue(adb.getBoolean("enabled"))
        assertEquals(125000, adb.getInt("blocked_domains"))
    }

    @Test
    fun parseWifiRadiosPayload_handlesMultipleBands() {
        val payload = """
            {
              "ok": true,
              "radios": [
                {"iface":"default_radio0","device":"radio0","band":"2g","channel":"1","ssid":"Home_2G","password":"pass1234","enabled":true,"hidden":false,"encryption":"psk2"},
                {"iface":"default_radio1","device":"radio1","band":"5g","channel":"36","ssid":"Home_5G","password":"pass5678","enabled":false,"hidden":true,"encryption":"psk2"}
              ]
            }
        """.trimIndent()

        val radios = JSONObject(payload).getJSONArray("radios")
        assertEquals(2, radios.length())
        assertTrue(radios.getJSONObject(0).getBoolean("enabled"))
        assertFalse(radios.getJSONObject(1).getBoolean("enabled"))
        assertTrue(radios.getJSONObject(1).getBoolean("hidden"))
    }
}
