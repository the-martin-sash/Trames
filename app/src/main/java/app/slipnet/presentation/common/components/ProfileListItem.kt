package app.slipnet.presentation.common.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.slipnet.domain.model.PingResult
import app.slipnet.domain.model.ServerProfile
import app.slipnet.domain.model.TunnelType
import app.slipnet.domain.model.isAvailable
import app.slipnet.presentation.profiles.EditProfileViewModel
import app.slipnet.presentation.theme.ConnectedGreen
import app.slipnet.presentation.theme.ConnectingOrange
import app.slipnet.presentation.theme.DisconnectedRed
import app.slipnet.presentation.theme.WarningYellow
import app.slipnet.tunnel.DOH_SERVERS
import app.slipnet.R
import app.slipnet.util.tr

@Composable
fun ProfileListItem(
    profile: ServerProfile,
    isSelected: Boolean,
    isConnected: Boolean,
    pingResult: PingResult? = null,
    onClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onExportClick: () -> Unit,
    onShareQrClick: () -> Unit,
    onPinClick: () -> Unit,
    onPingClick: () -> Unit,
    isPingRunning: Boolean = false,
    // Trames: null = not part of automatic choice; true/false = in / left out
    autoIncluded: Boolean? = null,
    onAutoToggle: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showExportMenu by remember { mutableStateOf(false) }

    val cardShape = RoundedCornerShape(12.dp)

    val borderColor = when {
        isConnected -> ConnectedGreen
        isSelected -> MaterialTheme.colorScheme.primary
        else -> null
    }

    val containerColor = when {
        isConnected -> ConnectedGreen.copy(alpha = 0.08f)
        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
        else -> MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (borderColor != null) {
                    Modifier.border(
                        width = 2.dp,
                        color = borderColor,
                        shape = cardShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable { onClick() },
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Profile info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (profile.isPinned) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.PushPin,
                            contentDescription = tr(R.string.profile_list_item_pinned),
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (profile.isLocked) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = tr(R.string.profile_list_item_locked),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (profile.isExpired) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr(R.string.profile_list_item_expired),
                            style = MaterialTheme.typography.labelSmall,
                            color = DisconnectedRed,
                            modifier = Modifier
                                .background(
                                    DisconnectedRed.copy(alpha = 0.15f),
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (!profile.tunnelType.isAvailable()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tr(R.string.profile_list_item_not_available_in_lite),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f),
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (isConnected) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr(R.string.profile_list_item_connected),
                            style = MaterialTheme.typography.labelSmall,
                            color = ConnectedGreen,
                            modifier = Modifier
                                .background(
                                    ConnectedGreen.copy(alpha = 0.15f),
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    } else if (isSelected) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tr(R.string.profile_list_item_selected),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    // Ping result badge
                    when (pingResult) {
                        is PingResult.Pending -> {
                            Spacer(modifier = Modifier.width(8.dp))
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 1.5.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is PingResult.Testing -> {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.5.dp,
                                    color = ConnectingOrange
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = pingResult.phase,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ConnectingOrange,
                                    maxLines = 1
                                )
                            }
                        }
                        is PingResult.Success -> {
                            val isDnsTunneled = profile.tunnelType in listOf(
                                TunnelType.DNSTT, TunnelType.DNSTT_SSH,
                                TunnelType.SLIPSTREAM, TunnelType.SLIPSTREAM_SSH,
                                TunnelType.NOIZDNS, TunnelType.NOIZDNS_SSH
                            )
                            val latencyColor = if (isDnsTunneled) {
                                when {
                                    pingResult.latencyMs < 1000 -> ConnectedGreen
                                    pingResult.latencyMs < 2000 -> WarningYellow
                                    else -> DisconnectedRed
                                }
                            } else {
                                when {
                                    pingResult.latencyMs < 300 -> ConnectedGreen
                                    pingResult.latencyMs < 1000 -> ConnectingOrange
                                    else -> DisconnectedRed
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${pingResult.latencyMs}ms",
                                style = MaterialTheme.typography.labelSmall,
                                color = latencyColor,
                                modifier = Modifier
                                    .background(
                                        latencyColor.copy(alpha = 0.15f),
                                        RoundedCornerShape(4.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        is PingResult.Error -> {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = pingResult.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = DisconnectedRed,
                                modifier = Modifier
                                    .background(
                                        DisconnectedRed.copy(alpha = 0.15f),
                                        RoundedCornerShape(4.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        is PingResult.Skipped, null -> { /* nothing */ }
                    }
                }

                // Subtitle: server/domain info (hidden when locked)
                Text(
                    text = if (profile.isLocked) {
                        tr(R.string.profile_list_item_locked)
                    } else {
                        when (profile.tunnelType) {
                            TunnelType.DOH -> DOH_SERVERS.firstOrNull { it.url == profile.dohUrl }?.name
                                ?: profile.dohUrl
                            TunnelType.SSH -> "${profile.domain}:${profile.sshPort}"
                            TunnelType.DNSTT_SSH -> tr(R.string.profile_list_item_via_ssh, profile.domain)
                            TunnelType.NOIZDNS_SSH -> tr(R.string.profile_list_item_via_ssh, profile.domain)
                            TunnelType.NAIVE_SSH -> tr(R.string.profile_list_item_via_ssh_2, profile.domain, profile.naivePort)
                            TunnelType.NAIVE -> "${profile.domain}:${profile.naivePort}"
                            TunnelType.SNOWFLAKE -> tr(R.string.profile_list_item_tor_network)
                            TunnelType.XRAY, TunnelType.HYSTERIA2 ->
                                app.slipnet.trames.core.ShareLinks.parseOrNull(profile.shareLink)?.endpoint ?: profile.domain
                            TunnelType.AMNEZIAWG ->
                                app.slipnet.trames.core.AwgConf.parseOrNull(profile.shareLink)?.endpoint ?: profile.domain
                            TunnelType.OPERA ->
                                app.slipnet.trames.core.OperaConf.parseOrNull(profile.shareLink)?.endpoint ?: profile.domain
                            TunnelType.MASQUE ->
                                app.slipnet.trames.core.MasqueConf.parseOrNull(profile.shareLink)?.endpoint ?: profile.domain
                            else -> profile.domain
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Detail line: tunnel type
                Text(
                    text = when (profile.tunnelType) {
                        TunnelType.SNOWFLAKE -> EditProfileViewModel.detectBridgeType(profile.torBridgeLines).displayName
                        // Trames: protocol badge, e.g. "VLESS · Reality · XHTTP"
                        TunnelType.XRAY, TunnelType.HYSTERIA2, TunnelType.AMNEZIAWG, TunnelType.MASQUE, TunnelType.OPERA -> {
                            val label = when (profile.tunnelType) {
                                TunnelType.AMNEZIAWG -> app.slipnet.trames.core.AwgConf.parseOrNull(profile.shareLink)?.label
                                TunnelType.OPERA -> app.slipnet.trames.core.OperaConf.parseOrNull(profile.shareLink)?.label
                                TunnelType.MASQUE -> app.slipnet.trames.core.MasqueConf.parseOrNull(profile.shareLink)?.label
                                else -> app.slipnet.trames.core.ShareLinks.parseOrNull(profile.shareLink)?.label
                            } ?: profile.tunnelType.displayName
                            (if (profile.subscriptionUrl.isNotBlank()) "$label · ${tr(R.string.trames_badge_subscription)}" else label) +
                                (if (autoIncluded == false) " · ${tr(R.string.trames_badge_no_auto)}" else "")
                        }
                        else -> profile.tunnelType.displayName
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Action buttons (compact)
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onEditClick,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = tr(R.string.profile_list_item_edit),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // More menu: pin + export options
                Box {
                    IconButton(
                        onClick = { showExportMenu = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = tr(R.string.profile_list_item_more_options),
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    DropdownMenu(
                        expanded = showExportMenu,
                        onDismissRequest = { showExportMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (profile.isPinned) tr(R.string.profile_list_item_unpin) else tr(R.string.profile_list_item_pin_to_top)) },
                            onClick = {
                                showExportMenu = false
                                onPinClick()
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = null,
                                    tint = if (profile.isPinned)
                                        MaterialTheme.colorScheme.primary
                                    else
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        )
                        if (!profile.isLocked || profile.allowSharing) {
                            DropdownMenuItem(
                                text = { Text(tr(R.string.profile_list_item_export)) },
                                onClick = {
                                    showExportMenu = false
                                    onExportClick()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Share, contentDescription = null)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(tr(R.string.profile_list_item_share_qr_code)) },
                                onClick = {
                                    showExportMenu = false
                                    onShareQrClick()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.QrCode2, contentDescription = null)
                                }
                            )
                        }
                        if (autoIncluded != null) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (autoIncluded) tr(R.string.trames_auto_exclude)
                                        else tr(R.string.trames_auto_include)
                                    )
                                },
                                onClick = {
                                    showExportMenu = false
                                    onAutoToggle()
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.NetworkPing, contentDescription = null)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(tr(R.string.profile_list_item_real_ping)) },
                            onClick = {
                                showExportMenu = false
                                onPingClick()
                            },
                            enabled = !isPingRunning,
                            leadingIcon = {
                                Icon(Icons.Default.NetworkPing, contentDescription = null)
                            }
                        )
                    }
                }

                IconButton(
                    onClick = onDeleteClick,
                    enabled = !isConnected,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = tr(R.string.profile_list_item_delete),
                        modifier = Modifier.size(18.dp),
                        tint = if (!isConnected)
                            MaterialTheme.colorScheme.onSurfaceVariant
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    )
                }
            }
        }
    }
}
