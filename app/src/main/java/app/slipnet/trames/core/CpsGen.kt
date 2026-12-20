package app.slipnet.trames.core

import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.zip.CRC32
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Protocol the AmneziaWG signature packets (I1–I5) imitate. */
enum class CpsProtocol { QUIC, DNS, STUN, DTLS, SIP, STATIC, NONE }

/** Junk packets sent before every handshake (Jc / Jmin / Jmax). */
enum class JunkPreset(val jc: Int, val jmin: Int, val jmax: Int) {
    MOBILE(9, 248, 489),
    STRONG(120, 23, 911),
    LIGHT(4, 40, 70)
}

data class Obfuscation(
    val protocol: CpsProtocol = CpsProtocol.QUIC,
    val junk: JunkPreset = JunkPreset.MOBILE,
    /** Also fill I2–I5 with follow-up packets of the same protocol. */
    val enhanced: Boolean = false,
    /** SNI (QUIC), queried name (DNS) or SIP domain; blank = protocol default. */
    val domain: String = ""
)

/**
 * Trames: client-side AmneziaWG obfuscation (junk + signature packets).
 *
 * Every packet is a well-formed message of its protocol, as a DPI parser
 * would see it. Parts that may change on every handshake without breaking
 * the format use the core's random tags (`<r N>`, `<rc N>`); parts covered
 * by checksums or encryption are fixed per profile. All packets are at most
 * 1250 bytes (the QUIC Initial size), well under a mobile MTU.
 *
 * Only the client sends these packets, so they work with any server,
 * Cloudflare WARP included.
 */
object CpsGen {
    const val DEFAULT_QUIC_DOMAIN = QuicInitial.DEFAULT_SNI
    const val DEFAULT_DNS_DOMAIN = "apteka.ru"
    const val DEFAULT_SIP_DOMAIN = "sipnet.ru"

    /** The keys this generator owns; everything else in a profile is kept. */
    val KEYS = listOf("Jc", "Jmin", "Jmax", "I1", "I2", "I3", "I4", "I5")

    fun usesDomain(p: CpsProtocol) = p == CpsProtocol.QUIC || p == CpsProtocol.DNS || p == CpsProtocol.SIP

    fun defaultDomain(p: CpsProtocol): String = when (p) {
        CpsProtocol.QUIC -> DEFAULT_QUIC_DOMAIN
        CpsProtocol.DNS -> DEFAULT_DNS_DOMAIN
        CpsProtocol.SIP -> DEFAULT_SIP_DOMAIN
        else -> ""
    }

    fun isValidDomain(host: String) = QuicInitial.isValidSni(host)

    /**
     * Values for all of [KEYS]; unused I-packets are "" (the caller removes
     * them, so a regenerated profile carries no stale packets).
     */
    fun generate(o: Obfuscation, random: SecureRandom = SecureRandom()): LinkedHashMap<String, String> {
        val domain = o.domain.trim().lowercase().ifEmpty { defaultDomain(o.protocol) }
        if (usesDomain(o.protocol)) require(isValidDomain(domain)) { "Bad domain" }
        val packets: List<String> = when (o.protocol) {
            CpsProtocol.QUIC -> quic(domain, o.enhanced, random)
            CpsProtocol.DNS -> dns(domain, o.enhanced)
            CpsProtocol.STUN -> stun(o.enhanced, random)
            CpsProtocol.DTLS -> dtls(o.enhanced, random)
            CpsProtocol.SIP -> sip(domain, o.enhanced, random)
            CpsProtocol.STATIC -> static(o.enhanced, random)
            CpsProtocol.NONE -> emptyList()
        }
        require(packets.size <= 5)
        val out = linkedMapOf(
            "Jc" to o.junk.jc.toString(),
            "Jmin" to o.junk.jmin.toString(),
            "Jmax" to o.junk.jmax.toString()
        )
        for (i in 1..5) out["I$i"] = packets.getOrNull(i - 1) ?: ""
        return out
    }

    // ── QUIC: genuine Initial packets of one connection ───────────────────

