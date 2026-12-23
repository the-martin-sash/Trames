package app.slipnet.trames.core

/** Local SOCKS5 inbound the core exposes to tun2socks / other apps. */
data class LocalSocks(
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null
) {
    val hasAuth: Boolean get() = !username.isNullOrEmpty() && !password.isNullOrEmpty()
}

/**
 * Trames: builds an Xray-core client config from a [CoreLink].
 *
 * [serverAddress] is the server IP already resolved by the app (Go's resolver
 * cannot read the system DNS on Android). The original host name is kept as
 * TLS / REALITY server name and as HTTP Host for ws / xhttp / httpupgrade.
 * No API, stats or policy sections: nothing listens except the SOCKS inbound.
 */
object XrayConfig {

    /**
     * [upstream]: previous chain layer's SOCKS5; the server connection then
     * goes through it (sockopt.dialerProxy), [serverAddress] may be a name.
     */
    fun build(
        link: CoreLink,
        serverAddress: String,
        socks: LocalSocks,
        logLevel: String = "warning",
        upstream: LocalSocks? = null
    ): String {
        require(link.protocol.usesXray) { "Not an Xray link" }
        if (link.network == XDrive.NETWORK) XDrive.problem(link)?.let { throw IllegalArgumentException("XDRIVE: $it") }
        val config = linkedMapOf<String, Any?>(
            "log" to mapOf("loglevel" to logLevel),
            "inbounds" to listOf(socksInbound(socks)),
            "outbounds" to listOfNotNull(
                outbound(link, serverAddress).let { ob ->
                    if (upstream == null) ob
                    else LinkedHashMap(ob).apply {
                        @Suppress("UNCHECKED_CAST")
                        val stream = LinkedHashMap(ob["streamSettings"] as Map<String, Any?>)
                        stream["sockopt"] = mapOf("dialerProxy" to "upstream")
                        put("streamSettings", stream)
                    }
                },
                mapOf("tag" to "block", "protocol" to "blackhole"),
                upstream?.let { upstreamOutbound(it) }
            )
        )
        return MiniJson.write(config, "  ")
    }

    /**
     * UDP relay for a chained Hysteria 2 layer: the official client sends its
     * QUIC to 127.0.0.1:[listenPort], Xray forwards it as SOCKS5 UDP through
     * the previous layer ([upstream]) to the server. The official client
     * keeps its own reconnects, insecure / pinSHA256 and Salamander.
     */
    fun udpRelay(
        listenPort: Int,
        destAddress: String,
        destPort: Int,
        upstream: LocalSocks,
        logLevel: String = "warning"
    ): String {
        val config = linkedMapOf<String, Any?>(
            "log" to mapOf("loglevel" to logLevel),
            "inbounds" to listOf(
                linkedMapOf<String, Any?>(
                    "tag" to "relay",
                    "listen" to "127.0.0.1",
                    "port" to listenPort,
                    "protocol" to "dokodemo-door",
                    "settings" to linkedMapOf<String, Any?>(
                        "address" to destAddress,
                        "port" to destPort,
                        "network" to "udp"
                    )
                )
            ),
            "outbounds" to listOf(upstreamOutbound(upstream))
        )
        return MiniJson.write(config, "  ")
    }

    /**
     * WARP over MASQUE in Xray's own client. Used behind a previous chain layer
     * ([upstream]): usque can't dial through a proxy. The account, transport,
     * SNI, port and key exchange come from the same profile usque uses; the
     * server is checked by the public key in it.
     */
    fun masque(conf: MasqueConf, socks: LocalSocks, dns: List<String>, logLevel: String = "warning", upstream: LocalSocks? = null): String {
        val tls = linkedMapOf<String, Any?>(
            "serverName" to conf.sni.ifEmpty { MasqueConf.DEFAULT_SNI },
            "alpn" to listOf(if (conf.http2) "h2" else "h3")
        )
        if (conf.classicKex) tls["curvePreferences"] = listOf("CurveP256")
        val stream = linkedMapOf<String, Any?>(
            "network" to "masque",
            "security" to "tls",
            "tlsSettings" to tls,
            "masqueSettings" to linkedMapOf(
                "warp" to linkedMapOf(
                    "privateKey" to conf.privateKey,
                    "publicKey" to conf.endpointPubKey,
                    "address" to listOf(conf.ipv4, conf.ipv6).filter { it.isNotEmpty() }
                ),
                // One tunnel, never rotated: Xray's default opens a second one
                // every 30-50 minutes, two sessions of one WARP device
                "xmux" to mapOf("maxConnections" to 1)
            )
        )
        if (upstream != null) stream["sockopt"] = mapOf("dialerProxy" to "upstream")
        val config = linkedMapOf<String, Any?>(
            "log" to mapOf("loglevel" to logLevel),
            "inbounds" to listOf(socksInbound(socks)),
            "outbounds" to listOfNotNull(
                linkedMapOf(
                    "tag" to "proxy",
                    "protocol" to "masque",
                    "settings" to linkedMapOf<String, Any?>("address" to conf.endpointHost, "port" to conf.port).apply {
                        val servers = dns.filter { CoreLink.isIpLiteral(it) }
                        if (servers.isNotEmpty()) put("remoteDNS", servers)
                    },
                    "streamSettings" to stream
                ),
                upstream?.let { upstreamOutbound(it) }
            )
        )
        return MiniJson.write(config, "  ")
    }

