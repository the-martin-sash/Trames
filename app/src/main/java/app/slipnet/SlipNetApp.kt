package app.slipnet

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import app.slipnet.data.local.datastore.PreferencesDataStore
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import app.slipnet.util.tr

@HiltAndroidApp
class SlipNetApp : Application() {

    @Inject lateinit var preferencesDataStore: PreferencesDataStore

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        // Trames: language must be ready before Hilt builds anything that might show text
        app.slipnet.util.AppLanguage.init(base)
    }

    override fun onCreate() {
        super.onCreate()
        app.slipnet.util.AppLanguage.init(this)
        createNotificationChannels()
        appScope.launch { preferencesDataStore.ensureProxyPortInitialized() }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(NotificationManager::class.java)

            // VPN Status Channel
            val vpnChannel = NotificationChannel(
                CHANNEL_VPN_STATUS,
                tr(R.string.slip_net_app_vpn_status),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = tr(R.string.slip_net_app_shows_current_vpn_connection_status)
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(vpnChannel)

            // Connection Events Channel
            val eventsChannel = NotificationChannel(
                CHANNEL_CONNECTION_EVENTS,
                tr(R.string.slip_net_app_connection_events),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = tr(R.string.slip_net_app_notifications_for_vpn_connection_events)
            }
            notificationManager.createNotificationChannel(eventsChannel)

            // DNS Scan Status Channel
            val scanChannel = NotificationChannel(
                CHANNEL_SCAN_STATUS,
                tr(R.string.slip_net_app_dns_scan),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = tr(R.string.slip_net_app_shows_dns_resolver_scan_progress)
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(scanChannel)
        }
    }

    companion object {
        const val CHANNEL_VPN_STATUS = "vpn_status"
        const val CHANNEL_CONNECTION_EVENTS = "connection_events"
        const val CHANNEL_SCAN_STATUS = "scan_status"
    }
}
