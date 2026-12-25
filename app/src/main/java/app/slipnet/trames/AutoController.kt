package app.slipnet.trames

import android.content.Context
import app.slipnet.data.local.datastore.PreferencesDataStore
import app.slipnet.domain.model.ChainValidation
import app.slipnet.domain.model.ConnectionState
import app.slipnet.domain.model.ProfileChain
import app.slipnet.domain.model.ServerProfile
import app.slipnet.domain.model.TunnelType
import app.slipnet.domain.repository.ChainRepository
import app.slipnet.domain.repository.ProfileRepository
import app.slipnet.service.VpnConnectionManager
import app.slipnet.util.AppLog as Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Trames: automatic choice of the fastest working connection.
 *
 * - On start, every Xray / Hysteria 2 / AmneziaWG profile is probed with a
 *   real request through its own short-lived core; the fastest one that
 *   answers is connected.
 * - While connected, the active tunnel is checked every minute through the
 *   VPN's own SOCKS port; two failures in a row (or a connection error) switch
 *   at once to the next best. Every 5 minutes the other profiles are probed
 *   again, and the connection moves only if another one is clearly faster
 *   twice in a row (1.5× and 150 ms better), so it does not flap.
 * - DNS tunnels are not probed (they can't run next to another tunnel) and are
 *   used only as a last resort, in list order; while on one, the others are
 *   re-probed every 2 minutes to get back to a normal connection.
 * - The user's chains (such as WARP → own server) are a reserve too, before the
 *   DNS tunnels: they help when the server's address itself is blocked.
 */
@Singleton
class AutoController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val connectionManager: VpnConnectionManager,
    private val profileRepository: ProfileRepository,
    private val chainRepository: ChainRepository,
    private val prefs: PreferencesDataStore
) {
    enum class Phase { IDLE, PROBING, CONNECTING, ACTIVE, FALLBACK, NONE_ALIVE }

    data class State(
        val running: Boolean = false,
        val phase: Phase = Phase.IDLE,
        val currentId: Long? = null,
        val currentName: String? = null,
        val currentLatencyMs: Long? = null,
        val probing: Int = 0,
        val results: Map<Long, CoreProbe.Result> = emptyMap()
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var job: Job? = null
    @Volatile private var switching = false

    private sealed class Next {
        data object Stop : Next()
        data object Rescan : Next()
        data class Switch(val profile: ServerProfile) : Next()
    }

    fun isRunning(): Boolean = job?.isActive == true

    fun start() {
        if (isRunning()) return
        _state.value = State(running = true, phase = Phase.PROBING)
        job = scope.launch {
            try {
                run()
            } finally {
                _state.value = _state.value.copy(running = false, phase = Phase.IDLE, probing = 0)
            }
        }
    }

    /** Stop choosing; the current connection is left as it is. */
    fun stop() {
        job?.cancel()
        job = null
        _state.value = _state.value.copy(running = false, phase = Phase.IDLE, probing = 0)
    }

    // ── main loop ──────────────────────────────────────────────────────────

    private suspend fun run() {
        var preferred: ServerProfile? = null
        while (scope.isActive && job?.isActive != false) {
            val (core, dns) = candidates()
            var connected: ServerProfile? = null
            var results = emptyMap<Long, CoreProbe.Result>()

            if (preferred != null && connectTo(preferred)) {
                connected = preferred
            }
            preferred = null

            if (connected == null) {
                _state.value = _state.value.copy(phase = Phase.PROBING)
                results = probeAll(core)
                val alive = core.filter { results[it.id]?.ok == true }.sortedBy { results[it.id]!!.latencyMs }
                for (p in alive) {
                    if (connectTo(p)) {
                        connected = p
                        break
                    }
                    results = results + (p.id to CoreProbe.Result(false, error = "connect failed"))
                    _state.value = _state.value.copy(results = _state.value.results + results)
                }
            }

            var fallback = false
            var chainName: String? = null
            if (connected == null) {
                for ((chain, layers) in chains()) {
                    if (connectToChain(chain, layers.first())) {
                        // The last layer answers on the local port, so it is the one to check
                        connected = layers.last()
                        chainName = chain.name
                        fallback = true
                        break
                    }
                }
            }
            if (connected == null) {
                for (p in dns) {
                    if (connectTo(p)) {
                        connected = p
                        fallback = true
                        break
                    }
                }
            }

            if (connected == null) {
                Log.w(TAG, "No working connection; retrying in a minute")
                _state.value = _state.value.copy(phase = Phase.NONE_ALIVE, currentId = null, currentName = null)
                if (connectionManager.connectionState.value is ConnectionState.Connected) {
                    switching = true
                    connectionManager.disconnect()
                    switching = false
                }
                delay(60_000)
                continue
            }

            _state.value = _state.value.copy(
                phase = if (fallback) Phase.FALLBACK else Phase.ACTIVE,
                currentId = if (chainName == null) connected.id else null,
                currentName = chainName ?: connected.name,
                currentLatencyMs = if (chainName == null) results[connected.id]?.latencyMs else null
            )
            when (val next = monitor(connected, fallback, chainName)) {
                Next.Stop -> return
                Next.Rescan -> {}
                is Next.Switch -> preferred = next.profile
            }
        }
    }

    /** [chainName]: [current] is the last layer of this chain, not a connection of its own. */
    private suspend fun monitor(current: ServerProfile, fallback: Boolean, chainName: String? = null): Next {
        val label = chainName ?: current.name
        var fails = 0
        var slowRounds = 0
        var lastFull = System.currentTimeMillis()
        val fullEvery = if (fallback) 2 * 60_000L else 5 * 60_000L
        while (true) {
            val event = withTimeoutOrNull(60_000) {
                connectionManager.connectionState.first {
                    !switching && (it is ConnectionState.Error || it is ConnectionState.Disconnected)
                }
            }
            when (event) {
                is ConnectionState.Disconnected -> {
                    Log.i(TAG, "Disconnected outside auto mode: stopping")
                    return Next.Stop
                }
                is ConnectionState.Error -> {
                    Log.w(TAG, "Connection error on $label: switching")
                    if (chainName == null) markDead(current)
                    return Next.Rescan
                }
                else -> {}
            }

            val check = checkActive(current)
            _state.value = _state.value.copy(currentLatencyMs = if (check.ok) check.latencyMs else null)
            if (check.ok) fails = 0 else fails++
            if (fails >= 2) {
                Log.w(TAG, "$label stopped answering (${check.error}): switching")
                if (chainName == null) markDead(current)
                return Next.Rescan
            }

            if (System.currentTimeMillis() - lastFull >= fullEvery) {
                lastFull = System.currentTimeMillis()
                val others = candidates().first.filter { chainName != null || it.id != current.id }
                val results = probeAll(others)
                val best = others.filter { results[it.id]?.ok == true }.minByOrNull { results[it.id]!!.latencyMs }
                if (best != null) {
                    if (fallback) {
                        Log.i(TAG, "Back from the reserve ($label) to ${best.name}")
                        return Next.Switch(best)
                    }
                    val bestMs = results[best.id]!!.latencyMs
                    if (check.ok && check.latencyMs > bestMs * 3 / 2 && check.latencyMs - bestMs > 150) {
                        slowRounds++
                        if (slowRounds >= 2) {
                            Log.i(TAG, "${best.name} is faster (${bestMs} vs ${check.latencyMs} ms): switching")
                            return Next.Switch(best)
                        }
                    } else {
                        slowRounds = 0
                    }
                }
            }
        }
    }

    // ── helpers ────────────────────────────────────────────────────────────

    private suspend fun candidates(): Pair<List<ServerProfile>, List<ServerProfile>> {
        val excluded = prefs.tramesAutoExcluded.first()
        val deviceId = connectionManager.getDeviceId()
        val usable = profileRepository.getAllProfiles().first().filter {
            it.id.toString() !in excluded && !it.isExpired &&
                (it.boundDeviceId.isEmpty() || it.boundDeviceId == deviceId)
        }
        // XDRIVE (through a storage service) is slow and every check costs
        // storage requests: a last resort after the DNS tunnels, like them.
        // So is Opera Proxy: someone else's free servers, TCP only
        val xdrive = usable.filter { CoreStarter.isXDrive(it) || it.tunnelType == TunnelType.OPERA }
        return usable.filter { it.tunnelType in CoreProbe.PROBE_TYPES && it !in xdrive } to
            (usable.filter { it.tunnelType in DNS_TUNNEL_TYPES } + xdrive)
    }

    private suspend fun probeAll(list: List<ServerProfile>): Map<Long, CoreProbe.Result> {
        if (list.isEmpty()) return emptyMap()
        val ipPref = prefs.tramesServerIp.first()
        val gate = Semaphore(3)
        _state.value = _state.value.copy(probing = list.size)
        val out = coroutineScope {
            list.map { p ->
                async {
                    gate.withPermit {
                        val r = CoreProbe.probe(context, p, ipPref)
                        _state.value = _state.value.copy(
                            results = _state.value.results + (p.id to r),
                            probing = (_state.value.probing - 1).coerceAtLeast(0)
                        )
                        p.id to r
                    }
                }
            }.awaitAll().toMap()
        }
        _state.value = _state.value.copy(probing = 0)
        return out
    }

    private suspend fun connectTo(p: ServerProfile): Boolean {
        _state.value = _state.value.copy(phase = Phase.CONNECTING, currentId = p.id, currentName = p.name)
        switching = true
        try {
            val st = connectionManager.connectionState.value
            withContext(Dispatchers.Main) {
                if (st is ConnectionState.Connected || st is ConnectionState.Connecting) {
                    connectionManager.reconnect(p)
                } else {
                    connectionManager.connect(p)
                }
            }
            val result = withTimeoutOrNull(45_000) {
                connectionManager.connectionState.first {
                    (it is ConnectionState.Connected && it.profile.id == p.id) || it is ConnectionState.Error
                }
            }
            val ok = result is ConnectionState.Connected
            if (!ok) Log.w(TAG, "Could not connect ${p.name}: $result")
            return ok
        } finally {
            // let the state settle before monitoring reacts to it
            delay(500)
            switching = false
        }
    }

    /** The user's chains that can run, with their layers, in list order. */
    private suspend fun chains(): List<Pair<ProfileChain, List<ServerProfile>>> {
        val deviceId = connectionManager.getDeviceId()
        val profiles = profileRepository.getAllProfiles().first().associateBy { it.id }
        return chainRepository.getAllChains().first().sortedBy { it.sortOrder }.mapNotNull { chain ->
            val layers = chain.profileIds.mapNotNull { profiles[it] }
            val usable = layers.size == chain.profileIds.size && layers.isNotEmpty() &&
                layers.none { it.isExpired || it.boundDeviceId.isNotEmpty() && it.boundDeviceId != deviceId } &&
                ChainValidation.validate(layers) == null
            if (usable) chain to layers else null
        }
    }

    private suspend fun connectToChain(chain: ProfileChain, first: ServerProfile): Boolean {
        _state.value = _state.value.copy(phase = Phase.CONNECTING, currentId = null, currentName = chain.name)
        switching = true
        try {
            withContext(Dispatchers.Main) { connectionManager.reconnectChain(chain, first) }
            // Two layers start one after another, WARP alone may take 25 s
            val result = withTimeoutOrNull(75_000) {
                connectionManager.connectionState.first {
                    (it is ConnectionState.Connected && it.chainId == chain.id) || it is ConnectionState.Error
                }
            }
            val ok = result is ConnectionState.Connected
            if (!ok) Log.w(TAG, "Could not connect the chain ${chain.name}: $result")
            return ok
        } finally {
            delay(500)
            switching = false
        }
    }

    private suspend fun checkActive(current: ServerProfile): CoreProbe.Result {
        val host = prefs.proxyListenAddress.first()
        val port = prefs.proxyListenPort.first()
        // cores (XDRIVE included, though it runs as a fallback) use the per-session login
        val coreActive = current.tunnelType in CoreProbe.PROBE_TYPES
        val auth = prefs.proxyAuthEnabled.first()
        // Cores use the per-session login; DNS tunnels the user's settings
        val user = if (coreActive) CoreSession.username else if (auth) prefs.proxyAuthUsername.first() else null
        val pass = if (coreActive) CoreSession.password else if (auth) prefs.proxyAuthPassword.first() else null
        return withContext(Dispatchers.IO) { CoreProbe.checkSocks(host, port, user, pass, CoreStarter.checkTimeoutMs(current)) }
    }

    private fun markDead(p: ServerProfile) {
        _state.value = _state.value.copy(results = _state.value.results + (p.id to CoreProbe.Result(false, error = "failed")))
    }

    companion object {
        private const val TAG = "AutoController"

        /** Last-resort profiles: DNS tunnels (and their SSH variants). */
        val DNS_TUNNEL_TYPES = setOf(
            TunnelType.DNSTT, TunnelType.DNSTT_SSH, TunnelType.NOIZDNS, TunnelType.NOIZDNS_SSH,
            TunnelType.VAYDNS, TunnelType.VAYDNS_SSH, TunnelType.SLIPSTREAM, TunnelType.SLIPSTREAM_SSH,
            TunnelType.SOAR, TunnelType.SOAR_SSH
        )
    }
}
