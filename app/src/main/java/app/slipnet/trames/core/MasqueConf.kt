package app.slipnet.trames.core

import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * Trames: a Cloudflare WARP device over MASQUE (HTTP/3 or HTTP/2), run by
 * usque (github.com/Diniboy1123/usque, MIT).
 *
 * The profile text is usque's own config.json with a few extra `trames_*`
 * keys for the connection settings; usque ignores unknown keys, so the text
 * is passed to the core unchanged.
 */
class MasqueConf private constructor(private val fields: Map<String, Any?>) {

    val privateKey: String get() = str("private_key")
    val endpointV4: String get() = str("endpoint_v4")
    val endpointV6: String get() = str("endpoint_v6")
    val endpointH2V4: String get() = str("endpoint_h2_v4").ifEmpty { DEFAULT_H2_V4 }
    val endpointH2V6: String get() = str("endpoint_h2_v6")
    val endpointPubKey: String get() = str("endpoint_pub_key")
    val deviceId: String get() = str("id")
    val ipv4: String get() = str("ipv4")
    val ipv6: String get() = str("ipv6")

    /** HTTP/2 over TCP instead of HTTP/3 over QUIC. */
    val http2: Boolean get() = str(K_TRANSPORT) == "h2"
    /** SNI; blank = Cloudflare's default. */
    val sni: String get() = str(K_SNI)
    val port: Int get() = (fields[K_PORT] as? Number)?.toInt()?.takeIf { it in 1..65535 } ?: DEFAULT_PORT
    /** Connect to Cloudflare over IPv6. */
    val useIpv6: Boolean get() = fields[K_IPV6] == true
    /** Classic key exchange (P-256) instead of post-quantum: a one-packet ClientHello. */
    val classicKex: Boolean get() = fields[K_CLASSIC] == true

    /** Environment for usque with these settings. */
    val coreEnv: Map<String, String> get() = if (classicKex) mapOf("TRAMES_CLASSIC_KEX" to "1") else emptyMap()

    /** The address usque will connect to with these settings. */
    val endpointHost: String
        get() = when {
            http2 && useIpv6 -> endpointH2V6
            http2 -> endpointH2V4
            useIpv6 -> endpointV6
            else -> endpointV4
        }

    val endpoint: String
        get() = (if (endpointHost.contains(':')) "[$endpointHost]" else endpointHost) + ":" + port

    val label: String get() = "WARP · MASQUE (" + (if (http2) "HTTP/2" else "HTTP/3") + ")" + (if (classicKex) " · P-256" else "")

    /** Empty when the profile can run, else what is missing. */
    fun problem(): String? = when {
        privateKey.isEmpty() || endpointPubKey.isEmpty() -> "keys"
        ipv4.isEmpty() && ipv6.isEmpty() -> "addresses"
        endpointHost.isEmpty() -> if (useIpv6) "no IPv6 address for this transport" else "endpoint"
        else -> null
    }

    /** Text with changed connection settings (keys and addresses kept). */
    fun withSettings(http2: Boolean, sni: String, port: Int, useIpv6: Boolean, classicKex: Boolean = this.classicKex): String {
        val m = LinkedHashMap(fields)
        m[K_CLASSIC] = classicKex
        m[K_TRANSPORT] = if (http2) "h2" else "h3"
        m[K_SNI] = sni.trim()
        m[K_PORT] = port
        m[K_IPV6] = useIpv6
        return MiniJson.write(m, "  ")
    }

    /**
     * Text with another Cloudflare address and port for the current transport
     * (from the scanner); IPv6 addresses switch the profile to IPv6.
     */
    fun withEndpoint(host: String, port: Int): String {
        val m = LinkedHashMap(fields)
        val v6 = host.contains(':')
        val key = when {
            http2 && v6 -> "endpoint_h2_v6"
            http2 -> "endpoint_h2_v4"
            v6 -> "endpoint_v6"
            else -> "endpoint_v4"
        }
        m[key] = host
        m[K_PORT] = port
        m[K_IPV6] = v6
        return MiniJson.write(m, "  ")
    }

    /**
     * usque arguments for a SOCKS5 server on [socks]. [dns] are resolvers used
     * inside the tunnel for names the apps ask for.
     */
    fun socksArgs(configPath: String, socks: LocalSocks, dns: List<String>): List<String> {
        val a = arrayListOf("socks", "-c", configPath, "-b", socks.host, "-p", socks.port.toString())
        if (!socks.username.isNullOrEmpty() && !socks.password.isNullOrEmpty()) {
            a += listOf("-u", socks.username, "-w", socks.password)
        }
        // Connect right away and keep the tunnel up (by default usque waits
        // for the first packet and drops it while connecting)
        a += "--always-reconnect"
        a += listOf("-P", port.toString())
        if (sni.isNotEmpty()) a += listOf("-s", sni)
        if (http2) a += "--http2"
        if (useIpv6) a += "-6"
        if (ipv6.isEmpty()) a += "-S"
        if (ipv4.isEmpty()) a += "-F"
        for (d in dns.filter { CoreLink.isIpLiteral(it) }) a += listOf("-d", d)
        return a
    }

