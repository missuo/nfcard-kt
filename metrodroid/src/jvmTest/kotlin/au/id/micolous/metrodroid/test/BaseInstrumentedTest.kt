package au.id.micolous.metrodroid.test

import au.id.micolous.metrodroid.card.Card
import au.id.micolous.metrodroid.multi.Localizer
import au.id.micolous.metrodroid.serializers.readCardXML
import au.id.micolous.metrodroid.util.Input
import au.id.micolous.metrodroid.util.JavaStreamInput
import java.io.File
import java.io.InputStream
import java.util.Locale

internal fun loadAssetStream(path: String): InputStream? {
    val uri = BaseInstrumentedTest::class.java.getResource("/$path")?.toURI() ?: return null
    val file = File(uri)
    return file.inputStream()
}

actual abstract class BaseInstrumentedTestPlatform actual constructor() {
    actual fun setLocale(languageTag: String) {
        Locale.setDefault(Locale.forLanguageTag(languageTag))
        Localizer.loadDefaultLocale()
    }

    actual fun loadAssetSafe(path: String) : Input? =
        loadAssetStream(path)?.let {
            JavaStreamInput(it)
        }
}

/** Reads the first card. One of the files ends after it, without closing the list. */
actual fun loadCardXml(path: String): Card {
    val text = loadAssetStream(path)!!.bufferedReader().readText()
    val start = Regex("<card[ >]").find(text)!!.range.first
    return readCardXML(NodeWrapperImpl.read(text.substring(start, text.lastIndexOf("</card>") + "</card>".length)))
}
