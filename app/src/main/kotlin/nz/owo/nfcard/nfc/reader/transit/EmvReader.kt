package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Currency

/**
 * Reads Visa and Mastercard cards the way a payment terminal starts, but without asking the card to
 * approve a payment. Only the last four digits of the card number leave this class.
 */
internal class EmvReader(private val link: CardLink) {

    private val values = Iso7816.BerHouse()

    /** Returns null if the application with this [aid] cannot be read. */
    fun read(aid: ByteArray): TransitCard? {
        val scheme = schemeOf(aid) ?: return null
        if (!start(aid)) return null
        if (number() == null) readCommonRecords()

        val number = number() ?: return null
        return TransitCard(
            app = name(scheme),
            currency = Spec.CUR.UNKNOWN,
            serial = "•••• ${number.takeLast(4)}",
            balance = null,
            hasBalance = false,
            validFrom = value(0x5F25)?.let(::date),
            validUntil = value(0x5F24)?.let(::date) ?: expiryFromTrack2(),
            logs = logs(),
            isPrivate = true,
            count = getData(0x9F, 0x36)?.uintBE(0, 2)?.toInt(),
        )
    }

    /** Selects the application, tells it about the terminal and reads the files it names in return. */
    private fun start(aid: ByteArray): Boolean {
        for (qualifiers in TERMINAL_QUALIFIERS) {
            values.tlvs.clear()
            val selected = link.apdu(command(0x00, 0xA4, 0x04, 0x00, aid))
            if (!selected.isOk) return false
            collect(selected.data)

            val options = value(0x9F38)?.let { fill(it, qualifiers) } ?: ByteArray(0)
            val answer = link.apdu(command(0x80, 0xA8, 0x00, 0x00, byteArrayOf(0x83.toByte(), options.size.toByte()) + options))
            if (!answer.isOk) continue
            collect(answer.data)
            // Either in a tag of its own, or after two other bytes
            val files = value(0x94) ?: value(0x80)?.takeIf { it.size > 2 }?.let { it.copyOfRange(2, it.size) }
            files?.let(::readFiles)
            return true
        }
        return true
    }

    private fun readFiles(files: ByteArray) {
        for (i in 0..files.size - 4 step 4) {
            for (record in files.u8(i + 1)..minOf(files.u8(i + 2), files.u8(i + 1) + MAX_RECORDS)) {
                readRecord(files.u8(i) shr 3, record)?.let(::collect)
            }
        }
    }

    /** For cards that do not name their files. */
    private fun readCommonRecords() {
        for (file in 1..3) for (record in 1..5) collect(readRecord(file, record) ?: break)
    }

    private fun readRecord(file: Int, record: Int): ByteArray? =
        link.apdu(byteArrayOf(0x00, 0xB2.toByte(), record.toByte(), ((file shl 3) or 4).toByte(), 0x00))
            .takeIf { it.isOk }?.data

    private fun getData(tag1: Int, tag2: Int): ByteArray? {
        val answer = link.apdu(byteArrayOf(0x80.toByte(), 0xCA.toByte(), tag1.toByte(), tag2.toByte(), 0x00))
        if (!answer.isOk) return null
        return Iso7816.BerTLV.getValue(Iso7816.BerTLV.readOrNull(answer.data, 0))?.takeIf { it.size >= 2 }
    }

    private fun collect(data: ByteArray) = Iso7816.BerTLV.extractPrimitives(values, data)

    private fun value(tag: Int): ByteArray? = Iso7816.BerTLV.getValue(values.findFirst(tag.toShort()))

    private fun track2(): String? = (value(0x57) ?: value(0x9F6B))?.hex()

    private fun number(): String? =
        (value(0x5A)?.hex()?.trimEnd('F') ?: track2()?.substringBefore('D'))
            ?.takeIf { number -> number.length in 12..19 && number.all(Char::isDigit) }

    /** The card is valid until the end of the month. */
    private fun expiryFromTrack2(): LocalDate? {
        val text = track2()?.substringAfter('D', "")?.take(4)?.takeIf { it.length == 4 } ?: return null
        return try {
            YearMonth.of(2000 + text.take(2).toInt(), text.drop(2).toInt()).atEndOfMonth()
        } catch (_: NumberFormatException) {
            null
        } catch (_: DateTimeException) {
            null
        }
    }