    private fun quic(domain: String, enhanced: Boolean, random: SecureRandom): List<String> =
        QuicInitial.buildConnection(domain, if (enhanced) 3 else 1, random).map { b(it) }

    // ── DNS: recursive queries with EDNS, random id on every handshake ────

    private fun dns(domain: String, enhanced: Boolean): List<String> {
        val queries = if (enhanced) {
            listOf(domain to 1, domain to 28, domain to 65, "www.$domain" to 1, "www.$domain" to 28)
        } else listOf(domain to 1)
        return queries.map { (name, type) -> "<r 2>" + b(dnsBody(name, type)) }
    }

    /** DNS query without its 2-byte id. */
    internal fun dnsBody(name: String, qtype: Int): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(hexb("0120")) // flags: RD, AD (like dig / systemd-resolved)
        o.write(hexb("0001000000000001")) // 1 question, 1 additional (OPT)
        for (label in name.split('.')) {
            val l = label.toByteArray(Charsets.US_ASCII)
            o.write(l.size); o.write(l)
        }
        o.write(0)
        o.write(u16(qtype)); o.write(u16(1)) // class IN
        o.write(hexb("0000291000000000000000")) // OPT: root, udp 4096, no options
        return o.toByteArray()
    }

    // ── STUN / WebRTC ─────────────────────────────────────────────────────

    private const val STUN_COOKIE = 0x2112A442

    /**
     * I1: Binding Request to a STUN server (20 bytes, fresh transaction id on
     * every handshake). Enhanced: then ICE connectivity checks for several
     * candidate pairs (USERNAME, PRIORITY, ICE-CONTROLLING,
     * MESSAGE-INTEGRITY, FINGERPRINT), as a browser in a call sends them.
     */
    private fun stun(enhanced: Boolean, random: SecureRandom): List<String> {
        val out = arrayListOf("<b 0x000100002112a442><r 12>")
        if (enhanced) {
            val remote = iceChars(4, random)
            val local = iceChars(4, random)
            val tiebreaker = ByteArray(8).also { random.nextBytes(it) }
            val key = ByteArray(24).also { random.nextBytes(it) }
            // host, server-reflexive and relay candidate priorities (RFC 8445 §5.1.2)
            val priorities = listOf(126, 100, 0).map { type -> (type shl 24) or ((65535 - random.nextInt(256)) shl 8) or 255 }
                .let { it + it[0] }
            for (prio in priorities) out.add(b(iceCheck("$remote:$local", prio, tiebreaker, key, random)))
        }
        return out
    }

    internal fun iceCheck(username: String, priority: Int, tiebreaker: ByteArray, key: ByteArray, random: SecureRandom): ByteArray {
        val txid = ByteArray(12).also { random.nextBytes(it) }
        val attrs = ByteArrayOutputStream()
        fun attr(type: Int, value: ByteArray) {
            attrs.write(u16(type)); attrs.write(u16(value.size)); attrs.write(value)
            repeat((4 - value.size % 4) % 4) { attrs.write(0) }
        }
        attr(0x0006, username.toByteArray(Charsets.US_ASCII)) // USERNAME
        attr(0xC057, hexb("0001000a")) // GOOG-NETWORK-INFO (Chrome)
        attr(0x802A, tiebreaker) // ICE-CONTROLLING
        attr(0x0024, int32(priority)) // PRIORITY

        // MESSAGE-INTEGRITY: HMAC-SHA1 over the message with the length
        // already counting this attribute (RFC 5389 §15.4)
        var body = attrs.toByteArray()
        val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(key, "HmacSHA1")) }
        val integrity = mac.doFinal(stunHeader(body.size + 24, txid) + body)
        attr(0x0008, integrity)

        // FINGERPRINT: CRC-32 of everything before it, xor 0x5354554e
        body = attrs.toByteArray()
        val crc = CRC32().apply { update(stunHeader(body.size + 8, txid) + body) }.value xor 0x5354554eL
        attr(0x8028, int32(crc.toInt()))
        body = attrs.toByteArray()
        return stunHeader(body.size, txid) + body
    }

    private fun stunHeader(length: Int, txid: ByteArray) =
        u16(0x0001) + u16(length) + int32(STUN_COOKIE) + txid

    private fun iceChars(n: Int, random: SecureRandom): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        return String(CharArray(n) { alphabet[random.nextInt(alphabet.length)] })
    }

    // ── DTLS 1.2 ClientHello as WebRTC sends it ───────────────────────────

    /**
     * I1: the first ClientHello (DTLS 1.2, use_srtp, no SNI — WebRTC sends
     * none). Enhanced: the ClientHello repeated with the server's cookie
     * (after HelloVerifyRequest) and its retransmission.
     */
    private fun dtls(enhanced: Boolean, random: SecureRandom): List<String> {
        val clientRandom = ByteArray(32).also { random.nextBytes(it) }
        val out = arrayListOf(b(dtlsClientHello(clientRandom, ByteArray(0), messageSeq = 0, recordSeq = 0)))
        if (enhanced) {
            val cookie = ByteArray(20).also { random.nextBytes(it) }
            out.add(b(dtlsClientHello(clientRandom, cookie, messageSeq = 1, recordSeq = 1)))
            out.add(b(dtlsClientHello(clientRandom, cookie, messageSeq = 1, recordSeq = 2)))
        }
        return out
    }

    internal fun dtlsClientHello(clientRandom: ByteArray, cookie: ByteArray, messageSeq: Int, recordSeq: Int): ByteArray {
        val ext = ByteArrayOutputStream()
        fun extension(type: Int, body: ByteArray) { ext.write(u16(type)); ext.write(u16(body.size)); ext.write(body) }
        extension(0x0017, ByteArray(0)) // extended_master_secret
        extension(0xff01, hexb("00")) // renegotiation_info
        extension(0x000a, hexb("0006001d00170018")) // supported_groups
        extension(0x000b, hexb("0100")) // ec_point_formats
        extension(0x000d, hexb("0010040308040401050308050501080606010201")) // signature_algorithms
        extension(0x000e, hexb("00080007000800010002" + "00")) // use_srtp: GCM-256, GCM-128, CM-80, CM-32
        val e = ext.toByteArray()

        val hello = ByteArrayOutputStream()
        hello.write(hexb("fefd")) // DTLS 1.2
        hello.write(clientRandom)
        hello.write(0) // session id
        hello.write(cookie.size); hello.write(cookie)
        val suites = hexb("c02bc02fcca9cca8c009c013c00ac014009c002f0035")
        hello.write(u16(suites.size)); hello.write(suites)
        hello.write(hexb("0100")) // compression: null
        hello.write(u16(e.size)); hello.write(e)
        val h = hello.toByteArray()

        val handshake = ByteArrayOutputStream()
        handshake.write(1) // client_hello
        handshake.write(u24(h.size))
        handshake.write(u16(messageSeq))
        handshake.write(u24(0)) // fragment offset
        handshake.write(u24(h.size)) // fragment length
        handshake.write(h)
        val hs = handshake.toByteArray()

        val record = ByteArrayOutputStream()
        record.write(0x16) // handshake
        record.write(hexb("feff")) // record version of the first flight
        record.write(u16(0)) // epoch
        record.write(ByteArray(4)); record.write(u16(recordSeq)) // 48-bit sequence
        record.write(u16(hs.size))
        record.write(hs)
        return record.toByteArray()
    }

    // ── SIP over UDP ──────────────────────────────────────────────────────

    /**
     * I1: REGISTER of a softphone. Enhanced: the REGISTER answering the
     * digest challenge, then an OPTIONS keep-alive. Each transaction gets a
     * fresh Via branch on every handshake; Call-ID and tags stay per profile.
     */
    private fun sip(domain: String, enhanced: Boolean, random: SecureRandom): List<String> {
        val user = (1..7).joinToString("") { if (it == 1) (1 + random.nextInt(9)).toString() else random.nextInt(10).toString() }
        val ip = "192.168.${random.nextInt(4)}.${2 + random.nextInt(250)}"
        val port = 5060
        val tag = hexs(4, random)
        val callId = hexs(16, random) + "@" + ip
        val ua = "MicroSIP/3.21.6"

        fun msg(method: String, uri: String, cseq: Int, extra: String, to: String): String {
            val head = "$method $uri SIP/2.0\r\nVia: SIP/2.0/UDP $ip:$port;rport;branch=z9hG4bKPj"
            val tail = "\r\nMax-Forwards: 70\r\n" +
                "From: <sip:$user@$domain>;tag=$tag\r\n" +
                "To: $to\r\n" +
                "Call-ID: $callId\r\n" +
                "CSeq: $cseq $method\r\n" +
                "User-Agent: $ua\r\n" +
                extra +
                "Content-Length: 0\r\n\r\n"
            return b(head.toByteArray()) + "<rc 24>" + b(tail.toByteArray())
        }
        val contact = "Contact: <sip:$user@$ip:$port;ob>\r\nExpires: 300\r\nAllow: PRACK, INVITE, ACK, BYE, CANCEL, OPTIONS, MESSAGE\r\n"
        val out = arrayListOf(msg("REGISTER", "sip:$domain", 1, contact, "<sip:$user@$domain>"))
        if (enhanced) {
            val auth = "Authorization: Digest username=\"$user\", realm=\"$domain\", nonce=\"${hexs(16, random)}\", " +
                "uri=\"sip:$domain\", response=\"${hexs(16, random)}\", algorithm=MD5\r\n"
            out.add(msg("REGISTER", "sip:$domain", 2, contact + auth, "<sip:$user@$domain>"))
            out.add(msg("OPTIONS", "sip:$domain", 3, "", "<sip:$domain>"))
        }
        return out
    }

    // ── Static binary ─────────────────────────────────────────────────────

    /** I1: random bytes fixed for the profile. Enhanced: random packets that change every handshake. */
    private fun static(enhanced: Boolean, random: SecureRandom): List<String> {
        val out = arrayListOf(b(ByteArray(64 + random.nextInt(137)).also { random.nextBytes(it) }))
        if (enhanced) repeat(4) { out.add("<r ${40 + random.nextInt(260)}>") }
        return out
    }

    // ── helpers ────────────────────────────────────────────────────────────

    private fun b(bytes: ByteArray) = "<b 0x" + QuicInitial.toHex(bytes) + ">"
    private fun hexb(s: String) = QuicInitial.hex(s)
    private fun hexs(bytes: Int, random: SecureRandom) = QuicInitial.toHex(ByteArray(bytes).also { random.nextBytes(it) })
    private fun u16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
    private fun u24(v: Int) = byteArrayOf((v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
    private fun int32(v: Int) = byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())

    /**
     * Expands a template the way the core does, with fixed filler for the
     * random tags (for size checks and tests).
     */
    fun expandForCheck(template: String): ByteArray {
        val out = ByteArrayOutputStream()
        val re = Regex("<(b 0x([0-9a-fA-F]*)|r (\\d+)|rc (\\d+)|rd (\\d+)|t)>")
        var pos = 0
        for (m in re.findAll(template)) {
            require(m.range.first == pos) { "Bad template at $pos" }
            pos = m.range.last + 1
            when {
                m.groupValues[2].isNotEmpty() || m.value.startsWith("<b") -> out.write(hexb(m.groupValues[2]))
                m.groupValues[3].isNotEmpty() -> out.write(ByteArray(m.groupValues[3].toInt()))
                m.groupValues[4].isNotEmpty() -> out.write(ByteArray(m.groupValues[4].toInt()) { 'a'.code.toByte() })
                m.groupValues[5].isNotEmpty() -> out.write(ByteArray(m.groupValues[5].toInt()) { '0'.code.toByte() })
                else -> out.write(ByteArray(4))
            }
        }
        require(pos == template.length) { "Bad template tail" }
        return out.toByteArray()
    }
}
