package app.slipnet.trames

import android.content.Context
import app.slipnet.R
import app.slipnet.domain.model.ServerProfile
import app.slipnet.trames.core.CoreLink
import app.slipnet.trames.core.HelloSplit
import app.slipnet.trames.core.LocalSocks
import app.slipnet.trames.core.MiniJson
import app.slipnet.trames.core.Socks5Socket
import app.slipnet.trames.core.WarpApi
import app.slipnet.tunnel.CoreProcess
import app.slipnet.util.AppLog as Log
import app.slipnet.util.tr
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/** Thrown when Cloudflare itself answered with an error: only a route with another address may help. */
class CloudflareAnswerException(message: String) : RuntimeException(message)

/**
 * Trames: ways to reach Cloudflare's WARP API, which some networks block:
 * under its newer name (api.devices.cloudflare.com), under the older one
 * (api.cloudflareclient.com) directly and with DNS over HTTPS, under both
 * with the site name cut in two packets, through
 * the connected Trames tunnel, or through a working profile started just for
 * the registration.
 */
sealed class WarpRoute(val label: String) {
    object Devices : WarpRoute("direct, ${WarpApi.HOST_DEVICES}")
    object Direct : WarpRoute("direct")
    object DirectDoh : WarpRoute("direct + DoH")
    /** Straight to Cloudflare with the ClientHello cut in the middle of the name. */
    class Split(val host: String, val mode: HelloSplit.Mode) : WarpRoute("direct, cut hello ($mode), $host")
    class Socks(val socks: LocalSocks, label: String) : WarpRoute(label)
    class TempProfile(val profile: ServerProfile) : WarpRoute(profile.name)

    fun title(): String = when (this) {
        Devices -> tr(R.string.trames_route_devices)
        Direct -> tr(R.string.trames_route_direct)
        DirectDoh -> tr(R.string.trames_route_doh)
        is Split -> tr(R.string.trames_route_split, host, if (mode == HelloSplit.Mode.RECORDS) 1 else 2)
        is Socks -> tr(R.string.trames_route_tunnel, label)
        is TempProfile -> tr(R.string.trames_route_profile, label)
    }

    /** Cloudflare sees the phone's own address: its "no" is the same on all of these. */
    val ownAddress: Boolean get() = this !is Socks && this !is TempProfile

    companion object {
        /** Direct routes that hide the site name, for after the plain ones. */
        val SPLIT: List<WarpRoute> = HelloSplit.Mode.entries.flatMap { m ->
            listOf(Split(WarpApi.HOST_DEVICES, m), Split(WarpApi.HOST, m))
        }
    }
}

object WarpRoutes {
    private const val TAG = "WarpRoutes"

    data class Outcome<T>(val value: T, val route: WarpRoute, val failures: List<String>)

    class AllFailed(val failures: List<String>) :
        IOException(failures.joinToString("; "))

    /**
     * Runs [block] with an HTTP client for each route in turn until one gets
     * through. Errors move on to the next route. Cloudflare answering with an
     * error (e.g. too many registrations) means the road is open and the
     * phone's address is refused: after two such answers the other direct
     * routes are skipped, and only those with another address are tried.
     */
    suspend fun <T> run(
        context: Context,
        routes: List<WarpRoute>,
        block: suspend (OkHttpClient) -> T
    ): Outcome<T> = withContext(Dispatchers.IO) {
        val failures = ArrayList<String>()
        var refusals = 0
        for (route in routes) {
            if (route.ownAddress && refusals >= 2) continue
            var core: CoreProcess? = null
            try {
                val client = when (route) {
                    WarpRoute.Devices -> viaDevicesHost()
                    WarpRoute.Direct -> base().build()
                    WarpRoute.DirectDoh -> base().dns(DohDns).build()
                    is WarpRoute.Split -> viaSplit(route)
                    is WarpRoute.Socks -> viaSocks(route.socks)
                    is WarpRoute.TempProfile -> {
                        val port = ServerSocket(0).use { it.localPort }
                        val socks = LocalSocks("127.0.0.1", port, token(), token())
                        val c = CoreProcess("reg-$port").also { core = it }
                        val started = CoreStarter.start(context, route.profile, socks, false, "auto", process = c)
                        if (started.isFailure) throw IOException(started.exceptionOrNull()?.message ?: "did not start")
                        viaSocks(socks)
                    }
                }
                Log.i(TAG, "Trying ${route.label}")
                val value = block(client)
                Log.i(TAG, "Cloudflare reached ${route.label}")
                return@withContext Outcome(value, route, failures)
            } catch (e: IOException) {
                val why = "${route.title()}: ${classify(e)}"
                Log.w(TAG, why)
                failures += why
            } catch (e: RuntimeException) {
                if (e is CancellationException) throw e
                if (e is CloudflareAnswerException) {
                    if (route.ownAddress) refusals++
                } else if (route != WarpRoute.Devices) throw e
                val why = "${route.title()}: ${e.message}"
                Log.w(TAG, why)
                failures += why
            } finally {
                core?.stop()
            }
        }
        throw AllFailed(failures)
    }

