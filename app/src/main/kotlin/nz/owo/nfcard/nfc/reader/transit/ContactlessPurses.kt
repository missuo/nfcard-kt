/*
 * Singapore CEPAS and Korea KS X 6924 cards. Commands and record layouts are ported from
 * CoreExtendedNFC, Copyright (c) 2026 @Lakr233, MIT License (licenses/CoreExtendedNFC-MIT.txt).
 */
package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.spec.Spec
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime

/** EZ-Link, NETS FlashPay and other CEPAS cards. */
object Cepas {
    private val SELECT = hexBytes("00A40000024000")
    private val GET_PURSE = hexBytes("9032030000")
    private val GET_PURSE_LEGACY = hexBytes("903203000000")
    private val EPOCH = LocalDateTime.of(1995, 1, 1, 0, 0) // Singapore time

    @Throws(IOException::class)
    fun read(link: CardLink): TransitCard? {
        if (!link.apdu(SELECT).isOk) return null
        var response = link.apdu(GET_PURSE)
        if (response.sw == 0x6700) response = link.apdu(GET_PURSE_LEGACY)
        val purse = response.data
        if (!response.isOk || purse.size < 63 || purse.u8(0) != 2) return null

        val serial = purse.hex(8, 8)
        return TransitCard(
            app = when (serial.take(3)) {
                "100" -> Spec.APP.EZLINK
                "111" -> Spec.APP.NETSFLASHPAY
                else -> Spec.APP.CEPAS
            },
            currency = Spec.CUR.SGD,
            serial = serial,
            balance = purse.intBE(2, 3),
            validFrom = EPOCH.plusDays(purse.uintBE(26, 2)).toLocalDate(),
            validUntil = EPOCH.plusDays(purse.uintBE(24, 2)).toLocalDate(),
            logs = readHistory(link, purse.u8(40)),
        )
    }

    private fun readHistory(link: CardLink, count: Int): List<TransitLog> {
        val logs = ArrayList<TransitLog>()
        while (logs.size < count) {
            val length = minOf(15, count - logs.size) * 16
            val page = link.apdu(
                byteArrayOf(0x90.toByte(), 0x32, 0x03, 0x00, 0x01, logs.size.toByte(), length.toByte())
            )
            if (!page.isOk || page.data.size < 16) break
            for (start in 0..page.data.size - 16 step 16) {
                logs += parse(page.data.copyOfRange(start, start + 16))
            }
        }
        return logs
    }

    private fun parse(record: ByteArray): TransitLog {
        val type = record.u8(0)
        val kind = when (type) {
            0x30, 0x31 -> LogKind.TRIP
            0x03, 0x75, 0x76 -> LogKind.TOPUP // 0x76: bus refund
            0x01, 0x04 -> LogKind.PURCHASE
            else -> LogKind.OTHER
        }
        val text = record.copyOfRange(8, 16)
        val isText = text.all { it == 0.toByte() || it in 0x20..0x7E }
        return TransitLog(
            time = EPOCH.plusSeconds(record.uintBE(4, 4)),
            kind = kind,
            change = if (kind == LogKind.OTHER) null else record.intBE(1, 3),
            detail = if (isText) {
                val detail = String(text, Charsets.US_ASCII).trim { it <= ' ' }
                if (type == 0x30) detail.replace("-", ROUTE_ARROW) else detail
            } else "",
        )
    }
}

/** T-money, Cashbee and other KS X 6924 cards, and Snapper from Wellington, which shares T-money's AID. */
object KoreaTransit {
    private val T_MONEY = hexBytes("D4100000030001")
    private val AIDS = listOf(
        Spec.APP.TMONEY to T_MONEY,
        Spec.APP.CASHBEE to hexBytes("D4100000140001"),
        Spec.APP.MOIBA to hexBytes("D4100000300001"),
        Spec.APP.EBCARD to hexBytes("D410000029000001"),
        Spec.APP.KCASH to hexBytes("D4106509900020"),
        // Last: other cards also have this application, but keep their purse in one of the above
        Spec.APP.HYUNDAICARD to hexBytes("A0000004520001"),
    )
    private val GET_BALANCE = hexBytes("904C000004")
    private const val MAX_RECORDS = 32

