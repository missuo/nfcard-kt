/*
 * Korean KS X 6924 cards. Commands and record layouts are ported from
 * CoreExtendedNFC, Copyright (c) 2026 @Lakr233, MIT License (licenses/CoreExtendedNFC-MIT.txt).
 */
package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.spec.Spec
import java.io.IOException
import java.time.LocalDate

/** T-money, Cashbee and other KS X 6924 cards. */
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
            // Metrodroid's reader knows the trips of these
            if (app == Spec.APP.TMONEY && isSnapper(records)) return null
            val purse = findTag(fci.data, 0xB0)?.takeIf { it.size >= 25 }
            return TransitCard(
                app = app,
                currency = Spec.CUR.KRW,
                serial = purse?.hex(4, 8) ?: "",
                balance = balance.data.uintBE(0, 4),
                validFrom = purse?.let { bcdDate(it, 17) },
                validUntil = purse?.let { bcdDate(it, 21) },
                logs = records.mapNotNull(::parse),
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

    /** Snapper, from Wellington, shares the AID of T-money, but fills the bytes where T-money keeps the date with 0xFF in every record. */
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
