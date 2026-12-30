package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.spec.Spec
import nz.owo.nfcard.ui.StationName
import nz.owo.nfcard.ui.TransactionLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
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
    fun keepsWhatWasReadBeforeTheCardWasTakenAway() {
        val record = hexBytes("160100003A21010B0103E8030000" + "0100")
        val link = object : FelicaLink {
            override val idm = "0101010101010101"
            override fun readBlock(service: Int, block: Int): ByteArray? = when {
                service == 0x008B -> ByteArray(16).also { it[0x0B] = 0x64 }
                service == 0x090F && block == 0 -> record
                else -> throw IOException("Tag was lost")
            }
            override fun existingServices(services: List<Int>) = setOf(0x1808)
        }
        val card = JapanIC.read(link)!!
        assertEquals(Spec.APP.SUICA, card.app)
        assertEquals(100L, card.balance)
        assertEquals(1, card.logs.size)
    }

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
    fun unknownStationPreservesAreaCodeAndCrossAreaTrips() {
        val card = japanIC(
            "00000000000000003000006400000001",
            listOf(
                // Area 0 known (000103 新橋) -> Area 2 unknown (02DEAD), byte15 = (0<<6)|(2<<4) = 0x20
                "16 01 00 02 39 01 01 03 DE AD 64 00 00 00 04 20",
                // Area 3 unknown (03BEEF) -> Area 1 unknown (01CAFE), byte15 = (3<<6)|(1<<4) = 0xD0
                "16 01 00 02 39 01 BE EF CA FE C8 00 00 00 03 D0",
                // Area 2 known (028AA5 京都) -> Area 0 known (000103 新橋), byte15 = (2<<6)|(0<<4) = 0x80
                "16 01 00 02 39 01 8A A5 01 03 2C 01 00 00 02 80",
                // Area 0 unknown (00FFFE) single-station ticket machine (0x08)
                "08 03 00 00 39 01 FF FE 12 34 90 01 00 00 01 00",
            ),
        )
        assertEquals("新橋 → 02DEAD", card.logs[0].detail)
        assertEquals("03BEEF → 01CAFE", card.logs[1].detail)
        assertEquals("京都 → 新橋", card.logs[2].detail)
        assertEquals("00FFFE", card.logs[3].detail)
    }

    @Test
    fun productSalesAndRegisterDepositsNeverLookupRailStations() {
        // 62 63 encodes 12:19:06 as a POS timestamp AND collides with rail station 006263 (由布院)
        val card = japanIC(
            "0000000000000000300000E803000001",
            listOf(
                // 0x4A merchandise cancel with non-POS console (0x00)
                "00 4A 00 00 16 CE 62 63 DE 43 E8 03 00 00 05 00",
                // 0x4B in-gate merchandise purchase with gate console (0x16)
                "16 4B 00 00 16 CE 62 63 DE 43 84 03 00 00 04 00",
                // 0xCB cash-combined in-gate merchandise purchase (0xCB & 0x7F == 0x4B)
                "16 CB 00 00 16 CE 62 63 DE 43 20 03 00 00 03 00",
                // 0x49 register deposit with non-listed POS console (0xC9)
                "C9 49 00 00 16 CE 62 63 DE 43 E8 03 00 00 02 00",
                // Invalid time bits (FF FF) fall back to date-only rather than dropping the date
                "C7 46 00 00 16 CE FF FF DE 43 00 00 00 00 01 00",
            ),
        )
        val expectedTime = LocalDateTime.of(2011, 6, 14, 12, 19)
        assertEquals(LogKind.PURCHASE, card.logs[0].kind)
        assertEquals(expectedTime, card.logs[0].time)
        assertTrue(card.logs[0].hasTime)
        assertEquals("", card.logs[0].detail)

        assertEquals(LogKind.PURCHASE, card.logs[1].kind)
        assertEquals(expectedTime, card.logs[1].time)
        assertTrue(card.logs[1].hasTime)
        assertEquals("", card.logs[1].detail)

        assertEquals(LogKind.PURCHASE, card.logs[2].kind)
        assertEquals(expectedTime, card.logs[2].time)
        assertTrue(card.logs[2].hasTime)
        assertEquals("", card.logs[2].detail)

        assertEquals(LogKind.TOPUP, card.logs[3].kind)
        assertEquals(expectedTime, card.logs[3].time)
        assertTrue(card.logs[3].hasTime)
        assertEquals("", card.logs[3].detail)

        assertEquals(LogKind.PURCHASE, card.logs[4].kind)
        assertEquals(LocalDateTime.of(2011, 6, 14, 0, 0), card.logs[4].time)
        assertFalse(card.logs[4].hasTime)
        assertEquals("", card.logs[4].detail)
    }

    @Test
    fun busProcessesGuardedAcrossNonBusConsoles() {
        // Console 0x04 (portable terminal) with bytes 6-7 = 01 03 (which is 新橋 in rail table)
        val card = japanIC(
            "00000000000000003000006400000001",
            listOf(
                "04 0D 00 0F 16 CB 01 03 01 0B 64 00 00 00 04 00",
                "04 0F 00 0F 16 CB 01 03 01 0B C8 00 00 00 03 00",
                "04 1F 00 00 16 CB 01 03 01 0B 2C 01 00 00 02 00",
                "04 23 00 00 16 CB 01 03 01 0B 90 01 00 00 01 00",
            ),
        )
        assertEquals(listOf(LogKind.TRIP, LogKind.TRIP, LogKind.TOPUP, LogKind.TRIP), card.logs.map { it.kind })
        assertEquals(listOf("BUS", "BUS", "BUS", "BUS"), card.logs.map { it.detail })
    }

    @Test
    fun vehicleTerminalDistinguishesTramsFerriesRopewayAndBuses() {
        val card = japanIC(
            "00000000000000003000006400000001",
            listOf(
                // 0x05D1 Hiroden Streetcar -> TRAM (separate from 0x0F14 Hiroden Bus)
                "05 0F 00 0F 16 CB 05 D1 00 01 64 00 00 00 07 00",
                // 0x05E1 Okayama Electric Tramway -> TRAM
                "05 0F 00 0F 16 CB 05 E1 00 01 C8 00 00 00 06 00",
                // 0x0C85 Tokyu Setagaya Line -> TRAM
                "05 0F 00 0F 16 CB 0C 85 00 01 2C 01 00 00 05 00",
                // 0x0FCB JR West Miyajima Ferry -> FERRY
                "05 0F 00 0F 16 CB 0F CB 00 01 90 01 00 00 04 00",
                // 0x0FCA Miyajima Ropeway -> ROPEWAY
                "05 0F 00 0F 16 CB 0F CA 00 01 F4 01 00 00 03 00",
                // 0x0F14 Hiroden Bus -> BUS
                "05 0F 00 0F 16 CB 0F 14 00 01 58 02 00 00 02 00",
                // 0x0C4A Toei (shared bus/Toden code) -> stays BUS
                "05 0F 00 0F 16 CB 0C 4A 00 01 BC 02 00 00 01 00",
            ),
        )
        assertEquals(
            listOf("TRAM", "TRAM", "TRAM", "FERRY", "ROPEWAY", "BUS", "BUS"),
            card.logs.map { it.detail },
        )
    }

    @Test
    fun topupsAndSingleStationConsolesSuppressOrLimitNonStationBytes() {
        val card = japanIC(
            "0000000000000000300000E803000001",
            listOf(
                // 0x07 new issue at known station (000103 新橋)
                "08 07 00 00 39 01 01 03 FF FE E8 03 00 00 08 00",
                // 0x07 new issue with unknown code -> suppressed
                "1B 07 00 00 39 01 FF FE 12 34 E8 03 00 00 07 00",
                // 0x14 entry auto-charge at known station (000103 新橋)
                "16 14 00 00 39 01 01 03 00 00 E8 03 00 00 06 00",
                // 0x15 exit auto-charge with station only at offset 8 (00010B 蒲田)
                "16 15 00 00 39 01 00 00 01 0B E8 03 00 00 05 00",
                // 0x17 auto-charge / 0x48 bonus charge with unknown codes -> suppressed
                "1B 17 00 00 39 01 FF FE 01 03 E8 03 00 00 04 00",
                "46 48 00 00 39 01 FF FE 01 03 E8 03 00 00 03 00",
                // Single-station consoles (0x09 Quick Charge, 0x21 deposit machine) ignore offset 8 on non-topup
                "09 03 00 00 39 01 01 03 FF FE E8 03 00 00 02 00",
                "21 03 00 00 39 01 01 03 FF FE E8 03 00 00 01 00",
            ),
        )
        assertEquals(
            listOf("新橋", "", "新橋", "蒲田", "", "", "新橋", "新橋"),
            card.logs.map { it.detail },
        )
        assertEquals(
            listOf(
                LogKind.TOPUP, LogKind.TOPUP, LogKind.TOPUP, LogKind.TOPUP,
                LogKind.TOPUP, LogKind.TOPUP, LogKind.TRIP, LogKind.TRIP,
            ),
            card.logs.map { it.kind },
        )
    }

    @Test
    fun gateTimesAttachToSimpleAndMannedGatesAndSkipPosRecords() {
        val card = japanIC(
            "00000000000000003000000A00000004",
            listOf(
                // 0x16 + 0x4B in-gate purchase at 12:19 (must keep POS time and not consume 0x108F gate log)
                "16 4B 00 00 39 01 62 63 DE 43 0A 00 00 00 04 00",
                // 0x17 Simple IC gate trip: 0103 -> 010B, fare 110
                "17 01 00 02 39 01 01 03 01 0B 6E 00 00 00 03 00",
                // 0x1A Manned gate terminal trip: 0101 -> 0103, fare 140
                "1A 01 00 02 39 01 01 01 01 03 DC 00 00 00 02 00",
                // Older balance anchor (balance = 360 = 0x0168)
                "08 02 00 00 39 01 01 01 00 00 68 01 00 00 01 00",
            ),
            mapOf(
                0x108F to listOf(
                    // Exit from 010B at 08:55 for fare 110 (0x006E)
                    hexBytes("20 00 01 0B 00 00 39 01 08 55 6E 00 00 00 00 00"),
                    // Entry to 0101 at 08:12
                    hexBytes("A0 00 01 01 00 00 39 01 08 12 00 00 00 00 00 00"),
                ),
            ),
        )
        assertEquals(LocalDateTime.of(2028, 8, 1, 12, 19), card.logs[0].time)
        assertTrue(card.logs[0].hasTime)
        assertEquals("", card.logs[0].detail)

        assertEquals(LocalDateTime.of(2028, 8, 1, 8, 55), card.logs[1].time)
        assertTrue(card.logs[1].hasTime)
        assertEquals("新橋 → 蒲田", card.logs[1].detail)

        assertEquals(LocalDateTime.of(2028, 8, 1, 8, 12), card.logs[2].time)
        assertTrue(card.logs[2].hasTime)
        assertEquals("東京 → 新橋", card.logs[2].detail)
    }

    @Test
    fun shinkansenTrip() {
        val card = japanIC(
            "00000000000000003000006400000001",
            listOf("16 13 00 02 39 01 46 01 46 29 64 00 00 00 01 00"),
        )
        val trip = card.logs.single()
        assertEquals(LogKind.TRIP, trip.kind)
        assertEquals("東京 → 京都", trip.detail)
    }

    @Test
    fun japanStationsLoadResilienceAndFormatting() {
        val tsv = listOf(
            "# comment line",
            "",
            "   ",
            "000103\t新橋\tShinbashi\r",
            "0002fd\tSuica\tSuica",
            "00010b\t蒲田\t",
            "malformed line without tabs",
            "00010c\tonly_two_columns",
            "ZZZZZZ\tInvalidHex\tInvalidHex",
            "00010d\t\tEmptyOriginal",
            "",
        ).joinToString("\n")
        val loaded = JapanStations.load(tsv.byteInputStream())
        assertEquals(3, loaded.size)
        assertEquals("新橋 / Shinbashi", JapanStations.formatName(loaded, 0x000103))
        assertEquals("Suica", JapanStations.formatName(loaded, 0x0002FD))
        assertEquals("蒲田", JapanStations.formatName(loaded, 0x00010B))
        assertNull(JapanStations.formatName(loaded, 0x00010C))
        assertNull(JapanStations.formatName(loaded, 0x00010D))

        val card = JapanIC.read(
            FakeFelica(
                mapOf(
                    0x008B to listOf(hexBytes("00000000000000003000006400000001")),
                    0x090F to listOf(hexBytes("16 01 00 02 39 01 01 03 DE AD 64 00 00 00 01 20")),
                )
            )
        ) { JapanStations.formatName(loaded, it) }!!
        val formatted = card.formatLog(card.logs.single(), "Trip")
        assertEquals("2028.08.01 Trip → 100 [新橋 / Shinbashi → 02DEAD]", formatted)
        val parsed = TransactionLine.parse(formatted)!!
        assertEquals(StationName("新橋", "Shinbashi"), parsed.route?.from)
        assertEquals(StationName("02DEAD", null), parsed.route?.to)
    }

    @Test
    fun japanStationsTsvIntegrity() {
        val file = File("src/main/assets/japan_stations.tsv")
        val raw = file.readText(Charsets.UTF_8)
        assertFalse("TSV must not start with UTF-8 BOM", raw.startsWith("\uFEFF"))
        assertFalse("TSV must use LF line endings", '\r' in raw)
        assertTrue("TSV must end with a newline", raw.endsWith("\n"))

        val hexCode = Regex("^[0-9a-f]{6}$")
        val strayHaishi = Regex("haishi$", RegexOption.IGNORE_CASE)
        val forbiddenDelimiters = setOf('/', '[', ']', '→', ':')

        var previousCode = -1
        var dataLines = 0
        for ((index, line) in raw.dropLast(1).split('\n').withIndex()) {
            val lineNo = index + 1
            if (line.startsWith("#")) continue
            assertTrue("Line $lineNo must not be blank", line.isNotBlank())
            val parts = line.split('\t')
            assertEquals("Line $lineNo must have 3 columns", 3, parts.size)
            val (codeHex, original, romanised) = parts
            assertTrue("Line $lineNo invalid hex code: $codeHex", hexCode.matches(codeHex))
            assertTrue("Line $lineNo empty/untrimmed Japanese name", original.isNotEmpty() && original == original.trim())
            assertTrue("Line $lineNo empty/untrimmed romaji", romanised.isNotEmpty() && romanised == romanised.trim())
            assertFalse("Line $lineNo stray haishi suffix: $romanised", strayHaishi.containsMatchIn(romanised))
            assertTrue("Line $lineNo forbidden delimiter in $original", original.none { it in forbiddenDelimiters })
            assertTrue("Line $lineNo forbidden delimiter in $romanised", romanised.none { it in forbiddenDelimiters })

            val code = codeHex.toInt(16)
            assertTrue("Line $lineNo area out of range 0..3: $codeHex", (code shr 16) in 0..3)
            assertTrue("Line $lineNo codes must be strictly ascending: $codeHex", code > previousCode)
            previousCode = code
            dataLines++
        }

        assertEquals(dataLines, stations.size)
        assertTrue("Expected refreshed dataset with > 6000 entries", stations.size > 6000)

        // Removed terminal test codes and wrong-area duplicates
        for (removed in listOf(0x000001, 0x000007, 0x009404, 0x00BE23, 0x00E705, 0x03C201, 0x03C215, 0x03F941, 0x03F94B)) {
            assertNull("Removed code %06x must not remain in TSV".format(removed), stations[removed])
        }
    }

    @Test
    fun japanStationsKeyRegressionLookups() {
        val expected = mapOf(
            // Live 2020 code reassignment (Tamachi <-> Takanawa Gateway)
            0x000105 to ("田町" to "Tamachi"),
            0x000106 to ("高輪ゲートウェイ" to "Takanawa Gateway"),
            // Homographs resolved by area/line context
            0x03E913 to ("別府" to "Befu"),
            0x00073B to ("別府" to "Beppu"),
            0x000D8B to ("東雲" to "Tōun"),
            0x008203 to ("東雲" to "Shinonome"),
            0x00EF0D to ("三田" to "Mita"),
            0x005D19 to ("三田" to "Sanda"),
            0x028525 to ("日本橋" to "Nipponbashi"),
            0x00E334 to ("日本橋" to "Nihonbashi"),
            0x005F0C to ("柏原" to "Kashiwara"),
            0x005D2B to ("柏原" to "Kaibara"),
            0x0001AA to ("柏原" to "Kashiwabara"),
            // Restored MDST collisions & live shifts
            0x00062F to ("都府楼南" to "Tofurōminami"),
            0x000630 to ("二日市" to "Futsukaichi"),
            0x000631 to ("天拝山" to "Tenpaizan"),
            0x002A0B to ("新川崎" to "Shinkawasaki"),
            0x002A0C to ("武蔵小杉" to "Musashikosugi"),
            0x002A0D to ("西大井" to "Nishiōi"),
            0x00531A to ("滑津" to "Namezu"),
            0x001083 to ("後免町" to "Gomenmachi"),
            0x02C556 to ("祇園四条" to "Gionshijō"),
            0x00D607 to ("羽田空港第1・第2ターミナル" to "Haneda Airport Terminal 1-2"),
            0x02FFC9 to ("計算科学センター" to "Keisan Kagaku Center"),
            // Newly added 2012-2026 stations & regional IC networks
            0x00E436 to ("虎ノ門ヒルズ" to "Toranomon Hills"),
            0x003F11 to ("幕張豊砂" to "Makuharitoyosuna"),
            0x028414 to ("夢洲" to "Yumeshima"),
            0x02DE06 to ("箕面船場阪大前" to "Minoosenbahandaimae"),
            0x02DE07 to ("箕面萱野" to "Minookayano"),
            0x002BA4 to ("羽沢横浜国大" to "Hazawayokohamakokudai"),
            0x00D185 to ("新綱島" to "Shintsunashima"),
            0x00015F to ("御厨" to "Mikuriya"),
            0x00472D to ("新函館北斗" to "Shinhakodatehokuto"),
            0x004921 to ("金沢" to "Kanazawa"),
            0x03863E to ("さっぽろ" to "Sapporo"),
            0x038C20 to ("仙台" to "Sendai"),
            0x03DC01 to ("那覇空港" to "Nahakūkō"),
        )
        for ((code, pair) in expected) {
            assertEquals("Mismatch for %06x".format(code), pair, stations[code])
            assertEquals(
                "${pair.first}$NAME_SEPARATOR${pair.second}",
                JapanStations.formatName(stations, code),
            )
        }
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
    fun snapperIsLeftToTheOtherReader() {
        assertNull(
            KoreaTransit.read(
                link(
                    "00A4040007D410000003000100" to tMoneyFci + "9000",
                    "904C000004" to "000004D29000",
                    "00B2012400" to "01".repeat(26) + "FF".repeat(20) + "9000",
                )
            )
        )
    }

    @Test
    fun otherCardsAreNotRecognised() {
        assertNull(KoreaTransit.read(link()))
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
