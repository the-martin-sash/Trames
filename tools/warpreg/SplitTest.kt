// Trames CI: the cut ClientHello (HelloSplit.kt) with OkHttp, as WarpRoutes uses it:
// checks on a local server, then Cloudflare's WARP API under both names.
import app.slipnet.trames.core.HelloSplit
import app.slipnet.trames.core.WarpApi
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.InetAddress
import java.net.ServerSocket
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

var fails = 0
fun ok(name: String, good: Boolean, note: Any? = "") { if (!good) fails++; println((if (good) "OK   " else "FAIL ") + name + " " + note) }

fun client(host: String, mode: HelloSplit.Mode, dns: (String) -> List<InetAddress>) = OkHttpClient.Builder()
    .connectTimeout(5, TimeUnit.SECONDS).readTimeout(8, TimeUnit.SECONDS).callTimeout(20, TimeUnit.SECONDS)
    .socketFactory(HelloSplit.factory(host, mode))
    .dns(object : Dns { override fun lookup(hostname: String) = dns(hostname) })
    .build()

fun main() {
    val name = "blocked-name.example"
    for (mode in HelloSplit.Mode.entries) ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { srv ->
        var first = ""
        var all = ""
        val t = Thread {
            srv.accept().use { s ->
                s.soTimeout = 1500
                val buf = ByteArray(65536)
                first = String(buf, 0, s.getInputStream().read(buf), Charsets.ISO_8859_1)
                all = first
                try { while (true) { val n = s.getInputStream().read(buf); if (n < 0) break; all += String(buf, 0, n, Charsets.ISO_8859_1) } } catch (_: Exception) {}
            }
        }.apply { start() }
        try { client(name, mode) { listOf(InetAddress.getByName("127.0.0.1")) }.newCall(Request.Builder().url("https://$name:${srv.localPort}/").build()).execute().close() } catch (_: Exception) {}
        t.join()
        ok("$mode: the first packet has no full name", first.isNotEmpty() && name !in first && all.length > first.length, "${first.length} of ${all.length} bytes")
        // with two records a 5-byte header stands in the middle of the name
        ok("$mode: nothing is lost", (name in all) == (mode == HelloSplit.Mode.SEGMENTS) && name.take(name.length / 2) in first && name.drop(name.length / 2) in all)
    }
    val dns = { h: String -> if (h == WarpApi.HOST_DEVICES) WarpApi.DEVICES_ADDRESSES.map { InetAddress.getByName(it) } else InetAddress.getAllByName(h).toList() }
    for (host in listOf(WarpApi.HOST_DEVICES, WarpApi.HOST)) for (mode in HelloSplit.Mode.entries) {
        val key = Base64.getEncoder().encodeToString(ByteArray(32).also { SecureRandom().nextBytes(it) })
        val body = """{"fcm_token":"","install_id":"","key":"$key","locale":"en_US","model":"Pixel","tos":"${java.time.Instant.now()}","serial_number":"","os_version":"16","key_type":"curve25519","tunnel_type":"wireguard"}"""
        val r = try {
            client(host, mode, dns).newCall(
                Request.Builder().url("https://$host/${WarpApi.VERSION}/reg")
                    .header("User-Agent", "1.1.1.1/6.38.9-5641 (Android 16.0.0)").header("CF-Client-Version", "a-6.38.9-5641")
                    .post(body.toRequestBody("application/json; charset=UTF-8".toMediaType())).build()
            ).execute().use { it.code to ("\"token\"" in it.body.string()) }
        } catch (e: Exception) { e to false }
        // 429 is Cloudflare's limit for the runner's address: the road itself is open
        ok("registration, $host, $mode", r.second || r.first == 429, "HTTP ${r.first}")
        Thread.sleep(3000)
    }
    exitProcess(if (fails == 0) 0 else 1)
}
