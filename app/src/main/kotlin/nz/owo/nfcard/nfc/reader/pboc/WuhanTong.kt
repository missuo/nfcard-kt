package nz.owo.nfcard.nfc.reader.pboc

import nz.owo.nfcard.nfc.Util
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec
import java.io.IOException

class WuhanTong : StandardPboc() {

    override fun getApplicationId(): Any = Spec.APP.WUHANTONG

    override fun getMainApplicationId(): ByteArray = byteArrayOf(
        0x41, 0x50, 0x31, 0x2E, 0x57, 0x48, 0x43, 0x54, 0x43
    ) // "AP1.WHCTC"

    @Throws(IOException::class)
    override fun readCard(tag: Iso7816.StdTag, card: Card): HINT {
        val serl = tag.readBinary(SFI_SERL)
        if (!serl.isOkey()) return HINT.GONEXT

        val info = tag.readBinary(SFI_INFO)
        if (!info.isOkey()) return HINT.GONEXT

        var balance = tag.getBalance(0, true)

        if (!tag.selectByName(*getMainApplicationId()).isOkey())
            return HINT.RESETANDGONEXT

        if (!balance.isOkey()) balance = tag.getBalance(0, true)

        val log = readLog24(tag, SFI_LOG)

        val app = createApplication()
        parseBalance(app, balance)
        parseInfo5(app, serl, info)
        parseLog24(app, log)
        configApplication(app)
        card.addApplication(app)

        return HINT.STOP
    }

    companion object {
        private const val SFI_INFO = 5
        private const val SFI_SERL = 10
    }

    private fun parseInfo5(app: Application, sn: Iso7816.Response, info: Iso7816.Response) {
        if (sn.size() < 27 || info.size() < 27) return

        val d = info.getBytes()
        app.setProperty(Spec.PROP.SERIAL, Util.toHexString(sn.getBytes(), 0, 5))
        app.setProperty(Spec.PROP.VERSION, String.format("%02d", d[24]))
        app.setProperty(
            Spec.PROP.DATE,
            String.format(
                "%02X%02X.%02X.%02X - %02X%02X.%02X.%02X",
                d[20], d[21], d[22], d[23], d[16], d[17], d[18], d[19]
            )
        )
    }
}
