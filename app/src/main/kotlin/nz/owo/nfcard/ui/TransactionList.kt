package nz.owo.nfcard.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DirectionsBoat
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import au.id.micolous.metrodroid.multi.Localizer
import au.id.micolous.metrodroid.transit.Trip
import nz.owo.nfcard.R
import nz.owo.nfcard.nfc.reader.transit.ROUTE_ARROW
import nz.owo.nfcard.spec.Spec
import nz.owo.nfcard.ui.components.KeyValueRow
import nz.owo.nfcard.ui.components.TonalIconBox
import nz.owo.nfcard.ui.theme.NFCardThemeDefaults
import java.time.DateTimeException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Transactions under a heading for each day. [currency] is that of the card, as a symbol or an old name. */
@Composable
fun TransactionList(logs: List<String>, currency: String) {
    val symbol = Spec.currencySymbol(currency)
    val ext = NFCardThemeDefaults.extendedColors
    val lines = remember(logs) { logs.map { it to TransactionLine.parse(it) } }
    val anyDetails = lines.any { it.second?.hasDetails == true }
    // A transaction without a date stays below the one before it, as the card keeps them in order
    val headings = remember(lines) {
        var current: String? = null
        lines.mapIndexed { index, (_, line) ->
            val isNew = index == 0 || (line?.date != null && line.date != current)
            if (line?.date != null) current = line.date
            isNew && line != null
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        lines.forEachIndexed { index, (text, line) ->
            if (line != null && headings[index]) {
                Text(
                    text = line.date?.let(::formatDay) ?: stringResource(R.string.log_no_date),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
                )
            } else if (index > 0) {
                HorizontalDivider(color = ext.divider, modifier = Modifier.padding(start = 48.dp))
            }
            if (line != null) {
                TransactionRow(line, line.currency ?: symbol, showNoDate = line.date == null && !headings[index], reserveArrow = anyDetails)
            } else UnknownRow(text)
        }
    }
}

@Composable
private fun TransactionRow(line: TransactionLine, symbol: String, showNoDate: Boolean, reserveArrow: Boolean) {
    var expanded by rememberSaveable(line) { mutableStateOf(false) }
    val ext = NFCardThemeDefaults.extendedColors
    val trip = stringResource(R.string.log_trip)
    val topUp = stringResource(R.string.log_topup)
    val purchase = stringResource(R.string.log_purchase)
    val isTopUp = line.kind == topUp || line.amount?.startsWith("+") == true
    val isTrip = line.route != null || line.kind == trip
    // Cards without a transaction type still tell payments from top-ups by the sign
    val kind = line.kind ?: when {
        isTopUp -> topUp
        line.amount?.startsWith("-") == true -> purchase
        else -> stringResource(R.string.log_other)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                enabled = line.hasDetails,
                onClickLabel = stringResource(
                    if (expanded) R.string.passport_cert_hide_details else R.string.passport_cert_show_details
                ),
            ) { expanded = !expanded }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TonalIconBox(
            icon = when {
                isTopUp -> Icons.Rounded.Add
                line.mode in BUS_MODES -> Icons.Rounded.DirectionsBus
                line.mode == Trip.Mode.FERRY.name -> Icons.Rounded.DirectionsBoat
                isTrip -> Icons.Rounded.DirectionsTransit
                kind == purchase -> Icons.Rounded.ShoppingBag
                else -> Icons.AutoMirrored.Rounded.ReceiptLong
            },
            containerColor = if (isTopUp) ext.verifiedContainer else MaterialTheme.colorScheme.primaryContainer,
            iconTint = if (isTopUp) ext.verified else MaterialTheme.colorScheme.primary,
            size = 36.dp,
            iconSize = 20.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = line.route?.let { it.from.localized + ROUTE_ARROW + it.to.localized } ?: kind,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val details = listOfNotNull(
                line.time ?: if (showNoDate) stringResource(R.string.log_no_date) else null,
                line.mode?.let(::modeName) ?: kind.takeIf { line.route != null },
                line.lineName,
                line.note,
                line.overdraft?.let { stringResource(R.string.log_overdraft, Spec.withSymbol(it, symbol)) },
            )
            if (details.isNotEmpty()) {
                Text(
                    text = details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            line.amount?.let {
                Text(
                    text = Spec.withSymbol(it, symbol).replace('-', '−'),
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (isTopUp) ext.verified else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
            line.balanceAfter?.let {
                Text(
                    text = stringResource(R.string.log_balance_after, Spec.withSymbol(it, symbol)),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (line.hasDetails) {
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp).size(20.dp),
            )
        } else if (reserveArrow) {
            Spacer(modifier = Modifier.width(24.dp))
        }
    }
    AnimatedVisibility(visible = expanded) {
        TransactionDetails(line, symbol)
    }
}

@Composable
private fun TransactionDetails(line: TransactionLine, symbol: String) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            val before = line.balanceBefore
            if (line.route != null) {
                FromTo(
                    stringResource(R.string.log_from), line.route.from.original, line.route.from.romanised,
                    stringResource(R.string.log_to), line.route.to.original, line.route.to.romanised,
                )
            } else if (before != null && line.balanceAfter != null) {
                FromTo(
                    stringResource(R.string.log_balance_start), Spec.withSymbol(before, symbol), null,
                    stringResource(R.string.log_balance_end), Spec.withSymbol(line.balanceAfter, symbol), null,
                )
            }
            val fields = listOfNotNull(
                line.endTime?.let { stringResource(R.string.log_end_time) to it },
                line.company?.let { stringResource(R.string.log_company) to it },
                line.vehicle?.let { stringResource(R.string.log_vehicle) to it },
                line.passengers?.let { stringResource(R.string.log_passengers) to it },
                line.terminal?.let { stringResource(R.string.log_terminal) to it },
                line.number?.let { stringResource(R.string.log_number) to it },
            )
            if (fields.isNotEmpty()) Spacer(modifier = Modifier.padding(top = 6.dp))
            fields.forEachIndexed { index, (label, value) ->
                KeyValueRow(label = label, value = value, showDivider = index < fields.lastIndex)
            }
        }
    }
}

/** The start on the left and the end on the right, each with small text below. */
@Composable
private fun FromTo(
    fromLabel: String, from: String, fromSmall: String?,
    toLabel: String, to: String, toSmall: String?,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        LabelledName(fromLabel, from, fromSmall, TextAlign.Start, Modifier.weight(1f))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 12.dp).size(20.dp),
        )
        LabelledName(toLabel, to, toSmall, TextAlign.End, Modifier.weight(1f))
    }
}

@Composable
private fun LabelledName(label: String, name: String, small: String?, align: TextAlign, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = align,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = align,
            modifier = Modifier.fillMaxWidth(),
        )
        if (small != null) {
            Text(
                text = small,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = align,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun UnknownRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(vertical = 10.dp),
    )
}

private val BUS_MODES = setOf(Trip.Mode.BUS.name, Trip.Mode.TROLLEYBUS.name)

private fun modeName(mode: String): String? =
    Trip.Mode.entries.firstOrNull { it.name == mode }?.let { Localizer.localizeString(it.contentDescription) }

private fun formatDay(date: String): String = try {
    val locale = Locale.getDefault()
    val pattern = DateFormat.getBestDateTimePattern(locale, "yMMMdEEE")
    LocalDate.parse(date.replace('.', '-')).format(DateTimeFormatter.ofPattern(pattern, locale))
} catch (_: DateTimeException) {
    date
} catch (_: IllegalArgumentException) {
    date
}
