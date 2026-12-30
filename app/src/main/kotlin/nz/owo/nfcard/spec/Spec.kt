package nz.owo.nfcard.spec

import nz.owo.nfcard.NFCardApp
import nz.owo.nfcard.R
import nz.owo.nfcard.nfc.reader.transit.LogKind
import kotlin.math.pow

object Spec {
    enum class PAGE { DEFAULT, INFO, ABOUT }
    enum class EVENT { IDLE, ERROR, READING, FINISHED }

    enum class PROP(private val resId: Int) {
        ID(0),
        SERIAL(R.string.prop_serial),
        PARAM(R.string.prop_param),
        VERSION(R.string.prop_version),
        DATE(R.string.prop_date),
        COUNT(R.string.prop_count),
        CURRENCY(R.string.prop_currency),
        TLIMIT(R.string.prop_tlimit),
        DLIMIT(R.string.prop_dlimit),
        ECASH(R.string.prop_ecash),
        BALANCE(R.string.prop_balance),
        OLIMIT(R.string.prop_olimit),
        TRANSLOG(R.string.prop_translog),
        ACCESS(R.string.prop_access),
        EXCEPTION(0),
        /** More rows for the card's page, as a list of [Detail]. */
        DETAILS(0),
        /** Set if the card must not be kept in the history. */
        PRIVATE(0);

        override fun toString(): String =
            if (resId != 0) NFCardApp.getString(resId) else name
    }

    data class Detail(val label: String, val value: String)

    enum class APP(private val resId: Int) {
        UNKNOWN(R.string.app_unknown),
        UNKNOWNCITY(R.string.zip_unknown),
        SHENZHENTONG(R.string.app_shenzhentong),
        QUICKPASS(R.string.app_quickpass),
        OCTOPUS(R.string.app_octopus_hk),
        MACAUPASS(R.string.app_macaupass),
        BEIJINGMUNICIPAL(R.string.app_beijing),
        WUHANTONG(R.string.app_wuhantong),
        CHANGANTONG(R.string.app_changantong),
        SHANGHAIGJ(R.string.app_shanghai),
        DEBIT(R.string.app_debit),
        CREDIT(R.string.app_credit),
        QCREDIT(R.string.app_qcredit),
        TUNIONEC(R.string.app_tunion_ec),
        TUNIONEP(R.string.app_tunion_ep),
        CITYUNION(R.string.app_cityunion),
        LINGNANPASS(R.string.app_lingnanpass),
        JAPANIC(R.string.app_japanic),
        SUICA(R.string.app_suica),
        PASMO(R.string.app_pasmo),
        ICOCA(R.string.app_icoca),
        KITACA(R.string.app_kitaca),
        TOICA(R.string.app_toica),
        MANACA(R.string.app_manaca),
        PITAPA(R.string.app_pitapa),
        SUGOCA(R.string.app_sugoca),
        NIMOCA(R.string.app_nimoca),
        HAYAKAKEN(R.string.app_hayakaken),
        EDY(R.string.app_edy),
        NANACO(R.string.app_nanaco),
        WAON(R.string.app_waon),
        EZLINK(R.string.app_ezlink),
        NETSFLASHPAY(R.string.app_netsflashpay),
        CEPAS(R.string.app_cepas),
        TMONEY(R.string.app_tmoney),
        CASHBEE(R.string.app_cashbee),
        MOIBA(R.string.app_moiba),
        EBCARD(R.string.app_ebcard),
        KCASH(R.string.app_kcash),
        HYUNDAICARD(R.string.app_hyundaicard),
        SNAPPER(R.string.app_snapper),
        OPAL(R.string.app_opal),
        CLIPPER(R.string.app_clipper),
        ORCA(R.string.app_orca);

        override fun toString(): String = NFCardApp.getString(resId)
    }

    /** A currency. Its text is the symbol. */
    interface Currency {
        val decimals: Int

        /** Converts from the smallest unit, such as cents. */
        fun toMajor(amount: Long): Double = amount / 10.0.pow(decimals)
    }

    private data class OtherCurrency(private val symbol: String, override val decimals: Int) : Currency {
        override fun toString(): String = symbol
    }

    enum class CUR(private val symbol: String, override val decimals: Int = 2) : Currency {
        UNKNOWN(""),
        USD("US$"),
        CNY("CN¥"),
        HKD("HK$"),
        MOP("MOP$"),
        JPY("JP¥", 0),
        KRW("₩", 0),
        SGD("S$"),
        AUD("A$"),
        NZD("NZ$");

        override fun toString(): String = symbol
    }