    /**
     * Xray in front of opera-proxy, which is a local HTTP proxy for TCP only
     * ([proxy]): the usual SOCKS5 with a login for the VPN, DNS answered over
     * HTTPS through Opera, other UDP dropped (apps then use TCP).
     */
    fun opera(proxy: LocalSocks, socks: LocalSocks, logLevel: String = "warning"): String {
        val config = linkedMapOf<String, Any?>(
            "log" to mapOf("loglevel" to logLevel),
            "dns" to linkedMapOf<String, Any?>(
                "servers" to listOf("https://1.1.1.1/dns-query", "https://8.8.8.8/dns-query"),
                "queryStrategy" to "UseIPv4"
            ),
            "inbounds" to listOf(socksInbound(socks)),
            "outbounds" to listOf(
                linkedMapOf<String, Any?>(
                    "tag" to "proxy",
                    "protocol" to "http",
                    "settings" to linkedMapOf<String, Any?>("address" to proxy.host, "port" to proxy.port).apply {
                        if (proxy.hasAuth) {
                            put("user", proxy.username)
                            put("pass", proxy.password)
                        }
                    }
                ),
                mapOf("tag" to "dns-out", "protocol" to "dns"),
                mapOf("tag" to "block", "protocol" to "blackhole")
            ),
            "routing" to mapOf(
                "rules" to listOf(
                    mapOf("type" to "field", "inboundTag" to listOf("socks-in"), "port" to "53", "outboundTag" to "dns-out"),
                    mapOf("type" to "field", "network" to "udp", "outboundTag" to "block")
                )
            )
        )
        return MiniJson.write(config, "  ")
    }

    private fun socksInbound(socks: LocalSocks): Map<String, Any?> = linkedMapOf(
        "tag" to "socks-in",
        "listen" to socks.host,
        "port" to socks.port,
        "protocol" to "socks",
        "settings" to linkedMapOf<String, Any?>(
            "auth" to if (socks.hasAuth) "password" else "noauth",
            "udp" to true
        ).apply {
            if (socks.hasAuth) put("accounts", listOf(mapOf("user" to socks.username, "pass" to socks.password)))
        }
    )

    /** The previous chain layer's SOCKS5. */
    private fun upstreamOutbound(up: LocalSocks): Map<String, Any?> = linkedMapOf(
        "tag" to "upstream",
        "protocol" to "socks",
        "settings" to linkedMapOf<String, Any?>("address" to up.host, "port" to up.port).apply {
            if (up.hasAuth) {
                put("user", up.username)
                put("pass", up.password)
            }
        }
    )

