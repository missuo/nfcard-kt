package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.spec.Spec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Card data comes from the test suites of FareBot, Metrodroid (both GPL-3.0) and
 * CoreExtendedNFC (MIT). Expected values are the ones those projects check.
 */
class TransitReadersTest {

    // Japan

    private class FakeFelica(private val services: Map<Int, List<ByteArray>>) : FelicaLink {
        override val idm = "0101010101010101"
        override fun readBlock(service: Int, block: Int) = services[service]?.getOrNull(block)
        override fun existingServices(services: List<Int>) = services.filterTo(HashSet()) { it in this.services }
    }

    private val stations = JapanStations.load(File("src/main/assets/japan_stations.tsv").inputStream())

    private fun japanIC(balance: String, history: List<String>, extra: Map<Int, List<ByteArray>> = emptyMap()) =
        JapanIC.read(
            FakeFelica(mapOf(0x008B to listOf(hexBytes(balance)), 0x090F to history.map(::hexBytes)) + extra),
        ) { stations[it]?.first }!!

    @Test
    fun suica() {
        val card = japanIC("00000000000000002000000A000001E3", SUICA)
        assertEquals(10L, card.balance)
        assertEquals(Spec.CUR.JPY, card.currency)
        assertEquals(
            listOf<Long?>(-160, -160, -160, -190, -190, -160, -210, -170, -210, -100, -120, -160, 2000, -110,
                -150, -150, -150, -160, -150, null),
            card.logs.map { it.change },
        )
        val vending = card.logs[10]
        assertEquals(LogKind.PURCHASE, vending.kind)
        assertEquals(LocalDateTime.of(2011, 3, 4, 15, 28), vending.time) // 06:28 UTC
        assertEquals(Spec.APP.JAPANIC, card.app)
        assertTrue(card.logs.none { Regex("[0-9A-F]{4}") in it.detail })
    }

    @Test
    fun pasmoSkipsUnusedSlots() {
        val card = japanIC("00000000000000002000000000000011", PASMO + UNUSED + "00".repeat(16))
        assertEquals(0L, card.balance)
        assertEquals(
            listOf<Long?>(-420, -550, -480, 1000, -370, -210, -210, 1000, -100, -160, null),
            card.logs.map { it.change },
        )
    }

    @Test
    fun icoca() {
        val card = japanIC("0000000000000000320000AF0000002A", ICOCA)
        assertEquals(175L, card.balance)
        assertEquals(
            listOf<Long?>(-260, -100, -150, -400, -200, -540, -200, -230, -170, 2000, -700, -230, -270, -250,
                1000, -260, -958, 2000, -734, null),
            card.logs.map { it.change },
        )
        assertEquals("BUS", card.logs[4].detail)
        // FareBot names these Tofukuji - Demachiyanagi and Kyoto - Nijojomae
        assertEquals("京都 → 二条城前", card.logs[13].detail)
        assertEquals("東福寺 → 出町柳", card.logs[15].detail)
    }

    @Test
    fun issuerAndGateTimes() {
        val card = japanIC(
            "00000000000000003000000A00000002",
            listOf("1601000239010103010B0A0000000200", "16010002390101010103780000000100"),
            mapOf(
                0x1A48 to emptyList(),
                0x108F to listOf(
                    // Exit from 010B at 08:55 for 110, entry to 0103 at 08:31
                    hexBytes("2000010B000039010855 6E00 00000000"),
                    hexBytes("A0000103000039010831 0000 00000000"),
                ),
            ),
        )
        assertEquals(Spec.APP.ICOCA, card.app)
        assertEquals("新橋 → 蒲田", card.logs[0].detail)
        assertEquals("2028.08.01 08:55 Trip -110 → 10 [新橋 → 蒲田]", card.formatLog(card.logs[0], "Trip"))
        assertEquals(false, card.logs[1].hasTime)
    }

