package app.slipnet.trames.core

/**
 * Trames: Opera's free proxy servers as a tunnel, run by opera-proxy
 * (github.com/Alexey71/opera-proxy, MIT, a fork of Snawoot's) with Xray in
 * front of it. No account or server of one's own is needed.
 *
 * The profile text is a small JSON; every key but `type` is optional. Pure JVM.
 */
data class OperaConf(
    val country: String = DEFAULT_COUNTRY,
    /** Name in the TLS handshake with Opera's servers; blank = none is sent. */
    val sni: String = "",
    val selection: String = DEFAULT_SELECTION,
    /** IP address of Opera's API, when its name can't be resolved. */
    val apiAddress: String = "",
    /** A fixed proxy server (ip or ip:port) instead of the ones the API gives. */
    val server: String = ""
) {
    val label: String
        get() = "Opera · $country" + (if (sni.isNotEmpty()) " · SNI $sni" else "")

    val endpoint: String get() = server.ifEmpty { API_HOST }

    /** null when the settings are usable, else the bad field. */
    fun problem(): String? = when {
        country !in COUNTRIES -> "country"
        selection !in SELECTIONS -> "selection"
        sni.isNotEmpty() && !DOMAIN.matches(sni) -> "sni"
        apiAddress.isNotEmpty() && !isIp(apiAddress) -> "api_address"
        server.isNotEmpty() && !isServer(server) -> "server"
        else -> null
    }

    fun toText(): String = MiniJson.write(
        linkedMapOf(
            "type" to TYPE, "country" to country, "sni" to sni,
            "selection" to selection, "api_address" to apiAddress, "server" to server
        ), "  "
    )

    /**
     * Arguments for one start of opera-proxy as an HTTP proxy on
     * 127.0.0.1:[port]. [sni] and [apiAddress] may differ from the profile's
     * (see [attempts]). [upstream]: the previous chain layer. [stepSeconds]:
     * the limit of one step (register, find servers); a blocked network hangs
     * on the first one, a slow one still gets through them one by one.
     */
    fun args(
        port: Int, sni: String, apiAddress: String, debug: Boolean,
        upstream: LocalSocks? = null, stepSeconds: Int = STEP_SECONDS
    ): List<String> {
        val a = arrayListOf(
            "-bind-address", "127.0.0.1:$port",
            "-country", country,
            "-verbosity", if (debug) "20" else "30",
            "-timeout", "${stepSeconds}s",
            "-init-retries", "1",
            "-server-selection", selection,
            "-server-selection-timeout", "${SELECTION_SECONDS}s",
            // enough to compare servers, not enough to matter on mobile data
            "-server-selection-dl-limit", "102400",
            "-fake-SNI", sni
        )
        when {
            apiAddress.isNotEmpty() -> a += listOf("-api-address", apiAddress)
            // Behind another layer the name is resolved at its far end
            upstream != null -> a += listOf("-bootstrap-dns", "")
            else -> a += listOf("-bootstrap-dns", BOOTSTRAP_DNS)
        }
        if (server.isNotEmpty()) a += listOf("-override-proxy-address", server)
        if (upstream != null) {
            val login = if (upstream.hasAuth) "${upstream.username}:${upstream.password}@" else ""
            a += listOf("-proxy", "socks5://$login${upstream.host}:${upstream.port}")
        }
        return a
    }

    /**
     * (SNI, API address) pairs to try in turn. With SNI left blank: no SNI as
     * Opera's own client, the same with the address from the system's DNS
     * ([systemAddress]), then names Russian networks let through.
     * [last]: the [key] of the attempt that worked last time, it goes first.
     */
    fun attempts(systemAddress: String?, last: String? = null): List<Pair<String, String>> {
        val names = if (sni.isNotEmpty()) listOf(sni) else listOf("") + FALLBACK_SNI
        val out = arrayListOf(names[0] to apiAddress)
        if (apiAddress.isEmpty() && !systemAddress.isNullOrEmpty()) out += names[0] to systemAddress
        for (n in names.drop(1)) out += n to apiAddress
        return out.sortedByDescending { key(it) == last } // stable: the rest keep their order
    }

    /** What to remember of a working attempt; the resolved address itself may change. */
    fun key(attempt: Pair<String, String>): String =
        attempt.first + "|" + if (attempt.second == apiAddress) "" else "system"

    enum class Failure { NO_REGION, NO_SERVER, OTHER }

    companion object {
        const val TYPE = "opera-proxy"
        const val API_HOST = "api2.sec-tunnel.com"
        const val READY_MARKER = "READY opera-proxy"
        const val AUTH_ENV = "TRAMES_PROXY_AUTH"
        const val STEP_SECONDS = 7
        const val SELECTION_SECONDS = 10
        /** One attempt, and all of them together. */
        const val ATTEMPT_MS = 25_000L
        const val TOTAL_MS = 60_000L
        const val DEFAULT_COUNTRY = "EU"
        const val DEFAULT_SELECTION = "fastest"
        /** Regions Opera offers. */
        val COUNTRIES = listOf("EU", "AM", "AS")
        val SELECTIONS = listOf("fastest", "random", "first")
        val FALLBACK_SNI = listOf("yandex.ru", "ozon.ru", "wb.ru")

        /** How far a failed start got, by opera-proxy's own [output]. */
        fun failure(output: List<String>): Failure = when {
            // 801: Opera has no servers in this region for this client
            output.any { it.contains("discover API returned 801") || it.contains("empty endpoints list") } -> Failure.NO_REGION
            output.any { it.contains("Server selection failed") } -> Failure.NO_SERVER
            else -> Failure.OTHER
        }

        /** By address only: Go can't read Android's DNS settings. */
        const val BOOTSTRAP_DNS =
            "https://1.1.1.1/dns-query,https://1.0.0.1/dns-query,https://8.8.8.8/dns-query,https://9.9.9.9/dns-query,tls://77.88.8.8:853"

        private val DOMAIN = Regex("^(?=.{4,253}$)([A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z][A-Za-z0-9-]{0,61}[A-Za-z0-9]$")

        /** CoreLink's check takes any text with a colon for IPv6. */
        private fun isIp(s: String) = if (s.contains(':')) IPV6.matches(s) && ("::" in s || s.count { it == ':' } == 7) else CoreLink.isIpLiteral(s)
        private val IPV6 = Regex("^[0-9A-Fa-f:.]+$")

        fun isServer(s: String): Boolean {
            if (isIp(s)) return true
            val host = s.substringBeforeLast(':', "").removePrefix("[").removeSuffix("]")
            val port = s.substringAfterLast(':').toIntOrNull() ?: return false
            return port in 1..65535 && isIp(host)
        }

        fun looksLike(text: String): Boolean =
            text.trimStart().startsWith("{") && text.contains("\"$TYPE\"")

        fun parse(text: String): OperaConf {
            val m = MiniJson.parseObject(text.trim()) ?: throw IllegalArgumentException("not JSON")
            fun str(k: String) = (m[k] as? String)?.trim().orEmpty()
            require(str("type") == TYPE) { "type" }
            val c = OperaConf(
                country = str("country").uppercase().ifEmpty { DEFAULT_COUNTRY },
                sni = str("sni"),
                selection = str("selection").ifEmpty { DEFAULT_SELECTION },
                apiAddress = str("api_address"),
                server = str("server")
            )
            c.problem()?.let { throw IllegalArgumentException(it) }
            return c
        }

        fun parseOrNull(text: String): OperaConf? = try { parse(text) } catch (_: Exception) { null }
    }
}
