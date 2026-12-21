package app.slipnet.trames.core

/**
 * Trames: parsing of standard proxy share links.
 *
 * Supported: vless://, vmess:// (v2rayN base64 JSON and the URI form),
 * trojan://, ss:// (SIP002 and the legacy all-base64 form, no plugins),
 * hysteria2:// and hy2://.
 *
 * Pure Kotlin on purpose (no Android classes), so it can be compiled and
 * tested on a desktop JVM together with [XrayConfig] and [HysteriaConfig].
 */

enum class CoreProtocol(val label: String) {
    VLESS("VLESS"),
    VMESS("VMess"),
    TROJAN("Trojan"),
    SHADOWSOCKS("Shadowsocks"),
    HYSTERIA2("Hysteria 2");

    val usesXray: Boolean get() = this != HYSTERIA2
}

data class CoreLink(
    val protocol: CoreProtocol,
    /** Server host as written in the link (domain or IP, no brackets). */
    val host: String,
    /** First server port. */
    val port: Int,
    /** Port as written; for Hysteria 2 may hold hopping ranges like "443,20000-30000". */
    val portSpec: String,
    val name: String,
    /** VLESS / VMess user id. */
    val id: String = "",
    /** Trojan / Shadowsocks password, Hysteria 2 auth. */
    val password: String = "",
    /** Shadowsocks cipher, VMess "scy". */
    val method: String = "",
    /** Query parameters (VMess JSON fields are mapped onto the same names). */
    val params: Map<String, String> = emptyMap(),
    /** The original link, unchanged. */
    val raw: String
) {
    fun param(key: String): String = params[key]?.trim() ?: ""

    /** transport: tcp, ws, grpc, xhttp, httpupgrade, kcp ... */
    val network: String
        get() = when (protocol) {
            CoreProtocol.HYSTERIA2 -> "quic"
            CoreProtocol.SHADOWSOCKS -> param("type").ifEmpty { "tcp" }
            else -> param("type").lowercase().ifEmpty { "tcp" }.let { if (it == "h2") "http" else it }
        }

    /** security: none, tls, reality */
    val security: String
        get() = when (protocol) {
            CoreProtocol.HYSTERIA2 -> "tls"
            CoreProtocol.TROJAN -> param("security").lowercase().ifEmpty { "tls" }
            else -> param("security").lowercase().ifEmpty { "none" }
        }

    /** "VLESS · Reality · XHTTP" */
    val label: String
        get() {
            val parts = mutableListOf(protocol.label)
            if (protocol == CoreProtocol.HYSTERIA2) {
                if (param("obfs").equals("salamander", ignoreCase = true)) parts.add("Salamander")
                if (portSpec.contains(',') || portSpec.contains('-')) parts.add("Port hopping")
                return parts.joinToString(" · ")
            }
            if (network == XDrive.NETWORK) {
                return "${protocol.label} · XDRIVE · " + XDrive.serviceLabel(this)
            }
            when (security) {
                "reality" -> parts.add("Reality")
                "tls" -> parts.add("TLS")
            }
            if (param("flow").contains("vision")) parts.add("Vision")
            val net = when (network) {
                "tcp", "raw" -> ""
                "ws" -> "WS"
                "grpc" -> "gRPC"
                "xhttp", "splithttp" -> "XHTTP"
                "httpupgrade" -> "HTTPUpgrade"
                "kcp", "mkcp" -> "mKCP"
                "http" -> "H2"
                else -> network.uppercase()
            }
            if (net.isNotEmpty()) parts.add(net)
            return parts.joinToString(" · ")
        }

    val hostIsIp: Boolean get() = isIpLiteral(host)

    /**
     * The server connection itself is UDP: Hysteria 2, mKCP, or XHTTP over
     * HTTP/3 (Xray picks it when TLS ALPN is exactly "h3"). In a chain the
     * previous layer must then relay UDP.
     */
    val dialsUdp: Boolean
        get() = protocol == CoreProtocol.HYSTERIA2 || when (network) {
            "kcp", "mkcp" -> true
            "xhttp", "splithttp" -> security == "tls" &&
                param("alpn").split(',').map { it.trim() }.filter { it.isNotEmpty() } == listOf("h3")
            else -> false
        }

    /** host:port for display, IPv6 bracketed. */
    val endpoint: String
        get() = if (network == XDrive.NETWORK && protocol == CoreProtocol.VLESS) XDrive.describe(this)
            else (if (host.contains(':')) "[$host]" else host) + ":" + portSpec

    companion object {
        fun isIpLiteral(host: String): Boolean {
            if (host.contains(':')) return true // IPv6
            val parts = host.split('.')
            return parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.length <= 3 && p.all { it.isDigit() } && p.toInt() <= 255 }
        }
    }
}

