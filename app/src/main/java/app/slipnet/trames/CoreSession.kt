package app.slipnet.trames

import java.security.SecureRandom

/**
 * Trames: login of the running core's local SOCKS5 inbound.
 *
 * The user's own proxy credentials win when they set them. Otherwise, in VPN
 * mode, every connection gets a random login that only the VPN (tun2socks) and
 * the app's checks know, so no other app can use the local proxy. In
 * proxy-only mode without credentials the proxy stays open, as before —
 * that mode exists to be used by other apps.
 */
object CoreSession {
    @Volatile var username: String? = null
        private set
    @Volatile var password: String? = null
        private set

    private val random = SecureRandom()

    fun begin(authEnabled: Boolean, prefUser: String, prefPass: String, proxyOnly: Boolean): Pair<String?, String?> {
        val pair: Pair<String?, String?> = when {
            authEnabled && prefUser.isNotEmpty() && prefPass.isNotEmpty() -> prefUser to prefPass
            !proxyOnly -> token() to token()
            else -> null to null
        }
        username = pair.first
        password = pair.second
        return pair
    }

    private fun token(): String {
        val chars = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return String(CharArray(20) { chars[random.nextInt(chars.length)] })
    }
}
