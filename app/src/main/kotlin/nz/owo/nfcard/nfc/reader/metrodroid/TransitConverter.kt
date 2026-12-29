package nz.owo.nfcard.nfc.reader.metrodroid

import au.id.micolous.metrodroid.multi.Localizer
import au.id.micolous.metrodroid.multi.R
import au.id.micolous.metrodroid.time.Daystamp
import au.id.micolous.metrodroid.time.Timestamp
import au.id.micolous.metrodroid.time.TimestampFull
import au.id.micolous.metrodroid.transit.CardInfo
import au.id.micolous.metrodroid.transit.CardInfoRegistry
import au.id.micolous.metrodroid.transit.Station
import au.id.micolous.metrodroid.transit.Subscription
import au.id.micolous.metrodroid.transit.TransitCurrency
import au.id.micolous.metrodroid.transit.TransitData
import au.id.micolous.metrodroid.transit.Trip
import au.id.micolous.metrodroid.transit.emv.EmvTransitData
import au.id.micolous.metrodroid.transit.ndef.NdefData
import au.id.micolous.metrodroid.transit.tfi_leap.LockedLeapTransitData
import au.id.micolous.metrodroid.transit.unknown.BlankTransitData
import au.id.micolous.metrodroid.transit.unknown.UnauthorizedTransitData
import au.id.micolous.metrodroid.ui.HeaderListItem
import au.id.micolous.metrodroid.ui.ListItemInterface
import au.id.micolous.metrodroid.ui.ListItemRecursive
import nz.owo.nfcard.nfc.reader.transit.LogKind
import nz.owo.nfcard.nfc.reader.transit.ROUTE_ARROW
import nz.owo.nfcard.nfc.reader.transit.TransitCard
import nz.owo.nfcard.nfc.reader.transit.TransitLog
import nz.owo.nfcard.spec.Spec
import java.time.LocalDate
import java.time.LocalDateTime

/** The app's own words for what a card stores. */
interface TransitTexts {
    /** Label of a ticket or pass. */
    val ticket: String
    val note: String
    val balance: String
    /** What to do about a MIFARE Classic card that needs a key. */
    val lockedClassic: String
    /** Why nothing can be read from other locked cards. */
    val locked: String
    val transfer: String
    val rejected: String
}

/** Turns what Metrodroid found on a card into what NFCard shows. */
class TransitConverter(private val texts: TransitTexts) {

    fun convert(data: TransitData): TransitCard {
        if (data is EmvTransitData) return bankCard(data)

        val balances = data.balances.orEmpty()
        val main = balances.firstOrNull()
        val currency = main?.balance?.let(::currencyOf)
        val trips = data.trips.orEmpty().sortedWith(Trip.Comparator())
        // Leap needs keys from a server
        val isLocked = data is UnauthorizedTransitData || data is LockedLeapTransitData
        val isUnlockable = (data as? UnauthorizedTransitData)?.isUnlockable == true

        return TransitCard(
            app = title(data.cardName),
            currency = currency ?: Spec.CUR.UNKNOWN,
            serial = data.serialNumber.orEmpty().trim(),
            balance = main?.balance?.mCurrency?.toLong(),
            hasBalance = main != null,
            validFrom = main?.validFrom?.let(::date),
            validUntil = main?.validTo?.let(::date),
            logs = trips.map { log(it, currency) },
            details = buildList {
                if (isLocked) {
                    add(Spec.Detail(texts.note, if (isUnlockable) texts.lockedClassic else texts.locked))
                }
                data.warning?.let { add(Spec.Detail(texts.note, it)) }
                balances.drop(1).forEach {
                    val money = Spec.formatMoney(major(it.balance), currencyOf(it.balance))
                    add(Spec.Detail(it.name ?: texts.balance, money))
                }
                data.subscriptions.orEmpty().forEach { add(Spec.Detail(texts.ticket, describe(it))) }
                if (!isLocked) addAll(rows(data.info.orEmpty()))
            },
            // Tags may hold a password, and the others have nothing to keep
            isPrivate = isLocked || data is BlankTransitData || data is NdefData,
        )
    }

    /** A card whose sectors are all or partly locked, so that it is not known what it is. */
    fun lockedClassic() = TransitCard(
        app = Localizer.localizeString(R.string.locked_mfc_card),
        currency = Spec.CUR.UNKNOWN,
        serial = "",
        balance = null,
        hasBalance = false,
        details = listOf(Spec.Detail(texts.note, texts.lockedClassic)),
        isPrivate = true,
    )

    /** Shows only the end of the number and leaves out the raw data, as with other apps for bank cards. */
    private fun bankCard(data: EmvTransitData): TransitCard {
        val wanted = setOf(R.string.expiry_date, R.string.transaction_counter).map { Localizer.localizeString(it) }
        return TransitCard(
            app = data.cardName.trim().ifEmpty { "EMV" },
            currency = Spec.CUR.UNKNOWN,
            serial = data.serialNumber?.filter(Char::isDigit)?.takeLast(4)?.let { "•••• $it" }.orEmpty(),
            balance = null,
            hasBalance = false,
            logs = data.trips.orEmpty().sortedWith(Trip.Comparator()).map { log(it, null) },
            details = rows(data.info.filter { it.text1?.unformatted in wanted }),
            isPrivate = true,
        )
    }

