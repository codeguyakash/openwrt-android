package com.codeguyakash.openwrtvpn.ui.main

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.codeguyakash.openwrtvpn.R
import com.codeguyakash.openwrtvpn.data.ClientConnection
import com.codeguyakash.openwrtvpn.data.ClientDevice
import com.codeguyakash.openwrtvpn.data.DnsConfig
import com.codeguyakash.openwrtvpn.data.PbrPolicy
import com.codeguyakash.openwrtvpn.data.PortForward
import com.codeguyakash.openwrtvpn.data.RouterDashboard
import com.codeguyakash.openwrtvpn.data.RouterInterface
import com.codeguyakash.openwrtvpn.data.WifiRadio
import com.codeguyakash.openwrtvpn.data.WifiScanItem
import com.codeguyakash.openwrtvpn.ui.about.AboutScreen
import com.codeguyakash.openwrtvpn.ui.speed.SpeedTestScreen
import kotlinx.coroutines.launch

private data class PendingConfirm(
    val title: String,
    val body: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onItemClick: (NavKey) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MainScreenViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingConfirm by remember { mutableStateOf<PendingConfirm?>(null) }
    var showAbout by remember { mutableStateOf(false) }

    if (showAbout) {
        AboutScreen(
            onBack = { showAbout = false },
            modifier = modifier
        )
        return
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    if (state.selectedClient != null) {
        val dev = state.selectedClient!!
        ClientActivityDialog(
            client = dev,
            connections = state.clientConnections,
            isLoading = state.isLoadingClientConns,
            isBusy = state.isBusyAction,
            onToggleBlock = { shouldBlock ->
                if (shouldBlock) {
                    pendingConfirm = PendingConfirm(
                        title = "Block ${dev.hostname}?",
                        body = "${dev.hostname} (${dev.ip}) will lose all internet and LAN forwarding access.",
                        confirmLabel = "Block",
                        onConfirm = { viewModel.updateDeviceControl(dev, true, dev.vpnBypass, dev.adblockBypass) }
                    )
                } else {
                    viewModel.updateDeviceControl(dev, false, dev.vpnBypass, dev.adblockBypass)
                }
            },
            onToggleVpn = { useVpn ->
                viewModel.updateDeviceControl(dev, dev.blocked, !useVpn, dev.adblockBypass)
            },
            onToggleAdblock = { useAdblock ->
                viewModel.updateDeviceControl(dev, dev.blocked, dev.vpnBypass, !useAdblock)
            },
            onRefresh = { viewModel.inspectClient(dev) },
            onDismiss = viewModel::dismissClientInspect
        )
    }

    pendingConfirm?.let { confirm ->
        ConfirmDialog(
            title = confirm.title,
            body = confirm.body,
            confirmLabel = confirm.confirmLabel,
            onConfirm = {
                pendingConfirm = null
                confirm.onConfirm()
            },
            onDismiss = { pendingConfirm = null }
        )
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = when {
                                state.isProbingRouter -> "Checking OpenWrt • ${state.routerIp}"
                                !state.isNetworkConnected || state.isOpenWrtDetected == false || state.isUnreachable ->
                                    "Not connected to OpenWrt • ${state.routerIp}"
                                else -> "OpenWrt Connected • ${state.routerIp}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (!state.isNetworkConnected || state.isOpenWrtDetected == false || state.isUnreachable) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                actions = {
                    if (state.isAuthenticated) {
                        IconButton(
                            onClick = { viewModel.loadTabData() },
                            enabled = !state.isLoading && !state.isBusyAction
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                        }
                    }
                    IconButton(onClick = { showAbout = true }) {
                        Icon(Icons.Rounded.Info, contentDescription = "About")
                    }
                }
            )
        },
        bottomBar = {
            if (state.isAuthenticated) {
                NavigationBar {
                    RouterTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            RouterTab.HOME -> Icons.Rounded.Home
                            RouterTab.WIFI -> Icons.Rounded.Wifi
                            RouterTab.SPEED -> Icons.Rounded.Speed
                            RouterTab.NETWORK -> Icons.Rounded.Public
                            RouterTab.SYSTEM -> Icons.Rounded.Tune
                        }
                        NavigationBarItem(
                            selected = state.selectedTab == tab,
                            onClick = { viewModel.selectTab(tab) },
                            icon = { Icon(icon, contentDescription = tab.label) },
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!state.isNetworkConnected || state.isOpenWrtDetected == false || state.isUnreachable) {
                OpenWrtConnectionWarningCard(
                    routerIp = state.routerIp,
                    isNetworkConnected = state.isNetworkConnected,
                    isChecking = state.isProbingRouter,
                    onCheckAgain = viewModel::recheckRouterConnection
                )
            }

            if (!state.isAuthenticated) {
                RouterLoginCard(
                    state = state,
                    onIpChange = viewModel::updateRouterIp,
                    onAutoDetectIp = viewModel::autoDetectRouterIp,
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
                            .height(260.dp),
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
                                pbrPolicies = state.pbrPolicies,
                                isBusy = state.isLoading || state.isBusyAction,
                                onToggleVpn = {
                                    if (dash.vpn.up) {
                                        pendingConfirm = PendingConfirm(
                                            title = "Turn off Proton VPN?",
                                            body = "All Wi-Fi & LAN traffic will switch to direct ISP WAN and the Kill Switch will be disabled.",
                                            confirmLabel = "Turn Off",
                                            onConfirm = { viewModel.setVpnEnabled(false) }
                                        )
                                    } else {
                                        viewModel.setVpnEnabled(true)
                                    }
                                },
                                onTogglePbrPolicy = { idx, enabled ->
                                    if (!enabled) {
                                        val name = state.pbrPolicies.firstOrNull { it.index == idx }?.name ?: "PBR rule"
                                        pendingConfirm = PendingConfirm(
                                            title = "Disable PBR rule?",
                                            body = "\"$name\" will stop routing matching traffic.",
                                            confirmLabel = "Disable",
                                            onConfirm = { viewModel.togglePbrPolicy(idx, false) }
                                        )
                                    } else {
                                        viewModel.togglePbrPolicy(idx, true)
                                    }
                                },
                                onToggleAdblock = { enabled ->
                                    if (!enabled) {
                                        pendingConfirm = PendingConfirm(
                                            title = "Turn off Adblock?",
                                            body = "DNS-level ad and tracker blocking will be disabled for all LAN devices.",
                                            confirmLabel = "Turn Off",
                                            onConfirm = { viewModel.setAdblockEnabled(false) }
                                        )
                                    } else {
                                        viewModel.setAdblockEnabled(true)
                                    }
                                },
                                onReloadAdblock = viewModel::reloadAdblock,
                                onRenewWan = viewModel::renewWan
                            )
                        }
                        RouterTab.WIFI -> WifiTab(
                            radios = state.wifiRadios,
                            scanResults = state.wifiScanResults,
                            isBusy = state.isLoading || state.isBusyAction,
                            onSaveWifi = { iface, ssid, password, enabled, hidden, channel ->
                                if (!enabled) {
                                    pendingConfirm = PendingConfirm(
                                        title = "Disable Wi-Fi radio?",
                                        body = "\"$ssid\" will stop broadcasting and disconnect wireless clients on this band.",
                                        confirmLabel = "Disable",
                                        onConfirm = { viewModel.saveWifi(iface, ssid, password, false, hidden, channel) }
                                    )
                                } else {
                                    viewModel.saveWifi(iface, ssid, password, true, hidden, channel)
                                }
                            },
                            onScanWifi = viewModel::scanWifi
                        )
                        RouterTab.SPEED -> SpeedTestScreen(
                            state = state.speedTestState,
                            history = state.speedTestHistory,
                            vpnActive = state.dashboard?.vpn?.up == true,
                            onStart = viewModel::startSpeedTest,
                            onStop = viewModel::stopSpeedTest
                        )
                        RouterTab.NETWORK -> NetworkTab(
                            dnsConfig = state.dnsConfig,
                            interfaces = state.interfaces,
                            routes = state.routes,
                            clients = state.clients,
                            portForwards = state.portForwards,
                            diagOutput = state.diagOutput,
                            clientSearch = state.clientSearch,
                            onClientSearchChange = viewModel::updateClientSearch,
                            isBusy = state.isLoading || state.isBusyAction,
                            onSaveDns = viewModel::saveDns,
                            onTogglePortForward = { idx, enabled ->
                                if (!enabled) {
                                    val name = state.portForwards.firstOrNull { it.index == idx }?.name ?: "rule"
                                    pendingConfirm = PendingConfirm(
                                        title = "Disable port forward?",
                                        body = "Firewall redirect \"$name\" will be disabled.",
                                        confirmLabel = "Disable",
                                        onConfirm = { viewModel.togglePortForward(idx, false) }
                                    )
                                } else {
                                    viewModel.togglePortForward(idx, true)
                                }
                            },
                            onRunDiagnostic = viewModel::runDiagnostic,
                            onInspectClient = viewModel::inspectClient,
                            onCopyText = { label ->
                                scope.launch { snackbarHostState.showSnackbar("Copied $label") }
                            }
                        )
                        RouterTab.SYSTEM -> SystemTab(
                            logs = state.logs,
                            processes = state.processes,
                            crontab = state.crontab,
                            packages = state.packages,
                            logFilter = state.logFilter,
                            onLogFilterChange = viewModel::updateLogFilter,
                            isBusy = state.isLoading || state.isBusyAction,
                            onRestartService = viewModel::restartService,
                            onSearchPackages = viewModel::searchPackages,
                            onRebootClick = {
                                pendingConfirm = PendingConfirm(
                                    title = "Reboot OpenWrt Router?",
                                    body = "Wi-Fi and internet will disconnect for ~45 seconds while the router restarts.",
                                    confirmLabel = "Reboot",
                                    onConfirm = viewModel::rebootRouter
                                )
                            },
                            onDisconnect = viewModel::disconnect,
                            onOpenAbout = { showAbout = true }
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun hasTabContent(state: MainUiState): Boolean = when (state.selectedTab) {
    RouterTab.HOME -> state.dashboard != null
    RouterTab.WIFI -> state.wifiRadios.isNotEmpty()
    RouterTab.SPEED -> true
    RouterTab.NETWORK -> state.dnsConfig != null
    RouterTab.SYSTEM -> state.dashboard != null || state.logs.isNotEmpty()
}

@Composable
private fun HomeTab(
    dash: RouterDashboard,
    pbrPolicies: List<PbrPolicy>,
    isBusy: Boolean,
    onToggleVpn: () -> Unit,
    onTogglePbrPolicy: (Int, Boolean) -> Unit,
    onToggleAdblock: (Boolean) -> Unit,
    onReloadAdblock: () -> Unit,
    onRenewWan: () -> Unit
) {
    val vpnContainer = if (dash.vpn.up) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val vpnContent = if (dash.vpn.up) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Surface(
        color = vpnContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(vpnContent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (dash.vpn.up) Icons.Rounded.Shield else Icons.Rounded.GppBad,
                        contentDescription = null,
                        tint = vpnContent,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (dash.vpn.up) "Protected • Proton VPN" else "Unprotected • Direct WAN",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = vpnContent
                    )
                    Text(
                        text = dash.vpn.endpoint.ifBlank { "No endpoint" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = vpnContent.copy(alpha = 0.85f)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Kill Switch",
                    value = if (dash.vpn.killSwitch) "Strict ON" else "OFF",
                    contentColor = vpnContent,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Policy Routing",
                    value = if (dash.vpn.pbrActive) "Active" else "Stopped",
                    contentColor = vpnContent,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Downloaded",
                    value = formatBytes(dash.vpn.rxBytes),
                    contentColor = vpnContent,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Uploaded",
                    value = formatBytes(dash.vpn.txBytes),
                    contentColor = vpnContent,
                    modifier = Modifier.weight(1f)
                )
            }

            Button(
                onClick = onToggleVpn,
                enabled = !isBusy,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = if (dash.vpn.up) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                }
            ) {
                Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (dash.vpn.up) "Turn Off VPN" else "Turn On VPN")
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Block, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Adblock Protection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${dash.adblock.status} • ${dash.adblock.blockedDomains} domains",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(checked = dash.adblock.enabled, onCheckedChange = onToggleAdblock, enabled = !isBusy)
            }
            if (dash.adblock.feeds.isNotBlank()) {
                Text(
                    text = "Feeds: ${dash.adblock.feeds}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onReloadAdblock,
                enabled = !isBusy && dash.adblock.enabled,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Reload Adblock Lists")
            }
        }
    }

    val memUsed = (dash.system.memTotalBytes - dash.system.memAvailBytes).coerceAtLeast(0L)
    val memFraction = if (dash.system.memTotalBytes > 0) memUsed.toFloat() / dash.system.memTotalBytes else 0f
    val flashFraction = if (dash.system.rootTotalKb > 0) dash.system.rootUsedKb.toFloat() / dash.system.rootTotalKb else 0f
    val load1m = "%.2f".format(dash.system.loadRaw / 65536.0)
    val load5m = "%.2f".format(dash.system.load5mRaw / 65536.0)
    val load15m = "%.2f".format(dash.system.load15mRaw / 65536.0)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(dash.system.model, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Hostname: ${dash.system.hostname} • Uptime ${formatDuration(dash.system.uptimeSec)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            HorizontalDivider()
            InfoRow("Firmware Version", "OpenWrt ${dash.system.version} ${dash.system.revision}".trim())
            if (dash.system.kernel.isNotBlank()) InfoRow("Kernel Version", dash.system.kernel)
            if (dash.system.arch.isNotBlank()) InfoRow("Architecture", dash.system.arch)
            if (dash.system.target.isNotBlank()) InfoRow("Target Platform", dash.system.target)
            if (dash.system.localTime.isNotBlank()) InfoRow("Router Time", dash.system.localTime)
            InfoRow("Load Avg (1/5/15m)", "$load1m / $load5m / $load15m")
            InfoRow("Connected Clients", "${dash.system.clientCount} devices")
            InfoRow("WAN IP", if (dash.wan.up) "${dash.wan.ip} (GW ${dash.wan.gateway})" else "Down")
            InfoRow("RAM (${(memFraction * 100).toInt()}%)", "${formatBytes(memUsed)} / ${formatBytes(dash.system.memTotalBytes)}")
            LinearProgressIndicator(
                progress = { memFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
            )
            InfoRow("Flash (${(flashFraction * 100).toInt()}%)", "${formatBytes(dash.system.rootUsedKb * 1024)} / ${formatBytes(dash.system.rootTotalKb * 1024)}")
            LinearProgressIndicator(
                progress = { flashFraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape)
            )
            OutlinedButton(
                onClick = onRenewWan,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Renew WAN DHCP")
            }
        }
    }

    if (pbrPolicies.isNotEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Policy Routing (PBR) Rules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                pbrPolicies.forEachIndexed { idx, policy ->
                    if (idx > 0) HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(policy.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            val detail = buildString {
                                append("→ ${policy.iface}")
                                if (policy.src.isNotBlank()) append(" • src: ${policy.src}")
                                if (policy.dest.isNotBlank()) append(" • dest: ${policy.dest}")
                            }
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = policy.enabled,
                            onCheckedChange = { onTogglePbrPolicy(policy.index, it) },
                            enabled = !isBusy
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = contentColor.copy(alpha = 0.10f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = contentColor.copy(alpha = 0.78f))
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = contentColor)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WifiTab(
    radios: List<WifiRadio>,
    scanResults: List<WifiScanItem>,
    isBusy: Boolean,
    onSaveWifi: (iface: String, ssid: String, password: String, enabled: Boolean, hidden: Boolean, channel: String) -> Unit,
    onScanWifi: (String) -> Unit
) {
    radios.forEach { radio ->
        var ssid by remember(radio.iface, radio.ssid) { mutableStateOf(radio.ssid) }
        var password by remember(radio.iface, radio.password) { mutableStateOf(radio.password) }
        var showPassword by remember(radio.iface) { mutableStateOf(false) }
        var enabled by remember(radio.iface, radio.enabled) { mutableStateOf(radio.enabled) }
        var hidden by remember(radio.iface, radio.hidden) { mutableStateOf(radio.hidden) }
        var channel by remember(radio.iface, radio.channel) { mutableStateOf(radio.channel) }

        val presets = if (radio.band == "5g") {
            listOf("auto", "36", "40", "44", "48", "149")
        } else {
            listOf("auto", "1", "6", "11")
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (radio.band == "5g") "5 GHz Wi-Fi (${radio.device})" else "2.4 GHz Wi-Fi (${radio.device})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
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
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Channel", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { ch ->
                        FilterChip(
                            selected = channel == ch,
                            onClick = { channel = ch },
                            label = { Text(ch) }
                        )
                    }
                }

                ToggleRow("Hide SSID", hidden, !isBusy) { hidden = it }

                Button(
                    onClick = { onSaveWifi(radio.iface, ssid, password, enabled, hidden, channel) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save ${radio.band.uppercase()} Wi-Fi")
                }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Channel Analysis (Nearby Wi-Fi)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onScanWifi("radio0") },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Scan 2.4 GHz")
                }
                OutlinedButton(
                    onClick = { onScanWifi("radio1") },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Text("Scan 5 GHz")
                }
            }
            scanResults.forEachIndexed { idx, net ->
                if (idx > 0) HorizontalDivider()
                InfoRow("${net.ssid} (Ch ${net.channel})", net.signal)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NetworkTab(
    dnsConfig: DnsConfig?,
    interfaces: List<RouterInterface>,
    routes: List<String>,
    clients: List<ClientDevice>,
    portForwards: List<PortForward>,
    diagOutput: String,
    clientSearch: String,
    onClientSearchChange: (String) -> Unit,
    isBusy: Boolean,
    onSaveDns: (DnsConfig) -> Unit,
    onTogglePortForward: (Int, Boolean) -> Unit,
    onRunDiagnostic: (String, String) -> Unit,
    onInspectClient: (ClientDevice) -> Unit,
    onCopyText: (String) -> Unit
) {
    val context = LocalContext.current

    dnsConfig?.let { cfg ->
        var servers by remember(cfg.servers) { mutableStateOf(cfg.servers) }
        var noresolv by remember(cfg.noresolv) { mutableStateOf(cfg.noresolv) }
        var filterAaaa by remember(cfg.filterAaaa) { mutableStateOf(cfg.filterAaaa) }
        var rebind by remember(cfg.rebindProtection) { mutableStateOf(cfg.rebindProtection) }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("DNS Settings (dnsmasq)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }

                OutlinedTextField(
                    value = servers,
                    onValueChange = { servers = it },
                    label = { Text("Upstream DNS Servers") },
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
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save DNS Settings")
                }
            }
        }
    }

    if (portForwards.isNotEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Firewall Port Forwards (${portForwards.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                portForwards.forEachIndexed { idx, pf ->
                    if (idx > 0) HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pf.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            val target = if (pf.destIp.isNotBlank()) "${pf.destIp}:${pf.destPort}" else "Router DNAT"
                            Text(
                                "${pf.proto.uppercase()} :${pf.srcDport} → $target",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = pf.enabled,
                            onCheckedChange = { onTogglePortForward(pf.index, it) },
                            enabled = !isBusy
                        )
                    }
                }
            }
        }
    }

    val filteredClients = remember(clients, clientSearch) {
        val q = clientSearch.trim().lowercase()
        if (q.isEmpty()) clients
        else clients.filter {
            it.hostname.lowercase().contains(q) || it.ip.contains(q) || it.mac.lowercase().contains(q)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Connected Devices (${filteredClients.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            OutlinedTextField(
                value = clientSearch,
                onValueChange = onClientSearchChange,
                label = { Text("Search name, IP, or MAC") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (filteredClients.isEmpty()) {
                Text("No matching devices.", style = MaterialTheme.typography.bodyMedium)
            } else {
                filteredClients.forEachIndexed { idx, client ->
                    if (idx > 0) HorizontalDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onInspectClient(client) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(client.hostname, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "${client.ip}  •  ${client.mac}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val badges = buildList {
                                if (client.blocked) add("BLOCKED")
                                if (client.vpnBypass) add("Direct WAN")
                                if (client.adblockBypass) add("No Adblock")
                            }.joinToString(" • ")
                            val sub = if (badges.isNotBlank()) {
                                "$badges  •  ${client.conns} active"
                            } else {
                                "${client.conns} active • ↓ ${formatBytes(client.rxBytes)}  ↑ ${formatBytes(client.txBytes)}"
                            }
                            Text(
                                sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (client.blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("IP", client.ip))
                            onCopyText(client.ip)
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy IP", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    if (interfaces.isNotEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Interfaces (${interfaces.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                interfaces.forEachIndexed { idx, iface ->
                    if (idx > 0) HorizontalDivider()
                    val statusText = if (iface.up) (iface.ip.ifBlank { "UP" }) else "DOWN"
                    InfoRow("${iface.name} (${iface.proto})", statusText)
                }
            }
        }
    }

    if (routes.isNotEmpty()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Routing Table (ip route)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                routes.forEach { r ->
                    Text(r, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
        }
    }

    var diagHost by remember { mutableStateOf("1.1.1.1") }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Diagnostics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = diagHost,
                onValueChange = { diagHost = it },
                label = { Text("Host or IP (e.g. 1.1.1.1, google.com)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onRunDiagnostic("ping", diagHost) }, enabled = !isBusy) { Text("Ping") }
                OutlinedButton(onClick = { onRunDiagnostic("nslookup", diagHost) }, enabled = !isBusy) { Text("NSLookup") }
                OutlinedButton(onClick = { onRunDiagnostic("traceroute", diagHost) }, enabled = !isBusy) { Text("Traceroute") }
            }
            if (diagOutput.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = diagOutput,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemTab(
    logs: List<String>,
    processes: List<String>,
    crontab: List<String>,
    packages: List<String>,
    logFilter: String,
    onLogFilterChange: (String) -> Unit,
    isBusy: Boolean,
    onRestartService: (String) -> Unit,
    onSearchPackages: (String) -> Unit,
    onRebootClick: () -> Unit,
    onDisconnect: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val context = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Router Services & Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("network", "firewall", "dnsmasq", "adblock", "pbr").forEach { svc ->
                    OutlinedButton(onClick = { onRestartService(svc) }, enabled = !isBusy) {
                        Text("Restart $svc")
                    }
                }
            }
            HorizontalDivider()
            Button(
                onClick = onRebootClick,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Reboot Router")
            }
            OutlinedButton(
                onClick = onDisconnect,
                enabled = !isBusy,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Sign Out / Change Router")
            }
            OutlinedButton(
                onClick = onOpenAbout,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("About App, Privacy & Support")
            }
            OutlinedButton(
                onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/sponsors/codeguyakash")))
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sponsor on GitHub")
            }
        }
    }

    val filteredLogs = remember(logs, logFilter) {
        val base = when (logFilter) {
            "Error" -> logs.filter { it.contains("err", true) || it.contains("fail", true) || it.contains("warn", true) }
            "WireGuard" -> logs.filter { it.contains("proton", true) || it.contains("wireguard", true) }
            "Adblock" -> logs.filter { it.contains("adblock", true) }
            "Dnsmasq" -> logs.filter { it.contains("dnsmasq", true) }
            else -> logs
        }
        base.takeLast(25)
    }

    var sysInspectorTab by remember { mutableStateOf("Logs") }
    var pkgQuery by remember { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("System Inspector", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Logs", "Processes", "Crontab", "Software").forEach { sec ->
                    FilterChip(
                        selected = sysInspectorTab == sec,
                        onClick = { sysInspectorTab = sec },
                        label = { Text(sec) }
                    )
                }
            }
            if (sysInspectorTab == "Logs") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Error", "WireGuard", "Adblock", "Dnsmasq").forEach { filter ->
                        FilterChip(
                            selected = logFilter == filter,
                            onClick = { onLogFilterChange(filter) },
                            label = { Text(filter) }
                        )
                    }
                }
            }
            if (sysInspectorTab == "Software") {
                OutlinedTextField(
                    value = pkgQuery,
                    onValueChange = { pkgQuery = it },
                    label = { Text("Filter packages (e.g. wireguard, adblock)") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { onSearchPackages(pkgQuery) }, enabled = !isBusy) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search packages")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            val linesToShow = when (sysInspectorTab) {
                "Processes" -> processes
                "Crontab" -> crontab.ifEmpty { listOf("No scheduled cron jobs.") }
                "Software" -> packages
                else -> filteredLogs
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (linesToShow.isEmpty()) {
                        Text("No entries.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        linesToShow.forEach { line ->
                            Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                    }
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
private fun RouterLoginCard(
    state: MainUiState,
    onIpChange: (String) -> Unit,
    onAutoDetectIp: () -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onRememberChange: (Boolean) -> Unit,
    onConnect: () -> Unit
) {
    var showRouterPassword by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                Text("OpenWrt Router Login", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            OutlinedTextField(
                value = state.routerIp,
                onValueChange = onIpChange,
                label = { Text("Router IP") },
                singleLine = true,
                trailingIcon = {
                    TextButton(onClick = onAutoDetectIp, enabled = !state.isDetectingIp && !state.isLoading) {
                        Text(if (state.isDetectingIp) "..." else "Auto")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(value = state.username, onValueChange = onUsernameChange, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = state.password,
                onValueChange = onPasswordChange,
                label = { Text("Router Password") },
                singleLine = true,
                visualTransformation = if (showRouterPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showRouterPassword = !showRouterPassword }) {
                        Icon(
                            imageVector = if (showRouterPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showRouterPassword) "Hide password" else "Show password"
                        )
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
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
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
private fun OpenWrtConnectionWarningCard(
    routerIp: String,
    isNetworkConnected: Boolean,
    isChecking: Boolean,
    onCheckAgain: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = "Warning",
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = if (!isNetworkConnected) "Wi-Fi Disconnected" else "OpenWrt Router Not Detected",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                text = if (!isNetworkConnected) {
                    "Please connect to your OpenWrt Wi-Fi network to manage your router."
                } else {
                    "Please connect to your OpenWrt router ($routerIp). This network does not respond as an OpenWrt router."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            OutlinedButton(
                onClick = onCheckAgain,
                enabled = !isChecking,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (isChecking) "Checking..." else "Check Connection Again")
            }
        }
    }
}

@Composable
private fun ErrorRetryCard(message: String, isLoading: Boolean, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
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
private fun ClientActivityDialog(
    client: ClientDevice,
    connections: List<ClientConnection>,
    isLoading: Boolean,
    isBusy: Boolean,
    onToggleBlock: (Boolean) -> Unit,
    onToggleVpn: (Boolean) -> Unit,
    onToggleAdblock: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${client.hostname} (${client.ip})") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToggleRow(
                    label = if (client.blocked) "Internet Blocked" else "Internet Allowed",
                    checked = !client.blocked,
                    enabled = !isBusy,
                    onCheckedChange = { allowed -> onToggleBlock(!allowed) }
                )
                ToggleRow(
                    label = if (client.vpnBypass) "VPN: Direct WAN" else "VPN: Proton Active",
                    checked = !client.vpnBypass,
                    enabled = !isBusy && !client.blocked,
                    onCheckedChange = onToggleVpn
                )
                ToggleRow(
                    label = if (client.adblockBypass) "Adblock: Bypassed" else "Adblock: Active",
                    checked = !client.adblockBypass,
                    enabled = !isBusy && !client.blocked,
                    onCheckedChange = onToggleAdblock
                )
                HorizontalDivider()
                Text(
                    "Active: ${client.conns} • ↓ ${formatBytes(client.rxBytes)}  ↑ ${formatBytes(client.txBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                when {
                    isLoading -> CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    connections.isEmpty() -> Text("No active connections.", style = MaterialTheme.typography.bodySmall)
                    else -> connections.forEach { conn ->
                        val port = if (conn.dport.isNotBlank()) ":${conn.dport}" else ""
                        Text(
                            text = "${conn.proto.uppercase()} ${conn.dst}$port  (↓${formatBytes(conn.rxBytes)} ↑${formatBytes(conn.txBytes)})",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onRefresh, enabled = !isLoading && !isBusy) { Text("Refresh") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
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
