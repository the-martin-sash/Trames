// Trames CI: client configs for the XDRIVE transport built by the app's code
// (XDrive.kt, ShareLinks.kt, CoreConfigs.kt), for a real Xray to run.
//   client <local|s3|yadisk|gdrive|json> <encryption> <socksPort> <arg>  -> Xray config on stdout
import app.slipnet.trames.core.*
import java.io.File

fun main(a: Array<String>) {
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
