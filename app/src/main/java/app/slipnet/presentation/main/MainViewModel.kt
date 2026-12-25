package app.slipnet.presentation.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.slipnet.data.export.ConfigExporter
import app.slipnet.data.export.ConfigImporter
import app.slipnet.data.export.ImportResult
import app.slipnet.data.local.datastore.PreferencesDataStore
import app.slipnet.domain.model.ChainValidation
import app.slipnet.domain.model.ConnectionState
import app.slipnet.domain.model.DnsResolver
import app.slipnet.domain.model.PingResult
import app.slipnet.domain.model.ProfileChain
import app.slipnet.domain.model.ServerProfile
import app.slipnet.domain.model.TrafficStats
import app.slipnet.domain.model.TunnelType
import app.slipnet.domain.model.isAvailable
import app.slipnet.domain.model.E2eTestResult
import app.slipnet.domain.repository.ChainRepository
import app.slipnet.domain.repository.ProfileRepository
import app.slipnet.domain.repository.ResolverScannerRepository
import app.slipnet.domain.usecase.ConnectVpnUseCase
import app.slipnet.domain.usecase.DeleteProfileUseCase
import app.slipnet.domain.usecase.DisconnectVpnUseCase
import app.slipnet.domain.usecase.GetActiveProfileUseCase
import app.slipnet.domain.usecase.GetProfilesUseCase
import app.slipnet.domain.usecase.SaveProfileUseCase
import app.slipnet.domain.usecase.SetActiveProfileUseCase
import app.slipnet.service.VpnConnectionManager
import app.slipnet.tunnel.SnowflakeBridge
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import javax.inject.Inject
import app.slipnet.R
import app.slipnet.util.tr

data class ImportPreview(
    val profiles: List<ServerProfile>,
    val warnings: List<String>
)

data class QrCodeData(
    val profileName: String,
    val configUri: String
)

data class MainUiState(
    // Connection state
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val activeProfile: ServerProfile? = null,
    val activeChain: ProfileChain? = null,
    val proxyOnlyMode: Boolean = false,
    val debugLogging: Boolean = false,
    val snowflakeBootstrapProgress: Int = -1,
    // Profile list state
    val profiles: List<ServerProfile> = emptyList(),
    val chains: List<ProfileChain> = emptyList(),
    val connectedProfileId: Long? = null,
    val connectedChainId: Long? = null,
    // Trames: what is being connected right now (profile or chain name)
    val targetName: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null,
    val exportedJson: String? = null,
    val importPreview: ImportPreview? = null,
    /** Input awaiting a password to decrypt (user pasted a slipnet-bundle-enc:// URI). */
    val pendingEncryptedImport: String? = null,
    val qrCodeData: QrCodeData? = null,
    val showFirstLaunchAbout: Boolean = false,
    val trafficStats: TrafficStats = TrafficStats.EMPTY,
    val uploadSpeed: Long = 0,
    val downloadSpeed: Long = 0,
    // Session totals shown after disconnect
    val sessionTotalUpload: Long = 0,
    val sessionTotalDownload: Long = 0,
    // Ping results per profile ID
    val pingResults: Map<Long, PingResult> = emptyMap(),
    val isPingRunning: Boolean = false,
    /**
     * Resolvers used by the *current* on-screen ping results when the Global
     * DNS override was active. Set when a ping starts; cleared by
     * [MainViewModel.clearPingResults]. Empty otherwise — the indicator only
     * appears alongside actual ping activity, not whenever Global DNS is on.
     */
    val pingingViaGlobalDns: List<DnsResolver> = emptyList(),
    val sleepTimerRemainingSeconds: Int = 0,
    // Update checker
    val availableUpdate: app.slipnet.util.AppUpdate? = null,
    // DNS warning
    val dnsWarning: String? = null,
    // DNS pool scan progress (per-profile pool feature)
    val dnsPoolScan: app.slipnet.tunnel.DnsPoolScanState = app.slipnet.tunnel.DnsPoolScanState(),
    // Trames: a subscription is being downloaded
    val subscriptionBusy: Boolean = false,
    // Trames: a WARP account is being registered
    val warpBusy: Boolean = false,
    // Trames: automatic connection choice
    val autoMode: Boolean = false,
    val auto: app.slipnet.trames.AutoController.State = app.slipnet.trames.AutoController.State(),
    val autoExcluded: Set<Long> = emptySet(),
    // Trames: "About the connection" dialog (null = closed)
    val connectionInfo: ConnectionInfo? = null
)

/** Trames: what the tunnel looks like from the outside. */
data class ConnectionInfo(
    val loading: Boolean = true,
    val name: String = "",
    val protocol: String = "",
    val endpoint: String = "",
    val latencyMs: Long? = null,
    val ipv4: String? = null,
    val country: String? = null,
    val warp: String? = null,
    val ipv6: String? = null,
    val error: String? = null
)