    @Throws(IOException::class)
    fun read(link: CardLink): TransitCard? {
        for ((app, aid) in AIDS) {
            val fci = link.apdu(byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, aid.size.toByte()) + aid + 0x00)
            if (!fci.isOk) continue

            val balance = link.apdu(GET_BALANCE)
            if (!balance.isOk || balance.data.size < 4) continue
            val records = readRecords(link)
            val isSnapper = app == Spec.APP.TMONEY && isSnapper(records)
            val purse = findTag(fci.data, 0xB0)?.takeIf { it.size >= 25 }
            return TransitCard(
                app = if (isSnapper) Spec.APP.SNAPPER else app,
                currency = if (isSnapper) Spec.CUR.NZD else Spec.CUR.KRW,
                serial = purse?.hex(4, 8) ?: "",
                balance = balance.data.uintBE(0, 4),
                validFrom = purse?.let { bcdDate(it, 17) },
                validUntil = purse?.let { bcdDate(it, 21) },
                // Snapper records have a different layout
                logs = if (isSnapper) emptyList() else records.mapNotNull(::parse),
            )
        }
        return null
    }

    private fun readRecords(link: CardLink): List<ByteArray> =
        (1..MAX_RECORDS).asSequence()
            .map { link.apdu(byteArrayOf(0x00, 0xB2.toByte(), it.toByte(), 0x24, 0x00)) }
            .takeWhile { it.isOk }
            .map { it.data }
            .toList()

    /** Snapper fills the bytes where T-money keeps the date with 0xFF in every record. */
    private fun isSnapper(records: List<ByteArray>): Boolean =
        records.isNotEmpty() && records.all { r -> r.size == 46 && (26 until 46).all { r.u8(it) == 0xFF } }

    private fun parse(record: ByteArray): TransitLog? {
        if (record.size < 33) return null
        val cost = record.uintBE(10, 4)
        val time = bcdDate(record, 26)?.let { date ->
            val hour = bcd(record, 30)
            val minute = bcd(record, 31)
            if (hour == null || minute == null) null
            else dateTimeOrNull(date.year, date.monthValue, date.dayOfMonth, hour, minute)
        }
        if (cost == 0L && time == null) return null // unused slot
        val kind = when (record.u8(0)) {
            0x01 -> LogKind.TRIP
            0x02 -> LogKind.TOPUP
            else -> LogKind.OTHER
        }
        return TransitLog(
            time = time,
            kind = kind,
            change = when (kind) {
                LogKind.TRIP -> -cost
                LogKind.TOPUP -> cost
                else -> null
            },
            balanceAfter = record.uintBE(2, 4),
            terminal = record.hex(14, 8).takeIf { it.any { digit -> digit != '0' } },
            number = record.uintBE(6, 4),
        )
    }

    private fun bcd(data: ByteArray, offset: Int): Int? {
        val high = data.u8(offset) shr 4
        val low = data.u8(offset) and 0x0F
        return if (high > 9 || low > 9) null else high * 10 + low
    }

    private fun bcdDate(data: ByteArray, offset: Int): LocalDate? {
        val (century, year, month, day) = List(4) { bcd(data, offset + it) ?: return null }
        return dateTimeOrNull(century * 100 + year, month, day)?.toLocalDate()
    }

    /** Finds a one-byte tag, looking inside the FCI templates 6F and A5. */
    private fun findTag(data: ByteArray, tag: Int): ByteArray? {
        var pos = 0
        while (pos + 2 <= data.size) {
            val current = data.u8(pos++)
            if (current and 0x1F == 0x1F) pos++ // two-byte tag
            if (pos >= data.size) return null
            var length = data.u8(pos++)
            if (length and 0x80 != 0) {
                val count = length and 0x7F
                if (count !in 1..2 || pos + count > data.size) return null
                length = data.uintBE(pos, count).toInt()
                pos += count
            }
            if (pos + length > data.size) return null
            val value = data.copyOfRange(pos, pos + length)
            if (current == tag) return value
            if (current == 0x6F || current == 0xA5) findTag(value, tag)?.let { return it }
            pos += length
        }
        return null
    }
}
