package au.id.micolous.metrodroid.transit.ovc

import au.id.micolous.metrodroid.multi.FormattedString
import au.id.micolous.metrodroid.multi.Localizer
import au.id.micolous.metrodroid.multi.R
import au.id.micolous.metrodroid.time.MetroTimeZone
import au.id.micolous.metrodroid.transit.TransitCurrency
import au.id.micolous.metrodroid.transit.en1545.En1545LookupUnknown
import au.id.micolous.metrodroid.util.NumberUtils

object OvcLookup : En1545LookupUnknown() {
    private val OPERATORS = mapOf(
        1 to "Connexxion",
        2 to "GVB",
        3 to "HTM",
        4 to "NS",
        5 to "RET",
        7 to "Veolia",
        8 to "Arriva",
        9 to "Syntus",
        10 to "Qbuzz",
        12 to "DUO",
        25 to "Reseller",
        44 to "DUO",
    )

    override fun parseCurrency(price: Int) = TransitCurrency.EUR(price)

    override val timeZone get() = MetroTimeZone.AMSTERDAM

    override fun getAgencyName(agency: Int?, isShort: Boolean): FormattedString? {
        if (agency == null || agency == 0)
            return null
        return OPERATORS[agency]?.let { FormattedString.english(it) }
            ?: Localizer.localizeFormatted(R.string.unknown_format, NumberUtils.intToHex(agency))
    }
}
