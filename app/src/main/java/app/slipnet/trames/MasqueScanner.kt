package app.slipnet.trames

import android.content.Context
import app.slipnet.trames.core.LocalSocks
import app.slipnet.trames.core.MasqueConf
import app.slipnet.trames.core.MasqueEndpoints
import app.slipnet.trames.core.SocksCheck
import app.slipnet.tunnel.CoreProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.ServerSocket
import java.security.SecureRandom

/**
 * Trames: finds Cloudflare MASQUE addresses that work from this network.
 * Each target gets a real tunnel (usque with the profile's keys and
 * transport) and one request through it; the time is that request.
 *
 * Few parallel checks: Cloudflare drops quick repeated connections of one
 * device key.
 */
object MasqueScanner {
    fun scan(
        context: Context,
        profileText: String,
        targets: List<String>,
        jobs: Int = 3,
        timeoutMs: Long = 7_000
    ): Flow<WarpScanResult> = channelFlow {
        val base = MasqueConf.parse(profileText)
        val gate = Semaphore(jobs)
        for ((i, target) in targets.withIndex()) {
            launch(Dispatchers.IO) {
                gate.withPermit {
                    send(check(context, base, target, i, timeoutMs))
                }
            }
        }
        // channelFlow completes once every launched check has finished
    }

    private fun check(context: Context, base: MasqueConf, target: String, i: Int, timeoutMs: Long): WarpScanResult {
        val (host, port) = MasqueEndpoints.split(target) ?: return WarpScanResult(target, false, 0)
        val text = base.withEndpoint(host, port)
        val conf = MasqueConf.parse(text)
        val socksPort = try { ServerSocket(0).use { it.localPort } } catch (_: Exception) { return WarpScanResult(target, false, 0) }
        val user = token()
        val pass = token()
        val core = CoreProcess("mscan-$i")
        return try {
            val started = core.startMasque(
                context, conf, text, LocalSocks("127.0.0.1", socksPort, user, pass),
                CoreStarter.MASQUE_DNS, debug = false, startTimeoutMs = timeoutMs
            )
            if (started.isFailure) return WarpScanResult(target, false, 0)
            val r = SocksCheck.check("127.0.0.1", socksPort, user, pass, timeoutMs.toInt())
            WarpScanResult(target, r.ok, r.latencyMs)
        } finally {
            core.stop()
        }
    }

    private fun token(): String {
        val b = ByteArray(8)
        SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }
}
