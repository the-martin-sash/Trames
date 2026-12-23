// Trames CI: Opera Proxy with the app's own code (OperaConf.kt, CoreConfigs.kt).
//
//   unit                                        -> checks of the settings text
//   args <port> <sni> [upstreamPort]            -> opera-proxy arguments, one per line
//   xray <operaPort> <user> <pass> <socksPort>  -> config of the Xray in front
//   socks <port>                                -> a plain SOCKS5 (test of a chain)
import app.slipnet.trames.core.LocalSocks
import app.slipnet.trames.core.OperaConf
import app.slipnet.trames.core.XrayConfig

private fun check(name: String, got: Any?, want: Any?) {
    if (got != want) error("$name: got $got, want $want")
    println("OK   $name")
}

fun main(args: Array<String>) {
    when (args[0]) {
        "unit" -> {
            val c = OperaConf(country = "AS", sni = "ozon.ru", selection = "random", apiAddress = "192.0.2.1", server = "192.0.2.2:443")
            check("round trip", OperaConf.parse(c.toText()), c)
            check("defaults", OperaConf.parse("""{"type":"opera-proxy"}"""), OperaConf())
            check("usque config is not ours", OperaConf.looksLike("""{"private_key":"x"}"""), false)
            check("bad region", OperaConf(country = "XX").problem(), "country")
            check("bad SNI", OperaConf(sni = "a b").problem(), "sni")
            check("SNI", OperaConf(sni = "wb.ru").problem(), null)
            check("API by name", OperaConf(apiAddress = "example.com").problem(), "api_address")
            for (s in listOf("1.2.3.4", "1.2.3.4:443", "[2001:db8::1]:443", "2001:db8::1")) check("server $s", OperaConf(server = s).problem(), null)
            for (s in listOf("example.com", "1.2.3.4:0", "1.2.3.4:x", ":443", "a:b:c")) check("bad server $s", OperaConf(server = s).problem(), "server")
            check("attempts", OperaConf().attempts("192.0.2.9"), listOf("" to "", "" to "192.0.2.9", "ozon.ru" to "", "wb.ru" to ""))
            check("attempts, last one first", OperaConf().attempts("192.0.2.9", "ozon.ru|"), listOf("ozon.ru" to "", "" to "", "" to "192.0.2.9", "wb.ru" to ""))
            check("attempts, last by the system's address", OperaConf().attempts("192.0.2.9", "|system").first(), "" to "192.0.2.9")
            check("attempts, last one gone", OperaConf().attempts(null, "|system").first(), "" to "")
            check("attempts, own SNI", OperaConf(sni = "a.ru").attempts(null), listOf("a.ru" to ""))
            check("attempts, own API", OperaConf(apiAddress = "192.0.2.1").attempts("192.0.2.9").map { it.second }.distinct(), listOf("192.0.2.1"))
        }
        "args" -> OperaConf().args(
            args[1].toInt(), args[2], "", true,
            args.getOrNull(3)?.let { LocalSocks("127.0.0.1", it.toInt(), "u", "p") }
        ).forEach { println(it) }
        // the limits of a real attempt, against an API address that never answers
        "blocked" -> OperaConf().args(args[1].toInt(), "", "192.0.2.1", true).forEach { println(it) }
        "xray" -> println(
            XrayConfig.opera(LocalSocks("127.0.0.1", args[1].toInt(), args[2], args[3]), LocalSocks("127.0.0.1", args[4].toInt(), "u", "p"), "info")
        )
        "socks" -> println(
            """{"log":{"loglevel":"info"},"inbounds":[{"listen":"127.0.0.1","port":${args[1]},"protocol":"socks","settings":{"auth":"password","accounts":[{"user":"u","pass":"p"}]}}],"outbounds":[{"protocol":"freedom"}]}"""
        )
    }
}