    private fun log(trip: Trip, cardCurrency: Spec.Currency?): TransitLog {
        val start = trip.startTimestamp
        val end = trip.endTimestamp
        val shown = start ?: end
        val fare = trip.fare as? TransitCurrency
        val currency = fare?.let(::currencyOf)
        val from = trip.startStation?.let(::name)
        val to = trip.endStation?.let(::name)
        val notes = listOfNotNull(
            if (from != null && to != null && from != to) null else from ?: to,
            texts.transfer.takeIf { trip.isTransfer },
            texts.rejected.takeIf { trip.isRejected },
            // A fare that is a word, such as "Tap on"
            trip.fare?.takeIf { it !is TransitCurrency }?.formatCurrencyString(true)?.unformatted?.let(::clean),
        )
        return TransitLog(
            time = shown?.let(::dateTime),
            hasTime = shown is TimestampFull,
            endTime = end?.takeIf { start != null && it is TimestampFull && it != start }?.let(::dateTime),
            kind = when {
                // Top-ups and refunds are negative fares
                fare != null && fare.mCurrency < 0 -> LogKind.TOPUP
                trip.mode == Trip.Mode.POS || trip.mode == Trip.Mode.VENDING_MACHINE -> LogKind.PURCHASE
                // A ticket paid with the card
                trip.mode == Trip.Mode.TICKET_MACHINE && fare != null -> LogKind.PURCHASE
                trip.mode in NOT_TRIPS -> LogKind.OTHER
                else -> LogKind.TRIP
            },
            change = fare?.let { -it.mCurrency.toLong() },
            currency = currency.takeIf { it != cardCurrency },
            detail = if (from != null && to != null && from != to) from + ROUTE_ARROW + to else notes.joinToString(", "),
            mode = trip.mode.takeIf { it != Trip.Mode.OTHER }?.name,
            line = Trip.getRouteDisplayName(trip)?.unformatted?.let(::clean),
            company = trip.getAgencyName(false)?.unformatted?.let(::clean),
            vehicle = trip.vehicleID?.let(::clean),
            terminal = trip.machineID?.let(::clean),
            passengers = trip.passengerCount.takeIf { it > 1 },
        )
    }

    private fun name(station: Station): String? = station.stationName?.unformatted?.let(::clean)

    /** The transactions are kept as text, so names must not contain what separates their parts. */
    private fun clean(text: String): String? =
        text.replace('[', '(').replace(']', ')').replace(ROUTE_ARROW, " - ").replace(" / ", "/")
            .replace(LINE_BREAKS, " ").trim().ifEmpty { null }

    private fun describe(ticket: Subscription): String = listOfNotNull(
        ticket.subscriptionName,
        ticket.getAgencyName(false)?.unformatted,
        ticket.formatValidity()?.unformatted,
        ticket.formatRemainingTrips(),
        ticket.remainingDayCount?.let { Localizer.localizePlural(R.plurals.remaining_day_count, it, it) },
        ticket.subscriptionState.takeIf { it != Subscription.SubscriptionState.UNKNOWN }
            ?.let { Localizer.localizeString(it.descriptionRes) },
    ).plus(rows(ticket.info.orEmpty()).map { "${it.label}: ${it.value}" })
        .map(String::trim).filter(String::isNotEmpty).distinct().joinToString("\n")

    private fun rows(items: List<ListItemInterface>): List<Spec.Detail> = items.flatMap { item ->
        val label = item.text1?.unformatted.orEmpty().trim()
        val value = item.text2?.unformatted.orEmpty().trim()
        when {
            item is HeaderListItem -> emptyList()
            item is ListItemRecursive -> {
                val children = rows(item.subTree.orEmpty())
                when {
                    value.isNotEmpty() -> listOf(Spec.Detail(label, value))
                    // A long text, folded in Metrodroid
                    children.size == 1 && children[0].label == texts.note -> listOf(Spec.Detail(label, children[0].value))
                    else -> children
                }
            }
            label.isEmpty() && value.isEmpty() -> emptyList()
            label.isEmpty() || value.isEmpty() -> listOf(Spec.Detail(texts.note, label + value))
            else -> listOf(Spec.Detail(label, value))
        }
    }

    private fun currencyOf(money: TransitCurrency): Spec.Currency =
        Spec.currencyOf(money.mCurrencyCode, decimals(money.mDivisor))

    private fun major(money: TransitCurrency): Float = (money.mCurrency.toDouble() / money.mDivisor).toFloat()

    private fun decimals(divisor: Int): Int = generateSequence(divisor) { it / 10 }.takeWhile { it >= 10 }.count()

    private fun dateTime(time: Timestamp): LocalDateTime = when (time) {
        is Daystamp -> date(time).atStartOfDay()
        is TimestampFull -> time.ldt.let { LocalDateTime.of(it.year, it.month.ordinal + 1, it.day, it.hour, it.minute) }
    }

    private fun date(time: Timestamp): LocalDate = LocalDate.ofEpochDay(time.toDaystamp().daysSinceEpoch.toLong())

    companion object {
        private val NOT_TRIPS = setOf(Trip.Mode.TICKET_MACHINE, Trip.Mode.OTHER, Trip.Mode.BANNED)
        private val LINE_BREAKS = Regex("\\s*[\\r\\n]+\\s*")

        /** "Oyster" to "Oyster (London, UK)", like the names of the other cards. */
        internal fun title(cardName: String): String {
            val place = find(cardName)?.locationId?.takeIf { it != R.string.location_worldwide }?.let { Localizer.localizeString(it) }
            return if (place == null || place in cardName) cardName else "$cardName ($place)"
        }

        /** The card with this name, with or without the place. */
        fun find(name: String): CardInfo? =
            CardInfoRegistry.allCards.firstOrNull { it.name == name }
                ?: CardInfoRegistry.allCards.firstOrNull { it.name == name.substringBeforeLast(" (") }
    }
}
