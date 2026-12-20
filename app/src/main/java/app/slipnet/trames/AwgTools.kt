package app.slipnet.trames

import android.content.Context
import android.os.Build
import app.slipnet.trames.core.AwgConf
import app.slipnet.trames.core.MiniJson
import app.slipnet.trames.core.WarpEndpoints
import app.slipnet.tunnel.CoreBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/** One scanned WARP endpoint. */
data class WarpScanResult(val endpoint: String, val ok: Boolean, val rttMs: Long)

/**
 * Trames: tools around the AmneziaWG helper (libawg.so) — key generation,
 * the WARP endpoint scanner — and WARP account registration.
 */
object AwgTools {

    private fun binary(context: Context): File {
        val f = File(context.applicationInfo.nativeLibraryDir, CoreBridge.AWG_BINARY)
        if (!f.exists()) throw RuntimeException("AmneziaWG helper is missing from this build")
        return f
    }

    /** @return private key to public key, both base64 */
    suspend fun generateKeyPair(context: Context): Pair<String, String> = withContext(Dispatchers.IO) {
        val proc = ProcessBuilder(binary(context).absolutePath, "genkey").redirectErrorStream(true).start()
        val out = proc.inputStream.bufferedReader().readText()
        proc.waitFor(10, TimeUnit.SECONDS)
        val obj = MiniJson.parseObject(out.trim().lines().lastOrNull { it.startsWith("{") } ?: "")
            ?: throw RuntimeException("Key generation failed: ${out.take(200)}")
        val priv = obj["private_key"] as? String ?: throw RuntimeException("Key generation failed")
        val pub = obj["public_key"] as? String ?: throw RuntimeException("Key generation failed")
        priv to pub
    }

    /**
     * Probe [targets] ("ip:port") with real handshakes using [conf]'s keys and
     * AmneziaWG parameters. Emits one result per target; cancel the flow to stop.
     */
    fun scan(context: Context, conf: AwgConf, targets: List<String>, jobs: Int = 16, timeoutMs: Int = 2500): Flow<WarpScanResult> = flow {
        val dir = CoreBridge.coreDir(context)
        val file = File(dir, "scan.json")
        file.writeText(
            MiniJson.write(
                linkedMapOf(
                    "private_key" to conf.privateKey,
                    "peer_public_key" to conf.peerPublicKey,
                    "preshared_key" to conf.presharedKey,
                    "addresses" to conf.addresses,
                    "awg" to conf.awg,
                    "targets" to targets,
                    "jobs" to jobs,
                    "timeout_ms" to timeoutMs
                )
            )
        )
        val proc = ProcessBuilder(binary(context).absolutePath, "scan", "-c", file.absolutePath)
            .directory(dir)
            .redirectErrorStream(true)
            .start()
        try {
            val reader = proc.inputStream.bufferedReader()
            var error: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.startsWith("ERROR ")) {
                    error = line.removePrefix("ERROR ")
                    continue
                }
                val obj = MiniJson.parseObject(line) ?: continue
                if (obj["done"] == true) break
                val ep = obj["endpoint"] as? String ?: continue
                val ok = obj["ok"] == true
                val rtt = (obj["rtt_ms"] as? Double)?.toLong() ?: 0L
                emit(WarpScanResult(ep, ok, rtt))
            }
            if (error != null) throw RuntimeException(error)
        } finally {
            proc.destroy()
            file.delete()
        }
    }.flowOn(Dispatchers.IO)
}

/**
 * Trames: registers a free Cloudflare WARP device, the way the official
 * 1.1.1.1 app does (API version and headers after ViRb3/wgcf, MIT), and turns
 * it into an AmneziaWG profile with client-side obfuscation.
 */
object WarpRegistrar {
    private const val API = "https://api.cloudflareclient.com/v0a5641"
    private const val USER_AGENT = "1.1.1.1/6.38.9-5641 (Android 16.0.0)"
    private const val CLIENT_VERSION = "a-6.38.9-5641"

    data class Result(val config: String, val licenseError: String?)

