package app.slipnet.trames

import android.content.Context
import app.slipnet.domain.model.ServerProfile
import app.slipnet.domain.model.TunnelType
import app.slipnet.trames.core.AwgConf
import app.slipnet.trames.core.LocalSocks
import app.slipnet.trames.core.ShareLinks
import app.slipnet.tunnel.CoreProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.ServerSocket
import java.security.SecureRandom

/**
 * Trames: real connection checks.
 *
 * [probe] starts a separate, short-lived core for a profile on a free local
 * port (the running VPN is not touched) and fetches a "204 No Content" page
 * through it. [checkSocks] does the same through an already running SOCKS5
 * proxy, e.g. the one the VPN uses. The time is the full request through the
 * tunnel, the same "real delay" other clients show.
 */
object CoreProbe {
    /** Profile types the probe can start on its own. */
    val PROBE_TYPES = setOf(TunnelType.XRAY, TunnelType.HYSTERIA2, TunnelType.AMNEZIAWG)

    private const val CHECK_TIMEOUT_MS = 8_000

    data class Result(val ok: Boolean, val latencyMs: Long = 0, val error: String? = null)

    suspend fun probe(context: Context, profile: ServerProfile, ipPreference: String = "auto"): Result =
        withContext(Dispatchers.IO) {
            if (profile.tunnelType !in PROBE_TYPES) return@withContext Result(false, error = "unsupported")
            val port = freePort() ?: return@withContext Result(false, error = "no free port")
            val user = randomToken()
            val pass = randomToken()
            val socks = LocalSocks("127.0.0.1", port, user, pass)
            val core = CoreProcess("probe-$port")
            try {
                val started = if (profile.tunnelType == TunnelType.AMNEZIAWG) {
                    val conf = AwgConf.parseOrNull(profile.shareLink)
                        ?: return@withContext Result(false, error = "bad config")
                    core.startAwg(context, conf, socks, false, ipPreference)
                } else {
                    val link = ShareLinks.parseOrNull(profile.shareLink)
                        ?: return@withContext Result(false, error = "bad link")
                    core.start(context, link, socks, false, ipPreference)
                }
                if (started.isFailure) {
                    return@withContext Result(false, error = started.exceptionOrNull()?.message ?: "did not start")
                }
                checkSocks("127.0.0.1", port, user, pass)
            } finally {
                core.stop()
            }
        }

    /** One request through a running SOCKS5 proxy. Blocking. */
    fun checkSocks(host: String, port: Int, user: String?, pass: String?, timeoutMs: Int = CHECK_TIMEOUT_MS): Result {
        val r = app.slipnet.trames.core.SocksCheck.check(host, port, user, pass, timeoutMs)
        return Result(r.ok, r.latencyMs, r.error)
    }

    private fun freePort(): Int? = try {
        ServerSocket(0).use { it.localPort }
    } catch (_: Exception) {
        null
    }

    private val random = SecureRandom()

    private fun randomToken(): String {
        val chars = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return String(CharArray(16) { chars[random.nextInt(chars.length)] })
    }
}
