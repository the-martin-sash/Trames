package app.slipnet.presentation.main

import app.slipnet.BuildConfig
import app.slipnet.domain.model.TunnelType
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import app.slipnet.domain.model.ConnectionState
import app.slipnet.domain.model.PingResult
import app.slipnet.domain.model.ProfileChain
import app.slipnet.domain.model.ServerProfile
import app.slipnet.domain.model.TrafficStats
import app.slipnet.presentation.common.components.AboutDialogContent
import app.slipnet.presentation.common.components.ProfileListItem
import app.slipnet.presentation.common.components.QrCodeDialog
import app.slipnet.presentation.common.icons.TorIcon
import app.slipnet.presentation.common.icons.VlessIcon
import app.slipnet.presentation.home.DebugLogSheet
import app.slipnet.presentation.scanner.QrScannerActivity
import androidx.compose.material.icons.filled.Timer
import app.slipnet.presentation.theme.ConnectedGreen
import app.slipnet.presentation.theme.ConnectingOrange
import app.slipnet.presentation.theme.DisconnectedRed
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import app.slipnet.R
import app.slipnet.util.tr

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    onNavigateToAddProfile: (tunnelType: String) -> Unit,
    onNavigateToEditProfile: (Long) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToAddChain: () -> Unit = {},
    onNavigateToEditChain: (Long) -> Unit = {},
    viewModel: MainViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val activity = context.findActivity()

    // Handle deep link (slipnet:// URI from external QR scanner or link)
    val mainActivity = activity as? app.slipnet.presentation.MainActivity
    val deepLinkUri by mainActivity?.deepLinkUri?.collectAsState() ?: remember { mutableStateOf(null) }
    LaunchedEffect(deepLinkUri) {
        deepLinkUri?.let { uri ->
            viewModel.parseImportConfig(uri)
            mainActivity?.consumeDeepLink()
        }
    }

    // VPN permission flow
    var pendingConnect by remember { mutableStateOf(false) }
    var pendingProfile by remember { mutableStateOf<ServerProfile?>(null) }
    var pendingAuto by remember { mutableStateOf(false) }
    var pendingChain by remember { mutableStateOf<ProfileChain?>(null) }

    // Battery optimization prompt (shown once on first connect)
    var showBatteryOptDialog by remember { mutableStateOf(false) }
    var pendingConnectAfterBatteryPrompt by remember { mutableStateOf(false) }
    var pendingProfileAfterBatteryPrompt by remember { mutableStateOf<ServerProfile?>(null) }
    var pendingChainAfterBatteryPrompt by remember { mutableStateOf<ProfileChain?>(null) }

    // Dialog/sheet state
    var showShareDialog by remember { mutableStateOf(false) }
    var showLogSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    // Trames: WARP registration dialog
    var showWarpDialog by remember { mutableStateOf(false) }
    var warpLicense by remember { mutableStateOf("") }
    var warpObfuscation by remember { mutableStateOf(app.slipnet.trames.core.Obfuscation()) }
    var warpMasque by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    // Trames: what the import dialog was opened for: "link", "sub", "awg" or "" (anything)
    var importKind by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }
    var addPage by remember { mutableStateOf("main") }
    var showXDriveDialog by remember { mutableStateOf(false) }
    var showExportAllEncryptedDialog by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
    var showDeleteAllDialog by remember { mutableStateOf(false) }
    var showDeleteDuplicatesDialog by remember { mutableStateOf(false) }
    var profileToDelete by remember { mutableStateOf<ServerProfile?>(null) }
    // Export lock dialog state
    var exportLockProfile by remember { mutableStateOf<ServerProfile?>(null) }
    var exportLockEnabled by remember { mutableStateOf(false) }
    var exportLockPassword by remember { mutableStateOf("") }
    var exportLockMode by remember { mutableStateOf("export") } // "export" or "qr"
    var exportLockExpiry by remember { mutableStateOf(false) }
    var exportLockExpiryDays by remember { mutableStateOf("30") }
    var exportLockAllowSharing by remember { mutableStateOf(false) }
    var exportLockDeviceId by remember { mutableStateOf("") }
    var exportLockPasswordVisible by remember { mutableStateOf(false) }
    var exportHideResolvers by remember { mutableStateOf(false) }

    // Tab state (hoisted so FAB and content can both access it)
    val hasChains = uiState.chains.isNotEmpty()
    var selectedTab by remember { mutableIntStateOf(0) }
    if (!hasChains && selectedTab == 1) selectedTab = 0
    var showLiteInfoDialog by remember { mutableStateOf(false) }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingConnect) {
            val chain = pendingChain
            val profile = pendingProfile
            if (pendingAuto) {
                viewModel.startAuto()
            } else if (chain != null) {
                viewModel.connectChain(chain)
            } else if (profile != null) {
                viewModel.connect(profile)
            } else {
                viewModel.connect()
            }
        }
        pendingConnect = false
        pendingAuto = false
        pendingProfile = null
        pendingChain = null
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.openInputStream(it)?.use { inputStream ->
                    val json = inputStream.bufferedReader().readText()
                    viewModel.parseImportConfig(json)
                }
            } catch (e: Exception) {
                scope.launch { snackbarHostState.showSnackbar(tr(R.string.trames_file_unreadable, e.message ?: "")) }
            }
        }
    }

    val qrScanLauncher = rememberLauncherForActivityResult(
        contract = ScanContract()
    ) { result ->
        val contents = result.contents
        if (contents != null) {
            // Trames: links, subscriptions, configs, vpn:// keys — the importer decides
            if (contents.isNotBlank()) {
                viewModel.parseImportConfig(contents)
            } else {
                scope.launch {
                    snackbarHostState.showSnackbar(tr(R.string.main_screen_invalid_qr_code_not_a_trames))
                }
            }
        }
    }

    // Handle export — show dialog with Copy and Share options
    uiState.exportedJson?.let { json ->
        AlertDialog(
            onDismissRequest = { viewModel.clearExportedJson() },
            title = { Text(tr(R.string.main_screen_export)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr(R.string.main_screen_config_is_ready_to_share), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        value = json,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth().height(100.dp),
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val sendIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        putExtra(Intent.EXTRA_TEXT, json)
                        type = "text/plain"
                    }
                    context.startActivity(Intent.createChooser(sendIntent, tr(R.string.main_screen_export_profile)))
                    viewModel.clearExportedJson()
                }) { Text(tr(R.string.main_screen_share)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(json))
                        viewModel.clearExportedJson()
                        scope.launch { snackbarHostState.showSnackbar(tr(R.string.main_screen_copied_to_clipboard)) }
                    }) { Text(tr(R.string.main_screen_copy)) }
                    TextButton(onClick = { viewModel.clearExportedJson() }) { Text(tr(R.string.main_screen_cancel)) }
                }
            }
        )
    }

    LaunchedEffect(uiState.error) {
        uiState.error?.let { error ->
            snackbarHostState.showSnackbar(error)
            viewModel.clearError()
        }
    }

    val navBarPadding = WindowInsets.navigationBars.asPaddingValues()

    val showTorProgressFab = uiState.connectionState is ConnectionState.Connecting &&
            uiState.snowflakeBootstrapProgress in 0..99

    val sleepTimerActive = uiState.connectionState is ConnectionState.Connected &&
            uiState.sleepTimerRemainingSeconds > 0

    val dnsWarningActive = uiState.connectionState is ConnectionState.Connected &&
            uiState.dnsWarning != null

    val fabExtraPadding by animateDpAsState(
        targetValue = when {
            uiState.connectionState is ConnectionState.Connected && sleepTimerActive && dnsWarningActive -> 72.dp
            uiState.connectionState is ConnectionState.Connected && sleepTimerActive -> 52.dp
            uiState.connectionState is ConnectionState.Connected && dnsWarningActive -> 48.dp
            uiState.connectionState is ConnectionState.Connected -> 28.dp
            showTorProgressFab -> 30.dp
            else -> 0.dp
        },
        animationSpec = tween(300),
        label = "fabPadding"
    )

    // Helper: proceed with VPN permission check and connect
    fun proceedWithConnect(profile: ServerProfile? = null) {
        if (activity != null) {
            // In proxy-only mode, skip VPN permission check — no TUN interface is created,
            // so VpnService.prepare() is unnecessary and would fail when another app
            // holds "Always-on VPN".
            if (uiState.proxyOnlyMode) {
                if (profile != null) viewModel.connect(profile) else viewModel.connect()
                return
            }
            val vpnIntent = VpnService.prepare(activity)
            if (vpnIntent != null) {
                pendingConnect = true
                pendingProfile = profile
                pendingChain = null
                vpnPermissionLauncher.launch(vpnIntent)
            } else {
                if (profile != null) viewModel.connect(profile) else viewModel.connect()
            }
        }
    }

    // Helper: proceed with VPN permission check and connect a chain
    fun proceedWithChainConnect(chain: ProfileChain) {
        if (activity != null) {
            if (uiState.proxyOnlyMode) {
                viewModel.connectChain(chain)
                return
            }
            val vpnIntent = VpnService.prepare(activity)
            if (vpnIntent != null) {
                pendingConnect = true
                pendingChain = chain
                pendingProfile = null
                vpnPermissionLauncher.launch(vpnIntent)
            } else {
                viewModel.connectChain(chain)
            }
        }
    }

    // Helper to request VPN permission and connect
    fun requestConnectOrToggle() {
        // Trames: in auto mode (Profiles tab) the button starts / stops automatic choice
        if (uiState.autoMode && !(selectedTab == 1 && hasChains)) {
            val state = uiState.connectionState
            when {
                uiState.auto.running ||
                    state is ConnectionState.Connected ||
                    state is ConnectionState.Connecting ||
                    state is ConnectionState.Error -> viewModel.disconnect()
                state is ConnectionState.Disconnecting -> {}
                activity != null -> {
                    val vpnIntent = if (uiState.proxyOnlyMode) null else VpnService.prepare(activity)
                    if (vpnIntent != null) {
                        pendingConnect = true
                        pendingAuto = true
                        pendingProfile = null
                        pendingChain = null
                        vpnPermissionLauncher.launch(vpnIntent)
                    } else {
                        viewModel.startAuto()
                    }
                }
            }
            return
        }
        when (uiState.connectionState) {
            is ConnectionState.Connected,
            is ConnectionState.Connecting,
            is ConnectionState.Error -> viewModel.disconnect()
            else -> {
                if (activity != null) {
                    // Check battery optimization on first connect
                    val prefs = context.getSharedPreferences("vpn_service_state", Context.MODE_PRIVATE)
                    val prompted = prefs.getBoolean("battery_opt_prompted", false)
                    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                    if (!prompted && !pm.isIgnoringBatteryOptimizations(context.packageName)) {
                        pendingConnectAfterBatteryPrompt = true
                        pendingProfileAfterBatteryPrompt = null
                        // If on Chains tab, remember the active chain for after the battery dialog
                        pendingChainAfterBatteryPrompt = if (selectedTab == 1 && hasChains) uiState.activeChain else null
                        showBatteryOptDialog = true
                        return
                    }

                    // If on Chains tab, connect the active chain; otherwise connect active profile
                    if (selectedTab == 1 && hasChains) {
                        val chain = uiState.activeChain
                        if (chain != null) {
                            proceedWithChainConnect(chain)
                        }
                    } else {
                        proceedWithConnect()
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tr(R.string.main_screen_trames),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (BuildConfig.FLAVOR == "lite") {
                            Text(
                                text = "Lite",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (BuildConfig.FLAVOR == "lite") {
                            IconButton(onClick = { showLiteInfoDialog = true }) {
                                Icon(
                                    Icons.Default.Info,
                                    contentDescription = "Lite version info",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (uiState.debugLogging) {
                        IconButton(onClick = { showLogSheet = true }) {
                            Icon(Icons.Default.BugReport, contentDescription = tr(R.string.main_screen_debug_logs))
                        }
                    }
                    IconButton(onClick = { showShareDialog = true }) {
                        Icon(Icons.Default.Share, contentDescription = tr(R.string.main_screen_share_app))
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Default.Settings, contentDescription = tr(R.string.main_screen_settings))
                    }
                    // Overflow menu (three-dot, rightmost)
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = tr(R.string.main_screen_more))
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(if (uiState.isPingRunning) tr(R.string.main_screen_stop_real_ping) else tr(R.string.main_screen_real_ping))
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.pingAllProfiles()
                                },
                                enabled = uiState.profiles.isNotEmpty()
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (uiState.isPingRunning) tr(R.string.main_screen_stop_simple_ping) else tr(R.string.main_screen_simple_ping))
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.pingAllProfilesSimple()
                                },
                                enabled = uiState.profiles.isNotEmpty()
                            )
                            if (uiState.pingResults.isNotEmpty() && !uiState.isPingRunning) {
                                DropdownMenuItem(
                                    text = { Text(tr(R.string.main_screen_clear_ping_results)) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.clearPingResults()
                                    }
                                )
                            }
                            // Only show "Sort by Ping" when at least one profile has a
                            // successful measurement — otherwise there's nothing to sort by.
                            if (uiState.pingResults.values.any { it is PingResult.Success }) {
                                DropdownMenuItem(
                                    text = { Text(tr(R.string.main_screen_sort_by_ping)) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.sortProfilesByPing()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(tr(R.string.main_screen_export_all_profiles)) },
                                onClick = {
                                    showOverflowMenu = false
                                    viewModel.exportAllProfiles()
                                },
                                enabled = uiState.profiles.isNotEmpty()
                            )
                            DropdownMenuItem(
                                text = { Text(tr(R.string.main_screen_export_all_encrypted)) },
                                onClick = {
                                    showOverflowMenu = false
                                    showExportAllEncryptedDialog = true
                                },
                                enabled = uiState.profiles.any { !it.isLocked }
                            )
                            DropdownMenuItem(
                                text = { Text(tr(R.string.main_screen_import_profiles)) },
                                onClick = {
                                    showOverflowMenu = false
                                    showImportDialog = true
                                }
                            )
                            // Trames: what the connection looks like from outside
                            if (uiState.connectionState is ConnectionState.Connected) {
                                DropdownMenuItem(
                                    text = { Text(tr(R.string.trames_info_title)) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.showConnectionInfo()
                                    }
                                )
                            }
                            // Trames: free Cloudflare WARP account as an AmneziaWG profile
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (uiState.warpBusy) tr(R.string.trames_warp_getting)
                                        else tr(R.string.trames_get_warp)
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showWarpDialog = true
                                },
                                enabled = !uiState.warpBusy
                            )
                            // Trames: re-download 3x-ui / Marzban subscriptions
                            if (uiState.profiles.any { it.subscriptionUrl.isNotBlank() }) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (uiState.subscriptionBusy) tr(R.string.trames_updating_subscriptions)
                                            else tr(R.string.trames_update_subscriptions)
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.updateSubscriptions()
                                    },
                                    enabled = !uiState.subscriptionBusy
                                )
                                // Trames: a way to the own server when its address is blocked
                                DropdownMenuItem(
                                    text = { Text(tr(R.string.trames_warp_chain)) },
                                    onClick = {
                                        showOverflowMenu = false
                                        viewModel.createWarpChain()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(tr(R.string.main_screen_delete_duplicate_profiles)) },
                                onClick = {
                                    showOverflowMenu = false
                                    showDeleteDuplicatesDialog = true
                                },
                                enabled = uiState.profiles.size > 1
                            )
                            DropdownMenuItem(
                                text = { Text(tr(R.string.main_screen_delete_all_profiles)) },
                                onClick = {
                                    showOverflowMenu = false
                                    showDeleteAllDialog = true
                                },
                                enabled = uiState.profiles.isNotEmpty()
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                )
            )
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End
            ) {
                FloatingActionButton(
                    onClick = { addPage = "main"; showAddMenu = !showAddMenu },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = tr(R.string.main_screen_add_profile))
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Connect / Disconnect FAB
                ConnectFab(
                    connectionState = uiState.connectionState,
                    hasProfile = uiState.activeProfile != null || uiState.activeChain != null || uiState.profiles.isNotEmpty(),
                    snowflakeBootstrapProgress = uiState.snowflakeBootstrapProgress,
                    onToggleConnection = { requestConnectOrToggle() },
                    modifier = Modifier.padding(
                        bottom = 24.dp + navBarPadding.calculateBottomPadding() + fabExtraPadding,
                        end = 8.dp
                    )
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { paddingValues ->
        // Auto-switch to chains tab when a chain is connected
        LaunchedEffect(uiState.connectedChainId) {
            if (uiState.connectedChainId != null && hasChains) selectedTab = 1
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // ── Tab Row (only when chains exist) ────────────────────
                if (hasChains) {
                    SingleChoiceSegmentedButtonRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        SegmentedButton(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) { Text(tr(R.string.main_screen_profiles)) }
                        SegmentedButton(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) { Text(tr(R.string.main_screen_chains)) }
                    }
                }

                // ── Tab Content ─────────────────────────────────────────
                when {
                    selectedTab == 1 && hasChains -> {
                        // ── Chains Tab ──────────────────────────────────
                        val chainListState = rememberLazyListState()
                        val reorderableChainState = rememberReorderableLazyListState(chainListState) { from, to ->
                            viewModel.moveChain(from.index, to.index)
                        }

                        LazyColumn(
                            state = chainListState,
                            contentPadding = PaddingValues(
                                start = 16.dp, end = 16.dp,
                                top = 8.dp,
                                bottom = 200.dp + navBarPadding.calculateBottomPadding()
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = uiState.chains,
                                key = { "chain_${it.id}" }
                            ) { chain ->
                                ReorderableItem(reorderableChainState, key = "chain_${chain.id}") { isDragging ->
                                    val elevation = if (isDragging) 8.dp else 0.dp

                                    ChainListItem(
                                        chain = chain,
                                        profiles = uiState.profiles,
                                        isSelected = uiState.activeChain?.id == chain.id,
                                        isConnected = uiState.connectedChainId == chain.id,
                                        onClick = { viewModel.setActiveChain(chain) },
                                        onEditClick = { onNavigateToEditChain(chain.id) },
                                        onDeleteClick = {
                                            val isConnected = uiState.connectedChainId == chain.id
                                            if (isConnected) {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        tr(R.string.main_screen_disconnect_vpn_before_deleting_this_chai)
                                                    )
                                                }
                                            } else {
                                                viewModel.deleteChain(chain)
                                            }
                                        },
                                        modifier = Modifier
                                            .longPressDraggableHandle()
                                            .shadow(elevation, RoundedCornerShape(12.dp))
                                            .zIndex(if (isDragging) 1f else 0f)
                                    )
                                }
                            }
                        }
                    }
                    uiState.isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.CircularProgressIndicator()
                        }
                    }
                    uiState.profiles.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Text(
                                    text = tr(R.string.main_screen_no_profiles_yet),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = tr(R.string.main_screen_tap_to_add_your_first_profile),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    else -> {
                        // ── Profiles Tab ────────────────────────────────
                        val lazyListState = rememberLazyListState()
                        val reorderableLazyListState = rememberReorderableLazyListState(lazyListState) { from, to ->
                            viewModel.moveProfile(from.index, to.index)
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            // Pinned indicator: always visible (above the scrollable list) so
                            // users see the active Global DNS context even after scrolling.
                            if (uiState.pingingViaGlobalDns.isNotEmpty()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                        .background(
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Dns,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = tr(R.string.main_screen_pinging_via_global_dns) +
                                            uiState.pingingViaGlobalDns.joinToString { "${it.host}:${it.port}" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }

                            AutoModeBar(uiState = uiState, onToggle = { viewModel.setAutoMode(it) })

                            LazyColumn(
                                state = lazyListState,
                                contentPadding = PaddingValues(
                                    start = 16.dp, end = 16.dp,
                                    top = 8.dp,
                                    bottom = 200.dp + navBarPadding.calculateBottomPadding()
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                items = uiState.profiles,
                                key = { it.id }
                            ) { profile ->
                                val isConnected = uiState.connectedProfileId == profile.id

                                ReorderableItem(reorderableLazyListState, key = profile.id) { isDragging ->
                                    val elevation = if (isDragging) 8.dp else 0.dp

                                    ProfileListItem(
                                        profile = profile,
                                        isSelected = profile.isActive,
                                        isConnected = isConnected,
                                        pingResult = uiState.pingResults[profile.id],
                                        onClick = { viewModel.setActiveProfile(profile) },
                                        onEditClick = { onNavigateToEditProfile(profile.id) },
                                        onDeleteClick = {
                                            if (isConnected) {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        tr(R.string.main_screen_disconnect_vpn_before_deleting_this_prof)
                                                    )
                                                }
                                            } else {
                                                profileToDelete = profile
                                            }
                                        },
                                        onExportClick = {
                                            exportLockProfile = profile
                                            exportLockEnabled = false
                                            exportLockPassword = ""
                                            exportLockMode = "export"
                                        },
                                        onShareQrClick = {
                                            exportLockProfile = profile
                                            exportLockEnabled = false
                                            exportLockPassword = ""
                                            exportLockMode = "qr"
                                        },
                                        onPinClick = { viewModel.togglePinProfile(profile) },
                                        onPingClick = { viewModel.pingSingleProfile(profile) },
                                        isPingRunning = uiState.isPingRunning,
                                        autoIncluded = autoIncludedFor(profile, uiState),
                                        onAutoToggle = { viewModel.toggleAutoExcluded(profile) },
                                        modifier = Modifier
                                            .longPressDraggableHandle()
                                            .shadow(elevation, RoundedCornerShape(12.dp))
                                            .zIndex(if (isDragging) 1f else 0f)
                                    )
                                }
                            }
                            }
                        }
                    }
                }
            }

            // ── Connection Status Strip (bottom, behind FAB) ────────
            ConnectionStatusStrip(
                connectionState = uiState.connectionState,
                activeProfile = uiState.activeProfile,
                // Trames: the same choice the power button makes on this tab
                activeChain = if (selectedTab == 1 && hasChains) uiState.activeChain else null,
                targetName = uiState.targetName,
                isProxyOnly = uiState.proxyOnlyMode,
                snowflakeBootstrapProgress = uiState.snowflakeBootstrapProgress,
                uploadSpeed = uiState.uploadSpeed,
                downloadSpeed = uiState.downloadSpeed,
                totalUpload = uiState.trafficStats.bytesSent,
                totalDownload = uiState.trafficStats.bytesReceived,
                sleepTimerRemainingSeconds = uiState.sleepTimerRemainingSeconds,
                onCancelSleepTimer = { viewModel.userCancelSleepTimer() },
                dnsWarning = uiState.dnsWarning,
                dnsPoolScan = uiState.dnsPoolScan,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = navBarPadding.calculateBottomPadding())
            )

            // Bottom sheet for adding profiles
            if (showAddMenu) {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                ModalBottomSheet(
                    onDismissRequest = { showAddMenu = false },
                    sheetState = sheetState,
                    dragHandle = null
                ) {
                    val openImport: (String) -> Unit = { kind ->
                        showAddMenu = false
                        importKind = kind
                        importError = null
                        importText = ""
                        showImportDialog = true
                    }
                    val toProfile: (String) -> Unit = { type ->
                        showAddMenu = false
                        onNavigateToAddProfile(type)
                    }
                    // Trames: the menu outgrew the screen (XDRIVE, WARP), and a sheet
                    // does not scroll by itself - the lower entries were unreachable.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                    ) {
                        when (addPage) {
                            "dns", "other" -> {
                                AddMenuOption(
                                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                                    title = tr(if (addPage == "dns") R.string.trames_add_dns else R.string.trames_add_other),
                                    description = "",
                                    onClick = { addPage = "main" }
                                )
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    maxItemsInEachRow = 3
                                ) {
                                    val tileMod = Modifier.weight(1f)
                                    if (addPage == "dns") {
                                        AddMenuGridItem(modifier = tileMod, icon = Icons.Default.Dns, title = "DNSTT", onClick = { toProfile("dnstt") })
                                        AddMenuGridItem(modifier = tileMod, icon = Icons.Default.VisibilityOff, title = "NoizDNS", onClick = { toProfile(TunnelType.NOIZDNS.value) })
                                        AddMenuGridItem(modifier = tileMod, icon = Icons.Default.Air, title = "VayDNS", onClick = { toProfile(TunnelType.VAYDNS.value) })
                                        AddMenuGridItem(modifier = tileMod, icon = Icons.Default.FlightTakeoff, title = "Soar", onClick = { toProfile(TunnelType.SOAR.value) })
                                        AddMenuGridItem(modifier = tileMod, icon = Icons.Default.Waves, title = "Slipstream", onClick = { toProfile("slipstream") })
                                        AddMenuGridItem(modifier = tileMod, icon = Icons.Default.Language, title = "DOH", onClick = { toProfile("doh") })
                                    } else {
                                        AddMenuGridItem(modifier = tileMod, icon = Icons.Default.Lock, title = "SSH", onClick = { toProfile("ssh") })
                                        AddMenuGridItem(modifier = tileMod, icon = Icons.Default.Share, title = "SOCKS5", onClick = { toProfile("socks5") })
                                        AddMenuGridItem(modifier = tileMod, icon = VlessIcon, title = "VLESS", onClick = { toProfile("vless") })
                                        if (BuildConfig.INCLUDE_NAIVE) {
                                            AddMenuGridItem(modifier = tileMod, icon = Icons.Default.Shield, title = "NaiveProxy", onClick = { toProfile("naive") })
                                        }
                                        if (BuildConfig.INCLUDE_TOR) {
                                            AddMenuGridItem(modifier = tileMod, icon = TorIcon, title = "Tor", onClick = { toProfile("snowflake") })
                                        }
                                    }
                                }
                            }
                            else -> {
                                Text(
                                    text = tr(R.string.trames_add_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 4.dp)
                                )
                                AddMenuSection(tr(R.string.trames_add_section_quick))
                                AddMenuOption(
                                    icon = Icons.Default.ContentPaste,
                                    title = tr(R.string.trames_add_clipboard),
                                    description = tr(R.string.trames_add_clipboard_desc),
                                    onClick = {
                                        showAddMenu = false
                                        val clip = clipboardManager.getText()?.text?.trim().orEmpty()
                                        if (clip.isEmpty()) {
                                            scope.launch { snackbarHostState.showSnackbar(tr(R.string.trames_clipboard_empty)) }
                                        } else {
                                            viewModel.parseImportConfig(clip)
                                        }
                                    }
                                )
                                AddMenuOption(
                                    icon = Icons.Default.FileOpen,
                                    title = tr(R.string.trames_add_file),
                                    description = tr(R.string.trames_add_file_desc),
                                    onClick = {
                                        showAddMenu = false
                                        importFileLauncher.launch(arrayOf("text/plain", "application/json", "application/octet-stream", "*/*"))
                                    }
                                )
                                AddMenuOption(
                                    icon = Icons.Default.QrCodeScanner,
                                    title = tr(R.string.trames_add_qr),
                                    description = "",
                                    onClick = {
                                        showAddMenu = false
                                        qrScanLauncher.launch(ScanOptions().apply {
                                            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                            setPrompt("")
                                            setBeepEnabled(false)
                                            setCaptureActivity(QrScannerActivity::class.java)
                                        })
                                    }
                                )
                                AddMenuSection(tr(R.string.trames_add_section_type))
                                AddMenuOption(
                                    icon = Icons.Default.Link,
                                    title = tr(R.string.trames_add_link),
                                    description = "vless, vmess, trojan, ss, hysteria2",
                                    onClick = { openImport("link") }
                                )
                                AddMenuOption(
                                    icon = Icons.Default.RssFeed,
                                    title = tr(R.string.trames_add_sub),
                                    description = tr(R.string.trames_add_sub_desc),
                                    onClick = { openImport("sub") }
                                )
                                AddMenuOption(
                                    icon = Icons.Default.VpnKey,
                                    title = "AmneziaWG / WireGuard",
                                    description = tr(R.string.trames_add_awg_desc),
                                    onClick = { openImport("awg") }
                                )
                                AddMenuOption(
                                    icon = Icons.Default.CloudSync,
                                    title = tr(R.string.trames_add_xdrive),
                                    description = tr(R.string.trames_add_xdrive_desc),
                                    onClick = {
                                        showAddMenu = false
                                        showXDriveDialog = true
                                    }
                                )
                                AddMenuOption(
                                    icon = Icons.Default.Cloud,
                                    title = "Cloudflare WARP",
                                    description = tr(R.string.trames_add_warp_desc),
                                    onClick = {
                                        showAddMenu = false
                                        showWarpDialog = true
                                    }
                                )
                                AddMenuOption(
                                    icon = Icons.Default.Language,
                                    title = TunnelType.OPERA.displayName,
                                    description = tr(R.string.trames_add_opera_desc),
                                    onClick = { toProfile(TunnelType.OPERA.value) }
                                )
                                AddMenuOption(
                                    icon = Icons.Default.Dns,
                                    title = tr(R.string.trames_add_dns),
                                    description = "DNSTT, NoizDNS, VayDNS, Soar, Slipstream, DoH",
                                    onClick = { addPage = "dns" }
                                )
                                AddMenuOption(
                                    icon = Icons.Default.MoreHoriz,
                                    title = tr(R.string.trames_add_other),
                                    description = "SSH, SOCKS5, VLESS" +
                                        (if (BuildConfig.INCLUDE_NAIVE) ", NaiveProxy" else "") +
                                        (if (BuildConfig.INCLUDE_TOR) ", Tor" else ""),
                                    onClick = { addPage = "other" }
                                )
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                AddMenuOption(
                                    icon = Icons.Default.Link,
                                    title = tr(R.string.main_screen_chain),
                                    description = tr(R.string.main_screen_chain_multiple_profiles),
                                    onClick = {
                                        showAddMenu = false
                                        onNavigateToAddChain()
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    // ── Dialogs ─────────────────────────────────────────────────────────

    // Debug log sheet
    if (showLogSheet) {
        DebugLogSheet(onDismiss = { showLogSheet = false })
    }

    // Lite version info dialog
    if (showLiteInfoDialog) {
        AlertDialog(
            onDismissRequest = { showLiteInfoDialog = false },
            title = { Text("SlipNet Lite") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SlipNet Lite is a lightweight version with a smaller app size.")
                    Text("Included protocols:", fontWeight = FontWeight.Bold)
                    Text("• Slipstream / Slipstream + SSH")
                    Text("• DNSTT / DNSTT + SSH")
                    Text("• NoizDNS / NoizDNS + SSH")
                    Text("• VayDNS / VayDNS + SSH")
                    Text("• SSH")
                    Text("• DOH (DNS over HTTPS)")
                    Text("Not included (full version only):", fontWeight = FontWeight.Bold)
                    Text("• Tor (Snowflake)")
                    Text("• NaïveProxy / NaïveProxy + SSH")
                }
            },
            confirmButton = {
                TextButton(onClick = { showLiteInfoDialog = false }) {
                    Text("OK")
                }
            }
        )
    }

    // Share dialog
    if (showShareDialog) {
        AlertDialog(
            onDismissRequest = { showShareDialog = false },
            title = { Text(tr(R.string.main_screen_share_trames)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        tr(R.string.main_screen_how_would_you_like_to_share),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(16.dp))
                    TextButton(
                        onClick = { showShareDialog = false; shareApk(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(tr(R.string.main_screen_apk_file)) }
                    TextButton(
                        onClick = { showShareDialog = false; shareGithubLink(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(tr(R.string.main_screen_github_link)) }
                }
            },
            confirmButton = {}
        )
    }

    // Delete confirmation dialog
    profileToDelete?.let { profile ->
        AlertDialog(
            onDismissRequest = { profileToDelete = null },
            title = { Text(tr(R.string.main_screen_delete_profile)) },
            text = { Text(tr(R.string.main_screen_are_you_sure_you_want_to, profile.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteProfile(profile)
                        profileToDelete = null
                    }
                ) { Text(tr(R.string.main_screen_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { profileToDelete = null }) { Text(tr(R.string.main_screen_cancel)) }
            }
        )
    }

    // Delete all confirmation dialog
    if (showDeleteAllDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAllDialog = false },
            title = { Text(tr(R.string.main_screen_delete_all_profiles_2)) },
            text = {
                Text(tr(R.string.main_screen_are_you_sure_you_want_to_2))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteAllProfiles()
                        showDeleteAllDialog = false
                    }
                ) { Text(tr(R.string.main_screen_delete_all)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAllDialog = false }) { Text(tr(R.string.main_screen_cancel)) }
            }
        )
    }

    // Delete duplicate profiles confirmation dialog
    if (showDeleteDuplicatesDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDuplicatesDialog = false },
            title = { Text(tr(R.string.main_screen_delete_duplicate_profiles_2)) },
            text = {
                Text(tr(R.string.main_screen_this_will_remove_profiles_with_identical))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteDuplicateProfiles()
                        showDeleteDuplicatesDialog = false
                    }
                ) { Text(tr(R.string.main_screen_delete_duplicates)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDuplicatesDialog = false }) { Text(tr(R.string.main_screen_cancel)) }
            }
        )
    }

    // Battery optimization dialog (shown once on first connect)
    if (showBatteryOptDialog) {
        AlertDialog(
            onDismissRequest = {
                showBatteryOptDialog = false
                // Mark as prompted so we don't ask again
                context.getSharedPreferences("vpn_service_state", Context.MODE_PRIVATE)
                    .edit().putBoolean("battery_opt_prompted", true).apply()
                // Proceed with connect regardless
                if (pendingConnectAfterBatteryPrompt) {
                    pendingConnectAfterBatteryPrompt = false
                    val chain = pendingChainAfterBatteryPrompt
                    if (chain != null) {
                        pendingChainAfterBatteryPrompt = null
                        proceedWithChainConnect(chain)
                    } else {
                        proceedWithConnect(pendingProfileAfterBatteryPrompt)
                        pendingProfileAfterBatteryPrompt = null
                    }
                }
            },
            title = { Text(tr(R.string.main_screen_disable_battery_optimization)) },
            text = {
                Text(tr(R.string.main_screen_for_reliable_vpn_operation_disable_batte))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBatteryOptDialog = false
                        context.getSharedPreferences("vpn_service_state", Context.MODE_PRIVATE)
                            .edit().putBoolean("battery_opt_prompted", true).apply()
                        // Open battery optimization settings
                        try {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            try {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            } catch (_: Exception) { }
                        }
                        // Proceed with connect
                        if (pendingConnectAfterBatteryPrompt) {
                            pendingConnectAfterBatteryPrompt = false
                            val chain = pendingChainAfterBatteryPrompt
                            if (chain != null) {
                                pendingChainAfterBatteryPrompt = null
                                proceedWithChainConnect(chain)
                            } else {
                                proceedWithConnect(pendingProfileAfterBatteryPrompt)
                                pendingProfileAfterBatteryPrompt = null
                            }
                        }
                    }
                ) { Text(tr(R.string.main_screen_disable)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showBatteryOptDialog = false
                        context.getSharedPreferences("vpn_service_state", Context.MODE_PRIVATE)
                            .edit().putBoolean("battery_opt_prompted", true).apply()
                        // Proceed with connect without disabling
                        if (pendingConnectAfterBatteryPrompt) {
                            pendingConnectAfterBatteryPrompt = false
                            val chain = pendingChainAfterBatteryPrompt
                            if (chain != null) {
                                pendingChainAfterBatteryPrompt = null
                                proceedWithChainConnect(chain)
                            } else {
                                proceedWithConnect(pendingProfileAfterBatteryPrompt)
                                pendingProfileAfterBatteryPrompt = null
                            }
                        }
                    }
                ) { Text(tr(R.string.main_screen_skip)) }
            }
        )
    }

    // Import preview dialog
    uiState.importPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelImport() },
            title = { Text(tr(R.string.main_screen_import_profiles_2)) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = tr(R.string.main_screen_profile_s_found, preview.profiles.size),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    preview.profiles.forEach { profile ->
                        Text(
                            text = if (profile.isLocked) tr(R.string.main_screen_locked, profile.name) else "\u2022 ${profile.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (preview.warnings.isNotEmpty()) {
                        Text(
                            text = tr(R.string.main_screen_warnings),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                        preview.warnings.forEach { warning ->
                            Text(
                                text = "\u2022 $warning",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmImport() }) { Text(tr(R.string.main_screen_import_2)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelImport() }) { Text(tr(R.string.main_screen_cancel)) }
            }
        )
    }

    // QR code share dialog
    uiState.qrCodeData?.let { qrData ->
        QrCodeDialog(
            profileName = qrData.profileName,
            configUri = qrData.configUri,
            onDismiss = { viewModel.clearQrCode() }
        )
    }

    // Export lock dialog
    exportLockProfile?.let { profile ->
        // If profile is already locked+sharable, skip dialog and re-export directly
        if (profile.isLocked && profile.allowSharing) {
            LaunchedEffect(profile) {
                if (exportLockMode == "qr") {
                    viewModel.showQrCodeLockedReExport(profile)
                } else {
                    viewModel.reExportLockedProfile(profile)
                }
                exportLockProfile = null
            }
        } else if (!profile.isLocked) {
            AlertDialog(
                onDismissRequest = { exportLockProfile = null },
                title = { Text(if (exportLockMode == "qr") tr(R.string.main_screen_share_qr_code) else tr(R.string.main_screen_export_profile)) },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // SSH security warning when sharing with root credentials
                        if (profile.sshUsername.equals("root", ignoreCase = true) &&
                            profile.tunnelType in listOf(
                                TunnelType.SSH, TunnelType.DNSTT_SSH,
                                TunnelType.SLIPSTREAM_SSH, TunnelType.NOIZDNS_SSH,
                                TunnelType.VAYDNS_SSH, TunnelType.NAIVE_SSH,
                                TunnelType.SOAR_SSH
                            )
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = tr(R.string.main_screen_this_profile_contains_ssh_credentials_av),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = tr(R.string.main_screen_lock_for_distribution),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = exportLockEnabled,
                                onCheckedChange = {
                                    exportLockEnabled = it
                                    if (!it) exportHideResolvers = false
                                }
                            )
                        }
                        if (exportLockEnabled) {
                            OutlinedTextField(
                                value = exportLockPassword,
                                onValueChange = { exportLockPassword = it },
                                label = { Text(tr(R.string.main_screen_lock_password)) },
                                visualTransformation = if (exportLockPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { exportLockPasswordVisible = !exportLockPasswordVisible }) {
                                        Icon(
                                            imageVector = if (exportLockPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (exportLockPasswordVisible) tr(R.string.main_screen_hide_password) else tr(R.string.main_screen_show_password)
                                        )
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = tr(R.string.main_screen_hide_dns_resolver),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Switch(
                                    checked = exportHideResolvers,
                                    onCheckedChange = { exportHideResolvers = it }
                                )
                            }
                            if (exportHideResolvers) {
                                Text(
                                    text = tr(R.string.main_screen_resolver_addresses_will_be_hidden_old),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Expiration toggle + days
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = tr(R.string.main_screen_set_expiration),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Switch(
                                    checked = exportLockExpiry,
                                    onCheckedChange = { exportLockExpiry = it }
                                )
                            }
                            if (exportLockExpiry) {
                                OutlinedTextField(
                                    value = exportLockExpiryDays,
                                    onValueChange = { exportLockExpiryDays = it.filter { c -> c.isDigit() } },
                                    label = { Text(tr(R.string.main_screen_expires_in_days)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // Allow re-sharing
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = tr(R.string.main_screen_allow_re_sharing),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Switch(
                                    checked = exportLockAllowSharing,
                                    onCheckedChange = { exportLockAllowSharing = it }
                                )
                            }

                            // Target device ID
                            OutlinedTextField(
                                value = exportLockDeviceId,
                                onValueChange = { exportLockDeviceId = it },
                                label = { Text(tr(R.string.main_screen_target_device_id_optional)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = tr(R.string.main_screen_device_id_can_be_found_in),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val p = exportLockProfile ?: return@TextButton
                            if (exportLockEnabled) {
                                val expiryMs = if (exportLockExpiry) {
                                    val days = exportLockExpiryDays.toLongOrNull() ?: 30
                                    System.currentTimeMillis() + days * 24 * 60 * 60 * 1000L
                                } else 0L
                                if (exportLockMode == "qr") {
                                    viewModel.showQrCodeLocked(p, exportLockPassword, expiryMs, exportLockAllowSharing, exportLockDeviceId, exportHideResolvers)
                                } else {
                                    viewModel.exportProfileLocked(p, exportLockPassword, expiryMs, exportLockAllowSharing, exportLockDeviceId, exportHideResolvers)
                                }
                            } else {
                                if (exportLockMode == "qr") {
                                    viewModel.showQrCode(p, exportHideResolvers)
                                } else {
                                    viewModel.exportProfile(p, exportHideResolvers)
                                }
                            }
                            exportHideResolvers = false
                            exportLockProfile = null
                        },
                        enabled = !exportLockEnabled || exportLockPassword.isNotBlank()
                    ) { Text(if (exportLockMode == "qr") tr(R.string.main_screen_share) else tr(R.string.main_screen_export)) }
                },
                dismissButton = {
                    TextButton(onClick = { exportLockProfile = null }) { Text(tr(R.string.main_screen_cancel)) }
                }
            )
        }
    }

    // Password prompt for encrypted export — mirrors the single-profile lock dialog.
    if (showExportAllEncryptedDialog) {
        var pw by remember { mutableStateOf("") }
        var pwVisible by remember { mutableStateOf(false) }
        var profilePw by remember { mutableStateOf("") }
        var profilePwVisible by remember { mutableStateOf(false) }
        var hideRes by remember { mutableStateOf(false) }
        var expiry by remember { mutableStateOf(false) }
        var expiryDays by remember { mutableStateOf("30") }
        var allowSharing by remember { mutableStateOf(false) }
        var deviceId by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExportAllEncryptedDialog = false },
            title = { Text(tr(R.string.main_screen_encrypted_export)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = pw,
                        onValueChange = { pw = it },
                        label = { Text(tr(R.string.main_screen_bundle_password)) },
                        visualTransformation = if (pwVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { pwVisible = !pwVisible }) {
                                Icon(
                                    imageVector = if (pwVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (pwVisible) tr(R.string.main_screen_hide_password) else tr(R.string.main_screen_show_password)
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = tr(R.string.main_screen_required_to_decrypt_the_bundle_on),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = profilePw,
                        onValueChange = { profilePw = it },
                        label = { Text(tr(R.string.main_screen_per_config_password_optional)) },
                        visualTransformation = if (profilePwVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { profilePwVisible = !profilePwVisible }) {
                                Icon(
                                    imageVector = if (profilePwVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (profilePwVisible) tr(R.string.main_screen_hide_password) else tr(R.string.main_screen_show_password)
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = tr(R.string.main_screen_locks_each_profile_after_bundle_decrypti),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = tr(R.string.main_screen_hide_dns_resolver), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = hideRes, onCheckedChange = { hideRes = it })
                    }
                    if (hideRes) {
                        Text(
                            text = tr(R.string.main_screen_resolver_addresses_will_be_hidden_old_2),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = tr(R.string.main_screen_set_expiration), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = expiry, onCheckedChange = { expiry = it })
                    }
                    if (expiry) {
                        OutlinedTextField(
                            value = expiryDays,
                            onValueChange = { expiryDays = it.filter { c -> c.isDigit() } },
                            label = { Text(tr(R.string.main_screen_expires_in_days)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = tr(R.string.main_screen_allow_re_sharing), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = allowSharing, onCheckedChange = { allowSharing = it })
                    }
                    OutlinedTextField(
                        value = deviceId,
                        onValueChange = { deviceId = it },
                        label = { Text(tr(R.string.main_screen_target_device_id_optional)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = tr(R.string.main_screen_device_id_can_be_found_in),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val expiryMs = if (expiry) {
                            val days = expiryDays.toLongOrNull() ?: 30
                            System.currentTimeMillis() + days * 24 * 60 * 60 * 1000L
                        } else 0L
                        viewModel.exportAllProfilesEncrypted(
                            bundlePassword = pw,
                            profilePassword = profilePw,
                            expirationDate = expiryMs,
                            allowSharing = allowSharing,
                            boundDeviceId = deviceId,
                            hideResolvers = hideRes
                        )
                        showExportAllEncryptedDialog = false
                    },
                    enabled = pw.isNotBlank()
                ) { Text(tr(R.string.main_screen_export)) }
            },
            dismissButton = {
                TextButton(onClick = { showExportAllEncryptedDialog = false }) { Text(tr(R.string.main_screen_cancel)) }
            }
        )
    }

    // Password prompt for encrypted import (the user pasted a slipnet-bundle-enc:// URI)
    uiState.pendingEncryptedImport?.let { encryptedInput ->
        var pw by remember { mutableStateOf("") }
        var pwVisible by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { viewModel.cancelEncryptedImport() },
            title = { Text(tr(R.string.main_screen_encrypted_bundle)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr(R.string.main_screen_this_bundle_is_password_protected_enter),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = pw,
                        onValueChange = { pw = it },
                        label = { Text(tr(R.string.main_screen_password)) },
                        singleLine = true,
                        visualTransformation = if (pwVisible) {
                            androidx.compose.ui.text.input.VisualTransformation.None
                        } else {
                            androidx.compose.ui.text.input.PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { pwVisible = !pwVisible }) {
                                Icon(
                                    if (pwVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (pwVisible) tr(R.string.main_screen_hide_password) else tr(R.string.main_screen_show_password)
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.parseImportConfig(encryptedInput, pw) },
                    enabled = pw.isNotEmpty()
                ) { Text(tr(R.string.main_screen_decrypt)) }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelEncryptedImport() }) { Text(tr(R.string.main_screen_cancel)) }
            }
        )
    }

    // Import input dialog
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = {
                showImportDialog = false
                importText = ""
            },
            title = {
                Text(
                    when (importKind) {
                        "link" -> tr(R.string.trames_add_link)
                        "sub" -> tr(R.string.trames_add_sub)
                        "awg" -> "AmneziaWG / WireGuard"
                        else -> tr(R.string.main_screen_import_profiles_2)
                    }
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = when (importKind) {
                            "link" -> tr(R.string.trames_import_hint_link)
                            "sub" -> tr(R.string.trames_import_hint_sub)
                            "awg" -> tr(R.string.trames_import_hint_awg)
                            else -> tr(R.string.trames_import_hint_any)
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    importError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedTextField(
                        value = importText,
                        onValueChange = { importText = it; importError = null },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        placeholder = {
                            Text(
                                when (importKind) {
                                    "link" -> "vless://…  trojan://…  hysteria2://…"
                                    "sub" -> "https://panel.example.com/sub/…"
                                    "awg" -> "[Interface]\nPrivateKey = …   /   vpn://…"
                                    else -> "vless://…  hy2://…  https://…/sub/…"
                                }
                            )
                        },
                        singleLine = false,
                        maxLines = 5
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(
                            onClick = {
                                clipboardManager.getText()?.text?.let { clip ->
                                    if (clip.isNotBlank()) importText = clip
                                }
                            }
                        ) { Text(tr(R.string.main_screen_paste)) }
                        TextButton(
                            onClick = {
                                importFileLauncher.launch(arrayOf("text/plain", "*/*"))
                                showImportDialog = false
                                importText = ""
                            }
                        ) { Text(tr(R.string.main_screen_file)) }
                        TextButton(
                            onClick = {
                                showImportDialog = false
                                importText = ""
                                qrScanLauncher.launch(ScanOptions().apply {
                                    setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                    setPrompt("")
                                    setBeepEnabled(false)
                                    setCaptureActivity(QrScannerActivity::class.java)
                                })
                            }
                        ) { Text(tr(R.string.main_screen_qr_code)) }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val t = importText.trim()
                        // Trames: a quick check that the text fits the chosen kind
                        importError = when (importKind) {
                            "link" -> if (t.lines().none { app.slipnet.trames.core.ShareLinks.isShareLink(it.trim()) }) tr(R.string.trames_import_not_link) else null
                            "sub" -> if (!app.slipnet.trames.SubscriptionFetcher.isSubscriptionUrl(t)) tr(R.string.trames_import_not_sub) else null
                            "awg" -> if (!app.slipnet.trames.core.AwgConf.looksLikeConf(t) && !t.startsWith("vpn://")) tr(R.string.trames_import_not_awg) else null
                            else -> null
                        }
                        if (t.isNotEmpty() && importError == null) {
                            viewModel.parseImportConfig(t)
                            showImportDialog = false
                            importText = ""
                        }
                    },
                    enabled = importText.isNotBlank()
                ) { Text(tr(R.string.main_screen_import_2)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showImportDialog = false
                        importText = ""
                    }
                ) { Text(tr(R.string.main_screen_cancel)) }
            }
        )
    }

    // Trames: new VLESS · XDRIVE profile
    if (showXDriveDialog) {
        app.slipnet.presentation.common.XDriveDialog(
            onDismiss = { showXDriveDialog = false },
            onCreate = { link ->
                showXDriveDialog = false
                viewModel.parseImportConfig(link)
            }
        )
    }

    // Trames: connection info
    uiState.connectionInfo?.let { info ->
        ConnectionInfoDialog(info = info, onDismiss = { viewModel.hideConnectionInfo() })
    }

    // Trames: get a WARP config
    if (showWarpDialog) {
        AlertDialog(
            onDismissRequest = { showWarpDialog = false },
            title = { Text(tr(R.string.trames_get_warp)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr(R.string.trames_warp_explain),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(tr(R.string.trames_warp_protocol), style = MaterialTheme.typography.titleSmall)
                    for ((m, title, desc) in listOf(
                        Triple(false, R.string.trames_warp_protocol_awg, R.string.trames_warp_protocol_awg_desc),
                        Triple(true, R.string.trames_warp_protocol_masque, R.string.trames_warp_protocol_masque_desc)
                    )) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { warpMasque = m },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = warpMasque == m, onClick = { warpMasque = m })
                            Column {
                                Text(tr(title), style = MaterialTheme.typography.bodyMedium)
                                Text(tr(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (!warpMasque) {
                        app.slipnet.presentation.common.ObfuscationPicker(
                            value = warpObfuscation,
                            onChange = { warpObfuscation = it }
                        )
                    }
                    OutlinedTextField(
                        value = warpLicense,
                        onValueChange = { warpLicense = it.trim() },
                        label = { Text(tr(R.string.trames_warp_license)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = warpMasque || app.slipnet.presentation.common.obfuscationValid(warpObfuscation),
                    onClick = {
                        showWarpDialog = false
                        viewModel.createWarpProfile(warpLicense.ifBlank { null }, warpObfuscation, warpMasque)
                        warpLicense = ""
                    }
                ) { Text(tr(R.string.trames_warp_get_button)) }
            },
            dismissButton = {
                TextButton(onClick = { showWarpDialog = false }) { Text(tr(R.string.main_screen_cancel)) }
            }
        )
    }

    // First launch About dialog
    if (uiState.showFirstLaunchAbout) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissFirstLaunchAbout() },
            title = { Text(tr(R.string.main_screen_welcome_to_trames)) },
            text = { AboutDialogContent() },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissFirstLaunchAbout() }) {
                    Text(tr(R.string.main_screen_get_started))
                }
            }
        )
    }

    // Update available dialog
    uiState.availableUpdate?.let { update ->
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdate() },
            title = { Text(tr(R.string.main_screen_update_available)) },
            text = {
                Text(tr(R.string.main_screen_version_is_available_you_are_on, update.versionName, BuildConfig.VERSION_NAME))
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.dismissUpdate()
                    val intent = android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(update.downloadUrl)
                    )
                    context.startActivity(intent)
                }) {
                    Text(tr(R.string.main_screen_download))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { viewModel.skipUpdate() }) {
                        Text(tr(R.string.main_screen_skip))
                    }
                    TextButton(onClick = { viewModel.dismissUpdate() }) {
                        Text(tr(R.string.main_screen_later))
                    }
                }
            }
        )
    }
}

// ── ChainListItem ───────────────────────────────────────────────────────

@Composable
private fun ChainListItem(
    chain: ProfileChain,
    profiles: List<ServerProfile>,
    isSelected: Boolean = false,
    isConnected: Boolean = false,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val layerNames = chain.profileIds.mapNotNull { id ->
        profiles.find { it.id == id }?.let { "${it.name} (${it.tunnelType.displayName})" }
    }

    val borderColor = when {
        isConnected -> ConnectedGreen
        isSelected -> MaterialTheme.colorScheme.primary
        else -> null
    }
    val cardShape = RoundedCornerShape(12.dp)

    val containerColor = when {
        isConnected -> ConnectedGreen.copy(alpha = 0.08f)
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        else -> MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (borderColor != null) Modifier.border(2.dp, borderColor, cardShape)
                else Modifier
            )
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = cardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = chain.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isConnected) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr(R.string.main_screen_connected),
                            style = MaterialTheme.typography.labelSmall,
                            color = ConnectedGreen,
                            modifier = Modifier
                                .background(
                                    ConnectedGreen.copy(alpha = 0.15f),
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    } else if (isSelected) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr(R.string.main_screen_selected),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = layerNames.joinToString(" \u2192 "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tr(R.string.main_screen_layer_chain, chain.profileIds.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = tr(R.string.main_screen_edit_chain),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDeleteClick,
                    enabled = !isConnected,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = tr(R.string.main_screen_delete_chain),
                        modifier = Modifier.size(18.dp),
                        tint = if (!isConnected)
                            MaterialTheme.colorScheme.onSurfaceVariant
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    )
                }
            }
        }
    }
}

