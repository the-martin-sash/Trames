package app.slipnet.presentation.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.slipnet.R
import app.slipnet.trames.core.CpsGen
import app.slipnet.trames.core.CpsProtocol
import app.slipnet.trames.core.JunkPreset
import app.slipnet.trames.core.Obfuscation
import app.slipnet.util.tr

/** Trames: true when [o] can be generated (the domain, if used, is valid). */
fun obfuscationValid(o: Obfuscation): Boolean =
    !CpsGen.usesDomain(o.protocol) || o.domain.isBlank() || CpsGen.isValidDomain(o.domain)

/**
 * Trames: choice of AmneziaWG client-side obfuscation — the protocol the
 * signature packets imitate, enhanced I2–I5, the domain and the junk preset.
 */
@Composable
fun ObfuscationPicker(value: Obfuscation, onChange: (Obfuscation) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tr(R.string.trames_cps_protocol), style = MaterialTheme.typography.titleSmall)
        val protocols = listOf(
            Triple(CpsProtocol.QUIC, R.string.trames_cps_quic, R.string.trames_cps_quic_desc),
            Triple(CpsProtocol.STUN, R.string.trames_cps_stun, R.string.trames_cps_stun_desc),
            Triple(CpsProtocol.DTLS, R.string.trames_cps_dtls, R.string.trames_cps_dtls_desc),
            Triple(CpsProtocol.SIP, R.string.trames_cps_sip, R.string.trames_cps_sip_desc),
            Triple(CpsProtocol.DNS, R.string.trames_cps_dns, R.string.trames_cps_dns_desc),
            Triple(CpsProtocol.STATIC, R.string.trames_cps_static, R.string.trames_cps_static_desc),
            Triple(CpsProtocol.NONE, R.string.trames_cps_none, R.string.trames_cps_none_desc)
        )
        for ((p, title, desc) in protocols) {
            ChoiceRow(
                selected = value.protocol == p,
                title = tr(title),
                desc = tr(desc),
                onClick = {
                    // keep a domain the user typed only if it fits the new protocol
                    val keep = CpsGen.usesDomain(p) && value.domain.isNotBlank() &&
                        value.domain != CpsGen.defaultDomain(value.protocol)
                    onChange(value.copy(protocol = p, domain = if (keep) value.domain else ""))
                }
            )
        }

        if (value.protocol != CpsProtocol.NONE) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onChange(value.copy(enhanced = !value.enhanced)) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = value.enhanced, onCheckedChange = { onChange(value.copy(enhanced = it)) })
                Column {
                    Text(tr(R.string.trames_cps_enhanced), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        tr(R.string.trames_cps_enhanced_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (CpsGen.usesDomain(value.protocol)) {
            val ok = obfuscationValid(value)
            val label = when (value.protocol) {
                CpsProtocol.QUIC -> R.string.trames_cps_domain_quic
                CpsProtocol.DNS -> R.string.trames_cps_domain_dns
                else -> R.string.trames_cps_domain_sip
            }
            OutlinedTextField(
                value = value.domain,
                onValueChange = { onChange(value.copy(domain = it.trim())) },
                label = { Text(tr(label)) },
                placeholder = { Text(CpsGen.defaultDomain(value.protocol)) },
                isError = !ok,
                supportingText = { Text(tr(if (ok) R.string.trames_cps_domain_hint else R.string.trames_warp_bad_sni)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Text(tr(R.string.trames_cps_junk), style = MaterialTheme.typography.titleSmall)
        val presets = listOf(
            JunkPreset.MOBILE to R.string.trames_cps_junk_mobile,
            JunkPreset.STRONG to R.string.trames_cps_junk_strong,
            JunkPreset.LIGHT to R.string.trames_cps_junk_light
        )
        for ((preset, title) in presets) {
            ChoiceRow(
                selected = value.junk == preset,
                title = tr(title),
                desc = "Jc ${preset.jc} · Jmin ${preset.jmin} · Jmax ${preset.jmax}",
                onClick = { onChange(value.copy(junk = preset)) }
            )
        }
    }
}

@Composable
private fun ChoiceRow(selected: Boolean, title: String, desc: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
