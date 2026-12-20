package app.slipnet.presentation.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.slipnet.R
import app.slipnet.trames.core.XDrive
import app.slipnet.util.tr

/**
 * Trames: a new VLESS · XDRIVE profile — the storage the traffic goes
 * through and the VLESS keys of the server. Builds the profile's link and
 * hands it to the importer.
 */
@Composable
fun XDriveDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var storage by remember { mutableStateOf("yandex_s3") }
    var name by remember { mutableStateOf("XDRIVE") }
    var bucket by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf("") }
    var region by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf("xdrive") }
    var key1 by remember { mutableStateOf("") }
    var key2 by remember { mutableStateOf("") }
    var key3 by remember { mutableStateOf("") }
    var template by remember { mutableStateOf("") }
    var uuid by remember { mutableStateOf("") }
    var encryption by remember { mutableStateOf("") }
    var eco by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr(R.string.trames_xdrive_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(tr(R.string.trames_xdrive_explain), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                XField(name, { name = it }, R.string.trames_xdrive_name)

                Text(tr(R.string.trames_xdrive_storage), style = MaterialTheme.typography.titleSmall)
                for ((id, title) in listOf(
                    "yandex_s3" to R.string.trames_xdrive_yandex_s3,
                    "s3" to R.string.trames_xdrive_s3,
                    "yadisk" to R.string.trames_xdrive_yadisk,
                    "gdrive" to R.string.trames_xdrive_gdrive,
                    "template" to R.string.trames_xdrive_template
                )) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { storage = id; error = null },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = storage == id, onClick = { storage = id; error = null })
                        Text(tr(title), style = MaterialTheme.typography.bodyMedium)
                    }
                }

                when (storage) {
                    "yandex_s3", "s3" -> {
                        if (storage == "s3") {
                            XField(endpoint, { endpoint = it }, R.string.trames_xdrive_endpoint, hint = "https://s3.example.com")
                            XField(region, { region = it }, R.string.trames_xdrive_region, hint = "us-east-1")
                        }
                        XField(bucket, { bucket = it }, R.string.trames_xdrive_bucket)
                        XField(folder, { folder = it }, R.string.trames_xdrive_prefix)
                        XField(key1, { key1 = it }, R.string.trames_xdrive_access_key)
                        XField(key2, { key2 = it }, R.string.trames_xdrive_secret_key, secret = true)
                    }
                    "yadisk" -> {
                        XField(folder, { folder = it }, R.string.trames_xdrive_folder)
                        XField(key1, { key1 = it }, R.string.trames_xdrive_login)
                        XField(key2, { key2 = it }, R.string.trames_xdrive_app_password, secret = true)
                        Text(tr(R.string.trames_xdrive_yadisk_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    "gdrive" -> {
                        XField(folder, { folder = it }, R.string.trames_xdrive_drive_folder)
                        XField(key1, { key1 = it }, R.string.trames_xdrive_client_id)
                        XField(key2, { key2 = it }, R.string.trames_xdrive_client_secret, secret = true)
                        XField(key3, { key3 = it }, R.string.trames_xdrive_refresh_token, secret = true)
                    }
                    else -> {
                        XField(folder, { folder = it }, R.string.trames_xdrive_folder)
                        XField(template, { template = it }, R.string.trames_xdrive_template_json, mono = true, lines = 5)
                        XField(key1, { key1 = it }, R.string.trames_xdrive_secrets)
                    }
                }

                Text(tr(R.string.trames_xdrive_vless), style = MaterialTheme.typography.titleSmall)
                XField(uuid, { uuid = it }, R.string.trames_xdrive_uuid, mono = true)
                XField(encryption, { encryption = it }, R.string.trames_xdrive_encryption, mono = true, lines = 3)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { eco = !eco },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = eco, onCheckedChange = { eco = it })
                    Column {
                        Text(tr(R.string.trames_xdrive_eco), style = MaterialTheme.typography.bodyMedium)
                        Text(tr(R.string.trames_xdrive_eco_desc), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = validate(storage, bucket, endpoint, folder, key1, key2, key3, template, uuid, encryption)
                if (error != null) return@TextButton
                try {
                    val (service, secrets, extra, host) = when (storage) {
                        "yandex_s3" -> Quad("s3", listOf(key1, key2),
                            XDrive.s3Extra(XDrive.YANDEX_S3_ENDPOINT, XDrive.YANDEX_S3_REGION, bucket), "storage.yandexcloud.net")
                        "s3" -> Quad("s3", listOf(key1, key2),
                            XDrive.s3Extra(endpoint, region.ifBlank { "us-east-1" }, bucket),
                            endpoint.substringAfter("://").substringBefore('/').substringBefore(':'))
                        "yadisk" -> Quad("template", listOf(key1, key2),
                            XDrive.templateExtra(XDrive.YANDEX_DISK_TEMPLATE), "webdav.yandex.ru")
                        "gdrive" -> Quad("google-drive", listOf(key1, key2, key3), emptyMap(), "www.googleapis.com")
                        else -> Quad("template", key1.split(',').map { it.trim() }.filter { it.isNotEmpty() },
                            XDrive.templateExtra(template), "")
                    }
                    onCreate(
                        XDrive.buildLink(
                            XDrive.Fields(name.trim(), uuid.trim(), encryption.trim(), service, folder, secrets, extra, eco, host)
                        )
                    )
                } catch (e: Exception) {
                    error = e.message
                }
            }) { Text(tr(R.string.trames_xdrive_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr(R.string.main_screen_cancel)) } }
    )
}

private data class Quad(val service: String, val secrets: List<String>, val extra: Map<String, Any?>, val host: String)

private val UUID_RE = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

private fun validate(
    storage: String, bucket: String, endpoint: String, folder: String,
    key1: String, key2: String, key3: String, template: String, uuid: String, encryption: String
): String? = when {
    storage in setOf("yandex_s3", "s3") && bucket.isBlank() -> tr(R.string.trames_xdrive_err_bucket)
    storage == "s3" && !endpoint.trim().startsWith("http") -> tr(R.string.trames_xdrive_err_endpoint)
    folder.isBlank() -> tr(R.string.trames_xdrive_err_folder)
    storage != "template" && (key1.isBlank() || key2.isBlank()) -> tr(R.string.trames_xdrive_err_keys)
    storage == "gdrive" && key3.isBlank() -> tr(R.string.trames_xdrive_err_keys)
    storage == "template" && template.isBlank() -> tr(R.string.trames_xdrive_err_template)
    !UUID_RE.matches(uuid.trim()) -> tr(R.string.trames_xdrive_err_uuid)
    encryption.isBlank() || encryption.trim() == "none" -> tr(R.string.trames_xdrive_err_encryption)
    else -> null
}

@Composable
private fun XField(
    value: String,
    onChange: (String) -> Unit,
    label: Int,
    secret: Boolean = false,
    mono: Boolean = false,
    lines: Int = 1,
    hint: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(tr(label)) },
        placeholder = hint?.let { { Text(it) } },
        singleLine = lines == 1,
        minLines = lines,
        maxLines = if (lines == 1) 1 else lines + 3,
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = if (secret) KeyboardOptions(keyboardType = KeyboardType.Password) else KeyboardOptions.Default,
        textStyle = if (mono) MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth()
    )
}
