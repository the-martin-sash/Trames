package app.slipnet.trames.core

/**
 * Trames: the names Cloudflare's WARP API answers under. The requests are the
 * same for both. Pure JVM.
 */
object WarpApi {
    /** The older name; Russian networks block it. */
    const val HOST = "api.cloudflareclient.com"
    /** The name Cloudflare's own client uses since 2026.6.0. */
    const val HOST_DEVICES = "api.devices.cloudflare.com"
    /**
     * Addresses of [HOST_DEVICES] as Cloudflare publishes them for firewalls,
     * so a blocked or forged DNS answer does not matter. The certificate is
     * still checked against the name.
     */
    val DEVICES_ADDRESSES = listOf(
        "162.159.137.105", "162.159.138.105",
        "2606:4700:7::a29f:8969", "2606:4700:7::a29f:8a69"
    )
    const val VERSION = "v0a5641"
}
