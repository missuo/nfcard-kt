package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.NFCardApp
import java.io.InputStream

/** Names for the station codes on Japanese transit cards. Newer stations may be missing. */
object JapanStations {
    private const val ASSET = "japan_stations.tsv"

    private val stations by lazy { load(NFCardApp.openAsset(ASSET)) }

    /** Returns the original and romanised names joined with [NAME_SEPARATOR]. */
    fun name(code: Int): String? = formatName(stations, code)

    internal fun formatName(stations: Map<Int, Pair<String, String>>, code: Int): String? =
        stations[code]?.let { (original, romanised) ->
            if (original == romanised) original else original + NAME_SEPARATOR + romanised
        }

    internal fun load(input: InputStream): Map<Int, Pair<String, String>> =
        input.bufferedReader().useLines { lines ->
            buildMap {
                for (raw in lines) {
                    val line = raw.trimEnd('\r')
                    if (line.isBlank() || line.startsWith("#")) continue
                    val parts = line.split('\t')
                    if (parts.size < 3) continue
                    val code = parts[0].trim().toIntOrNull(16) ?: continue
                    val original = parts[1].trim()
                    if (original.isEmpty()) continue
                    val romanised = parts[2].trim().ifEmpty { original }
                    put(code, original to romanised)
                }
            }
        }
}
