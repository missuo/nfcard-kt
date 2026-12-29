package nz.owo.nfcard.nfc.reader.transit

import android.nfc.tech.IsoDep
import nz.owo.nfcard.nfc.bean.Card
import java.io.IOException

/** Reads the transit cards from outside China that use ISO 14443-4. */
object IsoDepTransit {
    private val readers: List<(CardLink) -> TransitCard?> =
        listOf(KoreaTransit::read, Cepas::read, DesfireTransit::read)

    @Throws(IOException::class)
    fun readCard(tech: IsoDep, card: Card) {
        var failure: IOException? = null
        for (reader in readers) {
            try {
                // Reconnecting resets the card, so each reader starts from the same state
                tech.connect()
                val found = reader { tech.transceive(it) }
                if (found != null) {
                    card.addApplication(found.toApplication())
                    return
                }
            } catch (e: IOException) {
                failure = e
            } finally {
                try { tech.close() } catch (_: IOException) {}
            }
        }
        failure?.let { throw it }
    }
}
