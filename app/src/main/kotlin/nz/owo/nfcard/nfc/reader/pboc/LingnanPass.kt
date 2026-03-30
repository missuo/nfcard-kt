package nz.owo.nfcard.nfc.reader.pboc

import nz.owo.nfcard.nfc.Util
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec
import java.io.IOException

class LingnanPass : StandardPboc() {

    companion object {
        // "PAY.APPY"
        private val DFN_APPY = byteArrayOf(
            'P'.code.toByte(), 'A'.code.toByte(), 'Y'.code.toByte(), '.'.code.toByte(),
            'A'.code.toByte(), 'P'.code.toByte(), 'P'.code.toByte(), 'Y'.code.toByte()
        )

        // "PAY.TICL"
        private val DFN_TICL = byteArrayOf(
            'P'.code.toByte(), 'A'.code.toByte(), 'Y'.code.toByte(), '.'.code.toByte(),
            'T'.code.toByte(), 'I'.code.toByte(), 'C'.code.toByte(), 'L'.code.toByte()
        )
    }

    override fun getApplicationId(): Any = Spec.APP.LINGNANPASS

    @Throws(IOException::class)
    override fun resetTag(tag: Iso7816.StdTag): Boolean {
        return tag.selectByName(*DFN_APPY).isOkey()
    }

    @Throws(IOException::class)
    override fun readCard(tag: Iso7816.StdTag, card: Card): HINT {
        /*--------------------------------------------------------------*/
        // read card info file, binary (21) under PAY.APPY
        /*--------------------------------------------------------------*/
        val info = tag.readBinary(SFI_EXTRA)
        if (!info.isOkey() || info.size() < 30)
            return HINT.GONEXT

        /*--------------------------------------------------------------*/
        // select e-purse sub-application PAY.TICL
        /*--------------------------------------------------------------*/
        if (!tag.selectByName(*DFN_TICL).isOkey())
            return HINT.GONEXT

        /*--------------------------------------------------------------*/
        // read balance
        /*--------------------------------------------------------------*/
        val balance = tag.getBalance(0, true)

        /*--------------------------------------------------------------*/
        // read log file, record (24)
        /*--------------------------------------------------------------*/
        val log = readLog24(tag, SFI_LOG)

        /*--------------------------------------------------------------*/
        // build result
        /*--------------------------------------------------------------*/
        val app = createApplication()

        parseBalance(app, balance)
        parseInfoLingnan(app, info)
        parseLog24(app, log)
        configApplication(app)

        card.addApplication(app)

        return HINT.STOP
    }

    private fun parseInfoLingnan(app: Application, data: Iso7816.Response) {
        if (!data.isOkey() || data.size() < 30) return

        val d = data.getBytes()

        // Card number: bytes 11-15 (5 bytes, BCD)
        app.setProperty(Spec.PROP.SERIAL, Util.toHexString(d, 11, 5))

        // Validity: bytes 23-26 (start) and 27-30 (end)
        if (d.size >= 31) {
            app.setProperty(
                Spec.PROP.DATE,
                String.format(
                    "%02X%02X.%02X.%02X - %02X%02X.%02X.%02X",
                    d[23], d[24], d[25], d[26], d[27], d[28], d[29], d[30]
                )
            )
        }
    }
}
