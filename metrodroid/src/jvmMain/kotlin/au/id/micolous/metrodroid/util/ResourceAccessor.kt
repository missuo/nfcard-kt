package au.id.micolous.metrodroid.util

import java.io.ByteArrayInputStream
import java.io.InputStream

/** Station databases, in the resources of this module. */
object ResourceAccessor {
    private val STATION_TABLES = listOf(
        "adelaide", "amiibo", "cadiz", "chc_metrocard", "clipper", "compass", "easycard", "ezlink", "gautrain",
        "gironde", "hafilat", "kmt", "lax_tap", "lisboa_viva", "mobib", "navigo", "opus", "orca", "orca_brt",
        "orca_streetcar", "oura", "ovc", "passpass", "podorozhnik", "ravkav", "ricaricami", "rkf", "seq_go",
        "shenzhen", "smartrider", "suica_bus", "suica_rail", "tfi_leap", "tisseo", "touchngo", "troika",
        "waltti_region", "yargor",
    )

    /** The stream can be reset to its start. */
    fun openMdstFile(dbName: String): InputStream? =
        ResourceAccessor::class.java.getResourceAsStream("/mdst/$dbName.mdst")?.use { ByteArrayInputStream(it.readBytes()) }

    fun stationTableReaderList(): List<String> = STATION_TABLES
}
