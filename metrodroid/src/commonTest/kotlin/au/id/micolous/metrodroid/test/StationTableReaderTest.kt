package au.id.micolous.metrodroid.test

import au.id.micolous.metrodroid.multi.Parcelize
import au.id.micolous.metrodroid.transit.*

import au.id.micolous.metrodroid.transit.adelaide.AdelaideTransaction
import au.id.micolous.metrodroid.transit.amiibo.AmiiboTransitData.Companion.AMIIBO_STR
import au.id.micolous.metrodroid.transit.en1545.En1545Parsed
import au.id.micolous.metrodroid.transit.suica.SuicaDBUtil
import au.id.micolous.metrodroid.util.Preferences
import au.id.micolous.metrodroid.util.StationTableReader

import au.id.micolous.metrodroid.transit.en1545.En1545Transaction.Companion.TRANSPORT_BUS
import au.id.micolous.metrodroid.transit.en1545.En1545Transaction.Companion.TRANSPORT_METRO
import au.id.micolous.metrodroid.util.ProtoStation
import kotlin.test.*

/**
 * Tests StationTableReader (MdST).
 */
class StationTableReaderTest : BaseInstrumentedTest() {
    @Test
    fun testAmiiboDatabase() {
        setLocale("en-US")
        Preferences.showRawStationIds = false

        var s = StationTableReader.getStation(AMIIBO_STR, 2)
        assertEquals("Peach", s.getStationName(false).unformatted)

        // Try when Raw Station IDs are enabled.
        Preferences.showRawStationIds = true
        s = StationTableReader.getStation(AMIIBO_STR, 2)
        assertEquals("Peach [0x2]", s.getStationName(false).unformatted)
        assertEquals(
            "Peach [0x2]",
            StationTableReader.getStationNoFallback(
                reader = AMIIBO_STR,
                id = 2
            )?.getStationName(false)?.unformatted
        )
        assertEquals(
            "Peach [ID 2]",
            StationTableReader.getStationNoFallback(
                reader = AMIIBO_STR,
                id = 2,
                humanReadableId = "ID 2"
            )?.getStationName(false)?.unformatted
        )
        // Reset back to default
        Preferences.showRawStationIds = false
    }

    private fun withoutBase(dbName: String?) {
        setLocale("en-US")
        Preferences.showRawStationIds = false

        val s1 = StationTableReader.getStation(dbName, 3)
        assertEquals("Unknown (0x3)", s1.getStationName(false).unformatted)

        // Try when Raw Station IDs are enabled.
        Preferences.showRawStationIds = true
        val s2 = StationTableReader.getStation(dbName, 3)
        assertEquals("Unknown (0x3)", s2.getStationName(false).unformatted)

        // Reset back to default
        Preferences.showRawStationIds = false

        val s3 = StationTableReader.getStation(dbName, 3, "Z-3")
        assertEquals("Unknown (Z-3)", s3.getStationName(false).unformatted)

        assertNull(StationTableReader.getStationNoFallback(dbName, 3))

        assertNull(StationTableReader.getNotice(dbName))
        assertNull(StationTableReader.getLineMode(dbName, 7))
        assertEquals("Unknown (0x9)", StationTableReader.getLineName(dbName, 9).unformatted)
        assertEquals("Unknown (U-6)", StationTableReader.getLineName(dbName, 6, "U-6").unformatted)
    }

    @Test
    fun testDbNotFound() {
        withoutBase("nonexistent")
    }

    @Test
    fun testDbNull() {
        withoutBase(null)
    }

    @Test
    fun testLicenseNotice() {
        val notice = StationTableReader.getNotice("clipper")
        assertTrue(notice!!.contains("BART"))
    }

    @Test
    fun testNotices() {
        assertEquals(10, StationTableReader.allNotices.size)
        assertTrue(StationTableReader.allNotices.any { it.contains("BART") })
    }

