package nz.owo.nfcard.nfc.reader.pboc

import nz.owo.nfcard.nfc.Util
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec
import java.io.IOException

class TUnion : StandardPboc() {

    override fun getApplicationId(): Any = Spec.APP.TUNIONEP

    override fun getMainApplicationId(): ByteArray = byteArrayOf(
        0xA0.toByte(), 0x00, 0x00, 0x06, 0x32, 0x01, 0x01, 0x05
    )

    @Throws(IOException::class)
    override fun resetTag(tag: Iso7816.StdTag): Boolean {
        if (!tag.selectByID(*DFI_MF).isOkey())
            tag.selectByName(*DFN_PSE)
        return true
    }

    @Throws(IOException::class)
    override fun readCard(tag: Iso7816.StdTag, card: Card): HINT {
        if (!selectMainApplication(tag)) return HINT.GONEXT

        val info = tag.readBinary(SFI_EXTRA)
        val balance = tag.getBalance(0x03, true)
        val over = tag.getBalance(0x02, true)
        val overLimit = tag.getBalance(0x01, true)
        val log = readLog24(tag, SFI_LOG)

        val app = createApplication()
        parseBalance(app, balance, over, overLimit)
        parseInfo21(app, info, 4, true)
        parseLog24(app, log)
        configApplication(app)
        card.addApplication(app)

        return HINT.STOP
    }

    override fun parseInfo21(app: Application, data: Iso7816.Response, dec: Int, bigEndian: Boolean) {
        if (!data.isOkey() || data.size() < 30) return

        val d = data.getBytes()
        val pan = Util.toHexString(d, 10, 10)
        app.setProperty(Spec.PROP.SERIAL, pan.substring(1))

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

    override fun parseBalance(app: Application, vararg data: Iso7816.Response) {
        var balance = parseBalance(data[0])
        if (balance < 0.01f) {
            val over = parseBalance(data[1])
            if (over > 0.01f) {
                balance -= over
                app.setProperty(Spec.PROP.OLIMIT, parseBalance(data[2]))
            }
        }
        app.setProperty(Spec.PROP.BALANCE, balance)
    }
}
