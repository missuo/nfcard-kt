package nz.owo.nfcard.nfc.reader

import android.nfc.tech.NfcF
import nz.owo.nfcard.nfc.Util
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.reader.transit.FelicaLink
import nz.owo.nfcard.nfc.reader.transit.JapanEMoney
import nz.owo.nfcard.nfc.reader.transit.JapanIC
import nz.owo.nfcard.nfc.reader.transit.JapanStations
import nz.owo.nfcard.nfc.tech.FeliCa
import nz.owo.nfcard.spec.Spec
import java.io.IOException

object FelicaReader {

    internal const val SYS_SZT = 0x8005
    internal const val SYS_OCTOPUS = 0x8008
    private const val SRV_SZT = 0x0118
    private const val SRV_OCTOPUS = 0x0117

    // Cards store the balance plus this offset, in units of 0.1.
    // Octopus raised it from 350 to 500 in October 2017.
    private const val OFFSET_SZT = 350
    private const val OFFSET_OCTOPUS = 500

    /** A card accepts at most this many services in one request. */
    private const val MAX_SERVICES = 32

    @Throws(IOException::class)
    fun readCard(tech: NfcF, card: Card) {
        val tag = FeliCa.Tag(tech)
        tag.connect()
        try {
            if (tag.getSystemCode() !in setOf(SYS_OCTOPUS, SYS_SZT)) {
                readJapaneseCards(tag, card)
                if (!card.isUnknownCard) return
                // A command the card did not answer may have ended the connection
                tag.close()
                tag.connect()
            }

            // better old card compatibility
            card.addApplication(readApplication(tag, SYS_OCTOPUS))

            try {
                card.addApplication(readApplication(tag, SYS_SZT))
            } catch (e: IOException) {
                // for early version of OCTOPUS which will throw exception
            }
        } finally {
            try { tag.close() } catch (_: Exception) {}
        }
    }

    private fun readJapaneseCards(tag: FeliCa.Tag, card: Card) {
        // Empty if the card does not support the command, as with some cards in phones
        val systems = try {
            tag.getSystemCodeList().map { it.toInt() }
        } catch (_: IOException) {
            emptyList()
        }

        for (system in listOf(JapanIC.SYSTEM, JapanEMoney.SYSTEM)) {
            if (systems.isNotEmpty() && system !in systems) continue
            try {
                if (tag.polling(system).size() == 0) continue
                val link = TagLink(tag)
                val found = if (system == JapanIC.SYSTEM) listOfNotNull(JapanIC.read(link, JapanStations::name)) else JapanEMoney.read(link)
                found.forEach { card.addApplication(it.toApplication()) }
            } catch (_: IOException) {
                // The card did not answer for this system; keep what was already read
            }
        }
    }

    private class TagLink(private val tag: FeliCa.Tag) : FelicaLink {
        override val idm: String get() = tag.idm.toString()

        override fun readBlock(service: Int, block: Int): ByteArray? =
            tag.readWithoutEncryption(FeliCa.ServiceCode(service), block.toByte())
                .takeIf { it.isOkey() && it.blockData.size >= 16 }?.blockData?.copyOf(16)

        override fun existingServices(services: List<Int>): Set<Int> =
            services.chunked(MAX_SERVICES).flatMapTo(HashSet()) { tag.requestServices(it) }
    }

    internal fun parseBalance(system: Int, block: ByteArray): Float {
        val offset = if (system == SYS_OCTOPUS) OFFSET_OCTOPUS else OFFSET_SZT
        return (Util.toInt(block, 0, 4) - offset) / 10.0f
    }

    @Throws(IOException::class)
    private fun readApplication(tag: FeliCa.Tag, system: Int): Application? {
        val scode: FeliCa.ServiceCode
        val app = Application()

        if (system == SYS_OCTOPUS) {
            app.setProperty(Spec.PROP.ID, Spec.APP.OCTOPUS)
            app.setProperty(Spec.PROP.CURRENCY, Spec.CUR.HKD)
            scode = FeliCa.ServiceCode(SRV_OCTOPUS)
        } else if (system == SYS_SZT) {
            app.setProperty(Spec.PROP.ID, Spec.APP.SHENZHENTONG)
            app.setProperty(Spec.PROP.CURRENCY, Spec.CUR.CNY)
            scode = FeliCa.ServiceCode(SRV_SZT)
        } else {
            return null
        }

        app.setProperty(Spec.PROP.SERIAL, tag.idm.toString())
        app.setProperty(Spec.PROP.PARAM, tag.pmm.toString())

        tag.polling(system)

        val data = floatArrayOf(0f, 0f, 0f)
        var p = 0
        var i: Byte = 0
        while (p < data.size) {
            val r = tag.readWithoutEncryption(scode, i)
            if (!r.isOkey()) break
            data[p++] = parseBalance(system, r.blockData)
            i++
        }

        if (p != 0)
            app.setProperty(Spec.PROP.BALANCE, data.take(p).sum())
        else
            app.setProperty(Spec.PROP.BALANCE, Float.NaN)

        return app
    }
}
