package nz.owo.nfcard.nfc

import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.NfcF
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nz.owo.nfcard.NFCardApp
import nz.owo.nfcard.R
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.reader.FelicaReader
import nz.owo.nfcard.nfc.reader.pboc.StandardPboc
import nz.owo.nfcard.nfc.reader.metrodroid.MetrodroidReader
import nz.owo.nfcard.nfc.reader.metrodroid.TransitTexts
import nz.owo.nfcard.nfc.reader.transit.IsoDepTransit
import nz.owo.nfcard.spec.Spec
import java.io.IOException

object CardReader {

    private const val TAG = "CardReader"

    /** Systems of the FeliCa cards in Jakarta: Kartu Multi Trip and Jelajah. The reader for Octopus would claim them. */
    private val JAKARTA_SYSTEMS = setOf(0x90B7, 0x9373)

    suspend fun readCard(
        tag: Tag,
        onProgress: (Float) -> Unit = {},
    ): Card = withContext(Dispatchers.IO) {
        val card = Card()
        card.setProperty(Spec.PROP.ID, Util.toHexString(*tag.id))

        // Try IsoDep (ISO 7816 / PBOC / EMV)
        try {
            val isodep = IsoDep.get(tag)
            if (isodep != null) {
                try {
                    StandardPboc.readCard(isodep, card)
                } catch (e: Exception) {
                    // One card can hold several purses: keep those already read
                    Log.w(TAG, "Could not read all PBOC applications", e)
                    if (card.isUnknownCard) card.setProperty(Spec.PROP.EXCEPTION, e)
                }
                if (card.isUnknownCard) IsoDepTransit.readCard(isodep, card)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the ISO-DEP card", e)
            card.setProperty(Spec.PROP.EXCEPTION, e)
        }

        // Try NfcF (FeliCa) independently — even if IsoDep failed
        try {
            val nfcf = NfcF.get(tag)
            if (nfcf != null && Util.toInt(*nfcf.systemCode) !in JAKARTA_SYSTEMS) FelicaReader.readCard(nfcf, card)
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the FeliCa card", e)
            // Only set exception if no application was found from IsoDep either
            if (card.isUnknownCard) {
                card.setProperty(Spec.PROP.EXCEPTION, e)
            }
        }

        // Everything else, such as MIFARE cards and most cards outside of East Asia
        if (card.isUnknownCard) {
            try {
                val found = MetrodroidReader(AppTransitTexts, onProgress).read(tag)
                if (found != null) {
                    card.addApplication(found)
                }
            } catch (e: IOException) {
                card.setProperty(Spec.PROP.EXCEPTION, e)
            }
        }

        // Another reader may have failed before the right one was found
        if (!card.isUnknownCard) card.removeProperty(Spec.PROP.EXCEPTION)

        card
    }

    private object AppTransitTexts : TransitTexts {
        override val ticket get() = NFCardApp.getString(R.string.card_ticket)
        override val note get() = NFCardApp.getString(R.string.card_note)
        override val balance get() = Spec.PROP.BALANCE.toString().trim().trimEnd(':', '：')
        override val locked get() = NFCardApp.getString(R.string.card_locked)
        override val transfer get() = NFCardApp.getString(R.string.log_transfer)
        override val rejected get() = NFCardApp.getString(R.string.log_rejected)
    }
}
