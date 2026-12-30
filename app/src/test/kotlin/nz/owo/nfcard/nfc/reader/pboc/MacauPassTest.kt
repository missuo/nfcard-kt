package nz.owo.nfcard.nfc.reader.pboc

import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.nfc.tech.Iso7816
import nz.owo.nfcard.spec.Spec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MacauPassTest {

    private val macau = "B0C4C3C5CDA8C7AEB0FC"
    private val tUnion = "A000000632010105"

    /** The number 12345678, valid from 2020 to 2040. */
    private val info = "0000000000000000" + "0001" + "0000" + "1234567812345678" + "20200101" + "20401231" + "0000"
    private val fare = "0001" + "000000" + "0000001E" + "06" + "000000020228" + "20261230" + "120000"

    /** Answers like a card with these purses, all of them reachable as 1001 too. */
    private fun read(purses: Map<String, String?>): List<Application> {
        var selected: String? = null
        val tag = Iso7816.StdTag({}, {}) { command ->
            val hex = command.joinToString("") { "%02X".format(it) }
            val answer = when {
                hex.startsWith("00A4") -> when (val name = hex.substring(10, 10 + 2 * command[4])) {
                    "3F00" -> "".also { selected = null }
                    "1001" -> "".also { selected = purses.keys.first() }
                    in purses -> "".also { selected = name }
                    else -> null
                }
                selected == null -> null
                hex.startsWith("00B095") -> info
                hex.startsWith("805C") -> purses[selected]
                hex.startsWith("00B201C5") -> fare
                else -> null
            }
            (answer?.plus("9000") ?: "6A82").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        }
        return Card().also { StandardPboc.readCard(tag, it) }.getApplications().toList()
    }

    @Test
    fun readsTenthsOfAPatacaWithoutTheReserve() {
        val app = read(mapOf(macau to "00000929")).single()
        assertEquals(Spec.APP.MACAUPASS, app.getProperty(Spec.PROP.ID))
        assertEquals(Spec.CUR.MOP, app.getProperty(Spec.PROP.CURRENCY))
        assertEquals(224.5f, app.getProperty(Spec.PROP.BALANCE) as Float, 0.001f)
        assertEquals("12345678", app.getProperty(Spec.PROP.SERIAL))
        assertEquals(
            listOf("2026.12.30 12:00 -3.00 [000000020228]"),
            (app.getProperty(Spec.PROP.TRANSLOG) as Array<*>).toList(),
        )
    }

    @Test
    fun readsTheTUnionPurseOfTheSameCard() {
        val apps = read(mapOf(macau to "00000929", tUnion to "000001F4"))
        assertEquals(listOf(Spec.APP.MACAUPASS, Spec.APP.TUNIONEP), apps.map { it.getProperty(Spec.PROP.ID) })
        assertEquals(5f, apps[1].getProperty(Spec.PROP.BALANCE) as Float, 0.001f)
    }

    @Test
    fun showsNoBalanceIfItCannotBeRead() {
        assertFalse(read(mapOf(macau to null)).single().hasProperty(Spec.PROP.BALANCE))
    }

    @Test
    fun stillReadsShenzhenTongInCents() {
        val app = read(mapOf("5041592E535A54" to "00000929")).single()
        assertEquals(Spec.APP.SHENZHENTONG, app.getProperty(Spec.PROP.ID))
        assertEquals(23.45f, app.getProperty(Spec.PROP.BALANCE) as Float, 0.001f)
    }
}
