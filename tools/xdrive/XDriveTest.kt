// Trames CI: client configs for the XDRIVE transport built by the app's code
// (XDrive.kt, ShareLinks.kt, CoreConfigs.kt), for a real Xray to run.
//   unit  -> which address Xray gets for each storage
//   client <local|s3|yadisk|gdrive|json> <encryption> <socksPort> <arg>  -> Xray config on stdout
import app.slipnet.trames.core.*
import java.io.File

private fun unit() {
    fun link(service: String, extra: Map<String, Any?>) = ShareLinks.parse(XDrive.buildLink(
        XDrive.Fields("t", "11111111-2222-3333-4444-555555555555", "k", service, "f", listOf("a", "b"), extra, false, "203.0.113.5")))
    fun s3(e: String, path: Boolean) = XDrive.s3Extra(e, "r", "bkt", path)
    for ((l, want) in listOf(
        link("s3", s3("https://storage.yandexcloud.net", true)) to ("storage.yandexcloud.net" to 443),
        link("s3", s3("https://s3.example.com/", false)) to ("bkt.s3.example.com" to 443),
        link("s3", s3("http://10.0.0.2:9000", true)) to ("10.0.0.2" to 9000),
        link("s3", s3("http://[2001:db8::1]:9000", true)) to ("2001:db8::1" to 9000),
        link("google-drive", emptyMap()) to ("www.googleapis.com" to 443),
        link("template", XDrive.templateExtra(XDrive.YANDEX_DISK_TEMPLATE)) to ("203.0.113.5" to 443)
    )) {
        val got = XDrive.dialAddress(l)
        check(got == want) { "address: got $got, want $want" }
        println("OK   ${XDrive.service(l)}: $got")
    }
}

fun main(a: Array<String>) {
    if (a[0] == "unit") return unit()
    val uuid = "11111111-2222-3333-4444-555555555555"
    val enc = a[2]
    val link = when (a[1]) {
        "local" -> XDrive.buildLink(XDrive.Fields("local", uuid, enc, "local", a[4], emptyList(), emptyMap(), false, ""))
        "s3" -> XDrive.buildLink(XDrive.Fields("s3", uuid, enc, "s3", "tunnel", listOf("minioadmin", "minioadmin"),
            XDrive.s3Extra(a[4], "us-east-1", "xdrive"), true, "127.0.0.1"))
        "yadisk" -> XDrive.buildLink(XDrive.Fields("yd", uuid, enc, "template", "xdrive", listOf("login", "pass"),
            XDrive.templateExtra(XDrive.YANDEX_DISK_TEMPLATE), true, "webdav.yandex.ru"))
        "gdrive" -> XDrive.buildLink(XDrive.Fields("gd", uuid, enc, "google-drive", "folderId", listOf("id", "secret", "token"),
            emptyMap(), false, "www.googleapis.com"))
        "json" -> XDrive.linksFromXrayJson(File(a[4]).readText()).single()
        else -> error("unknown mode ${a[1]}")
    }
    val l = ShareLinks.parse(link)
    System.err.println("${l.label} | ${l.endpoint}")
    XDrive.problem(l)?.let { error(it) }
    println(XrayConfig.build(l, l.host, LocalSocks("127.0.0.1", a[3].toInt(), "u", "p")))
}