// ── ConnectionStatusStrip ───────────────────────────────────────────────

@Composable
private fun ConnectionStatusStrip(
    connectionState: ConnectionState,
    activeProfile: ServerProfile?,
    activeChain: ProfileChain? = null,
    targetName: String? = null,
    isProxyOnly: Boolean,
    snowflakeBootstrapProgress: Int,
    uploadSpeed: Long = 0,
    downloadSpeed: Long = 0,
    totalUpload: Long = 0,
    totalDownload: Long = 0,
    sleepTimerRemainingSeconds: Int = 0,
    onCancelSleepTimer: () -> Unit = {},
    dnsWarning: String? = null,
    dnsPoolScan: app.slipnet.tunnel.DnsPoolScanState = app.slipnet.tunnel.DnsPoolScanState(),
    modifier: Modifier = Modifier
) {
    val isConnected = connectionState is ConnectionState.Connected
    val isConnecting = connectionState is ConnectionState.Connecting ||
            connectionState is ConnectionState.Disconnecting
    val isError = connectionState is ConnectionState.Error
    val showTorProgress = connectionState is ConnectionState.Connecting &&
            snowflakeBootstrapProgress in 0..99
    val showDnsPoolProgress = dnsPoolScan.isRunning && dnsPoolScan.total > 0

    val statusColor by animateColorAsState(
        targetValue = when {
            isConnected -> ConnectedGreen
            isConnecting -> ConnectingOrange
            isError -> DisconnectedRed
            else -> MaterialTheme.colorScheme.outline
        },
        animationSpec = tween(300),
        label = "statusColor"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 2.dp,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Status indicator dot
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )

                Spacer(modifier = Modifier.width(12.dp))

                // Status text + profile name
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isConnected && isProxyOnly -> tr(R.string.main_screen_proxy_active)
                            isConnected -> tr(R.string.main_screen_connected)
                            connectionState is ConnectionState.Connecting -> tr(R.string.main_screen_connecting)
                            connectionState is ConnectionState.Disconnecting -> tr(R.string.main_screen_disconnecting)
                            isError -> tr(R.string.main_screen_connection_failed)
                            else -> tr(R.string.main_screen_not_connected)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isConnected || isConnecting) statusColor
                        else MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = when {
                            isConnected && connectionState is ConnectionState.Connected ->
                                connectionState.chainName ?: connectionState.profile.name
                            isError && connectionState is ConnectionState.Error ->
                                connectionState.message
                            isConnecting && targetName != null -> targetName
                            activeChain != null -> activeChain.name
                            activeProfile != null -> activeProfile.name
                            else -> tr(R.string.main_screen_no_profile_selected)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) DisconnectedRed
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Traffic stats: live speed + totals when connected, session totals when disconnected
            AnimatedVisibility(
                visible = isConnected,
                enter = expandVertically(animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
                exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(200))
            ) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Live speed
                        Text(
                            text = "\u2191 ${TrafficStats.formatBytes(uploadSpeed)}/s",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Text(
                            text = "\u2193 ${TrafficStats.formatBytes(downloadSpeed)}/s",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        // Session totals
                        Text(
                            text = "\u2191 ${TrafficStats.formatBytes(totalUpload)}  \u2193 ${TrafficStats.formatBytes(totalDownload)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            // DNS warning
            AnimatedVisibility(
                visible = isConnected && dnsWarning != null,
                enter = expandVertically(animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
                exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(200))
            ) {
                Text(
                    text = dnsWarning ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFFFF9800),
                    modifier = Modifier.padding(start = 22.dp, top = 6.dp)
                )
            }

            // Sleep timer countdown
            AnimatedVisibility(
                visible = isConnected && sleepTimerRemainingSeconds > 0,
                enter = expandVertically(animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
                exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(200))
            ) {
                Column {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr(R.string.main_screen_sleep, formatCountdown(sleepTimerRemainingSeconds)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = onCancelSleepTimer,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(
                                text = tr(R.string.main_screen_cancel),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            // DNS pool scan progress (per-profile auto-pick).
            // Bar always starts at 0 each scan and animates up to the real
            // tested/total fraction — the Animatable is keyed to the scan's
            // running flag so it resets to 0 every time a scan begins, no
            // matter how many results have already landed in the state flow.
            AnimatedVisibility(
                visible = showDnsPoolProgress,
                enter = expandVertically(animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
                exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(200))
            ) {
                val targetProgress = if (dnsPoolScan.total > 0)
                    dnsPoolScan.probed.toFloat() / dnsPoolScan.total
                else 0f
                val progressAnim = remember(dnsPoolScan.isRunning) { Animatable(0f) }
                LaunchedEffect(dnsPoolScan.isRunning, targetProgress) {
                    if (dnsPoolScan.isRunning) {
                        progressAnim.animateTo(targetProgress, tween(durationMillis = 400))
                    }
                }
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LinearProgressIndicator(
                            progress = { progressAnim.value },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = ConnectingOrange,
                            trackColor = ConnectingOrange.copy(alpha = 0.2f),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = tr(R.string.main_screen_dns_alive, dnsPoolScan.probed, dnsPoolScan.total, dnsPoolScan.alive, dnsPoolScan.verified),
                            style = MaterialTheme.typography.labelSmall,
                            color = ConnectingOrange
                        )
                    }
                }
            }

            // Tor bootstrap progress
            AnimatedVisibility(
                visible = showTorProgress,
                enter = expandVertically(animationSpec = tween(300)) + fadeIn(animationSpec = tween(300)),
                exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(animationSpec = tween(200))
            ) {
                Column {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LinearProgressIndicator(
                            progress = { snowflakeBootstrapProgress / 100f },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = ConnectingOrange,
                            trackColor = ConnectingOrange.copy(alpha = 0.2f),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = tr(R.string.main_screen_tor, snowflakeBootstrapProgress),
                            style = MaterialTheme.typography.labelSmall,
                            color = ConnectingOrange
                        )
                    }
                }
            }
        }
    }
}

