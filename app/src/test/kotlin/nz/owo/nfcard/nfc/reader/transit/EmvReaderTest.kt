package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.reader.pboc.StandardPboc
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec
import nz.owo.nfcard.ui.icons.CardBrand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The card numbers are the public test numbers of the schemes. */
class EmvReaderTest {

    private val visa = "A0000000031010"
    private val mastercard = "A0000000041010"

    private fun tlv(tag: String, value: String) = tag + "%02X".format(value.length / 2) + value

    private fun ascii(text: String) = text.toByteArray().joinToString("") { "%02X".format(it) }

    private val sent = mutableListOf<String>()

    /** Answers by the start of the command. Anything else is "not found". */
    private fun link(vararg answers: Pair<String, String>) = CardLink { command ->
        val hex = command.hex().also(sent::add)
        hexBytes(answers.firstOrNull { hex.startsWith(it.first) }?.second?.let { if (it.length == 4) it else it + "9000" } ?: "6A82")
    }

    private fun select(aid: String) = "00A404" + "00" + "%02X".format(aid.length / 2) + aid

    private fun fci(aid: String, label: String, more: String = "") =
        tlv("6F", tlv("84", aid) + tlv("A5", tlv("50", ascii(label)) + more))

    private fun visaCard(vararg more: Pair<String, String>) = link(
        *more,
        select(visa) to fci(visa, "VISA DEBIT", tlv("9F38", "9F66049F02069F37045F2A029A03")),
        "80A8" to tlv("77", tlv("82", "2000") + tlv("57", "4111111111111111D28052010000000000000F")),
        "80CA9F36" to tlv("9F36", "0102"),
    )

    @Test
    fun readsVisaFromTheFirstAnswer() {
        val app = EmvReader(visaCard()).read(hexBytes(visa))!!.toApplication()
        assertEquals("Visa Debit", app.getProperty(Spec.PROP.ID))
        assertEquals("•••• 1111", app.getProperty(Spec.PROP.SERIAL))
        assertEquals("? - 2028.05.31", app.getProperty(Spec.PROP.DATE))
        assertEquals("258", app.getStringProperty(Spec.PROP.COUNT))
        assertTrue(app.hasProperty(Spec.PROP.PRIVATE))
        assertFalse(app.hasProperty(Spec.PROP.BALANCE))
    }

    /** The answer must have the length that the card asked for: 4 + 6 + 4 + 2 + 3 bytes. */
    @Test
    fun answersWhatTheCardAsksFor() {
        EmvReader(visaCard()).read(hexBytes(visa))
        val command = sent.first { it.startsWith("80A8") }
        assertTrue(command, command.startsWith("80A80000158313F620C00000000000000008130CE70840"))
        assertEquals(2 * (5 + 0x15 + 1), command.length)
    }

    @Test
    fun neverAsksForAPayment() {
        EmvReader(visaCard()).read(hexBytes(visa))
        assertTrue(sent.none { it.startsWith("80AE") })
    }

    @Test
    fun readsTheFilesThatMastercardNames() {
        val app = EmvReader(
            link(
                select(mastercard) to fci(mastercard, "MASTERCARD"),
                "80A80000028300" to tlv("77", tlv("82", "1980") + tlv("94", "1001010018010200")),
                "00B2010C" to "6A83",
                "00B20114" to tlv("70", tlv("57", "5555555555554444D2912201")),
                "00B2011C" to tlv("70", tlv("5F24", "291130")),
                "00B2021C" to tlv("70", tlv("5A", "5555555555554444")),
            )
        ).read(hexBytes(mastercard))!!.toApplication()
        assertEquals("Mastercard", app.getProperty(Spec.PROP.ID))
        assertEquals("•••• 4444", app.getProperty(Spec.PROP.SERIAL))
        assertEquals("? - 2029.11.30", app.getProperty(Spec.PROP.DATE))
    }

    @Test
    fun readsStoredPayments() {
        val entry = tlv("BF0C", tlv("9F4D", "0B0A"))
        val card = EmvReader(
            visaCard(
                select(visa) to fci(visa, "VISA", entry),
                "80CA9F4F" to tlv("9F4F", "9A039F21035F2A029F02069C01"),
                "00B2015C" to "261230" + "101500" + "0978" + "000000001250" + "00",
                "00B2025C" to "261231" + "235900" + "0392" + "000000000500" + "20",
            )
        ).read(hexBytes(visa))!!
        assertEquals(
            listOf("2026.12.30 10:15 Paid -12.50 [s:€]", "2026.12.31 23:59 Paid +500 [s:JP¥]"),
            card.logs.map { card.formatLog(it, "Paid") },
        )
    }

    @Test
    fun keepsBankCardsOutOfTheHistory() {
        val card = Card()
        card.addApplication(TransitCard("Transit", Spec.CUR.CNY, "1", 100).toApplication())
        card.addApplication(EmvReader(visaCard()).read(hexBytes(visa))!!.toApplication())
        assertEquals(listOf("Transit"), card.withoutPrivate().getApplications().map { it.getProperty(Spec.PROP.ID) })
    }

    @Test
    fun givesUpWithoutANumber() {
        assertNull(EmvReader(link(select(visa) to fci(visa, "VISA"))).read(hexBytes(visa)))
        assertNull(EmvReader(link()).read(hexBytes("A000000333010101")))
    }

    /** Through the whole reader, with the list of applications that the card gives first. */
    @Test
    fun findsBothSchemesOnOneCard() {
        val list = tlv("6F", tlv("A5", tlv("BF0C", tlv("61", tlv("4F", visa)) + tlv("61", tlv("4F", mastercard)))))
        val link = visaCard(
            select(ascii("2PAY.SYS.DDF01")) to list,
            select(mastercard) to fci(mastercard, "Debit Mastercard"),
        )
        val card = Card()
        StandardPboc.readCard(Iso7816.StdTag({}, {}, link::transceive), card)
        val names = card.getApplications().map { it.getProperty(Spec.PROP.ID).toString() }
        assertEquals(listOf("Visa Debit", "Debit Mastercard"), names)
        assertEquals(listOf(CardBrand.VISA, CardBrand.MASTERCARD), names.map(CardBrand::fromName))
    }
}