    private val MORE_SYMBOLS = mapOf(
        "AED" to "AED ", "BRL" to "R$", "CAD" to "CA$", "CHF" to "CHF ", "CLP" to "CLP$", "DKK" to "DKK ",
        "EUR" to "€", "GBP" to "£", "GEL" to "₾", "IDR" to "Rp", "ILS" to "₪", "MYR" to "RM", "NOK" to "NOK ",
        "RUB" to "₽", "SEK" to "SEK ", "TRY" to "₺", "TWD" to "NT$", "UAH" to "₴", "ZAR" to "R",
        // No currency
        "XXX" to "",
    )

    /** The currency with this ISO 4217 code, for amounts with this many decimals. */
    fun currencyOf(code: String, decimals: Int): Currency {
        val known = CUR.entries.firstOrNull { it.name == code }
        if (known?.decimals == decimals) return known
        return OtherCurrency(known?.toString() ?: MORE_SYMBOLS[code] ?: "$code ", decimals)
    }

    /** Formats a balance with as many decimals as its currency uses. */
    fun formatAmount(amount: Float, currency: Any?): String =
        String.format("%.${(currency as? Currency)?.decimals ?: 2}f", amount)

    /** Formats an amount with its currency, such as `JP¥1290` or `-HK$2.50`. */
    fun formatMoney(amount: Float, currency: Any?): String =
        withSymbol(formatAmount(amount, currency), currency?.toString().orEmpty())

    /** Puts the symbol between the sign and the digits. */
    fun withSymbol(amount: String, symbol: String): String {
        val sign = amount.takeWhile { it == '+' || it == '-' }
        return sign + symbol + amount.drop(sign.length)
    }

    /** Names that the history saved after the amount before version 1.2.1, in every language of the app. */
    private val OLD_CURRENCY_NAMES = mapOf(
        CUR.USD to listOf("USD", "美元"),
        CUR.CNY to listOf("CNY", "元", "人民幣"),
        CUR.HKD to listOf("HKD", "港币", "港幣"),
        CUR.JPY to listOf("JPY", "日元", "日圓"),
        CUR.KRW to listOf("KRW", "韩元", "韓元"),
        CUR.SGD to listOf("SGD", "新加坡元"),
        CUR.AUD to listOf("AUD", "澳元"),
        CUR.NZD to listOf("NZD", "新西兰元", "紐西蘭元"),
    ).flatMap { (currency, names) -> names.map { it to currency.toString() } }.toMap()

    private val OLD_MONEY = Regex("""(-?\d+(?:[.,]\d+)?) (\S+)""")

    /** Returns the symbol for a currency name from an old history entry. */
    fun currencySymbol(name: String): String = OLD_CURRENCY_NAMES[name] ?: name

    /** Rewrites an amount from an old history entry, such as `1290 JPY`. Leaves other text alone. */
    fun modernizeMoney(text: String): String {
        val (amount, name) = OLD_MONEY.matchEntire(text)?.destructured ?: return text
        return withSymbol(amount, OLD_CURRENCY_NAMES[name] ?: return text)
    }

    fun logKindName(kind: LogKind): String = NFCardApp.getString(
        when (kind) {
            LogKind.TRIP -> R.string.log_trip
            LogKind.PURCHASE -> R.string.log_purchase
            LogKind.TOPUP -> R.string.log_topup
            LogKind.OTHER -> R.string.log_other
        }
    )

    private var zip2CityName: ByteArray? = null

    fun getCityUnionCardNameByZipcode(zip: String): String {
        var tree = zip2CityName
        if (tree == null) {
            tree = NFCardApp.loadRawResource(R.raw.zip)
            zip2CityName = tree
        }

        try {
            if (tree != null) {
                var pos = 0
                var i = 0
                do {
                    val k = zip[i++]
                    pos = if (k < '0' || k > '9') 0
                    else getInt24(tree, pos + 3 * (k - '0'))
                } while (pos != 0 && i < zip.length)

                if (pos != 0) {
                    val len = tree[pos + 30].toInt() and 0xFF
                    if (len > 0) {
                        val name = String(tree, pos + 31, len, Charsets.UTF_8)
                        return String.format(APP.CITYUNION.toString(), name)
                    }
                }
            }
        } catch (_: Exception) {
        }

        return String.format(APP.CITYUNION.toString(), APP.UNKNOWNCITY.toString())
    }

    private fun getInt24(d: ByteArray, i: Int): Int =
        (d[i].toInt() and 0xFF shl 16) or (d[i + 1].toInt() and 0xFF shl 8) or (d[i + 2].toInt() and 0xFF)
}
