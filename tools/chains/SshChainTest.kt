// Trames CI: a chain whose last layer is SSH, with the app's own SSH bridge:
//   check -> SshTunnelInstance -> previous layer's SOCKS5 -> sshd -> internet
// usage: <previous layer port> <sshd port> <user> <private key file>
import app.slipnet.domain.model.SshAuthType
import app.slipnet.trames.core.FwdUdpCheck
import app.slipnet.trames.core.SocksCheck
import app.slipnet.tunnel.SshTunnelInstance
import java.io.File
import kotlin.system.exitProcess

fun main(a: Array<String>) {
    var fails = 0
    fun ok(name: String, good: Boolean, note: Any? = "") { if (!good) fails++; println((if (good) "OK   " else "FAIL ") + name + " " + note) }
    for (login in listOf(null, "lu" to "lp")) {
        val port = if (login == null) 23080 else 23081
        val ssh = SshTunnelInstance("chain-ssh-1")
        ssh.localAuthUsername = login?.first
        ssh.localAuthPassword = login?.second
        val r = ssh.startOverSocks5Proxy(
            sshHost = "127.0.0.1", sshPort = a[1].toInt(), sshUsername = a[2], sshPassword = "",
            proxyHost = "127.0.0.1", proxyPort = a[0].toInt(), socksUsername = null, socksPassword = null,
            listenPort = port, sshAuthType = SshAuthType.KEY, sshPrivateKey = File(a[3]).readText()
        )
        val n = if (login == null) "no login" else "local login"
        ok("$n: SSH through the previous layer", r.isSuccess, r.exceptionOrNull() ?: "")
        if (r.isFailure) continue
        val c = SocksCheck.check("127.0.0.1", port, login?.first, login?.second, 15_000)
        ok("$n: a request goes through the chain", c.ok, c.error ?: "${c.latencyMs} ms")
        val d = FwdUdpCheck.dnsAnswers("127.0.0.1", port, login?.first, login?.second, timeoutMs = 15_000)
        ok("$n: DNS as the phone now sends it", (d ?: 0) > 0, "$d answers")
        // 0.9.1 spoke to the SSH layer like this: "connected", but no data
        val old = FwdUdpCheck.dnsAnswers("127.0.0.1", port, login?.first, login?.second, timeoutMs = 5_000, command = FwdUdpCheck.CMD_ASSOCIATE)
        ok("$n: the old way gets no DNS (the bug that was reported)", old == null, "$old")
        ssh.stop()
    }
    exitProcess(if (fails == 0) 0 else 1)
}
