package app.slipnet.presentation.settings

import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material3.CircularProgressIndicator
import android.provider.Settings
import app.slipnet.BuildConfig
import app.slipnet.presentation.common.components.AboutDialogContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Help
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.slipnet.data.local.datastore.DarkMode
import app.slipnet.data.local.datastore.DnsWorkerMode
import app.slipnet.data.local.datastore.DomainRoutingMode
import app.slipnet.data.local.datastore.SplitTunnelingMode
import app.slipnet.data.local.datastore.SshCipher
import app.slipnet.tunnel.GeoBypassCountry
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import java.net.Inet4Address
import java.net.NetworkInterface
import kotlin.math.roundToInt
import app.slipnet.R
import app.slipnet.util.findActivity
import app.slipnet.util.tr

/** Trames: name of an interface language choice, shown in that language's own words for clarity. */
private fun ipv6TunnelLabel(mode: String): String = when (mode) {
    "always" -> tr(R.string.trames_ipv6_always)
    "never" -> tr(R.string.trames_ipv6_never)
    else -> tr(R.string.trames_ipv6_auto)
}

private fun serverIpLabel(mode: String): String = when (mode) {
    "prefer_v6" -> tr(R.string.trames_server_ip_prefer_v6)
    "v4" -> tr(R.string.trames_server_ip_v4)
    "v6" -> tr(R.string.trames_server_ip_v6)
    else -> tr(R.string.trames_server_ip_auto)
}

