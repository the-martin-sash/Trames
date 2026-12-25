package app.slipnet.tunnel

import android.content.Context
import app.slipnet.trames.core.AwgConf
import app.slipnet.trames.core.CoreLink
import app.slipnet.trames.core.HysteriaConfig
import app.slipnet.trames.core.LocalSocks
import app.slipnet.trames.core.MasqueConf
import app.slipnet.trames.core.OperaConf
import app.slipnet.trames.core.XrayConfig
import app.slipnet.util.AppLog as Log
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket


/**
 * Trames: runs an external core as a child process with one local SOCKS5
 * inbound (TCP + UDP): the official Xray-core or Hysteria 2 client, or the
 * AmneziaWG helper (amneziawg-go on a userspace stack).
 *
 * The binaries ship in jniLibs (libxray.so, libhysteria.so, libawg.so) and are
 * started from nativeLibraryDir, like NaiveProxy. The child runs under the
 * app's UID, so the VPN's addDisallowedApplication(self) keeps its sockets out
 * of the tunnel.
 */
object CoreBridge {
    const val XRAY_BINARY = "libxray.so"
    const val HYSTERIA_BINARY = "libhysteria.so"
    const val AWG_BINARY = "libawg.so"
    const val USQUE_BINARY = "libusque.so"
    const val OPERA_BINARY = "libopera.so"
    /** Every core that can be left behind by a crashed app process. */
    internal val BINARIES = listOf(XRAY_BINARY, HYSTERIA_BINARY, AWG_BINARY, USQUE_BINARY, OPERA_BINARY)
    internal const val START_TIMEOUT_MS = 15_000L
    internal val ansi = Regex("\u001B\\[[0-9;]*m")

    /** Routine AmneziaWG chatter that would flood the 500-line in-app log. */
    private val noise = listOf(
        "Routine:", "UAPI: Updating", "UAPI: Created", "UAPI: Adding allowedip",
        "UAPI: Removing all peers", "Sending keepalive packet", "Receiving keepalive packet",
        "Interface up requested", "UDP bind has been updated",
        // usque's userspace stack: harmless, about once a minute
        "Martian packet dropped"
    )

    fun isNoise(line: String): Boolean = noise.any { line.contains(it) }

    /** The core the VPN is using. */
    private val main = CoreProcess("core", primary = true)

    val isReady: Boolean get() = main.isReady
    val activeName: String? get() = main.activeName

    fun start(
        context: Context, link: CoreLink, socks: LocalSocks, debug: Boolean = false,
        ipPreference: String = "auto", upstream: LocalSocks? = null
    ) = main.start(context, link, socks, debug, ipPreference, upstream)

    fun startAwg(
        context: Context, conf: AwgConf, socks: LocalSocks, debug: Boolean = false,
        ipPreference: String = "auto", upstream: LocalSocks? = null
    ) = main.startAwg(context, conf, socks, debug, ipPreference, upstream)

    fun startMasque(
        context: Context, conf: MasqueConf, configText: String, socks: LocalSocks, dns: List<String>,
        debug: Boolean = false, startTimeoutMs: Long = START_TIMEOUT_MS, upstream: LocalSocks? = null
    ) = main.startMasque(context, conf, configText, socks, dns, debug, startTimeoutMs, upstream)

    fun startOpera(
        context: Context, conf: OperaConf, socks: LocalSocks, debug: Boolean = false, upstream: LocalSocks? = null
    ) = main.startOpera(context, conf, socks, debug, upstream)

    fun stop() = main.stop()
    fun isRunning(): Boolean = main.isRunning()
    fun isClientHealthy(): Boolean = main.isClientHealthy()
    fun recentOutput(): List<String> = main.recentOutput()

    fun coreDir(context: Context): File = File(context.noBackupFilesDir, "core").apply { mkdirs() }