    private fun str(k: String) = (fields[k] as? String)?.trim().orEmpty()

    companion object {
        const val DEFAULT_PORT = 443
        const val DEFAULT_H2_V4 = "162.159.198.2"
        const val DEFAULT_SNI = "consumer-masque.cloudflareclient.com"
        /** Ports Cloudflare's MASQUE edge listens on (same set as WARP's WireGuard). */
        val PORTS = listOf(443, 500, 1701, 4500, 2408, 8443)
        const val READY_MARKER = "Connected to MASQUE server"

        private const val K_TRANSPORT = "trames_transport"
        private const val K_SNI = "trames_sni"
        private const val K_PORT = "trames_port"
        private const val K_IPV6 = "trames_ipv6"
        private const val K_CLASSIC = "trames_classic_kex"

        fun looksLike(text: String): Boolean {
            val t = text.trim()
            return t.startsWith("{") && t.contains("\"endpoint_pub_key\"") && t.contains("\"private_key\"")
        }

        fun parse(text: String): MasqueConf {
            val m = MiniJson.parseObject(text.trim()) ?: throw IllegalArgumentException("Not a JSON object")
            val c = MasqueConf(m)
            // structural problems only; a missing address for the chosen
            // transport is reported when connecting (see problem())
            c.problem()?.takeIf { it == "keys" || it == "addresses" }
                ?.let { throw IllegalArgumentException("MASQUE config without $it") }
            return c
        }

        fun parseOrNull(text: String): MasqueConf? = try {
            if (looksLike(text)) parse(text) else null
        } catch (_: Exception) {
            null
        }

        // ── registration helpers (HTTP is done by the app) ─────────────────

        class DeviceKey(val sec1Base64: String, val publicKeyBase64: String)

        /** A P-256 device key: SEC1 private key for usque, X.509 public key for Cloudflare. */
        fun newDeviceKey(random: SecureRandom = SecureRandom()): DeviceKey {
            val g = KeyPairGenerator.getInstance("EC")
            g.initialize(ECGenParameterSpec("secp256r1"), random)
            val kp = g.generateKeyPair()
            val pub = kp.public as ECPublicKey
            val priv = kp.private as ECPrivateKey
            val b64 = Base64.getEncoder()
            return DeviceKey(b64.encodeToString(sec1(priv, pub)), b64.encodeToString(pub.encoded))
        }

        /** Body of the PATCH that switches a registered device to MASQUE. */
        fun enrollBody(publicKeyBase64: String, deviceName: String?): String {
            val m = linkedMapOf<String, Any?>("key" to publicKeyBase64, "key_type" to "secp256r1", "tunnel_type" to "masque")
            if (!deviceName.isNullOrBlank()) m["name"] = deviceName
            return MiniJson.write(m)
        }

        /**
         * Profile text from Cloudflare's answer to the enrollment and the
         * device key (as usque's `register` writes it).
         */
        @Suppress("UNCHECKED_CAST")
        fun fromEnrollAnswer(answer: String, key: DeviceKey, token: String): String {
            val root = MiniJson.parseObject(answer) ?: throw IllegalArgumentException("Unexpected answer from Cloudflare")
            val cfg = root["config"] as? Map<String, Any?> ?: throw IllegalArgumentException("No config in the answer")
            val peer = (cfg["peers"] as? List<Map<String, Any?>>)?.firstOrNull() ?: throw IllegalArgumentException("No peer in the answer")
            val ep = peer["endpoint"] as? Map<String, Any?>
            val pubPem = peer["public_key"] as? String ?: ""
            if (!pubPem.contains("BEGIN PUBLIC KEY")) throw IllegalArgumentException("Cloudflare did not enable MASQUE for this device")
            val addrs = (cfg["interface"] as? Map<String, Any?>)?.get("addresses") as? Map<String, Any?>
            val out = linkedMapOf<String, Any?>(
                "private_key" to key.sec1Base64,
                "endpoint_v4" to hostOnly(ep?.get("v4") as? String),
                "endpoint_v6" to hostOnly(ep?.get("v6") as? String),
                "endpoint_h2_v4" to DEFAULT_H2_V4,
                "endpoint_h2_v6" to "",
                "endpoint_pub_key" to pubPem,
                "id" to (root["id"] as? String ?: ""),
                "access_token" to token,
                "ipv4" to (addrs?.get("v4") as? String ?: ""),
                "ipv6" to (addrs?.get("v6") as? String ?: ""),
                K_TRANSPORT to "h3",
                K_SNI to "",
                K_PORT to DEFAULT_PORT,
                K_IPV6 to false,
                // One-packet ClientHello: the post-quantum one (two QUIC packets)
                // stalled on Russian mobile networks, P-256 got through every time
                K_CLASSIC to true
            )
            val text = MiniJson.write(out, "  ")
            parse(text) // validate
            return text
        }

        /** "162.159.198.1:0" / "[2606:4700:103::1]:0" -> address. */
        internal fun hostOnly(v: String?): String {
            val s = v?.trim().orEmpty()
            if (s.startsWith("[")) return s.substringAfter('[').substringBefore(']')
            return if (s.count { it == ':' } == 1) s.substringBefore(':') else s
        }

        // SEC1 ECPrivateKey (RFC 5915) with the curve and public key, like
        // Go's x509.MarshalECPrivateKey.
        private fun sec1(priv: ECPrivateKey, pub: ECPublicKey): ByteArray {
            val d = fixed(priv.s, 32)
            val point = byteArrayOf(4) + fixed(pub.w.affineX, 32) + fixed(pub.w.affineY, 32)
            val oidP256 = byteArrayOf(0x06, 0x08, 0x2a, 0x86.toByte(), 0x48, 0xce.toByte(), 0x3d, 0x03, 0x01, 0x07)
            val body = der(0x02, byteArrayOf(1)) +
                der(0x04, d) +
                der(0xa0, oidP256) +
                der(0xa1, der(0x03, byteArrayOf(0) + point))
            return der(0x30, body)
        }

        private fun fixed(v: BigInteger, len: Int): ByteArray {
            val b = v.toByteArray()
            return when {
                b.size == len -> b
                b.size > len -> b.copyOfRange(b.size - len, b.size)
                else -> ByteArray(len - b.size) + b
            }
        }

        private fun der(tag: Int, content: ByteArray): ByteArray {
            val len = content.size
            val l = when {
                len < 128 -> byteArrayOf(len.toByte())
                len < 256 -> byteArrayOf(0x81.toByte(), len.toByte())
                else -> byteArrayOf(0x82.toByte(), (len shr 8).toByte(), len.toByte())
            }
            return byteArrayOf(tag.toByte()) + l + content
        }
    }
}

