package au.id.micolous.metrodroid.util

import java.io.ByteArrayInputStream
import java.io.InputStream

/** Station databases, in the resources of this module. */
object ResourceAccessor {
    private val STATION_TABLES = listOf(
        "adelaide", "amiibo", "clipper", "compass", "ezlink", "gironde", "hafilat", "kmt",
        "lisboa_viva", "mobib", "navigo", "opus", "orca", "orca_brt", "orca_streetcar",
        "oura", "passpass", "ravkav", "shenzhen", "suica_bus", "suica_rail", "tisseo",
        "troika", "waltti_region",
    )

    /** The stream can be reset to its start. */
    fun openMdstFile(dbName: String): InputStream? =
        ResourceAccessor::class.java.getResourceAsStream("/mdst/$dbName.mdst")?.use { ByteArrayInputStream(it.readBytes()) }

    fun stationTableReaderList(): List<String> = STATION_TABLES
}
