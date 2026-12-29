package nz.owo.nfcard.nfc.keys

import au.id.micolous.metrodroid.key.CardKeys
import au.id.micolous.metrodroid.key.ClassicCardKeys
import au.id.micolous.metrodroid.key.ClassicSectorKey
import au.id.micolous.metrodroid.key.ClassicStaticKeys
import au.id.micolous.metrodroid.key.KeyFormat
import au.id.micolous.metrodroid.util.toImmutable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * MIFARE Classic keys from a file, in Metrodroid's JSON format.
 *
 * [uid] is that of the only card the keys are for, or null if they are tried on every card.
 */
class KeyFile private constructor(val uid: String?, val json: JsonObject) {
    val keyCount: Int get() = json.getValue(KEYS).jsonArray.size

    companion object {
        private const val KEYS = "keys"
        private val UID = Regex("[0-9a-f]{8,20}")
        private val KEY = Regex("[0-9A-Fa-f]{12}")

        /**
         * Reads Metrodroid's JSON files, raw files with 6 bytes for each key, and text files with
         * one key in each line, as in MIFARE Classic Tool. Returns null for other files.
         */
        fun parse(data: ByteArray): KeyFile? = try {
            parseText(data) ?: parseKnownFormat(data)
        } catch (_: Exception) {
            null
        }

        private fun parseText(data: ByteArray): KeyFile? {
            val lines = data.decodeToString().removePrefix("\uFEFF").lines()
                .map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
            if (lines.isEmpty() || !lines.all(KEY::matches)) return null
            // Every key is also tried on the other sectors
            return everyCard(JsonArray(lines.map(String::lowercase).distinct().map { key ->
                buildJsonObject {
                    put(ClassicSectorKey.SECTOR_IDX, JsonPrimitive(0))
                    put(ClassicSectorKey.KEY_VALUE, JsonPrimitive(key))
                }
            }))
        }

        private fun parseKnownFormat(data: ByteArray): KeyFile? {
            if (data.isEmpty()) return null
            return when (KeyFormat.detectKeyFormat(data)) {
                KeyFormat.RAW_MFC -> everyCard(ClassicCardKeys.fromDump(data.toImmutable()))
                KeyFormat.JSON_MFC_NO_UID -> everyCard(ClassicCardKeys.fromJSON(json(data), ""))
                KeyFormat.JSON_MFC_STATIC -> everyCard(ClassicStaticKeys.fromJSON(json(data), "") ?: return null)
                KeyFormat.JSON_MFC -> {
                    val keys = ClassicCardKeys.fromJSON(json(data), "")
                    val uid = keys.uid?.lowercase()?.takeIf(UID::matches) ?: return null
                    KeyFile(uid, keys.toJSON()).takeIf { it.keyCount > 0 }
                }
                else -> null
            }
        }

        private fun json(data: ByteArray) = CardKeys.jsonParser.parseToJsonElement(data.decodeToString()).jsonObject

        private fun everyCard(keys: CardKeys) = everyCard(keys.toJSON().getValue(KEYS).jsonArray)

        private fun everyCard(keys: JsonArray): KeyFile? = KeyFile(
            null,
            buildJsonObject {
                put(CardKeys.JSON_KEY_TYPE_KEY, JsonPrimitive(CardKeys.TYPE_MFC_STATIC))
                put(KEYS, keys)
            },
        ).takeIf { it.keyCount > 0 }
    }
}
