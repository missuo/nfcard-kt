package nz.owo.nfcard.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nz.owo.nfcard.NFCardApp
import nz.owo.nfcard.R
import nz.owo.nfcard.ui.components.GroupedCard
import nz.owo.nfcard.ui.theme.NFCardThemeDefaults
import java.io.IOException

/** A key file has at most a few thousand keys. */
private const val MAX_FILE_SIZE = 1 shl 20

/** Imports and deletes the MIFARE Classic keys. */
@Composable
fun CardKeysSection() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val store = (context.applicationContext as NFCardApp).cardKeys
    var count by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(store) { count = withContext(Dispatchers.IO) { store.count } }

    /** Returns null if the file is too large or cannot be opened. */
    fun read(file: Uri): ByteArray? = try {
        context.contentResolver.openInputStream(file)?.use { input ->
            input.readNBytesCompat(MAX_FILE_SIZE + 1).takeIf { it.size <= MAX_FILE_SIZE }
        }
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val imported = withContext(Dispatchers.IO) {
                files.count { file -> read(file)?.let(store::import) == true }.also { count = store.count }
            }
            val failed = files.size - imported
            val message = listOfNotNull(
                resources.getString(R.string.keys_imported, imported).takeIf { imported > 0 },
                resources.getString(R.string.keys_failed, failed).takeIf { failed > 0 },
            ).joinToString("\n")
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.keys_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch {
                        withContext(Dispatchers.IO) { store.clear() }
                        count = 0
                    }
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GroupSectionLabel(stringResource(R.string.keys_section))
        GroupedCard {
            ActionRow(
                icon = Icons.Rounded.Key,
                title = stringResource(R.string.keys_title),
                subtitle = if (count == 0) stringResource(R.string.keys_none) else stringResource(R.string.keys_count, count),
                // Key files have no type of their own
                onClick = { picker.launch(arrayOf("*/*")) },
            )
            if (count > 0) {
                HorizontalDivider(
                    color = NFCardThemeDefaults.extendedColors.divider,
                    modifier = Modifier.padding(start = 56.dp),
                )
                ActionRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = stringResource(R.string.keys_clear),
                    color = MaterialTheme.colorScheme.error,
                    onClick = { confirmClear = true },
                )
            }
        }
        Text(
            text = stringResource(R.string.keys_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** `InputStream.readNBytes` needs Android 13. */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val buffer = ByteArray(limit)
    var size = 0
    while (size < limit) {
        val read = read(buffer, size, limit - size)
        if (read < 0) break
        size += read
    }
    return buffer.copyOf(size)
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (subtitle == null) color else MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
