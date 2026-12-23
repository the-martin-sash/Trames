package app.slipnet.domain.model

import app.slipnet.R
import app.slipnet.trames.core.MasqueConf
import app.slipnet.trames.core.ShareLinks
import app.slipnet.util.tr

/**
 * What a tunnel type provides when used as an intermediate layer in a chain.
 */
enum class LayerOutput {
    /** Raw TCP port forwarding (no SOCKS5 handshake needed). */
    RAW_TCP,
    /** SOCKS5 proxy (caller must send SOCKS5 CONNECT). */
    SOCKS5
}

/**
 * Validate and describe chain compatibility for tunnel types.
 *
 * Bridges are Kotlin object singletons, so a chain cannot contain two profiles
 * that use the same underlying bridge. The bridge groups are:
 * - DnsttBridge: DNSTT, NOIZDNS
 * - SlipstreamBridge: SLIPSTREAM
 * - SshTunnelBridge: SSH (and the SSH layer in combo types)
 * - NaiveBridge: NAIVE
 * - SnowflakeBridge/TorSocksBridge: SNOWFLAKE
 * - SoarBridge: SOAR
 *
 * In a chain, combo types (DNSTT_SSH, SLIPSTREAM_SSH, etc.) are NOT used.
 * Each profile contributes exactly one layer using its single-layer tunnel type.
 * Valid single-layer types for chaining: DNSTT, NOIZDNS, VAYDNS, SOAR, SLIPSTREAM, SSH, NAIVE,
 * SNOWFLAKE, DOH, SOCKS5.
 */
object ChainValidation {

    /** Tunnel types that can be used in a chain (single-layer types only). */
    val CHAINABLE_TYPES = setOf(
        TunnelType.DNSTT, TunnelType.NOIZDNS, TunnelType.VAYDNS, TunnelType.SOAR, TunnelType.SLIPSTREAM,
        TunnelType.SSH, TunnelType.NAIVE, TunnelType.SNOWFLAKE, TunnelType.DOH,
        TunnelType.SOCKS5,
        // Trames: external cores; each layer runs its own process
        TunnelType.XRAY, TunnelType.HYSTERIA2, TunnelType.AMNEZIAWG, TunnelType.MASQUE, TunnelType.OPERA
    )

    /** Trames: layers that pass UDP through their SOCKS5 (needed under AmneziaWG). */
    val RELAYS_UDP = setOf(TunnelType.XRAY, TunnelType.HYSTERIA2, TunnelType.AMNEZIAWG, TunnelType.MASQUE)

    /** Trames: layers whose own connection is UDP, so the previous layer must relay UDP. */
    val NEEDS_UDP = setOf(TunnelType.AMNEZIAWG, TunnelType.HYSTERIA2)

    /** [NEEDS_UDP] types, Xray links on mKCP or XHTTP over HTTP/3, MASQUE over HTTP/3. */
    fun needsUdp(p: ServerProfile): Boolean = p.tunnelType in NEEDS_UDP ||
        p.tunnelType == TunnelType.XRAY && ShareLinks.parseOrNull(p.shareLink)?.dialsUdp == true ||
        p.tunnelType == TunnelType.MASQUE && MasqueConf.parseOrNull(p.shareLink)?.http2 != true

    /** Tunnel types that can serve as an intermediate (non-final) layer. */
    val CAN_BE_INTERMEDIATE = setOf(
        TunnelType.DNSTT, TunnelType.NOIZDNS, TunnelType.VAYDNS, TunnelType.SOAR, TunnelType.SLIPSTREAM,
        TunnelType.NAIVE, TunnelType.SNOWFLAKE, TunnelType.SOCKS5,
        TunnelType.SSH, TunnelType.DOH,
        TunnelType.XRAY, TunnelType.HYSTERIA2, TunnelType.AMNEZIAWG, TunnelType.MASQUE, TunnelType.OPERA
    )