    @Test
    fun testSuicaDatabase() {
        // Suica has localised station names. Make sure these come out correctly
        setLocale("en-US")
        Preferences.showRawStationIds = false
        Preferences.showBothLocalAndEnglish = false

        // Test a station in English
        var s = SuicaDBUtil.getRailStation(SHINJUKU_REGION_CODE, SHINJUKU_LINE_CODE, SHINJUKU_STATION_CODE)
        assertNotNull(s)
        assertEquals("JR East", s.companyName?.unformatted)
        assertEquals("Shinjuku", s.getStationName(false).unformatted)
        assertEquals(1, s.lineNames!!.size)
        // FIXME: We currently have incorrect romanisation for the Yamanote line (Yamate), so just
        // check that this is not the Japanese name.
        assertFalse(s.lineNames!![0].unformatted.equals("山手", ignoreCase = true))

        // Test in Japanese
        setLocale("ja-JP")
        s = SuicaDBUtil.getRailStation(SHINJUKU_REGION_CODE, SHINJUKU_LINE_CODE, SHINJUKU_STATION_CODE)
        assertNotNull(s)
        assertEquals("東日本旅客鉄道", s.companyName?.unformatted)
        assertEquals("新宿", s.getStationName(false).unformatted)
        assertEquals(1, s.lineNames!!.size)
        assertEquals("山手", s.lineNames!![0].unformatted)

        // Test in another supported language. We should fall back to English here.
        setLocale("fr-FR")
        s = SuicaDBUtil.getRailStation(SHINJUKU_REGION_CODE, SHINJUKU_LINE_CODE, SHINJUKU_STATION_CODE)
        assertNotNull(s)
        assertEquals("JR East", s.companyName?.unformatted)
        assertEquals("Shinjuku", s.getStationName(false).unformatted)
        // FIXME: We currently have incorrect romanisation for the Yamanote line (Yamate), so just
        // check that this is not the Japanese name.
        assertEquals(1, s.lineNames!!.size)
        assertFalse(s.lineNames!![0].unformatted.equals("山手", ignoreCase = true))

        // Test showing both English and Japanese strings
        setLocale("en-US")
        Preferences.showBothLocalAndEnglish = true
        s = SuicaDBUtil.getRailStation(SHINJUKU_REGION_CODE, SHINJUKU_LINE_CODE, SHINJUKU_STATION_CODE)
        assertNotNull(s)
        assertEquals("Shinjuku (新宿)", s.getStationName(false).unformatted)

        // Test showing both Japanese and English strings.
        setLocale("ja-JP")
        s = SuicaDBUtil.getRailStation(SHINJUKU_REGION_CODE, SHINJUKU_LINE_CODE, SHINJUKU_STATION_CODE)
        assertNotNull(s)
        assertEquals("新宿 (Shinjuku)", s.getStationName(false).unformatted)
    }

    @Parcelize
    private class MockAdelaideTransaction(private val mRouteNumber: Int, override val transport: Int) : AdelaideTransaction(En1545Parsed()) {

        override val routeNumber: Int?
            get() = mRouteNumber

        override val agency: Int?
            get() = 1
    }