    private fun date(value: ByteArray): LocalDate? = try {
        val (year, month, day) = value.map { "%02X".format(it).toInt() }
        LocalDate.of(2000 + year, month, day)
    } catch (_: IndexOutOfBoundsException) {
        null
    } catch (_: NumberFormatException) {
        null
    } catch (_: DateTimeException) {
        null
    }

    /** "Visa Debit" from "VISA DEBIT", or only the scheme if the card says something else. */
    private fun name(scheme: String): String {
        val label = value(0x50)?.toString(Charsets.US_ASCII)?.trim().orEmpty()
        if (!label.contains(scheme, ignoreCase = true)) return scheme
        return label.split(Regex("\\s+")).joinToString(" ") { it.lowercase().replaceFirstChar(Char::uppercase) }
    }

    /** Few of these cards keep a list of payments. */
    private fun logs(): List<TransitLog> {
        val entry = value(0x9F4D)?.takeIf { it.size == 2 } ?: return emptyList()
        val format = getData(0x9F, 0x4F)?.let(Iso7816.BerTLV::extractOptionList) ?: return emptyList()
        return (1..minOf(entry.u8(1), MAX_LOGS)).mapNotNull { record -> readRecord(entry.u8(0), record)?.let { log(it, format) } }
    }

    private fun log(data: ByteArray, format: List<Iso7816.BerTLV>): TransitLog? {
        val fields = HashMap<String, ByteArray>()
        var start = 0
        for (field in format) {
            val end = start + field.length()
            if (end > data.size) break
            fields[field.t.getBytes().hex()] = data.copyOfRange(start, end)
            start = end
        }
        val amount = fields["9F02"]?.hex()?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val time = fields["9F21"]?.hex()?.takeIf { it.length == 6 }?.let {
            try {
                LocalTime.of(it.take(2).toInt(), it.substring(2, 4).toInt())
            } catch (_: NumberFormatException) {
                null
            } catch (_: DateTimeException) {
                null
            }
        }
        val code = fields["5F2A"]?.hex()?.toIntOrNull()
        val currency = Currency.getAvailableCurrencies().firstOrNull { it.numericCode == code && code != 0 }
        // 20 is a refund
        val isRefund = fields["9C"]?.hex() == "20"
        return TransitLog(
            time = fields["9A"]?.let(::date)?.atTime(time ?: LocalTime.MIDNIGHT),
            hasTime = time != null,
            kind = if (isRefund) LogKind.TOPUP else LogKind.PURCHASE,
            change = if (isRefund) amount else -amount,
            currency = Spec.currencyOf(currency?.currencyCode ?: "XXX", currency?.defaultFractionDigits?.coerceAtLeast(0) ?: 2),
        )
    }

    /** What the card wants to know about the terminal: an amount of zero, today, in US dollars. */
    private fun fill(wanted: ByteArray, qualifiers: ByteArray): ByteArray =
        Iso7816.BerTLV.extractOptionList(wanted).fold(ByteArray(0)) { filled, field ->
            val value = when (field.t.getBytes().hex()) {
                "9F66" -> qualifiers
                "9F1A", "5F2A" -> hexBytes("0840")
                "9A" -> LocalDate.now().let { hexBytes("%02d%02d%02d".format(it.year % 100, it.monthValue, it.dayOfMonth)) }
                "9F37" -> hexBytes("08130CE7")
                "9F35" -> hexBytes("22")
                else -> ByteArray(0)
            }
            filled + value.copyOf(field.length())
        }

    private fun command(cla: Int, ins: Int, p1: Int, p2: Int, data: ByteArray): ByteArray =
        byteArrayOf(cla.toByte(), ins.toByte(), p1.toByte(), p2.toByte(), data.size.toByte()) + data + 0x00

    companion object {
        private const val MAX_RECORDS = 15
        private const val MAX_LOGS = 20

        /** Terminal transaction qualifiers, which Visa cards ask for. The second is for cards that refuse the first. */
        private val TERMINAL_QUALIFIERS = listOf(hexBytes("F620C000"), hexBytes("32004000"))

        /** Null for other cards. */
        fun schemeOf(aid: ByteArray): String? {
            val hex = aid.hex()
            return when {
                hex.startsWith("A000000003") -> "Visa"
                hex.startsWith("A0000000043060") -> "Maestro"
                hex.startsWith("A000000004") -> "Mastercard"
                else -> null
            }
        }
    }
}
