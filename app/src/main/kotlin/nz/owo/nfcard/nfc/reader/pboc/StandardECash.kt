package nz.owo.nfcard.nfc.reader.pboc

import nz.owo.nfcard.nfc.Util
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.reader.transit.EmvReader
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec
import java.io.IOException
import java.util.regex.Pattern

class StandardECash : StandardPboc() {

    companion object {
        val DFN_PPSE = "2PAY.SYS.DDF01".toByteArray(Charsets.US_ASCII)
        val AID_DEBIT = byteArrayOf(0xA0.toByte(), 0x00, 0x00, 0x03, 0x33, 0x01, 0x01, 0x01)
        val AID_CREDIT = byteArrayOf(0xA0.toByte(), 0x00, 0x00, 0x03, 0x33, 0x01, 0x01, 0x02)
        val AID_QUASI_CREDIT = byteArrayOf(0xA0.toByte(), 0x00, 0x00, 0x03, 0x33, 0x01, 0x01, 0x03)

        const val MARK_LOG: Short = 0xDFFF.toShort()

        val TAG_GLOBAL = shortArrayOf(
            0x9F79.toShort(), 0x9F78.toShort(), 0x9F77.toShort(),
            0x9F13.toShort(), 0x9F36.toShort(), 0x9F51.toShort(),
            0x9F4F.toShort(), 0x9F4D.toShort(), 0x5A,
            0x5F24, 0x5F25,
            0xDF63.toShort(), 0xDF62.toShort()
        )
    }

    private val topTLVs = Iso7816.BerHouse()

    override fun getApplicationId(): Any = Spec.APP.UNKNOWN

    @Throws(IOException::class)
    override fun resetTag(tag: Iso7816.StdTag): Boolean {
        val rsp = tag.selectByName(*DFN_PPSE)
        if (!rsp.isOkey()) return false
        Iso7816.BerTLV.extractPrimitives(topTLVs, rsp)
        return true
    }

    @Throws(IOException::class)
    override fun readCard(tag: Iso7816.StdTag, card: Card): HINT {
        val aids = getApplicationIds(tag)

        for (aid in aids) {
            if (EmvReader.schemeOf(aid.getBytes()) != null) {
                card.addApplication(EmvReader(tag::transceive).read(aid.getBytes())?.toApplication())
                continue
            }

            val rsp = tag.selectByName(*aid.getBytes())
            if (!rsp.isOkey()) continue

            val subTLVs = Iso7816.BerHouse()
            Iso7816.BerTLV.extractPrimitives(subTLVs, rsp)
            collectTLVFromGlobalTags(tag, subTLVs)
            collectTLVFromRecords(tag, subTLVs)

            val app = createApplication()
            parseInfo(app, subTLVs)
            parseLogs(app, subTLVs)
            card.addApplication(app)
        }

        return if (card.isUnknownCard) HINT.RESETANDGONEXT else HINT.STOP
    }

    @Throws(IOException::class)
    private fun getApplicationIds(tag: Iso7816.StdTag): ArrayList<Iso7816.ID> {
        val ret = ArrayList<Iso7816.ID>()

        val sfi = topTLVs.findFirst(Iso7816.BerT.CLASS_SFI)
        if (sfi != null && sfi.length() == 1) {
            val sfiVal = sfi.v!!.toInt()
            var r = tag.readRecord(sfiVal, 1)
            var p = 2
            while (r.isOkey()) {
                Iso7816.BerTLV.extractPrimitives(topTLVs, r)
                r = tag.readRecord(sfiVal, p++)
            }
        }

        val aids = topTLVs.findAll(Iso7816.BerT.CLASS_AID)
        for (aid in aids) {
            ret.add(Iso7816.ID(*aid.v!!.getBytes()))
        }

        if (ret.isEmpty()) {
            ret.add(Iso7816.ID(*AID_DEBIT))
            ret.add(Iso7816.ID(*AID_CREDIT))
            ret.add(Iso7816.ID(*AID_QUASI_CREDIT))
        }

        return ret
    }

