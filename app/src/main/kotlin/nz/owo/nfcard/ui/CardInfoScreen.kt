package nz.owo.nfcard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nz.owo.nfcard.R
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.spec.Spec
import nz.owo.nfcard.ui.theme.NFCardThemeDefaults

@Composable
fun CardInfoScreen(card: Card) {
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.info_copied)
    val plainText = card.toPlainText()
    val ext = NFCardThemeDefaults.extendedColors

    Column(modifier = Modifier.fillMaxSize()) {
        // Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("NFCard", plainText))
                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
            }) {
                Icon(
                    Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.action_copy),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            IconButton(onClick = {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "NFCard")
                    putExtra(Intent.EXTRA_TEXT, plainText)
                }
                context.startActivity(Intent.createChooser(intent, null))
            }) {
                Icon(
                    Icons.Default.Share,
                    contentDescription = stringResource(R.string.action_share),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Card content
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
            ) {
                var first = true
                for (app in card.getApplications()) {
                    if (first) first = false
                    else Spacer(modifier = Modifier.height(24.dp))
                    ApplicationInfo(app)
                }
            }
        }
    }
}

@Composable
private fun ApplicationInfo(app: Application) {
    val ext = NFCardThemeDefaults.extendedColors
    val id = app.getProperty(Spec.PROP.ID)
    if (id != null) {
        Text(
            text = id.toString(),
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
        )
        Spacer(modifier = Modifier.height(4.dp))
        HorizontalDivider(color = ext.splitter, thickness = 1.dp)
        Spacer(modifier = Modifier.height(8.dp))
    }

    PropRow(Spec.PROP.SERIAL, app)
    PropRow(Spec.PROP.PARAM, app)
    PropRow(Spec.PROP.VERSION, app)
    PropRow(Spec.PROP.DATE, app)
    PropRow(Spec.PROP.COUNT, app)

    BalancePropRow(Spec.PROP.TLIMIT, app)
    BalancePropRow(Spec.PROP.DLIMIT, app)
    SpecialBalanceRow(Spec.PROP.ECASH, app)
    SpecialBalanceRow(Spec.PROP.BALANCE, app)
    BalancePropRow(Spec.PROP.OLIMIT, app)

    val logs = app.getProperty(Spec.PROP.TRANSLOG) as? Array<*>
    if (logs != null && logs.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = ext.splitter, thickness = 1.dp)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = Spec.PROP.TRANSLOG.toString(),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = ext.label,
        )
        Spacer(modifier = Modifier.height(4.dp))
        for (log in logs) {
            Text(
                text = log.toString(),
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun PropRow(prop: Spec.PROP, app: Application) {
    val ext = NFCardThemeDefaults.extendedColors
    val value = app.getStringProperty(prop)
    if (value.isNotEmpty()) {
        Row(modifier = Modifier.padding(vertical = 2.dp)) {
            Text(
                text = prop.toString(),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = ext.label,
            )
            Text(
                text = value,
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun BalancePropRow(prop: Spec.PROP, app: Application) {
    val ext = NFCardThemeDefaults.extendedColors
    val balance = app.getProperty(prop) as? Float
    if (balance != null && !balance.isNaN()) {
        val cur = app.getProperty(Spec.PROP.CURRENCY)?.toString() ?: ""
        Row(modifier = Modifier.padding(vertical = 2.dp)) {
            Text(
                text = prop.toString(),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = ext.label,
            )
            Text(
                text = String.format("%.2f %s", balance, cur),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SpecialBalanceRow(prop: Spec.PROP, app: Application) {
    val ext = NFCardThemeDefaults.extendedColors
    val balance = app.getProperty(prop) as? Float ?: return
    Row(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = prop.toString(),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = ext.label,
        )
        if (balance.isNaN()) {
            Text(
                text = Spec.PROP.ACCESS.toString(),
                fontSize = 16.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        } else {
            val cur = app.getProperty(Spec.PROP.CURRENCY)?.toString() ?: ""
            Text(
                text = String.format("%.2f ", balance),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = ext.balance,
            )
            Text(
                text = cur,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = ext.label,
            )
        }
    }
}
