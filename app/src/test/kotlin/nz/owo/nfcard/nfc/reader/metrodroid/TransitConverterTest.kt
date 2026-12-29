package nz.owo.nfcard.nfc.reader.metrodroid

import au.id.micolous.metrodroid.card.desfire.DesfireApplication
import au.id.micolous.metrodroid.card.desfire.DesfireCard
import au.id.micolous.metrodroid.card.desfire.files.RawDesfireFile
import au.id.micolous.metrodroid.multi.Localizer
import au.id.micolous.metrodroid.serializers.JsonKotlinFormat
import au.id.micolous.metrodroid.transit.CardInfoRegistry
import au.id.micolous.metrodroid.transit.tfi_leap.LockedLeapTransitData
import au.id.micolous.metrodroid.util.ImmutableByteArray
import nz.owo.nfcard.nfc.reader.transit.LogKind
import nz.owo.nfcard.nfc.reader.transit.TransitCard
import nz.owo.nfcard.spec.Spec
import nz.owo.nfcard.ui.TransactionLine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDateTime
import java.util.Locale

/** Card data comes from the test suite of Metrodroid (GPL-3.0). */
class TransitConverterTest {

    private object Texts : TransitTexts {
        override val ticket = "Ticket"
        override val note = "Note"
        override val balance = "Balance"
        override val lockedClassic = "Needs a key"
        override val locked = "Locked"
        override val transfer = "Transfer"
        override val rejected = "Rejected"
    }

    private val converter = TransitConverter(Texts)
    private val systemLocale = Locale.getDefault()

    @Before
    fun useEnglish() = use(Locale.US)

    @After
    fun restoreLocale() = use(systemLocale)

    private fun use(locale: Locale) {
        Locale.setDefault(locale)
        Localizer.loadDefaultLocale()
    }

    private fun sample(path: String): TransitCard {
        val card = JsonKotlinFormat.readCard(File(SAMPLES, path).readText())
        return converter.convert(card.parseTransitData()!!)
    }

    private fun desfire(vararg applications: Pair<Int, Map<Int, String>>): TransitCard {
        val card = DesfireCard(
            ImmutableByteArray.empty(),
            applications.associate { (id, files) ->
                id to DesfireApplication(files.mapValues { (_, data) ->
                    val isRecords = data.length == 3 * 96
                    RawDesfireFile(if (isRecords) RECORDS else STANDARD, ImmutableByteArray.fromHex(data))
                }, emptyList())
            },
        )
        return converter.convert(card.parseTransitData()!!)
    }

    private fun TransitCard.lines() = logs.map { TransactionLine.parse(formatLog(it, "Kind"))!! }

    @Test
    fun opal() {
        val card = sample("opal/opal-transit-litter.json")
        assertEquals("Opal (Sydney, Australia)", card.app)
        assertEquals("3085 2200 7856 2242", card.serial)
        assertEquals(-182L, card.balance)
        assertEquals("A$", card.currency.toString())
        assertFalse(card.isPrivate)
        assertTrue(card.details.isNotEmpty())
    }

    @Test
    fun clipper() {
        val trip = "000000040000027600000000DE580000DE58100000080027000000000000006F"
        val card = desfire(
            0x9011F2 to mapOf(
                2 to "00".repeat(18) + "7777",
                8 to "0022229533",
                4 to "000002CFDE4400007812345600001388" + "00".repeat(16),
                14 to trip,
            ),
        )
        assertEquals("572691763", card.serial)
        assertEquals(30583L, card.balance)
        assertEquals(listOf<Long?>(-630, 5000), card.logs.map { it.change })
        assertEquals(listOf(LogKind.TRIP, LogKind.TOPUP), card.logs.map { it.kind })
        assertEquals(LocalDateTime.of(2018, 3, 17, 13, 58), card.logs[0].time)

        val (ride, topUp) = card.lines()
        assertEquals("Powell Street", ride.route?.from?.original)
        assertEquals("Dublin/Pleasanton", ride.route?.to?.original)
        assertEquals("METRO", ride.mode)
        assertEquals("Bay Area Rapid Transit", ride.company)
        assertNull(ride.currency)
        assertEquals("78123456", topUp.terminal)
        assertEquals("+50.00", topUp.amount)
    }