/**
 * Trames: Cloudflare's MASQUE edge addresses for the scanner. Checked with
 * real tunnels (CI, Dec 2026): over HTTP/3 only .1 and .2 of each /24 answer,
 * over HTTP/2 nearly every address does.
 */
object MasqueEndpoints {
    val V4_PREFIXES = listOf("162.159.198", "162.159.199")
    /** Cloudflare gives out 2606:4700:103::<n> at registration. */
    const val V6_PREFIX = "2606:4700:103::"
    val ALL_PORTS = MasqueConf.PORTS

    /**
     * host:port targets. HTTP/3: the four answering addresses; HTTP/2:
     * [perPrefix] hosts per /24, the well-known .1 and .2 first.
     */
    fun targets(ports: List<Int>, perPrefix: Int, http2: Boolean = true, random: java.util.Random = java.util.Random()): List<String> {
        val known = V4_PREFIXES.flatMap { p -> listOf("$p.1", "$p.2") }
        val hosts = if (!http2) known else {
            known + V4_PREFIXES.flatMap { p -> (3..254).shuffled(random).take((perPrefix - 2).coerceAtLeast(0)).map { "$p.$it" } }.shuffled(random)
        }
        return hosts.flatMap { h -> ports.map { "$h:$it" } }
    }

    fun targetsV6(ports: List<Int>, count: Int, random: java.util.Random = java.util.Random()): List<String> {
        val hosts = (listOf(1, 2) + (3..255).shuffled(random)).take(count)
        return hosts.flatMap { h -> ports.map { p -> "[$V6_PREFIX${Integer.toHexString(h)}]:$p" } }
    }

    /** "host:port" / "[v6]:port" -> host, port. */
    fun split(target: String): Pair<String, Int>? {
        val port = target.substringAfterLast(':').toIntOrNull() ?: return null
        val host = target.substringBeforeLast(':').removePrefix("[").removeSuffix("]")
        return if (host.isEmpty()) null else host to port
    }
}
