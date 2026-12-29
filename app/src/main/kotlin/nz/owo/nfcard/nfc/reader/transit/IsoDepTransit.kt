package nz.owo.nfcard.nfc.reader.transit

import android.nfc.tech.IsoDep
import nz.owo.nfcard.nfc.bean.Card
import java.io.IOException

/** Reads the Korean transit cards. */
object IsoDepTransit {
    @Throws(IOException::class)
    fun readCard(tech: IsoDep, card: Card) {
        try {
            // Reconnecting resets the card
            tech.connect()
            KoreaTransit.read { tech.transceive(it) }?.let { card.addApplication(it.toApplication()) }
        } finally {
            try { tech.close() } catch (_: IOException) {}
        }
    }
}
