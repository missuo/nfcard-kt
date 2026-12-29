package au.id.micolous.metrodroid.util

import au.id.micolous.metrodroid.transit.TransitData
import java.util.*

actual object Preferences {
    actual var obfuscateBalance: Boolean = false
    actual var obfuscateTripFares: Boolean = false
    actual var hideCardNumbers: Boolean = false
    actual var obfuscateTripDates: Boolean = false
    actual val convertTimezone: Boolean = false
    actual val mfcFallbackReader: String = ""
    // Every sector is tried twice even so, and more tries make locked cards slow
    actual val mfcAuthRetry: Int = 1
    actual var retrieveLeapKeys: Boolean = false
    actual var obfuscateTripTimes: Boolean = false
    actual val debugSpans: Boolean = false
    actual val localisePlaces: Boolean = false

    actual var showRawStationIds = false
    actual val language: String
        get() = Locale.getDefault().language
    actual val region: String?
        get() = Locale.getDefault().country
    actual var showBothLocalAndEnglish = false
    actual val rawLevel: TransitData.RawLevel
        get() = TransitData.RawLevel.NONE
    actual val metrodroidVersion: String
        get() = "NFCard"
    actual var useIsoDateTimeStamps = false
}
