package app.slipnet.trames.core

/**
 * Trames: WireGuard / AmneziaWG configuration in the usual wg-quick text form
 * ([Interface] / [Peer]), as produced by awg-quick, AmneziaVPN, 3x-ui, wgcf…
 *
 * Pure Kotlin (desktop-testable). The text itself is what Trames stores in the
 * profile; this class parses it for display, validation and for the JSON that
 * the libawg.so helper reads.
 */
data class AwgConf(
    val privateKey: String,
    val addresses: List<String>,
    val dns: List<String>,
    val mtu: Int,
    /** AmneziaWG device parameters, keyed by their UAPI names (jc, s1, h1, i1…). */
    val awg: Map<String, String>,
    val peerPublicKey: String,
    val presharedKey: String,
    val endpointHost: String,
    val endpointPort: Int,
    val allowedIps: List<String>,
    val keepalive: String,
    val name: String = ""
) {
    /** Which protocol generation the parameters need. */
    val version: String
        get() {
            val k = awg.keys
            val v3 = listOf(
                "header_protection_key", "content_padding_addition", "random_trailers", "disable_cookies",
                "rekey_after_time", "rekey_timeout", "reject_after_time", "keepalive_timeout", "max_handshake_attempts"
            )
            return when {
                v3.any { it in k } -> "AmneziaWG 3"
                "s3" in k || "s4" in k || listOf("h1", "h2", "h3", "h4").any { awg[it]?.contains('-') == true } -> "AmneziaWG 2.0"
                listOf("i1", "i2", "i3", "i4", "i5").any { it in k } -> "AmneziaWG 1.5"
                k.isNotEmpty() -> "AmneziaWG 1.0"
                else -> "WireGuard"
            }
        }

    /** The tunnel gives this device an IPv6 address and routes all of IPv6. */
    val carriesIpv6: Boolean
        get() = addresses.any { it.contains(':') } && allowedIps.any { it.trim() == "::/0" }

    /** Endpoint belongs to Cloudflare WARP. */
    val isWarp: Boolean
        get() {
            val h = endpointHost.lowercase()
            if (h.endsWith("cloudflareclient.com")) return true
            return WarpEndpoints.isWarpAddress(h)
        }

    // WARP only takes client-side obfuscation, so a version number would mislead
    val label: String
        get() = if (isWarp) "WARP · AmneziaWG" else version

    val endpoint: String
        get() = (if (endpointHost.contains(':')) "[$endpointHost]" else endpointHost) + ":" + endpointPort

    /** JSON for "libawg.so run". [endpointIp] is the resolved server address. */
    fun toRunJson(
        endpointIp: String,
        socks: LocalSocks,
        logLevel: String = "error",
        handshakeTimeoutMs: Int = 10_000,
        upstream: LocalSocks? = null
    ): String {
        val ep = (if (endpointIp.contains(':')) "[$endpointIp]" else endpointIp) + ":" + endpointPort
        return MiniJson.write(
            linkedMapOf(
                "private_key" to privateKey,
                "addresses" to addresses,
                "dns" to dns.filter { CoreLink.isIpLiteral(it) },
                "mtu" to mtu,
                "awg" to awg,
                "peer" to linkedMapOf(
                    "public_key" to peerPublicKey,
                    "preshared_key" to presharedKey,
                    "endpoint" to ep,
                    "allowed_ips" to allowedIps,
                    "keepalive" to keepalive
                ),
                "socks" to linkedMapOf(
                    "listen" to (if (socks.host.contains(':')) "[${socks.host}]" else socks.host) + ":" + socks.port,
                    "username" to (socks.username ?: ""),
                    "password" to (socks.password ?: "")
                ),
                "log_level" to logLevel,
                "handshake_timeout_ms" to handshakeTimeoutMs
            ).apply {
                if (upstream != null) {
                    put(
                        "upstream",
                        linkedMapOf(
                            "address" to (if (upstream.host.contains(':')) "[${upstream.host}]" else upstream.host) + ":" + upstream.port,
                            "username" to (upstream.username ?: ""),
                            "password" to (upstream.password ?: "")
                        )
                    )
                }
            },
            "  "
        )
    }

    /** Same configuration with another endpoint (used by the WARP scanner). */
    fun withEndpoint(text: String, host: String, port: Int): String {
        val ep = (if (host.contains(':')) "[$host]" else host) + ":" + port
        val lines = text.lines().toMutableList()
        var section = ""
        var replaced = false
        for (i in lines.indices) {
            val t = lines[i].trim()
            if (t.startsWith("[") && t.endsWith("]")) section = t.lowercase()
            if (section == "[peer]" && !replaced && t.substringBefore('=').trim().equals("Endpoint", true)) {
                lines[i] = "Endpoint = $ep"
                replaced = true
            }
        }
        if (!replaced) {
            val peerIdx = lines.indexOfFirst { it.trim().equals("[Peer]", true) }
            if (peerIdx >= 0) lines.add(peerIdx + 1, "Endpoint = $ep")
        }
        return lines.joinToString("\n")
    }

    /**
     * The config text with its client-side obfuscation replaced: existing
     * Jc/Jmin/Jmax/I1–I5 lines go, the [values] (blank = absent) are written
     * at the end of [Interface]. Keys, addresses, S/H and the peer stay.
     */
    fun withObfuscation(text: String, values: Map<String, String>): String {
        val owned = values.keys.map { it.lowercase() }.toSet()
        val lines = text.lines().toMutableList()
        var section = ""
        var insertAt = -1
        val out = ArrayList<String>()
        for (line in lines) {
            val t = line.trim()
            if (t.startsWith("[") && t.endsWith("]")) {
                if (section == "[interface]" && insertAt < 0) insertAt = trimBlankTail(out)
                section = t.lowercase()
            }
            if (section == "[interface]" && t.contains('=') &&
                t.substringBefore('=').trim().lowercase() in owned
            ) continue
            out.add(line)
        }
        if (insertAt < 0) insertAt = trimBlankTail(out)
        val add = values.filterValues { it.isNotBlank() }.map { (k, v) -> "$k = $v" }
        out.addAll(insertAt, add)
        return out.joinToString("\n")
    }

    /** Index after the last non-blank line of [out] (blank separators stay after it). */
    private fun trimBlankTail(out: List<String>): Int {
        var i = out.size
        while (i > 0 && out[i - 1].isBlank()) i--
        return i
    }

    companion object {
        /** wg-quick key (lowercase) -> UAPI key. */
        private val AWG_KEYS = mapOf(
            "jc" to "jc", "jmin" to "jmin", "jmax" to "jmax",
            "s1" to "s1", "s2" to "s2", "s3" to "s3", "s4" to "s4",
            "h1" to "h1", "h2" to "h2", "h3" to "h3", "h4" to "h4",
            "i1" to "i1", "i2" to "i2", "i3" to "i3", "i4" to "i4", "i5" to "i5",
            "headerprotectionkey" to "header_protection_key",
            "contentpaddingaddition" to "content_padding_addition",
            "rekeyaftertime" to "rekey_after_time",
            "rekeytimeout" to "rekey_timeout",
            "rejectaftertime" to "reject_after_time",
            "keepalivetimeout" to "keepalive_timeout",
            "maxhandshakeattempts" to "max_handshake_attempts",
            "randomtrailers" to "random_trailers",
            "disablecookies" to "disable_cookies"
        )

        fun looksLikeConf(text: String): Boolean {
            val t = text.lowercase()
            return t.contains("[interface]") && t.contains("[peer]") && t.contains("privatekey")
        }

        fun parseOrNull(text: String): AwgConf? = try { parse(text) } catch (_: Exception) { null }

        /** @throws ShareLinkException with a short English reason */
        fun parse(text: String): AwgConf {
            var section = ""
            var peers = 0
            val iface = LinkedHashMap<String, MutableList<String>>()
            val peer = LinkedHashMap<String, MutableList<String>>()
            var name = ""
            for (rawLine in text.lines()) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue
                if (line.startsWith("#") || line.startsWith(";")) {
                    // "# Name = …" comments carry the profile name in some exports
                    val c = line.trimStart('#', ';').trim()
                    if (name.isEmpty() && c.substringBefore('=').trim().equals("Name", true) && c.contains('=')) {
                        name = c.substringAfter('=').trim()
                    }
                    continue
                }
                if (line.startsWith("[") && line.endsWith("]")) {
                    section = line.substring(1, line.length - 1).trim().lowercase()
                    if (section == "peer") peers++
                    continue
                }
                if (!line.contains('=')) continue
                val key = line.substringBefore('=').trim().lowercase()
                // value may itself contain '=' (base64)
                val value = line.substringAfter('=').trim()
                val target = when (section) {
                    "interface", "device" -> iface
                    "peer" -> if (peers == 1) peer else null
                    else -> null
                } ?: continue
                target.getOrPut(key) { mutableListOf() }.add(value)
            }
            fun one(m: Map<String, List<String>>, k: String) = m[k]?.firstOrNull()?.trim() ?: ""
            fun list(m: Map<String, List<String>>, k: String) =
                m[k].orEmpty().flatMap { it.split(',') }.map { it.trim() }.filter { it.isNotEmpty() }

            val privateKey = one(iface, "privatekey")
            if (!isKey(privateKey)) throw ShareLinkException("No valid PrivateKey")
            val peerKey = one(peer, "publickey")
            if (!isKey(peerKey)) throw ShareLinkException("No valid peer PublicKey")
            val psk = one(peer, "presharedkey")
            if (psk.isNotEmpty() && !isKey(psk)) throw ShareLinkException("Bad PresharedKey")
            val addresses = list(iface, "address")
            if (addresses.isEmpty()) throw ShareLinkException("No Address")

            val endpoint = one(peer, "endpoint")
            if (endpoint.isEmpty()) throw ShareLinkException("No Endpoint")
            val (host, port) = splitEndpoint(endpoint)

            val awg = LinkedHashMap<String, String>()
            for ((k, values) in iface) {
                val uapi = AWG_KEYS[k] ?: continue
                val v = values.first().trim()
                if (v.isEmpty()) continue
                awg[uapi] = if (uapi == "random_trailers" || uapi == "disable_cookies") {
                    if (v == "1" || v.equals("true", true) || v.equals("on", true)) "true" else "false"
                } else v
            }
            // Plain WireGuard values written out explicitly are not AmneziaWG
            stripDefaults(awg)

            return AwgConf(
                privateKey = privateKey,
                addresses = addresses,
                dns = list(iface, "dns"),
                mtu = one(iface, "mtu").toIntOrNull()?.takeIf { it in 576..9000 } ?: 1280,
                awg = awg,
                peerPublicKey = peerKey,
                presharedKey = psk,
                endpointHost = host,
                endpointPort = port,
                allowedIps = list(peer, "allowedips").ifEmpty { listOf("0.0.0.0/0", "::/0") },
                keepalive = one(peer, "persistentkeepalive"),
                name = name
            )
        }

        private fun stripDefaults(awg: MutableMap<String, String>) {
            for (k in listOf("jc", "jmin", "jmax", "s1", "s2", "s3", "s4")) {
                if (awg[k] == "0") awg.remove(k)
            }
            val defaults = mapOf("h1" to "1", "h2" to "2", "h3" to "3", "h4" to "4")
            for ((k, d) in defaults) if (awg[k] == d) awg.remove(k)
            for (k in listOf("random_trailers", "disable_cookies")) if (awg[k] == "false") awg.remove(k)
        }

        fun splitEndpoint(endpoint: String): Pair<String, Int> {
            val e = endpoint.trim()
            val host: String
            val portStr: String
            if (e.startsWith("[")) {
                host = e.substringAfter('[').substringBefore(']')
                portStr = e.substringAfter("]:", "")
            } else {
                host = e.substringBeforeLast(':')
                portStr = e.substringAfterLast(':', "")
            }
            val port = portStr.toIntOrNull() ?: throw ShareLinkException("Bad Endpoint port")
            if (host.isEmpty() || port !in 1..65535) throw ShareLinkException("Bad Endpoint")
            return host to port
        }

        fun isKey(s: String): Boolean = try {
            s.length in 43..44 && Base64Lite.decode(s).size == 32
        } catch (_: Exception) {
            false
        }

        /**
         * AmneziaVPN "vpn://" keys: base64url of Qt's qCompress (4-byte length + zlib)
         * around a JSON server description. Returns the wg-quick text of the first
         * WireGuard / AmneziaWG container, or null. 3x-ui puts the plain wg-quick
         * text into the same scheme; that text is returned as it is.
         */
        fun fromAmneziaKey(key: String): String? {
            val body = key.trim().removePrefix("vpn://").trim()
            val raw = try { Base64Lite.decode(body) } catch (_: Exception) { return null }
            val jsonText = qUncompress(raw) ?: String(raw, Charsets.UTF_8)
            if (looksLikeConf(jsonText)) return jsonText.trim()
            val root = MiniJson.parseObject(jsonText) ?: return null
            val dns1 = (root["dns1"] as? String)?.takeIf { it.isNotBlank() } ?: "1.1.1.1"
            val dns2 = (root["dns2"] as? String)?.takeIf { it.isNotBlank() } ?: "1.0.0.1"
            val host = root["hostName"] as? String ?: ""
            var found: String? = null
            fun walk(v: Any?) {
                if (found != null) return
                when (v) {
                    is Map<*, *> -> {
                        val last = v["last_config"] as? String
                        if (last != null) {
                            val inner = MiniJson.parseObject(last)
                            val conf = inner?.get("config") as? String
                            if (conf != null && conf.contains("[Interface]")) {
                                var text = conf
                                    .replace("\$PRIMARY_DNS", dns1)
                                    .replace("\$SECONDARY_DNS", dns2)
                                val ep = inner["hostName"] as? String ?: host
                                val port = (inner["port"] as? Double)?.toInt()
                                if (!text.contains("Endpoint", ignoreCase = true) && ep.isNotEmpty() && port != null) {
                                    text = text.replace("[Peer]", "[Peer]\nEndpoint = $ep:$port")
                                }
                                found = text
                                return
                            }
                        }
                        v.values.forEach { walk(it) }
                    }
                    is List<*> -> v.forEach { walk(it) }
                }
            }
            walk(root)
            return found
        }

        private fun qUncompress(data: ByteArray): String? {
            if (data.size < 5) return null
            val inflater = java.util.zip.Inflater()
            return try {
                inflater.setInput(data, 4, data.size - 4)
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (!inflater.finished()) {
                    val n = inflater.inflate(buf)
                    if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                    out.write(buf, 0, n)
                }
                if (!inflater.finished()) null else String(out.toByteArray(), Charsets.UTF_8)
            } catch (_: Exception) {
                null
            } finally {
                inflater.end()
            }
        }
    }
}