    /** Tunnel types that can serve as the final (innermost) layer. */
    val CAN_BE_FINAL = setOf(
        TunnelType.SSH, TunnelType.DNSTT, TunnelType.NOIZDNS, TunnelType.VAYDNS, TunnelType.SOAR,
        TunnelType.SLIPSTREAM, TunnelType.NAIVE, TunnelType.SNOWFLAKE, TunnelType.DOH,
        TunnelType.SOCKS5,
        TunnelType.XRAY, TunnelType.HYSTERIA2, TunnelType.AMNEZIAWG, TunnelType.MASQUE, TunnelType.OPERA
    )

    /** What a tunnel type provides to the next layer in the chain. */
    fun outputType(type: TunnelType): LayerOutput? = when (type) {
        // Standalone DNSTT/NoizDNS/Slipstream tunnel to a remote Dante SOCKS5 proxy,
        // so the next layer must perform a SOCKS5 handshake (with auth) to connect.
        TunnelType.DNSTT, TunnelType.NOIZDNS, TunnelType.VAYDNS -> LayerOutput.SOCKS5
        TunnelType.SLIPSTREAM -> LayerOutput.SOCKS5
        // Soar's client is itself a SOCKS5 server; its server dials each destination.
        TunnelType.SOAR -> LayerOutput.SOCKS5
        TunnelType.SSH -> LayerOutput.SOCKS5
        TunnelType.NAIVE -> LayerOutput.SOCKS5
        TunnelType.SNOWFLAKE -> LayerOutput.SOCKS5
        TunnelType.SOCKS5 -> LayerOutput.SOCKS5
        // DohBridge is itself a SOCKS5 server: CONNECTs are TCP-forwarded
        // with DoH name resolution, so the next layer (e.g. Tor) can CONNECT
        // through it to reach bridges/CDN endpoints that local DNS can't resolve.
        TunnelType.DOH -> LayerOutput.SOCKS5
        // Trames: cores expose a local SOCKS5 (TCP + UDP; Opera Proxy TCP only)
        TunnelType.XRAY, TunnelType.HYSTERIA2, TunnelType.AMNEZIAWG, TunnelType.MASQUE, TunnelType.OPERA -> LayerOutput.SOCKS5
        else -> null
    }

    /** What transport the tunnel type can consume from a previous layer. */
    fun canConsumeInput(type: TunnelType, input: LayerOutput): Boolean = when (type) {
        TunnelType.SSH -> true  // SSH can connect over raw TCP or SOCKS5
        TunnelType.SOCKS5 -> true  // SOCKS5 outbound traffic is routed through VPN/previous layer
        TunnelType.DNSTT, TunnelType.NOIZDNS, TunnelType.VAYDNS -> input == LayerOutput.SOCKS5  // needs SOCKS5 for resolver bypass
        TunnelType.NAIVE -> true  // NaiveProxy outbound is routed through VPN/previous layer
        // Soar sends its resolver queries as DNS over TCP through the previous layer's SOCKS5
        TunnelType.SOAR -> input == LayerOutput.SOCKS5
        TunnelType.SLIPSTREAM -> false  // Slipstream connects to its own server directly
        // DoH can route its upstream HTTPS through a previous SOCKS5 layer
        // (e.g. Snowflake/Tor), giving DoH-over-Tor.
        TunnelType.DOH -> input == LayerOutput.SOCKS5
        // Tor can route its own connections (and PTs: meek/obfs4/webtunnel)
        // through a previous SOCKS5 layer via torrc Socks5Proxy and
        // TOR_PT_PROXY, giving Tor-over-DoH for regions where direct access
        // to bridge endpoints is blocked but a DoH resolver is still reachable.
        TunnelType.SNOWFLAKE -> input == LayerOutput.SOCKS5
        // Trames: Xray dials its server through the previous SOCKS5 (dialerProxy);
        // AmneziaWG sends its UDP through it; Hysteria 2's QUIC goes through
        // it via a local Xray UDP relay (both checked for UDP support in validate).
        // WARP MASQUE runs in usque as layer 1 and in Xray behind another layer.
        TunnelType.XRAY, TunnelType.AMNEZIAWG, TunnelType.HYSTERIA2, TunnelType.MASQUE, TunnelType.OPERA -> input == LayerOutput.SOCKS5
        else -> false
    }

