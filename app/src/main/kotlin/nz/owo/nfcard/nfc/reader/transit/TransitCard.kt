package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.spec.Spec
import java.io.IOException
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Sends one command to the card. Throws [IOException] only if the card is out of range. */
fun interface CardLink {
    @Throws(IOException::class)
    fun transceive(command: ByteArray): ByteArray
}

/** Separates the entry and exit stations in [TransitLog.detail]. */
const val ROUTE_ARROW = " → "

/** Separates the original and romanised name of a station. */
const val NAME_SEPARATOR = " / "

enum class LogKind { TRIP, PURCHASE, TOPUP, OTHER }

/** One transaction. Amounts are in the smallest currency unit; [change] is negative for a payment. */
data class TransitLog(
    val time: LocalDateTime?,
    val kind: LogKind,
    val change: Long? = null,
    val balanceAfter: Long? = null,
    val detail: String = "",
    /** False if the card stores only the date. */
    val hasTime: Boolean = true,
    /** Number of the gate, bus reader or machine. */
    val terminal: String? = null,
    /** Counts the transactions of the card. */
    val number: Long? = null,
    /** The end of a trip, if the card stores it apart from [time]. */
    val endTime: LocalDateTime? = null,
    /** Name of a [au.id.micolous.metrodroid.transit.Trip.Mode]. */
    val mode: String? = null,
    val line: String? = null,
    val company: String? = null,
    val vehicle: String? = null,
    val passengers: Int? = null,
    /** Set if it is not that of the card. */
    val currency: Spec.Currency? = null,
)

/** What a transit card reader found. [balance] is in the smallest currency unit, null if unreadable. */
data class TransitCard(
    /** A [Spec.APP], or the name of the card. */
    val app: Any,
    val currency: Spec.Currency,
    val serial: String,
    val balance: Long?,
    val validFrom: LocalDate? = null,
    val validUntil: LocalDate? = null,
    val logs: List<TransitLog> = emptyList(),
    val details: List<Spec.Detail> = emptyList(),
    /** False if this kind of card stores no balance, which is different from an unreadable one. */
    val hasBalance: Boolean = true,
    /** True to keep the card out of the history. */
    val isPrivate: Boolean = false,
    /** How many transactions the card has counted. */
    val count: Int? = null,
) {
    fun toApplication() = Application().apply {
        setProperty(Spec.PROP.ID, app)
        setProperty(Spec.PROP.CURRENCY, currency)
        if (hasBalance) {
            setProperty(Spec.PROP.BALANCE, balance?.let { currency.toMajor(it).toFloat() } ?: Float.NaN)
        }
        if (details.isNotEmpty()) setProperty(Spec.PROP.DETAILS, details)
        if (count != null) setProperty(Spec.PROP.COUNT, count)
        if (isPrivate) setProperty(Spec.PROP.PRIVATE, true)
        if (serial.isNotEmpty()) setProperty(Spec.PROP.SERIAL, serial)
        validity()?.let { setProperty(Spec.PROP.DATE, it) }
        if (logs.isNotEmpty()) {
            setProperty(Spec.PROP.TRANSLOG, logs.map { formatLog(it, Spec.logKindName(it.kind)) }.toTypedArray())
        }
    }

    internal fun validity(): String? {
        if (validFrom == null && validUntil == null) return null
        return "${validFrom?.format(DATE) ?: "?"} - ${validUntil?.format(DATE) ?: "?"}"
    }

    internal fun formatLog(log: TransitLog, kindName: String): String = buildList {
        add(log.time?.format(if (log.hasTime) DATE_TIME else DATE) ?: "----.--.--")
        add(kindName)
        log.change?.let { add((if (it > 0) "+" else "") + format(it, log.currency ?: currency)) }
        log.balanceAfter?.let { add("→ ${format(it, currency)}") }
        if (log.detail.isNotEmpty()) add("[${log.detail}]")
        log.number?.let { add("[no:$it]") }
        log.terminal?.let { add("[t:$it]") }
        log.endTime?.let { add("[e:${it.format(if (it.toLocalDate() == log.time?.toLocalDate()) TIME else DATE_TIME)}]") }
        log.mode?.let { add("[m:$it]") }
        log.line?.let { add("[l:$it]") }
        log.company?.let { add("[c:$it]") }
        log.vehicle?.let { add("[v:$it]") }
        log.passengers?.let { add("[p:$it]") }
        log.currency?.let { add("[s:$it]") }
    }.joinToString(" ")

    private fun format(amount: Long, currency: Spec.Currency) =
        String.format(Locale.ROOT, "%.${currency.decimals}f", currency.toMajor(amount))

    private companion object {
        val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.ROOT)
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm", Locale.ROOT)
    }
}

// Byte helpers

internal fun ByteArray.u8(offset: Int): Int = this[offset].toInt() and 0xFF

internal fun ByteArray.uintBE(offset: Int, length: Int): Long =
    (offset until offset + length).fold(0L) { value, i -> (value shl 8) or u8(i).toLong() }

internal fun ByteArray.uintLE(offset: Int, length: Int): Long =
    (offset + length - 1 downTo offset).fold(0L) { value, i -> (value shl 8) or u8(i).toLong() }

internal fun ByteArray.intBE(offset: Int, length: Int): Long {
    val value = uintBE(offset, length)
    val bits = length * 8
    return if (value shr (bits - 1) == 0L) value else value - (1L shl bits)
}

/** Reads [length] bits starting at bit [offset], most significant bit first. */
internal fun ByteArray.bits(offset: Int, length: Int): Long =
    (offset until offset + length).fold(0L) { value, bit ->
        (value shl 1) or ((u8(bit / 8) shr (7 - bit % 8)) and 1).toLong()
    }

internal fun ByteArray.hex(offset: Int = 0, length: Int = size - offset): String =
    (offset until offset + length).joinToString("") { "%02X".format(Locale.ROOT, u8(it)) }

internal fun ByteArray.isBlank(): Boolean = all { it == 0.toByte() }

internal fun dateTimeOrNull(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0): LocalDateTime? =
    try {
        LocalDateTime.of(year, month, day, hour, minute)
    } catch (_: DateTimeException) {
        null
    }

/** An ISO 7816 response split into data and status word. */
internal class ApduResponse(raw: ByteArray) {
    val sw: Int = if (raw.size >= 2) raw.uintBE(raw.size - 2, 2).toInt() else 0
    val data: ByteArray = if (raw.size >= 2) raw.copyOf(raw.size - 2) else ByteArray(0)
    val isOk: Boolean get() = sw == 0x9000
}

/** Sends an APDU, following "more data" (61xx) and "wrong Le" (6Cxx) answers. */
@Throws(IOException::class)
internal fun CardLink.apdu(command: ByteArray): ApduResponse {
    var response = ApduResponse(transceive(command))
    if (response.sw shr 8 == 0x6C) {
        response = ApduResponse(transceive(command.copyOf().also { it[it.size - 1] = response.sw.toByte() }))
    }
    var data = response.data
    while (response.sw shr 8 == 0x61) {
        response = ApduResponse(transceive(byteArrayOf(0x00, 0xC0.toByte(), 0x00, 0x00, response.sw.toByte())))
        if (response.data.isEmpty()) break
        data += response.data
    }
    return ApduResponse(data + byteArrayOf((response.sw shr 8).toByte(), response.sw.toByte()))
}

internal fun hexBytes(hex: String): ByteArray =
    hex.filterNot { it.isWhitespace() }.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