/** Cloudflare WARP addresses and ports (after vernette/warpscout, MIT). */
object WarpEndpoints {
    val V4_PREFIXES = listOf(
        "162.159.192", "162.159.193", "162.159.195",
        "188.114.96", "188.114.97", "188.114.98", "188.114.99"
    )
    val PRIMARY_PORTS = listOf(2408, 500, 1701, 4500)
    val EXTENDED_PORTS = listOf(
        854, 859, 864, 878, 880, 890, 891, 894, 903, 908,
        928, 934, 939, 942, 943, 945, 946, 955, 968, 987,
        988, 1002, 1010, 1014, 1018, 1070, 1074, 1180, 1387, 1843,
        2371, 2506, 3138, 3476, 3581, 3854, 4177, 4198, 4233, 5279,
        5956, 7103, 7152, 7156, 7281, 7559, 8319, 8742, 8854, 8886
    )
    const val DEFAULT_PEER_PUBLIC_KEY = "bmXOC+F1FxEMF9dyiK2H5/1SUtzH0JuVo51h2wPfgyo="
    const val DEFAULT_ENDPOINT_HOST = "engage.cloudflareclient.com"
    const val DEFAULT_ENDPOINT_PORT = 2408
    /** WARP's anycast IPv6 address (AAAA of engage.cloudflareclient.com). */
    const val DEFAULT_ENDPOINT_V6 = "2606:4700:d0::a29f:c001"