class ShareLinkException(message: String) : Exception(message)

object ShareLinks {

    private val SCHEMES = listOf("vless://", "vmess://", "trojan://", "ss://", "hysteria2://", "hy2://")

    fun isShareLink(text: String): Boolean {
        val t = text.trim()
        return SCHEMES.any { t.startsWith(it, ignoreCase = true) }
    }

    fun parseOrNull(link: String): CoreLink? = try { parse(link) } catch (_: Exception) { null }

    /** @throws ShareLinkException with a short English reason */
    fun parse(link: String): CoreLink {
        val raw = link.trim()
        val lower = raw.lowercase()
        return when {
            lower.startsWith("vless://") -> parseUri(raw, CoreProtocol.VLESS)
            lower.startsWith("trojan://") -> parseUri(raw, CoreProtocol.TROJAN)
            lower.startsWith("hysteria2://") || lower.startsWith("hy2://") -> parseUri(raw, CoreProtocol.HYSTERIA2)
            lower.startsWith("vmess://") -> parseVmess(raw)
            lower.startsWith("ss://") -> parseShadowsocks(raw)
            else -> throw ShareLinkException("Unsupported link")
        }
    }

    /** Replace the #name of a link (used when the profile is renamed). */
    fun withName(link: String, name: String): String {
        val t = link.trim()
        if (t.lowercase().startsWith("vmess://") && !t.substring(8).contains('@')) {
            // v2rayN form: name lives inside the JSON; keep the link as it is.
            return t
        }
        val base = t.substringBefore('#')
        return if (name.isBlank()) base else base + "#" + urlEncode(name)
    }

    // ── generic URI: scheme://userinfo@host:port/path?query#fragment ──────

    private class Parts(
        val userInfo: String,
        val host: String,
        val portSpec: String,
        val query: Map<String, String>,
        val fragment: String
    )

    private fun splitUri(raw: String): Parts {
        var rest = raw.substringAfter("://")
        val fragment = if (rest.contains('#')) urlDecode(rest.substringAfter('#')) else ""
        rest = rest.substringBefore('#')
        val queryStr = if (rest.contains('?')) rest.substringAfter('?') else ""
        rest = rest.substringBefore('?')
        // userinfo may contain '@' only when percent-encoded; take the last '@'
        val at = rest.lastIndexOf('@')
        val userInfo = if (at >= 0) rest.substring(0, at) else ""
        var hostPort = if (at >= 0) rest.substring(at + 1) else rest
        hostPort = hostPort.substringBefore('/')
        val host: String
        val portSpec: String
        if (hostPort.startsWith("[")) {
            val close = hostPort.indexOf(']')
            if (close < 0) throw ShareLinkException("Bad IPv6 address")
            host = hostPort.substring(1, close)
            portSpec = hostPort.substring(close + 1).removePrefix(":")
        } else {
            val colon = hostPort.indexOf(':')
            host = if (colon >= 0) hostPort.substring(0, colon) else hostPort
            portSpec = if (colon >= 0) hostPort.substring(colon + 1) else ""
        }
        return Parts(userInfo, host.trim(), portSpec.trim(), parseQuery(queryStr), fragment)
    }

    fun parseQuery(q: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        if (q.isEmpty()) return out
        for (pair in q.split('&')) {
            if (pair.isEmpty()) continue
            val k = urlDecode(pair.substringBefore('='))
            val v = if (pair.contains('=')) urlDecode(pair.substringAfter('=')) else ""
            if (k.isNotEmpty() && !out.containsKey(k)) out[k] = v
        }
        return out
    }

    private fun firstPort(spec: String, defaultPort: Int): Int {
        if (spec.isEmpty()) return defaultPort
        val first = spec.split(',').first().split('-').first().trim()
        val p = first.toIntOrNull() ?: throw ShareLinkException("Bad port")
        if (p !in 1..65535) throw ShareLinkException("Bad port")
        return p
    }