    /**
     * Settings are flat (address / port / credentials): Xray after 26.11.9
     * refuses the old nested "vnext" / "servers" form.
     */
    fun outbound(link: CoreLink, serverAddress: String): Map<String, Any?> {
        val settings = linkedMapOf<String, Any?>("address" to serverAddress, "port" to link.port, "level" to 0)
        when (link.protocol) {
            CoreProtocol.VLESS -> {
                settings["id"] = link.id
                settings["encryption"] = link.param("encryption").ifEmpty { "none" }
                val flow = link.param("flow")
                // XDRIVE takes no flow
                if (flow.isNotEmpty() && link.network != XDrive.NETWORK) settings["flow"] = flow
            }
            CoreProtocol.VMESS -> {
                settings["id"] = link.id
                settings["security"] = link.method.ifEmpty { "auto" }
            }
            CoreProtocol.TROJAN -> settings["password"] = link.password
            CoreProtocol.SHADOWSOCKS -> {
                settings["method"] = link.method
                settings["password"] = link.password
            }
            CoreProtocol.HYSTERIA2 -> throw IllegalArgumentException("Hysteria 2 runs in its own core")
        }
        val protocol = when (link.protocol) {
            CoreProtocol.VLESS -> "vless"
            CoreProtocol.VMESS -> "vmess"
            CoreProtocol.TROJAN -> "trojan"
            CoreProtocol.SHADOWSOCKS -> "shadowsocks"
            CoreProtocol.HYSTERIA2 -> "hysteria2"
        }
        return linkedMapOf(
            "tag" to "proxy",
            "protocol" to protocol,
            "settings" to settings,
            "streamSettings" to streamSettings(link)
        ).apply {
            // Xray refuses an XDRIVE client without Mux.Cool carrying everything
            if (link.network == XDrive.NETWORK) put("mux", XDrive.MUX)
        }
    }

    private fun streamSettings(link: CoreLink): Map<String, Any?> {
        val network = when (val n = link.network) {
            "raw" -> "tcp"
            "splithttp" -> "xhttp"
            "mkcp" -> "kcp"
            else -> n
        }
        val stream = linkedMapOf<String, Any?>("network" to network)
        val serverName = link.param("sni").ifEmpty { link.param("peer") }.ifEmpty {
            // XDRIVE's address is a placeholder: the storage URLs give the TLS name
            if (link.hostIsIp || network == XDrive.NETWORK) "" else link.host
        }
        // Host header for HTTP-based transports: explicit "host", else the TLS
        // name, else the original domain (never the resolved IP).
        val httpHost = link.param("host").ifEmpty { serverName }

        when (link.security) {
            "tls" -> {
                val tls = linkedMapOf<String, Any?>()
                if (serverName.isNotEmpty()) tls["serverName"] = serverName
                val fp = link.param("fp")
                if (fp.isNotEmpty()) tls["fingerprint"] = fp
                val alpn = alpnList(link.param("alpn"))
                if (alpn.isNotEmpty()) tls["alpn"] = alpn
                // Xray 26 removed "allowInsecure"; self-signed servers are
                // trusted by certificate pin (pcs) or by another name (vcn).
                // A bare allowInsecure=1 is ignored: the certificate is verified.
                val pcs = link.param("pcs").ifEmpty { link.param("pinnedPeerCertSha256") }
                if (pcs.isNotEmpty()) tls["pinnedPeerCertSha256"] = pcs
                val vcn = link.param("vcn").ifEmpty { link.param("verifyPeerCertByName") }
                if (vcn.isNotEmpty()) tls["verifyPeerCertByName"] = vcn
                val ech = link.param("ech")
                if (ech.isNotEmpty()) tls["echConfigList"] = ech
                stream["security"] = "tls"
                stream["tlsSettings"] = tls
            }
            "reality" -> {
                val reality = linkedMapOf<String, Any?>()
                if (serverName.isNotEmpty()) reality["serverName"] = serverName
                reality["fingerprint"] = link.param("fp").ifEmpty { "chrome" }
                reality["publicKey"] = link.param("pbk")
                val sid = link.param("sid")
                if (sid.isNotEmpty()) reality["shortId"] = sid
                val spx = link.param("spx")
                if (spx.isNotEmpty()) reality["spiderX"] = spx
                val pqv = link.param("pqv")
                if (pqv.isNotEmpty()) reality["mldsa65Verify"] = pqv
                stream["security"] = "reality"
                stream["realitySettings"] = reality
            }
            else -> stream["security"] = "none"
        }

        val path = link.param("path")
        when (network) {
            "ws" -> stream["wsSettings"] = linkedMapOf<String, Any?>("path" to path.ifEmpty { "/" }).apply {
                if (httpHost.isNotEmpty()) put("host", httpHost)
            }
            "httpupgrade" -> stream["httpupgradeSettings"] = linkedMapOf<String, Any?>("path" to path.ifEmpty { "/" }).apply {
                if (httpHost.isNotEmpty()) put("host", httpHost)
            }
            "xhttp" -> {
                val x = linkedMapOf<String, Any?>("path" to path.ifEmpty { "/" })
                if (httpHost.isNotEmpty()) x["host"] = httpHost
                x["mode"] = link.param("mode").ifEmpty { "auto" }
                val extra = link.param("extra")
                if (extra.isNotEmpty() && MiniJson.parseObject(extra) != null) x["extra"] = RawJson(extra)
                stream["xhttpSettings"] = x
            }
            "grpc" -> {
                val g = linkedMapOf<String, Any?>("serviceName" to link.param("serviceName").ifEmpty { path })
                if (link.param("mode") == "multi") g["multiMode"] = true
                val authority = link.param("authority")
                if (authority.isNotEmpty()) g["authority"] = authority
                stream["grpcSettings"] = g
            }
            XDrive.NETWORK -> stream["xdriveSettings"] = XDrive.settings(link)
            "kcp" -> {
                val k = linkedMapOf<String, Any?>()
                val header = link.param("headerType")
                if (header.isNotEmpty() && header != "none") k["header"] = mapOf("type" to header)
                val seed = link.param("seed")
                if (seed.isNotEmpty()) k["seed"] = seed
                stream["kcpSettings"] = k
            }
            "tcp" -> {
                if (link.param("headerType") == "http") {
                    val request = linkedMapOf<String, Any?>(
                        "path" to listOf(path.ifEmpty { "/" })
                    )
                    if (httpHost.isNotEmpty()) request["headers"] = mapOf("Host" to httpHost.split(',').map { it.trim() })
                    stream["tcpSettings"] = mapOf("header" to mapOf("type" to "http", "request" to request))
                }
            }
        }
        return stream
    }

