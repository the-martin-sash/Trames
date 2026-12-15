package app.slipnet.trames

import app.slipnet.BuildConfig
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Trames: downloads a proxy subscription (3x-ui, Marzban, Remnawave…).
 *
 * The body is returned as text; ConfigImporter decodes the usual base64 list
 * of share links. Runs directly, not through the tunnel: the app excludes
 * itself from its own VPN.
 */
object SubscriptionFetcher {
    private const val MAX_BYTES = 2 * 1024 * 1024
    private const val TIMEOUT_MS = 20_000

    data class Subscription(val body: String, val title: String?)

    fun isSubscriptionUrl(text: String): Boolean {
        val t = text.trim()
        return (t.startsWith("https://", true) || t.startsWith("http://", true)) &&
            !t.contains('\n') && !t.contains(' ')
    }

    /** Blocking; call from Dispatchers.IO. */
    fun fetch(url: String): Subscription {
        var current = URL(url.trim())
        var redirects = 0
        while (true) {
            val conn = current.openConnection() as HttpURLConnection
            try {
                conn.instanceFollowRedirects = false
                conn.connectTimeout = TIMEOUT_MS
                conn.readTimeout = TIMEOUT_MS
                conn.setRequestProperty("User-Agent", "Trames/${BuildConfig.VERSION_NAME}")
                conn.setRequestProperty("Accept", "*/*")
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location") ?: throw RuntimeException("HTTP $code")
                    if (++redirects > 5) throw RuntimeException("Too many redirects")
                    current = URL(current, location)
                    continue
                }
                if (code !in 200..299) throw RuntimeException("HTTP $code")
                val out = ByteArrayOutputStream()
                conn.inputStream.use { input ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_BYTES) throw RuntimeException("Subscription is too large")
                    }
                }
                return Subscription(out.toString("UTF-8"), decodeTitle(conn.getHeaderField("profile-title")))
            } finally {
                conn.disconnect()
            }
        }
    }

    /** "profile-title: base64:..." or plain text. */
    private fun decodeTitle(header: String?): String? {
        val h = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return if (h.startsWith("base64:", ignoreCase = true)) {
            try {
                String(app.slipnet.trames.core.Base64Lite.decode(h.substring(7)), Charsets.UTF_8).trim()
            } catch (_: Exception) {
                null
            }
        } else h
    }
}
