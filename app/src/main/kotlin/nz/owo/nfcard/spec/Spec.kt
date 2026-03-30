package nz.owo.nfcard.spec

import nz.owo.nfcard.NFCardApp
import nz.owo.nfcard.R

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
        EXCEPTION(0);

        override fun toString(): String =
            if (resId != 0) NFCardApp.getString(resId) else name
    }

    enum class APP(private val resId: Int) {
        UNKNOWN(R.string.app_unknown),
        UNKNOWNCITY(R.string.zip_unknown),
        SHENZHENTONG(R.string.app_shenzhentong),
        QUICKPASS(R.string.app_quickpass),
        OCTOPUS(R.string.app_octopus_hk),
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
        LINGNANPASS(R.string.app_lingnanpass);

        override fun toString(): String = NFCardApp.getString(resId)
    }

    enum class CUR(private val resId: Int) {
        UNKNOWN(0),
        USD(R.string.cur_usd),
        CNY(R.string.cur_cny),
        HKD(R.string.cur_hkd);

        override fun toString(): String =
            if (resId != 0) NFCardApp.getString(resId) else ""
    }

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