    /**
     * Server address for [preference]: "auto" (IPv4 first), "prefer_v6",
     * "v4" (IPv4 only) or "v6" (IPv6 only).
     */
    fun resolve(host: String, preference: String = "auto"): String {
        if (CoreLink.isIpLiteral(host)) {
            val v6 = host.contains(':')
            if (preference == "v6" && !v6) throw RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_ip_literal_v4, host))
            if (preference == "v4" && v6) throw RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_ip_literal_v6, host))
            return host
        }
        val all = try {
            InetAddress.getAllByName(host).toList()
        } catch (e: Exception) {
            throw RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_cannot_resolve, host))
        }
        val v4 = all.filterIsInstance<Inet4Address>()
        val v6 = all.filterIsInstance<java.net.Inet6Address>()
        val chosen = when (preference) {
            "v4" -> v4.firstOrNull() ?: throw RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_no_ipv4, host))
            "v6" -> v6.firstOrNull() ?: throw RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_no_ipv6, host))
            "prefer_v6" -> v6.firstOrNull() ?: v4.firstOrNull()
            else -> v4.firstOrNull() ?: v6.firstOrNull()
        } ?: throw RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_cannot_resolve, host))
        // Drop any %scope suffix of a link-local address
        return (chosen.hostAddress ?: throw RuntimeException("No addresses")).substringBefore('%')
    }

    fun pidOf(proc: Process): Int? = try {
        val field = proc.javaClass.getDeclaredField("pid")
        field.isAccessible = true
        field.getInt(proc)
    } catch (_: Exception) {
        null
    }
}

/**
 * One external core process (see [CoreBridge]). The VPN uses the primary
 * instance; connection probes start short-lived extra ones on other ports.
 */
class CoreProcess(private val tag: String, private val primary: Boolean = false) {
    private val TAG = "Core[$tag]"

    @Volatile private var process: Process? = null
    @Volatile var isReady = false
        private set
    @Volatile private var lastLines = ArrayDeque<String>()
    @Volatile var activeName: String? = null
        private set
    /** Trames: the UDP relay of a chained Hysteria 2 layer, or opera-proxy behind its Xray. */
    @Volatile private var relay: CoreProcess? = null

