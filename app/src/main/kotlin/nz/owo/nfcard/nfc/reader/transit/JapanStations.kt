package nz.owo.nfcard.nfc.reader.transit

import nz.owo.nfcard.NFCardApp
import java.io.InputStream

/** Names for the station codes on Japanese transit cards. Newer stations may be missing. */
object JapanStations {
    private const val ASSET = "japan_stations.tsv"

    private val stations by lazy { load(NFCardApp.openAsset(ASSET)) }

    /** Returns the original and romanised names joined with [NAME_SEPARATOR]. */
    fun name(code: Int): String? = stations[code]?.let { (original, romanised) ->
        if (original == romanised) original else original + NAME_SEPARATOR + romanised
    }

    internal fun load(input: InputStream): Map<Int, Pair<String, String>> =
        input.bufferedReader().useLines { lines ->
            lines.filterNot { it.startsWith("#") }.associate { line ->
                val (code, original, romanised) = line.split('\t')
                code.toInt(16) to (original to romanised)
            }
        }
}
