// Trames CI: live check of WARP over MASQUE with the app's own code
// (MasqueConf.kt): register a device the way WarpRegistrar does, enroll a
// MASQUE key, write the profile and print usque arguments for a transport.
//
//   register <out.json>                   -> profile text
//   args <profile.json> <h2|h3> <port> <socksPort> <user> <pass>
//                                         -> one argument per line
//   targets <h2|h3>                       -> the scanner's quick target list
//   scanargs <profile.json> <h2|h3> <target> <socksPort> -> usque arguments
//                                            for one scanner check
//   hy2chain <link> <server> <socksPort> <relayPort> <upPort> <user> <pass> <dir>
//                                         -> relay.json + hysteria.json for a
//                                            Hysteria 2 layer behind upPort
//   relay <relayPort> <dest> <destPort> <upPort> <user> <pass> -> relay config
import app.slipnet.trames.core.HysteriaConfig
import app.slipnet.trames.core.LocalSocks
import app.slipnet.trames.core.ShareLinks
import app.slipnet.trames.core.XrayConfig
import app.slipnet.trames.core.MasqueConf
import app.slipnet.trames.core.MasqueEndpoints
import app.slipnet.trames.core.MiniJson
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64

private const val API = "https://api.cloudflareclient.com/v0a5641"
private const val USER_AGENT = "1.1.1.1/6.38.9-5641 (Android 16.0.0)"
private const val CLIENT_VERSION = "a-6.38.9-5641"

private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build()

private fun call(method: String, url: String, body: String, token: String? = null): String {
    val b = HttpRequest.newBuilder(URI(url))
        .timeout(Duration.ofSeconds(30))
        .header("User-Agent", USER_AGENT)
        .header("CF-Client-Version", CLIENT_VERSION)
        .header("Content-Type", "application/json; charset=UTF-8")
        .method(method, HttpRequest.BodyPublishers.ofString(body))
    if (token != null) b.header("Authorization", "Bearer $token")
    val r = http.send(b.build(), HttpResponse.BodyHandlers.ofString())
    if (r.statusCode() != 200) error("$method $url -> HTTP ${r.statusCode()}: ${r.body().take(300)}")
    return r.body()
}

