package nz.owo.nfcard.ui

import nz.owo.nfcard.nfc.reader.transit.NAME_SEPARATOR
import nz.owo.nfcard.nfc.reader.transit.ROUTE_ARROW
import java.math.BigDecimal
import java.util.Locale

/** A station, or its code on the card if the name is not known. */
data class StationName(val original: String, val romanised: String?) {

    /** The original name in Chinese and Japanese, the romanised one in other languages. */
    val localized: String
        get() = if (Locale.getDefault().language in setOf("zh", "ja")) original else romanised ?: original

    companion object {
        fun parse(text: String): StationName =
            StationName(text.substringBefore(NAME_SEPARATOR), text.substringAfter(NAME_SEPARATOR, "").ifEmpty { null })
    }
}

data class Route(val from: StationName, val to: StationName)

/**
 * A transaction, split up for display. Transactions are kept as text, as in the history,
 * so this reads the text that the card readers write:
 *
 *     2026.12.01 08:31 Trip -210 → 1290 [新橋 / Shinbashi → 蒲田 / Kamata]
 *     2026.12.01 08:31 Trip -1550 → 9560 [no:20] [t:0000000000000000]
 *     2026.12.01 08:31 -2.50 [o:1.00] [112233445566]
 */
data class TransactionLine(
    /** As `yyyy.MM.dd`, or null if the card has none. */
    val date: String?,
    val time: String?,
    val kind: String?,
    val amount: String?,
    val balanceAfter: String?,
    val route: Route?,
    val overdraft: String?,
    val note: String?,
    val terminal: String? = null,
    val number: String? = null,
    val endTime: String? = null,
    /** Name of a [au.id.micolous.metrodroid.transit.Trip.Mode]. */
    val mode: String? = null,
    val lineName: String? = null,
    val company: String? = null,
    val vehicle: String? = null,
    val passengers: String? = null,
    /** Symbol of the currency, if it is not that of the card. */
    val currency: String? = null,
) {
    val balanceBefore: String?
        get() {
            val after = balanceAfter?.toBigDecimalOrNull() ?: return null
            val change = amount?.toBigDecimalOrNull() ?: BigDecimal.ZERO
            return (after - change).toPlainString()
        }

    /** True if there is more to show than fits in a row. */
    val hasDetails: Boolean
        get() = route?.from?.romanised != null || route?.to?.romanised != null || terminal != null || number != null ||
            endTime != null || company != null || vehicle != null || passengers != null

    companion object {
        private val PATTERN = Regex(
            """([\d-]{4}\.[\d-]{2}\.[\d-]{2})(?: (\d\d:\d\d|\*\*:\*\*))?(?: (?![+-]\d|→|\[)(\D\S*))?""" +
                """(?: ([+-]?\d+(?:\.\d+)?))?(?: → (-?\d+(?:\.\d+)?))?((?: \[[^]]*])*)"""
        )
        private val BRACKETS = Regex("""\[([^]]*)]""")

        fun parse(line: String): TransactionLine? {
            val match = PATTERN.matchEntire(line.trim()) ?: return null
            val (date, time, kind, amount, balance, brackets) = match.destructured
            val details = BRACKETS.findAll(brackets).map { it.groupValues[1] }.filter { it.isNotBlank() }.toList()
            return TransactionLine(
                date = date.takeIf { it[0].isDigit() },
                time = time.takeIf { it.isNotEmpty() && it[0].isDigit() },
                kind = kind.ifEmpty { null },
                amount = amount.ifEmpty { null },
                balanceAfter = balance.ifEmpty { null },
                route = details.firstOrNull { ROUTE_ARROW in it && TAGS.none(it::startsWith) }?.let {
                    Route(
                        StationName.parse(it.substringBefore(ROUTE_ARROW)),
                        StationName.parse(it.substringAfter(ROUTE_ARROW)),
                    )
                },
                overdraft = details.tagged("o:"),
                note = details.firstOrNull { ROUTE_ARROW !in it && TAGS.none(it::startsWith) }
                    ?.let { StationName.parse(it).localized },
                terminal = details.tagged("t:"),
                number = details.tagged("no:"),
                endTime = details.tagged("e:"),
                mode = details.tagged("m:"),
                lineName = details.tagged("l:"),
                company = details.tagged("c:"),
                vehicle = details.tagged("v:"),
                passengers = details.tagged("p:"),
                currency = details.tagged("s:"),
            )
        }

        private val TAGS = listOf("o:", "t:", "no:", "e:", "m:", "l:", "c:", "v:", "p:", "s:")

        private fun List<String>.tagged(tag: String): String? =
            firstOrNull { it.startsWith(tag) }?.removePrefix(tag)
    }
}
