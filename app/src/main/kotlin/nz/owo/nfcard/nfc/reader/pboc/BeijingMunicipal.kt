package nz.owo.nfcard.nfc.reader.pboc

import nz.owo.nfcard.nfc.Util
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec
import java.io.IOException

class BeijingMunicipal : StandardPboc() {

    override fun getApplicationId(): Any = Spec.APP.BEIJINGMUNICIPAL

    @Throws(IOException::class)
    override fun readCard(tag: Iso7816.StdTag, card: Card): HINT {
        val info = tag.readBinary(SFI_EXTRA_LOG)
        if (!info.isOkey()) return HINT.GONEXT

        val cnt = tag.readBinary(SFI_EXTRA_CNT)

        if (!tag.selectByID(*DFI_EP).isOkey()) return HINT.RESETANDGONEXT

        val balance = tag.getBalance(0, true)
        val log = readLog24(tag, SFI_LOG)

        val app = createApplication()
        parseBalance(app, balance)
        parseInfo4(app, info, cnt)
        parseLog24(app, log)
        configApplication(app)
        card.addApplication(app)

        return HINT.STOP
    }

    companion object {
        private const val SFI_EXTRA_LOG = 4
        private const val SFI_EXTRA_CNT = 5
    }

    private fun parseInfo4(app: Application, info: Iso7816.Response, cnt: Iso7816.Response) {
        if (!info.isOkey() || info.size() < 32) return

        val d = info.getBytes()
        app.setProperty(Spec.PROP.SERIAL, Util.toHexString(d, 0, 8))
        app.setProperty(Spec.PROP.VERSION, String.format("%02X.%02X%02X", d[8], d[9], d[10]))
        app.setProperty(
            Spec.PROP.DATE,
            String.format(
                "%02X%02X.%02X.%02X - %02X%02X.%02X.%02X",
                d[24], d[25], d[26], d[27], d[28], d[29], d[30], d[31]
            )
        )

        if (cnt.isOkey() && cnt.size() > 4) {
            val e = cnt.getBytes()
            val n = Util.toInt(e, 1, 4)
            app.setProperty(
                Spec.PROP.COUNT,
                if (e[0] == 0.toByte()) String.format("%d", n) else String.format("%d*", n)
            )
        }
    }
}