    @Test
    fun eMoney() {
        // Hand-made blocks: Edy pays 300 at 2020-01-02 03:04:00, nanaco pays 250, WAON charges 1000
        val edyTime = (7306L shl 17) or (3 * 3600 + 4 * 60).toLong()
        val edy = "200000 01".hexPad(4) + int(edyTime) + int(300) + int(700)
        val nanacoTime = (20L shl 21) or (5L shl 17) or (6L shl 12) or (7L shl 6) or 8L
        val nanaco = hexBytes("47") + int(250) + int(750) + int(nanacoTime) + hexBytes("000100")
        // year 2020, month 5, day 6, 07:08, balance 5000, spent 0, charged 1000
        val waonBits = listOf(15 to 5, 5 to 4, 6 to 5, 7 to 5, 8 to 6, 5000 to 18, 0 to 18, 1000 to 17, 0 to 34)
            .joinToString("") { (value, width) -> value.toString(2).padStart(width, '0') }
        val waon = ByteArray(17) + hexBytes("0C") + waonBits.chunked(8).map { it.toInt(2).toByte() }.toByteArray()
        val cards = JapanEMoney.read(
            FakeFelica(
                mapOf(
                    0x1317 to listOf(hexBytes("BC020000").copyOf(16)),
                    0x170F to listOf(edy),
                    0x5597 to listOf(hexBytes("EE020000").copyOf(16)),
                    0x564F to listOf(nanaco),
                    0x6817 to listOf(hexBytes("8813").copyOf(16)),
                    0x680B to listOf(waon.copyOf(16), waon.copyOfRange(16, 32)),
                )
            )
        )
        assertEquals(listOf(Spec.APP.EDY, Spec.APP.NANACO, Spec.APP.WAON), cards.map { it.app })
        assertEquals(listOf<Long?>(700, 750, 5000), cards.map { it.balance })
        assertEquals(
            listOf(
                TransitLog(LocalDateTime.of(2020, 1, 2, 3, 4), LogKind.PURCHASE, -300, 700),
                TransitLog(LocalDateTime.of(2020, 5, 6, 7, 8), LogKind.PURCHASE, -250, 750),
                TransitLog(LocalDateTime.of(2020, 5, 6, 7, 8), LogKind.TOPUP, 1000, 5000),
            ),
            cards.map { it.logs.single() },
        )
    }

    private fun int(value: Long) = ByteArray(4) { (value shr (24 - it * 8)).toByte() }
    private fun String.hexPad(size: Int) = hexBytes(this).copyOf(size)

    // ISO 7816 and DESFire

    /** Answers known commands; anything else gets "file not found". */
    private fun link(vararg answers: Pair<String, String>): CardLink {
        val map = answers.toMap()
        return CardLink { hexBytes(map[it.hex()] ?: "6A82") }
    }

    private val tMoneyFci =
        "6F31B02F0010010810100300001234560319835994201607272021072601000007A120D0000000000000000000000000000000"

    @Test
    fun tMoney() {
        val records = listOf(
            "012C000044F200000008000034BC07200900200191370003B5422016121111262700000000000000000000000000",
            "012C000079AE00000007000000640720090020006928000ECF202016120918332400000000000000200458080000",
            "022C0000B3B0000000040000B3B0072009003001880500003EFEFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFF",
            "012C00000000000000040000000007200100200010080040547EFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFF",
        )
        val card = KoreaTransit.read(
            link(
                "00A4040007D410000003000100" to tMoneyFci + "9000",
                "904C000004" to "000044F29000",
                *records.mapIndexed { i, r -> "00B2%02X2400".format(i + 1) to r + "9000" }.toTypedArray(),
            )
        )!!
        assertEquals(Spec.APP.TMONEY, card.app)
        assertEquals(17650L, card.balance)
        assertEquals("1010030000123456", card.serial)
        assertEquals("2016.07.27 - 2021.07.26", card.validity())
        assertEquals(
            listOf(
                TransitLog(LocalDateTime.of(2016, 12, 11, 11, 26), LogKind.TRIP, -13500, 17650, terminal = "0720090020019137", number = 8),
                TransitLog(LocalDateTime.of(2016, 12, 9, 18, 33), LogKind.TRIP, -100, 31150, terminal = "0720090020006928", number = 7),
                TransitLog(null, LogKind.TOPUP, 46000, 46000, terminal = "0720090030018805", number = 4),
            ),
            card.logs,
        )
    }

    @Test
    fun tMoneyBehindTheGenericApplication() {
        // Some T-money cards also answer to A0000004520001, but refuse to give a balance there
        val card = KoreaTransit.read(
            link(
                "00A4040007A000000452000100" to "9000",
                "00A4040007D410000003000100" to tMoneyFci + "9000",
                "904C000004" to "000044F29000",
            )
        )!!
        assertEquals(Spec.APP.TMONEY, card.app)
        assertEquals(17650L, card.balance)
    }

    @Test
    fun snapperSharesTheTMoneyId() {
        val card = KoreaTransit.read(
            link(
                "00A4040007D410000003000100" to tMoneyFci + "9000",
                "904C000004" to "000004D29000",
                "00B2012400" to "01".repeat(26) + "FF".repeat(20) + "9000",
            )
        )!!
        assertEquals(Spec.APP.SNAPPER, card.app)
        assertEquals("12.34", "%.2f".format(java.util.Locale.ROOT, card.currency.toMajor(card.balance!!)))
    }

