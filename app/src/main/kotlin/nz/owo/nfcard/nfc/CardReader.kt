package nz.owo.nfcard.nfc

import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.NfcF
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.reader.FelicaReader
import nz.owo.nfcard.nfc.reader.pboc.StandardPboc
import nz.owo.nfcard.spec.Spec

object CardReader {

    suspend fun readCard(tag: Tag): Card = withContext(Dispatchers.IO) {
        val card = Card()
        try {
            card.setProperty(Spec.PROP.ID, Util.toHexString(*tag.id))

            val isodep = IsoDep.get(tag)
            if (isodep != null) StandardPboc.readCard(isodep, card)

            val nfcf = NfcF.get(tag)
            if (nfcf != null) FelicaReader.readCard(nfcf, card)

        } catch (e: Exception) {
            card.setProperty(Spec.PROP.EXCEPTION, e)
        }
        card
    }
}
