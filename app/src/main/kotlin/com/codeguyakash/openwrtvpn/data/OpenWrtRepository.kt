package com.codeguyakash.openwrtvpn.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL
import java.net.URLEncoder

data class SystemInfo(
    val hostname: String,
    val model: String,
    val arch: String,
    val target: String,
    val kernel: String,
    val version: String,
    val revision: String,
    val localTime: String,
    val uptimeSec: Long,
    val loadRaw: Long,
    val load5mRaw: Long,
    val load15mRaw: Long,
    val memTotalBytes: Long,
    val memAvailBytes: Long,
    val rootTotalKb: Long,
    val rootUsedKb: Long,
    val clientCount: Int
)

data class WanInfo(
    val up: Boolean,
    val ip: String,
    val gateway: String
)

data class VpnInfo(
    val up: Boolean,
    val killSwitch: Boolean,
    val pbrActive: Boolean,
    val endpoint: String,
    val rxBytes: Long,
    val txBytes: Long
)

data class AdblockInfo(
    val enabled: Boolean,
    val status: String,
    val blockedDomains: Int,
    val feeds: String
)

data class RouterDashboard(
    val system: SystemInfo,
    val wan: WanInfo,
    val vpn: VpnInfo,
    val adblock: AdblockInfo
)

data class WifiRadio(
    val iface: String,
    val device: String,
    val band: String,
    val channel: String,
    val ssid: String,
    val password: String,
    val enabled: Boolean,
    val hidden: Boolean,
    val encryption: String
)

data class DnsConfig(
    val servers: String,
    val noresolv: Boolean,
    val filterAaaa: Boolean,
    val rebindProtection: Boolean
)

data class ClientDevice(
    val ip: String,
    val mac: String,
    val hostname: String,
    val conns: Int = 0,
    val txBytes: Long = 0,
    val rxBytes: Long = 0,
    val blocked: Boolean = false,
    val vpnBypass: Boolean = false,
    val adblockBypass: Boolean = false
)

data class ClientConnection(
    val proto: String,
    val dst: String,
    val dport: String,
    val txBytes: Long,
    val rxBytes: Long
)

data class PortForward(
    val index: Int,
    val name: String,
    val proto: String,
    val srcDport: String,
    val destIp: String,
    val destPort: String,
    val enabled: Boolean
)

data class PbrPolicy(
    val index: Int,
    val name: String,
    val iface: String,
    val src: String,
    val dest: String,
    val enabled: Boolean
)

data class WifiScanItem(
    val ssid: String,
    val channel: String,
    val signal: String
)

data class RouterInterface(
    val name: String,
    val up: Boolean,
    val proto: String,
    val ip: String
)

data class RouterCredentials(
    val routerIp: String = DEFAULT_ROUTER_IP,
    val username: String = DEFAULT_USERNAME,
    val password: String = "",
    val rememberCredentials: Boolean = true
) {
    companion object {
        const val DEFAULT_ROUTER_IP = "192.168.10.1"
        const val DEFAULT_USERNAME = "root"
    }
}

sealed interface RouterProbeResult {
    data object OpenWrtDetected : RouterProbeResult
    data object NotOpenWrt : RouterProbeResult
    data object Unreachable : RouterProbeResult
}

sealed interface RouterResult<out T> {
    data class Success<T>(val data: T) : RouterResult<T>
    data class Error(
        val message: String,
        val isAuthError: Boolean = false,
        val isUnreachable: Boolean = false
    ) : RouterResult<Nothing>
}

class OpenWrtRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var sessionToken: String? = prefs.getString(KEY_SESSION, null)

    fun loadCredentials(): RouterCredentials = RouterCredentials(
        routerIp = prefs.getString(KEY_ROUTER_IP, RouterCredentials.DEFAULT_ROUTER_IP)
            ?: RouterCredentials.DEFAULT_ROUTER_IP,
        username = prefs.getString(KEY_USERNAME, RouterCredentials.DEFAULT_USERNAME)
            ?: RouterCredentials.DEFAULT_USERNAME,
        password = prefs.getString(KEY_PASSWORD, "") ?: "",
        rememberCredentials = prefs.getBoolean(KEY_REMEMBER, true)
    )

    fun saveCredentials(creds: RouterCredentials) {
        prefs.edit().apply {
            putString(KEY_ROUTER_IP, creds.routerIp.trim())
            putString(KEY_USERNAME, creds.username.trim())
            putBoolean(KEY_REMEMBER, creds.rememberCredentials)
            if (creds.rememberCredentials) {
                putString(KEY_PASSWORD, creds.password)
            } else {
                remove(KEY_PASSWORD)
            }
            apply()
        }
    }

    fun clearSession() {
        sessionToken = null
        prefs.edit().remove(KEY_SESSION).remove(KEY_PASSWORD).apply()
    }

    fun hasSessionOrSavedPassword(): Boolean =
        !sessionToken.isNullOrBlank() || loadCredentials().password.isNotBlank()

    fun getCurrentGatewayIp(): String? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val linkProps = cm.activeNetwork?.let { cm.getLinkProperties(it) } ?: return null
        return linkProps.routes
            .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway
            ?.hostAddress
    }

    suspend fun autoDetectRouterIp(): String? = withContext(Dispatchers.IO) {
        val gatewayIp = getCurrentGatewayIp()
        if (!gatewayIp.isNullOrBlank()) {
            return@withContext gatewayIp
        }
        val candidates = listOf("192.168.10.1", "192.168.1.1", "192.168.8.1", "10.0.0.1")
        candidates.firstOrNull { ip -> probeOpenWrt(ip) == RouterProbeResult.OpenWrtDetected }
    }

    suspend fun probeOpenWrt(routerIp: String): RouterProbeResult = withContext(Dispatchers.IO) {
        val ip = routerIp.trim()
        if (ip.isBlank()) return@withContext RouterProbeResult.Unreachable
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("http://$ip/ubus").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 2000
                readTimeout = 2000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val probePayload = """{"jsonrpc":"2.0","id":1,"method":"call","params":["00000000000000000000000000000000","session","list",{}]}"""
            conn.outputStream.use { it.write(probePayload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (body.contains("jsonrpc")) {
                RouterProbeResult.OpenWrtDetected
            } else {
                RouterProbeResult.NotOpenWrt
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            RouterProbeResult.Unreachable
        } finally {
            conn?.disconnect()
        }
    }

    fun observeNetworkAvailable(): Flow<Boolean> = callbackFlow {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        fun checkConnected(): Boolean {
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }

        trySend(checkConnected())

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(checkConnected())
            }

            override fun onLost(network: Network) {
                trySend(checkConnected())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(checkConnected())
            }
        }

        cm.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
        awaitClose { cm.unregisterNetworkCallback(callback) }
    }

    suspend fun login(creds: RouterCredentials): RouterResult<String> = withContext(Dispatchers.IO) {
        val ip = creds.routerIp.trim()
        if (ip.isBlank() || creds.username.isBlank() || creds.password.isBlank()) {
            return@withContext RouterResult.Error("Enter router IP, username, and password.")
        }

        var conn: HttpURLConnection? = null
        try {
            conn = (URL("http://$ip/ubus").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5000
                readTimeout = 5000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }

            val payload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "call")
                put(
                    "params",
                    JSONArray().apply {
                        put("00000000000000000000000000000000")
                        put("session")
                        put("login")
                        put(
                            JSONObject().apply {
                                put("username", creds.username.trim())
                                put("password", creds.password)
                            }
                        )
                    }
                )
            }

            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""

            if (code !in 200..299) {
                return@withContext RouterResult.Error("Router returned HTTP $code. Check router IP.")
            }

            val json = JSONObject(body)
            val resultArr = json.optJSONArray("result")
            if ((resultArr?.optInt(0, -1) ?: -1) != 0) {
                return@withContext RouterResult.Error("Invalid router username or password.", isAuthError = true)
            }

            val sid = resultArr?.optJSONObject(1)?.optString("ubus_rpc_session", "").orEmpty()
            if (sid.isBlank()) {
                return@withContext RouterResult.Error("Router did not return a session token.", isAuthError = true)
            }

            sessionToken = sid
            prefs.edit().putString(KEY_SESSION, sid).apply()
            saveCredentials(creds)
            RouterResult.Success(sid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            RouterResult.Error("Cannot reach router at $ip. Connect to OpenWrt Wi-Fi.", isUnreachable = true)
        } catch (e: JSONException) {
            RouterResult.Error("Unexpected response from router.")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun fetchDashboard(): RouterResult<RouterDashboard> =
        callApi("dashboard", readTimeoutMs = 8000, parser = ::parseDashboard)

    suspend fun setVpnEnabled(enabled: Boolean): RouterResult<RouterDashboard> =
        callApi(if (enabled) "vpn_on" else "vpn_off", readTimeoutMs = 25000, parser = ::parseDashboard)

    suspend fun setAdblockEnabled(enabled: Boolean): RouterResult<RouterDashboard> =
        callApi(if (enabled) "adblock_on" else "adblock_off", readTimeoutMs = 20000, parser = ::parseDashboard)

    suspend fun reloadAdblock(): RouterResult<RouterDashboard> =
        callApi("adblock_reload", readTimeoutMs = 25000, parser = ::parseDashboard)

    suspend fun fetchWifi(): RouterResult<List<WifiRadio>> =
        callApi("wifi_get", readTimeoutMs = 8000) { json ->
            val arr = json.getJSONArray("radios")
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                WifiRadio(
                    iface = obj.getString("iface"),
                    device = obj.getString("device"),
                    band = obj.optString("band", ""),
                    channel = obj.optString("channel", "auto"),
                    ssid = obj.optString("ssid", ""),
                    password = obj.optString("password", ""),
                    enabled = obj.optBoolean("enabled", true),
                    hidden = obj.optBoolean("hidden", false),
                    encryption = obj.optString("encryption", "psk2")
                )
            }
        }

    suspend fun saveWifi(
        iface: String,
        ssid: String,
        password: String,
        enabled: Boolean,
        hidden: Boolean,
        channel: String
    ): RouterResult<Unit> = callApi(
        action = "wifi_set",
        params = mapOf(
            "iface" to iface,
            "ssid" to ssid,
            "password" to password,
            "enabled" to enabled.toString(),
            "hidden" to hidden.toString(),
            "channel" to channel
        ),
        readTimeoutMs = 15000
    ) { }

    suspend fun fetchDns(): RouterResult<DnsConfig> =
        callApi("dns_get", readTimeoutMs = 8000) { json ->
            DnsConfig(
                servers = json.optString("servers", ""),
                noresolv = json.optBoolean("noresolv", false),
                filterAaaa = json.optBoolean("filter_aaaa", false),
                rebindProtection = json.optBoolean("rebind_protection", true)
            )
        }

    suspend fun saveDns(config: DnsConfig): RouterResult<Unit> = callApi(
        action = "dns_set",
        params = mapOf(
            "servers" to config.servers,
            "noresolv" to config.noresolv.toString(),
            "filter_aaaa" to config.filterAaaa.toString(),
            "rebind_protection" to config.rebindProtection.toString()
        ),
        readTimeoutMs = 12000
    ) { }

    suspend fun fetchClients(): RouterResult<List<ClientDevice>> =
        callApi("clients", readTimeoutMs = 8000) { json ->
            val arr = json.getJSONArray("clients")
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                ClientDevice(
                    ip = obj.optString("ip", ""),
                    mac = obj.optString("mac", ""),
                    hostname = obj.optString("hostname", "Unknown"),
                    conns = obj.optInt("conns", 0),
                    txBytes = obj.optLong("tx_bytes", 0),
                    rxBytes = obj.optLong("rx_bytes", 0),
                    blocked = obj.optBoolean("blocked", false),
                    vpnBypass = obj.optBoolean("vpn_bypass", false),
                    adblockBypass = obj.optBoolean("adblock_bypass", false)
                )
            }
        }

    suspend fun updateDeviceControl(
        mac: String,
        ip: String,
        blocked: Boolean,
        vpnBypass: Boolean,
        adblockBypass: Boolean
    ): RouterResult<Unit> = callApi(
        action = "device_control",
        params = mapOf(
            "mac" to mac,
            "ip" to ip,
            "blocked" to blocked.toString(),
            "vpn_bypass" to vpnBypass.toString(),
            "adblock_bypass" to adblockBypass.toString()
        ),
        readTimeoutMs = 20000
    ) { }

    suspend fun fetchClientConnections(ip: String): RouterResult<List<ClientConnection>> =
        callApi("client_connections", mapOf("ip" to ip), readTimeoutMs = 8000) { json ->
            val arr = json.getJSONArray("connections")
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                ClientConnection(
                    proto = obj.optString("proto", ""),
                    dst = obj.optString("dst", ""),
                    dport = obj.optString("dport", ""),
                    txBytes = obj.optLong("tx_bytes", 0),
                    rxBytes = obj.optLong("rx_bytes", 0)
                )
            }
        }

    suspend fun fetchLogs(): RouterResult<List<String>> =
        callApi("logs", readTimeoutMs = 8000) { json ->
            val arr = json.getJSONArray("lines")
            List(arr.length()) { i -> arr.optString(i, "") }
        }

    suspend fun restartService(name: String): RouterResult<Unit> =
        callApi("service_restart", mapOf("name" to name), readTimeoutMs = 15000) { }

    suspend fun renewWan(): RouterResult<RouterDashboard> =
        callApi("wan_renew", readTimeoutMs = 15000, parser = ::parseDashboard)

    suspend fun fetchPortForwards(): RouterResult<List<PortForward>> =
        callApi("port_forwards", readTimeoutMs = 8000) { json ->
            val arr = json.getJSONArray("forwards")
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                PortForward(
                    index = obj.optInt("index", i),
                    name = obj.optString("name", "Rule $i"),
                    proto = obj.optString("proto", "tcp udp"),
                    srcDport = obj.optString("src_dport", ""),
                    destIp = obj.optString("dest_ip", ""),
                    destPort = obj.optString("dest_port", ""),
                    enabled = obj.optBoolean("enabled", true)
                )
            }
        }

    suspend fun togglePortForward(index: Int, enabled: Boolean): RouterResult<Unit> =
        callApi(
            "port_forward_toggle",
            mapOf("index" to index.toString(), "enabled" to enabled.toString()),
            readTimeoutMs = 12000
        ) { }

    suspend fun rebootRouter(): RouterResult<Unit> =
        callApi("reboot", readTimeoutMs = 8000) { }

    suspend fun fetchPbrPolicies(): RouterResult<List<PbrPolicy>> =
        callApi("pbr_policies", readTimeoutMs = 8000) { json ->
            val arr = json.getJSONArray("policies")
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                PbrPolicy(
                    index = obj.optInt("index", i),
                    name = obj.optString("name", "Policy $i"),
                    iface = obj.optString("interface", ""),
                    src = obj.optString("src", ""),
                    dest = obj.optString("dest", ""),
                    enabled = obj.optBoolean("enabled", true)
                )
            }
        }

    suspend fun togglePbrPolicy(index: Int, enabled: Boolean): RouterResult<Unit> =
        callApi("pbr_toggle", mapOf("index" to index.toString(), "enabled" to enabled.toString()), readTimeoutMs = 15000) { }

    suspend fun scanWifi(device: String): RouterResult<List<WifiScanItem>> =
        callApi("wifi_scan", mapOf("device" to device), readTimeoutMs = 15000) { json ->
            val arr = json.getJSONArray("networks")
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                WifiScanItem(
                    ssid = obj.optString("ssid", ""),
                    channel = obj.optString("channel", ""),
                    signal = obj.optString("signal", "")
                )
            }
        }

    suspend fun fetchInterfaces(): RouterResult<List<RouterInterface>> =
        callApi("interfaces", readTimeoutMs = 8000) { json ->
            val arr = json.getJSONArray("interfaces")
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                RouterInterface(
                    name = obj.optString("name", ""),
                    up = obj.optBoolean("up", false),
                    proto = obj.optString("proto", ""),
                    ip = obj.optString("ip", "")
                )
            }
        }

    suspend fun fetchRoutes(): RouterResult<List<String>> =
        callApi("routes", readTimeoutMs = 8000) { json ->
            val arr = json.getJSONArray("routes")
            List(arr.length()) { i -> arr.optString(i, "") }
        }

    suspend fun runDiagnostic(tool: String, host: String): RouterResult<String> =
        callApi("diag", mapOf("tool" to tool, "host" to host), readTimeoutMs = 20000) { json ->
            json.optString("output", "")
        }

    suspend fun fetchProcesses(): RouterResult<List<String>> =
        callApi("processes", readTimeoutMs = 8000) { json ->
            val arr = json.getJSONArray("lines")
            List(arr.length()) { i -> arr.optString(i, "") }
        }

    suspend fun fetchCrontab(): RouterResult<List<String>> =
        callApi("crontab", readTimeoutMs = 8000) { json ->
            val arr = json.getJSONArray("lines")
            List(arr.length()) { i -> arr.optString(i, "") }
        }

    suspend fun fetchPackages(query: String = ""): RouterResult<List<String>> =
        callApi("packages", mapOf("q" to query), readTimeoutMs = 10000) { json ->
            val arr = json.getJSONArray("packages")
            List(arr.length()) { i -> arr.optString(i, "") }
        }

    private fun parseDashboard(json: JSONObject): RouterDashboard {
        val sys = json.getJSONObject("system")
        val wan = json.getJSONObject("wan")
        val vpn = json.getJSONObject("vpn")
        val adb = json.getJSONObject("adblock")
        return RouterDashboard(
            system = SystemInfo(
                hostname = sys.optString("hostname", "OpenWrt"),
                model = sys.optString("model", "OpenWrt Router"),
                arch = sys.optString("arch", ""),
                target = sys.optString("target", ""),
                kernel = sys.optString("kernel", ""),
                version = sys.optString("version", ""),
                revision = sys.optString("revision", ""),
                localTime = sys.optString("local_time", ""),
                uptimeSec = sys.optLong("uptime", 0),
                loadRaw = sys.optLong("load_raw", 0),
                load5mRaw = sys.optLong("load_5m_raw", 0),
                load15mRaw = sys.optLong("load_15m_raw", 0),
                memTotalBytes = sys.optLong("mem_total", 0),
                memAvailBytes = sys.optLong("mem_avail", 0),
                rootTotalKb = sys.optLong("root_total_kb", 0),
                rootUsedKb = sys.optLong("root_used_kb", 0),
                clientCount = sys.optInt("client_count", 0)
            ),
            wan = WanInfo(
                up = wan.optBoolean("up", false),
                ip = wan.optString("ip", ""),
                gateway = wan.optString("gateway", "")
            ),
            vpn = VpnInfo(
                up = vpn.optBoolean("up", false),
                killSwitch = vpn.optBoolean("kill_switch", true),
                pbrActive = vpn.optBoolean("pbr_active", false),
                endpoint = vpn.optString("endpoint", ""),
                rxBytes = vpn.optLong("rx_bytes", 0),
                txBytes = vpn.optLong("tx_bytes", 0)
            ),
            adblock = AdblockInfo(
                enabled = adb.optBoolean("enabled", false),
                status = adb.optString("status", "unknown"),
                blockedDomains = adb.optInt("blocked_domains", 0),
                feeds = adb.optString("feeds", "")
            )
        )
    }

    private suspend fun <T> callApi(
        action: String,
        params: Map<String, String> = emptyMap(),
        readTimeoutMs: Int = 10000,
        parser: (JSONObject) -> T
    ): RouterResult<T> = withContext(Dispatchers.IO) {
        val creds = loadCredentials()
        var sid = sessionToken
        if (sid.isNullOrBlank()) {
            if (creds.password.isBlank()) {
                return@withContext RouterResult.Error("Sign in to your OpenWrt router.", isAuthError = true)
            }
            when (val loginRes = login(creds)) {
                is RouterResult.Success -> sid = loginRes.data
                is RouterResult.Error -> return@withContext loginRes
            }
        }

        val first = executeRequest(creds.routerIp, sid, action, params, readTimeoutMs, parser)
        if (first is RouterResult.Error && first.isAuthError && creds.password.isNotBlank()) {
            when (val relogin = login(creds)) {
                is RouterResult.Success ->
                    return@withContext executeRequest(creds.routerIp, relogin.data, action, params, readTimeoutMs, parser)
                is RouterResult.Error -> return@withContext relogin
            }
        }
        first
    }

    private fun <T> executeRequest(
        routerIp: String,
        session: String,
        action: String,
        params: Map<String, String>,
        readTimeoutMs: Int,
        parser: (JSONObject) -> T
    ): RouterResult<T> {
        var conn: HttpURLConnection? = null
        return try {
            val query = buildString {
                append("action=").append(URLEncoder.encode(action, "UTF-8"))
                append("&session=").append(URLEncoder.encode(session, "UTF-8"))
                params.forEach { (k, v) ->
                    append("&").append(URLEncoder.encode(k, "UTF-8"))
                    append("=").append(URLEncoder.encode(v, "UTF-8"))
                }
            }
            val url = URL("http://${routerIp.trim()}/cgi-bin/router-api?$query")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = readTimeoutMs
            }

            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""

            if (code == 401) {
                sessionToken = null
                return RouterResult.Error("Session expired. Please sign in again.", isAuthError = true)
            }

            val json = JSONObject(body)
            if (!json.optBoolean("ok", false)) {
                return RouterResult.Error(json.optString("error", "Router command failed."))
            }

            RouterResult.Success(parser(json))
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            RouterResult.Error(
                "Router at $routerIp is unreachable. Connect to OpenWrt Wi-Fi and retry.",
                isUnreachable = true
            )
        } catch (e: JSONException) {
            RouterResult.Error("Invalid response from router.")
        } finally {
            conn?.disconnect()
        }
    }

    private companion object {
        const val PREFS_NAME = "openwrt_vpn_prefs"
        const val KEY_ROUTER_IP = "router_ip"
        const val KEY_USERNAME = "username"
        const val KEY_PASSWORD = "password"
        const val KEY_SESSION = "ubus_session"
        const val KEY_REMEMBER = "remember_creds"
    }
}
