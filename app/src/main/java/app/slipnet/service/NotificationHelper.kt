package app.slipnet.service

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import app.slipnet.R
import app.slipnet.SlipNetApp
import app.slipnet.domain.model.ConnectionState
import app.slipnet.domain.model.TrafficStats
import app.slipnet.presentation.MainActivity
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import app.slipnet.util.tr

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val VPN_NOTIFICATION_ID = 1
        const val RECONNECT_NOTIFICATION_ID = 2
        const val DISCONNECT_NOTIFICATION_ID = 3
        private const val REQUEST_CODE_MAIN = 100
        private const val REQUEST_CODE_DISCONNECT = 101
        private const val REQUEST_CODE_RECONNECT = 102
        private const val REQUEST_CODE_RECONNECT_DISCONNECT = 103
        private const val REQUEST_CODE_AUTO_RECONNECT_CANCEL = 104
        const val AUTO_RECONNECT_NOTIFICATION_ID = 4
        const val PROBE_FAIL_NOTIFICATION_ID = 5
        private const val REQUEST_CODE_PROBE_RECONNECT = 105
        const val SCAN_NOTIFICATION_ID = 6
        private const val REQUEST_CODE_SCAN_STOP = 106
        private const val REQUEST_CODE_BOOT_RETRY_CANCEL = 107
        private const val REQUEST_CODE_SCAN = 108
    }

    private fun createServicePendingIntent(
        requestCode: Int,
        intent: Intent,
        foreground: Boolean = false
    ): PendingIntent {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return if (foreground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(context, requestCode, intent, flags)
        } else {
            PendingIntent.getService(context, requestCode, intent, flags)
        }
    }

    fun createVpnNotification(
        state: ConnectionState,
        isProxyOnly: Boolean = false,
        trafficStats: TrafficStats? = null,
        uploadSpeed: Long = 0,
        downloadSpeed: Long = 0
    ): Notification {
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_MAIN,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, SlipNetApp.CHANNEL_VPN_STATUS)
            .setSmallIcon(R.drawable.ic_trames_glyph)
            .setContentIntent(mainPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSortKey("0") // Pin position so frequent updates don't cause reordering
            .setWhen(0) // Fixed timestamp prevents MIUI/HyperOS from reordering on update
            .setShowWhen(false)

        when (state) {
            is ConnectionState.Disconnected -> {
                builder
                    .setContentTitle(tr(R.string.notification_helper_trames))
                    .setContentText(tr(R.string.notification_helper_disconnected))
            }
            is ConnectionState.Connecting -> {
                builder
                    .setContentTitle(tr(R.string.notification_helper_trames))
                    .setContentText(tr(R.string.notification_helper_connecting))
                    .setProgress(0, 0, true)
            }
            is ConnectionState.Connected -> {
                val disconnectIntent = Intent(context, SlipNetVpnService::class.java).apply {
                    action = SlipNetVpnService.ACTION_DISCONNECT
                }
                val disconnectPendingIntent = createServicePendingIntent(
                    requestCode = REQUEST_CODE_DISCONNECT,
                    intent = disconnectIntent
                )

                val reconnectIntent = Intent(context, SlipNetVpnService::class.java).apply {
                    action = SlipNetVpnService.ACTION_RECONNECT
                }
                val reconnectPendingIntent = createServicePendingIntent(
                    requestCode = REQUEST_CODE_RECONNECT,
                    intent = reconnectIntent
                )

                val hasTraffic = trafficStats != null && trafficStats.totalBytes > 0

                val bodyText = if (hasTraffic) {
                    val upLine = "\u2191 ${trafficStats!!.formatBytesSent()}  ${TrafficStats.formatSpeed(uploadSpeed)}"
                    val downLine = "\u2193 ${trafficStats.formatBytesReceived()}  ${TrafficStats.formatSpeed(downloadSpeed)}"
                    "$upLine\n$downLine"
                } else {
                    if (isProxyOnly) tr(R.string.notification_helper_proxy_is_active) else tr(R.string.notification_helper_vpn_is_active)
                }

                if (hasTraffic) {
                    builder.setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
                }

                builder
                    .setContentTitle(tr(R.string.notification_helper_connected, state.profile.name))
                    .setContentText(bodyText)
                    .addAction(
                        R.drawable.ic_shield,
                        tr(R.string.notification_helper_reconnect),
                        reconnectPendingIntent
                    )
                    .addAction(
                        R.drawable.ic_shield,
                        tr(R.string.notification_helper_disconnect),
                        disconnectPendingIntent
                    )
            }
            is ConnectionState.Disconnecting -> {
                builder
                    .setContentTitle(tr(R.string.notification_helper_trames))
                    .setContentText(tr(R.string.notification_helper_disconnecting))
                    .setProgress(0, 0, true)
            }
            is ConnectionState.Error -> {
                builder
                    .setContentTitle(tr(R.string.notification_helper_trames))
                    .setContentText(tr(R.string.notification_helper_error, state.message))
            }
        }

        return builder.build()
    }

    fun createKillSwitchNotification(profileName: String): Notification {
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_MAIN,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = Intent(context, SlipNetVpnService::class.java).apply {
            action = SlipNetVpnService.ACTION_DISCONNECT
        }
        val disconnectPendingIntent = createServicePendingIntent(
            requestCode = REQUEST_CODE_DISCONNECT,
            intent = disconnectIntent
        )

        return NotificationCompat.Builder(context, SlipNetApp.CHANNEL_VPN_STATUS)
            .setSmallIcon(R.drawable.ic_trames_glyph)
            .setContentTitle(tr(R.string.notification_helper_traffic_blocked_kill_switch_active))
            .setContentText(tr(R.string.notification_helper_reconnecting_to, profileName))
            .setContentIntent(mainPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(R.drawable.ic_shield, tr(R.string.notification_helper_disconnect), disconnectPendingIntent)
            .build()
    }

    fun createAutoReconnectNotification(
        profileName: String,
        attempt: Int,
        maxAttempts: Int
    ): Notification {
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_MAIN,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = Intent(context, SlipNetVpnService::class.java).apply {
            action = SlipNetVpnService.ACTION_DISCONNECT
        }
        val disconnectPendingIntent = createServicePendingIntent(
            requestCode = REQUEST_CODE_AUTO_RECONNECT_CANCEL,
            intent = disconnectIntent
        )

        return NotificationCompat.Builder(context, SlipNetApp.CHANNEL_VPN_STATUS)
            .setSmallIcon(R.drawable.ic_trames_glyph)
            .setContentTitle(tr(R.string.notification_helper_reconnecting_to, profileName))
            .setContentText(tr(R.string.notification_helper_attempt_of, attempt, maxAttempts))
            .setContentIntent(mainPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(R.drawable.ic_shield, tr(R.string.notification_helper_cancel), disconnectPendingIntent)
            .build()
    }

    fun createBootRetryNotification(
        profileName: String,
        attempt: Int,
        maxAttempts: Int
    ): Notification {
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_MAIN,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = Intent(context, SlipNetVpnService::class.java).apply {
            action = SlipNetVpnService.ACTION_DISCONNECT
        }
        val disconnectPendingIntent = createServicePendingIntent(
            requestCode = REQUEST_CODE_BOOT_RETRY_CANCEL,
            intent = disconnectIntent
        )

        return NotificationCompat.Builder(context, SlipNetApp.CHANNEL_VPN_STATUS)
            .setSmallIcon(R.drawable.ic_trames_glyph)
            .setContentTitle(tr(R.string.notification_helper_waiting_for_network))
            .setContentText(tr(R.string.notification_helper_attempt_of_2, attempt, maxAttempts, profileName.ifEmpty { "VPN" }))
            .setContentIntent(mainPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(R.drawable.ic_shield, tr(R.string.notification_helper_cancel), disconnectPendingIntent)
            .build()
    }

    fun createReconnectNotification(
        message: String,
        profileId: Long
    ): Notification {
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_MAIN,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val reconnectIntent = Intent(context, SlipNetVpnService::class.java).apply {
            action = SlipNetVpnService.ACTION_CONNECT
            putExtra(SlipNetVpnService.EXTRA_PROFILE_ID, profileId)
        }
        val reconnectPendingIntent = createServicePendingIntent(
            requestCode = REQUEST_CODE_RECONNECT,
            intent = reconnectIntent,
            foreground = true
        )

        return NotificationCompat.Builder(context, SlipNetApp.CHANNEL_CONNECTION_EVENTS)
            .setSmallIcon(R.drawable.ic_trames_glyph)
            .setContentTitle(tr(R.string.notification_helper_connection_lost))
            .setContentText(message)
            .setContentIntent(mainPendingIntent)
            .addAction(R.drawable.ic_shield, tr(R.string.notification_helper_reconnect), reconnectPendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
    }

    fun createSmartConnectNotification(
        transportName: String,
        attempt: Int,
        total: Int
    ): Notification {
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_MAIN,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, SlipNetApp.CHANNEL_VPN_STATUS)
            .setSmallIcon(R.drawable.ic_trames_glyph)
            .setContentTitle(tr(R.string.notification_helper_smart_connect_trying, transportName))
            .setContentText(tr(R.string.notification_helper_attempt_of, attempt, total))
            .setContentIntent(mainPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total, attempt, false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun createDisconnectedNotification(
        profileName: String,
        profileId: Long,
        chainId: Long = -1
    ): Notification {
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_MAIN,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val reconnectIntent = Intent(context, SlipNetVpnService::class.java).apply {
            action = SlipNetVpnService.ACTION_CONNECT
            if (chainId > 0) putExtra(SlipNetVpnService.EXTRA_CHAIN_ID, chainId)
            else putExtra(SlipNetVpnService.EXTRA_PROFILE_ID, profileId)
        }
        val reconnectPendingIntent = createServicePendingIntent(
            requestCode = REQUEST_CODE_RECONNECT_DISCONNECT,
            intent = reconnectIntent,
            foreground = true
        )

        return NotificationCompat.Builder(context, SlipNetApp.CHANNEL_CONNECTION_EVENTS)
            .setSmallIcon(R.drawable.ic_trames_glyph)
            .setContentTitle(tr(R.string.notification_helper_vpn_disconnected))
            .setContentText(tr(R.string.notification_helper_connection_to_was_interrupted, profileName))
            .setContentIntent(mainPendingIntent)
            .addAction(R.drawable.ic_shield, tr(R.string.notification_helper_reconnect), reconnectPendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
    }

    fun createProbeFailNotification(profileId: Long): Notification {
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_MAIN,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val reconnectIntent = Intent(context, SlipNetVpnService::class.java).apply {
            action = SlipNetVpnService.ACTION_CONNECT
            putExtra(SlipNetVpnService.EXTRA_PROFILE_ID, profileId)
        }
        val reconnectPendingIntent = createServicePendingIntent(
            requestCode = REQUEST_CODE_PROBE_RECONNECT,
            intent = reconnectIntent,
            foreground = true
        )

        return NotificationCompat.Builder(context, SlipNetApp.CHANNEL_CONNECTION_EVENTS)
            .setSmallIcon(R.drawable.ic_trames_glyph)
            .setContentTitle(tr(R.string.notification_helper_tunnel_not_passing_traffic))
            .setContentText(tr(R.string.notification_helper_the_vpn_tunnel_appears_to_be))
            .setContentIntent(mainPendingIntent)
            .addAction(R.drawable.ic_shield, tr(R.string.notification_helper_reconnect), reconnectPendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
    }

    fun createScanNotification(
        scannedCount: Int,
        totalCount: Int,
        workingCount: Int,
        isE2eRunning: Boolean = false,
        isScanning: Boolean = true,
        e2eTestedCount: Int = 0,
        e2eTotalCount: Int = 0,
        e2ePassedCount: Int = 0
    ): Notification {
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_SCAN,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, ScanService::class.java).apply {
            action = ScanService.ACTION_STOP
        }
        val stopPendingIntent = createServicePendingIntent(
            requestCode = REQUEST_CODE_SCAN_STOP,
            intent = stopIntent
        )

        val title = when {
            isE2eRunning && !isScanning -> tr(R.string.notification_helper_testing_tunnel_connections)
            isE2eRunning -> tr(R.string.notification_helper_scanning_testing_resolvers)
            else -> tr(R.string.notification_helper_scanning_dns_resolvers)
        }
        val text = when {
            isE2eRunning && !isScanning && e2eTotalCount > 0 ->
                tr(R.string.notification_helper_tested_passed, e2eTestedCount, e2eTotalCount, e2ePassedCount)
            totalCount > 0 ->
                tr(R.string.notification_helper_checked_working, scannedCount, totalCount, workingCount)
            else -> tr(R.string.notification_helper_starting_scan)
        }

        return NotificationCompat.Builder(context, SlipNetApp.CHANNEL_SCAN_STATUS)
            .setSmallIcon(R.drawable.ic_search)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(mainPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(totalCount, scannedCount, totalCount == 0)
            .addAction(R.drawable.ic_search, tr(R.string.notification_helper_stop), stopPendingIntent)
            .build()
    }

    fun createConnectionEventNotification(
        title: String,
        message: String
    ): Notification {
        val mainIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val mainPendingIntent = PendingIntent.getActivity(
            context,
            REQUEST_CODE_MAIN,
            mainIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, SlipNetApp.CHANNEL_CONNECTION_EVENTS)
            .setSmallIcon(R.drawable.ic_trames_glyph)
            .setContentTitle(title)
            .setContentText(message)
            .setContentIntent(mainPendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
    }
}