    @Test
    fun orca() {
        val records = listOf(
            "00000025A4AADC6800076260000000042C", "000000F5A4AACC68000763600000000242",
            "00000075A4AABC6FB00338D00000000166",
        ).joinToString("") { it.padEnd(96, '0') }
        val card = desfire(
            0x3010F2 to mapOf(2 to records, 4 to "00".repeat(41) + "5B88" + "00".repeat(21)),
            0xFFFFFF to mapOf(15 to "0000000000B792A100"),
        )
        assertEquals("12030625", card.serial)
        assertEquals(23432L, card.balance)
        assertEquals(listOf<Long?>(-534, -289, -179), card.logs.map { it.change })
        assertEquals("30246", card.lines()[0].vehicle)
        assertEquals("Stadium", card.lines()[2].note)
    }

    @Test
    fun severalPassesAndNoBalance() {
        val card = sample("iso7816/mobib_blank.json")
        assertFalse(card.hasBalance)
        assertNotNull(card.app)
    }

    @Test
    fun tagsWithTextAreKeptOutOfTheHistory() {
        val name = File(SAMPLES, "ndef").list()!!.first { it.endsWith(".json") && "raw" !in it && "manuf" !in it }
        val card = sample("ndef/$name")
        assertTrue(card.isPrivate)
        assertEquals("NDEF", card.app)
    }

    @Test
    fun lockedCards() {
        val card = converter.convert(LockedLeapTransitData())
        assertEquals(listOf(Spec.Detail("Note", "Locked")), card.details)
        assertTrue(card.isPrivate)
        assertEquals(listOf(Spec.Detail("Note", "Needs a key")), converter.lockedClassic().details)
    }

    @Test
    fun everySampleCanBeShown() {
        val files = SAMPLES.walk().filter { it.extension == "json" && it.parentFile.name !in NOT_CARDS }
            .filterNot { "manuf" in it.name || "raw" in it.name }
        var shown = 0
        for (locale in listOf(Locale.US, Locale.SIMPLIFIED_CHINESE, Locale.TRADITIONAL_CHINESE)) {
            use(locale)
            for (file in files) {
                val data = JsonKotlinFormat.readCard(file.readText()).parseTransitData() ?: continue
                val card = converter.convert(data)
                val message = "$locale ${file.name}"
                assertTrue(message, card.app.toString().isNotBlank())
                card.logs.zip(card.lines()).forEach { (log, line) ->
                    assertEquals(message, log.detail.isEmpty(), line.note == null && line.route == null)
                    assertEquals(message, log.company, line.company)
                    assertEquals(message, log.line, line.lineName)
                }
                assertTrue(message, card.details.none { it.label.isBlank() || it.value.isBlank() })
                shown++
            }
        }
        assertTrue("$shown", shown > 30)
    }

    @Test
    fun namesFindTheirCard() {
        for (card in CardInfoRegistry.allCards) {
            assertEquals(card.name, TransitConverter.find(TransitConverter.title(card.name))?.name)
        }
    }

    @Test
    fun currencies() {
        assertEquals(Spec.CUR.SGD, Spec.currencyOf("SGD", 2))
        assertEquals("€", Spec.currencyOf("EUR", 2).toString())
        assertEquals(12.5, Spec.currencyOf("HKD", 1).toMajor(125), 0.0)
        assertEquals("", Spec.currencyOf("XXX", 0).toString())
    }

    private companion object {
        // File settings
        val STANDARD = ImmutableByteArray.fromHex("00000000000000")
        val RECORDS = ImmutableByteArray.fromHex("040032e4300000050000030000")

        val SAMPLES = File("../metrodroid/src/jvmTest/resources")
        // Expected results, keys, and the formats of older versions
        val NOT_CARDS = setOf("parsed", "9e4937b0", "fcd4cf1f", "7eb2258a", "keyTests", "farebot", "mfc", "felica", "cmac")
    }
}