    private fun alpnList(s: String): List<String> =
        s.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    private fun truthy(s: String) = s == "1" || s.equals("true", ignoreCase = true)
}

/**
 * Trames: builds an official Hysteria 2 client config (JSON is accepted by
 * Hysteria's config loader when the file ends in .json).
 */
object HysteriaConfig {

    /**
     * [relayPort]: a chained layer; the client talks to the local UDP relay
     * (XrayConfig.udpRelay) on one port, the TLS name stays the server's.
     */
    fun build(link: CoreLink, serverAddress: String, socks: LocalSocks, relayPort: Int? = null): String {
        require(link.protocol == CoreProtocol.HYSTERIA2) { "Not a Hysteria 2 link" }
        val hostPart = if (serverAddress.contains(':')) "[$serverAddress]" else serverAddress
        val config = linkedMapOf<String, Any?>(
            "server" to if (relayPort != null) "127.0.0.1:$relayPort" else "$hostPart:${link.portSpec}",
            "auth" to link.password
        )
        val tls = linkedMapOf<String, Any?>()
        val sni = link.param("sni").ifEmpty { link.param("peer") }.ifEmpty {
            // Through the relay the certificate is checked against the real host (an IP too)
            if (relayPort != null || !link.hostIsIp) link.host else ""
        }
        if (sni.isNotEmpty()) tls["sni"] = sni
        if (link.param("insecure") == "1" || link.param("insecure").equals("true", true)) tls["insecure"] = true
        val pin = link.param("pinSHA256")
        if (pin.isNotEmpty()) tls["pinSHA256"] = pin
        if (tls.isNotEmpty()) config["tls"] = tls

        if (link.param("obfs").equals("salamander", ignoreCase = true)) {
            config["obfs"] = mapOf(
                "type" to "salamander",
                "salamander" to mapOf("password" to link.param("obfs-password"))
            )
        }
        val up = link.param("upmbps")
        val down = link.param("downmbps")
        if (up.isNotEmpty() || down.isNotEmpty()) {
            config["bandwidth"] = linkedMapOf<String, Any?>().apply {
                if (up.isNotEmpty()) put("up", if (up.all { it.isDigit() }) "$up mbps" else up)
                if (down.isNotEmpty()) put("down", if (down.all { it.isDigit() }) "$down mbps" else down)
            }
        }
        val socksHost = if (socks.host.contains(':')) "[${socks.host}]" else socks.host
        config["socks5"] = linkedMapOf<String, Any?>("listen" to "$socksHost:${socks.port}").apply {
            if (socks.hasAuth) {
                put("username", socks.username)
                put("password", socks.password)
            }
        }
        return MiniJson.write(config, "  ")
    }
}
