package nz.owo.nfcard.nfc.reader.pboc

import android.nfc.tech.IsoDep
import nz.owo.nfcard.nfc.Util
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec
import java.io.IOException

abstract class StandardPboc {

    companion object {
        private val readers: Array<Array<() -> StandardPboc>> = arrayOf(
            arrayOf(
                { MacauPass() },
                { BeijingMunicipal() },
                { WuhanTong() },
                { CityUnion() },
                { TUnion() },
                { ShenzhenTong() },
                { LingnanPass() },
            ),
            arrayOf(
                { StandardECash() },
            )
        )

        @Throws(IOException::class)
        fun readCard(tech: IsoDep, card: Card) = readCard(Iso7816.StdTag(tech), card)

        @Throws(IOException::class)
        internal fun readCard(tag: Iso7816.StdTag, card: Card) {
            tag.connect()
            try {
                for (group in readers) {
                    var hint = HINT.RESETANDGONEXT
                    for (factory in group) {
                        val reader = factory()
                        when (hint) {
                            HINT.RESETANDGONEXT -> {
                                if (!reader.resetTag(tag)) continue
                                hint = reader.readCard(tag, card)
                            }
                            HINT.GONEXT -> {
                                hint = reader.readCard(tag, card)
                            }
                            else -> {}
                        }
                        if (hint == HINT.STOP) break
                    }
                }
            } finally {
                try { tag.close() } catch (_: Exception) {}
            }
        }

        val DFI_MF = byteArrayOf(0x3F, 0x00)
        val DFI_EP = byteArrayOf(0x10, 0x01)

        val DFN_PSE = "1PAY.SYS.DDF01".toByteArray(Charsets.US_ASCII)
        val DFN_PXX = byteArrayOf('P'.code.toByte())

        const val SFI_EXTRA = 21
        var MAX_LOG = 10
        var SFI_LOG = 24

        const val TRANS_CSU: Byte = 6
        const val TRANS_CSU_CPX: Byte = 9
    }

    protected enum class HINT { STOP, GONEXT, RESETANDGONEXT }

    protected abstract fun getApplicationId(): Any

    protected open fun getMainApplicationId(): ByteArray = DFI_EP

    protected open fun getCurrency(): Spec.CUR = Spec.CUR.CNY

    /** How many of the card's units make one of the currency. */
    protected open val unitsPerMajor: Float get() = 100f

    @Throws(IOException::class)
    protected open fun resetTag(tag: Iso7816.StdTag): Boolean =
        tag.selectByID(*DFI_MF).isOkey() || tag.selectByName(*DFN_PSE).isOkey()

    @Throws(IOException::class)
    protected open fun selectMainApplication(tag: Iso7816.StdTag): Boolean {
        val aid = getMainApplicationId()
        return (if (aid.size == 2) tag.selectByID(*aid) else tag.selectByName(*aid)).isOkey()
    }

    @Throws(IOException::class)
    protected open fun readCard(tag: Iso7816.StdTag, card: Card): HINT {
        if (!selectMainApplication(tag)) return HINT.GONEXT

        val info = tag.readBinary(SFI_EXTRA)
        val balance = tag.getBalance(0, true)
        val log = readLog24(tag, SFI_LOG)

        val app = createApplication()
        parseBalance(app, balance)
        parseInfo21(app, info, 4, true)
        parseLog24(app, log)
        configApplication(app)
        card.addApplication(app)

        return HINT.STOP
    }

    protected fun parseBalance(data: Iso7816.Response): Float {
        if (!data.isOkey() || data.size() < 4) return 0f
        var n = Util.toInt(data.getBytes(), 0, 4)
        if (n > 1000000 || n < -1000000) n -= Int.MIN_VALUE // 0x80000000
        return n / unitsPerMajor
    }

    protected open fun parseBalance(app: Application, vararg data: Iso7816.Response) {
        var amount = 0f
        for (rsp in data) amount += parseBalance(rsp)
        app.setProperty(Spec.PROP.BALANCE, amount)
    }

    protected open fun parseInfo21(app: Application, data: Iso7816.Response, dec: Int, bigEndian: Boolean) {
        if (!data.isOkey() || data.size() < 30) return

        val d = data.getBytes()
        if (dec < 1 || dec > 10) {
            app.setProperty(Spec.PROP.SERIAL, Util.toHexString(d, 10, 10))
        } else {
            val sn = if (bigEndian) Util.toIntR(d, 19, dec) else Util.toInt(d, 20 - dec, dec)
            app.setProperty(Spec.PROP.SERIAL, String.format("%d", sn.toLong() and 0xFFFFFFFFL))
        }

        if (d[9] != 0.toByte())
            app.setProperty(Spec.PROP.VERSION, d[9].toString())

        app.setProperty(
            Spec.PROP.DATE,
            String.format(
                "%02X%02X.%02X.%02X - %02X%02X.%02X.%02X",
                d[20], d[21], d[22], d[23], d[24], d[25], d[26], d[27]
            )
        )
    }

    protected fun addLog24(r: Iso7816.Response, l: ArrayList<ByteArray>): Boolean {
        if (!r.isOkey()) return false
        val raw = r.getBytes()
        val n = raw.size - 23
        if (n < 0) return false
        var s = 0
        while (s <= n) {
            val e = s + 23
            l.add(raw.copyOfRange(s, e))
            s = e
        }
        return true
    }

    @Throws(IOException::class)
    protected fun readLog24(tag: Iso7816.StdTag, sfi: Int): ArrayList<ByteArray> {
        val ret = ArrayList<ByteArray>(MAX_LOG)
        val rsp = tag.readRecord(sfi)
        if (rsp.isOkey()) {
            addLog24(rsp, ret)
        } else {
            for (i in 1..MAX_LOG) {
                if (!addLog24(tag.readRecord(sfi, i), ret)) break
            }
        }
        return ret
    }

    @SafeVarargs
    protected fun parseLog24(app: Application, vararg logs: ArrayList<ByteArray>?) {
        val ret = ArrayList<String>(MAX_LOG)
        for (log in logs) {
            if (log == null) continue
            for (v in log) {
                val money = Util.toInt(v, 5, 4)
                if (money > 0) {
                    val s = if (v[9] == TRANS_CSU || v[9] == TRANS_CSU_CPX) '-' else '+'
                    val over = Util.toInt(v, 2, 3)
                    val slog = if (over > 0) {
                        String.format(
                            "%02X%02X.%02X.%02X %02X:%02X %c%.2f [o:%.2f] [%02X%02X%02X%02X%02X%02X]",
                            v[16], v[17], v[18], v[19], v[20], v[21], s,
                            money / unitsPerMajor, over / unitsPerMajor,
                            v[10], v[11], v[12], v[13], v[14], v[15]
                        )
                    } else {
                        String.format(
                            "%02X%02X.%02X.%02X %02X:%02X %C%.2f [%02X%02X%02X%02X%02X%02X]",
                            v[16], v[17], v[18], v[19], v[20], v[21], s, money / unitsPerMajor,
                            v[10], v[11], v[12], v[13], v[14], v[15]
                        )
                    }
                    ret.add(slog)
                }
            }
        }
        if (ret.isNotEmpty())
            app.setProperty(Spec.PROP.TRANSLOG, ret.toTypedArray())
    }

    protected fun createApplication(): Application = Application()

    protected open fun configApplication(app: Application) {
        app.setProperty(Spec.PROP.ID, getApplicationId())
        app.setProperty(Spec.PROP.CURRENCY, getCurrency())
    }
}
