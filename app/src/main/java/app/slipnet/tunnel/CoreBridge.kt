package app.slipnet.tunnel

import android.content.Context
import app.slipnet.trames.core.CoreLink
import app.slipnet.trames.core.CoreProtocol
import app.slipnet.trames.core.HysteriaConfig
import app.slipnet.trames.core.LocalSocks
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
 * Trames: runs the official Xray-core or Hysteria 2 client as a child process.
 *
 * Both binaries ship in jniLibs as libxray.so / libhysteria.so (downloaded and
 * hash-checked by CI from the projects' own GitHub releases) and are started
 * from nativeLibraryDir, like NaiveProxy. Each exposes one local SOCKS5
 * inbound (TCP + UDP); nothing else listens — no API, no stats.
 *
 * The child runs under the app's UID, so the VPN's addDisallowedApplication(self)
 * keeps its own sockets out of the tunnel.
 */
object CoreBridge {
    private const val TAG = "CoreBridge"
    private const val XRAY_BINARY = "libxray.so"
    private const val HYSTERIA_BINARY = "libhysteria.so"
    private const val START_TIMEOUT_MS = 15_000L

    private val ansi = Regex("\u001B\\[[0-9;]*m")

    @Volatile private var process: Process? = null
    @Volatile var isReady = false
        private set
    @Volatile private var lastLines = ArrayDeque<String>()
    @Volatile var activeProtocol: CoreProtocol? = null
        private set

    /**
     * Start the core for [link] and wait until its SOCKS5 inbound accepts
     * connections. Blocking: call from Dispatchers.IO.
     */
    fun start(context: Context, link: CoreLink, socks: LocalSocks, debug: Boolean = false): Result<Unit> {
        stop()
        val useXray = link.protocol.usesXray
        val binaryName = if (useXray) XRAY_BINARY else HYSTERIA_BINARY
        val coreName = if (useXray) "Xray" else "Hysteria 2"

        Log.i(TAG, "Starting $coreName: ${link.label} -> ${link.endpoint}, SOCKS ${socks.host}:${socks.port}")

        val binary = File(context.applicationInfo.nativeLibraryDir, binaryName)
        if (!binary.exists()) {
            return Result.failure(RuntimeException("$coreName core is missing from this build ($binaryName)"))
        }
        killStale(context)
        if (!waitForPortAvailable(socks.port)) {
            return Result.failure(RuntimeException("Port ${socks.port} is in use"))
        }

        // Resolve here: Go's resolver can't read the system DNS on Android.
        val serverIp = try {
            resolve(link.host)
        } catch (e: Exception) {
            return Result.failure(RuntimeException("Cannot resolve server '${link.host}'"))
        }
        Log.i(TAG, "Resolved ${link.host} -> $serverIp")

        val dir = File(context.noBackupFilesDir, "core").apply { mkdirs() }
        val configFile = File(dir, if (useXray) "xray.json" else "hysteria.json")
        val config = try {
            if (useXray) {
                XrayConfig.build(link, serverIp, socks, if (debug) "info" else "warning")
            } else {
                HysteriaConfig.build(link, serverIp, socks)
            }
        } catch (e: Exception) {
            return Result.failure(RuntimeException("Bad link: ${e.message}"))
        }
        configFile.writeText(config)
        configFile.setReadable(false, false)
        configFile.setReadable(true, true)

        val args = if (useXray) {
            listOf(binary.absolutePath, "run", "-c", configFile.absolutePath)
        } else {
            listOf(binary.absolutePath, "client", "-c", configFile.absolutePath, "--disable-update-check")
        }

        return try {
            val pb = ProcessBuilder(args)
                .directory(dir)
                .redirectErrorStream(true)
            pb.environment()["XRAY_LOCATION_ASSET"] = dir.absolutePath
            pb.environment()["HYSTERIA_LOG_LEVEL"] = if (debug) "debug" else "info"
            pb.environment()["NO_COLOR"] = "1"
            isReady = false
            lastLines = ArrayDeque()
            val proc = pb.start()
            process = proc
            activeProtocol = link.protocol
            writePid(context, proc)

            Thread({
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                        while (true) {
                            val raw = reader.readLine() ?: break
                            val line = raw.replace(ansi, "")
                            if (line.isBlank()) continue
                            remember(line)
                            if (debug || line.contains("rror") || line.contains("FATAL") || line.contains("arning")) {
                                Log.d(TAG, line)
                            }
                        }
                    }
                } catch (e: Exception) {
                    if (process != null) Log.w(TAG, "Core output reader stopped: ${e.message}")
                }
            }, "core-output").also { it.isDaemon = true; it.start() }

            // Wait for the SOCKS inbound
            val deadline = System.currentTimeMillis() + START_TIMEOUT_MS
            while (System.currentTimeMillis() < deadline) {
                if (!proc.isAlive) {
                    val reason = lastError() ?: "exit code ${proc.exitValue()}"
                    stop()
                    return Result.failure(RuntimeException("$coreName stopped: $reason"))
                }
                if (canConnect(socks.port)) {
                    isReady = true
                    break
                }
                Thread.sleep(150)
            }
            configFile.delete()
            if (!isReady) {
                val reason = lastError()
                stop()
                return Result.failure(RuntimeException("$coreName did not start" + (reason?.let { ": $it" } ?: "")))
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

    fun stop() {
        val p = process
        process = null
        isReady = false
        activeProtocol = null
        if (p != null) {
            try {
                p.destroy()
                for (i in 0 until 10) {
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

    fun isRunning(): Boolean = process?.isAlive == true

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
        val hit = lines.lastOrNull {
            it.contains("Failed", true) || it.contains("error", true) || it.contains("FATAL") || it.contains("fatal")
        } ?: lines.lastOrNull()
        return hit?.let { cleanup(it) }
    }

    private fun cleanup(line: String): String {
        // Drop timestamps and level prefixes; keep the message readable in a snackbar
        return line
            .replace(Regex("^\\d{4}[-/]\\d{2}[-/]\\d{2}[T ][0-9:.+\\-]+\\s*"), "")
            .replace(Regex("^(\\[\\w+]|INFO|WARN|ERROR|FATAL)\\s*"), "")
            .trim()
            .take(200)
    }

    private fun resolve(host: String): String {
        if (CoreLink.isIpLiteral(host)) return host
        val all = InetAddress.getAllByName(host)
        val chosen = all.firstOrNull { it is Inet4Address } ?: all.firstOrNull()
            ?: throw RuntimeException("No addresses")
        return chosen.hostAddress ?: throw RuntimeException("No addresses")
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
    private fun pidFile(context: Context) = File(File(context.noBackupFilesDir, "core"), "core.pid")

    private fun writePid(context: Context, proc: Process) {
        val pid = pidOf(proc) ?: return
        try { pidFile(context).writeText(pid.toString()) } catch (_: Exception) {}
    }

    private fun killStale(context: Context) {
        val f = pidFile(context)
        val pid = try { f.readText().trim().toInt() } catch (_: Exception) { null } ?: return
        f.delete()
        try {
            val cmdline = File("/proc/$pid/cmdline").readText()
            if (cmdline.contains(XRAY_BINARY) || cmdline.contains(HYSTERIA_BINARY)) {
                android.os.Process.killProcess(pid)
                Log.w(TAG, "Killed stale core process $pid")
                Thread.sleep(200)
            }
        } catch (_: Exception) {
        }
    }

    private fun pidOf(proc: Process): Int? = try {
        val field = proc.javaClass.getDeclaredField("pid")
        field.isAccessible = true
        field.getInt(proc)
    } catch (_: Exception) {
        null
    }
}
