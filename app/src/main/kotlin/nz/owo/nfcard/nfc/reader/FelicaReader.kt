package nz.owo.nfcard.nfc.reader

import android.nfc.tech.NfcF
import nz.owo.nfcard.nfc.Util
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.tech.FeliCa
import nz.owo.nfcard.spec.Spec
import java.io.IOException

object FelicaReader {

    private const val SYS_SZT = 0x8005
    private const val SYS_OCTOPUS = 0x8008
    private const val SRV_SZT = 0x0118
    private const val SRV_OCTOPUS = 0x0117

    @Throws(IOException::class)
    fun readCard(tech: NfcF, card: Card) {
        val tag = FeliCa.Tag(tech)
        tag.connect()
        try {
            // better old card compatibility
            card.addApplication(readApplication(tag, SYS_OCTOPUS))

            try {
                card.addApplication(readApplication(tag, SYS_SZT))
            } catch (e: IOException) {
                // for early version of OCTOPUS which will throw exception
            }
        } finally {
            try { tag.close() } catch (_: Exception) {}
        }
    }

    @Throws(IOException::class)
    private fun readApplication(tag: FeliCa.Tag, system: Int): Application? {
        val scode: FeliCa.ServiceCode
        val app = Application()

        if (system == SYS_OCTOPUS) {
            app.setProperty(Spec.PROP.ID, Spec.APP.OCTOPUS)
            app.setProperty(Spec.PROP.CURRENCY, Spec.CUR.HKD)
            scode = FeliCa.ServiceCode(SRV_OCTOPUS)
        } else if (system == SYS_SZT) {
            app.setProperty(Spec.PROP.ID, Spec.APP.SHENZHENTONG)
            app.setProperty(Spec.PROP.CURRENCY, Spec.CUR.CNY)
            scode = FeliCa.ServiceCode(SRV_SZT)
        } else {
            return null
        }

        app.setProperty(Spec.PROP.SERIAL, tag.idm.toString())
        app.setProperty(Spec.PROP.PARAM, tag.pmm.toString())

        tag.polling(system)

        val data = floatArrayOf(0f, 0f, 0f)
        var p = 0
        var i: Byte = 0
        while (p < data.size) {
            val r = tag.readWithoutEncryption(scode, i)
            if (!r.isOkey()) break
            data[p++] = (Util.toInt(r.blockData, 0, 4) - 350) / 10.0f
            i++
        }

        if (p != 0)
            app.setProperty(Spec.PROP.BALANCE, data.take(p).sum())
        else
            app.setProperty(Spec.PROP.BALANCE, Float.NaN)

        return app
    }
}
