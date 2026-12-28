package com.codeguyakash.openwrtvpn.ui.main

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.codeguyakash.openwrtvpn.R
import com.codeguyakash.openwrtvpn.data.ClientDevice
import com.codeguyakash.openwrtvpn.data.DnsConfig
import com.codeguyakash.openwrtvpn.data.RouterDashboard
import com.codeguyakash.openwrtvpn.data.WifiRadio

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MainScreenViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showVpnOffDialog by remember { mutableStateOf(false) }
    var showRebootDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    if (showVpnOffDialog) {
        ConfirmDialog(
            title = "Turn off Proton VPN?",
            body = "All Wi-Fi & LAN traffic will switch to direct ISP WAN and the Kill Switch will be disabled.",
            confirmLabel = "Turn Off",
            onConfirm = {
                showVpnOffDialog = false
                viewModel.setVpnEnabled(false)
            },
            onDismiss = { showVpnOffDialog = false }
        )
    }

    if (showRebootDialog) {
        ConfirmDialog(
            title = "Reboot OpenWrt Router?",
            body = "Wi-Fi and internet will disconnect for ~45 seconds while the router restarts.",
            confirmLabel = "Reboot",
            onConfirm = {
                showRebootDialog = false
                viewModel.rebootRouter()
            },
            onDismiss = { showRebootDialog = false }
        )
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                actions = {
                    if (state.isAuthenticated) {
                        TextButton(
                            onClick = { viewModel.loadTabData() },
                            enabled = !state.isLoading && !state.isBusyAction
                        ) {
                            Text("Refresh")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (state.isAuthenticated) {
                NavigationBar {
                    RouterTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = state.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = {
                                Text(
                                    text = tab.label.take(1),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            NetworkBanner(
                isNetworkConnected = state.isNetworkConnected,
                routerIp = state.routerIp,
                isUnreachable = state.isUnreachable
            )

            if (!state.isAuthenticated) {
                RouterLoginCard(
                    state = state,
                    onIpChange = viewModel::updateRouterIp,
                    onUsernameChange = viewModel::updateUsername,
                    onPasswordChange = viewModel::updatePassword,
                    onRememberChange = viewModel::updateRememberCredentials,
                    onConnect = viewModel::connectAndLogin
                )
            } else {
                if (state.isLoading && !hasTabContent(state)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    if (state.errorMessage != null) {
                        ErrorRetryCard(
                            message = state.errorMessage!!,
                            isLoading = state.isLoading,
                            onRetry = { viewModel.loadTabData() }
                        )
                    }
                    when (state.selectedTab) {
                        RouterTab.HOME -> state.dashboard?.let { dash ->
                            HomeTab(
                                dash = dash,
                                isBusy = state.isLoading || state.isBusyAction,
                                onToggleVpn = {
                                    if (dash.vpn.up) showVpnOffDialog = true
                                    else viewModel.setVpnEnabled(true)
                                },
                                onToggleAdblock = viewModel::setAdblockEnabled,
                                onReloadAdblock = viewModel::reloadAdblock
                            )
                        }
                        RouterTab.WIFI -> WifiTab(
                            radios = state.wifiRadios,
                            isBusy = state.isLoading || state.isBusyAction,
                            onSaveWifi = viewModel::saveWifi
                        )
                        RouterTab.NETWORK -> NetworkTab(
                            dnsConfig = state.dnsConfig,
                            clients = state.clients,
                            isBusy = state.isLoading || state.isBusyAction,
                            onSaveDns = viewModel::saveDns
                        )
                        RouterTab.SYSTEM -> SystemTab(
                            dash = state.dashboard,
                            logs = state.logs,
                            isBusy = state.isLoading || state.isBusyAction,
                            onRestartService = viewModel::restartService,
                            onRebootClick = { showRebootDialog = true },
                            onDisconnect = viewModel::disconnect
                        )
                    }
                }
            }
        }
    }
}

private fun hasTabContent(state: MainUiState): Boolean = when (state.selectedTab) {
    RouterTab.HOME -> state.dashboard != null
    RouterTab.WIFI -> state.wifiRadios.isNotEmpty()
    RouterTab.NETWORK -> state.dnsConfig != null
    RouterTab.SYSTEM -> state.dashboard != null || state.logs.isNotEmpty()
}

@Composable
private fun HomeTab(
    dash: RouterDashboard,
    isBusy: Boolean,
    onToggleVpn: () -> Unit,
    onToggleAdblock: (Boolean) -> Unit,
    onReloadAdblock: () -> Unit
) {
    // 1. Proton VPN Card
    val vpnContainer = if (dash.vpn.up) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer
    val vpnContent = if (dash.vpn.up) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(color = vpnContainer, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (dash.vpn.up) "Proton VPN Active" else "VPN Off (Direct WAN)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = vpnContent
                    )
                    Text(
                        text = if (dash.vpn.up) "All LAN & Wi-Fi traffic routed via WireGuard" else "Direct ISP WAN active",
                        style = MaterialTheme.typography.bodySmall,
                        color = vpnContent
                    )
                }
            }
            InfoRow("Endpoint", dash.vpn.endpoint.ifBlank { "—" })
            InfoRow("Kill Switch", if (dash.vpn.killSwitch) "Active (Strict)" else "Disabled")
            InfoRow("Policy Routing", if (dash.vpn.pbrActive) "Active" else "Stopped")
            InfoRow("Tunnel Transfer", "↓ ${formatBytes(dash.vpn.rxBytes)}  ↑ ${formatBytes(dash.vpn.txBytes)}")
            Button(
                onClick = onToggleVpn,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = if (dash.vpn.up) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                }
            ) {
                Text(if (dash.vpn.up) "Turn Off VPN" else "Turn On VPN")
            }
        }
    }

    // 2. Adblock Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Adblock Protection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Status: ${dash.adblock.status} • Blocked: ${dash.adblock.blockedDomains}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = dash.adblock.enabled,
                    onCheckedChange = onToggleAdblock,
                    enabled = !isBusy
                )
            }
            if (dash.adblock.feeds.isNotBlank()) {
                Text(
                    text = "Feeds: ${dash.adblock.feeds}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onReloadAdblock,
                enabled = !isBusy && dash.adblock.enabled,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Reload Adblock Lists")
            }
        }
    }

    // 3. System & WAN Stats Card
    val memUsed = (dash.system.memTotalBytes - dash.system.memAvailBytes).coerceAtLeast(0L)
    val memFraction = if (dash.system.memTotalBytes > 0) memUsed.toFloat() / dash.system.memTotalBytes else 0f
    val flashFraction = if (dash.system.rootTotalKb > 0) dash.system.rootUsedKb.toFloat() / dash.system.rootTotalKb else 0f
    val load1m = "%.2f".format(dash.system.loadRaw / 65536.0)
    val load5m = "%.2f".format(dash.system.load5mRaw / 65536.0)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${dash.system.model} Stats", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            InfoRow("OpenWrt", dash.system.version)
            InfoRow("Uptime", formatDuration(dash.system.uptimeSec))
            InfoRow("CPU Load (1m / 5m)", "$load1m / $load5m")
            InfoRow("Connected Clients", "${dash.system.clientCount} devices")
            InfoRow("WAN IP", if (dash.wan.up) "${dash.wan.ip} (GW ${dash.wan.gateway})" else "Down")
            InfoRow("RAM (${(memFraction * 100).toInt()}%)", "${formatBytes(memUsed)} / ${formatBytes(dash.system.memTotalBytes)}")
            LinearProgressIndicator(
                progress = { memFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
            InfoRow("Flash Storage (${(flashFraction * 100).toInt()}%)", "${formatBytes(dash.system.rootUsedKb * 1024)} / ${formatBytes(dash.system.rootTotalKb * 1024)}")
            LinearProgressIndicator(
                progress = { flashFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun WifiTab(
    radios: List<WifiRadio>,
    isBusy: Boolean,
    onSaveWifi: (iface: String, ssid: String, password: String, enabled: Boolean, hidden: Boolean, channel: String) -> Unit
) {
    radios.forEach { radio ->
        var ssid by remember(radio.iface, radio.ssid) { mutableStateOf(radio.ssid) }
        var password by remember(radio.iface, radio.password) { mutableStateOf(radio.password) }
        var showPassword by remember(radio.iface) { mutableStateOf(false) }
        var enabled by remember(radio.iface, radio.enabled) { mutableStateOf(radio.enabled) }
        var hidden by remember(radio.iface, radio.hidden) { mutableStateOf(radio.hidden) }
        var channel by remember(radio.iface, radio.channel) { mutableStateOf(radio.channel) }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (radio.band == "5g") "5 GHz Wi-Fi (${radio.device})" else "2.4 GHz Wi-Fi (${radio.device})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = !isBusy)
                }

                OutlinedTextField(
                    value = ssid,
                    onValueChange = { ssid = it },
                    label = { Text("Wi-Fi Name (SSID)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Wi-Fi Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        TextButton(onClick = { showPassword = !showPassword }) {
                            Text(if (showPassword) "Hide" else "Show")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = channel,
                    onValueChange = { channel = it },
                    label = { Text("Channel (e.g. auto, 1, 6, 11, 36)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hide SSID", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = hidden, onCheckedChange = { hidden = it }, enabled = !isBusy)
                }

                Button(
                    onClick = { onSaveWifi(radio.iface, ssid, password, enabled, hidden, channel) },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save ${radio.band.uppercase()} Wi-Fi")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NetworkTab(
    dnsConfig: DnsConfig?,
    clients: List<ClientDevice>,
    isBusy: Boolean,
    onSaveDns: (DnsConfig) -> Unit
) {
    dnsConfig?.let { cfg ->
        var servers by remember(cfg.servers) { mutableStateOf(cfg.servers) }
        var noresolv by remember(cfg.noresolv) { mutableStateOf(cfg.noresolv) }
        var filterAaaa by remember(cfg.filterAaaa) { mutableStateOf(cfg.filterAaaa) }
        var rebind by remember(cfg.rebindProtection) { mutableStateOf(cfg.rebindProtection) }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("DNS Settings (dnsmasq)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                OutlinedTextField(
                    value = servers,
                    onValueChange = { servers = it },
                    label = { Text("Upstream DNS Servers (space-separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { servers = "10.2.0.1"; noresolv = true }, label = { Text("Proton (10.2.0.1)") })
                    AssistChip(onClick = { servers = "1.1.1.1 1.0.0.1" }, label = { Text("Cloudflare") })
                    AssistChip(onClick = { servers = "9.9.9.9" }, label = { Text("Quad9") })
                    AssistChip(onClick = { servers = "8.8.8.8 8.8.4.4" }, label = { Text("Google") })
                }

                ToggleRow("Ignore /etc/resolv.conf (noresolv)", noresolv, !isBusy) { noresolv = it }
                ToggleRow("Filter IPv6 AAAA Records", filterAaaa, !isBusy) { filterAaaa = it }
                ToggleRow("DNS Rebind Protection", rebind, !isBusy) { rebind = it }

                Button(
                    onClick = { onSaveDns(DnsConfig(servers.trim(), noresolv, filterAaaa, rebind)) },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save DNS Settings")
                }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Connected Devices (${clients.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (clients.isEmpty()) {
                Text("No active DHCP leases found.", style = MaterialTheme.typography.bodyMedium)
            } else {
                clients.forEachIndexed { idx, client ->
                    if (idx > 0) HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(client.hostname, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(
                            "${client.ip}  •  ${client.mac}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemTab(
    dash: RouterDashboard?,
    logs: List<String>,
    isBusy: Boolean,
    onRestartService: (String) -> Unit,
    onRebootClick: () -> Unit,
    onDisconnect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Restart Services", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("network", "firewall", "dnsmasq", "adblock", "pbr").forEach { svc ->
                    OutlinedButton(
                        onClick = { onRestartService(svc) },
                        enabled = !isBusy
                    ) {
                        Text(svc)
                    }
                }
            }
            HorizontalDivider()
            Button(
                onClick = onRebootClick,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Reboot Router")
            }
            OutlinedButton(
                onClick = onDisconnect,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Sign Out / Change Router")
            }
            val context = LocalContext.current
            OutlinedButton(
                onClick = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/sponsors/codeguyakash"))
                    context.startActivity(intent)
                },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Sponsor on GitHub")
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Recent System Logs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (logs.isEmpty()) {
                Text("No logs loaded.", style = MaterialTheme.typography.bodySmall)
            } else {
                logs.takeLast(25).forEach { line ->
                    Text(
                        text = line,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun NetworkBanner(isNetworkConnected: Boolean, routerIp: String, isUnreachable: Boolean) {
    val errorState = !isNetworkConnected || isUnreachable
    val containerColor = if (errorState) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val contentColor = if (errorState) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    val text = when {
        !isNetworkConnected -> "Wi-Fi disconnected. Connect to OpenWrt Wi-Fi."
        isUnreachable -> "Router ($routerIp) unreachable. Check Wi-Fi connection."
        else -> "Connected to OpenWrt LAN ($routerIp)"
    }
    Surface(modifier = Modifier.fillMaxWidth(), color = containerColor, shape = MaterialTheme.shapes.medium) {
        Text(
            text = text,
            color = contentColor,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
private fun RouterLoginCard(
    state: MainUiState,
    onIpChange: (String) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRememberChange: (Boolean) -> Unit,
    onConnect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            var showRouterPassword by remember { mutableStateOf(false) }
            Text("OpenWrt Router Login", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(value = state.routerIp, onValueChange = onIpChange, label = { Text("Router IP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = state.username, onValueChange = onUsernameChange, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = state.password,
                onValueChange = onPasswordChange,
                label = { Text("Router Password") },
                singleLine = true,
                visualTransformation = if (showRouterPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    TextButton(onClick = { showRouterPassword = !showRouterPassword }) {
                        Text(if (showRouterPassword) "Hide" else "Show")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            ToggleRow("Remember credentials", state.rememberCredentials, !state.isLoading, onRememberChange)
            if (state.errorMessage != null) {
                Text(state.errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = onConnect,
                enabled = !state.isLoading,
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(10.dp))
                    Text("Connecting...")
                } else {
                    Text("Connect")
                }
            }
        }
    }
}

@Composable
private fun ErrorRetryCard(message: String, isLoading: Boolean, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            Button(onClick = onRetry, enabled = !isLoading, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (isLoading) "Retrying..." else "Retry")
            }
        }
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}

private fun formatDuration(sec: Long): String {
    val d = sec / 86400
    val h = (sec % 86400) / 3600
    val m = (sec % 3600) / 60
    return when {
        d > 0 -> "${d}d ${h}h ${m}m"
        h > 0 -> "${h}h ${m}m"
        else -> "${m}m"
    }
}