private fun languageLabel(language: String): String = when (language) {
    app.slipnet.util.AppLanguage.RUSSIAN -> "Русский"
    app.slipnet.util.AppLanguage.ENGLISH -> "English"
    else -> tr(R.string.settings_language_system)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToScanner: (() -> Unit)? = null,
    onNavigateToAppSelector: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()

    var showDarkModeDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    // Trames: IPv6
    var showIpv6Dialog by remember { mutableStateOf(false) }
    var showServerIpDialog by remember { mutableStateOf(false) }
    val ipv6Tunnel by viewModel.ipv6Tunnel.collectAsState()
    val serverIp by viewModel.serverIp.collectAsState()
    var showSshCipherDialog by remember { mutableStateOf(false) }
    var showSplitModeDialog by remember { mutableStateOf(false) }
    var showDomainRoutingModeDialog by remember { mutableStateOf(false) }
    var showDomainManagementDialog by remember { mutableStateOf(false) }
    var showGeoBypassCountryDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showRemoteDnsDialog by remember { mutableStateOf(false) }
    var showGlobalResolverDialog by remember { mutableStateOf(false) }
    var showDnsPoolDialog by remember { mutableStateOf(false) }
    var showMtuDialog by remember { mutableStateOf(false) }
    var showBandwidthLimitDialog by remember { mutableStateOf(false) }
    var showDnsWorkerDialog by remember { mutableStateOf(false) }
    var showResetSettingsDialog by remember { mutableStateOf(false) }

    // Proxy settings - local state for text fields to avoid cursor jumps from async DataStore round-trip
    var proxyPort by remember { mutableStateOf(uiState.proxyListenPort.toString()) }
    var httpProxyPort by remember { mutableStateOf(uiState.httpProxyPort.toString()) }
    var proxyAuthUsername by remember { mutableStateOf(uiState.proxyAuthUsername) }
    var proxyAuthPassword by remember { mutableStateOf(uiState.proxyAuthPassword) }

    // Sync local state when DataStore values load (initial default → actual saved value)
    LaunchedEffect(uiState.proxyListenPort) {
        proxyPort = uiState.proxyListenPort.toString()
    }
    LaunchedEffect(uiState.httpProxyPort) {
        httpProxyPort = uiState.httpProxyPort.toString()
    }
    LaunchedEffect(uiState.proxyAuthUsername) {
        if (uiState.proxyAuthUsername != proxyAuthUsername) proxyAuthUsername = uiState.proxyAuthUsername
    }
    LaunchedEffect(uiState.proxyAuthPassword) {
        if (uiState.proxyAuthPassword != proxyAuthPassword) proxyAuthPassword = uiState.proxyAuthPassword
    }

    val addressOptions = getAddressOptions()

    // Battery optimization state
    val context = LocalContext.current
    var isBatteryOptimized by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager
                isBatteryOptimized = !pm.isIgnoringBatteryOptimizations(context.packageName)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val navBarPadding = WindowInsets.navigationBars.asPaddingValues()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr(R.string.settings_screen_settings)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr(R.string.settings_screen_back))
                    }
                },
                actions = {
                    IconButton(onClick = { showAboutDialog = true }) {
                        Icon(Icons.Default.Help, contentDescription = tr(R.string.settings_screen_about))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(scrollState)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 12.dp + navBarPadding.calculateBottomPadding()
                ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Donate Card
            // Trames: no donation card (that is SlipNet's, not ours)

            // Connection Settings
            SettingsSection(title = tr(R.string.settings_screen_connection)) {
                SwitchSettingItem(
                    icon = Icons.Default.PowerSettingsNew,
                    title = tr(R.string.settings_screen_auto_connect_on_boot),
                    description = tr(R.string.settings_screen_automatically_connect_when_device_starts),
                    checked = uiState.autoConnectOnBoot,
                    onCheckedChange = { viewModel.setAutoConnectOnBoot(it) }
                )

                SettingsDivider()

                SwitchSettingItem(
                    icon = Icons.Default.SettingsEthernet,
                    title = tr(R.string.settings_screen_proxy_only_mode),
                    description = tr(R.string.settings_screen_expose_socks5_proxy_without_creating_vpn),
                    checked = uiState.proxyOnlyMode,
                    onCheckedChange = { viewModel.setProxyOnlyMode(it) }
                )

                SettingsDivider()

                SwitchSettingItem(
                    icon = Icons.Default.Shield,
                    title = tr(R.string.settings_screen_kill_switch),
                    description = tr(R.string.settings_screen_block_all_traffic_if_vpn_connection),
                    checked = uiState.killSwitch,
                    onCheckedChange = { viewModel.setKillSwitch(it) }
                )

                SettingsDivider()

                SwitchSettingItem(
                    icon = Icons.Default.Sync,
                    title = tr(R.string.settings_screen_auto_reconnect),
                    description = tr(R.string.settings_screen_automatically_reconnect_if_vpn_drops_une),
                    checked = uiState.autoReconnect,
                    onCheckedChange = { viewModel.setAutoReconnect(it) }
                )

                SettingsDivider()

                // Trames: IPv6
                ClickableSettingItem(
                    icon = Icons.Default.Public,
                    title = tr(R.string.trames_ipv6_tunnel),
                    description = ipv6TunnelLabel(ipv6Tunnel),
                    onClick = { showIpv6Dialog = true }
                )

                SettingsDivider()

                ClickableSettingItem(
                    icon = Icons.Default.Dns,
                    title = tr(R.string.trames_server_ip),
                    description = serverIpLabel(serverIp),
                    onClick = { showServerIpDialog = true }
                )

                SettingsDivider()

                SwitchSettingItem(
                    icon = Icons.Default.Notifications,
                    title = tr(R.string.settings_screen_notification_traffic_counter),
                    description = tr(R.string.settings_screen_show_upload_download_speed_and_data),
                    checked = uiState.showNotificationTraffic,
                    onCheckedChange = { viewModel.setShowNotificationTraffic(it) }
                )

                SettingsDivider()

                StepperSettingItem(
                    icon = Icons.Default.Timer,
                    title = tr(R.string.settings_screen_sleep_timer),
                    description = tr(R.string.settings_screen_auto_disconnect_after_a_set_time),
                    value = uiState.sleepTimerMinutes,
                    step = 5,
                    range = 0..120,
                    valueFormatter = { if (it == 0) tr(R.string.settings_screen_off) else tr(R.string.settings_screen_min, it) },
                    onValueChange = { viewModel.setSleepTimerMinutes(it) }
                )

                SettingsDivider()

                ClickableSettingItem(
                    icon = Icons.Default.BatteryAlert,
                    title = tr(R.string.settings_screen_battery_optimization),
                    description = if (isBatteryOptimized) tr(R.string.settings_screen_not_exempted_vpn_may_disconnect_in)
                                  else tr(R.string.settings_screen_exempted_vpn_will_run_reliably_in),
                    onClick = {
                        if (isBatteryOptimized) {
                            try {
                                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                context.startActivity(intent)
                            }
                        } else {
                            // Already exempted — open system battery settings so user can change it
                            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                            context.startActivity(intent)
                        }
                    }
                )
            }

            // Tools Section
            if (onNavigateToScanner != null) {
                SettingsSection(title = tr(R.string.settings_screen_tools)) {
                    ClickableSettingItem(
                        icon = Icons.Default.Search,
                        title = tr(R.string.settings_screen_dns_resolver_scanner),
                        description = tr(R.string.settings_screen_find_working_dns_resolvers_for_your),
                        onClick = onNavigateToScanner
                    )
                }
            }

            // Proxy Settings
            SettingsSection(
                title = tr(R.string.settings_screen_proxy_settings),
                subtitle = tr(R.string.settings_screen_changes_apply_on_next_connection)
            ) {
                AddressSettingItem(
                    value = uiState.proxyListenAddress,
                    options = addressOptions,
                    onValueChange = {
                        viewModel.setProxyListenAddress(it)
                    }
                )

                SettingsDivider()

                val portsConflict = proxyPort.toIntOrNull() == httpProxyPort.toIntOrNull() && proxyPort.isNotBlank()

                TextFieldSettingItem(
                    icon = Icons.Default.Numbers,
                    title = tr(R.string.settings_screen_listen_port),
                    value = proxyPort,
                    placeholder = "10880",
                    supportingText = if (portsConflict) tr(R.string.settings_screen_must_differ_from_http_proxy_port) else tr(R.string.settings_screen_local_socks5_proxy_port),
                    isError = portsConflict,
                    keyboardType = KeyboardType.Number,
                    onValueChange = { text ->
                        proxyPort = text
                        text.toIntOrNull()?.let { viewModel.setProxyListenPort(it) }
                    }
                )

                SettingsDivider()

                SwitchSettingItem(
                    icon = Icons.Default.Lock,
                    title = tr(R.string.settings_screen_proxy_authentication),
                    description = if (uiState.proxyAuthEnabled) tr(R.string.settings_screen_username_password_required_to_use_the)
                        else tr(R.string.settings_screen_any_app_can_use_the_local),
                    checked = uiState.proxyAuthEnabled,
                    onCheckedChange = { viewModel.setProxyAuthEnabled(it) }
                )

                if (uiState.proxyAuthEnabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = proxyAuthUsername,
                            onValueChange = { text ->
                                proxyAuthUsername = text
                                viewModel.setProxyAuthUsername(text)
                            },
                            label = { Text(tr(R.string.settings_screen_username)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = proxyAuthPassword,
                            onValueChange = { text ->
                                proxyAuthPassword = text
                                viewModel.setProxyAuthPassword(text)
                            },
                            label = { Text(tr(R.string.settings_screen_password)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Text(
                        text = tr(R.string.settings_screen_keeping_authentication_enabled_is_recomm),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }

                SettingsDivider()

                SwitchSettingItem(
                    icon = Icons.Default.Lan,
                    title = tr(R.string.settings_screen_http_proxy),
                    description = tr(R.string.settings_screen_enable_http_proxy_for_devices_that),
                    checked = uiState.httpProxyEnabled,
                    onCheckedChange = { viewModel.setHttpProxyEnabled(it) }
                )

                if (uiState.httpProxyEnabled) {
                    SettingsDivider()

                    TextFieldSettingItem(
                        icon = Icons.Default.Numbers,
                        title = tr(R.string.settings_screen_http_proxy_port),
                        value = httpProxyPort,
                        placeholder = "8080",
                        supportingText = if (portsConflict) tr(R.string.settings_screen_must_differ_from_socks5_listen_port) else tr(R.string.settings_screen_local_http_proxy_port),
                        isError = portsConflict,
                        keyboardType = KeyboardType.Number,
                        onValueChange = { text ->
                            httpProxyPort = text
                            text.toIntOrNull()?.let { viewModel.setHttpProxyPort(it) }
                        }
                    )
                }

                if (uiState.proxyListenAddress == "0.0.0.0") {
                    HotspotInfoCard(
                        socksPort = uiState.proxyListenPort,
                        httpProxyEnabled = uiState.httpProxyEnabled,
                        httpProxyPort = uiState.httpProxyPort
                    )
                } else {
                    LocalProxyInfoCard(
                        listenAddress = uiState.proxyListenAddress,
                        socksPort = uiState.proxyListenPort,
                        httpProxyEnabled = uiState.httpProxyEnabled,
                        httpProxyPort = uiState.httpProxyPort
                    )
                }
            }

            // DNS Settings
            SettingsSection(
                title = "DNS",
                subtitle = tr(R.string.settings_screen_changes_apply_on_next_connection)
            ) {
                // The override only actually applies when the toggle is on AND
                // the IP list is non-empty (matches SlipNetVpnService's
                // `parsedGlobalResolvers().takeIf { it.isNotEmpty() }`). When
                // active, the pool scan is short-circuited in applyDnsPoolIfEnabled.
                val overrideActive = uiState.globalResolverEnabled &&
                    uiState.globalResolverList.isNotBlank()

                // Global resolver override
                SwitchSettingItem(
                    icon = Icons.Default.AltRoute,
                    title = tr(R.string.settings_screen_global_resolver_override),
                    description = if (uiState.globalResolverEnabled) {
                        uiState.globalResolverList.ifBlank { tr(R.string.settings_screen_no_ips_set_tap_edit_ips) }
                    } else {
                        tr(R.string.settings_screen_force_a_fixed_resolver_list_across)
                    },
                    checked = uiState.globalResolverEnabled,
                    onCheckedChange = { viewModel.setGlobalResolverEnabled(it) }
                )
                if (uiState.globalResolverEnabled) {
                    IndentedSettingItem(
                        icon = Icons.Default.Edit,
                        title = tr(R.string.settings_screen_edit_ips),
                        description = uiState.globalResolverList.ifBlank { tr(R.string.settings_screen_tap_to_set_resolver_ips) },
                        onClick = { showGlobalResolverDialog = true }
                    )
                }

                // DNS pool — muted when the override is actually active
                SwitchSettingItem(
                    icon = Icons.Default.AutoAwesome,
                    title = tr(R.string.settings_screen_dns_pool),
                    description = tr(R.string.settings_screen_auto_pick_the_fastest_resolvers_on),
                    checked = uiState.dnsPoolEnabled,
                    onCheckedChange = { viewModel.setDnsPoolEnabled(it) },
                    inactive = overrideActive
                )
                if (uiState.dnsPoolEnabled) {
                    IndentedSettingItem(
                        icon = Icons.Default.Edit,
                        title = tr(R.string.settings_screen_edit_pool),
                        description = tr(R.string.settings_screen_tap_to_manage_the_candidate_list),
                        onClick = { showDnsPoolDialog = true },
                        inactive = overrideActive
                    )
                    SwitchSettingItem(
                        icon = Icons.Default.VerifiedUser,
                        title = tr(R.string.settings_screen_http_ssh_verification),
                        description = if (uiState.dnsPoolFullVerification)
                            tr(R.string.settings_screen_verifies_real_traffic_through_tunnel_18s)
                        else
                            tr(R.string.settings_screen_handshake_only_faster_scan_10s_timeout),
                        checked = uiState.dnsPoolFullVerification,
                        onCheckedChange = { viewModel.setDnsPoolFullVerification(it) },
                        inactive = overrideActive
                    )
                }

                // Conflict notice — only when override is *actually* active
                if (overrideActive && uiState.dnsPoolEnabled) {
                    InfoNoticeRow(
                        text = tr(R.string.settings_screen_override_active_pool_is_ignored)
                    )
                }

                // Remote DNS server (always shown — system-level fallback)
                ClickableSettingItem(
                    icon = Icons.Default.Dns,
                    title = tr(R.string.settings_screen_remote_dns_server),
                    description = if (uiState.remoteDnsMode == "custom") {
                        val primary = uiState.customRemoteDns.ifBlank { "8.8.8.8" }
                        val fallback = uiState.customRemoteDnsFallback.ifBlank { "1.1.1.1" }
                        tr(R.string.settings_screen_custom, primary, fallback)
                    } else {
                        tr(R.string.settings_screen_default_8_8_8_8_1)
                    },
                    onClick = { showRemoteDnsDialog = true }
                )

                SettingsDivider()

                ClickableSettingItem(
                    icon = Icons.Default.Hub,
                    title = tr(R.string.settings_screen_dns_workers),
                    description = buildString {
                        append(tr(R.string.settings_screen_dnstt_slipstream_ssh_always_uses_5, uiState.dnsWorkerMode.displayName))
                        if (uiState.dnsWorkerMode.poolSize >= 3) append(tr(R.string.settings_screen_may_increase_data_usage))
                    },
                    onClick = { showDnsWorkerDialog = true }
                )
            }

            // Network Settings
            SettingsSection(
                title = tr(R.string.settings_screen_network),
                subtitle = tr(R.string.settings_screen_changes_apply_on_next_connection)
            ) {
                SwitchSettingItem(
                    icon = Icons.Default.Block,
                    title = tr(R.string.settings_screen_disable_quic),
                    description = tr(R.string.settings_screen_block_quic_protocol_to_force_tcp),
                    checked = uiState.disableQuic,
                    onCheckedChange = { viewModel.setDisableQuic(it) }
                )

                SettingsDivider()

                ClickableSettingItem(
                    icon = Icons.Default.SettingsEthernet,
                    title = "VPN MTU",
                    description = tr(R.string.settings_screen_vpn_packet_size_lower_values_improve, uiState.vpnMtu),
                    onClick = { showMtuDialog = true }
                )

                SettingsDivider()

                ClickableSettingItem(
                    icon = Icons.Default.Speed,
                    title = tr(R.string.settings_screen_bandwidth_limit),
                    description = run {
                        val ul = if (uiState.uploadLimitKbps > 0) "${uiState.uploadLimitKbps} KB/s" else tr(R.string.settings_screen_unlimited)
                        val dl = if (uiState.downloadLimitKbps > 0) "${uiState.downloadLimitKbps} KB/s" else tr(R.string.settings_screen_unlimited)
                        tr(R.string.settings_screen_upload_download, ul, dl)
                    },
                    onClick = { showBandwidthLimitDialog = true }
                )

                SettingsDivider()

                SwitchSettingItem(
                    icon = Icons.Default.Lan,
                    title = tr(R.string.settings_screen_append_http_proxy_to_vpn),
                    description = tr(R.string.settings_screen_route_app_traffic_through_http_proxy),
                    checked = uiState.appendHttpProxyToVpn,
                    onCheckedChange = { viewModel.setAppendHttpProxyToVpn(it) }
                )

                if (uiState.appendHttpProxyToVpn && !uiState.httpProxyEnabled) {
                    Text(
                        text = tr(R.string.settings_screen_to_also_share_the_http_proxy),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 8.dp)
                    )
                }
            }

            // Split Tunneling Settings
            SettingsSection(
                title = tr(R.string.settings_screen_split_tunneling),
                subtitle = tr(R.string.settings_screen_changes_apply_on_next_connection)
            ) {
                SwitchSettingItem(
                    icon = Icons.Default.CallSplit,
                    title = tr(R.string.settings_screen_enable_split_tunneling),
                    description = tr(R.string.settings_screen_choose_which_apps_use_the_vpn),
                    checked = uiState.splitTunnelingEnabled,
                    onCheckedChange = { viewModel.setSplitTunnelingEnabled(it) }
                )

                if (uiState.splitTunnelingEnabled) {
                    SettingsDivider()

                    ClickableSettingItem(
                        icon = Icons.Default.FilterList,
                        title = tr(R.string.settings_screen_mode),
                        description = when (uiState.splitTunnelingMode) {
                            SplitTunnelingMode.DISALLOW -> tr(R.string.settings_screen_selected_apps_bypass_vpn)
                            SplitTunnelingMode.ALLOW -> tr(R.string.settings_screen_only_selected_apps_use_vpn)
                        },
                        onClick = { showSplitModeDialog = true }
                    )

                    SettingsDivider()

                    ClickableSettingItem(
                        icon = Icons.Default.Apps,
                        title = tr(R.string.settings_screen_select_apps),
                        description = tr(R.string.settings_screen_apps_selected, uiState.splitTunnelingApps.size),
                        onClick = onNavigateToAppSelector
                    )
                }
            }

            // Domain Routing Settings
            SettingsSection(
                title = tr(R.string.settings_screen_domain_routing),
                subtitle = tr(R.string.settings_screen_changes_apply_on_next_connection)
            ) {
                SwitchSettingItem(
                    icon = Icons.Default.Language,
                    title = tr(R.string.settings_screen_enable_domain_routing),
                    description = tr(R.string.settings_screen_route_specific_domains_through_or_around),
                    checked = uiState.domainRoutingEnabled,
                    onCheckedChange = { viewModel.setDomainRoutingEnabled(it) }
                )

                if (uiState.domainRoutingEnabled) {
                    SettingsDivider()

                    ClickableSettingItem(
                        icon = Icons.Default.FilterList,
                        title = tr(R.string.settings_screen_routing_mode),
                        description = when (uiState.domainRoutingMode) {
                            DomainRoutingMode.BYPASS -> tr(R.string.settings_screen_listed_domains_bypass_vpn)
                            DomainRoutingMode.ONLY_VPN -> tr(R.string.settings_screen_only_listed_domains_use_vpn)
                        },
                        onClick = { showDomainRoutingModeDialog = true }
                    )

                    SettingsDivider()

                    ClickableSettingItem(
                        icon = Icons.Default.TravelExplore,
                        title = tr(R.string.settings_screen_manage_domains),
                        description = tr(R.string.settings_screen_domains_configured, uiState.domainRoutingDomains.size),
                        onClick = { showDomainManagementDialog = true }
                    )
                }
            }

            // Geo-Bypass Settings
            SettingsSection(
                title = tr(R.string.settings_screen_geo_bypass),
                subtitle = tr(R.string.settings_screen_changes_apply_on_next_connection)
            ) {
                SwitchSettingItem(
                    icon = Icons.Default.Public,
                    title = tr(R.string.settings_screen_enable_geo_bypass),
                    description = tr(R.string.settings_screen_route_domestic_traffic_directly_bypass_v),
                    checked = uiState.geoBypassEnabled,
                    onCheckedChange = { viewModel.setGeoBypassEnabled(it) }
                )

                if (uiState.geoBypassEnabled) {
                    SettingsDivider()

                    ClickableSettingItem(
                        icon = Icons.Default.Language,
                        title = tr(R.string.settings_screen_country),
                        description = uiState.geoBypassCountry.displayName,
                        onClick = { showGeoBypassCountryDialog = true }
                    )
                }
            }

            // SSH Tunnel Settings
            SettingsSection(
                title = tr(R.string.settings_screen_ssh_tunnel),
                subtitle = tr(R.string.settings_screen_changes_apply_on_next_connection)
            ) {
                ClickableSettingItem(
                    icon = Icons.Default.Lock,
                    title = tr(R.string.settings_screen_cipher),
                    description = when (uiState.sshCipher) {
                        SshCipher.AUTO -> tr(R.string.settings_screen_auto_fastest)
                        SshCipher.AES_128_GCM -> "AES-128-GCM"
                        SshCipher.CHACHA20 -> "ChaCha20-Poly1305"
                        SshCipher.AES_128_CTR -> tr(R.string.settings_screen_aes_128_ctr_legacy)
                    },
                    onClick = { showSshCipherDialog = true }
                )

                SettingsDivider()

                SwitchSettingItem(
                    icon = Icons.Default.Compress,
                    title = tr(R.string.settings_screen_compression),
                    description = tr(R.string.settings_screen_compress_data_through_ssh_helps_on),
                    checked = uiState.sshCompression,
                    onCheckedChange = { viewModel.setSshCompression(it) }
                )

                SettingsDivider()

                SliderSettingItem(
                    icon = Icons.Default.Hub,
                    title = tr(R.string.settings_screen_max_channels),
                    subtitle = when {
                        !uiState.sshMaxChannelsIsCustom -> tr(R.string.settings_screen_auto_adapts_per_tunnel_type)
                        uiState.sshMaxChannels > 12 -> tr(R.string.settings_screen_high_values_may_cause_instability_on)
                        else -> null
                    },
                    subtitleColor = if (uiState.sshMaxChannelsIsCustom && uiState.sshMaxChannels > 12) Color(0xFFFF9800) else null,
                    value = uiState.sshMaxChannels,
                    valueRange = 1f..64f,
                    steps = 63,
                    valueFormatter = { "${it.roundToInt()}" },
                    onValueChange = { viewModel.setSshMaxChannels(it.roundToInt()) },
                    onReset = if (uiState.sshMaxChannelsIsCustom) {{ viewModel.resetSshMaxChannelsToAuto() }} else null
                )

                SettingsDivider()

                SwitchSettingItem(
                    icon = Icons.Default.Shield,
                    title = tr(R.string.settings_screen_prevent_dns_fallback),
                    description = if (uiState.preventDnsFallback)
                        tr(R.string.settings_screen_dns_queries_fail_if_ssh_tunnel)
                    else
                        tr(R.string.settings_screen_falls_back_to_direct_dns_if),
                    checked = uiState.preventDnsFallback,
                    onCheckedChange = { viewModel.setPreventDnsFallback(it) }
                )
            }

            // Appearance Settings
            SettingsSection(title = tr(R.string.settings_screen_appearance)) {
                ClickableSettingItem(
                    icon = Icons.Default.DarkMode,
                    title = tr(R.string.settings_screen_dark_mode),
                    description = when (uiState.darkMode) {
                        DarkMode.LIGHT -> tr(R.string.settings_screen_light)
                        DarkMode.DARK -> tr(R.string.settings_screen_dark)
                        DarkMode.AMOLED -> tr(R.string.settings_screen_amoled_dark)
                        DarkMode.SYSTEM -> tr(R.string.settings_screen_follow_system)
                    },
                    onClick = { showDarkModeDialog = true }
                )
                // Trames: interface language
                ClickableSettingItem(
                    icon = Icons.Default.Language,
                    title = tr(R.string.settings_language),
                    description = languageLabel(app.slipnet.util.AppLanguage.get(context)),
                    onClick = { showLanguageDialog = true }
                )
            }

            // Debug Settings
            SettingsSection(title = tr(R.string.settings_screen_debug)) {
                SwitchSettingItem(
                    icon = Icons.Default.BugReport,
                    title = tr(R.string.settings_screen_debug_logging),
                    description = tr(R.string.settings_screen_enable_verbose_logging_for_troubleshooti),
                    checked = uiState.debugLogging,
                    onCheckedChange = { viewModel.setDebugLogging(it) }
                )
            }

            // Reset Settings
            SettingsSection(title = tr(R.string.settings_screen_reset)) {
                ClickableSettingItem(
                    icon = Icons.Default.RestartAlt,
                    title = tr(R.string.settings_screen_reset_all_settings),
                    description = tr(R.string.settings_screen_restore_all_settings_to_their_default),
                    onClick = { showResetSettingsDialog = true }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Device ID
            val deviceId = remember {
                app.slipnet.util.DeviceIdUtil.getScrambledDeviceId(context)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = tr(R.string.settings_screen_device_id, deviceId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = {
                        val clipboardManager = context.getSystemService(android.content.ClipboardManager::class.java)
                        clipboardManager?.setPrimaryClip(android.content.ClipData.newPlainText("Device ID", deviceId))
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = tr(R.string.settings_screen_copy_device_id),
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // App Info + Check for updates
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = tr(R.string.settings_screen_trames_v, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                when (uiState.updateCheckResult) {
                    UpdateCheckResult.CHECKING -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = tr(R.string.settings_screen_checking),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    UpdateCheckResult.UP_TO_DATE -> {
                        Text(
                            text = tr(R.string.settings_screen_you_re_up_to_date),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    else -> {
                        TextButton(onClick = { viewModel.checkForUpdate() }) {
                            Text(
                                text = tr(R.string.settings_screen_check_for_updates),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    // Dark Mode Dialog
    if (showMtuDialog) {
        val mtuPresets = listOf(
            1500 to tr(R.string.settings_screen_best_throughput_on_clean_networks),
            1400 to tr(R.string.settings_screen_recommended_for_most_mobile_networks),
            1350 to tr(R.string.settings_screen_conservative_for_double_nat_or_pppoe),
            1280 to tr(R.string.settings_screen_maximum_compatibility)
        )
        val isCustom = mtuPresets.none { it.first == uiState.vpnMtu }
        var customMtuText by remember { mutableStateOf(if (isCustom) uiState.vpnMtu.toString() else "") }
        var useCustom by remember { mutableStateOf(isCustom) }
        AlertDialog(
            onDismissRequest = { showMtuDialog = false },
            title = { Text("VPN MTU") },
            text = {
                Column {
                    mtuPresets.forEach { (mtu, desc) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    useCustom = false
                                    viewModel.setVpnMtu(mtu)
                                    showMtuDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = !useCustom && uiState.vpnMtu == mtu,
                                onClick = {
                                    useCustom = false
                                    viewModel.setVpnMtu(mtu)
                                    showMtuDialog = false
                                }
                            )
                            Column(modifier = Modifier.padding(start = 8.dp)) {
                                Text(text = "$mtu")
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { useCustom = true }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = useCustom,
                            onClick = { useCustom = true }
                        )
                        OutlinedTextField(
                            value = customMtuText,
                            onValueChange = { customMtuText = it.filter { c -> c.isDigit() }.take(5) },
                            enabled = useCustom,
                            label = { Text(tr(R.string.settings_screen_custom_2)) },
                            placeholder = { Text("512–1500") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (useCustom) {
                    TextButton(
                        onClick = {
                            val value = customMtuText.toIntOrNull()
                            if (value != null && value in 512..1500) {
                                viewModel.setVpnMtu(value)
                                showMtuDialog = false
                            }
                        }
                    ) {
                        Text(tr(R.string.settings_screen_apply))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showMtuDialog = false }) {
                    Text(tr(R.string.settings_screen_cancel))
                }
            }
        )
    }

    if (showBandwidthLimitDialog) {
        BandwidthLimitDialog(
            currentUploadKbps = uiState.uploadLimitKbps,
            currentDownloadKbps = uiState.downloadLimitKbps,
            onDismiss = { showBandwidthLimitDialog = false },
            onApply = { upKbps, downKbps ->
                viewModel.setUploadLimitKbps(upKbps)
                viewModel.setDownloadLimitKbps(downKbps)
                showBandwidthLimitDialog = false
            }
        )
    }

    if (showDnsWorkerDialog) {
        AlertDialog(
            onDismissRequest = { showDnsWorkerDialog = false },
            title = { Text(tr(R.string.settings_screen_dns_workers_2)) },
            text = {
                Column {
                    Text(
                        text = tr(R.string.settings_screen_controls_how_dns_is_resolved_through),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    DnsWorkerMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.setDnsWorkerMode(mode)
                                    showDnsWorkerDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.dnsWorkerMode == mode,
                                onClick = {
                                    viewModel.setDnsWorkerMode(mode)
                                    showDnsWorkerDialog = false
                                }
                            )
                            Text(
                                text = mode.displayName,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                    if (uiState.dnsWorkerMode.poolSize >= 3) {
                        Text(
                            text = tr(R.string.settings_screen_higher_worker_counts_increase_background),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDnsWorkerDialog = false }) {
                    Text(tr(R.string.settings_screen_cancel))
                }
            }
        )
    }

    if (showLanguageDialog) {
        val current = app.slipnet.util.AppLanguage.get(context)
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(tr(R.string.settings_language)) },
            text = {
                Column {
                    listOf(
                        app.slipnet.util.AppLanguage.SYSTEM,
                        app.slipnet.util.AppLanguage.RUSSIAN,
                        app.slipnet.util.AppLanguage.ENGLISH
                    ).forEach { lang ->
                        val choose = {
                            showLanguageDialog = false
                            if (lang != current) {
                                context.findActivity()?.let { app.slipnet.util.AppLanguage.set(it, lang) }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { choose() }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = current == lang, onClick = { choose() })
                            Text(text = languageLabel(lang), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(tr(R.string.settings_screen_cancel))
                }
            }
        )
    }

    // Trames: IPv6 dialogs
    if (showIpv6Dialog) {
        TramesChoiceDialog(
            title = tr(R.string.trames_ipv6_tunnel),
            note = tr(R.string.trames_ipv6_note),
            options = listOf("auto", "always", "never"),
            label = { ipv6TunnelLabel(it) },
            selected = ipv6Tunnel,
            onSelect = { viewModel.setIpv6Tunnel(it); showIpv6Dialog = false },
            onDismiss = { showIpv6Dialog = false }
        )
    }
    if (showServerIpDialog) {
        TramesChoiceDialog(
            title = tr(R.string.trames_server_ip),
            note = tr(R.string.trames_server_ip_note),
            options = listOf("auto", "prefer_v6", "v4", "v6"),
            label = { serverIpLabel(it) },
            selected = serverIp,
            onSelect = { viewModel.setServerIp(it); showServerIpDialog = false },
            onDismiss = { showServerIpDialog = false }
        )
    }

    if (showDarkModeDialog) {
        AlertDialog(
            onDismissRequest = { showDarkModeDialog = false },
            title = { Text(tr(R.string.settings_screen_dark_mode_2)) },
            text = {
                Column {
                    DarkMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.setDarkMode(mode)
                                    showDarkModeDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.darkMode == mode,
                                onClick = {
                                    viewModel.setDarkMode(mode)
                                    showDarkModeDialog = false
                                }
                            )
                            Text(
                                text = when (mode) {
                                    DarkMode.LIGHT -> tr(R.string.settings_screen_light)
                                    DarkMode.DARK -> tr(R.string.settings_screen_dark)
                                    DarkMode.AMOLED -> tr(R.string.settings_screen_amoled_dark)
                                    DarkMode.SYSTEM -> tr(R.string.settings_screen_follow_system)
                                },
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDarkModeDialog = false }) {
                    Text(tr(R.string.settings_screen_cancel))
                }
            }
        )
    }

    // Split Tunneling Mode Dialog
    if (showSplitModeDialog) {
        AlertDialog(
            onDismissRequest = { showSplitModeDialog = false },
            title = { Text(tr(R.string.settings_screen_split_tunneling_mode)) },
            text = {
                Column {
                    SplitTunnelingMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.setSplitTunnelingMode(mode)
                                    showSplitModeDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.splitTunnelingMode == mode,
                                onClick = {
                                    viewModel.setSplitTunnelingMode(mode)
                                    showSplitModeDialog = false
                                }
                            )
                            Column(modifier = Modifier.padding(start = 8.dp)) {
                                Text(
                                    text = when (mode) {
                                        SplitTunnelingMode.DISALLOW -> tr(R.string.settings_screen_bypass)
                                        SplitTunnelingMode.ALLOW -> tr(R.string.settings_screen_only)
                                    }
                                )
                                Text(
                                    text = when (mode) {
                                        SplitTunnelingMode.DISALLOW -> tr(R.string.settings_screen_selected_apps_bypass_vpn)
                                        SplitTunnelingMode.ALLOW -> tr(R.string.settings_screen_only_selected_apps_use_vpn)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSplitModeDialog = false }) {
                    Text(tr(R.string.settings_screen_cancel))
                }
            }
        )
    }

    // Domain Routing Mode Dialog
    if (showDomainRoutingModeDialog) {
        AlertDialog(
            onDismissRequest = { showDomainRoutingModeDialog = false },
            title = { Text(tr(R.string.settings_screen_domain_routing_mode)) },
            text = {
                Column {
                    DomainRoutingMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.setDomainRoutingMode(mode)
                                    showDomainRoutingModeDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.domainRoutingMode == mode,
                                onClick = {
                                    viewModel.setDomainRoutingMode(mode)
                                    showDomainRoutingModeDialog = false
                                }
                            )
                            Column(modifier = Modifier.padding(start = 8.dp)) {
                                Text(
                                    text = when (mode) {
                                        DomainRoutingMode.BYPASS -> tr(R.string.settings_screen_bypass_vpn)
                                        DomainRoutingMode.ONLY_VPN -> tr(R.string.settings_screen_only_vpn)
                                    }
                                )
                                Text(
                                    text = when (mode) {
                                        DomainRoutingMode.BYPASS -> tr(R.string.settings_screen_listed_domains_connect_directly)
                                        DomainRoutingMode.ONLY_VPN -> tr(R.string.settings_screen_only_listed_domains_use_the_vpn)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDomainRoutingModeDialog = false }) {
                    Text(tr(R.string.settings_screen_cancel))
                }
            }
        )
    }

    // Domain Management Dialog
    if (showDomainManagementDialog) {
        DomainManagementDialog(
            domains = uiState.domainRoutingDomains,
            onAddDomain = { viewModel.addDomainRoutingDomain(it) },
            onRemoveDomain = { viewModel.removeDomainRoutingDomain(it) },
            onDismiss = { showDomainManagementDialog = false }
        )
    }

    // Geo-Bypass Country Dialog
    if (showGeoBypassCountryDialog) {
        AlertDialog(
            onDismissRequest = { showGeoBypassCountryDialog = false },
            title = { Text(tr(R.string.settings_screen_select_country)) },
            text = {
                Column {
                    GeoBypassCountry.entries.forEach { country ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.setGeoBypassCountry(country)
                                    showGeoBypassCountryDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.geoBypassCountry == country,
                                onClick = {
                                    viewModel.setGeoBypassCountry(country)
                                    showGeoBypassCountryDialog = false
                                }
                            )
                            Text(
                                text = country.displayName,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showGeoBypassCountryDialog = false }) {
                    Text(tr(R.string.settings_screen_cancel))
                }
            }
        )
    }

    // Global Resolver Override Dialog
    if (showGlobalResolverDialog) {
        var resolverText by remember { mutableStateOf(uiState.globalResolverList) }
        val ipPattern = remember { Regex("""^\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}(:\d+)?$""") }
        val entries = resolverText.split(",", "\n").map { it.trim() }.filter { it.isNotBlank() }
        val resolverCount = entries.size
        val tooMany = resolverCount > 10
        val invalidEntries = entries.filter { !ipPattern.matches(it) }
        val hasInvalid = invalidEntries.isNotEmpty()
        AlertDialog(
            onDismissRequest = { showGlobalResolverDialog = false },
            title = { Text(tr(R.string.settings_screen_global_dns_resolvers)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(R.string.settings_screen_enter_dns_resolver_ips_one_per),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = resolverText,
                        onValueChange = { resolverText = it },
                        modifier = Modifier.fillMaxWidth().height(120.dp),
                        placeholder = { Text("e.g. 8.8.8.8, 1.1.1.1") },
                        singleLine = false,
                        maxLines = 8,
                        isError = tooMany || hasInvalid
                    )
                    if (tooMany) {
                        Text(
                            tr(R.string.settings_screen_maximum_10_resolvers_entered, resolverCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (hasInvalid) {
                        Text(
                            tr(R.string.settings_screen_invalid_ip, invalidEntries.first()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (resolverCount > 0) {
                        Text(
                            tr(R.string.settings_screen_resolver, resolverCount, if (resolverCount > 1) "s" else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        // Normalize: strip ports, clean up separators
                        val cleaned = entries.joinToString(", ") { it.split(":").first() }
                        viewModel.setGlobalResolverList(cleaned)
                        showGlobalResolverDialog = false
                    },
                    enabled = !tooMany && !hasInvalid && resolverCount > 0
                ) { Text(tr(R.string.settings_screen_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showGlobalResolverDialog = false }) { Text(tr(R.string.settings_screen_cancel)) }
            }
        )
    }

    // DNS Pool Dialog
    if (showDnsPoolDialog) {
        DnsPoolDialog(
            initialText = uiState.dnsPoolText,
            onSave = { text ->
                viewModel.setDnsPoolText(text)
                showDnsPoolDialog = false
            },
            onDismiss = { showDnsPoolDialog = false }
        )
    }

    // Remote DNS Dialog
    if (showRemoteDnsDialog) {
        RemoteDnsDialog(
            currentMode = uiState.remoteDnsMode,
            currentCustomDns = uiState.customRemoteDns,
            currentCustomDnsFallback = uiState.customRemoteDnsFallback,
            onSelectDefault = {
                viewModel.setRemoteDnsMode("default")
                showRemoteDnsDialog = false
            },
            onSelectCustom = { dns, fallback ->
                viewModel.setRemoteDnsMode("custom")
                viewModel.setCustomRemoteDns(dns)
                viewModel.setCustomRemoteDnsFallback(fallback)
                showRemoteDnsDialog = false
            },
            onDismiss = { showRemoteDnsDialog = false }
        )
    }

    // SSH Cipher Dialog
    if (showSshCipherDialog) {
        AlertDialog(
            onDismissRequest = { showSshCipherDialog = false },
            title = { Text(tr(R.string.settings_screen_ssh_cipher)) },
            text = {
                Column {
                    SshCipher.entries.forEach { cipher ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.setSshCipher(cipher)
                                    showSshCipherDialog = false
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = uiState.sshCipher == cipher,
                                onClick = {
                                    viewModel.setSshCipher(cipher)
                                    showSshCipherDialog = false
                                }
                            )
                            Text(
                                text = cipher.displayName,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSshCipherDialog = false }) {
                    Text(tr(R.string.settings_screen_cancel))
                }
            }
        )
    }

    // Reset Settings Confirmation Dialog
    if (showResetSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showResetSettingsDialog = false },
            title = { Text(tr(R.string.settings_screen_reset_all_settings_2)) },
            text = {
                Text(tr(R.string.settings_screen_this_will_restore_all_settings_to))
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetAllSettings()
                    showResetSettingsDialog = false
                }) {
                    Text(tr(R.string.settings_screen_reset_2), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetSettingsDialog = false }) {
                    Text(tr(R.string.settings_screen_cancel))
                }
            }
        )
    }

    // About Dialog
    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(tr(R.string.settings_screen_about_trames)) },
            text = { AboutDialogContent() },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text(tr(R.string.settings_screen_close))
                }
            }
        )
    }

    // Update available dialog
    if (uiState.updateCheckResult == UpdateCheckResult.UPDATE_AVAILABLE) {
        val update = viewModel.availableUpdate
        if (update != null) {
            val context = LocalContext.current
            AlertDialog(
                onDismissRequest = { viewModel.clearUpdateCheck() },
                title = { Text(tr(R.string.settings_screen_update_available)) },
                text = {
                    Text(tr(R.string.settings_screen_version_is_available_you_are_on, update.versionName, BuildConfig.VERSION_NAME))
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.clearUpdateCheck()
                        val intent = android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(update.downloadUrl)
                        )
                        context.startActivity(intent)
                    }) {
                        Text(tr(R.string.settings_screen_download))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.clearUpdateCheck() }) {
                        Text(tr(R.string.settings_screen_later))
                    }
                }
            )
        }
    }
}

@Composable
private fun DomainManagementDialog(
    domains: Set<String>,
    onAddDomain: (String) -> Unit,
    onRemoveDomain: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var newDomain by remember { mutableStateOf("") }
    val sortedDomains = remember(domains) { domains.sorted() }

    val addDomain = {
        val trimmed = newDomain.trim().lowercase()
        if (trimmed.isNotEmpty()) {
            onAddDomain(trimmed)
            newDomain = ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.settings_screen_manage_domains_2)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Add domain input
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newDomain,
                        onValueChange = { newDomain = it },
                        placeholder = { Text(tr(R.string.settings_screen_e_g_google_com)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions.Default,
                        keyboardActions = KeyboardActions(onDone = { addDomain() }),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { addDomain() }) {
                        Icon(Icons.Default.Add, contentDescription = tr(R.string.settings_screen_add_domain))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (sortedDomains.isEmpty()) {
                    Text(
                        text = tr(R.string.settings_screen_no_domains_configured),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                    ) {
                        items(sortedDomains) { domain ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = domain,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveDomain(domain) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = tr(R.string.settings_screen_remove, domain),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { addDomain(); onDismiss() }) {
                Text(tr(R.string.settings_screen_done))
            }
        }
    )
}

@Composable
private fun RemoteDnsDialog(
    currentMode: String,
    currentCustomDns: String,
    currentCustomDnsFallback: String,
    onSelectDefault: () -> Unit,
    onSelectCustom: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMode by remember { mutableStateOf(currentMode) }
    var customDns by remember { mutableStateOf(currentCustomDns) }
    var customDnsFallback by remember { mutableStateOf(currentCustomDnsFallback) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.settings_screen_remote_dns_server_2)) },
        text = {
            Column {
                Text(
                    text = tr(R.string.settings_screen_dns_servers_used_on_the_remote),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // Default option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { selectedMode = "default" }
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedMode == "default",
                        onClick = { selectedMode = "default" }
                    )
                    Column(modifier = Modifier.padding(start = 8.dp)) {
                        Text(tr(R.string.settings_screen_default_8_8_8_8_1))
                        Text(
                            text = tr(R.string.settings_screen_google_primary_cloudflare_fallback),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Custom option
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { selectedMode = "custom" }
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedMode == "custom",
                        onClick = { selectedMode = "custom" }
                    )
                    Text(
                        text = tr(R.string.settings_screen_custom_2),
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }

                if (selectedMode == "custom") {
                    OutlinedTextField(
                        value = customDns,
                        onValueChange = { customDns = it },
                        placeholder = { Text("e.g., 9.9.9.9") },
                        supportingText = { Text(tr(R.string.settings_screen_primary_dns_server)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 40.dp, top = 4.dp)
                    )

                    OutlinedTextField(
                        value = customDnsFallback,
                        onValueChange = { customDnsFallback = it },
                        placeholder = { Text("e.g., 8.8.8.8") },
                        supportingText = { Text(tr(R.string.settings_screen_fallback_dns_server)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 40.dp, top = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (selectedMode == "default") {
                        onSelectDefault()
                    } else {
                        onSelectCustom(customDns.trim(), customDnsFallback.trim())
                    }
                }
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr(R.string.settings_screen_cancel))
            }
        }
    )
}

@Composable
private fun SettingsSection(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            if (subtitle != null) {
                Text(
                    text = " · $subtitle",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(vertical = 12.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

@Composable
private fun SwitchSettingItem(
    icon: ImageVector,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    inactive: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (inactive) 0.5f else 1f)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun ClickableSettingItem(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun IndentedSettingItem(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
    inactive: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 40.dp)
            .alpha(if (inactive) 0.5f else 1f)
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(vertical = 6.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun InfoNoticeRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 40.dp, top = 4.dp, bottom = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

@Composable
private fun SliderSettingItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    value: Int,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueFormatter: (Float) -> String,
    onValueChange: (Float) -> Unit,
    onReset: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (onReset != null) {
                TextButton(onClick = onReset) {
                    Text(tr(R.string.settings_screen_auto), style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(
                text = valueFormatter(value.toFloat()),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Slider(
            value = value.toFloat(),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 40.dp, top = 4.dp)
        )
    }
}

@Composable
private fun StepperSettingItem(
    icon: ImageVector,
    title: String,
    description: String,
    value: Int,
    step: Int,
    range: IntRange,
    valueFormatter: (Int) -> String,
    onValueChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onValueChange((value - step).coerceIn(range)) },
                enabled = value > range.first,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Default.Remove,
                    contentDescription = tr(R.string.settings_screen_decrease),
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = valueFormatter(value),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 48.dp)
            )
            IconButton(
                onClick = { onValueChange((value + step).coerceIn(range)) },
                enabled = value < range.last,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = tr(R.string.settings_screen_increase),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
/**
 * Detect available network addresses for the listen address picker.
 * Returns list of (label, ip) pairs.
 */
private fun getAddressOptions(): List<Pair<String, String>> {
    return listOf(
        "Localhost" to "127.0.0.1",
        "All interfaces" to "0.0.0.0"
    )
}

/**
 * Detect the device's shareable IP address.
 * Priority: hotspot interface > Wi-Fi > any non-loopback IPv4 interface.
 * Returns a pair of (ip, isHotspot) or null if no suitable interface is found.
 */
private fun detectShareableIp(): Pair<String, Boolean>? {
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList() ?: return null
        val hotspotPrefixes = listOf("wlan1", "ap0", "swlan0", "softap", "wlan-ap", "rndis")

        // First try hotspot interfaces
        for (iface in interfaces) {
            if (!iface.isUp) continue
            if (hotspotPrefixes.any { iface.name.startsWith(it) }) {
                val ip = iface.inetAddresses.toList()
                    .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                    ?.hostAddress
                if (ip != null) return ip to true
            }
        }

        // Fall back to Wi-Fi (wlan0)
        for (iface in interfaces) {
            if (!iface.isUp) continue
            if (iface.name.startsWith("wlan0") || iface.name.startsWith("wlan")) {
                val ip = iface.inetAddresses.toList()
                    .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                    ?.hostAddress
                if (ip != null) return ip to false
            }
        }

        // Fall back to any non-loopback IPv4 interface (mobile data, USB, ethernet, etc.)
        for (iface in interfaces) {
            if (!iface.isUp || iface.isLoopback) continue
            val ip = iface.inetAddresses.toList()
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?.hostAddress
            if (ip != null) return ip to false
        }
    } catch (_: Exception) { }
    return null
}

@Composable
private fun HotspotInfoCard(
    socksPort: Int,
    httpProxyEnabled: Boolean = false,
    httpProxyPort: Int = 8080
) {
    val shareableIp = remember { detectShareableIp() }
    if (shareableIp == null) return

    val (ip, isHotspot) = shareableIp
    val socksAddress = "$ip:$socksPort"
    val httpAddress = "$ip:$httpProxyPort"
    val copyText = if (httpProxyEnabled) "SOCKS5: $socksAddress | HTTP: $httpAddress" else socksAddress
    val clipboardManager = LocalClipboardManager.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isHotspot)
                MaterialTheme.colorScheme.primaryContainer
            else
                MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Wifi,
                contentDescription = null,
                tint = if (isHotspot)
                    MaterialTheme.colorScheme.onPrimaryContainer
                else
                    MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = if (isHotspot) tr(R.string.settings_screen_hotspot_proxy_address) else tr(R.string.settings_screen_device_ip),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isHotspot)
                        MaterialTheme.colorScheme.onPrimaryContainer
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "SOCKS5: $socksAddress",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isHotspot)
                        MaterialTheme.colorScheme.onPrimaryContainer
                    else
                        MaterialTheme.colorScheme.onSurface
                )
                if (httpProxyEnabled) {
                    Text(
                        text = "HTTP: $httpAddress",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isHotspot)
                            MaterialTheme.colorScheme.onPrimaryContainer
                        else
                            MaterialTheme.colorScheme.onSurface
                    )
                }
                if (isHotspot) {
                    Text(
                        text = tr(R.string.settings_screen_use_as_proxy_on_connected_devices),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                } else {
                    Text(
                        text = tr(R.string.settings_screen_enable_hotspot_to_share_with_other),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = { clipboardManager.setText(AnnotatedString(copyText)) },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = tr(R.string.settings_screen_copy_address),
                    tint = if (isHotspot)
                        MaterialTheme.colorScheme.onPrimaryContainer
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun LocalProxyInfoCard(
    listenAddress: String,
    socksPort: Int,
    httpProxyEnabled: Boolean = false,
    httpProxyPort: Int = 8080
) {
    val socksAddress = "$listenAddress:$socksPort"
    val httpAddress = "$listenAddress:$httpProxyPort"
    val copyText = if (httpProxyEnabled) "SOCKS5: $socksAddress | HTTP: $httpAddress" else socksAddress
    val clipboardManager = LocalClipboardManager.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.SettingsEthernet,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = tr(R.string.settings_screen_proxy_address),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "SOCKS5: $socksAddress",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (httpProxyEnabled) {
                    Text(
                        text = "HTTP: $httpAddress",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(
                    text = tr(R.string.settings_screen_configure_this_in_your_app_s),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { clipboardManager.setText(AnnotatedString(copyText)) },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = tr(R.string.settings_screen_copy_address),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddressSettingItem(
    value: String,
    options: List<Pair<String, String>>,
    onValueChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    // Find the label for the current value, if it matches a known option
    val displayText = options.find { it.second == value }?.let { (label, ip) ->
        if (label == "All interfaces" || label == "Localhost") "$label ($ip)" else "$label: $ip"
    } ?: value

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Lan,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = tr(R.string.settings_screen_listen_address),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 16.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
            modifier = Modifier.padding(start = 40.dp)
        ) {
            OutlinedTextField(
                value = displayText,
                onValueChange = { },
                readOnly = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor()
            )

            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { (label, ip) ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "$label ($ip)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        onClick = {
                            onValueChange(ip)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun TextFieldSettingItem(
    icon: ImageVector,
    title: String,
    value: String,
    placeholder: String,
    supportingText: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    isError: Boolean = false,
    onValueChange: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 16.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder) },
            supportingText = { Text(supportingText) },
            isError = isError,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 40.dp)
        )
    }
}


@Composable
private fun BandwidthLimitDialog(
    currentUploadKbps: Int,
    currentDownloadKbps: Int,
    onDismiss: () -> Unit,
    onApply: (uploadKbps: Int, downloadKbps: Int) -> Unit
) {
    var uploadText by remember { mutableStateOf(if (currentUploadKbps > 0) currentUploadKbps.toString() else "") }
    var downloadText by remember { mutableStateOf(if (currentDownloadKbps > 0) currentDownloadKbps.toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.settings_screen_bandwidth_limit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = tr(R.string.settings_screen_set_speed_limits_in_kb_s),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = uploadText,
                    onValueChange = { uploadText = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text(tr(R.string.settings_screen_upload_kb_s)) },
                    placeholder = { Text(tr(R.string.settings_screen_unlimited)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = downloadText,
                    onValueChange = { downloadText = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text(tr(R.string.settings_screen_download_kb_s)) },
                    placeholder = { Text(tr(R.string.settings_screen_unlimited)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val up = uploadText.toIntOrNull() ?: 0
                    val down = downloadText.toIntOrNull() ?: 0
                    onApply(up.coerceAtLeast(0), down.coerceAtLeast(0))
                }
            ) {
                Text(tr(R.string.settings_screen_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(tr(R.string.settings_screen_cancel))
            }
        }
    )
}

@Composable
private fun DonateCard() {
    val clipboardManager = LocalClipboardManager.current
    val donationAddress = "0xd4140058389572D50dC8716e768e687C050Dd5C9"
    var showDonateDialog by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showDonateDialog = true },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    text = tr(R.string.settings_screen_support_slipnet),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = tr(R.string.settings_screen_help_keep_this_project_free_and),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Default.Favorite,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                modifier = Modifier.size(16.dp)
            )
        }
    }

    if (showDonateDialog) {
        AlertDialog(
            onDismissRequest = { showDonateDialog = false },
            title = { Text(tr(R.string.settings_screen_support_slipnet)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr(R.string.settings_screen_slipnet_is_free_source_available_and),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(
                        text = "USDT (BEP20 / ERC20 / Arbitrum)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = donationAddress,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(donationAddress))
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = tr(R.string.settings_screen_copy_address),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    val xmrAddress = "48wa9asF4AdZCq8KvPqBmqN3s98XFQ2MG7pL8MY6hAc6ZXBd8D61LArebdmAwCk5jBBbR2BuiHkSraEYFhx5AdDqLxDB4GU"
                    Text(
                        text = "Monero (XMR)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = xmrAddress,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(xmrAddress))
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.ContentCopy,
                                contentDescription = tr(R.string.settings_screen_copy_address),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = tr(R.string.settings_screen_even_a_small_amount_makes_a),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDonateDialog = false }) {
                    Text(tr(R.string.settings_screen_close))
                }
            }
        )
    }
}

@Composable
private fun DnsPoolDialog(
    initialText: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val max = app.slipnet.tunnel.DnsPoolScanner.MAX_POOL_SIZE
    var text by remember { mutableStateOf(initialText) }
    val parsedCount = remember(text) {
        app.slipnet.tunnel.DnsPoolScanner.parsePool(text).size
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            try {
                val content = context.contentResolver.openInputStream(it)
                    ?.bufferedReader()?.readText() ?: ""
                text = capPoolText(content, max)
            } catch (_: Exception) {}
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = tr(R.string.settings_screen_dns_resolver_pool),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                CountBadge(count = parsedCount, max = max)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tr(R.string.settings_screen_candidates_scanned_on_each_connect_top),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PoolActionButton(
                        icon = Icons.Default.UploadFile,
                        label = tr(R.string.settings_screen_import),
                        onClick = { importLauncher.launch(arrayOf("text/plain", "*/*")) },
                        modifier = Modifier.weight(1f)
                    )
                    PoolActionButton(
                        icon = Icons.Default.Shuffle,
                        label = tr(R.string.settings_screen_random),
                        onClick = {
                            val sampled = sampleRandomResolversFromBuiltIn(context, count = max)
                            if (sampled.isNotBlank()) text = sampled
                        },
                        modifier = Modifier.weight(1f)
                    )
                    PoolActionButton(
                        icon = Icons.Default.Delete,
                        label = tr(R.string.settings_screen_clear),
                        onClick = { text = "" },
                        modifier = Modifier.weight(1f),
                        enabled = text.isNotEmpty()
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = capPoolText(it, max) },
                    placeholder = { Text(tr(R.string.settings_screen_one_ip_or_host_port_per)) },
                    minLines = 8,
                    maxLines = 12,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) { Text(tr(R.string.settings_screen_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr(R.string.settings_screen_cancel)) }
        }
    )
}

@Composable
private fun CountBadge(count: Int, max: Int) {
    val nearLimit = count >= max
    val containerColor = if (nearLimit)
        MaterialTheme.colorScheme.errorContainer
    else
        MaterialTheme.colorScheme.secondaryContainer
    val textColor = if (nearLimit)
        MaterialTheme.colorScheme.onErrorContainer
    else
        MaterialTheme.colorScheme.onSecondaryContainer
    Text(
        text = "$count / $max",
        style = MaterialTheme.typography.labelMedium,
        color = textColor,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@Composable
private fun PoolActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        modifier = modifier
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

private fun capPoolText(text: String, max: Int): String {
    val lines = text.lines()
    var validCount = 0
    val out = mutableListOf<String>()
    for (line in lines) {
        val trimmed = line.trim()
        val isEntry = trimmed.isNotEmpty() && !trimmed.startsWith("#")
        if (isEntry) {
            if (validCount >= max) continue
            validCount++
        }
        out.add(line)
    }
    return out.joinToString("\n")
}

private val POOL_PINNED_DNS = listOf(
    "208.67.222.222", "208.67.220.220",
    "8.8.8.8", "8.8.4.4",
    "77.88.8.2", "77.88.8.88",
    "1.1.1.2", "1.0.0.2",
    "223.5.5.5", "223.6.6.6",
    "80.80.80.80", "80.80.81.81",
    "9.9.9.9", "149.112.112.112"
)

private fun sampleRandomResolversFromBuiltIn(
    context: android.content.Context,
    count: Int,
): String = try {
    // Collect tier 1 + tier 2 only (stop at the second "# SHUFFLE_BELOW" marker).
    // Tier 3 has 55k+ IPs that are not useful for random pool picks.
    val pool = ArrayList<String>(count * 2)
    var shuffleBelowCount = 0
    context.resources.openRawResource(app.slipnet.R.raw.resolvers)
        .bufferedReader().useLines { lines ->
            for (raw in lines) {
                val line = raw.trim()
                if (line == "# SHUFFLE_BELOW") {
                    shuffleBelowCount++
                    if (shuffleBelowCount >= 2) return@useLines  // stop after tier 2
                    continue
                }
                if (line.isEmpty() || line.startsWith("#")) continue
                pool.add(line)
            }
        }
    val sampled = pool.shuffled().take(count).toMutableList()
    val sampledSet = sampled.toHashSet()
    val missing = POOL_PINNED_DNS.filter { it !in sampledSet }
    // Prepend pinned IPs, trim tail to stay within cap
    val result = (missing + sampled).take(count)
    result.joinToString("\n")
} catch (_: Exception) {
    ""
}

/** Trames: a radio-list dialog with an explanatory note. */
@Composable
private fun TramesChoiceDialog(
    title: String,
    note: String,
    options: List<String>,
    label: (String) -> String,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(option) }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected == option, onClick = { onSelect(option) })
                        Text(text = label(option), modifier = Modifier.padding(start = 8.dp))
                    }
                }
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr(R.string.settings_screen_cancel)) }
        }
    )
}