private fun formatCountdown(totalSeconds: Int): String {
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

// ── Connect FAB ─────────────────────────────────────────────────────────

@Composable
private fun ConnectFab(
    connectionState: ConnectionState,
    hasProfile: Boolean,
    snowflakeBootstrapProgress: Int,
    onToggleConnection: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = connectionState is ConnectionState.Connected
    val isConnecting = connectionState is ConnectionState.Connecting ||
            connectionState is ConnectionState.Disconnecting

    val statusColor by animateColorAsState(
        targetValue = when {
            isConnected -> ConnectedGreen
            isConnecting -> ConnectingOrange
            connectionState is ConnectionState.Error -> DisconnectedRed
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(300),
        label = "connectFabColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
    ) {
        FloatingActionButton(
            onClick = onToggleConnection,
            containerColor = statusColor,
            modifier = Modifier
                .size(56.dp)
                .then(if (isConnecting) Modifier.scale(pulseScale) else Modifier),
        ) {
            Icon(
                imageVector = Icons.Default.PowerSettingsNew,
                contentDescription = if (isConnected) tr(R.string.main_screen_disconnect) else tr(R.string.main_screen_connect),
                tint = when {
                    isConnected || isConnecting -> Color.White
                    hasProfile -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.5f)
                }
            )
        }
    }
}

// ── FAB menu option ─────────────────────────────────────────────────────

@Composable
private fun AddMenuSection(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 2.dp)
    )
}