    @Test
    fun testAdelaideRouteNaming() {
        setLocale("en-US")
        Preferences.showRawStationIds = false
        Preferences.showBothLocalAndEnglish = false

        val txn = MockAdelaideTransaction(0x16f, TRANSPORT_BUS)
        assertEquals(listOf("0x16f"), txn.humanReadableLineIDs)
        assertEquals(1, txn.routeNames!!.size)
        assertEquals("M44", txn.routeNames!![0].unformatted)

        val txnUnknown = MockAdelaideTransaction(0xffff, TRANSPORT_METRO)
        assertEquals(listOf("0xffff"), txnUnknown.humanReadableLineIDs)
        assertEquals(1, txnUnknown.routeNames!!.size)
        assertEquals("Unknown (0xffff)", txnUnknown.routeNames!![0].unformatted)

        // Now check at a TransactionTrip level
        val trips = TransactionTrip.merge(txn)
        assertEquals(1, trips.size)
        val tripsUnknown = TransactionTrip.merge(txnUnknown)
        assertEquals(1, tripsUnknown.size)

        val trip = trips[0]
        assertEquals("M44", Trip.getRouteDisplayName(trip)?.unformatted)
        assertEquals("M44", trip.routeName?.unformatted)
        assertEquals("0x16f", trip.humanReadableRouteID)

        val tripUnknown = tripsUnknown[0]
        assertEquals("Unknown (0xffff)", Trip.getRouteDisplayName(tripUnknown)?.unformatted)
        assertEquals("Unknown (0xffff)", tripUnknown.routeName?.unformatted)
        assertEquals("0xffff", tripUnknown.humanReadableRouteID)

        // Now test with the settings changed.
        Preferences.showRawStationIds = true

        // Display name should change
        assertTrue(Trip.getRouteDisplayName(trip)?.unformatted!!.contains("M44"))
        assertTrue(Trip.getRouteDisplayName(trip)?.unformatted!!.contains("0x16f"))

        // Other names should not.
        assertEquals("M44", trip.routeName?.unformatted)
        assertEquals("0x16f", trip.humanReadableRouteID)

        // Unknown names should stay the same.
        assertEquals("Unknown (0xffff)", Trip.getRouteDisplayName(tripUnknown)?.unformatted)
        assertEquals("Unknown (0xffff)", tripUnknown.routeName?.unformatted)
        assertEquals("0xffff", tripUnknown.humanReadableRouteID)
    }

    @Test
    fun testNoLocation() {
        setLocale("en-US")
        Preferences.showRawStationIds = false
        val s = StationTableReader.getStation(AMIIBO_STR, 2)
        assertEquals("Peach", s.stationName?.unformatted)
        assertNull(s.latitude)
        assertNull(s.longitude)
    }

    @Test
    fun testOperator() {
        setLocale("en-US")
        Preferences.showRawStationIds = false
        assertEquals("Super Mario Bros.",
            StationTableReader.getOperatorName(AMIIBO_STR, 1, isShort = false)?.unformatted)
        assertEquals("Unknown (0x77)",
            StationTableReader.getOperatorName(AMIIBO_STR, 0x77, isShort = false)?.unformatted)

    }

    // TODO: make it less synthetic
    @Test
    fun testLocation() {
        val s1 = StationTableReader.fromProto(
            "A", ProtoStation(
                operatorId = null,
                name = TransitName(
                    null, null,
                    null, null, emptyList(), "en-US"
                ),
                latitude = 0f, longitude = 0f, lineIdList = emptyList()
            ),
            null, null
        )
        assertNull(s1.latitude)
        assertNull(s1.longitude)
        val s2 = StationTableReader.fromProto(
            "A", ProtoStation(
                operatorId = null,
                name = TransitName(
                    null, null,
                    null, null, emptyList(), "en-US"
                ),
                latitude = 1f, longitude = 0f, lineIdList = emptyList()
            ),
            null, null
        )
        assertEquals(1f, s2.latitude!!, 1e-5f)
        assertEquals(0f, s2.longitude!!, 1e-5f)
        val s3 = StationTableReader.fromProto(
            "A", ProtoStation(
                operatorId = null,
                name = TransitName(
                    null, null,
                    null, null, emptyList(), "en-US"
                ),
                latitude = 0f, longitude = 1f, lineIdList = emptyList()
            ),
            null, null
        )
        assertEquals(0f, s3.latitude!!, 1e-5f)
        assertEquals(1f, s3.longitude!!, 1e-5f)
        val s4 = StationTableReader.fromProto(
            "A", ProtoStation(
                operatorId = null,
                name = TransitName(
                    null, null,
                    null, null, emptyList(), "en-US"
                ),
                latitude = 1f, longitude = 1f, lineIdList = emptyList()
            ),
            null, null
        )
        assertEquals(1f, s4.latitude!!, 1e-5f)
        assertEquals(1f, s4.longitude!!, 1e-5f)

        // Test station without explicit name
        assertEquals("Unknown (A)", s4.stationName?.unformatted)
    }

    companion object {
        private const val SHINJUKU_REGION_CODE = 0
        private const val SHINJUKU_LINE_CODE = 37
        private const val SHINJUKU_STATION_CODE = 10
    }
}