fun main(args: Array<String>) {
    when (args[0]) {
        "register" -> {
            val wg = Base64.getEncoder().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
            val reg = call(
                "POST", "$API/reg",
                MiniJson.write(
                    linkedMapOf(
                        "fcm_token" to "", "install_id" to "", "key" to wg, "locale" to "en_US",
                        "model" to "Pixel", "tos" to java.time.OffsetDateTime.now().toString(),
                        "serial_number" to "", "os_version" to "16", "key_type" to "curve25519", "tunnel_type" to "wireguard"
                    )
                )
            )
            val root = MiniJson.parseObject(reg)!!
            val id = root["id"] as String
            val token = root["token"] as String
            val key = MasqueConf.newDeviceKey()
            val answer = call("PATCH", "$API/reg/$id", MasqueConf.enrollBody(key.publicKeyBase64, null), token)
            val text = MasqueConf.fromEnrollAnswer(answer, key, token)
            File(args[1]).writeText(text)
            val c = MasqueConf.parse(text)
            println("registered: h3 ${c.endpoint}, v6 ${c.endpointV6}, tunnel ${c.ipv4} / ${c.ipv6}")
        }
        "targets" -> MasqueEndpoints.targets(listOf(443), perPrefix = 15, http2 = true).forEach { println(it) }
        "scanargs" -> {
            val c = MasqueConf.parse(MasqueConf.parse(File(args[1]).readText()).withSettings(args[2] == "h2", "", 443, false))
            val (host, port) = MasqueEndpoints.split(args[3])!!
            val text = c.withEndpoint(host, port)
            val f = File(args[1] + ".scan")
            f.writeText(text)
            MasqueConf.parse(text).socksArgs(f.path, LocalSocks("127.0.0.1", args[4].toInt(), "u", "p"), listOf("1.1.1.1"))
                .forEach { println(it) }
        }
        "args" -> {
            val c = MasqueConf.parse(File(args[1]).readText())
            val text = c.withSettings(http2 = args[2] == "h2", sni = "", port = args[3].toInt(), useIpv6 = false)
            File(args[1]).writeText(text)
            val c2 = MasqueConf.parse(text)
            System.err.println("${c2.label} -> ${c2.endpoint}")
            c2.socksArgs(args[1], LocalSocks("127.0.0.1", args[4].toInt(), args[5], args[6]), listOf("1.1.1.1", "1.0.0.1"))
                .forEach { println(it) }
        }
        "hy2chain" -> {
            // the same calls as CoreProcess.startHysteriaChained
            val link = ShareLinks.parse(args[1])
            val relayPort = args[4].toInt()
            val up = LocalSocks("127.0.0.1", args[5].toInt(), args[6], args[7])
            File(args[8], "relay.json").writeText(XrayConfig.udpRelay(relayPort, args[2], link.port, up, "info"))
            File(args[8], "hysteria.json").writeText(
                HysteriaConfig.build(link, args[2], LocalSocks("127.0.0.1", args[3].toInt(), "u", "p"), relayPort = relayPort)
            )
        }
        "relay" -> println(
            XrayConfig.udpRelay(args[1].toInt(), args[2], args[3].toInt(), LocalSocks("127.0.0.1", args[4].toInt(), args[5], args[6]), "info")
        )
        // one Xray layer from a share link, optionally behind upPort
        "xray" -> {
            val link = ShareLinks.parse(args[1])
            val up = args.getOrNull(3)?.let { LocalSocks("127.0.0.1", it.toInt(), "u", "p") }
            System.err.println("dialsUdp=${link.dialsUdp}")
            println(XrayConfig.build(link, link.host, LocalSocks("127.0.0.1", args[2].toInt(), "u", "p"), "info", up))
        }
        // The same WARP account in Xray's own MASQUE client (comparison only,
        // the app doesn't use it): xraymasque <profile> <h2|h3> <socksPort> [upPort]
        "xraymasque" -> {
            val c = MasqueConf.parse(MasqueConf.parse(File(args[1]).readText()).withSettings(args[2] == "h2", "", 443, false))
            val tls = linkedMapOf<String, Any?>(
                "serverName" to MasqueConf.DEFAULT_SNI,
                "alpn" to listOf(args[2]),
                "curvePreferences" to listOf("CurveP256")
            )
            val stream = linkedMapOf<String, Any?>(
                "network" to "masque", "security" to "tls", "tlsSettings" to tls,
                "masqueSettings" to mapOf(
                    "warp" to mapOf(
                        "privateKey" to c.privateKey, "publicKey" to c.endpointPubKey,
                        "address" to listOf(c.ipv4, c.ipv6).filter { it.isNotEmpty() }
                    )
                )
            )
            val up = args.getOrNull(4)
            if (up != null) stream["sockopt"] = mapOf("dialerProxy" to "upstream")
            val outbounds = arrayListOf<Any?>(
                linkedMapOf(
                    "tag" to "proxy", "protocol" to "masque",
                    "settings" to mapOf("address" to c.endpointHost, "port" to c.port, "remoteDNS" to listOf("1.1.1.1", "1.0.0.1")),
                    "streamSettings" to stream
                )
            )
            if (up != null) outbounds += mapOf(
                "tag" to "upstream", "protocol" to "socks",
                "settings" to mapOf("address" to "127.0.0.1", "port" to up.toInt(), "user" to "u", "pass" to "p")
            )
            println(
                MiniJson.write(
                    mapOf(
                        "log" to mapOf("loglevel" to "info"),
                        "inbounds" to listOf(
                            mapOf(
                                "listen" to "127.0.0.1", "port" to args[3].toInt(), "protocol" to "socks",
                                "settings" to mapOf("auth" to "password", "udp" to true, "accounts" to listOf(mapOf("user" to "u", "pass" to "p")))
                            )
                        ),
                        "outbounds" to outbounds
                    ), "  "
                )
            )
        }
    }
}
