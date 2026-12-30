package au.id.micolous.metrodroid.test

import au.id.micolous.metrodroid.util.ResourceAccessor
import au.id.micolous.metrodroid.util.stationTableReaderGet
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class StationTablesTest {
    @Test
    fun everyTableIsListedAndReadable() {
        val folder = File(ResourceAccessor::class.java.getResource("/mdst/adelaide.mdst")!!.toURI()).parentFile
        val files = folder.list()!!.map { it.removeSuffix(".mdst") }.sorted()
        assertEquals(files, ResourceAccessor.stationTableReaderList().sorted())
        for (name in files) {
            val table = assertNotNull(stationTableReaderGet(name), name)
            // An unknown station returns null, an unreadable index throws
            table.getStationById(-1, "")
        }
    }
}