    @Test
    fun cepas() {
        val purse = "02010003810000001123456789123456" + "A1B2C3D4E5F60123" + "31F01566" + "00".repeat(12) +
            "03200000000400".padEnd(46, '0') + "00".repeat(32)
        val mrt = "30FFFF57" + "1C374A80" + "4246542D43474120"
        val refund = "7600001E" + "1C389C00" + "4255533130362000"
        val firstUse = "F0010000" + "1C35F900" + "0000000000000000"
        val card = Cepas.read(
            link(
                "00A40000024000" to "9000",
                "9032030000" to purse + "9000",
                "90320300010030" to mrt + refund + firstUse + "9000",
            )
        )!!
        assertEquals(Spec.APP.CEPAS, card.app)
        assertEquals(897L, card.balance)
        assertEquals("1123456789123456", card.serial)
        assertEquals(LocalDate.of(2009, 12, 31), card.validFrom)
        assertEquals(LocalDate.of(2030, 1, 1), card.validUntil)
        assertEquals(listOf<Long?>(-169, 30, null), card.logs.map { it.change })
        assertEquals(
            listOf(LocalDate.of(2010, 1, 1), LocalDate.of(2010, 1, 2), LocalDate.of(2009, 12, 31)),
            card.logs.map { it.time?.toLocalDate() },
        )
        assertEquals(listOf("BFT → CGA", "BUS106", ""), card.logs.map { it.detail })
    }

    @Test
    fun opal() {
        val card = DesfireTransit.read(
            link(
                "905A00000331455300" to "9100",
                "90BD0000070700000000000000" to "87D61200E004002A0014CC44A41339309100",
            )
        )!!
        assertEquals("3085 2200 1234 5670", card.serial)
        assertEquals(336L, card.balance)
        assertEquals(LocalDateTime.of(2015, 10, 5, 9, 6), card.logs.single().time)
    }

    @Test
    fun clipper() {
        val trip = "000000040000027600000000DE580000DE58100000080027000000000000006F"
        val temporary = trip.replace("DE581000", "00000000")
        val card = DesfireTransit.read(
            link(
                "905A0000039011F200" to "9100",
                "90BD0000070200000000000000" to "00".repeat(18) + "77779100",
                "90BD0000070800000000000000" to "00222295339100",
                "90BD0000070400000000000000" to
                    "000002CFDE4400007812345600001388" + "00".repeat(16) + "9100",
                // Longer files arrive in several frames
                "90BD0000070E00000000000000" to trip + "91AF",
                "90AF000000" to temporary + "9100",
            )
        )!!
        assertEquals("572691763", card.serial)
        assertEquals(30583L, card.balance)
        assertEquals(listOf<Long?>(-630, 5000), card.logs.map { it.change })
        // 1521320320 and 1520009600 in Unix time
        assertEquals(LocalDateTime.of(2018, 3, 17, 13, 58, 40), card.logs[0].time)
        assertEquals(LocalDateTime.of(2018, 3, 2, 8, 53, 20), card.logs[1].time)
    }

    @Test
    fun orca() {
        val records = listOf(
            "00000025A4AADC6800076260000000042C", "000000F5A4AACC68000763600000000242",
            "00000075A4AABC6FB00338D00000000166",
        ).joinToString("") { it.padEnd(96, '0') }
        val card = DesfireTransit.read(
            link(
                "905A0000033010F200" to "9100",
                "90BB0000070200000000000000" to records + "9100",
                "90BD0000070400000000000000" to "00".repeat(41) + "5B88" + "00".repeat(21) + "9100",
                "905A000003FFFFFF00" to "9100",
                "90BD0000070F00000000000000" to "0000000000B792A1009100",
            )
        )!!
        assertEquals("12030625", card.serial)
        assertEquals(23432L, card.balance)
        assertEquals(listOf<Long?>(-534, -289, -179), card.logs.map { it.change })
        // 1514843334 in Unix time
        assertEquals(LocalDateTime.of(2018, 1, 1, 13, 48, 54), card.logs[1].time)
    }

    @Test
    fun otherCardsAreNotRecognised() {
        assertNull(KoreaTransit.read(link()))
        assertNull(Cepas.read(link()))
        assertNull(DesfireTransit.read(link()))
        assertNull(JapanIC.read(FakeFelica(emptyMap())))
        assertEquals(emptyList<TransitCard>(), JapanEMoney.read(FakeFelica(emptyMap())))
    }