@HiltViewModel
class MainViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val autoController: app.slipnet.trames.AutoController,
    private val connectionManager: VpnConnectionManager,
    private val getProfilesUseCase: GetProfilesUseCase,
    private val getActiveProfileUseCase: GetActiveProfileUseCase,
    private val connectVpnUseCase: ConnectVpnUseCase,
    private val disconnectVpnUseCase: DisconnectVpnUseCase,
    private val setActiveProfileUseCase: SetActiveProfileUseCase,
    private val deleteProfileUseCase: DeleteProfileUseCase,
    private val saveProfileUseCase: SaveProfileUseCase,
    private val profileRepository: ProfileRepository,
    private val chainRepository: ChainRepository,
    private val resolverScannerRepository: ResolverScannerRepository,
    private val configExporter: ConfigExporter,
    private val configImporter: ConfigImporter,
    private val preferencesDataStore: PreferencesDataStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var bootstrapPollingJob: Job? = null
    private var trafficPollingJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var pingJob: Job? = null

    init {
        observeAuto()
        observeConnectionState()
        observeDnsWarning()
        observeDnsPoolScan()
        observeProfiles()
        observeChains()
        observeProxyOnlyMode()
        observeDebugLogging()
        checkFirstLaunch()
        checkForUpdate()
    }

    // ── Connection ──────────────────────────────────────────────────────

    private fun observeConnectionState() {
        viewModelScope.launch {
            connectionManager.targetName.collect { _uiState.value = _uiState.value.copy(targetName = it) }
        }
        viewModelScope.launch {
            connectionManager.connectionState.collect { state ->
                val connectedId = when (state) {
                    is ConnectionState.Connected -> state.profile.id
                    else -> null
                }
                val chainId = when (state) {
                    is ConnectionState.Connected -> if (state.chainId > 0) state.chainId else null
                    else -> null
                }
                _uiState.value = _uiState.value.copy(
                    connectionState = state,
                    connectedProfileId = if (chainId != null) null else connectedId,
                    connectedChainId = chainId,
                    error = if (state is ConnectionState.Error) state.message else _uiState.value.error
                )
                if (state is ConnectionState.Connecting) {
                    startBootstrapPolling()
                } else {
                    stopBootstrapPolling()
                }
                if (state is ConnectionState.Connected) {
                    startTrafficPolling()
                    startSleepTimer()
                } else {
                    stopTrafficPolling()
                    cancelSleepTimer()
                }
            }
        }
    }

    private fun observeDnsWarning() {
        viewModelScope.launch {
            connectionManager.dnsWarning.collect { warning ->
                _uiState.value = _uiState.value.copy(dnsWarning = warning)
            }
        }
    }

    private fun observeDnsPoolScan() {
        viewModelScope.launch {
            connectionManager.dnsPoolScanState.collect { state ->
                _uiState.value = _uiState.value.copy(dnsPoolScan = state)
            }
        }
    }

    private fun startBootstrapPolling() {
        bootstrapPollingJob?.cancel()
        bootstrapPollingJob = viewModelScope.launch {
            while (true) {
                val progress = SnowflakeBridge.torBootstrapProgress
                _uiState.value = _uiState.value.copy(
                    snowflakeBootstrapProgress = if (progress > 0) progress else -1
                )
                delay(500)
            }
        }
    }

    private fun stopBootstrapPolling() {
        bootstrapPollingJob?.cancel()
        bootstrapPollingJob = null
        _uiState.value = _uiState.value.copy(snowflakeBootstrapProgress = -1)
    }

    private fun startTrafficPolling() {
        trafficPollingJob?.cancel()
        // Clear previous session totals when a new connection starts
        _uiState.value = _uiState.value.copy(sessionTotalUpload = 0, sessionTotalDownload = 0)
        trafficPollingJob = viewModelScope.launch {
            // Observe the stats that the VPN service's notification poller already
            // refreshes — no need to call refreshTrafficStats() a second time.
            connectionManager.trafficStats.collect { current ->
                _uiState.value = _uiState.value.copy(
                    trafficStats = current,
                    uploadSpeed = current.uploadSpeed,
                    downloadSpeed = current.downloadSpeed
                )
            }
        }
    }

    private fun stopTrafficPolling() {
        trafficPollingJob?.cancel()
        trafficPollingJob = null
        // Save session totals before clearing, but only if there are actual stats.
        // State transitions Connected→Disconnecting→Disconnected call this twice;
        // the second call must not overwrite saved totals with zeros.
        val lastStats = _uiState.value.trafficStats
        val hasStats = lastStats.bytesSent > 0 || lastStats.bytesReceived > 0
        _uiState.value = _uiState.value.copy(
            trafficStats = TrafficStats.EMPTY,
            uploadSpeed = 0,
            downloadSpeed = 0,
            sessionTotalUpload = if (hasStats) lastStats.bytesSent else _uiState.value.sessionTotalUpload,
            sessionTotalDownload = if (hasStats) lastStats.bytesReceived else _uiState.value.sessionTotalDownload
        )
    }

    private fun startSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = viewModelScope.launch {
            val minutes = preferencesDataStore.sleepTimerMinutes.first()
            if (minutes <= 0) return@launch
            var remaining = minutes * 60
            _uiState.value = _uiState.value.copy(sleepTimerRemainingSeconds = remaining)
            while (remaining > 0) {
                delay(1000)
                remaining--
                _uiState.value = _uiState.value.copy(sleepTimerRemainingSeconds = remaining)
            }
            disconnect()
        }
    }

    private fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _uiState.value = _uiState.value.copy(sleepTimerRemainingSeconds = 0)
    }

    fun userCancelSleepTimer() {
        cancelSleepTimer()
    }

    private fun observeProxyOnlyMode() {
        viewModelScope.launch {
            preferencesDataStore.proxyOnlyMode.collect { enabled ->
                _uiState.value = _uiState.value.copy(proxyOnlyMode = enabled)
            }
        }
    }

    private fun observeDebugLogging() {
        viewModelScope.launch {
            preferencesDataStore.debugLogging.collect { enabled ->
                _uiState.value = _uiState.value.copy(debugLogging = enabled)
            }
        }
    }


    private fun checkFirstLaunch() {
        viewModelScope.launch {
            val done = preferencesDataStore.firstLaunchDone.first()
            if (!done) {
                _uiState.value = _uiState.value.copy(showFirstLaunchAbout = true)
            }
        }
    }

    fun dismissFirstLaunchAbout() {
        _uiState.value = _uiState.value.copy(showFirstLaunchAbout = false)
        viewModelScope.launch {
            preferencesDataStore.setFirstLaunchDone()
        }
    }

    // ── Update Checker ──────────────────────────────────────────────────

    private fun checkForUpdate() {
        viewModelScope.launch {
            // Throttle: skip if checked recently
            val lastCheck = preferencesDataStore.lastUpdateCheckTime.first()
            val now = System.currentTimeMillis()
            if (now - lastCheck < app.slipnet.util.UpdateChecker.CHECK_INTERVAL_MS) return@launch
            preferencesDataStore.setLastUpdateCheckTime(now)

            val skipped = preferencesDataStore.skippedUpdateVersion.first()
            val current = app.slipnet.BuildConfig.VERSION_NAME

            val update = app.slipnet.util.UpdateChecker.check(current) ?: return@launch

            // Don't show if user already skipped this version
            if (update.versionName == skipped) return@launch

            _uiState.value = _uiState.value.copy(availableUpdate = update)
        }
    }

    fun dismissUpdate() {
        _uiState.value = _uiState.value.copy(availableUpdate = null)
    }

    fun skipUpdate() {
        val version = _uiState.value.availableUpdate?.versionName ?: return
        _uiState.value = _uiState.value.copy(availableUpdate = null)
        viewModelScope.launch {
            preferencesDataStore.setSkippedUpdateVersion(version)
        }
    }

    private fun observeProfiles() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true)
            combine(
                getProfilesUseCase(),
                getActiveProfileUseCase()
            ) { profiles, activeProfile ->
                Pair(profiles, activeProfile)
            }.collect { (profiles, activeProfile) ->
                _uiState.value = _uiState.value.copy(
                    profiles = profiles,
                    activeProfile = activeProfile,
                    isLoading = false
                )
            }
        }
    }

    fun connect(profile: ServerProfile? = null) {
        // A profile picked by hand ends automatic choice
        if (profile != null) autoController.stop()
        val targetProfile = profile ?: _uiState.value.activeProfile ?: _uiState.value.profiles.firstOrNull()
        if (targetProfile == null) {
            _uiState.value = _uiState.value.copy(error = tr(R.string.main_view_model_no_profile_available_to_connect))
            return
        }
        if (targetProfile.isExpired) {
            _uiState.value = _uiState.value.copy(error = tr(R.string.main_view_model_this_profile_has_expired))
            return
        }
        if (!targetProfile.tunnelType.isAvailable()) {
            _uiState.value = _uiState.value.copy(
                error = tr(R.string.main_view_model_is_not_available_in_this_edition, targetProfile.tunnelType.displayName)
            )
            return
        }
        connectionManager.connect(targetProfile)
    }

    fun disconnect() {
        autoController.stop()
        connectionManager.disconnect()
    }

    fun toggleConnection() {
        if (_uiState.value.autoMode) {
            // Trames: in auto mode the button starts / stops automatic choice
            if (autoController.isRunning()) {
                disconnect()
            } else when (_uiState.value.connectionState) {
                is ConnectionState.Connected, is ConnectionState.Connecting -> disconnect()
                is ConnectionState.Disconnecting -> {}
                else -> startAuto()
            }
            return
        }
        when (_uiState.value.connectionState) {
            is ConnectionState.Connected,
            is ConnectionState.Connecting,
            is ConnectionState.Error -> disconnect()
            is ConnectionState.Disconnecting -> { /* ignore — already disconnecting */ }
            else -> connect()
        }
    }

    // ── Trames: automatic choice ───────────────────────────────────────

    fun startAuto() {
        val pool = _uiState.value.profiles.filter {
            it.id !in _uiState.value.autoExcluded &&
                (it.tunnelType in app.slipnet.trames.CoreProbe.PROBE_TYPES ||
                    it.tunnelType in app.slipnet.trames.AutoController.DNS_TUNNEL_TYPES)
        }
        if (pool.isEmpty()) {
            _uiState.value = _uiState.value.copy(error = tr(R.string.trames_auto_no_profiles))
            return
        }
        autoController.start()
    }

    fun setAutoMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setTramesAutoMode(enabled)
            if (!enabled) autoController.stop()
        }
    }

    fun toggleAutoExcluded(profile: ServerProfile) {
        viewModelScope.launch {
            preferencesDataStore.setTramesAutoExcluded(profile.id, profile.id !in _uiState.value.autoExcluded)
        }
    }

    private fun observeAuto() {
        viewModelScope.launch {
            preferencesDataStore.tramesAutoMode.collect {
                _uiState.value = _uiState.value.copy(autoMode = it)
            }
        }
        viewModelScope.launch {
            preferencesDataStore.tramesAutoExcluded.collect { ids ->
                _uiState.value = _uiState.value.copy(autoExcluded = ids.mapNotNull { it.toLongOrNull() }.toSet())
            }
        }
        viewModelScope.launch {
            autoController.state.collect { st ->
                // Probe results double as real-delay values in the list
                val merged = _uiState.value.pingResults + st.results.mapValues { (_, r) ->
                    if (r.ok) PingResult.Success(r.latencyMs) else PingResult.Error(r.error ?: "—")
                }
                _uiState.value = _uiState.value.copy(auto = st, pingResults = merged)
            }
        }
    }

    fun showConnectionInfo() {
        val st = _uiState.value.connectionState as? ConnectionState.Connected ?: return
        val p = st.profile
        val (protocol, endpoint) = when (p.tunnelType) {
            TunnelType.AMNEZIAWG -> app.slipnet.trames.core.AwgConf.parseOrNull(p.shareLink)?.let { it.label to it.endpoint }
            TunnelType.OPERA -> app.slipnet.trames.core.OperaConf.parseOrNull(p.shareLink)?.let { it.label to it.endpoint }
            TunnelType.MASQUE -> app.slipnet.trames.core.MasqueConf.parseOrNull(p.shareLink)?.let {
                (it.label + if (it.sni.isNotEmpty()) " · SNI ${it.sni}" else "") to it.endpoint
            }
            TunnelType.XRAY, TunnelType.HYSTERIA2 -> app.slipnet.trames.core.ShareLinks.parseOrNull(p.shareLink)?.let { it.label to it.endpoint }
            else -> null
        } ?: (p.tunnelType.displayName to p.domain)
        _uiState.value = _uiState.value.copy(
            connectionInfo = ConnectionInfo(
                name = st.chainName ?: p.name,
                protocol = if (st.chainName != null) tr(R.string.trames_info_chain) else protocol,
                endpoint = endpoint
            )
        )
        viewModelScope.launch {
            val host = preferencesDataStore.proxyListenAddress.first()
            val port = preferencesDataStore.proxyListenPort.first()
            val auth = preferencesDataStore.proxyAuthEnabled.first()
            // The core's per-session login, the user's login, or none
            val logins = listOfNotNull(
                app.slipnet.trames.CoreSession.username?.let { it to app.slipnet.trames.CoreSession.password },
                if (auth) preferencesDataStore.proxyAuthUsername.first() to preferencesDataStore.proxyAuthPassword.first() else null,
                null to null
            )
            val info = withContext(Dispatchers.IO) {
                fun req(target: String, body: Boolean): app.slipnet.trames.core.SocksCheck.Result {
                    var last = app.slipnet.trames.core.SocksCheck.Result(false, error = "—")
                    for ((u, pw) in logins) {
                        last = if (target.isEmpty()) {
                            app.slipnet.trames.core.SocksCheck.check(host, port, u, pw)
                        } else {
                            app.slipnet.trames.core.SocksCheck.check(host, port, u, pw, targetHost = target, path = "/cdn-cgi/trace", readBody = body)
                        }
                        if (last.error?.contains("auth") != true) break
                    }
                    return last
                }
                fun trace(r: app.slipnet.trames.core.SocksCheck.Result): Map<String, String> =
                    r.body.orEmpty().lines().filter { it.contains('=') }.associate { it.substringBefore('=').trim() to it.substringAfter('=').trim() }
                val ping = req("", false)
                val v4 = req("1.1.1.1", true).let { if (it.ok) it else req("cloudflare.com", true) }
                val v6 = req("2606:4700:4700::1111", true)
                val t4 = trace(v4)
                val t6 = trace(v6)
                ConnectionInfo(
                    loading = false,
                    name = _uiState.value.connectionInfo?.name ?: "",
                    protocol = _uiState.value.connectionInfo?.protocol ?: "",
                    endpoint = _uiState.value.connectionInfo?.endpoint ?: "",
                    latencyMs = if (ping.ok) ping.latencyMs else null,
                    ipv4 = t4["ip"],
                    country = t4["loc"] ?: t6["loc"],
                    warp = (t4["warp"] ?: t6["warp"])?.takeIf { it != "off" },
                    ipv6 = t6["ip"]?.takeIf { it.contains(':') },
                    error = if (!ping.ok && !v4.ok) (ping.error ?: v4.error) else null
                )
            }
            if (_uiState.value.connectionInfo != null) {
                _uiState.value = _uiState.value.copy(connectionInfo = info)
            }
        }
    }

    fun hideConnectionInfo() {
        _uiState.value = _uiState.value.copy(connectionInfo = null)
    }

    private suspend fun probeCore(profile: ServerProfile): PingResult {
        val r = app.slipnet.trames.CoreProbe.probe(appContext, profile, preferencesDataStore.tramesServerIp.first())
        return if (r.ok) PingResult.Success(r.latencyMs) else PingResult.Error(r.error ?: "—")
    }

    private fun observeChains() {
        viewModelScope.launch {
            combine(
                chainRepository.getAllChains(),
                chainRepository.getActiveChain()
            ) { chains, activeChain ->
                Pair(chains, activeChain)
            }.collect { (chains, activeChain) ->
                _uiState.value = _uiState.value.copy(
                    chains = chains,
                    activeChain = activeChain
                )
            }
        }
    }

    fun setActiveChain(chain: ProfileChain) {
        viewModelScope.launch {
            chainRepository.setActiveChain(chain.id)
        }
    }

    fun connectChain(chain: ProfileChain) {
        viewModelScope.launch {
            val profiles = chain.profileIds.mapNotNull { profileRepository.getProfileById(it) }
            if (profiles.size != chain.profileIds.size) {
                _uiState.value = _uiState.value.copy(error = tr(R.string.main_view_model_some_profiles_in_chain_were_deleted))
                return@launch
            }
            val validationError = ChainValidation.validate(profiles)
            if (validationError != null) {
                _uiState.value = _uiState.value.copy(error = validationError)
                return@launch
            }
            connectionManager.connectChain(chain, profiles.first())
        }
    }

    fun moveChain(fromIndex: Int, toIndex: Int) {
        val currentList = _uiState.value.chains.toMutableList()
        if (fromIndex < 0 || fromIndex >= currentList.size ||
            toIndex < 0 || toIndex >= currentList.size) return

        val item = currentList.removeAt(fromIndex)
        currentList.add(toIndex, item)
        _uiState.value = _uiState.value.copy(chains = currentList)

        viewModelScope.launch {
            chainRepository.updateChainOrder(currentList.map { it.id })
        }
    }

    fun deleteChain(chain: ProfileChain) {
        viewModelScope.launch {
            connectionManager.stopIfChain(chain.id)
            chainRepository.deleteChain(chain.id)
        }
    }

    fun setActiveProfile(profile: ServerProfile) {
        val state = _uiState.value.connectionState
        val isConnectedOrConnecting = state is ConnectionState.Connected ||
                state is ConnectionState.Connecting

        viewModelScope.launch {
            setActiveProfileUseCase(profile.id)
        }

        if (isConnectedOrConnecting && _uiState.value.connectedProfileId != profile.id) {
            connectionManager.reconnect(profile)
        }
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    // ── Profile Management ──────────────────────────────────────────────

    fun moveProfile(fromIndex: Int, toIndex: Int) {
        val currentList = _uiState.value.profiles.toMutableList()
        if (fromIndex < 0 || fromIndex >= currentList.size ||
            toIndex < 0 || toIndex >= currentList.size) return

        val item = currentList.removeAt(fromIndex)
        currentList.add(toIndex, item)
        _uiState.value = _uiState.value.copy(profiles = currentList)

        viewModelScope.launch {
            profileRepository.updateProfileOrder(currentList.map { it.id })
        }
    }

    fun togglePinProfile(profile: ServerProfile) {
        viewModelScope.launch {
            profileRepository.togglePinned(profile.id)
        }
    }

    fun deleteProfile(profile: ServerProfile) {
        viewModelScope.launch {
            val result = deleteProfileUseCase(profile.id)
            if (result.isFailure) {
                _uiState.value = _uiState.value.copy(
                    error = result.exceptionOrNull()?.message ?: tr(R.string.main_view_model_failed_to_delete_profile)
                )
            }
        }
    }

    fun deleteDuplicateProfiles() {
        viewModelScope.launch {
            val profiles = _uiState.value.profiles
            val connectedId = (_uiState.value.connectionState as? ConnectionState.Connected)
                ?.profile?.id

            // Group by connection-relevant fields; keep the first (oldest by sortOrder) in each group
            val seen = mutableSetOf<String>()
            val duplicateIds = mutableListOf<Long>()
            for (profile in profiles) {
                val key = profile.duplicateKey()
                if (!seen.add(key)) {
                    // Skip the currently connected profile
                    if (profile.id != connectedId) {
                        duplicateIds.add(profile.id)
                    }
                }
            }
            for (id in duplicateIds) {
                deleteProfileUseCase(id)
            }
        }
    }

    private fun ServerProfile.duplicateKey(): String = listOf(
        tunnelType.value, domain, dnsttPublicKey, dohUrl,
        sshHost, sshPort, sshUsername, sshPassword, sshAuthType.name, sshPrivateKey,
        resolvers.map { "${it.host}:${it.port}" }.sorted().joinToString(","),
        naivePort, naiveUsername, naivePassword,
        socksUsername.orEmpty(), socksPassword.orEmpty(),
        torBridgeLines
    ).joinToString("|")

    fun deleteAllProfiles() {
        viewModelScope.launch {
            // Disconnect first so no profile is protected from deletion
            if (_uiState.value.connectionState is ConnectionState.Connected ||
                _uiState.value.connectionState is ConnectionState.Connecting) {
                connectionManager.disconnect()
                // Give VPN service time to clean up so connectedProfile is cleared
                kotlinx.coroutines.delay(500)
            }
            for (profile in _uiState.value.profiles) {
                deleteProfileUseCase(profile.id)
            }
        }
    }

    // ── Import / Export ─────────────────────────────────────────────────

    fun exportProfile(profile: ServerProfile, hideResolvers: Boolean = false) {
        if (profile.isLocked) {
            _uiState.value = _uiState.value.copy(error = tr(R.string.main_view_model_cannot_export_a_locked_profile))
            return
        }
        val json = configExporter.exportSingleProfile(profile, hideResolvers)
        _uiState.value = _uiState.value.copy(exportedJson = json)
    }

    fun exportProfileLocked(
        profile: ServerProfile,
        password: String,
        expirationDate: Long = 0,
        allowSharing: Boolean = false,
        boundDeviceId: String = "",
        hideResolvers: Boolean = false
    ) {
        val json = configExporter.exportSingleProfileLocked(
            profile, password, expirationDate, allowSharing, boundDeviceId, hideResolvers
        )
        _uiState.value = _uiState.value.copy(exportedJson = json)
    }

    fun exportAllProfiles() {
        val profiles = _uiState.value.profiles.filter { !it.isLocked }
        if (profiles.isEmpty()) {
            _uiState.value = _uiState.value.copy(error = tr(R.string.main_view_model_no_exportable_profiles))
            return
        }
        val json = configExporter.exportAllProfiles(profiles)
        _uiState.value = _uiState.value.copy(exportedJson = json)
    }

    fun exportAllProfilesEncrypted(
        bundlePassword: String,
        profilePassword: String = "",
        expirationDate: Long = 0,
        allowSharing: Boolean = false,
        boundDeviceId: String = "",
        hideResolvers: Boolean = false
    ) {
        val profiles = _uiState.value.profiles.filter { !it.isLocked }
        if (profiles.isEmpty()) {
            _uiState.value = _uiState.value.copy(error = tr(R.string.main_view_model_no_exportable_profiles))
            return
        }
        try {
            val encrypted = configExporter.exportAllProfilesEncrypted(
                profiles,
                bundlePassword,
                profilePassword,
                expirationDate,
                allowSharing,
                boundDeviceId,
                hideResolvers
            )
            _uiState.value = _uiState.value.copy(exportedJson = encrypted)
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(error = tr(R.string.main_view_model_failed_to_encrypt, e.message))
        }
    }

    fun clearExportedJson() {
        _uiState.value = _uiState.value.copy(exportedJson = null)
    }

    fun parseImportConfig(json: String, bundlePassword: String? = null) {
        // Trames: a pasted http(s) link is a subscription to download
        if (bundlePassword == null && app.slipnet.trames.SubscriptionFetcher.isSubscriptionUrl(json)) {
            importSubscription(json.trim())
            return
        }
        val result = configImporter.parseAndImport(
            json, connectionManager.getDeviceId(), bundlePassword
        )
        when (result) {
            is ImportResult.Success -> {
                _uiState.value = _uiState.value.copy(
                    importPreview = ImportPreview(result.profiles, result.warnings),
                    pendingEncryptedImport = null
                )
            }
            is ImportResult.Error -> {
                // Trames: say what the importer understands
                _uiState.value = _uiState.value.copy(error = result.message + "\n\n" + tr(R.string.trames_import_supported))
            }
            ImportResult.NeedsPassword -> {
                _uiState.value = _uiState.value.copy(pendingEncryptedImport = json)
            }
        }
    }

    fun cancelEncryptedImport() {
        _uiState.value = _uiState.value.copy(pendingEncryptedImport = null)
    }

    // ── Trames: subscriptions ──────────────────────────────────────────

    private fun importSubscription(url: String) {
        if (_uiState.value.subscriptionBusy) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(subscriptionBusy = true)
            try {
                val sub = withContext(Dispatchers.IO) { app.slipnet.trames.SubscriptionFetcher.fetch(url) }
                when (val result = configImporter.parseAndImport(sub.body, connectionManager.getDeviceId(), null, url)) {
                    is ImportResult.Success -> {
                        val profiles = result.profiles.map { it.copy(subscriptionUrl = url) }
                        _uiState.value = _uiState.value.copy(
                            importPreview = ImportPreview(profiles, result.warnings),
                            pendingEncryptedImport = null
                        )
                    }
                    is ImportResult.Error -> _uiState.value = _uiState.value.copy(
                        error = tr(R.string.trames_subscription_failed, result.message)
                    )
                    ImportResult.NeedsPassword -> _uiState.value = _uiState.value.copy(
                        error = tr(R.string.trames_subscription_failed, "encrypted")
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = tr(R.string.trames_subscription_failed, e.message ?: e.javaClass.simpleName)
                )
            } finally {
                _uiState.value = _uiState.value.copy(subscriptionBusy = false)
            }
        }
    }

    /**
     * Bring the profiles of subscription [url] in line with [fresh]: profiles of
     * the same connection are updated in place (same id, order, pin, so chains
     * and exclusions stay valid), new ones are added, the rest are removed —
     * except the one currently connected.
     * @return added to removed
     */
    private suspend fun syncSubscription(url: String, fresh: List<ServerProfile>): Pair<Int, Int> {
        val existing = profileRepository.getAllProfiles().first().filter { it.subscriptionUrl == url }
        fun item(p: ServerProfile) = app.slipnet.trames.core.SubscriptionSync.Item(
            p.tunnelType.value, p.shareLink, p.domain, p.name
        )
        val matches = app.slipnet.trames.core.SubscriptionSync.match(existing.map(::item), fresh.map(::item))
        val kept = matches.filterNotNull().toSet()
        val connectedId = _uiState.value.connectedProfileId
        var removed = 0
        var added = 0
        existing.forEachIndexed { i, p ->
            if (i !in kept && p.id != connectedId) {
                deleteProfileUseCase(p.id)
                removed++
            }
        }
        for (i in fresh.indices.reversed()) {
            val old = matches[i]?.let { existing[it] }
            if (old == null) {
                saveProfileUseCase(fresh[i].copy(subscriptionUrl = url))
                added++
            } else {
                val updated = updatedFromSubscription(old, fresh[i])
                if (updated != old) saveProfileUseCase(updated)
            }
        }
        return added to removed
    }

    /**
     * What the server decides (address, keys, logins, wire format) comes from
     * [fresh]; what the user tunes on the phone (resolvers, query size, speed
     * settings) stays as it is in [old].
     */
    private fun updatedFromSubscription(old: ServerProfile, fresh: ServerProfile): ServerProfile = old.copy(
        name = fresh.name,
        domain = fresh.domain,
        shareLink = if (fresh.tunnelType == TunnelType.AMNEZIAWG) {
            app.slipnet.trames.core.SubscriptionSync.mergeAwg(old.shareLink, fresh.shareLink)
        } else fresh.shareLink,
        dnsttPublicKey = fresh.dnsttPublicKey,
        socksUsername = fresh.socksUsername,
        socksPassword = fresh.socksPassword,
        sshUsername = fresh.sshUsername,
        sshPassword = fresh.sshPassword,
        sshHost = fresh.sshHost,
        sshPort = fresh.sshPort,
        sshAuthType = fresh.sshAuthType,
        sshPrivateKey = fresh.sshPrivateKey,
        sshKeyPassphrase = fresh.sshKeyPassphrase,
        vaydnsDnsttCompat = fresh.vaydnsDnsttCompat,
        vaydnsRecordType = fresh.vaydnsRecordType,
        vaydnsClientIdSize = fresh.vaydnsClientIdSize,
        vaydnsIdleTimeout = fresh.vaydnsIdleTimeout,
        vaydnsKeepalive = fresh.vaydnsKeepalive
    )

    /**
     * Trames: a chain WARP MASQUE → own server, for when the server's address is
     * blocked. The server layer must work over TCP: a REALITY profile of a
     * subscription if there is one, else any other Xray profile of it.
     */
    fun createWarpChain() {
        viewModelScope.launch {
            val profiles = profileRepository.getAllProfiles().first()
            val warp = profiles.firstOrNull { it.tunnelType == TunnelType.MASQUE }
            if (warp == null) {
                _uiState.value = _uiState.value.copy(error = tr(R.string.trames_warp_chain_no_warp))
                return@launch
            }
            val server = profiles.filter {
                it.tunnelType == TunnelType.XRAY && it.subscriptionUrl.isNotBlank() &&
                    !app.slipnet.trames.CoreStarter.isXDrive(it) && !ChainValidation.needsUdp(it)
            }.let { list -> list.firstOrNull { it.shareLink.contains("security=reality") } ?: list.firstOrNull() }
            if (server == null) {
                _uiState.value = _uiState.value.copy(error = tr(R.string.trames_warp_chain_no_server))
                return@launch
            }
            val ids = listOf(warp.id, server.id)
            if (chainRepository.getAllChains().first().none { it.profileIds == ids }) {
                chainRepository.saveChain(ProfileChain(name = "WARP → ${server.name}", profileIds = ids))
            }
            _uiState.value = _uiState.value.copy(error = tr(R.string.trames_warp_chain_ready, "WARP → ${server.name}"))
        }
    }

    /** Trames: register a free WARP device and add it as an AmneziaWG profile. */
    fun createWarpProfile(
        license: String?,
        obfuscation: app.slipnet.trames.core.Obfuscation = app.slipnet.trames.core.Obfuscation(),
        masque: Boolean = false
    ) {
        if (_uiState.value.warpBusy) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(warpBusy = true)
            try {
                val existing = profileRepository.getAllProfiles().first()
                val routes = warpRoutes(existing)
                if (masque) {
                    val outcome = app.slipnet.trames.WarpRoutes.run(appContext, routes) { client ->
                        app.slipnet.trames.WarpRegistrar.registerMasque(license, client)
                    }
                    val result = outcome.value
                    val conf = app.slipnet.trames.core.MasqueConf.parse(result.config)
                    val count = existing.count { it.tunnelType == TunnelType.MASQUE }
                    saveProfileUseCase(
                        ServerProfile(
                            name = if (count == 0) "WARP MASQUE" else "WARP MASQUE ${count + 1}",
                            domain = conf.endpointHost,
                            tunnelType = TunnelType.MASQUE,
                            shareLink = result.config
                        )
                    )
                    _uiState.value = _uiState.value.copy(
                        warpBusy = false,
                        error = createdMessage(result.licenseError, outcome.route)
                    )
                    return@launch
                }
                val outcome = app.slipnet.trames.WarpRoutes.run(appContext, routes) { client ->
                    app.slipnet.trames.WarpRegistrar.register(appContext, license, obfuscation, client)
                }
                val result = outcome.value
                val conf = app.slipnet.trames.core.AwgConf.parse(result.config)
                val count = existing.count { it.name.startsWith("WARP") && it.tunnelType == TunnelType.AMNEZIAWG }
                saveProfileUseCase(
                    ServerProfile(
                        name = if (count == 0) "WARP" else "WARP ${count + 1}",
                        domain = conf.endpointHost,
                        tunnelType = TunnelType.AMNEZIAWG,
                        shareLink = result.config
                    )
                )
                _uiState.value = _uiState.value.copy(
                    warpBusy = false,
                    error = createdMessage(result.licenseError, outcome.route)
                )
            } catch (e: app.slipnet.trames.WarpRoutes.AllFailed) {
                _uiState.value = _uiState.value.copy(
                    warpBusy = false,
                    error = tr(R.string.trames_warp_unreachable, e.failures.joinToString("\n"))
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    warpBusy = false,
                    error = tr(R.string.trames_warp_failed, e.message ?: e.javaClass.simpleName)
                )
            }
        }
    }

    private fun createdMessage(licenseError: String?, route: app.slipnet.trames.WarpRoute): String {
        val base = if (licenseError != null) tr(R.string.trames_warp_created_license_failed, licenseError)
            else tr(R.string.trames_warp_created)
        return if (route == app.slipnet.trames.WarpRoute.Devices || route == app.slipnet.trames.WarpRoute.Direct) base
            else base + " " + tr(R.string.trames_warp_created_via, route.title())
    }

    /**
     * Trames: ways to reach Cloudflare's API, in order: directly, with DNS over
     * HTTPS, with the site name cut in two packets, through the connected tunnel, then through up to three working
     * profiles started only for the registration, and last through Opera Proxy.
     */
    private suspend fun warpRoutes(profiles: List<ServerProfile>): List<app.slipnet.trames.WarpRoute> {
        val routes = arrayListOf<app.slipnet.trames.WarpRoute>(
            app.slipnet.trames.WarpRoute.Devices,
            app.slipnet.trames.WarpRoute.Direct,
            app.slipnet.trames.WarpRoute.DirectDoh
        )
        routes += app.slipnet.trames.WarpRoute.SPLIT
        val st = connectionManager.connectionState.value
        var connectedId: Long? = null
        if (st is ConnectionState.Connected) {
            connectedId = st.profile.id
            val core = st.profile.tunnelType in app.slipnet.trames.CoreProbe.PROBE_TYPES
            val auth = preferencesDataStore.proxyAuthEnabled.first()
            val user = if (core) app.slipnet.trames.CoreSession.username
                else if (auth) preferencesDataStore.proxyAuthUsername.first().ifEmpty { null } else null
            val pass = if (core) app.slipnet.trames.CoreSession.password
                else if (auth) preferencesDataStore.proxyAuthPassword.first().ifEmpty { null } else null
            val host = preferencesDataStore.proxyListenAddress.first().let { if (it == "0.0.0.0") "127.0.0.1" else it }
            routes += app.slipnet.trames.WarpRoute.Socks(
                app.slipnet.trames.core.LocalSocks(host, preferencesDataStore.proxyListenPort.first(), user, pass),
                st.profile.name
            )
        }
        // Own servers first: a WARP profile would itself depend on Cloudflare
        val order = listOf(TunnelType.HYSTERIA2, TunnelType.XRAY, TunnelType.AMNEZIAWG, TunnelType.MASQUE)
        profiles.asSequence()
            .filter { it.id != connectedId && it.tunnelType in order }
            .filter { it.tunnelType != TunnelType.AMNEZIAWG ||
                app.slipnet.trames.core.AwgConf.parseOrNull(it.shareLink)?.isWarp == false }
            .sortedBy { order.indexOf(it.tunnelType) }
            .take(3)
            .forEach { routes += app.slipnet.trames.WarpRoute.TempProfile(it) }
        // Last: Opera's free proxies, with the settings of an Opera profile if
        // there is one. The request itself is HTTPS: Opera sees only the name.
        if (!(st is ConnectionState.Connected && st.profile.tunnelType == TunnelType.OPERA)) {
            val opera = profiles.firstOrNull {
                it.tunnelType == TunnelType.OPERA && app.slipnet.trames.core.OperaConf.parseOrNull(it.shareLink) != null
            } ?: ServerProfile(
                name = TunnelType.OPERA.displayName,
                tunnelType = TunnelType.OPERA,
                shareLink = app.slipnet.trames.core.OperaConf().toText()
            )
            routes += app.slipnet.trames.WarpRoute.TempProfile(opera)
        }
        return routes
    }

    /** Download every subscription again and sync its profiles. */
    fun updateSubscriptions() {
        if (_uiState.value.subscriptionBusy) return
        viewModelScope.launch {
            val urls = profileRepository.getAllProfiles().first()
                .map { it.subscriptionUrl }.filter { it.isNotBlank() }.distinct()
            if (urls.isEmpty()) {
                _uiState.value = _uiState.value.copy(error = tr(R.string.trames_no_subscriptions))
                return@launch
            }
            _uiState.value = _uiState.value.copy(subscriptionBusy = true)
            var added = 0
            var removed = 0
            var failed = 0
            for (url in urls) {
                try {
                    val sub = withContext(Dispatchers.IO) { app.slipnet.trames.SubscriptionFetcher.fetch(url) }
                    val result = configImporter.parseAndImport(sub.body, connectionManager.getDeviceId(), null, url)
                    if (result is ImportResult.Success && result.profiles.isNotEmpty()) {
                        val (a, r) = syncSubscription(url, result.profiles)
                        added += a
                        removed += r
                    } else {
                        failed++
                    }
                } catch (e: Exception) {
                    failed++
                }
            }
            _uiState.value = _uiState.value.copy(
                subscriptionBusy = false,
                error = if (failed > 0) {
                    tr(R.string.trames_subscriptions_updated_with_errors, added, removed, failed)
                } else {
                    tr(R.string.trames_subscriptions_updated, added, removed)
                }
            )
        }
    }

    fun confirmImport() {
        val preview = _uiState.value.importPreview ?: return
        viewModelScope.launch {
            try {
                val subUrl = preview.profiles.firstOrNull()?.subscriptionUrl.orEmpty()
                if (subUrl.isNotEmpty() && preview.profiles.all { it.subscriptionUrl == subUrl }) {
                    // Importing a subscription again updates it instead of duplicating
                    syncSubscription(subUrl, preview.profiles)
                } else for (profile in preview.profiles.reversed()) {
                    saveProfileUseCase(profile)
                }
                _uiState.value = _uiState.value.copy(
                    importPreview = null,
                    error = null
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = tr(R.string.main_view_model_failed_to_import_profiles, e.message),
                    importPreview = null
                )
            }
        }
    }

    fun cancelImport() {
        _uiState.value = _uiState.value.copy(importPreview = null)
    }

    fun showQrCode(profile: ServerProfile, hideResolvers: Boolean = false) {
        if (profile.isLocked) {
            _uiState.value = _uiState.value.copy(error = tr(R.string.main_view_model_cannot_export_a_locked_profile))
            return
        }
        val configUri = configExporter.exportSingleProfile(profile, hideResolvers)
        _uiState.value = _uiState.value.copy(
            qrCodeData = QrCodeData(profile.name, configUri)
        )
    }

    fun clearQrCode() {
        _uiState.value = _uiState.value.copy(qrCodeData = null)
    }

    fun showQrCodeLocked(
        profile: ServerProfile,
        password: String,
        expirationDate: Long = 0,
        allowSharing: Boolean = false,
        boundDeviceId: String = "",
        hideResolvers: Boolean = false
    ) {
        val configUri = configExporter.exportSingleProfileLocked(
            profile, password, expirationDate, allowSharing, boundDeviceId, hideResolvers
        )
        _uiState.value = _uiState.value.copy(
            qrCodeData = QrCodeData(profile.name, configUri)
        )
    }

    fun reExportLockedProfile(profile: ServerProfile) {
        try {
            val json = configExporter.reExportLockedProfile(profile)
            _uiState.value = _uiState.value.copy(exportedJson = json)
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(error = e.message ?: tr(R.string.main_view_model_re_export_failed))
        }
    }

    fun showQrCodeLockedReExport(profile: ServerProfile) {
        try {
            val configUri = configExporter.reExportLockedProfile(profile)
            _uiState.value = _uiState.value.copy(
                qrCodeData = QrCodeData(profile.name, configUri)
            )
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(error = e.message ?: tr(R.string.main_view_model_re_export_failed))
        }
    }

    fun getDeviceId(): String = connectionManager.getDeviceId()

    // ── Real Ping (full E2E tunnel handshake) ───────────────────────────

    companion object {
        /** Tunnel types that use DNS tunneling and support E2E testing */
        private val E2E_TUNNEL_TYPES = setOf(
            TunnelType.DNSTT, TunnelType.DNSTT_SSH,
            TunnelType.NOIZDNS, TunnelType.NOIZDNS_SSH,
            TunnelType.VAYDNS, TunnelType.VAYDNS_SSH,
            TunnelType.SLIPSTREAM, TunnelType.SLIPSTREAM_SSH
        )
        /** Tunnel types ping can't test: no server reachable over plain TCP, and no E2E probe
         *  (Soar's server is only reachable through recursive resolvers). */
        private val PING_UNSUPPORTED_TYPES = setOf(
            TunnelType.SNOWFLAKE, TunnelType.SOAR, TunnelType.SOAR_SSH,
            // Trames: Hysteria 2, AmneziaWG and MASQUE are UDP, a TCP ping says nothing about them
            TunnelType.HYSTERIA2, TunnelType.AMNEZIAWG, TunnelType.MASQUE,
            // Opera Proxy has no server of its own to ping
            TunnelType.OPERA
        )
        private const val E2E_TEST_URL = "http://www.gstatic.com/generate_204"
        /** Per-resolver E2E test timeout. With HTTP verification removed and
         *  the warmup SOCKS5 CONNECT dropped, the only significant cost is
         *  the Noise/QUIC handshake (~2–5s typical). 8s leaves ~3s headroom
         *  for cold/loaded resolvers without dragging on dead ones. */
        private const val E2E_TIMEOUT_MS = 8000L
        /** Total budget across all resolvers for a single profile. A profile
         *  with many dead resolvers won't block the whole ping job — after
         *  this budget, remaining resolvers are skipped and the last error
         *  is surfaced. */
        private const val E2E_TOTAL_BUDGET_MS = 15000L
    }

    fun pingAllProfiles() {
        if (_uiState.value.isPingRunning) {
            cancelPing()
            return
        }

        val profiles = _uiState.value.profiles
        if (profiles.isEmpty()) return

        val skipped = PING_UNSUPPORTED_TYPES - app.slipnet.trames.CoreProbe.PROBE_TYPES
        val initial = profiles.associate { profile ->
            profile.id to if (profile.tunnelType in skipped) {
                PingResult.Skipped
            } else {
                PingResult.Pending
            }
        }
        _uiState.value = _uiState.value.copy(pingResults = initial, isPingRunning = true)

        pingJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                pingingViaGlobalDns = preferencesDataStore.parsedGlobalResolvers()
            )
            try {
                // Trames: real requests through each core, three at a time
                val coreProfiles = profiles.filter { it.tunnelType in app.slipnet.trames.CoreProbe.PROBE_TYPES }
                val gate = kotlinx.coroutines.sync.Semaphore(3)
                val coreJobs = coreProfiles.map { profile ->
                    launch {
                        val result = gate.acquire().let {
                            try { probeCore(profile) } finally { gate.release() }
                        }
                        _uiState.value = _uiState.value.copy(
                            pingResults = _uiState.value.pingResults + (profile.id to result)
                        )
                    }
                }
                val tcpProfiles = profiles.filter {
                    it.tunnelType !in skipped && it.tunnelType !in E2E_TUNNEL_TYPES &&
                        it.tunnelType !in app.slipnet.trames.CoreProbe.PROBE_TYPES
                }
                val e2eProfiles = profiles.filter {
                    it.tunnelType in E2E_TUNNEL_TYPES
                }

                // Launch all TCP pings in parallel
                val tcpJobs = tcpProfiles.map { profile ->
                    launch {
                        val result = pingProfileTcp(profile)
                        _uiState.value = _uiState.value.copy(
                            pingResults = _uiState.value.pingResults + (profile.id to result)
                        )
                    }
                }

                // E2E tests run sequentially: Slipstream still uses the singleton
                // native lib; DNSTT/NoizDNS/Vaydns now use the isolated variant
                // and *could* run in parallel, but a mixed list is simplest to
                // schedule one-at-a-time.
                val e2eJob = launch {
                    for (profile in e2eProfiles) {
                        val result = testProfileE2e(profile)
                        _uiState.value = _uiState.value.copy(
                            pingResults = _uiState.value.pingResults + (profile.id to result)
                        )
                    }
                }

                tcpJobs.forEach { it.join() }
                e2eJob.join()
                coreJobs.forEach { it.join() }
            } finally {
                _uiState.value = _uiState.value.copy(isPingRunning = false)
            }
        }
    }

    fun pingAllProfilesSimple() {
        if (_uiState.value.isPingRunning) {
            cancelPing()
            return
        }

        val profiles = _uiState.value.profiles
        if (profiles.isEmpty()) return

        val skipped = PING_UNSUPPORTED_TYPES
        val initial = profiles.associate { profile ->
            profile.id to if (profile.tunnelType in skipped) {
                PingResult.Skipped
            } else {
                PingResult.Pending
            }
        }
        _uiState.value = _uiState.value.copy(pingResults = initial, isPingRunning = true)

        pingJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                pingingViaGlobalDns = preferencesDataStore.parsedGlobalResolvers()
            )
            try {
                val jobs = profiles.filter { it.tunnelType !in skipped }.map { profile ->
                    launch {
                        val target = getSimplePingTarget(profile)
                        val result = if (target != null) {
                            pingTcp(target.first, target.second)
                        } else {
                            PingResult.Error(tr(R.string.main_view_model_no_target))
                        }
                        _uiState.value = _uiState.value.copy(
                            pingResults = _uiState.value.pingResults + (profile.id to result)
                        )
                    }
                }
                jobs.forEach { it.join() }
            } finally {
                _uiState.value = _uiState.value.copy(isPingRunning = false)
            }
        }
    }

    private suspend fun getSimplePingTarget(profile: ServerProfile): Pair<String, Int>? {
        // Try direct TCP target first
        getTcpTarget(profile)?.let { return it }
        // For DNS-tunneled profiles, ping the first resolver — honoring the
        // global DNS override so the test mirrors what Connect actually uses.
        val resolver = effectiveResolvers(profile).firstOrNull() ?: return null
        return resolver.host to resolver.port
    }

    /**
     * Resolvers that Connect would actually use for [profile]: the user's
     * Global DNS override list when enabled and non-empty, otherwise the
     * profile's own resolvers.
     */
    private suspend fun effectiveResolvers(profile: ServerProfile): List<DnsResolver> {
        return preferencesDataStore.parsedGlobalResolvers().ifEmpty { profile.resolvers }
    }

    private suspend fun pingTcp(host: String, port: Int): PingResult {
        return withContext(Dispatchers.IO) {
            try {
                val socket = Socket()
                val start = System.nanoTime()
                socket.connect(InetSocketAddress(host, port), 5000)
                val elapsed = (System.nanoTime() - start) / 1_000_000
                socket.close()
                PingResult.Success(elapsed)
            } catch (e: Exception) {
                val msg = when (e) {
                    is java.net.SocketTimeoutException -> tr(R.string.main_view_model_timeout)
                    is java.net.ConnectException -> tr(R.string.main_view_model_refused)
                    is java.net.UnknownHostException -> tr(R.string.main_view_model_dns_failed)
                    else -> e.message?.take(20) ?: tr(R.string.main_view_model_failed)
                }
                PingResult.Error(msg)
            }
        }
    }

    fun pingSingleProfile(profile: ServerProfile) {
        // Trames: Xray / Hysteria 2 / AmneziaWG get a real request through their core
        if (profile.tunnelType in app.slipnet.trames.CoreProbe.PROBE_TYPES) {
            _uiState.value = _uiState.value.copy(
                pingResults = _uiState.value.pingResults + (profile.id to PingResult.Testing("…"))
            )
            viewModelScope.launch {
                val result = probeCore(profile)
                _uiState.value = _uiState.value.copy(
                    pingResults = _uiState.value.pingResults + (profile.id to result)
                )
            }
            return
        }
        if (profile.tunnelType in PING_UNSUPPORTED_TYPES) return

        _uiState.value = _uiState.value.copy(
            pingResults = _uiState.value.pingResults + (profile.id to PingResult.Pending)
        )

        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                pingingViaGlobalDns = preferencesDataStore.parsedGlobalResolvers()
            )
            val result = if (profile.tunnelType in E2E_TUNNEL_TYPES) {
                testProfileE2e(profile)
            } else {
                pingProfileTcp(profile)
            }
            _uiState.value = _uiState.value.copy(
                pingResults = _uiState.value.pingResults + (profile.id to result)
            )
        }
    }

    fun cancelPing() {
        pingJob?.cancel()
        pingJob = null
        _uiState.value = _uiState.value.copy(isPingRunning = false)
    }

    fun clearPingResults() {
        _uiState.value = _uiState.value.copy(pingResults = emptyMap(), pingingViaGlobalDns = emptyList())
    }

    /**
     * Persistently reorder the profile list ascending by last-measured ping
     * latency. Profiles without a successful ping keep their relative order
     * and sit at the bottom. Mirrors [moveProfile] by updating both in-memory
     * state and DB so the new order survives restarts.
     */
    fun sortProfilesByPing() {
        val current = _uiState.value.profiles
        val pings = _uiState.value.pingResults
        val sorted = current.sortedBy { profile ->
            (pings[profile.id] as? PingResult.Success)?.latencyMs ?: Long.MAX_VALUE
        }
        if (sorted == current) return
        _uiState.value = _uiState.value.copy(profiles = sorted)
        viewModelScope.launch {
            profileRepository.updateProfileOrder(sorted.map { it.id })
        }
    }

    /**
     * E2E test for DNS-tunneled profiles: starts a real tunnel with the first resolver,
     * performs a handshake and HTTP/SSH verification, then reports total latency.
     */
    private suspend fun testProfileE2e(profile: ServerProfile): PingResult {
        // Honor Global DNS override so the test mirrors what Connect uses.
        val resolvers = effectiveResolvers(profile)
        if (resolvers.isEmpty()) return PingResult.Error(tr(R.string.main_view_model_no_resolver))

        // Try resolvers in order — if the first is geo-blocked / rate-limited
        // right now, the profile can still work through a later one, so we
        // shouldn't mark the whole profile as failed on the first resolver's
        // error. Stop at the first success; otherwise surface the last error.
        // Hard-bound total time via E2E_TOTAL_BUDGET_MS so a profile with many
        // dead resolvers doesn't stall the ping job: remaining resolvers are
        // skipped once the budget is exhausted.
        val budgetStart = System.currentTimeMillis()
        var lastError = tr(R.string.main_view_model_failed)
        for ((index, resolver) in resolvers.withIndex()) {
            val elapsed = System.currentTimeMillis() - budgetStart
            val remainingBudget = E2E_TOTAL_BUDGET_MS - elapsed
            if (remainingBudget <= 1000L) {
                lastError = tr(R.string.main_view_model_timeout_of_resolvers_tried, index, resolvers.size)
                break
            }
            val perResolverTimeout = minOf(E2E_TIMEOUT_MS, remainingBudget)
            try {
                // Use the *isolated* variant: spins up an ephemeral DNSTT/NoizDNS/
                // Vaydns client on a unique port instead of reusing the singleton
                // DnsttBridge / DnsttSocksBridge that the live VPN session owns.
                // Fixes the flaky "Bridge start failed" / port-collision errors
                // seen when testing multiple DNS-tunnel profiles sequentially.
                val result: E2eTestResult = resolverScannerRepository.testResolverE2eIsolated(
                    resolverHost = resolver.host,
                    resolverPort = resolver.port,
                    profile = profile,
                    testUrl = E2E_TEST_URL,
                    timeoutMs = perResolverTimeout,
                    // fullVerification=false: stop after the tunnel warmup
                    // handshake (Noise + KCP + smux + remote Dante SOCKS5
                    // CONNECT for non-SSH, SSH banner read for SSH variants).
                    // That already requires bidirectional data flow through
                    // the entire tunnel stack — strong enough proof of
                    // "reachability" without the false negatives caused by
                    // fetching gstatic.com over a 12s budget.
                    fullVerification = false
                ) { phase ->
                    val prefix = if (resolvers.size > 1) "[${index + 1}/${resolvers.size}] " else ""
                    _uiState.value = _uiState.value.copy(
                        pingResults = _uiState.value.pingResults + (profile.id to PingResult.Testing(prefix + phase))
                    )
                }

                if (result.success) {
                    return PingResult.Success(result.totalMs)
                }
                lastError = result.errorMessage?.take(25) ?: tr(R.string.main_view_model_failed)
            } catch (e: Exception) {
                lastError = e.message?.take(25) ?: tr(R.string.main_view_model_failed)
            }
        }
        return PingResult.Error(lastError)
    }

    /**
     * Simple TCP ping for non-tunnel profiles (SSH, Naive, DOH).
     */
    private suspend fun pingProfileTcp(profile: ServerProfile): PingResult {
        val target = getTcpTarget(profile) ?: return PingResult.Error(tr(R.string.main_view_model_no_target))

        return withContext(Dispatchers.IO) {
            try {
                val socket = Socket()
                val start = System.nanoTime()
                socket.connect(InetSocketAddress(target.first, target.second), 5000)
                val elapsed = (System.nanoTime() - start) / 1_000_000
                socket.close()
                PingResult.Success(elapsed)
            } catch (e: Exception) {
                val msg = when (e) {
                    is java.net.SocketTimeoutException -> tr(R.string.main_view_model_timeout)
                    is java.net.ConnectException -> tr(R.string.main_view_model_refused)
                    is java.net.UnknownHostException -> tr(R.string.main_view_model_dns_failed)
                    else -> e.message?.take(20) ?: tr(R.string.main_view_model_failed)
                }
                PingResult.Error(msg)
            }
        }
    }

    private fun getTcpTarget(profile: ServerProfile): Pair<String, Int>? {
        return when (profile.tunnelType) {
            TunnelType.SSH -> profile.domain to profile.sshPort
            TunnelType.NAIVE_SSH -> profile.domain to profile.naivePort
            TunnelType.NAIVE -> profile.domain to profile.naivePort
            TunnelType.DOH -> {
                val host = try {
                    java.net.URL(profile.dohUrl).host
                } catch (_: Exception) { return null }
                host to 443
            }
            TunnelType.SOCKS5 -> profile.domain to profile.socks5ServerPort
            TunnelType.XRAY -> app.slipnet.trames.core.ShareLinks.parseOrNull(profile.shareLink)
                ?.let { it.host to it.port }
            TunnelType.VLESS -> {
                // Test reachability to the CDN edge — that's what the TLS/WS
                // handshake will hit. Fall back to the configured domain on
                // 443 if the user didn't pin a specific CDN IP.
                val host = profile.cdnIp.takeIf { it.isNotBlank() } ?: profile.domain
                val port = if (profile.cdnPort > 0) profile.cdnPort else 443
                if (host.isBlank()) null else host to port
            }
            else -> null
        }
    }
}