    private fun base() = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)

    /**
     * The same requests to the API's newer name, by its published addresses
     * (DNS only if none of them connects). A blocked address must not eat the
     * time of the next one, hence the short connect timeout.
     */
    private fun viaDevicesHost(): OkHttpClient = base()
        .connectTimeout(5, TimeUnit.SECONDS)
        .toDevicesHost()
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                val system = try { Dns.SYSTEM.lookup(hostname) } catch (_: UnknownHostException) { emptyList() }
                if (hostname != WarpApi.HOST_DEVICES) return system.ifEmpty { throw UnknownHostException(hostname) }
                return (WarpApi.DEVICES_ADDRESSES.map { InetAddress.getByName(it) } + system).distinct()
            }
        })
        .build()

    private fun OkHttpClient.Builder.toDevicesHost() = addInterceptor { chain ->
        val req = chain.request()
        if (req.url.host != WarpApi.HOST) chain.proceed(req)
        else chain.proceed(req.newBuilder().url(req.url.newBuilder().host(WarpApi.HOST_DEVICES).build()).build())
    }

    private fun viaSplit(r: WarpRoute.Split): OkHttpClient {
        val b = base()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .socketFactory(HelloSplit.factory(r.host, r.mode))
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> =
                    if (hostname == WarpApi.HOST_DEVICES) WarpApi.DEVICES_ADDRESSES.map { InetAddress.getByName(it) }
                    else DohDns.lookup(hostname).take(2)
            })
        return (if (r.host == WarpApi.HOST_DEVICES) b.toDevicesHost() else b).build()
    }

    private fun viaSocks(s: LocalSocks): OkHttpClient = base()
        .socketFactory(Socks5Socket.factory(s.host, s.port, s.username, s.password))
        // the name goes to the tunnel's far end, never to the local DNS
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> = listOf(Socks5Socket.placeholder(hostname))
        })
        .build()

    /** What kind of blocking an error points to, in the user's language. */
    fun classify(e: Throwable): String {
        val chain = generateSequence(e) { it.cause }.toList()
        return when {
            chain.any { it is UnknownHostException } -> tr(R.string.trames_block_dns)
            chain.any { it is SSLException } || chain.any { it.message?.contains("reset", true) == true } ->
                tr(R.string.trames_block_tls)
            chain.any { it is SocketTimeoutException } || chain.any { it.message?.contains("timeout", true) == true } ->
                tr(R.string.trames_block_timeout)
            else -> e.message ?: e.javaClass.simpleName
        }
    }

    private fun token(): String {
        val b = ByteArray(12)
        SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    /** DNS over HTTPS to well-known resolver addresses (no name lookup needed). */
    object DohDns : Dns {
        private val client = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
        private val servers = listOf(
            "https://1.1.1.1/dns-query?name=%s&type=A",
            "https://1.0.0.1/dns-query?name=%s&type=A",
            "https://8.8.8.8/resolve?name=%s&type=A"
        )

        override fun lookup(hostname: String): List<InetAddress> {
            if (CoreLink.isIpLiteral(hostname)) return listOf(InetAddress.getByName(hostname))
            var last: Exception? = null
            for (url in servers) {
                try {
                    val req = Request.Builder().url(url.format(hostname)).header("Accept", "application/dns-json").build()
                    val body = client.newCall(req).execute().use { it.body?.string() ?: "" }
                    @Suppress("UNCHECKED_CAST")
                    val answers = (MiniJson.parseObject(body)?.get("Answer") as? List<Map<String, Any?>>).orEmpty()
                    val ips = answers.filter { (it["type"] as? Number)?.toInt() == 1 }
                        .mapNotNull { it["data"] as? String }
                        .filter { CoreLink.isIpLiteral(it) }
                        .map { InetAddress.getByName(it) }
                    if (ips.isNotEmpty()) return ips
                } catch (e: Exception) {
                    last = e
                }
            }
            throw UnknownHostException("$hostname: DNS over HTTPS failed" + (last?.message?.let { " ($it)" } ?: ""))
        }
    }
}
