package com.codeguyakash.openwrtvpn.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.codeguyakash.openwrtvpn.data.ClientConnection
import com.codeguyakash.openwrtvpn.data.ClientDevice
import com.codeguyakash.openwrtvpn.data.DnsConfig
import com.codeguyakash.openwrtvpn.data.OpenWrtRepository
import com.codeguyakash.openwrtvpn.data.PbrPolicy
import com.codeguyakash.openwrtvpn.data.PortForward
import com.codeguyakash.openwrtvpn.data.RouterCredentials
import com.codeguyakash.openwrtvpn.data.RouterDashboard
import com.codeguyakash.openwrtvpn.data.RouterInterface
import com.codeguyakash.openwrtvpn.data.RouterProbeResult
import com.codeguyakash.openwrtvpn.data.RouterResult
import com.codeguyakash.openwrtvpn.data.SpeedTestPhase
import com.codeguyakash.openwrtvpn.data.SpeedTestRecord
import com.codeguyakash.openwrtvpn.data.SpeedTestRepository
import com.codeguyakash.openwrtvpn.data.SpeedTestState
import com.codeguyakash.openwrtvpn.data.WifiRadio
import com.codeguyakash.openwrtvpn.data.WifiScanItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class RouterTab(val label: String) {
    HOME("Home"),
    WIFI("Wi-Fi"),
    SPEED("Speed"),
    NETWORK("Network"),
    SYSTEM("System")
}

data class MainUiState(
    val selectedTab: RouterTab = RouterTab.HOME,
    val routerIp: String = RouterCredentials.DEFAULT_ROUTER_IP,
    val username: String = RouterCredentials.DEFAULT_USERNAME,
    val password: String = "",
    val rememberCredentials: Boolean = true,
    val isAuthenticated: Boolean = false,
    val isNetworkConnected: Boolean = true,
    val isLoading: Boolean = false,
    val isBusyAction: Boolean = false,
    val isProbingRouter: Boolean = false,
    val isDetectingIp: Boolean = false,
    val isOpenWrtDetected: Boolean? = null,
    val isUnreachable: Boolean = false,
    val dashboard: RouterDashboard? = null,
    val pbrPolicies: List<PbrPolicy> = emptyList(),
    val wifiRadios: List<WifiRadio> = emptyList(),
    val wifiScanResults: List<WifiScanItem> = emptyList(),
    val dnsConfig: DnsConfig? = null,
    val interfaces: List<RouterInterface> = emptyList(),
    val routes: List<String> = emptyList(),
    val clients: List<ClientDevice> = emptyList(),
    val selectedClient: ClientDevice? = null,
    val clientConnections: List<ClientConnection> = emptyList(),
    val isLoadingClientConns: Boolean = false,
    val portForwards: List<PortForward> = emptyList(),
    val diagOutput: String = "",
    val logs: List<String> = emptyList(),
    val processes: List<String> = emptyList(),
    val crontab: List<String> = emptyList(),
    val packages: List<String> = emptyList(),
    val clientSearch: String = "",
    val logFilter: String = "All",
    val speedTestState: SpeedTestState = SpeedTestState(),
    val speedTestHistory: List<SpeedTestRecord> = emptyList(),
    val errorMessage: String? = null,
    val snackbarMessage: String? = null
)

class MainScreenViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = OpenWrtRepository(application)
    private val speedTestRepository = SpeedTestRepository()
    private var speedTestJob: Job? = null

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        val creds = repository.loadCredentials()
        val hasAuth = repository.hasSessionOrSavedPassword()
        val initialIp = if (!hasAuth) {
            repository.getCurrentGatewayIp() ?: creds.routerIp
        } else {
            creds.routerIp
        }
        _uiState.update {
            it.copy(
                routerIp = initialIp,
                username = creds.username,
                password = creds.password,
                rememberCredentials = creds.rememberCredentials,
                isAuthenticated = hasAuth
            )
        }

        viewModelScope.launch {
            repository.observeNetworkAvailable()
                .distinctUntilChanged()
                .collect { connected ->
                    _uiState.update { it.copy(isNetworkConnected = connected) }
                    if (connected) {
                        probeRouterAndRefresh()
                    } else {
                        _uiState.update {
                            it.copy(isOpenWrtDetected = false, isUnreachable = true)
                        }
                    }
                }
        }
    }

    fun recheckRouterConnection() {
        viewModelScope.launch { probeRouterAndRefresh() }
    }

    fun autoDetectRouterIp() {
        viewModelScope.launch {
            _uiState.update { it.copy(isDetectingIp = true, errorMessage = null) }
            val detectedIp = repository.autoDetectRouterIp()
            if (detectedIp != null) {
                val isOpenWrt = repository.probeOpenWrt(detectedIp) == RouterProbeResult.OpenWrtDetected
                _uiState.update {
                    it.copy(
                        routerIp = detectedIp,
                        isDetectingIp = false,
                        isOpenWrtDetected = isOpenWrt,
                        isUnreachable = !isOpenWrt,
                        snackbarMessage = if (isOpenWrt) {
                            "Detected OpenWrt at $detectedIp"
                        } else {
                            "Gateway IP $detectedIp (not OpenWrt)"
                        }
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isDetectingIp = false,
                        isOpenWrtDetected = false,
                        isUnreachable = true,
                        errorMessage = "No router gateway IP detected on current network."
                    )
                }
            }
        }
    }

    private suspend fun probeRouterAndRefresh() {
        if (!_uiState.value.isAuthenticated) {
            repository.getCurrentGatewayIp()?.let { gw ->
                _uiState.update { it.copy(routerIp = gw) }
            }
        }
        _uiState.update { it.copy(isProbingRouter = true) }
        val probe = repository.probeOpenWrt(_uiState.value.routerIp)
        val detected = probe == RouterProbeResult.OpenWrtDetected
        _uiState.update {
            it.copy(
                isProbingRouter = false,
                isOpenWrtDetected = detected,
                isUnreachable = !detected
            )
        }
        if (detected && _uiState.value.isAuthenticated) {
            loadTabData(_uiState.value.selectedTab)
        }
    }

    fun selectTab(tab: RouterTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
        if (_uiState.value.isAuthenticated) {
            loadTabData(tab)
        }
    }

    fun updateRouterIp(value: String) = _uiState.update { it.copy(routerIp = value, errorMessage = null) }
    fun updateUsername(value: String) = _uiState.update { it.copy(username = value, errorMessage = null) }
    fun updatePassword(value: String) = _uiState.update { it.copy(password = value, errorMessage = null) }
    fun updateRememberCredentials(value: Boolean) = _uiState.update { it.copy(rememberCredentials = value) }
    fun updateClientSearch(value: String) = _uiState.update { it.copy(clientSearch = value) }
    fun updateLogFilter(value: String) = _uiState.update { it.copy(logFilter = value) }
    fun consumeSnackbar() = _uiState.update { it.copy(snackbarMessage = null) }

    fun connectAndLogin() {
        val state = _uiState.value
        val creds = RouterCredentials(state.routerIp, state.username, state.password, state.rememberCredentials)
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, isUnreachable = false) }
            when (val res = repository.login(creds)) {
                is RouterResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isAuthenticated = true,
                            snackbarMessage = "Connected to OpenWrt (${creds.routerIp.trim()})"
                        )
                    }
                    loadTabData(_uiState.value.selectedTab)
                }
                is RouterResult.Error -> _uiState.update {
                    it.copy(isLoading = false, errorMessage = res.message, isUnreachable = res.isUnreachable)
                }
            }
        }
    }

    fun loadTabData(tab: RouterTab = _uiState.value.selectedTab) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, isUnreachable = false) }
            when (tab) {
                RouterTab.HOME -> handleResult(repository.fetchDashboard()) { dash ->
                    _uiState.update { it.copy(isLoading = false, dashboard = dash) }
                    launch {
                        val pbrRes = repository.fetchPbrPolicies()
                        if (pbrRes is RouterResult.Success) {
                            _uiState.update { it.copy(pbrPolicies = pbrRes.data) }
                        }
                    }
                }
                RouterTab.WIFI -> handleResult(repository.fetchWifi()) { radios ->
                    _uiState.update { it.copy(isLoading = false, wifiRadios = radios) }
                }
                RouterTab.SPEED -> _uiState.update { it.copy(isLoading = false) }
                RouterTab.NETWORK -> {
                    val dnsRes = repository.fetchDns()
                    val clientsRes = repository.fetchClients()
                    val pfRes = repository.fetchPortForwards()
                    val ifRes = repository.fetchInterfaces()
                    val rtRes = repository.fetchRoutes()
                    if (dnsRes is RouterResult.Error) {
                        applyError(dnsRes)
                    } else if (clientsRes is RouterResult.Error) {
                        applyError(clientsRes)
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                dnsConfig = (dnsRes as RouterResult.Success).data,
                                clients = (clientsRes as RouterResult.Success).data,
                                portForwards = (pfRes as? RouterResult.Success)?.data ?: emptyList(),
                                interfaces = (ifRes as? RouterResult.Success)?.data ?: emptyList(),
                                routes = (rtRes as? RouterResult.Success)?.data ?: emptyList()
                            )
                        }
                    }
                }
                RouterTab.SYSTEM -> {
                    val dashRes = repository.fetchDashboard()
                    val logsRes = repository.fetchLogs()
                    val procRes = repository.fetchProcesses()
                    val cronRes = repository.fetchCrontab()
                    val pkgRes = repository.fetchPackages()
                    if (dashRes is RouterResult.Error) {
                        applyError(dashRes)
                    } else if (logsRes is RouterResult.Error) {
                        applyError(logsRes)
                    } else {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                dashboard = (dashRes as RouterResult.Success).data,
                                logs = (logsRes as RouterResult.Success).data,
                                processes = (procRes as? RouterResult.Success)?.data ?: emptyList(),
                                crontab = (cronRes as? RouterResult.Success)?.data ?: emptyList(),
                                packages = (pkgRes as? RouterResult.Success)?.data ?: emptyList()
                            )
                        }
                    }
                }
            }
        }
    }

    fun setVpnEnabled(enabled: Boolean) {
        runBusyAction(
            call = { repository.setVpnEnabled(enabled) },
            onSuccess = { dash ->
                val msg = if (dash.vpn.up) "Proton VPN ON (Kill Switch active)" else "VPN OFF (Direct WAN)"
                _uiState.update { it.copy(dashboard = dash, snackbarMessage = msg) }
            }
        )
    }

    fun setAdblockEnabled(enabled: Boolean) {
        runBusyAction(
            call = { repository.setAdblockEnabled(enabled) },
            onSuccess = { dash ->
                val msg = if (dash.adblock.enabled) "Adblock enabled" else "Adblock disabled"
                _uiState.update { it.copy(dashboard = dash, snackbarMessage = msg) }
            }
        )
    }

    fun reloadAdblock() {
        runBusyAction(
            call = { repository.reloadAdblock() },
            onSuccess = { dash ->
                _uiState.update { it.copy(dashboard = dash, snackbarMessage = "Adblock lists reloaded") }
            }
        )
    }

    fun saveWifi(iface: String, ssid: String, password: String, enabled: Boolean, hidden: Boolean, channel: String) {
        if (ssid.isBlank()) {
            _uiState.update { it.copy(snackbarMessage = "Wi-Fi name (SSID) cannot be empty") }
            return
        }
        if (password.isNotEmpty() && password.length < 8) {
            _uiState.update { it.copy(snackbarMessage = "Wi-Fi password must be at least 8 characters") }
            return
        }
        runBusyAction(
            call = { repository.saveWifi(iface, ssid.trim(), password, enabled, hidden, channel) },
            onSuccess = {
                _uiState.update { it.copy(snackbarMessage = "Wi-Fi updated ($ssid)") }
                loadTabData(RouterTab.WIFI)
            }
        )
    }

    fun saveDns(config: DnsConfig) {
        runBusyAction(
            call = { repository.saveDns(config) },
            onSuccess = {
                _uiState.update { it.copy(dnsConfig = config, snackbarMessage = "DNS settings applied") }
            }
        )
    }

    fun restartService(name: String) {
        runBusyAction(
            call = { repository.restartService(name) },
            onSuccess = {
                _uiState.update { it.copy(snackbarMessage = "Service '$name' restarted") }
            }
        )
    }

    fun renewWan() {
        runBusyAction(
            call = { repository.renewWan() },
            onSuccess = { dash ->
                _uiState.update { it.copy(dashboard = dash, snackbarMessage = "WAN DHCP renewed") }
            }
        )
    }

    fun togglePortForward(index: Int, enabled: Boolean) {
        runBusyAction(
            call = { repository.togglePortForward(index, enabled) },
            onSuccess = {
                _uiState.update {
                    it.copy(
                        portForwards = it.portForwards.map { pf ->
                            if (pf.index == index) pf.copy(enabled = enabled) else pf
                        },
                        snackbarMessage = if (enabled) "Rule enabled" else "Rule disabled"
                    )
                }
            }
        )
    }

    fun togglePbrPolicy(index: Int, enabled: Boolean) {
        runBusyAction(
            call = { repository.togglePbrPolicy(index, enabled) },
            onSuccess = {
                _uiState.update {
                    it.copy(
                        pbrPolicies = it.pbrPolicies.map { p ->
                            if (p.index == index) p.copy(enabled = enabled) else p
                        },
                        snackbarMessage = if (enabled) "PBR policy enabled" else "PBR policy disabled"
                    )
                }
            }
        )
    }

    fun scanWifi(device: String) {
        runBusyAction(
            call = { repository.scanWifi(device) },
            onSuccess = { list ->
                _uiState.update {
                    it.copy(
                        wifiScanResults = list,
                        snackbarMessage = "Found ${list.size} nearby networks"
                    )
                }
            }
        )
    }

    fun runDiagnostic(tool: String, host: String) {
        if (host.isBlank()) return
        runBusyAction(
            call = { repository.runDiagnostic(tool, host.trim()) },
            onSuccess = { out -> _uiState.update { it.copy(diagOutput = out) } }
        )
    }

    fun searchPackages(query: String) {
        runBusyAction(
            call = { repository.fetchPackages(query.trim()) },
            onSuccess = { list -> _uiState.update { it.copy(packages = list) } }
        )
    }

    fun inspectClient(client: ClientDevice) {
        _uiState.update { it.copy(selectedClient = client, clientConnections = emptyList(), isLoadingClientConns = true) }
        viewModelScope.launch {
            when (val res = repository.fetchClientConnections(client.ip)) {
                is RouterResult.Success -> _uiState.update {
                    it.copy(isLoadingClientConns = false, clientConnections = res.data)
                }
                is RouterResult.Error -> _uiState.update {
                    it.copy(isLoadingClientConns = false, snackbarMessage = res.message)
                }
            }
        }
    }

    fun dismissClientInspect() {
        _uiState.update { it.copy(selectedClient = null, clientConnections = emptyList(), isLoadingClientConns = false) }
    }

    fun updateDeviceControl(
        client: ClientDevice,
        blocked: Boolean,
        vpnBypass: Boolean,
        adblockBypass: Boolean
    ) {
        runBusyAction(
            call = { repository.updateDeviceControl(client.mac, client.ip, blocked, vpnBypass, adblockBypass) },
            onSuccess = {
                val updated = client.copy(blocked = blocked, vpnBypass = vpnBypass, adblockBypass = adblockBypass)
                _uiState.update { state ->
                    state.copy(
                        selectedClient = updated,
                        clients = state.clients.map { if (it.mac == client.mac) updated else it },
                        snackbarMessage = "Updated rules for ${client.hostname}"
                    )
                }
            }
        )
    }

    fun startSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = viewModelScope.launch {
            speedTestRepository.runSpeedTest().collect { testState ->
                _uiState.update { it.copy(speedTestState = testState) }
                if (testState.phase == SpeedTestPhase.DONE) {
                    val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                    val record = SpeedTestRecord(
                        timestamp = time,
                        pingMs = testState.pingMs,
                        jitterMs = testState.jitterMs,
                        downloadMbps = testState.downloadMbps,
                        uploadMbps = testState.uploadMbps,
                        publicIp = testState.publicIp,
                        vpnActive = _uiState.value.dashboard?.vpn?.up == true
                    )
                    _uiState.update {
                        it.copy(speedTestHistory = (listOf(record) + it.speedTestHistory).take(5))
                    }
                }
            }
        }
    }

    fun stopSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = null
        _uiState.update { it.copy(speedTestState = SpeedTestState()) }
    }

    fun rebootRouter() {
        runBusyAction(
            call = { repository.rebootRouter() },
            onSuccess = {
                _uiState.update { it.copy(snackbarMessage = "Router rebooting... Reconnect in ~45s") }
            }
        )
    }

    fun disconnect() {
        repository.clearSession()
        _uiState.update {
            it.copy(
                isAuthenticated = false,
                password = "",
                dashboard = null,
                wifiRadios = emptyList(),
                dnsConfig = null,
                clients = emptyList(),
                logs = emptyList(),
                errorMessage = null
            )
        }
    }

    private fun <T> runBusyAction(
        call: suspend () -> RouterResult<T>,
        onSuccess: (T) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusyAction = true, errorMessage = null) }
            when (val res = call()) {
                is RouterResult.Success -> {
                    _uiState.update { it.copy(isBusyAction = false) }
                    onSuccess(res.data)
                }
                is RouterResult.Error -> {
                    _uiState.update { it.copy(isBusyAction = false) }
                    applyError(res)
                }
            }
        }
    }

    private inline fun <T> handleResult(result: RouterResult<T>, onSuccess: (T) -> Unit) {
        when (result) {
            is RouterResult.Success -> onSuccess(result.data)
            is RouterResult.Error -> applyError(result)
        }
    }

    private fun applyError(err: RouterResult.Error) {
        _uiState.update {
            it.copy(
                isLoading = false,
                isAuthenticated = !err.isAuthError,
                isUnreachable = err.isUnreachable,
                errorMessage = err.message
            )
        }
    }
}