@Composable
private fun AddMenuOption(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall
            )
            if (description.isNotEmpty()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AddMenuGridItem(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1
        )
    }
}

// ── Share helpers ────────────────────────────────────────────────────────

private fun shareGithubLink(context: Context) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, tr(R.string.main_screen_trames))
        putExtra(Intent.EXTRA_TEXT, tr(R.string.main_screen_download_trames_https_github_com_the))
    }
    context.startActivity(Intent.createChooser(intent, tr(R.string.main_screen_share_trames)))
}

private fun shareApk(context: Context) {
    try {
        val appInfo = context.applicationInfo
        val sharedDir = java.io.File(context.cacheDir, "shared")
        sharedDir.mkdirs()

        val splits = appInfo.splitSourceDirs
        if (splits.isNullOrEmpty()) {
            val sourceApk = java.io.File(appInfo.sourceDir)
            val sharedApk = java.io.File(sharedDir, "SlipNet-v${app.slipnet.BuildConfig.VERSION_NAME}.apk")
            sourceApk.copyTo(sharedApk, overwrite = true)

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", sharedApk)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, tr(R.string.main_screen_share_trames)))
        } else {
            val apksFile = java.io.File(sharedDir, "SlipNet-v${app.slipnet.BuildConfig.VERSION_NAME}.apks")
            java.util.zip.ZipOutputStream(apksFile.outputStream().buffered()).use { zip ->
                val allApks = listOf(appInfo.sourceDir) + splits
                for (path in allApks) {
                    val file = java.io.File(path)
                    zip.putNextEntry(java.util.zip.ZipEntry(file.name))
                    file.inputStream().buffered().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apksFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, tr(R.string.main_screen_share_trames)))
        }
    } catch (_: Exception) { }
}

