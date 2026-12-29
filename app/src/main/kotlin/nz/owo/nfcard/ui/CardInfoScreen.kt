package nz.owo.nfcard.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import nz.owo.nfcard.R
import nz.owo.nfcard.history.CardApplicationSnapshot
import nz.owo.nfcard.history.CardBalance
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.ui.components.DetailTopBar
import nz.owo.nfcard.ui.components.KeyValueRow
import nz.owo.nfcard.ui.components.SectionCard
import nz.owo.nfcard.ui.components.SectionHeader
import nz.owo.nfcard.ui.components.TonalIconBox
import nz.owo.nfcard.ui.icons.cardCategoryIcon
import nz.owo.nfcard.ui.theme.NFCardThemeDefaults

@Composable
fun CardInfoScreen(
    card: Card,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.info_copied)
    val plainText = remember(card) { card.toPlainText() }
    val snapshots = remember(card) { CardApplicationSnapshot.fromCard(card) }
    val headerTitle = snapshots.firstOrNull()?.name?.ifEmpty { null }
        ?: stringResource(R.string.card_details_title)

    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(
            title = headerTitle,
            onBack = onBack,
            actions = {
                IconButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("NFCard", plainText))
                    Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                }) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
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
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.action_share),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            },
        )

        CardDetailContent(
            applications = snapshots,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun CardDetailContent(
    applications: List<CardApplicationSnapshot>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        for (app in applications) {
            CardApplicationSection(app)
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun CardApplicationSection(app: CardApplicationSnapshot) {
    val ext = NFCardThemeDefaults.extendedColors

    // Primary hero card: identity + balance(s)
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TonalIconBox(
                icon = cardCategoryIcon(app.name),
                size = 44.dp,
                iconSize = 24.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.name.ifEmpty { stringResource(R.string.app_unknown) },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val serial = app.metadata.firstOrNull()?.value
                if (!serial.isNullOrEmpty() && app.primaryBalances.isNotEmpty()) {
                    Text(
                        text = serial,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (app.primaryBalances.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = ext.divider)
            Spacer(modifier = Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                app.primaryBalances.forEachIndexed { idx, balance ->
                    if (idx > 0) {
                        HorizontalDivider(color = ext.divider)
                    }
                    BalanceHeroRow(balance)
                }
            }
        }
    }

    // Metadata properties card
    if (app.metadata.isNotEmpty()) {
        SectionCard(contentPadding = 16.dp) {
            app.metadata.forEachIndexed { index, field ->
                KeyValueRow(
                    label = field.label,
                    value = field.value,
                    monospaceValue = index == 0,
                    showDivider = index < app.metadata.lastIndex,
                )
            }
        }
    }

    // Transaction logs card
    if (app.logs.isNotEmpty()) {
        SectionCard {
            SectionHeader(
                title = stringResource(R.string.card_section_transactions),
                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                trailing = {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = app.logs.size.toString(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                },
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = ext.divider)

            app.logs.forEachIndexed { index, log ->
                TransactionLogRow(
                    line = log,
                    showDivider = index < app.logs.lastIndex,
                )
            }
        }
    }
}

@Composable
private fun BalanceHeroRow(balance: CardBalance) {
    val ext = NFCardThemeDefaults.extendedColors
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = balance.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(4.dp))
        if (balance.accessDenied) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = balance.amount,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = balance.amount,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 32.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = ext.balance,
                )
                if (balance.currency.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = balance.currency,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TransactionLogRow(
    line: String,
    showDivider: Boolean,
) {
    val ext = NFCardThemeDefaults.extendedColors
    val isTopUp = line.contains(" +")
    val isSpend = line.contains(" -")

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isTopUp || isSpend) {
                Icon(
                    imageVector = if (isTopUp) Icons.Rounded.AddCircleOutline else Icons.Rounded.RemoveCircleOutline,
                    contentDescription = null,
                    tint = if (isTopUp) ext.verified else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = if (isTopUp) ext.verified else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
            )
        }
        if (showDivider) {
            HorizontalDivider(color = ext.divider, thickness = 1.dp)
        }
    }
}