    private fun parseUri(raw: String, protocol: CoreProtocol): CoreLink {
        val p = splitUri(raw)
        if (p.host.isEmpty()) throw ShareLinkException("No server address")
        val user = urlDecode(p.userInfo)
        val defaultPort = 443
        val port = firstPort(p.portSpec, defaultPort)
        // Hysteria 2 may also carry hopping ports in "mport"
        val portSpec = when {
            protocol == CoreProtocol.HYSTERIA2 && p.query["mport"]?.isNotBlank() == true ->
                p.query["mport"]!!.trim()
            p.portSpec.isEmpty() -> port.toString()
            else -> p.portSpec
        }
        if (protocol == CoreProtocol.HYSTERIA2 && portSpec.any { !(it.isDigit() || it == ',' || it == '-') }) {
            throw ShareLinkException("Bad port")
        }
        if (protocol != CoreProtocol.HYSTERIA2 && portSpec.any { !it.isDigit() }) {
            throw ShareLinkException("Bad port")
        }
        return when (protocol) {
            CoreProtocol.VLESS -> {
                if (user.isEmpty()) throw ShareLinkException("No user id")
                CoreLink(protocol, p.host, port, portSpec, p.fragment, id = user, params = p.query, raw = raw)
            }
            CoreProtocol.TROJAN -> {
                if (user.isEmpty()) throw ShareLinkException("No password")
                CoreLink(protocol, p.host, port, portSpec, p.fragment, password = user, params = p.query, raw = raw)
            }
            CoreProtocol.HYSTERIA2 -> {
                // auth may be "password" or "user:password"; both go to Hysteria as is
                val auth = if (p.query["auth"]?.isNotEmpty() == true && user.isEmpty()) p.query["auth"]!! else user
                CoreLink(protocol, p.host, port, portSpec, p.fragment, password = auth, params = p.query, raw = raw)
            }
            CoreProtocol.VMESS -> {
                if (user.isEmpty()) throw ShareLinkException("No user id")
                CoreLink(protocol, p.host, port, portSpec, p.fragment, id = user,
                    method = p.query["encryption"]?.ifEmpty { null } ?: "auto", params = p.query, raw = raw)
            }
            CoreProtocol.SHADOWSOCKS -> throw ShareLinkException("Unsupported link")
        }
    }

    // ── vmess:// ───────────────────────────────────────────────────────────

    private fun parseVmess(raw: String): CoreLink {
        val body = raw.substring("vmess://".length).substringBefore('#')
        if (body.contains('@')) return parseUri(raw, CoreProtocol.VMESS)
        val json = try {
            String(Base64Lite.decode(body), Charsets.UTF_8)
        } catch (e: Exception) {
            throw ShareLinkException("Bad VMess link")
        }
        val obj = MiniJson.parseObject(json) ?: throw ShareLinkException("Bad VMess link")
        fun f(k: String) = obj[k]?.toString()?.trim() ?: ""
        val host = f("add").removePrefix("[").removeSuffix("]")
        val port = f("port").toDoubleOrNull()?.toInt() ?: throw ShareLinkException("Bad port")
        if (host.isEmpty()) throw ShareLinkException("No server address")
        if (port !in 1..65535) throw ShareLinkException("Bad port")
        val id = f("id")
        if (id.isEmpty()) throw ShareLinkException("No user id")
        val params = LinkedHashMap<String, String>()
        params["type"] = f("net").ifEmpty { "tcp" }
        params["security"] = f("tls").let { if (it == "tls" || it == "reality") it else "none" }
        if (f("type").isNotEmpty() && f("type") != "none") {
            // header type for tcp/kcp, "mode" for grpc (gun/multi)
            if (params["type"] == "grpc") params["mode"] = f("type") else params["headerType"] = f("type")
        }
        if (f("host").isNotEmpty()) params["host"] = f("host")
        if (f("path").isNotEmpty()) {
            if (params["type"] == "grpc") params["serviceName"] = f("path") else params["path"] = f("path")
        }
        if (f("sni").isNotEmpty()) params["sni"] = f("sni")
        if (f("alpn").isNotEmpty()) params["alpn"] = f("alpn")
        if (f("fp").isNotEmpty()) params["fp"] = f("fp")
        if (f("aid").isNotEmpty()) params["aid"] = f("aid")
        val name = f("ps")
        return CoreLink(CoreProtocol.VMESS, host, port, port.toString(), name, id = id,
            method = f("scy").ifEmpty { "auto" }, params = params, raw = raw)
    }

    // ── ss:// ──────────────────────────────────────────────────────────────

