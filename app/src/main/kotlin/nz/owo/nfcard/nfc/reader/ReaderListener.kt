package nz.owo.nfcard.nfc.reader

import nz.owo.nfcard.spec.Spec

interface ReaderListener {
    fun onReadEvent(event: Spec.EVENT, vararg objs: Any)
}
