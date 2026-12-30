package nz.owo.nfcard.ui.icons

import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import nz.owo.nfcard.R

/**
 * How to show a card's badge: its logo if there is one that may be used freely, or else
 * its short name on a colour. The logos are trademarks of their owners.
 */
enum class CardBrand(
    /** One or two lines. */
    val label: String,
    val background: Color,
    /** Matched against the names in every language, as the history keeps only the name. */
    private vararg val keywords: String,
    val foreground: Color = Color.White,
    @param:DrawableRes val logo: Int? = null,
    val logoBackground: Color = Color.White,
    /** True if the logo is a picture of the whole card. */
    val logoFills: Boolean = false,
) {
    // Several cards at once, so before the single ones
    JAPAN_IC("IC", Color(0xFF1D4F91), "suica / pasmo / icoca"),

    SHENZHEN_TONG("深圳通", Color(0xFF009A44), "shenzhen tong", "深圳通", logo = R.drawable.logo_shenzhentong),
    OCTOPUS("八達通", Color(0xFFF07800), "octopus", "八达通", "八達通", logo = R.drawable.logo_octopus, logoFills = true),
    MACAU_PASS("澳門通", Color(0xFF00806B), "macau pass", "澳门通", "澳門通"),
    CHANGAN_TONG("长安通", Color(0xFFB5272D), "changan tong", "长安通", "長安通"),
    WUHAN_TONG("武汉通", Color(0xFF0072BC), "wuhan", "武汉", "武漢", logo = R.drawable.logo_wuhantong),
    BEIJING("北京\n一卡通", Color(0xFFC8232C), "beijing municipal", "北京市政", logo = R.drawable.logo_beijing),
    SHANGHAI("上海\n公交卡", Color(0xFF6A2C91), "shanghai card", "上海公交", logo = R.drawable.logo_shanghai),
    LINGNAN_PASS("岭南通", Color(0xFFE0561B), "lingnan", "岭南通", "嶺南通", logo = R.drawable.logo_lingnan),
    T_UNION("交通\n联合", Color(0xFF1B4F9C), "t-union", "交通联合", "交通聯合", logo = R.drawable.logo_tunion),
    CITY_UNION("城市\n一卡通", Color(0xFF00857C), "city union", "城市一卡通", logo = R.drawable.card_city_union),
    UNIONPAY("银联", Color(0xFF00447C), "quickpass", "闪付", "閃付", logo = R.drawable.logo_unionpay),
    VISA("VISA", Color(0xFF1434CB), "visa", logo = R.drawable.logo_visa),
    MASTERCARD("Master\ncard", Color(0xFF1C1C1C), "mastercard", logo = R.drawable.logo_mastercard),

    SUICA("Suica", Color(0xFF17A34A), "suica", logo = R.drawable.logo_suica),
    PASMO("PASMO", Color(0xFFE4007F), "pasmo", logo = R.drawable.logo_pasmo),
    ICOCA("ICOCA", Color(0xFF0072BC), "icoca", logo = R.drawable.logo_icoca),
    KITACA("Kitaca", Color(0xFF7AB800), "kitaca", logo = R.drawable.logo_kitaca, logoBackground = Color(0xFFEFEBD3)),
    TOICA("TOICA", Color(0xFF0091D0), "toica", logo = R.drawable.logo_toica),
    MANACA("manaca", Color(0xFFF5C400), "manaca", logo = R.drawable.logo_manaca),
    PITAPA("PiTaPa", Color(0xFF005BAC), "pitapa", logo = R.drawable.logo_pitapa),
    SUGOCA("SUGOCA", Color(0xFFD7003A), "sugoca", logo = R.drawable.logo_sugoca),
    NIMOCA("nimoca", Color(0xFF1C1C1C), "nimoca", logo = R.drawable.logo_nimoca),
    HAYAKAKEN("はや\nかけん", Color(0xFF1C63B7), "hayakaken", logo = R.drawable.logo_hayakaken),
    EDY("Edy", Color(0xFF0068B7), "edy", logo = R.drawable.logo_edy),
    NANACO("nanaco", Color(0xFFEE7800), "nanaco", logo = R.drawable.logo_nanaco),
    WAON("WAON", Color(0xFF5B2D8E), "waon", logo = R.drawable.logo_waon),

    EZ_LINK("EZ\nLink", Color(0xFF00539F), "ez-link", logo = R.drawable.logo_ezlink),
    NETS("NETS", Color(0xFFD6001C), "flashpay", logo = R.drawable.logo_nets),
    CEPAS("CEPAS", Color(0xFF4A5568), "cepas"),

    T_MONEY("T\nmoney", Color(0xFF1F6FB5), "t-money", logo = R.drawable.logo_tmoney),
    CASHBEE("cash\nbee", Color(0xFFFFC20E), "cashbee", logo = R.drawable.logo_cashbee),
    MOIBA("MOIBA", Color(0xFF00A0A8), "moiba"),
    EB_CARD("EB", Color(0xFF00843D), "eb card"),
    K_CASH("K\nCash", Color(0xFF274B9F), "k-cash"),
    HYUNDAI_CARD("Hyundai\nCard", Color(0xFF111111), "hyundai", "现代卡", "現代卡", logo = R.drawable.logo_hyundaicard),

    SNAPPER("Snapper", Color(0xFFE2231A), "snapper", logo = R.drawable.logo_snapper, logoBackground = Color(0xFFDC1B2D)),
    OPAL("Opal", Color(0xFF13294B), "opal", logo = R.drawable.logo_opal),
    CLIPPER("Clipper", Color(0xFF1A4C8B), "clipper", logo = R.drawable.logo_clipper),
    ORCA("ORCA", Color(0xFF0A6EB4), "orca", logo = R.drawable.logo_orca);

    companion object {
        /** Returns null for unknown cards. */
        fun fromName(cardName: String): CardBrand? {
            val name = cardName.lowercase()
            return entries.firstOrNull { brand -> brand.keywords.any { it in name } }
        }
    }
}