    private companion object {
        const val UNUSED = "00000080000000000000000000000000"

        val SUICA = listOf(
            "16 01 00 02 16 6C E3 3B E6 21 0A 00 00 01 E3 00",
            "16 01 00 02 16 6B E3 36 E3 38 AA 00 00 01 E1 00",
            "16 01 00 02 16 6B E3 3B E3 36 4A 01 00 01 DF 00",
            "16 01 00 02 16 6A E5 37 E3 3D EA 01 00 01 DD 00",
            "16 01 00 02 16 6A E3 3E E5 37 A8 02 00 01 DB 00",
            "16 01 00 02 16 6A E3 3B E3 3E 66 03 00 01 D9 00",
            "16 01 00 02 16 69 F1 01 F2 18 06 04 00 01 D7 00",
            "16 01 00 02 16 69 F2 1A F1 01 D8 04 00 01 D5 00",
            "16 01 00 02 16 64 16 03 25 07 82 05 00 01 D3 00",
            "16 01 00 05 16 64 F0 38 F1 08 54 06 00 01 D1 00",
            "C8 46 00 00 16 64 7B 80 27 40 B8 06 00 01 D0 00",
            "16 01 00 02 16 64 E3 3B E6 29 30 07 00 01 CE 00",
            "08 02 00 00 16 64 E3 3B 00 00 D0 07 00 01 CC 00",
            "08 03 00 00 16 63 E5 2B 00 00 00 00 00 01 CB 00",
            "16 01 00 02 15 3B 03 12 03 0D 6E 00 00 01 CA 00",
            "16 01 00 02 15 39 03 0D 03 12 04 01 00 01 C8 00",
            "16 01 00 02 15 39 03 12 03 0D 9A 01 00 01 C6 00",
            "1A 01 00 02 15 39 25 07 03 12 30 02 00 01 C4 00",
            "16 01 00 02 15 38 CE 1F CE 26 D0 02 00 01 C2 00",
            "16 01 00 02 15 38 CE 26 CE 1F 66 03 00 01 C0 00",
        )
        val PASMO = listOf(
            "C7 46 00 00 16 CE 7F 60 48 9F 00 00 00 00 11 00",
            "C7 46 00 00 16 CE 7C E0 48 9F A4 01 00 00 10 00",
            "16 01 00 02 16 CD 82 05 03 0D CA 03 00 00 0F 00",
            "03 02 00 00 16 CD 03 0D 00 00 AA 05 00 00 0E 00",
            "16 01 00 02 16 CD 82 41 82 4C C2 01 00 00 0C 00",
            "16 01 00 02 16 CD EF 03 EF 0B 34 03 00 00 0A 00",
            "16 01 00 02 16 CD F2 0E F3 07 06 04 00 00 08 00",
            "1F 02 00 00 16 CD F2 0E 00 00 D8 04 00 00 06 00",
            "16 01 00 05 16 CD F2 1A F2 0E F0 00 00 00 05 00",
            "16 01 00 02 16 CD E3 3E E3 3B 54 01 00 00 03 00",
            "08 07 00 00 16 CD 00 00 00 00 F4 01 00 00 01 00",
        )
        val ICOCA = listOf(
            "16 01 00 02 25 31 8B A5 8A A5 AF 00 00 00 2A A0",
            "C8 46 00 00 16 CE 62 63 DE 43 B3 01 00 00 28 00",
            "C8 46 00 00 16 CB 84 03 92 C7 17 02 00 00 27 00",
            "C8 46 00 00 16 CB 72 A0 40 E3 AD 02 00 00 26 00",
            "05 0D 00 0F 16 CB 0E 51 00 51 3D 04 00 00 25 A0",
            "16 01 00 02 16 C9 E7 01 E8 1F 05 05 00 00 24 A0",
            "16 01 00 02 16 C9 81 1F 81 24 21 07 00 00 22 A0",
            "16 01 00 02 16 C8 81 1C 81 23 E9 07 00 00 20 A0",
            "16 01 00 02 16 C8 5B 06 0C 03 CF 08 00 00 1E 00",
            "1F 02 00 00 16 C8 5B 06 00 00 79 09 00 00 1C 00",
            "C7 46 00 00 16 C8 84 60 2B 7F A9 01 00 00 1B 00",
            "16 01 00 02 16 C8 81 24 84 19 65 04 00 00 1A A0",
            "16 01 00 02 16 C8 81 17 81 24 4B 05 00 00 18 A0",
            "16 01 00 02 16 C8 8A A5 8B AB 59 06 00 00 16 A0",
            "21 02 00 00 16 C8 8A A5 00 00 53 07 00 00 15 80",
            "16 01 00 02 16 C7 C5 50 C5 5C 6B 03 00 00 13 A0",
            "C7 46 00 00 16 C7 4F 20 2B 59 6F 04 00 00 11 00",
            "08 02 00 00 16 C7 01 CC 00 00 2D 08 00 00 10 00",
            "C7 46 00 00 16 C7 4C 20 2B 51 5D 00 00 00 0F 00",
            "C8 46 00 00 16 C6 45 C0 29 4C 3B 03 00 00 0E 00",
        )
    }
}