    private fun parseShadowsocks(raw: String): CoreLink {
        var body = raw.substring("ss://".length)
        val name = if (body.contains('#')) urlDecode(body.substringAfter('#')) else ""
        body = body.substringBefore('#')
        val query = if (body.contains('?')) parseQuery(body.substringAfter('?')) else emptyMap()
        body = body.substringBefore('?').removeSuffix("/")
        if (query["plugin"]?.isNotBlank() == true) throw ShareLinkException("Shadowsocks plugins are not supported")

        val userInfo: String
        val hostPort: String
        if (body.contains('@')) {
            val at = body.lastIndexOf('@')
            val ui = body.substring(0, at)
            hostPort = body.substring(at + 1)
            val decodedUi = urlDecode(ui)
            userInfo = if (decodedUi.contains(':')) decodedUi else try {
                String(Base64Lite.decode(ui), Charsets.UTF_8)
            } catch (e: Exception) {
                throw ShareLinkException("Bad Shadowsocks link")
            }
        } else {
            val decoded = try {
                String(Base64Lite.decode(body), Charsets.UTF_8)
            } catch (e: Exception) {
                throw ShareLinkException("Bad Shadowsocks link")
            }
            val at = decoded.lastIndexOf('@')
            if (at < 0) throw ShareLinkException("Bad Shadowsocks link")
            userInfo = decoded.substring(0, at)
            hostPort = decoded.substring(at + 1)
        }
        val method = userInfo.substringBefore(':').trim()
        val password = userInfo.substringAfter(':', "")
        if (method.isEmpty() || password.isEmpty()) throw ShareLinkException("Bad Shadowsocks link")
        val p = splitUri("ss://$hostPort")
        if (p.host.isEmpty()) throw ShareLinkException("No server address")
        val port = firstPort(p.portSpec, 8388)
        return CoreLink(CoreProtocol.SHADOWSOCKS, p.host, port, port.toString(), name,
            password = password, method = method.lowercase(), params = query, raw = raw)
    }

    // ── helpers ────────────────────────────────────────────────────────────

    fun urlDecode(s: String): String {
        if (!s.contains('%') && !s.contains('+')) return s
        val bytes = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '%' && i + 2 < s.length) {
                val hex = s.substring(i + 1, i + 3)
                val v = if (hex.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) hex.toInt(16) else null
                if (v != null) {
                    bytes.write(v)
                    i += 3
                    continue
                }
            }
            // '+' is kept literally: share links use %20 for spaces, and
            // base64 values in query strings contain '+'.
            val b = c.toString().toByteArray(Charsets.UTF_8)
            bytes.write(b, 0, b.size)
            i++
        }
        return String(bytes.toByteArray(), Charsets.UTF_8)
    }

    fun urlEncode(s: String): String {
        val sb = StringBuilder()
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xff
            if ((c in 'a'.code..'z'.code) || (c in 'A'.code..'Z'.code) || (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code) {
                sb.append(c.toChar())
            } else {
                sb.append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
            }
        }
        return sb.toString()
    }
}

/** Lenient base64 (standard or URL-safe, padding optional, whitespace ignored). */
object Base64Lite {
    private const val STD = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    fun decode(input: String): ByteArray {
        val clean = StringBuilder()
        for (ch in input) {
            when {
                ch == '-' -> clean.append('+')
                ch == '_' -> clean.append('/')
                ch == '=' || ch.isWhitespace() -> {}
                STD.indexOf(ch) >= 0 -> clean.append(ch)
                else -> throw IllegalArgumentException("Not base64")
            }
        }
        if (clean.length % 4 == 1) throw IllegalArgumentException("Not base64")
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (ch in clean) {
            buffer = (buffer shl 6) or STD.indexOf(ch)
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xff)
            }
        }
        return out.toByteArray()
    }

    fun encode(data: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xff
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xff else -1
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xff else -1
            sb.append(STD[b0 shr 2])
            sb.append(STD[((b0 and 3) shl 4) or (if (b1 >= 0) b1 shr 4 else 0)])
            sb.append(if (b1 >= 0) STD[((b1 and 15) shl 2) or (if (b2 >= 0) b2 shr 6 else 0)] else '=')
            sb.append(if (b2 >= 0) STD[b2 and 63] else '=')
            i += 3
        }
        return sb.toString()
    }

    fun looksLikeBase64(text: String): Boolean {
        val t = text.trim()
        if (t.length < 8) return false
        return t.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' || it == '-' || it == '_' || it.isWhitespace() }
    }
}
