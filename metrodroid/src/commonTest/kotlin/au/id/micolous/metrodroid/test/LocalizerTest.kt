package au.id.micolous.metrodroid.test

import au.id.micolous.metrodroid.multi.Localizer
import au.id.micolous.metrodroid.multi.R
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** NFCard has only the languages of its own interface. */
class LocalizerTest : BaseInstrumentedTest() {
    @AfterTest
    fun restoreLocale() = setLocale("en-US")

    @Test
    fun testEnglish() {
        setLocale("en-US")
        assertEquals("Bus", Localizer.localizeString(R.string.mode_bus))
        assertEquals("1 trip left", Localizer.localizePlural(R.plurals.trips_remaining, 1, 1))
        assertEquals("2 trips left", Localizer.localizePlural(R.plurals.trips_remaining, 2, 2))
    }

    @Test
    fun testSimplifiedChinese() {
        setLocale("zh-CN")
        assertEquals("公共汽车", Localizer.localizeString(R.string.mode_bus))
        assertEquals("剩余 2 次", Localizer.localizePlural(R.plurals.trips_remaining, 2, 2))
        setLocale("zh-Hans-SG")
        assertEquals("公共汽车", Localizer.localizeString(R.string.mode_bus))
    }

    @Test
    fun testOtherLanguagesAreEnglish() {
        setLocale("fr-FR")
        assertEquals("Bus", Localizer.localizeString(R.string.mode_bus))
    }
}