    suspend fun register(
        context: Context,
        license: String?,
        obfuscation: app.slipnet.trames.core.Obfuscation = app.slipnet.trames.core.Obfuscation()
    ): Result = withContext(Dispatchers.IO) {
        val (priv, pub) = AwgTools.generateKeyPair(context)
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        val json = "application/json; charset=UTF-8".toMediaType()
        val tos = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", java.util.Locale.US)
            .format(java.util.Date())
        val body = MiniJson.write(
            linkedMapOf(
                "fcm_token" to "",
                "install_id" to "",
                "key" to pub,
                "locale" to "en_US",
                "model" to (Build.MODEL ?: "Android"),
                "tos" to tos,
                "serial_number" to "",
                "os_version" to (Build.VERSION.RELEASE ?: "16"),
                "key_type" to "curve25519",
                "tunnel_type" to "wireguard"
            )
        )
        val request = Request.Builder()
            .url("$API/reg")
            .header("User-Agent", USER_AGENT)
            .header("CF-Client-Version", CLIENT_VERSION)
            .header("Connection", "Keep-Alive")
            .post(body.toRequestBody(json))
            .build()
        val text = client.newCall(request).execute().use { resp ->
            val t = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw RuntimeException("Cloudflare answered HTTP ${resp.code}")
            t
        }
        val root = MiniJson.parseObject(text) ?: throw RuntimeException("Unexpected answer from Cloudflare")
        val id = root["id"] as? String ?: throw RuntimeException("No device id in the answer")
        val token = root["token"] as? String ?: ""
        @Suppress("UNCHECKED_CAST")
        val cfg = root["config"] as? Map<String, Any?> ?: throw RuntimeException("No config in the answer")
        @Suppress("UNCHECKED_CAST")
        val peer = (cfg["peers"] as? List<Map<String, Any?>>)?.firstOrNull()
        val peerKey = peer?.get("public_key") as? String ?: WarpEndpoints.DEFAULT_PEER_PUBLIC_KEY
        @Suppress("UNCHECKED_CAST")
        val endpointObj = peer?.get("endpoint") as? Map<String, Any?>
        val endpoint = endpointHostPort(endpointObj)
        @Suppress("UNCHECKED_CAST")
        val addrs = (cfg["interface"] as? Map<String, Any?>)?.get("addresses") as? Map<String, Any?>
        val v4 = (addrs?.get("v4") as? String)?.takeIf { it.isNotBlank() } ?: "172.16.0.2"
        val v6 = (addrs?.get("v6") as? String)?.takeIf { it.isNotBlank() }

        var licenseError: String? = null
        if (!license.isNullOrBlank() && token.isNotEmpty()) {
            val put = Request.Builder()
                .url("$API/reg/$id/account")
                .header("User-Agent", USER_AGENT)
                .header("CF-Client-Version", CLIENT_VERSION)
                .header("Authorization", "Bearer $token")
                .put(MiniJson.write(mapOf("license" to license.trim())).toRequestBody(json))
                .build()
            try {
                client.newCall(put).execute().use { resp ->
                    if (!resp.isSuccessful) licenseError = "HTTP ${resp.code}"
                }
            } catch (e: Exception) {
                licenseError = e.message ?: "error"
            }
        }

        val sb = StringBuilder()
        sb.append("# Name = WARP\n")
        sb.append("[Interface]\n")
        sb.append("PrivateKey = ").append(priv).append('\n')
        sb.append("Address = ").append(v4).append("/32")
        if (v6 != null) sb.append(", ").append(v6).append("/128")
        sb.append('\n')
        sb.append("DNS = 1.1.1.1, 1.0.0.1\n")
        sb.append("MTU = 1280\n")
        for ((k, v) in app.slipnet.trames.core.CpsGen.generate(obfuscation)) {
            if (v.isNotEmpty()) sb.append(k).append(" = ").append(v).append('\n')
        }
        sb.append("\n[Peer]\n")
        sb.append("PublicKey = ").append(peerKey).append('\n')
        sb.append("AllowedIPs = 0.0.0.0/0, ::/0\n")
        sb.append("Endpoint = ").append(endpoint).append('\n')
        Result(sb.toString(), licenseError)
    }

