// Trames: subscription updates keep profiles, and 3x-ui's vpn:// keys are read. Desktop test:
//   kotlinc app/src/main/java/app/slipnet/trames/core/*.kt tools/subscription/SyncTest.kt -include-runtime -d t.jar && java -jar t.jar
import app.slipnet.trames.core.AwgConf
import app.slipnet.trames.core.SubscriptionSync
import app.slipnet.trames.core.SubscriptionSync.Item
import java.util.Base64

private var failed = 0
private fun check(name: String, ok: Boolean) {
    println((if (ok) "ok    " else "FAIL  ") + name)
    if (!ok) failed++
}

fun main() {
    val key = Base64.getEncoder().encodeToString(ByteArray(32) { 7 })
    val key2 = Base64.getEncoder().encodeToString(ByteArray(32) { 9 })
    fun conf(k: String = key, jc: Int = 4, s1: Int = 30, port: Int = 8443, name: String = "") =
        (if (name.isEmpty()) "" else "# Name = $name\n") +
            "[Interface]\nPrivateKey = $k\nAddress = 10.8.1.2/32\nDNS = 1.1.1.1\nMTU = 1280\nJc = $jc\nS1 = $s1\n" +
            "RandomTrailers = on\n\n# AWG\n[Peer]\nPublicKey = $k\nAllowedIPs = 0.0.0.0/0, ::/0\nEndpoint = vpn.example.com:$port"

    // The panel's key: base64url of the plain text, without padding
    val panel = "vpn://" + Base64.getUrlEncoder().withoutPadding().encodeToString(conf().toByteArray())
    check("3x-ui vpn:// key", AwgConf.fromAmneziaKey(panel)?.let { AwgConf.parse(it).endpoint } == "vpn.example.com:8443")
    check("garbage vpn:// key", AwgConf.fromAmneziaKey("vpn://aGVsbG8") == null)

    fun reality(sid: String, name: String, id: String = "1111") = Item(
        "xray", "vless://$id@vpn.example.com:443?encryption=none&pbk=P&security=reality&sid=$sid&sni=w&type=tcp#$name", "vpn.example.com", name
    )
    val xhttp = Item("xray", "vless://1111@vpn.example.com:443?path=%2Fx&security=tls&type=xhttp#X", "vpn.example.com", "X")
    val dnstt = Item("dnstt", "", "t.example.com", "DNSTT")
    val noiz = Item("sayedns", "", "t.example.com", "NoizDNS")
    val awg = Item("amneziawg", conf(), "vpn.example.com", "AWG")
    val stored = listOf(reality("aa", "R 5GB"), xhttp, awg, dnstt, noiz)

    check("unchanged", SubscriptionSync.match(stored, stored) == listOf(0, 1, 2, 3, 4))
    check("random sid, traffic in the name", SubscriptionSync.match(stored, listOf(reality("bb", "R 4GB"), xhttp)) == listOf(0, 1))
    check("other order", SubscriptionSync.match(stored, stored.reversed()) == listOf(4, 3, 2, 1, 0))
    check("new uuid, same name", SubscriptionSync.match(stored, listOf(reality("aa", "R 5GB", "2222"))) == listOf(0))
    check("another connection is new", SubscriptionSync.match(stored, listOf(reality("aa", "Other", "3333"))) == listOf<Int?>(null))
    check("DNS tunnels by zone", SubscriptionSync.match(stored, listOf(noiz.copy(name = "N2"), dnstt.copy(name = "D2"))) == listOf(4, 3))
    check("DNS tunnel moved to another zone", SubscriptionSync.match(stored, listOf(dnstt.copy(domain = "t2.example.com"))) == listOf(3))
    check("AWG with a new port", SubscriptionSync.match(stored, listOf(awg.copy(link = conf(port = 9443), name = "A2"))) == listOf(2))
    check("one stored profile is used once",
        SubscriptionSync.match(listOf(dnstt), listOf(dnstt, dnstt)) == listOf(0, null))

    val mine = conf(jc = 9)
    check("own junk settings stay", SubscriptionSync.mergeAwg(mine, conf(name = "New")) == mine)
    check("server padding wins", SubscriptionSync.mergeAwg(mine, conf(s1 = 31)) == conf(s1 = 31))
    check("new key wins", SubscriptionSync.mergeAwg(mine, conf(k = key2)) == conf(k = key2))

    println(if (failed == 0) "all passed" else "$failed failed")
    if (failed > 0) kotlin.system.exitProcess(1)
}
