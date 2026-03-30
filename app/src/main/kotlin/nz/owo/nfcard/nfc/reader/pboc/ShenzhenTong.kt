package nz.owo.nfcard.nfc.reader.pboc

import nz.owo.nfcard.spec.Spec

class ShenzhenTong : StandardPboc() {
    override fun getApplicationId(): Any = Spec.APP.SHENZHENTONG
}