    /**
     * Trames: a free WARP device switched to MASQUE (P-256 key, as the
     * official client and usque do). Returns usque's config text.
     */
    suspend fun registerMasque(license: String?): Result = withContext(Dispatchers.IO) {
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        val json = "application/json; charset=UTF-8".toMediaType()
        val tos = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", java.util.Locale.US)
            .format(java.util.Date())
        // The first registration needs a WireGuard key; MASQUE replaces it right after
        val wgKey = java.util.Base64.getEncoder().encodeToString(ByteArray(32).also { java.security.SecureRandom().nextBytes(it) })
        val regBody = MiniJson.write(
            linkedMapOf(
                "fcm_token" to "", "install_id" to "", "key" to wgKey, "locale" to "en_US",
                "model" to (Build.MODEL ?: "Android"), "tos" to tos, "serial_number" to "",
                "os_version" to (Build.VERSION.RELEASE ?: "16"),
                "key_type" to "curve25519", "tunnel_type" to "wireguard"
            )
        )
        fun send(req: Request, step: String): String = client.newCall(req).execute().use { resp ->
            val t = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw RuntimeException("$step: Cloudflare answered HTTP ${resp.code}")
            t
        }
        val reg = send(
            Request.Builder().url("$API/reg")
                .header("User-Agent", USER_AGENT).header("CF-Client-Version", CLIENT_VERSION)
                .header("Connection", "Keep-Alive")
                .post(regBody.toRequestBody(json)).build(),
            "Registration"
        )
        val root = MiniJson.parseObject(reg) ?: throw RuntimeException("Unexpected answer from Cloudflare")
        val id = root["id"] as? String ?: throw RuntimeException("No device id in the answer")
        val token = root["token"] as? String ?: throw RuntimeException("No device token in the answer")

        val key = app.slipnet.trames.core.MasqueConf.newDeviceKey()
        val enrolled = send(
            Request.Builder().url("$API/reg/$id")
                .header("User-Agent", USER_AGENT).header("CF-Client-Version", CLIENT_VERSION)
                .header("Authorization", "Bearer $token")
                .patch(app.slipnet.trames.core.MasqueConf.enrollBody(key.publicKeyBase64, null).toRequestBody(json)).build(),
            "MASQUE key"
        )
        val config = app.slipnet.trames.core.MasqueConf.fromEnrollAnswer(enrolled, key, token)

        var licenseError: String? = null
        if (!license.isNullOrBlank()) {
            try {
                client.newCall(
                    Request.Builder().url("$API/reg/$id/account")
                        .header("User-Agent", USER_AGENT).header("CF-Client-Version", CLIENT_VERSION)
                        .header("Authorization", "Bearer $token")
                        .put(MiniJson.write(mapOf("license" to license.trim())).toRequestBody(json)).build()
                ).execute().use { resp -> if (!resp.isSuccessful) licenseError = "HTTP ${resp.code}" }
            } catch (e: Exception) {
                licenseError = e.message ?: "error"
            }
        }
        Result(config, licenseError)
    }

    private fun endpointHostPort(e: Map<String, Any?>?): String {
        val host = (e?.get("host") as? String)?.trim().orEmpty()
        if (host.isNotEmpty()) {
            return if (host.contains(':') && !host.startsWith("[") && host.count { it == ':' } == 1) host
            else "$host:${WarpEndpoints.DEFAULT_ENDPOINT_PORT}"
        }
        val v4 = (e?.get("v4") as? String)?.substringBefore(':')?.trim().orEmpty()
        if (v4.isNotEmpty() && v4 != "0.0.0.0") return "$v4:${WarpEndpoints.DEFAULT_ENDPOINT_PORT}"
        return "${WarpEndpoints.DEFAULT_ENDPOINT_HOST}:${WarpEndpoints.DEFAULT_ENDPOINT_PORT}"
    }
}