    private fun collectTLVFromGlobalTags(tag: Iso7816.StdTag, tlvs: Iso7816.BerHouse) {
        for (t in TAG_GLOBAL) {
            val r = tag.getData(t)
            if (r.isOkey()) Iso7816.BerTLV.readOrNull(r.getBytes(), 0)?.let { tlvs.add(it) }
        }
    }

    private fun collectTLVFromRecords(tag: Iso7816.StdTag, tlvs: Iso7816.BerHouse) {
        // Info files
        for (sfi in 1..10) {
            for (idx in 1..10) {
                val r = tag.readRecord(sfi, idx)
                if (!r.isOkey()) break
                Iso7816.BerTLV.extractPrimitives(tlvs, r)
            }
        }

        // Determine log file SFI
        val logEntry = tlvs.findFirst(0x9F4D.toShort())
        val s: Int
        val e: Int
        if (logEntry != null && logEntry.length() == 2) {
            val sfiVal = logEntry.v!!.getBytes()[0].toInt() and 0xFF
            s = sfiVal
            e = sfiVal
        } else {
            s = 11
            e = 31
        }

        // Log files
        for (sfi in s..e) {
            var findOne = false
            for (idx in 1..10) {
                val r = tag.readRecord(sfi, idx)
                if (!r.isOkey()) break
                findOne = true
                tlvs.add(MARK_LOG, r)
            }
            if (findOne) break
        }
    }

    private fun parseInfo(app: Application, tlvs: Iso7816.BerHouse) {
        var pan = parseString(tlvs, 0x5A)
        if (pan != null) {
            if (pan.length > 19) pan = pan.substring(0, 19)
            // Mask PAN for privacy: show first 4 and last 4 digits only
            app.setProperty(Spec.PROP.SERIAL, maskPan(pan))
        }

        val name = parseApplicationName(tlvs, pan)
        if (name != null) app.setProperty(Spec.PROP.ID, name)

        parseInteger(tlvs, 0x9F08.toShort())?.let {
            app.setProperty(Spec.PROP.VERSION, it)
        }
        parseInteger(tlvs, 0x9F36.toShort())?.let {
            app.setProperty(Spec.PROP.COUNT, it)
        }
        parseValidity(tlvs, 0x5F25, 0x5F24)?.let {
            app.setProperty(Spec.PROP.DATE, it)
        }

        app.setProperty(Spec.PROP.CURRENCY, Spec.CUR.CNY)

        parseAmount(tlvs, 0x9F77.toShort())?.let {
            app.setProperty(Spec.PROP.DLIMIT, it)
        }
        parseAmount(tlvs, 0x9F78.toShort())?.let {
            app.setProperty(Spec.PROP.TLIMIT, it)
        }

        var balance = parseAmount(tlvs, 0x9F79.toShort())
        if (balance != null) {
            if (balance < 0.01f) {
                val over = parseAmount(tlvs, 0xDF63.toShort())
                if (over != null && over > 0.01f) {
                    balance -= over
                    val limit = parseAmount(tlvs, 0xDF62.toShort())
                    if (limit != null) app.setProperty(Spec.PROP.OLIMIT, limit)
                }
            }
            app.setProperty(Spec.PROP.ECASH, balance)
        }
    }

    private fun parseApplicationName(tlvs: Iso7816.BerHouse, serial: String?): Spec.APP? {
        val f = parseString(tlvs, 0x84.toShort()) ?: return null
        val m = Pattern.compile("^([0-9A-F]{10})([0-9A-F]{6})").matcher(f)
        if (m.find()) {
            val rid = m.group(1)
            val pix = m.group(2)
            if ("A000000333" == rid) {
                return when (pix) {
                    "010101" -> Spec.APP.DEBIT
                    "010102" -> Spec.APP.CREDIT
                    "010103" -> Spec.APP.QCREDIT
                    else -> null
                }
            } else if ("A000000632" == rid) {
                return when (pix) {
                    "010105" -> Spec.APP.TUNIONEP
                    "010106" -> Spec.APP.TUNIONEC
                    else -> null
                }
            }
        }
        return null
    }

