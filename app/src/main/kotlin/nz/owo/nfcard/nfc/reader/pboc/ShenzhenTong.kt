package nz.owo.nfcard.nfc.reader.pboc

import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec

class ShenzhenTong : StandardPboc() {
    override fun getApplicationId(): Any = Spec.APP.SHENZHENTONG

    /** Other cards have the directory 1001 too, so skip those already read. */
    override fun readCard(tag: Iso7816.StdTag, card: Card): HINT =
        if (card.isUnknownCard) super.readCard(tag, card) else HINT.RESETANDGONEXT
}
