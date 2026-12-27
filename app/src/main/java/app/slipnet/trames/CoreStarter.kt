package app.slipnet.trames

import android.content.Context
import app.slipnet.domain.model.ServerProfile
import app.slipnet.domain.model.TunnelType
import app.slipnet.trames.core.AwgConf
import app.slipnet.trames.core.LocalSocks
import app.slipnet.trames.core.MasqueConf
import app.slipnet.trames.core.OperaConf
import app.slipnet.trames.core.ShareLinks
import app.slipnet.tunnel.CoreBridge
import app.slipnet.tunnel.CoreProcess

/**
 * Trames: starts the right external core for a profile — the VPN's own core
 * ([process] = null) or an extra one (probes, chain layers). Blocking: call
 * from Dispatchers.IO.
 */
object CoreStarter {
    /** Resolvers used inside a MASQUE tunnel (WARP's own DNS). */
    val MASQUE_DNS = listOf("1.1.1.1", "1.0.0.1")

    /** Xray profile on the XDRIVE transport (traffic through a storage service). */
    fun isXDrive(profile: ServerProfile): Boolean =
        profile.tunnelType == TunnelType.XRAY &&
            ShareLinks.parseOrNull(profile.shareLink)?.let { app.slipnet.trames.core.XDrive.isXDrive(it) } == true

    /** The core runs, but a request through the tunnel failed with [error]. */
    fun noTraffic(profile: ServerProfile, error: String?): String =
        app.slipnet.util.tr(app.slipnet.R.string.trames_tunnel_no_traffic, error ?: "") +
            if (isXDrive(profile) && ShareLinks.parseOrNull(profile.shareLink)?.let { app.slipnet.trames.core.XDrive.needsNewServer(it) } == true) " " + app.slipnet.util.tr(app.slipnet.R.string.trames_xdrive_version, app.slipnet.trames.core.XDrive.SERVER_XRAY) else ""

    /** XDRIVE answers in hundreds of milliseconds to seconds: give its checks time. */
    const val XDRIVE_CHECK_MS = 30_000

    fun checkTimeoutMs(profile: ServerProfile): Int =
        if (isXDrive(profile)) XDRIVE_CHECK_MS else if (profile.tunnelType == TunnelType.OPERA) 15_000 else 8_000
    const val MASQUE_START_MS = 25_000L

    fun start(
        context: Context,
        profile: ServerProfile,
        socks: LocalSocks,
        debug: Boolean,
        ipPreference: String,
        upstream: LocalSocks? = null,
        process: CoreProcess? = null,
        masqueStartMs: Long = MASQUE_START_MS
    ): Result<Unit> = when (profile.tunnelType) {
        TunnelType.AMNEZIAWG -> {
            val conf = try {
                AwgConf.parse(profile.shareLink)
            } catch (e: Exception) {
                null
            }
            if (conf == null) Result.failure(Exception("Bad AmneziaWG config"))
            else process?.startAwg(context, conf, socks, debug, ipPreference, upstream)
                ?: CoreBridge.startAwg(context, conf, socks, debug, ipPreference, upstream)
        }
        TunnelType.MASQUE -> {
            val conf = MasqueConf.parseOrNull(profile.shareLink)
            when {
                conf == null -> Result.failure(Exception("Bad MASQUE config"))
                // usque retries a stalled handshake itself after ~5 s of silence:
                // leave room for that second attempt
                else -> process?.startMasque(context, conf, profile.shareLink, socks, MASQUE_DNS, debug, masqueStartMs, upstream)
                    ?: CoreBridge.startMasque(context, conf, profile.shareLink, socks, MASQUE_DNS, debug, masqueStartMs, upstream)
            }
        }
        TunnelType.OPERA -> {
            val conf = OperaConf.parseOrNull(profile.shareLink)
            if (conf == null) Result.failure(Exception("Bad Opera Proxy settings"))
            else process?.startOpera(context, conf, socks, debug, upstream)
                ?: CoreBridge.startOpera(context, conf, socks, debug, upstream)
        }
        else -> {
            val link = ShareLinks.parseOrNull(profile.shareLink)
            if (link == null) Result.failure(Exception("Bad share link"))
            else process?.start(context, link, socks, debug, ipPreference, upstream)
                ?: CoreBridge.start(context, link, socks, debug, ipPreference, upstream)
        }
    }
}