    private fun parseValidity(tlvs: Iso7816.BerHouse, from: Short, to: Short): String? {
        val f = Iso7816.BerTLV.getValue(tlvs.findFirst(from))
        val t = Iso7816.BerTLV.getValue(tlvs.findFirst(to))

        if (t == null || t.size != 3 || t[0] == 0.toByte() || t[0] == 0xFF.toByte()) return null

        return if (f == null || f.size != 3 || f[0] == 0.toByte() || f[0] == 0xFF.toByte())
            String.format("? - 20%02x.%02x.%02x", t[0], t[1], t[2])
        else
            String.format("20%02x.%02x.%02x - 20%02x.%02x.%02x", f[0], f[1], f[2], t[0], t[1], t[2])
    }

    private fun parseString(tlvs: Iso7816.BerHouse, tag: Short): String? {
        val v = Iso7816.BerTLV.getValue(tlvs.findFirst(tag))
        return if (v != null) Util.toHexString(*v) else null
    }

    private fun parseAmount(tlvs: Iso7816.BerHouse, tag: Short): Float? {
        val v = parseIntegerBCD(tlvs, tag)
        return if (v != null) v / 100.0f else null
    }

    private fun parseInteger(tlvs: Iso7816.BerHouse, tag: Short): Int? {
        val v = Iso7816.BerTLV.getValue(tlvs.findFirst(tag))
        return if (v != null) Util.toInt(*v) else null
    }

    private fun parseIntegerBCD(tlvs: Iso7816.BerHouse, tag: Short): Int? {
        val v = Iso7816.BerTLV.getValue(tlvs.findFirst(tag))
        return if (v != null) Util.BCDtoInt(*v) else null
    }

    private fun parseLogs(app: Application, tlvs: Iso7816.BerHouse) {
        val rawTemp = Iso7816.BerTLV.getValue(tlvs.findFirst(0x9F4F.toShort())) ?: return
        val temp = Iso7816.BerTLV.extractOptionList(rawTemp)
        if (temp.isEmpty()) return

        val logs = tlvs.findAll(MARK_LOG)
        val ret = ArrayList<String>(logs.size)

        for (log in logs) {
            val l = parseLog(temp, log.v!!.getBytes())
            if (l != null) ret.add(l)
        }

        if (ret.isNotEmpty())
            app.setProperty(Spec.PROP.TRANSLOG, ret.toTypedArray())
    }

    private fun parseLog(temp: ArrayList<Iso7816.BerTLV>, data: ByteArray): String? {
        try {
            var date = -1; var time = -1; var amount = 0; var type = -1
            var cursor = 0
            for (f in temp) {
                val n = f.length()
                when (f.t.toInt()) {
                    0x9A -> date = Util.BCDtoInt(data, cursor, n)
                    0x9F21 -> time = Util.BCDtoInt(data, cursor, n)
                    0x9F02 -> amount = Util.BCDtoInt(data, cursor, n)
                    0x9C -> type = Util.BCDtoInt(data, cursor, n)
                }
                cursor += n
            }

            if (amount <= 0) return null

            val sign = when (type) {
                0, 1, 8, 9, 20, 40 -> '-'
                else -> '+'
            }

            val sd = if (date <= 0) "****.**.**"
            else String.format("20%02d.%02d.%02d", (date / 10000) % 100, (date / 100) % 100, date % 100)

            val st = if (time <= 0) "**:**"
            else String.format("%02d:%02d", (time / 10000) % 100, (time / 100) % 100)

            return String.format("%s %s %c%.2f", sd, st, sign, amount / 100f)
        } catch (e: Exception) {
            return null
        }
    }

    private fun maskPan(pan: String): String {
        val digits = pan.replace("[^0-9A-F]".toRegex(), "")
        if (digits.length <= 8) return digits
        val first4 = digits.substring(0, 4)
        val last4 = digits.substring(digits.length - 4)
        val masked = "*".repeat(digits.length - 8)
        return "$first4$masked$last4"
    }
}
