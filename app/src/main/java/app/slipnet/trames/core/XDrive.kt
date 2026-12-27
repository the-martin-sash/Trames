package app.slipnet.trames.core

import java.net.URLEncoder

/**
 * Trames: Xray's XDRIVE transport — VLESS through files in a storage service
 * (S3 bucket, Yandex Disk over WebDAV, Google Drive, any HTTP storage through
 * a template). Client and server never connect to each other.
 *
 * A profile is a vless:// link with type=xdrive and the fields v2rayNG's
 * proposal uses (there is no official link format yet): service, path
 * (remoteFolder), secrets (comma-separated), extra (the other xdriveSettings
 * as JSON). Trames adds xpoll=eco for slower idle polling.
 *
 * Xray requires VLESS Encryption and no flow; it multiplexes XDRIVE by itself.
 * The link's address and port are required by VLESS but Trames does not use
 * them: see [dialAddress].
 *
 * The files' layout changed between Xray 26.11.9 and 26.12.22: through a
 * template (Yandex Disk) the two do not understand each other, and Google
 * Drive's change is marked as breaking, so there the server must not be older
 * than [SERVER_XRAY]. S3 works with either.
 */
object XDrive {
    const val NETWORK = "xdrive"
    const val SERVER_XRAY = "26.12.22"
    val SERVICES = listOf("s3", "template", "google-drive", "local")

    const val YANDEX_S3_ENDPOINT = "https://storage.yandexcloud.net"
    const val YANDEX_S3_REGION = "ru-central1"
    const val YANDEX_DAV = "https://webdav.yandex.ru"

    /** Idle polling in economy mode: fewer paid requests, slower first answer after a pause. */
    const val ECO_MAX_POLL_MS = 5000

    /** Yandex Disk over WebDAV (from Xray's own live test); secrets: login, app password. */
    val YANDEX_DISK_TEMPLATE: String = MiniJson.write(
        linkedMapOf(
            "flatten" to true,
            "auth" to linkedMapOf("type" to "basic", "username" to "{secret0}", "password" to "{secret1}"),
            "put" to linkedMapOf("method" to "PUT", "url" to "$YANDEX_DAV/{folder}/{name}"),
            "get" to linkedMapOf("method" to "GET", "url" to "$YANDEX_DAV/{folder}/{name}"),
            "delete" to linkedMapOf("method" to "DELETE", "url" to "$YANDEX_DAV/{folder}/{name}"),
            "list" to linkedMapOf(
                "method" to "PROPFIND", "url" to "$YANDEX_DAV/{folder}/",
                "headers" to mapOf("Depth" to "1"),
                "namesRegex" to "<d:href>[^<]*/([^/<]+)</d:href>"
            ),
            "retry" to mapOf("status" to listOf(429, 500, 502, 503))
        )
    )

    fun isXDrive(link: CoreLink): Boolean = link.protocol == CoreProtocol.VLESS && link.network == NETWORK

    fun needsNewServer(link: CoreLink): Boolean = service(link) in setOf("template", "google-drive")

    fun service(link: CoreLink): String = link.param("service").ifEmpty { "s3" }

    fun secrets(link: CoreLink): List<String> =
        link.param("secrets").split(',').map { it.trim() }.filter { it.isNotEmpty() }

    fun extra(link: CoreLink): Map<String, Any?> =
        link.param("extra").takeIf { it.isNotEmpty() }?.let { MiniJson.parseObject(it) } ?: emptyMap()

    fun serviceLabel(link: CoreLink): String = when (service(link)) {
        "s3" -> "S3"
        "template" -> if ((extra(link)["template"]?.let { MiniJson.write(it) } ?: "").contains("webdav.yandex.ru")) "Yandex Disk" else "Template"
        "google-drive" -> "Google Drive"
        else -> "Local"
    }