    /** IPv6 targets: [perPrefix] random addresses in each WARP /48 (like the official client). */
    fun targetsV6(ports: List<Int>, perPrefix: Int, random: java.util.Random = java.util.Random()): List<String> {
        val out = ArrayList<String>()
        for (prefix in listOf("2606:4700:d0", "2606:4700:d1")) {
            repeat(perPrefix) {
                val h = List(4) { String.format("%x", random.nextInt(65536)) }.joinToString(":")
                for (port in ports) out.add("[$prefix:0:$h]:$port")
            }
        }
        out.shuffle(random)
        return out
    }

    fun isWarpAddress(host: String): Boolean {
        if (host.startsWith("2606:4700:d0:") || host.startsWith("2606:4700:d1:") ||
            host.startsWith("2606:4700:100:")
        ) return true
        val p = host.split('.')
        if (p.size != 4) return false
        return "${p[0]}.${p[1]}.${p[2]}" in V4_PREFIXES
    }

    /**
     * Targets for a scan: [perPrefix] random hosts in every /24, each on [ports].
     */
    fun targets(ports: List<Int>, perPrefix: Int, random: java.util.Random = java.util.Random()): List<String> {
        val out = ArrayList<String>()
        for (prefix in V4_PREFIXES) {
            val hosts = (1..254).shuffled(random).take(perPrefix)
            for (h in hosts) for (port in ports) out.add("$prefix.$h:$port")
        }
        out.shuffle(random)
        return out
    }
}