    /** Xray / Hysteria 2 for a share link. Blocking: call from Dispatchers.IO. */
    fun start(
        context: Context,
        link: CoreLink,
        socks: LocalSocks,
        debug: Boolean = false,
        ipPreference: String = "auto",
        upstream: LocalSocks? = null
    ): Result<Unit> {
        stop()
        if (upstream != null && !link.protocol.usesXray) return startHysteriaChained(context, link, socks, debug, ipPreference, upstream)
        val useXray = link.protocol.usesXray
        val coreName = if (useXray) "Xray" else "Hysteria 2"
        Log.i(TAG, "Starting $coreName: ${link.label} -> ${link.endpoint}, SOCKS ${socks.host}:${socks.port}")
        val serverIp = try {
            // Through a previous chain layer the name is resolved at its far end
            // XDRIVE's address is never dialled (traffic goes to the storage)
            if (upstream != null || link.network == app.slipnet.trames.core.XDrive.NETWORK) link.host
            else CoreBridge.resolve(link.host, ipPreference)
        } catch (e: Exception) {
            return Result.failure(RuntimeException(e.message ?: "Cannot resolve server '${link.host}'"))
        }
        val config = try {
            if (useXray) XrayConfig.build(link, serverIp, socks, if (debug) "info" else "warning", upstream)
            else HysteriaConfig.build(link, serverIp, socks)
        } catch (e: Exception) {
            return Result.failure(RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_err_bad_link, e.message ?: "")))
        }
        return launch(
            context = context,
            coreName = coreName,
            binaryName = if (useXray) CoreBridge.XRAY_BINARY else CoreBridge.HYSTERIA_BINARY,
            configName = if (useXray) "xray.json" else "hysteria.json",
            config = config,
            args = { path ->
                if (useXray) listOf("run", "-c", path)
                else listOf("client", "-c", path, "--disable-update-check")
            },
            socks = socks,
            readyMarker = null,
            debug = debug
        )
    }

    /**
     * Hysteria 2 behind a previous layer. The official client can't use a
     * proxy, so an Xray UDP relay on 127.0.0.1 forwards its QUIC as SOCKS5
     * UDP through [upstream]. (Xray's own Hysteria 2 client was tried: through
     * a proxy it never reconnects once its QUIC connection is gone.)
     * One server port: port hopping isn't used in a chain.
     */
    private fun startHysteriaChained(
        context: Context,
        link: CoreLink,
        socks: LocalSocks,
        debug: Boolean,
        ipPreference: String,
        upstream: LocalSocks
    ): Result<Unit> {
        Log.i(TAG, "Starting Hysteria 2 through the previous layer: ${link.label} -> ${link.host}:${link.port}, SOCKS ${socks.host}:${socks.port}")
        // Resolved here like AmneziaWG's endpoint; if local DNS fails the
        // name goes to the previous layer
        val serverAddress = try { CoreBridge.resolve(link.host, ipPreference) } catch (_: Exception) { link.host }
        val relayPort = try {
            java.net.DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        } catch (e: Exception) {
            return Result.failure(RuntimeException(e.message ?: "No free UDP port"))
        }
        val relayProcess = CoreProcess("$tag-relay")
        val relayResult = relayProcess.launch(
            context = context,
            coreName = "Xray (UDP relay)",
            binaryName = CoreBridge.XRAY_BINARY,
            configName = "relay.json",
            config = XrayConfig.udpRelay(relayPort, serverAddress, link.port, upstream, if (debug) "info" else "warning"),
            args = { path -> listOf("run", "-c", path) },
            socks = LocalSocks("127.0.0.1", relayPort),
            readyMarker = "started",
            debug = debug,
            checkPort = false
        )
        if (relayResult.isFailure) return relayResult
        relay = relayProcess
        val config = try {
            HysteriaConfig.build(link, serverAddress, socks, relayPort = relayPort)
        } catch (e: Exception) {
            stop()
            return Result.failure(RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_err_bad_link, e.message ?: "")))
        }
        val result = launch(
            context = context,
            coreName = "Hysteria 2",
            binaryName = CoreBridge.HYSTERIA_BINARY,
            configName = "hysteria.json",
            config = config,
            args = { path -> listOf("client", "-c", path, "--disable-update-check") },
            socks = socks,
            readyMarker = null,
            debug = debug,
            keepRelay = true
        )
        if (result.isFailure) stop()
        return result
    }

    /** AmneziaWG / WireGuard. Ready only after a completed handshake. */
    fun startAwg(
        context: Context,
        conf: AwgConf,
        socks: LocalSocks,
        debug: Boolean = false,
        ipPreference: String = "auto",
        upstream: LocalSocks? = null
    ): Result<Unit> {
        stop()
        Log.i(TAG, "Starting AmneziaWG: ${conf.label} -> ${conf.endpoint}, SOCKS ${socks.host}:${socks.port}")
        val warpV6 = app.slipnet.trames.core.WarpEndpoints.DEFAULT_ENDPOINT_V6
        val serverIp = try {
            if (conf.isWarp && ipPreference == "v6" && CoreLink.isIpLiteral(conf.endpointHost) && !conf.endpointHost.contains(':')) {
                // An IPv4 WARP endpoint with "IPv6 only": use WARP's IPv6 anycast address
                warpV6
            } else {
                CoreBridge.resolve(conf.endpointHost, ipPreference)
            }
        } catch (e: Exception) {
            if (conf.isWarp) {
                // WARP's API name is often filtered; its anycast addresses are stable.
                if (ipPreference == "v6" || ipPreference == "prefer_v6") warpV6 else "162.159.192.1"
            } else {
                return Result.failure(RuntimeException(e.message ?: "Cannot resolve server '${conf.endpointHost}'"))
            }
        }
        val config = conf.toRunJson(serverIp, socks, if (debug) "verbose" else "error", upstream = upstream)
        return launch(
            context = context,
            coreName = conf.version,
            binaryName = CoreBridge.AWG_BINARY,
            configName = "awg.json",
            config = config,
            args = { path -> listOf("run", "-c", path) },
            socks = socks,
            readyMarker = "READY",
            debug = debug
        )
    }

    /**
     * Cloudflare WARP over MASQUE (usque). Ready once the tunnel to Cloudflare
     * is up, not merely when the local SOCKS port listens.
     */
    fun startMasque(
        context: Context,
        conf: MasqueConf,
        configText: String,
        socks: LocalSocks,
        dns: List<String>,
        debug: Boolean = false,
        startTimeoutMs: Long = CoreBridge.START_TIMEOUT_MS,
        upstream: LocalSocks? = null
    ): Result<Unit> {
        stop()
        conf.problem()?.let {
            return Result.failure(RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_err_masque_endpoint)))
        }
        Log.i(TAG, "Starting MASQUE: ${conf.label} -> ${conf.endpoint}${if (conf.sni.isNotEmpty()) " SNI " + conf.sni else ""}, SOCKS ${socks.host}:${socks.port}${if (upstream != null) ", through the previous layer (Xray)" else ""}")
        // Behind a previous chain layer: Xray's MASQUE client, it can dial
        // through a proxy. It connects on the first request.
        if (upstream != null) return launch(
            context = context,
            coreName = conf.label,
            binaryName = CoreBridge.XRAY_BINARY,
            configName = "masque-xray.json",
            config = XrayConfig.masque(conf, socks, dns, if (debug) "info" else "warning", upstream),
            args = { path -> listOf("run", "-c", path) },
            socks = socks,
            readyMarker = null,
            debug = debug
        )
        return launch(
            context = context,
            coreName = conf.label,
            binaryName = CoreBridge.USQUE_BINARY,
            configName = "masque.json",
            config = configText,
            args = { path -> conf.socksArgs(path, socks, dns) },
            socks = socks,
            readyMarker = MasqueConf.READY_MARKER,
            debug = debug,
            startTimeoutMs = startTimeoutMs,
            env = conf.coreEnv
        )
    }

    /**
     * Opera's free proxies. opera-proxy asks Opera's API for servers, picks one
     * and serves a local HTTP proxy on a random port with a per-session login;
     * Xray in front of it gives the SOCKS5 the VPN needs, with DNS inside the
     * tunnel. Several ways to reach Opera are tried (see [OperaConf.attempts]).
     */
    fun startOpera(
        context: Context,
        conf: OperaConf,
        socks: LocalSocks,
        debug: Boolean = false,
        upstream: LocalSocks? = null
    ): Result<Unit> {
        stop()
        Log.i(TAG, "Starting Opera Proxy: ${conf.label}, SOCKS ${socks.host}:${socks.port}")
        val port = try {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        } catch (e: Exception) {
            return Result.failure(RuntimeException(e.message ?: "No free port"))
        }
        val random = java.security.SecureRandom()
        fun token() = ByteArray(12).also { random.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val local = LocalSocks("127.0.0.1", port, token(), token())
        val system = if (upstream != null || conf.apiAddress.isNotEmpty()) null
            else try { CoreBridge.resolve(OperaConf.API_HOST, "v4") } catch (_: Exception) { null }

        val opera = CoreProcess("$tag-opera")
        relay = opera
        var last: Result<Unit> = Result.failure(RuntimeException("no attempt"))
        val prefs = context.getSharedPreferences("trames_opera", Context.MODE_PRIVATE)
        // Behind another layer it is that layer's network, not the phone's
        val attempts = conf.attempts(system, if (upstream == null) prefs.getString("last", null) else null)
        val step = if (attempts.size > 2 && upstream == null) OperaConf.STEP_SECONDS else 10
        val deadline = android.os.SystemClock.elapsedRealtime() + OperaConf.TOTAL_MS
        // SNIs with which Opera gave its servers, but none of them answered
        val noServer = hashSetOf<String>()
        var noRegion = false
        for (attempt in attempts) {
            val (sni, api) = attempt
            // Another API address would give the same servers
            if (sni in noServer) continue
            val left = deadline - android.os.SystemClock.elapsedRealtime()
            if (left < 5_000L) break
            // stop() was called meanwhile
            if (relay !== opera) return Result.failure(RuntimeException("cancelled"))
            Log.i(TAG, "Opera Proxy: trying ${if (sni.isEmpty()) "without SNI" else "SNI $sni"}${if (api.isNotEmpty()) ", API at $api" else ""}")
            last = opera.launch(
                context = context,
                coreName = "Opera Proxy",
                binaryName = CoreBridge.OPERA_BINARY,
                configName = "opera.txt",
                config = "",
                args = { conf.args(port, sni, api, debug, upstream, step) },
                socks = local,
                readyMarker = OperaConf.READY_MARKER,
                debug = debug,
                startTimeoutMs = minOf(OperaConf.ATTEMPT_MS, left),
                env = mapOf(OperaConf.AUTH_ENV to "${local.username}:${local.password}")
            )
            if (last.isSuccess) {
                if (upstream == null) prefs.edit().putString("last", conf.key(attempt)).apply()
                break
            }
            Log.w(TAG, "Opera Proxy: ${last.exceptionOrNull()?.message}")
            when (OperaConf.failure(opera.recentOutput())) {
                OperaConf.Failure.NO_REGION -> noRegion = true
                OperaConf.Failure.NO_SERVER -> noServer += sni
                OperaConf.Failure.OTHER -> {}
            }
            if (noRegion) break // Opera answered: another way to ask changes nothing
        }
        if (last.isFailure) {
            stop()
            return Result.failure(RuntimeException(when {
                noRegion -> app.slipnet.util.tr(app.slipnet.R.string.trames_err_opera_region, app.slipnet.util.tr(when (conf.country) {
                    "AM" -> app.slipnet.R.string.trames_opera_am
                    "AS" -> app.slipnet.R.string.trames_opera_as
                    else -> app.slipnet.R.string.trames_opera_eu
                }))
                noServer.isNotEmpty() -> app.slipnet.util.tr(
                    if (upstream == null) app.slipnet.R.string.trames_err_opera_servers else app.slipnet.R.string.trames_err_opera_servers_chain
                )
                else -> app.slipnet.util.tr(app.slipnet.R.string.trames_err_opera, last.exceptionOrNull()?.message ?: "")
            }))
        }
        if (relay !== opera) {
            opera.stop()
            return Result.failure(RuntimeException("cancelled"))
        }
        val result = launch(
            context = context,
            coreName = conf.label,
            binaryName = CoreBridge.XRAY_BINARY,
            configName = "opera-xray.json",
            config = XrayConfig.opera(local, socks, if (debug) "info" else "warning"),
            args = { path -> listOf("run", "-c", path) },
            socks = socks,
            readyMarker = null,
            debug = debug,
            keepRelay = true
        )
        if (result.isFailure) stop()
        else if (primary) opera.process?.let { appendPid(context, it) }
        return result
    }

    internal fun launch(
        context: Context,
        coreName: String,
        binaryName: String,
        configName: String,
        config: String,
        args: (String) -> List<String>,
        socks: LocalSocks,
        readyMarker: String?,
        debug: Boolean,
        startTimeoutMs: Long = CoreBridge.START_TIMEOUT_MS,
        env: Map<String, String> = emptyMap(),
        // false: ready on the marker alone (a UDP-only relay has no TCP port)
        checkPort: Boolean = true,
        // true: the relay started just before belongs to this launch
        keepRelay: Boolean = false
    ): Result<Unit> {
        val binary = File(context.applicationInfo.nativeLibraryDir, binaryName)
        if (!binary.exists()) {
            return Result.failure(RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_err_core_missing, coreName)))
        }
        if (primary) killStale(context)
        if (checkPort && !waitForPortAvailable(socks.port)) {
            return Result.failure(RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_err_port_busy, socks.port)))
        }
        if (!keepRelay) stopRelay()
        val dir = CoreBridge.coreDir(context)
        val configFile = File(dir, if (primary) configName else "$tag-$configName")
        configFile.writeText(config)
        configFile.setReadable(false, false)
        configFile.setReadable(true, true)

        return try {
            val pb = ProcessBuilder(listOf(binary.absolutePath) + args(configFile.absolutePath))
                .directory(dir)
                .redirectErrorStream(true)
            pb.environment()["XRAY_LOCATION_ASSET"] = dir.absolutePath
            pb.environment().putAll(env)
            pb.environment()["HYSTERIA_LOG_LEVEL"] = if (debug) "debug" else "info"
            pb.environment()["NO_COLOR"] = "1"
            isReady = false
            lastLines = ArrayDeque()
            val markerSeen = java.util.concurrent.atomic.AtomicBoolean(false)
            val proc = pb.start()
            process = proc
            activeName = coreName
            if (primary) writePid(context, proc)

            Thread({
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                        while (true) {
                            val raw = reader.readLine() ?: break
                            val line = raw.replace(CoreBridge.ansi, "")
                            if (line.isBlank()) continue
                            remember(line)
                            if (readyMarker != null && line.contains(readyMarker)) markerSeen.set(true)
                            if ((debug && !CoreBridge.isNoise(line)) || line.contains("rror") || line.contains("FATAL") ||
                                line.contains("arning") || line.startsWith("HANDSHAKE") || line.startsWith("READY")
                            ) {
                                Log.d(TAG, line)
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (process != null) Log.w(TAG, "Core output reader stopped: ${e.message}")
                }
            }, "core-output").also { it.isDaemon = true; it.start() }

            val deadline = System.currentTimeMillis() + startTimeoutMs
            while (System.currentTimeMillis() < deadline) {
                if (!proc.isAlive) {
                    Thread.sleep(100) // let the reader drain the last lines
                    val reason = lastError() ?: "exit code ${proc.exitValue()}"
                    stop()
                    configFile.delete()
                    return Result.failure(RuntimeException("$coreName: ${explain(reason)}"))
                }
                if ((readyMarker == null || markerSeen.get()) && (!checkPort || canConnect(socks.port))) {
                    isReady = true
                    break
                }
                Thread.sleep(150)
            }
            configFile.delete()
            if (!isReady) {
                val reason = lastError()
                stop()
                return Result.failure(RuntimeException(app.slipnet.util.tr(app.slipnet.R.string.trames_err_did_not_start, coreName) + (reason?.let { ": " + explain(it) } ?: "")))
            }
            Log.i(TAG, "$coreName ready on ${socks.host}:${socks.port}")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start $coreName", e)
            configFile.delete()
            stop()
            Result.failure(e)
        }
    }

    private fun stopRelay() {
        val r = relay
        relay = null
        r?.stop()
    }

    fun stop() {
        stopRelay()
        val p = process
        process = null
        isReady = false
        activeName = null
        if (p != null) {
            try {
                p.destroy()
                // up to 1 s: usque closes its Cloudflare session on SIGTERM
                for (i in 0 until 20) {
                    if (!p.isAlive) break
                    Thread.sleep(50)
                }
                if (p.isAlive) p.destroyForcibly()
                Log.d(TAG, "Core process stopped")
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping core", e)
            }
        }
    }

    fun isRunning(): Boolean = process?.isAlive == true && (relay?.isRunning() ?: true)

    fun isClientHealthy(): Boolean = isRunning() && isReady

    /** Last lines of core output, for error reports. */
    fun recentOutput(): List<String> = synchronized(this) { lastLines.toList() }

    private fun remember(line: String) {
        synchronized(this) {
            lastLines.addLast(line.take(300))
            while (lastLines.size > 30) lastLines.removeFirst()
        }
    }

    private fun lastError(): String? {
        val lines = recentOutput()
        val hit = lines.lastOrNull { it.startsWith("ERROR ") }?.removePrefix("ERROR ")
            ?: lines.lastOrNull {
                it.contains("Failed", true) || it.contains("error", true) || it.contains("FATAL") || it.contains("fatal")
            } ?: lines.lastOrNull()
        return hit?.let { cleanup(it) }
    }

    /** Known core messages in the user's language. */
    private fun explain(reason: String): String = when {
        reason.contains("no handshake", ignoreCase = true) ->
            app.slipnet.util.tr(app.slipnet.R.string.trames_err_no_handshake)
        reason.contains("upstream proxy refused UDP", ignoreCase = true) ->
            app.slipnet.util.tr(app.slipnet.R.string.trames_err_upstream_udp)
        reason.contains("no recent network activity", ignoreCase = true) ||
            reason.contains("handshake did not complete", ignoreCase = true) ||
            reason.contains("i/o timeout", ignoreCase = true) && reason.contains("tunnel", ignoreCase = true) ->
            app.slipnet.util.tr(app.slipnet.R.string.trames_err_masque_timeout)
        reason.contains("Tunnel connection failed", ignoreCase = true) ->
            app.slipnet.util.tr(app.slipnet.R.string.trames_err_masque_refused, reason.substringAfter("failed:").trim())
        reason.contains("connection refused", ignoreCase = true) ->
            app.slipnet.util.tr(app.slipnet.R.string.trames_err_refused, reason)
        else -> reason
    }

    private fun cleanup(line: String): String {
        return line
            .replace(Regex("^\\d{4}[-/]\\d{2}[-/]\\d{2}[T ][0-9:.+\\-]+\\s*"), "")
            .replace(Regex("^UTC\\s+"), "")
            .replace(Regex("^(\\[\\w+]|INFO|WARN|ERROR|FATAL)\\s*"), "")
            .trim()
            .take(240)
    }

    private fun canConnect(port: Int): Boolean = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 300); true }
    } catch (_: Exception) {
        false
    }

    private fun waitForPortAvailable(port: Int, maxWaitMs: Long = 5000): Boolean {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < maxWaitMs) {
            if (!isPortInUse(port)) return true
            Thread.sleep(200)
        }
        return !isPortInUse(port)
    }

    private fun isPortInUse(port: Int): Boolean = try {
        ServerSocket(port).use { false }
    } catch (_: Exception) {
        true
    }

    // A core left over from a crashed app process would keep the port busy.
    private fun pidFile(context: Context) = File(CoreBridge.coreDir(context), "core.pid")

    private fun writePid(context: Context, proc: Process) {
        val pid = CoreBridge.pidOf(proc) ?: return
        try { pidFile(context).writeText(pid.toString()) } catch (_: Exception) {}
    }

    private fun appendPid(context: Context, proc: Process) {
        val pid = CoreBridge.pidOf(proc) ?: return
        try { pidFile(context).appendText("\n$pid") } catch (_: Exception) {}
    }

    private fun killStale(context: Context) {
        val f = pidFile(context)
        val pids = try { f.readLines().mapNotNull { it.trim().toIntOrNull() } } catch (_: Exception) { return }
        f.delete()
        for (pid in pids) {
            try {
                val cmdline = File("/proc/$pid/cmdline").readText()
                if (CoreBridge.BINARIES.any { cmdline.contains(it) }) {
                    android.os.Process.killProcess(pid)
                    Log.w(TAG, "Killed stale core process $pid")
                    Thread.sleep(200)
                }
            } catch (_: Exception) {
            }
        }
    }

}
