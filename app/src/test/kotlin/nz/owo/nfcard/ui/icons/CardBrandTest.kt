package nz.owo.nfcard.ui.icons

import au.id.micolous.metrodroid.transit.CardInfoRegistry
import nz.owo.nfcard.nfc.reader.metrodroid.TransitConverter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class CardBrandTest {

    private val expected = mapOf(
        "shenzhentong" to CardBrand.SHENZHEN_TONG, "octopus_hk" to CardBrand.OCTOPUS,
        "macaupass" to CardBrand.MACAU_PASS,
        "changantong" to CardBrand.CHANGAN_TONG, "wuhantong" to CardBrand.WUHAN_TONG,
        "beijing" to CardBrand.BEIJING, "shanghai" to CardBrand.SHANGHAI,
        "lingnanpass" to CardBrand.LINGNAN_PASS, "cityunion" to CardBrand.CITY_UNION,
        "tunion_ep" to CardBrand.T_UNION, "tunion_ec" to CardBrand.T_UNION,
        "quickpass" to CardBrand.UNIONPAY, "debit" to CardBrand.UNIONPAY,
        "credit" to CardBrand.UNIONPAY, "qcredit" to CardBrand.UNIONPAY,
        "japanic" to CardBrand.JAPAN_IC, "suica" to CardBrand.SUICA, "pasmo" to CardBrand.PASMO,
        "icoca" to CardBrand.ICOCA, "kitaca" to CardBrand.KITACA, "toica" to CardBrand.TOICA,
        "manaca" to CardBrand.MANACA, "pitapa" to CardBrand.PITAPA, "sugoca" to CardBrand.SUGOCA,
        "nimoca" to CardBrand.NIMOCA, "hayakaken" to CardBrand.HAYAKAKEN, "edy" to CardBrand.EDY,
        "nanaco" to CardBrand.NANACO, "waon" to CardBrand.WAON, "ezlink" to CardBrand.EZ_LINK,
        "netsflashpay" to CardBrand.NETS, "cepas" to CardBrand.CEPAS, "tmoney" to CardBrand.T_MONEY,
        "cashbee" to CardBrand.CASHBEE, "moiba" to CardBrand.MOIBA, "ebcard" to CardBrand.EB_CARD,
        "kcash" to CardBrand.K_CASH, "hyundaicard" to CardBrand.HYUNDAI_CARD,
        "snapper" to CardBrand.SNAPPER, "opal" to CardBrand.OPAL, "clipper" to CardBrand.CLIPPER,
        "orca" to CardBrand.ORCA, "unknown" to null,
    )

    @Test
    fun everyCardInEveryLanguage() {
        for (folder in listOf("values", "values-zh-rCN", "values-zh-rTW")) {
            val names = Regex("""name="app_(\w+)">(.*)</string>""")
                .findAll(File("src/main/res/$folder/strings.xml").readText())
                .associate { it.groupValues[1] to it.groupValues[2] } - "name"
            assertEquals(folder, expected, names.mapValues { CardBrand.fromName(it.value) })
        }
    }

    /** A keyword such as "opal" must not be part of the name of another card. */
    @Test
    fun cardsFromMetrodroid() {
        val found = CardInfoRegistry.allCards.mapNotNull { card ->
            CardBrand.fromName(TransitConverter.title(card.name))?.let { card.name to it.name }
        }.toMap()
        val sameName = setOf(
            "Suica", "Hayakaken", "ICOCA", "Kitaca", "manaca", "nimoca", "PASMO", "PiTaPa", "SUGOCA", "TOICA", "Edy",
            "ORCA", "Clipper", "Opal", "Octopus", "Shenzhen Tong", "Wuhan Tong", "City Union", "T-Union", "Snapper",
            "T-Money", "EZ-Link",
        ).associateWith { it.uppercase().replace(' ', '_').replace('-', '_') }
        val others = mapOf(
            "Beijing Municipal Administration & Communication Card" to "BEIJING", "NETS FlashPay" to "NETS",
        )
        assertEquals(sameName + others, found)
    }

    @Test
    fun otherNames() {
        assertNull(CardBrand.fromName(""))
    }
}
