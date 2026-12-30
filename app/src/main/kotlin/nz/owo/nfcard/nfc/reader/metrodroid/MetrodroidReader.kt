package nz.owo.nfcard.nfc.reader.metrodroid

import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.IsoDep
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.NfcA
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import android.util.Log
import au.id.micolous.metrodroid.card.Card
import au.id.micolous.metrodroid.card.CardLostException
import au.id.micolous.metrodroid.card.CardTransceiveException
import au.id.micolous.metrodroid.card.TagReaderFeedbackInterface
import au.id.micolous.metrodroid.card.classic.ClassicCard
import au.id.micolous.metrodroid.card.classic.ClassicReader
import au.id.micolous.metrodroid.card.classic.UnauthorizedClassicSector
import au.id.micolous.metrodroid.card.desfire.DesfireCardReader
import au.id.micolous.metrodroid.card.felica.FelicaReader
import au.id.micolous.metrodroid.card.iso7816.ISO7816Card
import au.id.micolous.metrodroid.card.nfcv.NFCVCardReader
import au.id.micolous.metrodroid.card.ultralight.UltralightCardReader
import au.id.micolous.metrodroid.key.CardKeys
import au.id.micolous.metrodroid.key.CardKeysRetriever
import au.id.micolous.metrodroid.key.ClassicStaticKeys
import au.id.micolous.metrodroid.multi.Localizer
import au.id.micolous.metrodroid.time.TimestampFull
import au.id.micolous.metrodroid.transit.CardInfo
import au.id.micolous.metrodroid.util.ImmutableByteArray
import au.id.micolous.metrodroid.util.toImmutable
import nz.owo.nfcard.nfc.bean.Application
import java.io.IOException

/** Reads the cards that Metrodroid supports, using only built-in default keys for MIFARE Classic and Plus. */
class MetrodroidReader(
    private val texts: TransitTexts,
    private val onProgress: (Float) -> Unit = {},
) {
    private val feedback = object : TagReaderFeedbackInterface {
        override fun updateStatusText(msg: String) = Unit
        override fun updateProgressBar(progress: Int, max: Int) {
            if (max > 1) onProgress((progress.toFloat() / max).coerceIn(0f, 1f))
        }
        override fun showCardType(cardInfo: CardInfo?) = Unit
    }

    /** Returns null if the card is not known. Throws [IOException] if the card was moved away. */
    @Throws(IOException::class)
    fun read(tag: Tag): Application? {
        // The language may have changed since the last card
        Localizer.loadDefaultLocale()
        try {
            for (read in readers(tag)) {
                val card = read() ?: continue
                if (card.isPartialRead) throw TagLostException("The card was not read to the end")
                parse(card)?.let { return it }
            }
            return null
        } catch (e: CardLostException) {
            throw TagLostException(e.message)
        } catch (e: CardTransceiveException) {
            throw IOException(e)
        }
    }

    /** One reader for each technology of the card. Some cards are both ISO 7816 and MIFARE Classic. */
    private fun readers(tag: Tag): List<() -> Card?> = buildList {
        val nfcA = NfcA.get(tag)
        IsoDep.get(tag)?.let { tech -> add { readIsoDep(tag, tech, nfcA) } }
        NfcF.get(tag)?.let { tech ->
            add { AndroidFelicaTransceiver(tag, tech).use { card(tag, felica = FelicaReader.dumpTag(it, feedback)) } }
        }
        MifareClassic.get(tag)?.let { tech -> add { readClassic(tag, tech) } }
        val ultralight = MifareUltralight.get(tag)
        if (ultralight != null) {
            add {
                AndroidUltralightTransceiver(tag, ultralight).use {
                    UltralightCardReader.dumpTag(it, feedback)?.let { dump -> card(tag, ultralight = dump) }
                }
            }
        } else if (nfcA != null && nfcA.sak.toInt() == 0 && nfcA.atqa.contentEquals(ULTRALIGHT_ATQA)) {
            add {
                NfcATransceiver(tag, nfcA).use {
                    UltralightCardReader.dumpTagA(it, feedback)?.let { dump -> card(tag, ultralight = dump) }
                }
            }
        }
        NfcV.get(tag)?.let { tech ->
            add { NfcVTransceiver(tag, tech).use { card(tag, vicinity = NFCVCardReader.dumpTag(it, feedback)) } }
        }
    }

    private fun readIsoDep(tag: Tag, tech: IsoDep, nfcA: NfcA?): Card? = IsoTransceiver(tag, tech).use {
        DesfireCardReader.dumpTag(it, feedback)?.let { dump -> return card(tag, desfire = dump) }
        val iso7816 = ISO7816Card.dumpTag(it, feedback)
        if (iso7816.applications.isEmpty() && !iso7816.isPartialRead && nfcA != null) {
            val atqa = nfcA.atqa.toImmutable().byteArrayToIntReversed()
            ClassicReader.readPlusCard(DefaultKeysOnly, it, feedback, atqa, nfcA.sak)
                ?.let { dump -> return card(tag, classic = dump) }
        }
        card(tag, iso7816 = iso7816)
    }

    private fun readClassic(tag: Tag, tech: MifareClassic): Card = tech.use {
        it.connect()
        card(tag, classic = ClassicReader.readCard(DefaultKeysOnly, AndroidClassicTech(it, tag.id.toImmutable()), feedback))
    }

    private fun card(
        tag: Tag,
        classic: ClassicCard? = null,
        desfire: au.id.micolous.metrodroid.card.desfire.DesfireCard? = null,
        ultralight: au.id.micolous.metrodroid.card.ultralight.UltralightCard? = null,
        felica: au.id.micolous.metrodroid.card.felica.FelicaCard? = null,
        iso7816: ISO7816Card? = null,
        vicinity: au.id.micolous.metrodroid.card.nfcv.NFCVCard? = null,
    ) = Card(
        tagId = tag.id.toImmutable(),
        scannedAt = TimestampFull.now(),
        mifareClassic = classic,
        mifareDesfire = desfire,
        mifareUltralight = ultralight,
        felica = felica,
        iso7816 = iso7816,
        vicinity = vicinity,
    )

    private fun parse(card: Card): Application? {
        val data = try {
            card.parseTransitData()
        } catch (e: Exception) {
            Log.w("MetrodroidReader", "Could not parse a ${card.cardType} card", e)
            null
        }
        if (data != null) return TransitConverter(texts).convert(data).toApplication()
        val classic = card.mifareClassic ?: return null
        return if (classic.sectors.any { it is UnauthorizedClassicSector }) {
            TransitConverter(texts).lockedClassic().toApplication()
        } else {
            null
        }
    }

    private object DefaultKeysOnly : CardKeysRetriever {
        override fun forTagID(tagID: ImmutableByteArray): CardKeys? = null
        override fun forClassicStatic(): ClassicStaticKeys? = null
        override fun forID(id: Int): CardKeys? = null
    }

    private companion object {
        val ULTRALIGHT_ATQA = byteArrayOf(0x44, 0x00)
    }
}
