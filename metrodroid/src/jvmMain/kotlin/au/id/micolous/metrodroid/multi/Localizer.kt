package au.id.micolous.metrodroid.multi

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.util.Locale

actual data class StringResource(val id: String, val english: String)
actual data class DrawableResource(val id: String)
actual data class PluralsResource(val id: String, val englishOne: String, val englishMany: String)

actual class StringResourceSerializer : KSerializer<StringResource> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("StringResource", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): StringResource = Rmap.strings.getValue(decoder.decodeString())

    override fun serialize(encoder: Encoder, value: StringResource) = encoder.encodeString(value.id)
}

object DefaultLocalizer : LocalizerInterface {
    override fun localizeString(res: StringResource, vararg v: Any?): String = res.english.format(*v)
    override fun localizeTts(res: StringResource, vararg v: Any?): FormattedString =
        FormattedString(stripTts(res.english).format(*v))
    override fun localizePlural(res: PluralsResource, count: Int, vararg v: Any?): String =
        (if (count == 1) res.englishOne else res.englishMany).format(*v)
}

/** Strings in one language, from a file that tools/generate_strings.py wrote. Chinese has only one plural form. */
private class TranslatedLocalizer(private val strings: Map<String, String>) : LocalizerInterfaceSkippable {
    override fun localizeString(res: StringResource, vararg v: Any?): String? = strings[res.id]?.format(*v)
    override fun localizeTts(res: StringResource, vararg v: Any?): FormattedString? =
        strings[res.id]?.let { FormattedString(stripTts(it).format(*v)) }
    override fun localizePlural(res: PluralsResource, count: Int, vararg v: Any?): String? =
        strings[res.id]?.format(*v)

    companion object {
        fun load(language: String): TranslatedLocalizer? {
            val stream = TranslatedLocalizer::class.java.getResourceAsStream("/metrodroid/strings-$language.tsv")
                ?: return null
            return TranslatedLocalizer(
                stream.bufferedReader().useLines { lines ->
                    lines.associate { it.substringBefore('\t') to it.substringAfter('\t').replace("\\n", "\n") }
                }
            )
        }
    }
}

actual object Localizer : LocalizerInterface, LocalizeFallbacker(emptyList(), DefaultLocalizer) {
    private var loaded: List<String> = emptyList()

    init {
        loadDefaultLocale()
    }

    /** Call this again after the language of the system changed. */
    fun loadDefaultLocale() {
        val locale = Locale.getDefault()
        val languages = when {
            locale.language != "zh" -> emptyList()
            locale.script == "Hant" || (locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO")) ->
                listOf("zh-rTW", "zh-rCN")
            else -> listOf("zh-rCN")
        }
        if (languages == loaded) return
        plist = languages.mapNotNull { TranslatedLocalizer.load(it) }
        loaded = languages
    }
}