    /** "S3 · bucket/prefix", "Yandex Disk · folder", ... for the profile list. */
    fun describe(link: CoreLink): String {
        val folder = link.param("path")
        val ex = extra(link)
        return when (service(link)) {
            "s3" -> {
                @Suppress("UNCHECKED_CAST")
                val s3 = ex["s3"] as? Map<String, Any?>
                val bucket = s3?.get("bucket") as? String ?: ""
                val host = (s3?.get("endpoint") as? String)?.substringAfter("://")?.substringBefore('/') ?: ""
                "S3 " + listOf(host, "$bucket/$folder".trim('/')).filter { it.isNotEmpty() }.joinToString(" · ")
            }
            "template" -> {
                val t = ex["template"]?.let { MiniJson.write(it) } ?: ""
                (if (t.contains("webdav.yandex.ru")) "Yandex Disk" else "Template") + " · " + folder
            }
            "google-drive" -> "Google Drive · $folder"
            else -> "Local · $folder"
        }
    }

    /** Why the link can't run, or null. Mirrors Xray's own checks. */
    fun problem(link: CoreLink): String? {
        if (link.protocol != CoreProtocol.VLESS) return "XDRIVE works only with VLESS"
        val enc = link.param("encryption")
        if (enc.isEmpty() || enc == "none") return "no VLESS Encryption key (the server owner gets it with \"xray vlessenc\")"
        val svc = service(link)
        if (svc !in SERVICES) return "unknown storage service \"$svc\""
        val n = secrets(link).size
        val ex = extra(link)
        when (svc) {
            "google-drive" -> if (n != 3) return "Google Drive needs 3 secrets: client ID, client secret, refresh token"
            "s3" -> {
                if (n !in 2..3) return "S3 needs access key ID, secret key and optionally a session token"
                @Suppress("UNCHECKED_CAST")
                val s3 = ex["s3"] as? Map<String, Any?> ?: return "S3 settings (endpoint, bucket) are missing"
                if ((s3["endpoint"] as? String).isNullOrBlank()) return "S3 endpoint is missing"
                if ((s3["bucket"] as? String).isNullOrBlank()) return "S3 bucket is missing"
                if (link.param("path").isBlank()) return "S3 needs a folder (key prefix) in the bucket"
            }
            "template" -> if (ex["template"] == null) return "the template is missing"
        }
        return null
    }

    /**
     * What Xray connects to. Since 26.12.22 it dials the outbound's address for
     * every service but a template, where 26.11.9 took the storage's own URL.
     * Links often carry something else there (the VLESS server, a placeholder),
     * so the storage's address is always put in.
     */
    fun dialAddress(link: CoreLink): Pair<String, Int> {
        when (service(link)) {
            "google-drive" -> return "www.googleapis.com" to 443
            "s3" -> {
                @Suppress("UNCHECKED_CAST")
                val s3 = extra(link)["s3"] as? Map<String, Any?>
                val uri = try { java.net.URI((s3?.get("endpoint") as? String).orEmpty().trim()) } catch (_: Exception) { null }
                val host = uri?.host
                if (uri != null && host != null) {
                    val port = if (uri.port > 0) uri.port else if (uri.scheme.equals("http", true)) 80 else 443
                    val name = if (s3?.get("pathStyle") == true) host else "${s3?.get("bucket")}.$host"
                    return name.removePrefix("[").removeSuffix("]") to port
                }
            }
        }
        return link.host to link.port
    }

    /** xdriveSettings for Xray's stream settings. */
    fun settings(link: CoreLink): Map<String, Any?> {
        val x = linkedMapOf<String, Any?>(
            "service" to service(link),
            "remoteFolder" to link.param("path"),
            "secrets" to secrets(link)
        )
        for ((k, v) in extra(link)) if (k !in x || k == "secrets" && secrets(link).isEmpty()) x[k] = v
        if (link.param("xpoll") == "eco" && "maxPollIntervalMs" !in x) x["maxPollIntervalMs"] = ECO_MAX_POLL_MS
        return x
    }

    // ── building links (the profile editor) ──────────────────────────────

    class Fields(
        val name: String,
        val uuid: String,
        val encryption: String,
        val service: String,
        val folder: String,
        val secrets: List<String>,
        /** s3 / template / tuning objects, merged into extra */
        val extra: Map<String, Any?>,
        val eco: Boolean,
        /** address shown in the link (unused by Xray) */
        val host: String
    )