    /**
     * Map tunnel type to its singleton bridge group name.
     * Two profiles with the same bridge group cannot coexist in a chain.
     */
    fun bridgeGroup(type: TunnelType): String = when (type) {
        TunnelType.DNSTT, TunnelType.NOIZDNS -> "dnstt"
        TunnelType.VAYDNS -> "vaydns"
        TunnelType.SOAR -> "soar"
        TunnelType.SLIPSTREAM -> "slipstream"
        TunnelType.SSH -> "ssh"
        TunnelType.NAIVE -> "naive"
        TunnelType.SNOWFLAKE -> "snowflake"
        TunnelType.DOH -> "doh"
        TunnelType.SOCKS5 -> "socks5"
        else -> type.value
    }

    /**
     * Whether the tunnel type needs the VPN interface established before starting.
     * Types that use addDisallowedApplication need VPN first.
     * Slipstream uses JNI protect_socket so it can start before VPN.
     */
    fun needsVpnFirst(type: TunnelType): Boolean = when (type) {
        TunnelType.SLIPSTREAM -> false
        TunnelType.SNOWFLAKE -> false
        else -> true
    }

    /**
     * Validate a chain of profiles. Returns null if valid, or an error message.
     */
    fun validate(profiles: List<ServerProfile>): String? {
        if (profiles.size < 2) return tr(R.string.trames_chain_min)
        if (profiles.size > 4) return tr(R.string.trames_chain_max)

        // Check all types are single-layer chainable
        for (p in profiles) {
            if (p.tunnelType !in CHAINABLE_TYPES) {
                return tr(R.string.trames_chain_type, p.name, p.tunnelType.displayName)
            }
        }

        // Check no duplicate bridge groups (SSH supports multi-instance)
        val groups = mutableSetOf<String>()
        for (p in profiles) {
            val group = bridgeGroup(p.tunnelType)
            if (group == "ssh" || group == "socks5") continue  // SSH and SOCKS5 support multiple instances
            if (p.tunnelType in RELAYS_UDP) continue  // Trames: one process per layer
            if (!groups.add(group)) {
                return tr(R.string.trames_chain_duplicate, p.tunnelType.displayName)
            }
        }

        // Trames: one WARP MASQUE per chain
        if (profiles.count { it.tunnelType == TunnelType.MASQUE } > 1) return tr(R.string.trames_err_masque_chain)

        // Check intermediate layers can provide output
        for (i in 0 until profiles.size - 1) {
            val p = profiles[i]
            if (p.tunnelType !in CAN_BE_INTERMEDIATE) {
                return tr(R.string.trames_chain_intermediate, p.name, p.tunnelType.displayName)
            }
            val output = outputType(p.tunnelType)
                ?: return tr(R.string.trames_chain_intermediate, p.name, p.tunnelType.displayName)

            // Check next layer can consume this output
            val next = profiles[i + 1]
            if (!canConsumeInput(next.tunnelType, output)) {
                return tr(R.string.trames_chain_through, next.name, next.tunnelType.displayName, p.name, p.tunnelType.displayName)
            }
            if (needsUdp(next) && p.tunnelType !in RELAYS_UDP) {
                if (next.tunnelType == TunnelType.MASQUE) {
                    return tr(R.string.trames_chain_masque_udp, next.name, p.name, p.tunnelType.displayName)
                }
                return tr(R.string.trames_chain_udp, next.name, next.tunnelType.displayName, p.name, p.tunnelType.displayName)
            }
        }

        // Check final layer
        val last = profiles.last()
        if (last.tunnelType !in CAN_BE_FINAL) {
            return tr(R.string.trames_chain_final, last.name, last.tunnelType.displayName)
        }

        return null
    }
}
