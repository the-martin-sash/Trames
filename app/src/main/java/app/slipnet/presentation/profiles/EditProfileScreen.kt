package app.slipnet.presentation.profiles

import android.net.Uri
import kotlin.math.roundToInt
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.slipnet.domain.model.CongestionControl
import app.slipnet.domain.model.DnsTransport
import app.slipnet.domain.model.ResolverMode
import app.slipnet.domain.model.SoarConfig
import app.slipnet.domain.model.SshAuthType
import app.slipnet.tunnel.DOH_SERVERS
import app.slipnet.tunnel.DohServer
import app.slipnet.R
import app.slipnet.util.tr

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditProfileScreen(
    profileId: Long?,
    onNavigateBack: () -> Unit,
    onNavigateToScanner: ((Long?) -> Unit)? = null,
    selectedResolvers: String? = null,
    /** "UDP" / "TCP" / "MIXED" from a BOTH-mode scan, or null when no hint is available. */
    selectedResolversTransportHint: String? = null,
    viewModel: EditProfileViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val globalResolverEnabled by viewModel.globalResolverEnabled.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scrollState = rememberScrollState()
    var showUnlockDialog by remember { mutableStateOf(false) }
    var unlockPassword by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf(false) }

    // Apply selected resolvers from scanner
    LaunchedEffect(selectedResolvers) {
        selectedResolvers?.let { resolvers ->
            if (resolvers.isNotBlank()) {
                viewModel.updateResolvers(resolvers)
            }
        }
    }

    // Apply transport hint from BOTH-mode scan. Only acts when the profile's current
    // transport is UDP/TCP (DoT/DoH choices are left alone). MIXED triggers a warning.
    LaunchedEffect(selectedResolversTransportHint) {
        when (selectedResolversTransportHint) {
            "UDP", "TCP" -> viewModel.applyScanTransportHint(selectedResolversTransportHint)
            "MIXED" -> snackbarHostState.showSnackbar(
                tr(R.string.edit_profile_screen_selected_resolvers_don_t_share_a)
            )
            else -> {}
        }
    }

    LaunchedEffect(uiState.saveSuccess) {
        if (uiState.saveSuccess) {
            if (uiState.showRestartVpnMessage) {
                android.widget.Toast.makeText(
                    context,
                    tr(R.string.edit_profile_screen_profile_saved_turn_vpn_off_and),
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
            onNavigateBack()
        }
    }

    // Navigate to scanner after profile is saved
    LaunchedEffect(uiState.savedProfileIdForScanner) {
        uiState.savedProfileIdForScanner?.let { savedId ->
            viewModel.clearScannerNavigation()
            onNavigateToScanner?.invoke(savedId)
        }
    }

    LaunchedEffect(uiState.error) {
        uiState.error?.let { error ->
            snackbarHostState.showSnackbar(error)
            viewModel.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (uiState.isLocked) tr(R.string.edit_profile_screen_locked_profile)
                        else if (profileId != null) tr(R.string.edit_profile_screen_edit_profile)
                        else tr(R.string.edit_profile_screen_add_profile)
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr(R.string.edit_profile_screen_back))
                    }
                },
                actions = {
                    val lockedCanEditDns = uiState.isDnsttOrNoizOrVaydnsBased || uiState.isSlipstreamBased || uiState.isSoarBased
                    val lockedCanEditCreds = (uiState.useSsh && uiState.sshAuthType == SshAuthType.PASSWORD) ||
                            uiState.isSocks5 ||
                            uiState.isNaiveBased ||
                            (uiState.showConnectionMethod && !uiState.useSsh && !uiState.isNaiveBased && !uiState.isSoarBased)
                    val lockedCanEdit = uiState.isLocked && (lockedCanEditDns || lockedCanEditCreds)
                    if (!uiState.isLocked || lockedCanEdit) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.padding(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            IconButton(onClick = { viewModel.save() }) {
                                Icon(Icons.Default.Check, contentDescription = tr(R.string.edit_profile_screen_save))
                            }
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else if (uiState.isLocked) {
            // Locked profile view — only the header is in a Card; the rest of
            // the sections (DNS, Credentials) match the non-locked screen's
            // flat titleMedium-header style.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header card: name + tunnel type + locked-state info rows
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = uiState.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = uiState.tunnelType.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        if (uiState.expirationDate > 0) {
                            val isExpired = System.currentTimeMillis() > uiState.expirationDate
                            val dateStr = java.text.SimpleDateFormat("MMM dd, yyyy HH:mm", java.util.Locale.getDefault())
                                .format(java.util.Date(uiState.expirationDate))
                            LockedInfoRow(
                                icon = if (isExpired) Icons.Default.Warning else Icons.Default.Schedule,
                                label = if (isExpired) tr(R.string.edit_profile_screen_expired) else tr(R.string.edit_profile_screen_expires),
                                value = dateStr,
                                valueColor = if (isExpired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (uiState.boundDeviceId.isNotEmpty()) {
                            LockedInfoRow(
                                icon = Icons.Default.PhoneAndroid,
                                label = tr(R.string.edit_profile_screen_device),
                                value = tr(R.string.edit_profile_screen_bound)
                            )
                        }
                        val displayUsername = when {
                            uiState.useSsh && uiState.sshUsername.isNotBlank() -> uiState.sshUsername
                            uiState.isNaiveBased && uiState.naiveUsername.isNotBlank() -> uiState.naiveUsername
                            uiState.socksUsername.isNotBlank() -> uiState.socksUsername
                            else -> null
                        }
                        if (displayUsername != null) {
                            LockedInfoRow(
                                icon = Icons.Default.Person,
                                label = tr(R.string.edit_profile_screen_username),
                                value = displayUsername
                            )
                        }
                        LockedInfoRow(
                            icon = Icons.Default.Share,
                            label = tr(R.string.edit_profile_screen_re_sharing),
                            value = if (uiState.allowSharing) tr(R.string.edit_profile_screen_allowed) else tr(R.string.edit_profile_screen_disabled)
                        )
                    }
                }

                // DNS settings section
                if (uiState.isDnsttOrNoizOrVaydnsBased || uiState.isSlipstreamBased || uiState.isSoarBased) {
                    Text(
                        text = tr(R.string.edit_profile_screen_dns_settings),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        text = tr(R.string.edit_profile_screen_you_can_change_dns_settings_other),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {

                            // DNS Transport selector (DNSTT-based profiles only)
                            if (uiState.isDnsttOrNoizOrVaydnsBased) {
                                Text(
                                    text = tr(R.string.edit_profile_screen_dns_transport),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(top = 8.dp)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    DnsTransport.entries.forEach { transport ->
                                        if (uiState.dnsTransport == transport) {
                                            Button(
                                                onClick = { },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(transport.displayName)
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { viewModel.updateDnsTransport(transport) },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(transport.displayName)
                                            }
                                        }
                                    }
                                }
                            }

                            // DoH URL for DNSTT with DoH transport
                            if (uiState.isDnsttOrNoizOrVaydnsBased && uiState.dnsTransport == DnsTransport.DOH) {
                                DohServerSelector(
                                    dohUrl = uiState.dohUrl,
                                    dohUrlError = uiState.dohUrlError,
                                    onUrlChange = { viewModel.updateDohUrl(it) },
                                    onPresetSelected = { viewModel.selectDohPreset(it) },
                                    onTestServers = { scope -> viewModel.testDohServers(scope) },
                                    customDohUrls = uiState.customDohUrls,
                                    onCustomDohUrlsChange = { viewModel.updateCustomDohUrls(it) }
                                )
                            }

                            // Resolver field (not shown when DNSTT with DoH transport)
                            if (!(uiState.isDnsttOrNoizOrVaydnsBased && uiState.dnsTransport == DnsTransport.DOH)) {
                                if (globalResolverEnabled) {
                                    Card(
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer
                                        ),
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                    ) {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_global_dns_resolver_override_is_active),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                                if (uiState.resolversHidden) {
                                    // Hidden resolver: show count and toggle for custom override
                                    val resolverCount = uiState.defaultResolversList.size
                                    Text(
                                        text = if (resolverCount > 0) tr(R.string.edit_profile_screen_dns_resolver_resolver_hidden, resolverCount, if (resolverCount != 1) "s" else "")
                                               else tr(R.string.edit_profile_screen_dns_resolver_default_hidden),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_use_custom_resolver),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Switch(
                                            checked = uiState.useCustomResolver,
                                            onCheckedChange = { viewModel.updateUseCustomResolver(it) }
                                        )
                                    }
                                    if (uiState.useCustomResolver) {
                                        val isDoT = uiState.isDnsttOrNoizOrVaydnsBased && uiState.dnsTransport == DnsTransport.DOT
                                        OutlinedTextField(
                                            value = uiState.resolvers,
                                            onValueChange = { viewModel.updateResolvers(it) },
                                            label = { Text(tr(R.string.edit_profile_screen_dns_resolver)) },
                                            placeholder = { Text(if (isDoT) tr(R.string.edit_profile_screen_e_g_dns_google_853) else "e.g. 8.8.8.8:53") },
                                            isError = uiState.resolversError != null,
                                            supportingText = {
                                                Text(uiState.resolversError ?: if (isDoT) tr(R.string.edit_profile_screen_ip_or_domain_host_853) else tr(R.string.edit_profile_screen_ip_or_domain_host_port))
                                            },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { viewModel.autoDetectResolver() },
                                                    enabled = !uiState.isAutoDetecting
                                                ) {
                                                    if (uiState.isAutoDetecting) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(18.dp),
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else {
                                                        Text(
                                                            text = tr(R.string.edit_profile_screen_local),
                                                            style = MaterialTheme.typography.labelMedium,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        if (onNavigateToScanner != null) {
                                            Button(
                                                onClick = { viewModel.saveForScanner() },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text(tr(R.string.edit_profile_screen_scan_for_working_resolvers))
                                            }
                                        }
                                    }
                                } else {
                                    val isDoT = uiState.isDnsttOrNoizOrVaydnsBased && uiState.dnsTransport == DnsTransport.DOT
                                    OutlinedTextField(
                                        value = uiState.resolvers,
                                        onValueChange = { viewModel.updateResolvers(it) },
                                        label = { Text(tr(R.string.edit_profile_screen_dns_resolver)) },
                                        placeholder = { Text(if (isDoT) tr(R.string.edit_profile_screen_e_g_dns_google_853) else "e.g. 8.8.8.8:53") },
                                        isError = uiState.resolversError != null,
                                        supportingText = {
                                            Text(uiState.resolversError ?: if (isDoT) tr(R.string.edit_profile_screen_ip_or_domain_host_853) else tr(R.string.edit_profile_screen_ip_or_domain_host_port))
                                        },
                                        trailingIcon = {
                                            IconButton(
                                                onClick = { viewModel.autoDetectResolver() },
                                                enabled = !uiState.isAutoDetecting
                                            ) {
                                                if (uiState.isAutoDetecting) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(18.dp),
                                                        strokeWidth = 2.dp
                                                    )
                                                } else {
                                                    Text(
                                                        text = tr(R.string.edit_profile_screen_local),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    )

                                    if (onNavigateToScanner != null) {
                                        Button(
                                            onClick = { viewModel.saveForScanner() },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(tr(R.string.edit_profile_screen_scan_for_working_resolvers))
                                        }
                                    }
                                }
                                // Multi-resolver mode + spread count (only shown when 2+ resolvers)
                                // Check both visible resolvers and hidden defaults
                                val hasMultipleResolvers = uiState.resolvers.contains(",") ||
                                    (!uiState.useCustomResolver && uiState.defaultResolversList.size >= 2)
                                if (hasMultipleResolvers && !uiState.isSlipstreamBased && !uiState.isSoarBased) {
                                    MultiResolverSettings(
                                        resolverMode = uiState.resolverMode,
                                        rrSpreadCount = uiState.rrSpreadCount,
                                        onResolverModeChange = { viewModel.updateResolverMode(it) },
                                        onSpreadCountChange = { viewModel.updateRrSpreadCount(it) }
                                    )
                                }
                            }

                            // Soar discovery / TCP settings (locked profiles)
                            if (uiState.isSoarBased) {
                                SoarSettings(
                                    discovery = uiState.soarDiscovery,
                                    country = uiState.soarCountry,
                                    discoveryList = uiState.soarDiscoveryList,
                                    customList = uiState.soarDiscoveryCustom,
                                    customListError = uiState.soarDiscoveryCustomError,
                                    customListHidden = uiState.soarDiscoveryCustomHidden,
                                    discoveryError = uiState.soarDiscoveryError,
                                    tcpMode = uiState.soarTcpMode,
                                    onDiscoveryChange = { viewModel.updateSoarDiscovery(it) },
                                    onCountryChange = { viewModel.updateSoarCountry(it) },
                                    onDiscoveryListChange = { viewModel.updateSoarDiscoveryList(it) },
                                    onCustomListChange = { viewModel.updateSoarDiscoveryCustom(it) },
                                    onTcpModeChange = { viewModel.updateSoarTcpMode(it) }
                                )
                            }

                            // DNS Query Size (locked profiles, not for VayDNS — it uses QNAME length instead).
                            // Hidden when Auto is on.
                            if (uiState.isDnsttOrNoizOrVaydnsBased && !uiState.isVaydnsBased && !uiState.dnsAutoTune) {
                                var showMtuDialogLocked by remember { mutableStateOf(false) }
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showMtuDialogLocked = true }
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_dns_query_size),
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = if (uiState.dnsPayloadSize == 0) tr(R.string.edit_profile_screen_full_capacity_fastest)
                                                   else tr(R.string.edit_profile_screen_bytes_per_query, uiState.dnsPayloadSize),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (showMtuDialogLocked) {
                                    val mtuPresetsLocked = listOf(
                                        0 to tr(R.string.edit_profile_screen_full_capacity_fastest_largest_queries),
                                        100 to tr(R.string.edit_profile_screen_large_good_balance),
                                        80 to tr(R.string.edit_profile_screen_medium_less_conspicuous),
                                        60 to tr(R.string.edit_profile_screen_small_stealthier_slower),
                                        50 to tr(R.string.edit_profile_screen_minimum_most_stealthy_slowest)
                                    )
                                    val isCustomLocked = mtuPresetsLocked.none { it.first == uiState.dnsPayloadSize }
                                    var customMtuTextLocked by remember { mutableStateOf(if (isCustomLocked) uiState.dnsPayloadSize.toString() else "") }
                                    var useCustomLocked by remember { mutableStateOf(isCustomLocked) }
                                    AlertDialog(
                                        onDismissRequest = { showMtuDialogLocked = false },
                                        title = { Text(tr(R.string.edit_profile_screen_dns_query_size)) },
                                        text = {
                                            Column {
                                                Text(
                                                    text = tr(R.string.edit_profile_screen_bytes_of_data_per_dns_query),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(bottom = 12.dp)
                                                )
                                                mtuPresetsLocked.forEach { (size, desc) ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable {
                                                                useCustomLocked = false
                                                                viewModel.updateDnsPayloadSize(size)
                                                                showMtuDialogLocked = false
                                                            }
                                                            .padding(vertical = 10.dp, horizontal = 8.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        RadioButton(
                                                            selected = !useCustomLocked && uiState.dnsPayloadSize == size,
                                                            onClick = {
                                                                useCustomLocked = false
                                                                viewModel.updateDnsPayloadSize(size)
                                                                showMtuDialogLocked = false
                                                            }
                                                        )
                                                        Column(modifier = Modifier.padding(start = 8.dp)) {
                                                            Text(text = if (size == 0) tr(R.string.edit_profile_screen_full) else "$size")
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
                                                        .clickable { useCustomLocked = true }
                                                        .padding(vertical = 10.dp, horizontal = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    RadioButton(
                                                        selected = useCustomLocked,
                                                        onClick = { useCustomLocked = true }
                                                    )
                                                    OutlinedTextField(
                                                        value = customMtuTextLocked,
                                                        onValueChange = { customMtuTextLocked = it.filter { c -> c.isDigit() }.take(3) },
                                                        enabled = useCustomLocked,
                                                        label = { Text(tr(R.string.edit_profile_screen_custom)) },
                                                        placeholder = { Text("50–120") },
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
                                            if (useCustomLocked) {
                                                TextButton(
                                                    onClick = {
                                                        val value = customMtuTextLocked.toIntOrNull()
                                                        if (value != null && value in 50..120) {
                                                            viewModel.updateDnsPayloadSize(value)
                                                            showMtuDialogLocked = false
                                                        }
                                                    }
                                                ) {
                                                    Text(tr(R.string.edit_profile_screen_apply))
                                                }
                                            }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { showMtuDialogLocked = false }) {
                                                Text(tr(R.string.edit_profile_screen_cancel))
                                            }
                                        }
                                    )
                                }
                            }

                            // Auto toggle for DNSTT/NoizDNS (locked) — sits below DNS Query Size.
                            // Hidden when Authoritative is on (probe would be a no-op).
                            if (uiState.isDnsttOrNoizBased && !uiState.dnsttAuthoritative) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_auto_tune),
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = tr(R.string.edit_profile_screen_probe_resolver_at_connect_time_to),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = uiState.dnsAutoTune,
                                        onCheckedChange = { viewModel.updateDnsAutoTune(it) }
                                    )
                                }
                            }

                            // Stealth mode (locked profiles, NoizDNS only)
                            if (uiState.isNoizdnsBased) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_stealth_mode),
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = tr(R.string.edit_profile_screen_slower_speed_harder_to_detect),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = uiState.noizdnsStealth,
                                        onCheckedChange = { viewModel.updateNoizdnsStealth(it) }
                                    )
                                }
                                if (uiState.noizdnsStealth && !uiState.dnsttAuthoritative) {
                                    Text(
                                        text = tr(R.string.edit_profile_screen_internet_speed_will_be_reduced),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }

                            // VayDNS settings (locked profiles)
                            if (uiState.isVaydnsBased) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                                // Response Record Type selector
                                Text(
                                    text = tr(R.string.edit_profile_screen_response_record_type),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                                Text(
                                    text = tr(R.string.edit_profile_screen_must_match_the_server_configuration_try),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf("txt", "cname", "a", "aaaa", "mx", "ns", "srv", "null", "caa").forEach { type ->
                                        if (uiState.vaydnsRecordType == type) {
                                            Button(onClick = { }) {
                                                Text(type.uppercase())
                                            }
                                        } else {
                                            OutlinedButton(onClick = { viewModel.updateVaydnsRecordType(type) }) {
                                                Text(type.uppercase())
                                            }
                                        }
                                    }
                                }

                                // Auto toggle (locked, VayDNS) — sits below Record Type.
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_auto_tune),
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = tr(R.string.edit_profile_screen_probe_resolver_at_connect_time_to_2),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = uiState.dnsAutoTune,
                                        onCheckedChange = { viewModel.updateDnsAutoTune(it) }
                                    )
                                }

                                // QNAME Length — hidden when Auto is on.
                                var showQnameDialogLocked by remember { mutableStateOf(false) }
                                if (!uiState.dnsAutoTune) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showQnameDialogLocked = true }
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_query_length),
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = tr(R.string.edit_profile_screen_bytes, uiState.vaydnsMaxQnameLen) + when {
                                                uiState.vaydnsMaxQnameLen <= 80 -> tr(R.string.edit_profile_screen_stealthy)
                                                uiState.vaydnsMaxQnameLen <= 120 -> tr(R.string.edit_profile_screen_balanced)
                                                uiState.vaydnsMaxQnameLen <= 180 -> tr(R.string.edit_profile_screen_fast)
                                                else -> tr(R.string.edit_profile_screen_maximum)
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        Icons.Default.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (showQnameDialogLocked) {
                                    val minQname = 60
                                    val maxQname = 253
                                    val midQname = 101
                                    fun toSlider(qname: Int): Float {
                                        val clamped = qname.coerceIn(minQname, maxQname)
                                        return if (clamped <= midQname) {
                                            (clamped - minQname).toFloat() / (midQname - minQname) * 0.5f
                                        } else {
                                            0.5f + (clamped - midQname).toFloat() / (maxQname - midQname) * 0.5f
                                        }
                                    }
                                    fun fromSlider(value: Float): Int = if (value <= 0.5f) {
                                        (minQname + (value / 0.5f) * (midQname - minQname)).roundToInt()
                                    } else {
                                        (midQname + ((value - 0.5f) / 0.5f) * (maxQname - midQname)).roundToInt()
                                    }
                                    var sliderValue by remember { mutableStateOf(toSlider(uiState.vaydnsMaxQnameLen)) }
                                    val displayValue = fromSlider(sliderValue)
                                    var customText by remember { mutableStateOf("") }
                                    var customError by remember { mutableStateOf(false) }
                                    AlertDialog(
                                        onDismissRequest = { showQnameDialogLocked = false },
                                        title = { Text(tr(R.string.edit_profile_screen_query_length)) },
                                        text = {
                                            Column {
                                                Text(
                                                    text = tr(R.string.edit_profile_screen_bytes, displayValue),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    modifier = Modifier.fillMaxWidth(),
                                                    textAlign = TextAlign.Center
                                                )
                                                Slider(
                                                    value = sliderValue,
                                                    onValueChange = { sliderValue = it; customText = ""; customError = false },
                                                    valueRange = 0f..1f,
                                                    steps = 19,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(tr(R.string.edit_profile_screen_60_stealthy), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                                                    Text(tr(R.string.edit_profile_screen_101_default), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                                                    Text(tr(R.string.edit_profile_screen_253_fastest), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                                                }
                                                Spacer(modifier = Modifier.height(12.dp))
                                                OutlinedTextField(
                                                    value = customText,
                                                    onValueChange = { text ->
                                                        customText = text
                                                        val v = text.toIntOrNull()
                                                        if (v != null && v in minQname..maxQname) {
                                                            sliderValue = toSlider(v)
                                                            customError = false
                                                        } else {
                                                            customError = text.isNotEmpty()
                                                        }
                                                    },
                                                    label = { Text(tr(R.string.edit_profile_screen_custom_value)) },
                                                    placeholder = { Text("$minQname–$maxQname") },
                                                    isError = customError,
                                                    supportingText = if (customError) {{ Text(tr(R.string.edit_profile_screen_must_be, minQname, maxQname)) }} else null,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    singleLine = true,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        },
                                        confirmButton = {
                                            TextButton(onClick = {
                                                val custom = customText.toIntOrNull()
                                                val finalValue = if (custom != null && custom in minQname..maxQname) custom else displayValue
                                                viewModel.updateVaydnsMaxQnameLen(finalValue)
                                                showQnameDialogLocked = false
                                            }) { Text(tr(R.string.edit_profile_screen_apply)) }
                                        },
                                        dismissButton = {
                                            Row {
                                                if (displayValue != midQname) {
                                                    TextButton(onClick = {
                                                        sliderValue = 0.5f; customText = ""; customError = false
                                                        viewModel.updateVaydnsMaxQnameLen(midQname)
                                                        showQnameDialogLocked = false
                                                    }) { Text(tr(R.string.edit_profile_screen_reset)) }
                                                }
                                                TextButton(onClick = { showQnameDialogLocked = false }) { Text(tr(R.string.edit_profile_screen_cancel)) }
                                            }
                                        }
                                    )
                                }
                                } // end if (!uiState.dnsAutoTune)

                                // Rate limit — hidden when Auto is on.
                                if (!uiState.dnsAutoTune) {
                                    OutlinedTextField(
                                        value = uiState.vaydnsRps,
                                        onValueChange = { viewModel.updateVaydnsRps(it.filter { c -> c.isDigit() || c == '.' }.take(6)) },
                                        label = { Text(tr(R.string.edit_profile_screen_query_rate_limit_q_s)) },
                                        supportingText = { Text(tr(R.string.edit_profile_screen_max_dns_queries_per_second_0)) },
                                        modifier = Modifier.fillMaxWidth(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true
                                    )
                                }

                                // Advanced settings (hidden by default)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { viewModel.toggleVaydnsAdvanced() }
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = tr(R.string.edit_profile_screen_advanced),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Icon(
                                        Icons.Default.KeyboardArrowRight,
                                        contentDescription = if (uiState.vaydnsAdvancedExpanded) tr(R.string.edit_profile_screen_collapse) else tr(R.string.edit_profile_screen_expand),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.rotate(if (uiState.vaydnsAdvancedExpanded) 90f else 0f)
                                    )
                                }

                                AnimatedVisibility(visible = uiState.vaydnsAdvancedExpanded) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_only_change_these_if_you_know),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                        OutlinedTextField(
                                            value = uiState.vaydnsIdleTimeout,
                                            onValueChange = { viewModel.updateVaydnsIdleTimeout(it.filter { c -> c.isDigit() }.take(4)) },
                                            label = { Text(tr(R.string.edit_profile_screen_idle_timeout_seconds)) },
                                            placeholder = { Text(tr(R.string.edit_profile_screen_10_default)) },
                                            supportingText = { Text(tr(R.string.edit_profile_screen_session_idle_timeout)) },
                                            modifier = Modifier.fillMaxWidth(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = uiState.vaydnsKeepalive,
                                            onValueChange = { viewModel.updateVaydnsKeepalive(it.filter { c -> c.isDigit() }.take(4)) },
                                            label = { Text(tr(R.string.edit_profile_screen_keepalive_seconds)) },
                                            placeholder = { Text(tr(R.string.edit_profile_screen_2_default)) },
                                            supportingText = { Text(tr(R.string.edit_profile_screen_keepalive_interval)) },
                                            modifier = Modifier.fillMaxWidth(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = uiState.vaydnsUdpTimeout,
                                            onValueChange = { viewModel.updateVaydnsUdpTimeout(it.filter { c -> c.isDigit() }.take(5)) },
                                            label = { Text(tr(R.string.edit_profile_screen_udp_timeout_ms)) },
                                            placeholder = { Text(tr(R.string.edit_profile_screen_500_default)) },
                                            supportingText = { Text(tr(R.string.edit_profile_screen_per_query_udp_response_timeout_default)) },
                                            modifier = Modifier.fillMaxWidth(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = uiState.vaydnsMaxNumLabels,
                                            onValueChange = { viewModel.updateVaydnsMaxNumLabels(it.filter { c -> c.isDigit() }.take(2)) },
                                            label = { Text(tr(R.string.edit_profile_screen_max_labels)) },
                                            placeholder = { Text("unlimited") },
                                            supportingText = { Text(tr(R.string.edit_profile_screen_max_data_labels_in_query_name)) },
                                            modifier = Modifier.fillMaxWidth(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true
                                        )
                                        OutlinedTextField(
                                            value = uiState.vaydnsClientIdSize,
                                            onValueChange = { viewModel.updateVaydnsClientIdSize(it.filter { c -> c.isDigit() }.take(2)) },
                                            label = { Text(tr(R.string.edit_profile_screen_client_id_size_bytes)) },
                                            placeholder = { Text(tr(R.string.edit_profile_screen_2_default)) },
                                            supportingText = { Text(tr(R.string.edit_profile_screen_clientid_length_on_the_wire_must)) },
                                            modifier = Modifier.fillMaxWidth(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true
                                        )
                                    }
                                }
                            }
                    }
                }

                // Credentials section — editable username and password (masked)
                val showSshCreds = uiState.useSsh && uiState.sshAuthType == SshAuthType.PASSWORD
                val showSocksCreds = uiState.isSocks5 ||
                        (uiState.showConnectionMethod && !uiState.useSsh && !uiState.isNaiveBased && !uiState.isSoarBased)
                val showNaiveCreds = uiState.isNaiveBased
                if (showSshCreds || showSocksCreds || showNaiveCreds) {
                    Text(
                        text = tr(R.string.edit_profile_screen_credentials),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        text = tr(R.string.edit_profile_screen_you_can_change_the_username_and),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {

                            if (showSocksCreds) {
                                OutlinedTextField(
                                    value = uiState.socksUsername,
                                    onValueChange = { viewModel.updateSocksUsername(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_socks5_username)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                var lockedSocksPasswordVisible by remember { mutableStateOf(false) }
                                OutlinedTextField(
                                    value = uiState.socksPassword,
                                    onValueChange = { viewModel.updateSocksPassword(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_socks5_password)) },
                                    visualTransformation = if (lockedSocksPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { lockedSocksPasswordVisible = !lockedSocksPasswordVisible }) {
                                            Text(
                                                text = if (lockedSocksPasswordVisible) tr(R.string.edit_profile_screen_hide) else tr(R.string.edit_profile_screen_show),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }

                            if (showNaiveCreds) {
                                OutlinedTextField(
                                    value = uiState.naiveUsername,
                                    onValueChange = { viewModel.updateNaiveUsername(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_proxy_username)) },
                                    isError = uiState.naiveUsernameError != null,
                                    supportingText = uiState.naiveUsernameError?.let { { Text(it) } },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = uiState.naivePassword,
                                    onValueChange = { viewModel.updateNaivePassword(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_proxy_password)) },
                                    visualTransformation = PasswordVisualTransformation(),
                                    isError = uiState.naivePasswordError != null,
                                    supportingText = uiState.naivePasswordError?.let { { Text(it) } },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }

                            if (showSshCreds) {
                                OutlinedTextField(
                                    value = uiState.sshUsername,
                                    onValueChange = { viewModel.updateSshUsername(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_ssh_username)) },
                                    isError = uiState.sshUsernameError != null,
                                    supportingText = uiState.sshUsernameError?.let { { Text(it) } },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                var lockedSshPasswordVisible by remember { mutableStateOf(false) }
                                OutlinedTextField(
                                    value = uiState.sshPassword,
                                    onValueChange = { viewModel.updateSshPassword(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_ssh_password)) },
                                    visualTransformation = if (lockedSshPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { lockedSshPasswordVisible = !lockedSshPasswordVisible }) {
                                            Text(
                                                text = if (lockedSshPasswordVisible) tr(R.string.edit_profile_screen_hide) else tr(R.string.edit_profile_screen_show),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    },
                                    isError = uiState.sshPasswordError != null,
                                    supportingText = uiState.sshPasswordError?.let { { Text(it) } },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                            }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Unlock button
                OutlinedButton(
                    onClick = {
                        unlockPassword = ""
                        unlockError = false
                        showUnlockDialog = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Icon(
                        imageVector = Icons.Default.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(tr(R.string.edit_profile_screen_unlock_profile))
                }
            }

            // Unlock dialog
            if (showUnlockDialog) {
                AlertDialog(
                    onDismissRequest = { showUnlockDialog = false },
                    title = { Text(tr(R.string.edit_profile_screen_unlock_profile_2)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr(R.string.edit_profile_screen_enter_the_admin_password_to_permanently))
                            OutlinedTextField(
                                value = unlockPassword,
                                onValueChange = {
                                    unlockPassword = it
                                    unlockError = false
                                },
                                label = { Text(tr(R.string.edit_profile_screen_password)) },
                                visualTransformation = PasswordVisualTransformation(),
                                isError = unlockError,
                                supportingText = if (unlockError) {
                                    { Text(tr(R.string.edit_profile_screen_incorrect_password)) }
                                } else null,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.unlockProfile(unlockPassword) { success ->
                                    if (success) {
                                        showUnlockDialog = false
                                    } else {
                                        unlockError = true
                                    }
                                }
                            },
                            enabled = unlockPassword.isNotBlank()
                        ) { Text(tr(R.string.edit_profile_screen_unlock)) }
                    },
                    dismissButton = {
                        TextButton(onClick = { showUnlockDialog = false }) { Text(tr(R.string.edit_profile_screen_cancel)) }
                    }
                )
            }
        } else if (uiState.isCoreLink) {
            CoreLinkEditor(uiState, viewModel, paddingValues, scrollState)
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .imePadding()
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Name
                OutlinedTextField(
                    value = uiState.name,
                    onValueChange = { viewModel.updateName(it) },
                    label = { Text(tr(R.string.edit_profile_screen_profile_name)) },
                    placeholder = { Text(tr(R.string.edit_profile_screen_my_vpn_server)) },
                    isError = uiState.nameError != null,
                    supportingText = uiState.nameError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Domain / SSH Server (hidden for DOH, Snowflake, SOCKS5, and VLESS profiles)
                if (!uiState.isDoh && !uiState.isSnowflake && !uiState.isSocks5 && !uiState.isVless) {
                    OutlinedTextField(
                        value = uiState.domain,
                        onValueChange = { viewModel.updateDomain(it) },
                        label = {
                            Text(
                                when {
                                    uiState.isSshOnly -> tr(R.string.edit_profile_screen_ssh_server)
                                    uiState.isNaiveBased -> tr(R.string.edit_profile_screen_server)
                                    else -> tr(R.string.edit_profile_screen_domain)
                                }
                            )
                        },
                        placeholder = {
                            Text(
                                when {
                                    uiState.isDnsttOrNoizOrVaydnsBased || uiState.isSoarBased -> "t.example.com"
                                    uiState.isSshOnly -> "ssh.example.com"
                                    uiState.isNaiveBased -> "proxy.example.com"
                                    else -> "vpn.example.com"
                                }
                            )
                        },
                        isError = uiState.domainError != null,
                        supportingText = {
                            Text(
                                uiState.domainError ?: when {
                                    uiState.isNoizdnsBased -> tr(R.string.edit_profile_screen_noizdns_tunnel_domain)
                                    uiState.isVaydnsBased -> tr(R.string.edit_profile_screen_vaydns_tunnel_domain)
                                    uiState.isSoarBased -> tr(R.string.edit_profile_screen_soar_tunnel_zone_delegated_to_the)
                                    uiState.isDnsttBased -> tr(R.string.edit_profile_screen_dnstt_tunnel_domain)
                                    uiState.isSlipstreamBased -> tr(R.string.edit_profile_screen_slipstream_tunnel_domain)
                                    uiState.isNaiveBased -> tr(R.string.edit_profile_screen_caddy_server_hostname)
                                    else -> tr(R.string.edit_profile_screen_ssh_server_hostname_or_ip)
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // SOCKS5 Proxy fields
                if (uiState.isSocks5) {
                    OutlinedTextField(
                        value = uiState.domain,
                        onValueChange = { viewModel.updateDomain(it) },
                        label = { Text(tr(R.string.edit_profile_screen_socks5_server)) },
                        placeholder = { Text("proxy.example.com") },
                        isError = uiState.domainError != null,
                        supportingText = { Text(uiState.domainError ?: tr(R.string.edit_profile_screen_remote_socks5_proxy_hostname_or_ip)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uiState.socks5ServerPort,
                        onValueChange = { viewModel.updateSocks5ServerPort(it) },
                        label = { Text(tr(R.string.edit_profile_screen_port)) },
                        placeholder = { Text("1080") },
                        isError = uiState.socks5ServerPortError != null,
                        supportingText = { Text(uiState.socks5ServerPortError ?: tr(R.string.edit_profile_screen_socks5_proxy_port)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uiState.socksUsername,
                        onValueChange = { viewModel.updateSocksUsername(it) },
                        label = { Text(tr(R.string.edit_profile_screen_username_optional)) },
                        placeholder = { Text("") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    var socks5PasswordVisible by remember { mutableStateOf(false) }
                    OutlinedTextField(
                        value = uiState.socksPassword,
                        onValueChange = { viewModel.updateSocksPassword(it) },
                        label = { Text(tr(R.string.edit_profile_screen_password_optional)) },
                        placeholder = { Text("") },
                        singleLine = true,
                        visualTransformation = if (socks5PasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { socks5PasswordVisible = !socks5PasswordVisible }) {
                                Text(
                                    text = if (socks5PasswordVisible) tr(R.string.edit_profile_screen_hide) else tr(R.string.edit_profile_screen_show),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // VLESS fields
                if (uiState.isVless) {
                    OutlinedTextField(
                        value = uiState.vlessUuid,
                        onValueChange = { viewModel.updateVlessUuid(it) },
                        label = { Text("UUID") },
                        placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx") },
                        isError = uiState.vlessUuidError != null,
                        supportingText = { Text(uiState.vlessUuidError ?: tr(R.string.edit_profile_screen_vless_user_id)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uiState.domain,
                        onValueChange = { viewModel.updateDomain(it) },
                        label = { Text(tr(R.string.edit_profile_screen_server_domain)) },
                        placeholder = { Text("your-domain.example.com") },
                        isError = uiState.domainError != null,
                        supportingText = { Text(uiState.domainError ?: tr(R.string.edit_profile_screen_your_domain_behind_cloudflare_used_as)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uiState.cdnIp,
                        onValueChange = { viewModel.updateCdnIp(it) },
                        label = { Text("CDN IP") },
                        placeholder = { Text("188.114.98.0") },
                        isError = uiState.cdnIpError != null,
                        supportingText = { Text(uiState.cdnIpError ?: tr(R.string.edit_profile_screen_cloudflare_clean_ip_address)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    // Security + Transport selector
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("tls" to "TLS", "none" to tr(R.string.edit_profile_screen_none)).forEach { (value, label) ->
                            FilterChip(
                                selected = uiState.vlessSecurity == value,
                                onClick = { viewModel.updateVlessSecurity(value) },
                                label = { Text(label) }
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.cdnPort,
                            onValueChange = { viewModel.updateCdnPort(it) },
                            label = { Text(tr(R.string.edit_profile_screen_cdn_port)) },
                            placeholder = { Text("443") },
                            isError = uiState.cdnPortError != null,
                            supportingText = { Text(uiState.cdnPortError ?: "") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = uiState.vlessWsPath,
                            onValueChange = { viewModel.updateVlessWsPath(it) },
                            label = { Text(tr(R.string.edit_profile_screen_ws_path)) },
                            placeholder = { Text("/") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // TLS DPI bypass options (only relevant when security=tls)
                    if (uiState.vlessSecurity == "tls") {
                        OutlinedTextField(
                            value = uiState.vlessSni,
                            onValueChange = { viewModel.updateVlessSni(it) },
                            label = { Text("TLS SNI") },
                            placeholder = { Text(tr(R.string.edit_profile_screen_leave_empty_to_use_ws_host)) },
                            supportingText = { Text(tr(R.string.edit_profile_screen_sent_in_the_tls_clienthello_must)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        // SNI Fragmentation section
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr(R.string.edit_profile_screen_sni_fragmentation), style = MaterialTheme.typography.bodyLarge)
                            Switch(
                                checked = uiState.sniFragmentEnabled,
                                onCheckedChange = { viewModel.updateSniFragmentEnabled(it) }
                            )
                        }

                        if (uiState.sniFragmentEnabled) {
                            // Strategies are ordered by effectiveness against modern
                            // reassembling DPIs — chunkier and reorder-based modes tend
                            // to outperform simple splits.
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "micro" to "Micro ★★",
                                    "multi" to "Multi ★",
                                    "disorder" to "Disorder ★",
                                    "fake" to "Fake",
                                    "sni_split" to "SNI Split",
                                    "half" to "Half"
                                ).forEach { (value, label) ->
                                    FilterChip(
                                        selected = uiState.sniFragmentStrategy == value,
                                        onClick = { viewModel.updateSniFragmentStrategy(value) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            Text(
                                text = tr(R.string.edit_profile_screen_strongest_1_byte_per_tls_record),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = uiState.sniFragmentDelayMs,
                                onValueChange = { viewModel.updateSniFragmentDelayMs(it) },
                                label = { Text(tr(R.string.edit_profile_screen_fragment_delay_ms)) },
                                placeholder = { Text("300") },
                                supportingText = { Text(tr(R.string.edit_profile_screen_delay_between_tls_fragments_100ms_works)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (uiState.sniFragmentStrategy == "fake" || uiState.sniFragmentStrategy == "disorder") {
                                OutlinedTextField(
                                    value = uiState.sniSpoofTtl,
                                    onValueChange = { viewModel.updateSniSpoofTtl(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_decoy_ttl_hops)) },
                                    placeholder = { Text("8") },
                                    supportingText = { Text(tr(R.string.edit_profile_screen_decoy_packet_must_die_between_local)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (uiState.sniFragmentStrategy == "fake") {
                                OutlinedTextField(
                                    value = uiState.fakeDecoyHost,
                                    onValueChange = { viewModel.updateFakeDecoyHost(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_decoy_hostname)) },
                                    placeholder = { Text("www.google.com") },
                                    supportingText = { Text(tr(R.string.edit_profile_screen_sni_written_into_the_decoy_clienthello)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            OutlinedTextField(
                                value = uiState.tcpMaxSeg,
                                onValueChange = { viewModel.updateTcpMaxSeg(it) },
                                label = { Text(tr(R.string.edit_profile_screen_force_tcp_mss_advanced)) },
                                placeholder = { Text("0") },
                                supportingText = { Text(tr(R.string.edit_profile_screen_cap_outgoing_tcp_segment_size_so)) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // ClientHello padding
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tr(R.string.edit_profile_screen_clienthello_padding), style = MaterialTheme.typography.bodyLarge)
                                Text(tr(R.string.edit_profile_screen_micro_fragment_each_byte_into_its), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                checked = uiState.chPaddingEnabled,
                                onCheckedChange = { viewModel.updateChPaddingEnabled(it) }
                            )
                        }

                        // Header obfuscation (only for WS transport)
                        if (uiState.vlessTransport == "ws") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr(R.string.edit_profile_screen_header_obfuscation), style = MaterialTheme.typography.bodyLarge)
                                    Text(tr(R.string.edit_profile_screen_add_browser_headers_and_randomize_order), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = uiState.wsHeaderObfuscation,
                                    onCheckedChange = { viewModel.updateWsHeaderObfuscation(it) }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr(R.string.edit_profile_screen_cover_traffic), style = MaterialTheme.typography.bodyLarge)
                                    Text(tr(R.string.edit_profile_screen_send_random_ws_pings_to_mask), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = uiState.wsPaddingEnabled,
                                    onCheckedChange = { viewModel.updateWsPaddingEnabled(it) }
                                )
                            }
                        }
                    }
                }

                // DoH Server URL (shown for DOH profiles)
                if (uiState.isDoh) {
                    DohServerSelector(
                        dohUrl = uiState.dohUrl,
                        dohUrlError = uiState.dohUrlError,
                        onUrlChange = { viewModel.updateDohUrl(it) },
                        onPresetSelected = { viewModel.selectDohPreset(it) },
                        onTestServers = { scope -> viewModel.testDohServers(scope) },
                        customDohUrls = uiState.customDohUrls,
                        onCustomDohUrlsChange = { viewModel.updateCustomDohUrls(it) }
                    )

                    // DoH warning
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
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
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = tr(R.string.edit_profile_screen_dns_only_encryption),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = tr(R.string.edit_profile_screen_doh_encrypts_dns_queries_only_your),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }

                // NaiveProxy fields (shown for NAIVE and NAIVE_SSH)
                if (uiState.isNaiveBased) {
                    OutlinedTextField(
                        value = uiState.naivePort,
                        onValueChange = { viewModel.updateNaivePort(it) },
                        label = { Text(tr(R.string.edit_profile_screen_server_port)) },
                        placeholder = { Text("443") },
                        isError = uiState.naivePortError != null,
                        supportingText = uiState.naivePortError?.let { { Text(it) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uiState.naiveUsername,
                        onValueChange = { viewModel.updateNaiveUsername(it) },
                        label = { Text(tr(R.string.edit_profile_screen_proxy_username)) },
                        placeholder = { Text(tr(R.string.edit_profile_screen_http_proxy_auth_username)) },
                        isError = uiState.naiveUsernameError != null,
                        supportingText = uiState.naiveUsernameError?.let { { Text(it) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uiState.naivePassword,
                        onValueChange = { viewModel.updateNaivePassword(it) },
                        label = { Text(tr(R.string.edit_profile_screen_proxy_password)) },
                        placeholder = { Text(tr(R.string.edit_profile_screen_http_proxy_auth_password)) },
                        isError = uiState.naivePasswordError != null,
                        supportingText = uiState.naivePasswordError?.let { { Text(it) } },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // SSH Port (shown only for SSH-only, near domain)
                if (uiState.isSshOnly) {
                    OutlinedTextField(
                        value = uiState.sshPort,
                        onValueChange = { viewModel.updateSshPort(it) },
                        label = { Text(tr(R.string.edit_profile_screen_ssh_port)) },
                        placeholder = { Text("22") },
                        isError = uiState.sshPortError != null,
                        supportingText = uiState.sshPortError?.let { { Text(it) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Soar Public Key (Ed25519, base64 from `soar-server pubkey`)
                if (uiState.isSoarBased) {
                    OutlinedTextField(
                        value = uiState.dnsttPublicKey,
                        onValueChange = { viewModel.updateDnsttPublicKey(it) },
                        label = { Text(tr(R.string.edit_profile_screen_public_key)) },
                        placeholder = { Text(tr(R.string.edit_profile_screen_server_s_ed25519_public_key_base64)) },
                        isError = uiState.dnsttPublicKeyError != null,
                        supportingText = {
                            Text(uiState.dnsttPublicKeyError ?: tr(R.string.edit_profile_screen_output_of_soar_server_pubkey_on))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // DNSTT Public Key
                if (uiState.isDnsttOrNoizOrVaydnsBased) {
                    OutlinedTextField(
                        value = uiState.dnsttPublicKey,
                        onValueChange = { viewModel.updateDnsttPublicKey(it) },
                        label = { Text(tr(R.string.edit_profile_screen_public_key)) },
                        placeholder = { Text(tr(R.string.edit_profile_screen_server_s_noise_public_key_hex)) },
                        isError = uiState.dnsttPublicKeyError != null,
                        supportingText = {
                            Text(uiState.dnsttPublicKeyError ?: tr(R.string.edit_profile_screen_server_s_noise_protocol_public_key))
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // DNS Transport selector (DNSTT-based profiles only)
                if (uiState.isDnsttOrNoizOrVaydnsBased) {
                    Text(
                        text = tr(R.string.edit_profile_screen_dns_transport),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DnsTransport.entries.forEach { transport ->
                            if (uiState.dnsTransport == transport) {
                                Button(
                                    onClick = { },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(transport.displayName)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { viewModel.updateDnsTransport(transport) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(transport.displayName)
                                }
                            }
                        }
                    }
                }

                // DoH URL for DNSTT with DoH transport
                if (uiState.isDnsttOrNoizOrVaydnsBased && uiState.dnsTransport == DnsTransport.DOH) {
                    DohServerSelector(
                        dohUrl = uiState.dohUrl,
                        dohUrlError = uiState.dohUrlError,
                        onUrlChange = { viewModel.updateDohUrl(it) },
                        onPresetSelected = { viewModel.selectDohPreset(it) },
                        onTestServers = { scope -> viewModel.testDohServers(scope) },
                        customDohUrls = uiState.customDohUrls,
                        onCustomDohUrlsChange = { viewModel.updateCustomDohUrls(it) }
                    )
                }

                // DNS Resolver
                val showResolvers = !uiState.isSshOnly && !uiState.isDoh && !uiState.isSnowflake && !uiState.isNaiveBased &&
                        !uiState.isSocks5 && !uiState.isVless && !(uiState.isDnsttOrNoizOrVaydnsBased && uiState.dnsTransport == DnsTransport.DOH)
                if (showResolvers) {
                    if (globalResolverEnabled) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                        ) {
                            Text(
                                text = tr(R.string.edit_profile_screen_global_dns_resolver_override_is_active),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    if (uiState.resolversHidden) {
                        val resolverCount = uiState.defaultResolversList.size
                        Text(
                            text = if (resolverCount > 0) tr(R.string.edit_profile_screen_dns_resolver_resolver_hidden, resolverCount, if (resolverCount != 1) "s" else "")
                                   else tr(R.string.edit_profile_screen_dns_resolver_default_hidden),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = tr(R.string.edit_profile_screen_use_custom_resolver),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Switch(
                                checked = uiState.useCustomResolver,
                                onCheckedChange = { viewModel.updateUseCustomResolver(it) }
                            )
                        }
                        if (uiState.useCustomResolver) {
                            val isDoT = uiState.isDnsttOrNoizOrVaydnsBased && uiState.dnsTransport == DnsTransport.DOT
                            OutlinedTextField(
                                value = uiState.resolvers,
                                onValueChange = { viewModel.updateResolvers(it) },
                                label = { Text(tr(R.string.edit_profile_screen_dns_resolver)) },
                                placeholder = { Text(if (isDoT) tr(R.string.edit_profile_screen_e_g_dns_google_853) else "e.g. 8.8.8.8:53") },
                                isError = uiState.resolversError != null,
                                supportingText = {
                                    Text(uiState.resolversError ?: if (isDoT) tr(R.string.edit_profile_screen_ip_or_domain_host_853) else tr(R.string.edit_profile_screen_ip_or_domain_host_port))
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { viewModel.autoDetectResolver() },
                                        enabled = !uiState.isAutoDetecting
                                    ) {
                                        if (uiState.isAutoDetecting) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Text(
                                                text = tr(R.string.edit_profile_screen_local),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (onNavigateToScanner != null) {
                                Button(
                                    onClick = { viewModel.saveForScanner() },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr(R.string.edit_profile_screen_scan_for_working_resolvers))
                                }
                            }
                        }
                    } else {
                        val isDoT = uiState.isDnsttOrNoizOrVaydnsBased && uiState.dnsTransport == DnsTransport.DOT
                        OutlinedTextField(
                            value = uiState.resolvers,
                            onValueChange = { viewModel.updateResolvers(it) },
                            label = { Text(tr(R.string.edit_profile_screen_dns_resolver)) },
                            placeholder = { Text(if (isDoT) tr(R.string.edit_profile_screen_e_g_dns_google_853) else "e.g. 8.8.8.8:53") },
                            isError = uiState.resolversError != null,
                            supportingText = {
                                Text(uiState.resolversError ?: if (isDoT) tr(R.string.edit_profile_screen_ip_or_domain_host_853) else tr(R.string.edit_profile_screen_ip_or_domain_host_port))
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { viewModel.autoDetectResolver() },
                                    enabled = !uiState.isAutoDetecting
                                ) {
                                    if (uiState.isAutoDetecting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_local),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (onNavigateToScanner != null) {
                            Button(
                                onClick = { viewModel.saveForScanner() },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(tr(R.string.edit_profile_screen_scan_for_working_resolvers))
                            }
                        }
                    }
                    // Multi-resolver mode (only shown when 2+ resolvers, not for slipstream which uses QUIC multipath)
                    if (uiState.resolvers.contains(",") && !uiState.isSlipstreamBased && !uiState.isSoarBased) {
                        MultiResolverSettings(
                            resolverMode = uiState.resolverMode,
                            rrSpreadCount = uiState.rrSpreadCount,
                            onResolverModeChange = { viewModel.updateResolverMode(it) },
                            onSpreadCountChange = { viewModel.updateRrSpreadCount(it) }
                        )
                    }

                }

                // Soar-specific settings
                if (uiState.isSoarBased) {
                    SoarSettings(
                        discovery = uiState.soarDiscovery,
                        country = uiState.soarCountry,
                        discoveryList = uiState.soarDiscoveryList,
                        customList = uiState.soarDiscoveryCustom,
                        customListError = uiState.soarDiscoveryCustomError,
                        customListHidden = false,
                        discoveryError = uiState.soarDiscoveryError,
                        tcpMode = uiState.soarTcpMode,
                        onDiscoveryChange = { viewModel.updateSoarDiscovery(it) },
                        onCountryChange = { viewModel.updateSoarCountry(it) },
                        onDiscoveryListChange = { viewModel.updateSoarDiscoveryList(it) },
                        onCustomListChange = { viewModel.updateSoarDiscoveryCustom(it) },
                        onTcpModeChange = { viewModel.updateSoarTcpMode(it) }
                    )
                }

                // Authoritative Mode toggle (DNSTT/NoizDNS only — VayDNS has no authoritative mode)
                if (uiState.isDnsttOrNoizBased) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(R.string.edit_profile_screen_authoritative_mode),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = tr(R.string.edit_profile_screen_aggressive_query_rate_for_faster_speeds),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.dnsttAuthoritative,
                            onCheckedChange = { viewModel.updateDnsttAuthoritative(it) }
                        )
                    }
                    if (uiState.dnsttAuthoritative) {
                        Text(
                            text = tr(R.string.edit_profile_screen_only_use_when_the_dns_resolver),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                }

                // VayDNS-specific settings
                if (uiState.isVaydnsBased) {
                    // Response Record Type selector
                    Text(
                        text = tr(R.string.edit_profile_screen_response_record_type),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        text = tr(R.string.edit_profile_screen_must_match_the_server_configuration_try),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("txt", "cname", "a", "aaaa", "mx", "ns", "srv", "null", "caa").forEach { type ->
                            if (uiState.vaydnsRecordType == type) {
                                Button(onClick = { }) {
                                    Text(type.uppercase())
                                }
                            } else {
                                OutlinedButton(onClick = { viewModel.updateVaydnsRecordType(type) }) {
                                    Text(type.uppercase())
                                }
                            }
                        }
                    }
                }

                // Auto-tune DNS query parameters (DNSTT/NoizDNS/VayDNS).
                // Hidden when Authoritative is on — probe would be a no-op there.
                val autoToggleVisible = uiState.isDnsttOrNoizOrVaydnsBased &&
                    !(uiState.isDnsttOrNoizBased && uiState.dnsttAuthoritative)
                if (autoToggleVisible) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(R.string.edit_profile_screen_auto_tune),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = if (uiState.isVaydnsBased)
                                    tr(R.string.edit_profile_screen_probe_resolver_at_connect_time_to_2)
                                else
                                    tr(R.string.edit_profile_screen_probe_resolver_at_connect_time_to),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.dnsAutoTune,
                            onCheckedChange = { viewModel.updateDnsAutoTune(it) }
                        )
                    }
                }

                // VayDNS: QNAME length slider (controls query size on the wire).
                // Hidden when Auto is on — value is probed at connect time.
                if (uiState.isVaydnsBased && !uiState.dnsAutoTune) {
                    var showQnameDialog by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showQnameDialog = true }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(R.string.edit_profile_screen_query_length),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = tr(R.string.edit_profile_screen_bytes, uiState.vaydnsMaxQnameLen) + when {
                                    uiState.vaydnsMaxQnameLen <= 80 -> tr(R.string.edit_profile_screen_stealthy)
                                    uiState.vaydnsMaxQnameLen <= 120 -> tr(R.string.edit_profile_screen_balanced)
                                    uiState.vaydnsMaxQnameLen <= 180 -> tr(R.string.edit_profile_screen_fast)
                                    else -> tr(R.string.edit_profile_screen_maximum)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Default.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (showQnameDialog) {
                        val minQname = 60
                        val maxQname = 253
                        val midQname = 101
                        // Non-linear slider: 0..1 with midQname (101) at center (0.5)
                        fun toSlider(qname: Int): Float {
                            val clamped = qname.coerceIn(minQname, maxQname)
                            return if (clamped <= midQname) {
                                (clamped - minQname).toFloat() / (midQname - minQname) * 0.5f
                            } else {
                                0.5f + (clamped - midQname).toFloat() / (maxQname - midQname) * 0.5f
                            }
                        }
                        fun fromSlider(value: Float): Int = if (value <= 0.5f) {
                            (minQname + (value / 0.5f) * (midQname - minQname)).roundToInt()
                        } else {
                            (midQname + ((value - 0.5f) / 0.5f) * (maxQname - midQname)).roundToInt()
                        }
                        var sliderValue by remember { mutableStateOf(toSlider(uiState.vaydnsMaxQnameLen)) }
                        val displayValue = fromSlider(sliderValue)
                        var customText by remember { mutableStateOf("") }
                        var customError by remember { mutableStateOf(false) }
                        AlertDialog(
                            onDismissRequest = { showQnameDialog = false },
                            title = { Text(tr(R.string.edit_profile_screen_query_length)) },
                            text = {
                                Column {
                                    Text(
                                        text = tr(R.string.edit_profile_screen_controls_the_size_of_each_dns),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 12.dp)
                                    )
                                    Text(
                                        text = tr(R.string.edit_profile_screen_bytes, displayValue),
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                        textAlign = TextAlign.Center
                                    )
                                    Slider(
                                        value = sliderValue,
                                        onValueChange = {
                                            sliderValue = it
                                            customText = ""
                                            customError = false
                                        },
                                        valueRange = 0f..1f,
                                        steps = 19,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(tr(R.string.edit_profile_screen_60_stealthy), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                                        Text(tr(R.string.edit_profile_screen_101_default), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                                        Text(tr(R.string.edit_profile_screen_253_fastest), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    OutlinedTextField(
                                        value = customText,
                                        onValueChange = { text ->
                                            customText = text
                                            val v = text.toIntOrNull()
                                            if (v != null && v in minQname..maxQname) {
                                                sliderValue = toSlider(v)
                                                customError = false
                                            } else {
                                                customError = text.isNotEmpty()
                                            }
                                        },
                                        label = { Text(tr(R.string.edit_profile_screen_custom_value)) },
                                        placeholder = { Text("$minQname–$maxQname") },
                                        isError = customError,
                                        supportingText = if (customError) {{ Text(tr(R.string.edit_profile_screen_must_be, minQname, maxQname)) }} else null,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        val custom = customText.toIntOrNull()
                                        val finalValue = if (custom != null && custom in minQname..maxQname) custom else displayValue
                                        viewModel.updateVaydnsMaxQnameLen(finalValue)
                                        showQnameDialog = false
                                    }
                                ) {
                                    Text(tr(R.string.edit_profile_screen_apply))
                                }
                            },
                            dismissButton = {
                                Row {
                                    if (displayValue != midQname) {
                                        TextButton(onClick = {
                                            sliderValue = 0.5f
                                            customText = ""
                                            customError = false
                                            viewModel.updateVaydnsMaxQnameLen(midQname)
                                            showQnameDialog = false
                                        }) {
                                            Text(tr(R.string.edit_profile_screen_reset))
                                        }
                                    }
                                    TextButton(onClick = { showQnameDialog = false }) {
                                        Text(tr(R.string.edit_profile_screen_cancel))
                                    }
                                }
                            }
                        )
                    }
                }

                // VayDNS: Query rate limit. Hidden when Auto is on.
                if (uiState.isVaydnsBased && !uiState.dnsAutoTune) {
                    OutlinedTextField(
                        value = uiState.vaydnsRps,
                        onValueChange = { viewModel.updateVaydnsRps(it.filter { c -> c.isDigit() || c == '.' }.take(6)) },
                        label = { Text(tr(R.string.edit_profile_screen_query_rate_limit_q_s)) },
                        supportingText = { Text(tr(R.string.edit_profile_screen_max_dns_queries_per_second_0)) },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }

                // VayDNS: Advanced settings (hidden by default)
                if (uiState.isVaydnsBased) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { viewModel.toggleVaydnsAdvanced() }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr(R.string.edit_profile_screen_advanced),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Icon(
                            Icons.Default.KeyboardArrowRight,
                            contentDescription = if (uiState.vaydnsAdvancedExpanded) tr(R.string.edit_profile_screen_collapse) else tr(R.string.edit_profile_screen_expand),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.rotate(if (uiState.vaydnsAdvancedExpanded) 90f else 0f)
                        )
                    }

                    AnimatedVisibility(visible = uiState.vaydnsAdvancedExpanded) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = tr(R.string.edit_profile_screen_only_change_these_if_you_know),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            OutlinedTextField(
                                value = uiState.vaydnsIdleTimeout,
                                onValueChange = { viewModel.updateVaydnsIdleTimeout(it.filter { c -> c.isDigit() }.take(4)) },
                                label = { Text(tr(R.string.edit_profile_screen_idle_timeout_seconds)) },
                                placeholder = { Text(tr(R.string.edit_profile_screen_10_default)) },
                                supportingText = { Text(tr(R.string.edit_profile_screen_session_idle_timeout)) },
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = uiState.vaydnsKeepalive,
                                onValueChange = { viewModel.updateVaydnsKeepalive(it.filter { c -> c.isDigit() }.take(4)) },
                                label = { Text(tr(R.string.edit_profile_screen_keepalive_seconds)) },
                                placeholder = { Text(tr(R.string.edit_profile_screen_2_default)) },
                                supportingText = { Text(tr(R.string.edit_profile_screen_keepalive_interval)) },
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = uiState.vaydnsUdpTimeout,
                                onValueChange = { viewModel.updateVaydnsUdpTimeout(it.filter { c -> c.isDigit() }.take(5)) },
                                label = { Text(tr(R.string.edit_profile_screen_udp_timeout_ms)) },
                                placeholder = { Text(tr(R.string.edit_profile_screen_500_default)) },
                                supportingText = { Text(tr(R.string.edit_profile_screen_per_query_udp_response_timeout_default)) },
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = uiState.vaydnsMaxNumLabels,
                                onValueChange = { viewModel.updateVaydnsMaxNumLabels(it.filter { c -> c.isDigit() }.take(2)) },
                                label = { Text(tr(R.string.edit_profile_screen_max_labels)) },
                                placeholder = { Text("unlimited") },
                                supportingText = { Text(tr(R.string.edit_profile_screen_max_data_labels_in_query_name)) },
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = uiState.vaydnsClientIdSize,
                                onValueChange = { viewModel.updateVaydnsClientIdSize(it.filter { c -> c.isDigit() }.take(2)) },
                                label = { Text(tr(R.string.edit_profile_screen_client_id_size_bytes)) },
                                placeholder = { Text(tr(R.string.edit_profile_screen_2_default)) },
                                supportingText = { Text(tr(R.string.edit_profile_screen_clientid_length_on_the_wire_must)) },
                                modifier = Modifier.fillMaxWidth(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true
                            )
                        }
                    }
                }

                // DNS MTU selector (DNSTT/NoizDNS only). Hidden when Auto is on.
                if (uiState.isDnsttOrNoizBased && !uiState.dnsAutoTune) {
                    var showMtuDialog by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showMtuDialog = true }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(R.string.edit_profile_screen_dns_query_size),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = if (uiState.dnsPayloadSize == 0) tr(R.string.edit_profile_screen_full_capacity_fastest)
                                       else tr(R.string.edit_profile_screen_bytes_per_query, uiState.dnsPayloadSize),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            Icons.Default.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (showMtuDialog) {
                            // DNSTT/NoizDNS: preset list
                            val mtuPresets = listOf(
                                0 to tr(R.string.edit_profile_screen_full_capacity_fastest_largest_queries),
                                100 to tr(R.string.edit_profile_screen_large_good_balance),
                                80 to tr(R.string.edit_profile_screen_medium_less_conspicuous),
                                60 to tr(R.string.edit_profile_screen_small_stealthier_slower),
                                50 to tr(R.string.edit_profile_screen_minimum_most_stealthy_slowest)
                            )
                            val isCustom = mtuPresets.none { it.first == uiState.dnsPayloadSize }
                            var customMtuText by remember { mutableStateOf(if (isCustom) uiState.dnsPayloadSize.toString() else "") }
                            var useCustom by remember { mutableStateOf(isCustom) }
                            AlertDialog(
                                onDismissRequest = { showMtuDialog = false },
                                title = { Text(tr(R.string.edit_profile_screen_dns_query_size)) },
                                text = {
                                    Column {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_bytes_of_data_per_dns_query),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 12.dp)
                                        )
                                        mtuPresets.forEach { (size, desc) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        useCustom = false
                                                        viewModel.updateDnsPayloadSize(size)
                                                        showMtuDialog = false
                                                    }
                                                    .padding(vertical = 10.dp, horizontal = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                RadioButton(
                                                    selected = !useCustom && uiState.dnsPayloadSize == size,
                                                    onClick = {
                                                        useCustom = false
                                                        viewModel.updateDnsPayloadSize(size)
                                                        showMtuDialog = false
                                                    }
                                                )
                                                Column(modifier = Modifier.padding(start = 8.dp)) {
                                                    Text(text = if (size == 0) tr(R.string.edit_profile_screen_full) else "$size")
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
                                                .padding(vertical = 10.dp, horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            RadioButton(
                                                selected = useCustom,
                                                onClick = { useCustom = true }
                                            )
                                            OutlinedTextField(
                                                value = customMtuText,
                                                onValueChange = { customMtuText = it.filter { c -> c.isDigit() }.take(3) },
                                                enabled = useCustom,
                                                label = { Text(tr(R.string.edit_profile_screen_custom)) },
                                                placeholder = { Text("50–120") },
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
                                                if (value != null && value in 50..120) {
                                                    viewModel.updateDnsPayloadSize(value)
                                                    showMtuDialog = false
                                                }
                                            }
                                        ) {
                                            Text(tr(R.string.edit_profile_screen_apply))
                                        }
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showMtuDialog = false }) {
                                        Text(tr(R.string.edit_profile_screen_cancel))
                                    }
                                }
                            )
                    }
                }

                // NoizDNS stealth mode toggle
                if (uiState.isNoizdnsBased) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(R.string.edit_profile_screen_stealth_mode),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = tr(R.string.edit_profile_screen_slower_speed_harder_to_detect),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.noizdnsStealth,
                            onCheckedChange = { viewModel.updateNoizdnsStealth(it) }
                        )
                    }
                    if (uiState.noizdnsStealth && !uiState.dnsttAuthoritative) {
                        Text(
                            text = tr(R.string.edit_profile_screen_internet_speed_will_be_reduced_use),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                }

                // Snowflake / Tor bridge config
                if (uiState.isSnowflake) {
                    Text(
                        text = tr(R.string.edit_profile_screen_your_bridges),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    // "Not sure? Ask Tor" auto-detect button
                    OutlinedButton(
                        onClick = { viewModel.askTor() },
                        enabled = !uiState.isAskingTor,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (uiState.isAskingTor) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(tr(R.string.edit_profile_screen_detecting))
                        } else {
                            Text(tr(R.string.edit_profile_screen_auto_detect_best_bridge))
                        }
                    }
                    Text(
                        text = tr(R.string.edit_profile_screen_auto_detect_the_best_transport_for),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Bridge type selector — vertical radio list
                    val bridgeOptions = listOf(
                        TorBridgeType.SNOWFLAKE_AMP to Pair("Snowflake (AMP)", tr(R.string.edit_profile_screen_uses_google_amp_cache_for_rendezvous)),
                        TorBridgeType.DIRECT to Pair(tr(R.string.edit_profile_screen_direct), tr(R.string.edit_profile_screen_connect_directly_without_bridges_easiest)),
                        TorBridgeType.OBFS4 to Pair("obfs4 (built-in)", tr(R.string.edit_profile_screen_disguises_your_traffic_as_random_data)),
                        TorBridgeType.MEEK_AZURE to Pair("Meek (Azure)", tr(R.string.edit_profile_screen_disguises_your_traffic_as_cloud_service)),
                        TorBridgeType.SNOWFLAKE to Pair("Snowflake (built-in)", tr(R.string.edit_profile_screen_disguises_your_traffic_as_a_video)),
                        TorBridgeType.SMART to Pair("Smart Connect", tr(R.string.edit_profile_screen_automatically_tries_transports_until_one)),
                        TorBridgeType.CUSTOM to Pair(
                            tr(R.string.edit_profile_screen_manual_selection),
                            if (uiState.torBridgeLines.isNotBlank() && uiState.torBridgeType == TorBridgeType.CUSTOM) {
                                val count = uiState.torBridgeLines.lines().count { it.isNotBlank() }
                                tr(R.string.edit_profile_screen_bridge_added, count, if (count != 1) "s" else "")
                            } else {
                                tr(R.string.edit_profile_screen_enter_your_own_bridge_lines)
                            }
                        )
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        bridgeOptions.forEach { (type, labels) ->
                            val (title, description) = labels
                            Surface(
                                onClick = { viewModel.selectTorBridgeType(type) },
                                shape = MaterialTheme.shapes.small,
                                color = if (uiState.torBridgeType == type)
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                else
                                    MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = uiState.torBridgeType == type,
                                        onClick = { viewModel.selectTorBridgeType(type) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        Text(
                                            text = description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Bridge lines text field (Custom mode only)
                    if (uiState.torBridgeType == TorBridgeType.CUSTOM) {
                        OutlinedTextField(
                            value = uiState.torBridgeLines,
                            onValueChange = { viewModel.updateTorBridgeLines(it) },
                            label = { Text(tr(R.string.edit_profile_screen_bridge_lines)) },
                            placeholder = {
                                Text("obfs4 IP:PORT FINGERPRINT cert=... iat-mode=0")
                            },
                            isError = uiState.torBridgeLinesError != null,
                            supportingText = {
                                Text(
                                    uiState.torBridgeLinesError
                                        ?: tr(R.string.edit_profile_screen_supported_obfs4_webtunnel_meek_snowflake)
                                )
                            },
                            minLines = 3,
                            maxLines = 6,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Find more bridges section
                    Text(
                        text = tr(R.string.edit_profile_screen_find_more_bridges),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 16.dp)
                    )

                    Text(
                        text = tr(R.string.edit_profile_screen_since_bridge_addresses_aren_t_public),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )

                    // Request bridges button (Moat API)
                    Surface(
                        onClick = { if (!uiState.isRequestingBridges) viewModel.requestBridges() },
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Default.SmartToy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tr(R.string.edit_profile_screen_bridge_bot),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = tr(R.string.edit_profile_screen_request_bridges),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                            if (uiState.isRequestingBridges) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                    }

                    val context = LocalContext.current
                    data class BridgeLink(val label: String, val description: String, val url: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
                    val bridgeLinks = listOf(
                        BridgeLink("Telegram", tr(R.string.edit_profile_screen_message_getbridgesbot), "https://t.me/GetBridgesBot", Icons.Default.Send),
                        BridgeLink(tr(R.string.edit_profile_screen_web), "bridges.torproject.org", "https://bridges.torproject.org", Icons.Default.Language),
                        BridgeLink(tr(R.string.edit_profile_screen_gmail_or_riseup), "bridges@torproject.org", "mailto:bridges@torproject.org", Icons.Default.Email)
                    )
                    bridgeLinks.forEach { link ->
                        Surface(
                            onClick = {
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(link.url)
                                )
                                context.startActivity(intent)
                            },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    link.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = link.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = link.description,
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                                Icon(
                                    Icons.Default.OpenInNew,
                                    contentDescription = tr(R.string.edit_profile_screen_open),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                        }
                    }
                }

                // Slipstream-specific settings
                if (uiState.isSlipstreamBased) {
                    // Keep-Alive Interval (hidden in authoritative mode — polling subsumes keep-alive)
                    if (!uiState.authoritativeMode) {
                        OutlinedTextField(
                            value = uiState.keepAliveInterval,
                            onValueChange = { viewModel.updateKeepAliveInterval(it) },
                            label = { Text(tr(R.string.edit_profile_screen_keep_alive_interval_ms)) },
                            placeholder = { Text("5000") },
                            supportingText = { Text(tr(R.string.edit_profile_screen_quic_keep_alive_interval_in_milliseconds)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Congestion Control
                    CongestionControlDropdown(
                        selected = uiState.congestionControl,
                        onSelect = { viewModel.updateCongestionControl(it) }
                    )

                    // Authoritative Mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tr(R.string.edit_profile_screen_authoritative_mode),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = tr(R.string.edit_profile_screen_use_authoritative_dns_resolution_authori),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.authoritativeMode,
                            onCheckedChange = { viewModel.updateAuthoritativeMode(it) }
                        )
                    }
                    if (uiState.authoritativeMode) {
                        Text(
                            text = tr(R.string.edit_profile_screen_only_use_when_the_dns_resolver),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    // GSO Mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GSO (Generic Segmentation Offload)",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = tr(R.string.edit_profile_screen_enable_gso_for_better_performance_gso),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = uiState.gsoEnabled,
                            onCheckedChange = { viewModel.updateGsoEnabled(it) }
                        )
                    }
                }

                // Connection Method section (DNSTT & Slipstream only, not SSH-only)
                if (uiState.showConnectionMethod) {
                    Text(
                        text = tr(R.string.edit_profile_screen_connection_method),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // NaiveProxy and Soar servers dial destinations themselves: no SOCKS server to log in to
                        val directLabel = if (uiState.isNaiveBased || uiState.isSoarBased) tr(R.string.edit_profile_screen_direct) else "SOCKS"
                        val sshLabel = if (uiState.isNaiveBased || uiState.isSoarBased) "+ SSH" else "SSH"

                        if (uiState.useSsh) {
                            OutlinedButton(
                                onClick = { viewModel.setUseSsh(false) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(directLabel)
                            }
                            Button(
                                onClick = { },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(sshLabel)
                            }
                        } else {
                            Button(
                                onClick = { },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(directLabel)
                            }
                            OutlinedButton(
                                onClick = { viewModel.setUseSsh(true) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(sshLabel)
                            }
                        }
                    }
                }

                // Soar+SSH: the Soar server dials SSH itself, and a stock soar-server refuses it
                if (uiState.isSoarBased && uiState.useSsh) {
                    Text(
                        text = tr(R.string.edit_profile_screen_the_soar_server_connects_to_ssh, uiState.sshPort.ifBlank { "22" }),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // SOCKS5 Credentials (optional, when SOCKS selected for DNSTT/Slipstream)
                if (uiState.showConnectionMethod && !uiState.useSsh && !uiState.isNaiveBased && !uiState.isSoarBased) {
                    Text(
                        text = tr(R.string.edit_profile_screen_socks5_credentials_optional),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    OutlinedTextField(
                        value = uiState.socksUsername,
                        onValueChange = { viewModel.updateSocksUsername(it) },
                        label = { Text(tr(R.string.edit_profile_screen_username)) },
                        placeholder = { Text(tr(R.string.edit_profile_screen_enter_socks_username)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    var passwordVisible by remember { mutableStateOf(false) }
                    OutlinedTextField(
                        value = uiState.socksPassword,
                        onValueChange = { viewModel.updateSocksPassword(it) },
                        label = { Text(tr(R.string.edit_profile_screen_password)) },
                        placeholder = { Text(tr(R.string.edit_profile_screen_enter_socks_password)) },
                        singleLine = true,
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Text(
                                    text = if (passwordVisible) tr(R.string.edit_profile_screen_hide) else tr(R.string.edit_profile_screen_show),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // SSH Credentials (SSH-only, or when SSH selected for DNSTT/Slipstream)
                if (uiState.useSsh) {
                    Text(
                        text = tr(R.string.edit_profile_screen_ssh_credentials),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )

                    // SSH Port (only for DNSTT+SSH / Slipstream+SSH / NAIVE_SSH, not SSH-only which has it near domain)
                    if (uiState.showConnectionMethod) {
                        OutlinedTextField(
                            value = uiState.sshPort,
                            onValueChange = { viewModel.updateSshPort(it) },
                            label = { Text(tr(R.string.edit_profile_screen_ssh_port)) },
                            placeholder = { Text("22") },
                            isError = uiState.sshPortError != null,
                            supportingText = uiState.sshPortError?.let { { Text(it) } },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = uiState.sshUsername,
                        onValueChange = { viewModel.updateSshUsername(it) },
                        label = { Text(tr(R.string.edit_profile_screen_ssh_username)) },
                        placeholder = { Text(tr(R.string.edit_profile_screen_enter_ssh_username)) },
                        isError = uiState.sshUsernameError != null,
                        supportingText = uiState.sshUsernameError?.let { { Text(it) } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // SSH Auth Type Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (uiState.sshAuthType == SshAuthType.PASSWORD) {
                            Button(
                                onClick = { },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tr(R.string.edit_profile_screen_password))
                            }
                            OutlinedButton(
                                onClick = { viewModel.updateSshAuthType(SshAuthType.KEY) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tr(R.string.edit_profile_screen_key))
                            }
                        } else {
                            OutlinedButton(
                                onClick = { viewModel.updateSshAuthType(SshAuthType.PASSWORD) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tr(R.string.edit_profile_screen_password))
                            }
                            Button(
                                onClick = { },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(tr(R.string.edit_profile_screen_key))
                            }
                        }
                    }

                    if (uiState.sshAuthType == SshAuthType.PASSWORD) {
                        // Password auth
                        var sshPasswordVisible by remember { mutableStateOf(false) }
                        OutlinedTextField(
                            value = uiState.sshPassword,
                            onValueChange = { viewModel.updateSshPassword(it) },
                            label = { Text(tr(R.string.edit_profile_screen_ssh_password)) },
                            placeholder = { Text(tr(R.string.edit_profile_screen_enter_ssh_password)) },
                            isError = uiState.sshPasswordError != null,
                            supportingText = uiState.sshPasswordError?.let { { Text(it) } },
                            singleLine = true,
                            visualTransformation = if (sshPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { sshPasswordVisible = !sshPasswordVisible }) {
                                    Text(
                                        text = if (sshPasswordVisible) tr(R.string.edit_profile_screen_hide) else tr(R.string.edit_profile_screen_show),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        // Key auth
                        val context = LocalContext.current
                        val keyFileLauncher = rememberLauncherForActivityResult(
                            ActivityResultContracts.OpenDocument()
                        ) { uri: Uri? ->
                            uri?.let {
                                try {
                                    val content = context.contentResolver.openInputStream(it)
                                        ?.bufferedReader()?.readText() ?: ""
                                    viewModel.updateSshPrivateKey(content)
                                } catch (_: Exception) {}
                            }
                        }

                        OutlinedTextField(
                            value = uiState.sshPrivateKey,
                            onValueChange = { viewModel.updateSshPrivateKey(it) },
                            label = { Text(tr(R.string.edit_profile_screen_ssh_private_key)) },
                            placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----") },
                            isError = uiState.sshPrivateKeyError != null,
                            supportingText = uiState.sshPrivateKeyError?.let { { Text(it) } },
                            minLines = 3,
                            maxLines = 8,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedButton(
                            onClick = { keyFileLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(tr(R.string.edit_profile_screen_import_key_file))
                        }

                        var passphraseVisible by remember { mutableStateOf(false) }
                        OutlinedTextField(
                            value = uiState.sshKeyPassphrase,
                            onValueChange = { viewModel.updateSshKeyPassphrase(it) },
                            label = { Text(tr(R.string.edit_profile_screen_key_passphrase_optional)) },
                            placeholder = { Text(tr(R.string.edit_profile_screen_enter_passphrase_if_key_is_encrypted)) },
                            singleLine = true,
                            visualTransformation = if (passphraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { passphraseVisible = !passphraseVisible }) {
                                    Text(
                                        text = if (passphraseVisible) tr(R.string.edit_profile_screen_hide) else tr(R.string.edit_profile_screen_show),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // SSH Transport settings — only for SSH-only tunnel type
                    if (uiState.isSshOnly) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = tr(R.string.edit_profile_screen_ssh_transport),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        // Transport selector (mutually exclusive)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SshTransport.entries.forEach { transport ->
                                FilterChip(
                                    selected = uiState.sshTransport == transport,
                                    onClick = { viewModel.updateSshTransport(transport) },
                                    label = { Text(transport.displayName) }
                                )
                            }
                        }

                        // === Direct mode options ===
                        if (uiState.sshTransport == SshTransport.DIRECT) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tr(R.string.edit_profile_screen_wrap_in_tls_stunnel), style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = uiState.sshTlsEnabled,
                                    onCheckedChange = { viewModel.updateSshTlsEnabled(it) }
                                )
                            }
                            if (uiState.sshTlsEnabled) {
                                OutlinedTextField(
                                    value = uiState.sshTlsSni,
                                    onValueChange = { viewModel.updateSshTlsSni(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_tls_sni_optional)) },
                                    placeholder = { Text("example.com") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = uiState.sshPayload,
                                onValueChange = { viewModel.updateSshPayload(it) },
                                label = { Text(tr(R.string.edit_profile_screen_ssh_payload_optional)) },
                                placeholder = { Text("GET / HTTP/1.1[crlf]Host: [host][crlf][crlf]") },
                                singleLine = false,
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = tr(R.string.edit_profile_screen_raw_bytes_sent_before_the_ssh),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // === HTTP CONNECT Proxy options ===
                        if (uiState.sshTransport == SshTransport.HTTP_PROXY) {
                            OutlinedTextField(
                                value = uiState.sshHttpProxyHost,
                                onValueChange = { viewModel.updateSshHttpProxyHost(it) },
                                label = { Text(tr(R.string.edit_profile_screen_proxy_host)) },
                                placeholder = { Text("proxy.example.com") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = uiState.sshHttpProxyPort,
                                onValueChange = { viewModel.updateSshHttpProxyPort(it) },
                                label = { Text(tr(R.string.edit_profile_screen_proxy_port)) },
                                placeholder = { Text("8080") },
                                isError = uiState.sshHttpProxyPortError != null,
                                supportingText = uiState.sshHttpProxyPortError?.let { { Text(it) } },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = uiState.sshHttpProxyCustomHost,
                                onValueChange = { viewModel.updateSshHttpProxyCustomHost(it) },
                                label = { Text(tr(R.string.edit_profile_screen_custom_host_header_optional)) },
                                placeholder = { Text("cdn.example.com") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tr(R.string.edit_profile_screen_tls_after_connect), style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = uiState.sshTlsEnabled,
                                    onCheckedChange = { viewModel.updateSshTlsEnabled(it) }
                                )
                            }
                            if (uiState.sshTlsEnabled) {
                                OutlinedTextField(
                                    value = uiState.sshTlsSni,
                                    onValueChange = { viewModel.updateSshTlsSni(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_tls_sni_optional)) },
                                    placeholder = { Text("example.com") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(
                                text = tr(R.string.edit_profile_screen_tunnel_ssh_through_an_http_connect),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // === WebSocket options ===
                        if (uiState.sshTransport == SshTransport.WEBSOCKET) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tr(R.string.edit_profile_screen_use_tls_wss), style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = uiState.sshWsUseTls,
                                    onCheckedChange = { viewModel.updateSshWsUseTls(it) }
                                )
                            }
                            OutlinedTextField(
                                value = uiState.sshWsPath,
                                onValueChange = { viewModel.updateSshWsPath(it) },
                                label = { Text(tr(R.string.edit_profile_screen_websocket_path)) },
                                placeholder = { Text("/") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = uiState.sshWsCustomHost,
                                onValueChange = { viewModel.updateSshWsCustomHost(it) },
                                label = { Text(tr(R.string.edit_profile_screen_custom_host_header_optional)) },
                                placeholder = { Text("cdn.example.com") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (uiState.sshWsUseTls) {
                                OutlinedTextField(
                                    value = uiState.sshTlsSni,
                                    onValueChange = { viewModel.updateSshTlsSni(it) },
                                    label = { Text(tr(R.string.edit_profile_screen_tls_sni_optional)) },
                                    placeholder = { Text("example.com") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Text(
                                text = tr(R.string.edit_profile_screen_tunnel_ssh_through_a_websocket_connectio),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Server setup guide
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    onClick = {
                        val intent = android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://github.com/anonvector/slipgate")
                        )
                        context.startActivity(intent)
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            tr(R.string.edit_profile_screen_server_setup_guide),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // DoH test results dialog
    if (uiState.showDohTestDialog) {
        DohTestDialog(
            isTestingDoh = uiState.isTestingDoh,
            results = uiState.dohTestResults,
            onDismiss = { viewModel.dismissDohTestDialog() },
            onSelectResult = { viewModel.selectDohTestResult(it) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CongestionControlDropdown(
    selected: CongestionControl,
    onSelect: (CongestionControl) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = selected.value.uppercase(),
            onValueChange = { },
            readOnly = true,
            label = { Text(tr(R.string.edit_profile_screen_congestion_control)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            CongestionControl.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.value.uppercase()) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DohServerSelector(
    dohUrl: String,
    dohUrlError: String?,
    onUrlChange: (String) -> Unit,
    onPresetSelected: (DohServer) -> Unit,
    onTestServers: (DohTestScope) -> Unit,
    customDohUrls: String = "",
    onCustomDohUrlsChange: (String) -> Unit = {}
) {
    var expanded by remember { mutableStateOf(false) }
    val matchingPreset = DOH_SERVERS.find { it.url == dohUrl }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = matchingPreset?.name ?: if (dohUrl.isNotBlank()) tr(R.string.edit_profile_screen_custom) else "",
            onValueChange = { },
            readOnly = true,
            label = { Text(tr(R.string.edit_profile_screen_doh_server)) },
            placeholder = { Text(tr(R.string.edit_profile_screen_select_a_server)) },
            isError = dohUrlError != null,
            supportingText = {
                Text(dohUrlError ?: (matchingPreset?.url ?: tr(R.string.edit_profile_screen_select_a_preset_or_enter_custom)))
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DOH_SERVERS.forEach { preset ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(preset.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                preset.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    onClick = {
                        onPresetSelected(preset)
                        expanded = false
                    }
                )
            }
            DropdownMenuItem(
                text = {
                    Text(tr(R.string.edit_profile_screen_custom_url), style = MaterialTheme.typography.bodyLarge)
                },
                onClick = {
                    onUrlChange("")
                    expanded = false
                }
            )
        }
    }

    // Show custom URL field when no preset matches (and not empty)
    if (matchingPreset == null) {
        OutlinedTextField(
            value = dohUrl,
            onValueChange = onUrlChange,
            label = { Text(tr(R.string.edit_profile_screen_custom_doh_url)) },
            placeholder = { Text("https://example.com/dns-query") },
            isError = dohUrlError != null,
            supportingText = if (dohUrl.isNotBlank()) {
                { Text(dohUrlError ?: tr(R.string.edit_profile_screen_custom_dns_over_https_endpoint)) }
            } else null,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }

    // Multi-line custom URLs for batch testing
    OutlinedTextField(
        value = customDohUrls,
        onValueChange = onCustomDohUrlsChange,
        label = { Text(tr(R.string.edit_profile_screen_custom_doh_urls_to_test)) },
        placeholder = { Text("https://example.com/dns-query\nhttps://other.com/dns-query") },
        supportingText = { Text(tr(R.string.edit_profile_screen_one_url_per_line_tested_alongside)) },
        singleLine = false,
        minLines = 2,
        maxLines = 5,
        modifier = Modifier.fillMaxWidth()
    )

    // Import + Test buttons
    val context = LocalContext.current
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            try {
                context.contentResolver.openInputStream(it)?.use { stream ->
                    val content = stream.bufferedReader().readText()
                    // Extract lines that look like DoH URLs
                    val urls = content.lines()
                        .map { line -> line.trim() }
                        .filter { line -> line.startsWith("https://", ignoreCase = true) }
                    if (urls.isNotEmpty()) {
                        val existing = customDohUrls.trim()
                        val merged = if (existing.isNotEmpty()) {
                            existing + "\n" + urls.joinToString("\n")
                        } else {
                            urls.joinToString("\n")
                        }
                        onCustomDohUrlsChange(merged)
                    }
                }
            } catch (_: Exception) { }
        }
    }

    OutlinedButton(
        onClick = { importLauncher.launch("text/*") },
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(tr(R.string.edit_profile_screen_import_list))
    }

    val presetUrls = remember { DOH_SERVERS.map { it.url }.toSet() }
    val hasCustom = customDohUrls.lines().any { it.trim().startsWith("https://") }
            || (dohUrl.startsWith("https://") && dohUrl !in presetUrls)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = { onTestServers(DohTestScope.PRESETS) },
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(tr(R.string.edit_profile_screen_presets))
        }

        OutlinedButton(
            onClick = { onTestServers(DohTestScope.CUSTOM) },
            enabled = hasCustom,
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(tr(R.string.edit_profile_screen_custom_2))
        }
    }
}

@Composable
private fun DohTestDialog(
    isTestingDoh: Boolean,
    results: List<DohTestResult>,
    onDismiss: () -> Unit,
    onSelectResult: (DohTestResult) -> Unit
) {
    val total = results.size
    val completed = results.count { it.latencyMs != null || it.error != null }
    val reachable = results.count { it.isSuccess }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr(R.string.edit_profile_screen_doh_server_test))
                if (isTestingDoh) {
                    Spacer(Modifier.width(12.dp))
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (isTestingDoh) {
                        tr(R.string.edit_profile_screen_testing_servers, completed, total)
                    } else {
                        tr(R.string.edit_profile_screen_reachable_tap_to_select, reachable, total)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.height(400.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(results, key = { it.url }) { result ->
                        Surface(
                            onClick = { if (result.isSuccess) onSelectResult(result) },
                            enabled = result.isSuccess,
                            shape = MaterialTheme.shapes.small,
                            tonalElevation = if (result.isSuccess) 2.dp else 0.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = result.name,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = if (result.error != null) result.error else result.url,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (result.error != null)
                                            MaterialTheme.colorScheme.error
                                        else
                                            MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                when {
                                    result.latencyMs == null && result.error == null -> {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                    result.isSuccess -> {
                                        Text(
                                            text = "${result.latencyMs}ms",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    result.error != null -> {
                                        Text(
                                            text = tr(R.string.edit_profile_screen_failed),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr(R.string.edit_profile_screen_close))
            }
        }
    )
}

@Composable
private fun LockedInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = valueColor
        )
    }
}

@Composable
private fun MultiResolverSettings(
    resolverMode: ResolverMode,
    rrSpreadCount: Int,
    onResolverModeChange: (ResolverMode) -> Unit,
    onSpreadCountChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tr(R.string.edit_profile_screen_resolver_mode),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = if (resolverMode == ResolverMode.FANOUT)
                    tr(R.string.edit_profile_screen_sends_to_all_resolvers)
                else
                    tr(R.string.edit_profile_screen_distributes_load_across_resolvers),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row {
            ResolverMode.entries.forEach { mode ->
                FilterChip(
                    selected = resolverMode == mode,
                    onClick = { onResolverModeChange(mode) },
                    label = { Text(mode.displayName) },
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }
    }
    if (resolverMode == ResolverMode.ROUND_ROBIN) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tr(R.string.edit_profile_screen_spread_count),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = if (rrSpreadCount == 1)
                        tr(R.string.edit_profile_screen_no_duplicates_pure_round_robin)
                    else
                        tr(R.string.edit_profile_screen_send_each_query_to_resolvers, rrSpreadCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onSpreadCountChange(rrSpreadCount - 1) },
                    enabled = rrSpreadCount > 1
                ) {
                    Icon(Icons.Default.Remove, contentDescription = tr(R.string.edit_profile_screen_decrease))
                }
                Text(
                    text = "$rrSpreadCount",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                IconButton(
                    onClick = { onSpreadCountChange(rrSpreadCount + 1) },
                    enabled = rrSpreadCount < 5
                ) {
                    Icon(Icons.Default.Add, contentDescription = tr(R.string.edit_profile_screen_increase))
                }
            }
        }
    }
}

/**
 * Soar settings: resolver discovery (from Soar's bundled lists for a country,
 * the app's resolver list, or a custom list) and TCP/53 paths.
 */
@Composable
private fun SoarSettings(
    discovery: Boolean,
    country: String,
    discoveryList: String,
    customList: String,
    customListError: String?,
    customListHidden: Boolean,
    discoveryError: String?,
    tcpMode: String,
    onDiscoveryChange: (Boolean) -> Unit,
    onCountryChange: (String) -> Unit,
    onDiscoveryListChange: (String) -> Unit,
    onCustomListChange: (String) -> Unit,
    onTcpModeChange: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tr(R.string.edit_profile_screen_resolver_discovery),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = tr(R.string.edit_profile_screen_find_more_resolvers_that_carry_the),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = discovery,
            onCheckedChange = onDiscoveryChange
        )
    }
    if (discoveryError != null) {
        Text(
            text = discoveryError,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }
    if (discovery) {
        Text(
            text = when (discoveryList) {
                SoarConfig.LIST_APP -> tr(R.string.edit_profile_screen_discovery_list_the_app_s_resolver)
                SoarConfig.LIST_CUSTOM -> tr(R.string.edit_profile_screen_discovery_list_your_resolvers_then_publi)
                else -> tr(R.string.edit_profile_screen_discovery_list_soar_s_bundled_lists)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            SoarConfig.DISCOVERY_LISTS.forEach { list ->
                FilterChip(
                    selected = discoveryList == list,
                    onClick = { onDiscoveryListChange(list) },
                    label = {
                        Text(
                            when (list) {
                                SoarConfig.LIST_APP -> tr(R.string.edit_profile_screen_app_list)
                                SoarConfig.LIST_CUSTOM -> tr(R.string.edit_profile_screen_custom)
                                else -> tr(R.string.edit_profile_screen_built_in)
                            }
                        )
                    },
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }
        when (discoveryList) {
            SoarConfig.LIST_SOAR -> {
                Text(
                    text = tr(R.string.edit_profile_screen_network_country_also_try_that_country),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    SoarConfig.DISCOVERY_COUNTRIES.forEach { cc ->
                        FilterChip(
                            selected = country == cc,
                            onClick = { onCountryChange(cc) },
                            label = { Text(cc.ifEmpty { tr(R.string.edit_profile_screen_global) }) },
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }
            }
            SoarConfig.LIST_CUSTOM -> {
                if (customListHidden) {
                    Text(
                        text = tr(R.string.edit_profile_screen_using_the_custom_list_that_came),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    OutlinedTextField(
                        value = customList,
                        onValueChange = onCustomListChange,
                        label = { Text(tr(R.string.edit_profile_screen_custom_resolvers)) },
                        placeholder = { Text("e.g. 5.202.171.124\n46.100.40.59:53") },
                        isError = customListError != null,
                        supportingText = { Text(customListError ?: tr(R.string.edit_profile_screen_one_per_line_ip_or_ip)) },
                        minLines = 3,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    Column(modifier = Modifier.padding(top = 8.dp)) {
        Text(
            text = tr(R.string.edit_profile_screen_dns_over_tcp),
            style = MaterialTheme.typography.bodyLarge
        )
        Text(
            text = when (tcpMode) {
                SoarConfig.TCP_ON -> tr(R.string.edit_profile_screen_tcp_53_alongside_udp_for_every)
                SoarConfig.TCP_ONLY -> tr(R.string.edit_profile_screen_tcp_53_only_for_networks_that)
                SoarConfig.TCP_OFF -> tr(R.string.edit_profile_screen_udp_53_only)
                else -> tr(R.string.edit_profile_screen_tcp_53_for_resolvers_whose_udp)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
    ) {
        SoarConfig.TCP_MODES.forEach { mode ->
            FilterChip(
                selected = tcpMode == mode,
                onClick = { onTcpModeChange(mode) },
                label = { Text(mode.replaceFirstChar { it.uppercase() }) },
                modifier = Modifier.padding(end = 4.dp)
            )
        }
    }
}

/** Trames: WARP endpoint scanner (real handshakes with this profile's keys). */
@Composable
private fun WarpScannerSection(
    uiState: EditProfileUiState,
    viewModel: EditProfileViewModel,
    masque: app.slipnet.trames.core.MasqueConf? = null
) {
    // MASQUE over HTTP/2 has no IPv6 range to scan
    val ipv6Possible = masque == null || !masque.http2
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = tr(R.string.trames_scan_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (masque != null) {
                    tr(R.string.trames_scan_masque_explain, if (masque.http2) "HTTP/2" else "HTTP/3", masque.port)
                } else {
                    tr(R.string.trames_scan_explain)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (uiState.scanRunning) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { if (uiState.scanTotal > 0) uiState.scanDone.toFloat() / uiState.scanTotal else 0f },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = tr(R.string.trames_scan_progress, uiState.scanDone, uiState.scanTotal, uiState.scanResults.size),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(onClick = { viewModel.stopWarpScan() }) {
                    Text(tr(R.string.trames_scan_stop))
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = ipv6Possible) { viewModel.setScanIpv6(!uiState.scanIpv6) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = uiState.scanIpv6 && ipv6Possible,
                        enabled = ipv6Possible,
                        onCheckedChange = { viewModel.setScanIpv6(it) }
                    )
                    Text(tr(R.string.trames_scan_ipv6), style = MaterialTheme.typography.bodyMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.startWarpScan(detailed = false) }) {
                        Text(tr(R.string.trames_scan_quick))
                    }
                    OutlinedButton(onClick = { viewModel.startWarpScan(detailed = true) }) {
                        Text(tr(R.string.trames_scan_full))
                    }
                }
                if (uiState.scanTotal > 0) {
                    Text(
                        text = tr(R.string.trames_scan_finished, uiState.scanResults.size, uiState.scanDone),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            uiState.scanError?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            uiState.scanResults.take(20).forEachIndexed { i, r ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = r.endpoint,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                        )
                        Text(
                            text = tr(R.string.trames_scan_rtt, r.rttMs),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { viewModel.useScannedEndpoint(r.endpoint) }) {
                        Text(tr(R.string.trames_scan_use))
                    }
                }
            }
        }
    }
}

/** Trames: editor for Xray / Hysteria 2 links and AmneziaWG configs (kept out of the big screen lambda). */
@Composable
private fun CoreLinkEditor(
    uiState: EditProfileUiState,
    viewModel: EditProfileViewModel,
    paddingValues: androidx.compose.foundation.layout.PaddingValues,
    scrollState: androidx.compose.foundation.ScrollState
) {
    // Trames: Xray / Hysteria 2 profiles are their share link,
    // AmneziaWG profiles their wg-quick config text
    val parsedLink = remember(uiState.shareLink, uiState.isAwg) {
        if (uiState.isAwg || uiState.isMasque || uiState.isOpera) null else app.slipnet.trames.core.ShareLinks.parseOrNull(uiState.shareLink)
    }
    val parsedAwg = remember(uiState.shareLink, uiState.isAwg) {
        if (uiState.isAwg) app.slipnet.trames.core.AwgConf.parseOrNull(uiState.shareLink) else null
    }
    val parsedMasque = remember(uiState.shareLink, uiState.isMasque) {
        if (uiState.isMasque) app.slipnet.trames.core.MasqueConf.parseOrNull(uiState.shareLink) else null
    }
    val textConfig = uiState.isAwg || uiState.isMasque
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .imePadding()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedTextField(
            value = uiState.name,
            onValueChange = { viewModel.updateName(it) },
            label = { Text(tr(R.string.edit_profile_screen_profile_name)) },
            isError = uiState.nameError != null,
            supportingText = uiState.nameError?.let { { Text(it) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        // Opera Proxy: everything is in its settings card
        if (!uiState.isOpera) OutlinedTextField(
            value = uiState.shareLink,
            onValueChange = { viewModel.updateShareLink(it) },
            label = {
                Text(
                    when {
                        uiState.isMasque -> tr(R.string.trames_masque_config)
                        uiState.isAwg -> tr(R.string.trames_awg_config)
                        else -> tr(R.string.trames_share_link)
                    }
                )
            },
            isError = uiState.shareLinkError != null,
            supportingText = {
                Text(
                    uiState.shareLinkError
                        ?: when {
                            uiState.isMasque -> tr(R.string.trames_masque_config_hint)
                            uiState.isAwg -> tr(R.string.trames_awg_config_hint)
                            else -> tr(R.string.trames_share_link_hint)
                        }
                )
            },
            textStyle = if (textConfig) {
                MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            } else {
                MaterialTheme.typography.bodyLarge
            },
            minLines = if (textConfig) 8 else 3,
            maxLines = if (textConfig) 24 else 8,
            modifier = Modifier.fillMaxWidth()
        )
        val cardTitle = parsedLink?.label ?: parsedAwg?.label ?: parsedMasque?.label
        val cardEndpoint = parsedLink?.endpoint ?: parsedAwg?.endpoint ?: parsedMasque?.endpoint
        if (cardTitle != null && cardEndpoint != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = cardTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = cardEndpoint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = tr(
                            R.string.trames_runs_on_core,
                            when {
                                parsedAwg != null -> "amneziawg-go"
                                parsedMasque != null -> "usque"
                                parsedLink?.protocol?.usesXray == true -> "Xray-core"
                                else -> "Hysteria 2"
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (parsedAwg != null) {
            ObfuscationSection(viewModel = viewModel)
        }
        if (uiState.isOpera) {
            OperaSettingsSection(uiState = uiState, viewModel = viewModel)
        }
        if (parsedMasque != null) {
            MasqueSettingsSection(conf = parsedMasque, viewModel = viewModel)
        }
        if (parsedMasque != null) {
            WarpScannerSection(uiState = uiState, viewModel = viewModel, masque = parsedMasque)
        }
        if (parsedAwg != null && parsedAwg.isWarp) {
            WarpScannerSection(uiState = uiState, viewModel = viewModel)
        }
    }
}

/** Trames: Opera Proxy settings (stored as the profile's config text). */
@Composable
private fun OperaSettingsSection(uiState: EditProfileUiState, viewModel: EditProfileViewModel) {
    val oc = app.slipnet.trames.core.OperaConf
    // Edited here as typed; the profile text follows, and is checked on save
    var conf by remember(uiState.profileId) { mutableStateOf(oc.parseOrNull(uiState.shareLink) ?: app.slipnet.trames.core.OperaConf()) }
    var loaded by remember(uiState.profileId) { mutableStateOf(uiState.shareLink.isNotEmpty()) }
    androidx.compose.runtime.LaunchedEffect(uiState.shareLink) {
        if (!loaded && uiState.shareLink.isNotEmpty()) {
            oc.parseOrNull(uiState.shareLink)?.let { conf = it }
            loaded = true
        }
    }
    fun set(c: app.slipnet.trames.core.OperaConf) {
        conf = c
        viewModel.applyOperaSettings(c)
    }
    val bad = conf.problem()
    @Composable
    fun <T> Choice(title: Int, options: List<Pair<T, Int>>, current: T, onPick: (T) -> Unit) {
        Text(tr(title), style = MaterialTheme.typography.titleSmall)
        for ((value, name) in options) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onPick(value) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = current == value, onClick = { onPick(value) })
                Text(tr(name), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    @Composable
    fun Field(value: String, label: Int, hint: Int, placeholder: String, error: Boolean, onChange: (String) -> Unit) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it.trim()) },
            label = { Text(tr(label)) },
            placeholder = { Text(placeholder) },
            isError = error,
            supportingText = { Text(tr(hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(R.string.trames_opera_settings), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                tr(R.string.trames_opera_about),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Choice(
                R.string.trames_opera_region,
                listOf("EU" to R.string.trames_opera_eu, "AM" to R.string.trames_opera_am, "AS" to R.string.trames_opera_as),
                conf.country
            ) { set(conf.copy(country = it)) }
            Choice(
                R.string.trames_opera_selection,
                listOf(
                    "fastest" to R.string.trames_opera_fastest,
                    "random" to R.string.trames_opera_random,
                    "first" to R.string.trames_opera_first
                ),
                conf.selection
            ) { set(conf.copy(selection = it)) }
            Field(conf.sni, R.string.trames_masque_sni, R.string.trames_opera_sni_hint, "yandex.ru", bad == "sni") { set(conf.copy(sni = it)) }
            Field(conf.apiAddress, R.string.trames_opera_api, R.string.trames_opera_api_hint, "", bad == "api_address") { set(conf.copy(apiAddress = it)) }
            Field(conf.server, R.string.trames_opera_server, R.string.trames_opera_server_hint, "", bad == "server") { set(conf.copy(server = it)) }
            uiState.shareLinkError?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Trames: MASQUE connection settings (stored in the profile's config text). */
@Composable
private fun MasqueSettingsSection(conf: app.slipnet.trames.core.MasqueConf, viewModel: EditProfileViewModel) {
    var sni by remember(conf.sni) { mutableStateOf(conf.sni) }
    var portText by remember(conf.port) { mutableStateOf(conf.port.toString()) }
    fun apply(http2: Boolean = conf.http2, ipv6: Boolean = conf.useIpv6, classic: Boolean = conf.classicKex) {
        val port = portText.toIntOrNull()?.takeIf { it in 1..65535 } ?: conf.port
        val s = sni.trim()
        val sniOk = s.isEmpty() || app.slipnet.trames.core.CpsGen.isValidDomain(s)
        viewModel.applyMasqueSettings(http2, if (sniOk) s else conf.sni, port, ipv6, classic)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr(R.string.trames_masque_settings), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(tr(R.string.trames_masque_transport), style = MaterialTheme.typography.titleSmall)
            for ((h2, title, desc) in listOf(
                Triple(false, R.string.trames_masque_h3, R.string.trames_masque_h3_desc),
                Triple(true, R.string.trames_masque_h2, R.string.trames_masque_h2_desc)
            )) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { apply(http2 = h2) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = conf.http2 == h2, onClick = { apply(http2 = h2) })
                    Column {
                        Text(tr(title), style = MaterialTheme.typography.bodyMedium)
                        Text(tr(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            val sniOk = sni.isBlank() || app.slipnet.trames.core.CpsGen.isValidDomain(sni)
            OutlinedTextField(
                value = sni,
                onValueChange = { sni = it.trim() },
                label = { Text(tr(R.string.trames_masque_sni)) },
                placeholder = { Text(app.slipnet.trames.core.MasqueConf.DEFAULT_SNI) },
                isError = !sniOk,
                supportingText = { Text(tr(if (sniOk) R.string.trames_masque_sni_hint else R.string.trames_warp_bad_sni)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = portText,
                onValueChange = { v -> portText = v.filter { it.isDigit() }.take(5) },
                label = { Text(tr(R.string.trames_masque_port)) },
                supportingText = { Text(tr(R.string.trames_masque_port_hint, app.slipnet.trames.core.MasqueConf.PORTS.joinToString(", "))) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            val v6Available = if (conf.http2) conf.endpointH2V6.isNotEmpty() else conf.endpointV6.isNotEmpty()
            Row(
                modifier = Modifier.fillMaxWidth().clickable(enabled = v6Available) { apply(ipv6 = !conf.useIpv6) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = conf.useIpv6 && v6Available, enabled = v6Available, onCheckedChange = { apply(ipv6 = it) })
                Text(
                    tr(if (v6Available) R.string.trames_masque_ipv6 else R.string.trames_masque_ipv6_unavailable),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().clickable { apply(classic = !conf.classicKex) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = conf.classicKex, onCheckedChange = { apply(classic = it) })
                Column {
                    Text(tr(R.string.trames_masque_classic), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        tr(R.string.trames_masque_classic_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedButton(onClick = { apply() }, modifier = Modifier.fillMaxWidth()) {
                Text(tr(R.string.trames_masque_apply))
            }
        }
    }
}

/** Trames: regenerate the AmneziaWG profile's junk and signature packets. */
@Composable
private fun ObfuscationSection(viewModel: EditProfileViewModel) {
    var open by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf(app.slipnet.trames.core.Obfuscation()) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(tr(R.string.trames_cps_generate))
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(tr(R.string.trames_cps_generate)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(tr(R.string.trames_cps_generate_explain), style = MaterialTheme.typography.bodyMedium)
                    app.slipnet.presentation.common.ObfuscationPicker(value = choice, onChange = { choice = it })
                }
            },
            confirmButton = {
                TextButton(
                    enabled = app.slipnet.presentation.common.obfuscationValid(choice),
                    onClick = {
                        viewModel.applyObfuscation(choice)
                        open = false
                    }
                ) { Text(tr(R.string.trames_cps_apply)) }
            },
            dismissButton = {
                TextButton(onClick = { open = false }) { Text(tr(R.string.main_screen_cancel)) }
            }
        )
    }
}