    fun buildLink(f: Fields): String {
        val q = linkedMapOf(
            "encryption" to f.encryption.trim(),
            "type" to NETWORK,
            "service" to f.service,
            // a local folder is a filesystem path, elsewhere a relative prefix
            "path" to if (f.service == "local") f.folder.trim() else f.folder.trim().trim('/'),
            "secrets" to f.secrets.joinToString(",") { it.trim() }
        )
        if (f.extra.isNotEmpty()) q["extra"] = MiniJson.write(f.extra)
        if (f.eco) q["xpoll"] = "eco"
        val query = q.entries.joinToString("&") { (k, v) -> k + "=" + enc(v) }
        val host = f.host.ifBlank { "xdrive.invalid" }
        return "vless://${f.uuid.trim()}@$host:443?$query#${enc(f.name.ifBlank { "XDRIVE" })}"
    }

    fun s3Extra(endpoint: String, region: String, bucket: String, pathStyle: Boolean = true): Map<String, Any?> =
        mapOf("s3" to linkedMapOf("endpoint" to endpoint.trim(), "region" to region.trim(), "bucket" to bucket.trim(), "pathStyle" to pathStyle))

    fun templateExtra(templateJson: String): Map<String, Any?> {
        val t = MiniJson.parseObject(templateJson.trim()) ?: throw IllegalArgumentException("The template is not a JSON object")
        return mapOf("template" to t)
    }

    // ── importing Xray JSON (what panels serve for XDRIVE) ───────────────

    /**
     * vless:// links for every VLESS outbound on xdrive in [text]: a whole
     * Xray config, a list of configs (JSON subscription), an "outbounds" list
     * or a single outbound.
     */
    fun linksFromXrayJson(text: String): List<String> {
        val root = MiniJson.parse(text.trim()) ?: return emptyList()
        val out = ArrayList<String>()
        fun visit(node: Any?, name: String?) {
            when (node) {
                is List<*> -> node.forEach { visit(it, name) }
                is Map<*, *> -> {
                    @Suppress("UNCHECKED_CAST")
                    val m = node as Map<String, Any?>
                    val remarks = (m["remarks"] as? String) ?: name
                    if (m["protocol"] == "vless") {
                        outboundToLink(m, remarks)?.let { out += it }
                    } else {
                        m["outbounds"]?.let { visit(it, remarks) }
                    }
                }
            }
        }
        visit(root, null)
        return out
    }

    @Suppress("UNCHECKED_CAST")
    private fun outboundToLink(ob: Map<String, Any?>, name: String?): String? {
        val stream = ob["streamSettings"] as? Map<String, Any?> ?: return null
        if ((stream["network"] ?: stream["method"]) != NETWORK) return null
        val xs = stream["xdriveSettings"] as? Map<String, Any?> ?: return null
        val settings = ob["settings"] as? Map<String, Any?> ?: emptyMap()
        // old style: settings.vnext[0].users[0]; new style: settings.{address,port,id,encryption}
        val vnext = (settings["vnext"] as? List<Map<String, Any?>>)?.firstOrNull()
        val user = (vnext?.get("users") as? List<Map<String, Any?>>)?.firstOrNull() ?: settings
        val id = user["id"] as? String ?: return null
        val encryption = user["encryption"] as? String ?: ""
        val address = (vnext?.get("address") ?: settings["address"]) as? String ?: ""
        val extra = LinkedHashMap(xs).apply { remove("service"); remove("remoteFolder"); remove("secrets") }
        val tls = stream["tlsSettings"] as? Map<String, Any?>
        val fields = Fields(
            name = name ?: (ob["tag"] as? String) ?: "XDRIVE",
            uuid = id,
            encryption = encryption,
            service = xs["service"] as? String ?: "s3",
            folder = xs["remoteFolder"] as? String ?: "",
            secrets = (xs["secrets"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList(),
            extra = extra,
            eco = false,
            host = address
        )
        var link = buildLink(fields)
        if (stream["security"] == "tls" && tls != null) {
            val add = StringBuilder("&security=tls")
            (tls["serverName"] as? String)?.let { add.append("&sni=").append(enc(it)) }
            (tls["fingerprint"] as? String)?.let { add.append("&fp=").append(enc(it)) }
            (tls["alpn"] as? List<*>)?.mapNotNull { it as? String }?.takeIf { it.isNotEmpty() }
                ?.let { add.append("&alpn=").append(enc(it.joinToString(","))) }
            link = link.substringBefore('#') + add + "#" + link.substringAfter('#')
        }
        return link
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