// ── Trames: automatic choice ───────────────────────────────────────────────

/** null: the profile type takes no part in automatic choice. */
private fun autoIncludedFor(profile: ServerProfile, uiState: MainUiState): Boolean? =
    if (profile.tunnelType in app.slipnet.trames.CoreProbe.PROBE_TYPES ||
        profile.tunnelType in app.slipnet.trames.AutoController.DNS_TUNNEL_TYPES
    ) profile.id !in uiState.autoExcluded else null

@Composable
private fun AutoModeBar(uiState: MainUiState, onToggle: (Boolean) -> Unit) {
    val auto = uiState.auto
    val status: String? = when {
        !uiState.autoMode -> null
        !auto.running -> tr(R.string.trames_auto_idle)
        else -> when (auto.phase) {
            app.slipnet.trames.AutoController.Phase.PROBING ->
                tr(R.string.trames_auto_probing, auto.probing)
            app.slipnet.trames.AutoController.Phase.CONNECTING ->
                tr(R.string.trames_auto_connecting, auto.currentName ?: "")
            app.slipnet.trames.AutoController.Phase.ACTIVE ->
                if (auto.currentLatencyMs != null) tr(R.string.trames_auto_active_ms, auto.currentName ?: "", auto.currentLatencyMs)
                else tr(R.string.trames_auto_active, auto.currentName ?: "")
            app.slipnet.trames.AutoController.Phase.FALLBACK ->
                tr(R.string.trames_auto_fallback, auto.currentName ?: "")
            app.slipnet.trames.AutoController.Phase.NONE_ALIVE -> tr(R.string.trames_auto_none)
            app.slipnet.trames.AutoController.Phase.IDLE -> tr(R.string.trames_auto_idle)
        }
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (uiState.autoMode) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr(R.string.trames_auto_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (status != null) {
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
            }
            Switch(checked = uiState.autoMode, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun ConnectionInfoDialog(info: ConnectionInfo, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.trames_info_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoRow(tr(R.string.trames_info_profile), info.name)
                InfoRow(tr(R.string.trames_info_protocol), info.protocol)
                InfoRow(tr(R.string.trames_info_server), info.endpoint)
                if (info.loading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(tr(R.string.trames_info_checking), style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    InfoRow(tr(R.string.trames_info_delay), info.latencyMs?.let { tr(R.string.trames_info_ms, it) })
                    InfoRow(tr(R.string.trames_info_ipv4), info.ipv4)
                    InfoRow(tr(R.string.trames_info_country), info.country)
                    InfoRow(tr(R.string.trames_info_ipv6), info.ipv6 ?: tr(R.string.trames_info_none))
                    if (info.warp != null) InfoRow("WARP", info.warp)
                    info.error?.let {
                        Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.trames_info_close)) } }
    )
}

@Composable
private fun InfoRow(label: String, value: String?) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(0.58f)
        )
    }
}
