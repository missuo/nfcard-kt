package nz.owo.nfcard.nfc.reader.pboc

import nz.owo.nfcard.nfc.Util
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec

/**
 * Macau Pass. The card format comes from TU-Reader (MIT), https://github.com/HaoTian22/TU-Reader
 */
class MacauPass : StandardPboc() {

    override fun getApplicationId(): Any = Spec.APP.MACAUPASS

    override fun getMainApplicationId(): ByteArray = AID

    override fun getCurrency(): Spec.CUR = Spec.CUR.MOP

    /** Amounts are stored in tenths of a pataca. */
    override val unitsPerMajor: Float get() = 10f

    override fun resetTag(tag: Iso7816.StdTag): Boolean {
        if (!tag.selectByID(*DFI_MF).isOkey()) tag.selectByName(*DFN_PSE)
        return true
    }

    /** Never stops: some cards hold a T-Union purse as well. */
    override fun readCard(tag: Iso7816.StdTag, card: Card): HINT {
        super.readCard(tag, card)
        return HINT.RESETANDGONEXT
    }

    override fun parseBalance(app: Application, vararg data: Iso7816.Response) {
        val balance = data.first()
        if (!balance.isOkey() || balance.size() < 4) return
        app.setProperty(Spec.PROP.BALANCE, parseBalance(balance) - RESERVE)
    }

    override fun parseInfo21(app: Application, data: Iso7816.Response, dec: Int, bigEndian: Boolean) {
        super.parseInfo21(app, data, dec, bigEndian)
        if (data.isOkey() && data.size() >= 30)
            app.setProperty(Spec.PROP.SERIAL, Util.toHexString(data.getBytes(), 16, 4))
    }

    private companion object {
        /** "澳门通钱包" in GBK. */
        val AID = byteArrayOf(
            0xB0.toByte(), 0xC4.toByte(), 0xC3.toByte(), 0xC5.toByte(), 0xCD.toByte(),
            0xA8.toByte(), 0xC7.toByte(), 0xAE.toByte(), 0xB0.toByte(), 0xFC.toByte(),
        )

        /** Part of the stored balance that cannot be spent, in patacas. */
        const val RESERVE = 10f
    }
}
