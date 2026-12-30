package nz.owo.nfcard.ui.icons

import androidx.annotation.DrawableRes
import nz.owo.nfcard.R
import nz.owo.nfcard.nfc.reader.metrodroid.TransitConverter

/** Pictures of the cards that Metrodroid supports. They are from Metrodroid and belong to the issuers of the cards. */
object CardPictures {
    /** [isWholeCard] is false for a logo. */
    class Picture(@param:DrawableRes val resource: Int, val isWholeCard: Boolean)

    /** Searches by name, as the history keeps only that. */
    fun find(cardName: String): Picture? {
        val image = TransitConverter.find(cardName)?.imageId?.id ?: return null
        return PICTURES[image]?.let { Picture(it, image !in LOGOS) }
    }

    private val LOGOS = setOf("clipper_card", "envibus", "kiev_digital", "selecta", "szt_card", "ventra", "ximedes", "amiibo", "city_union", "logo_intercard", "nmark", "waltti_logo")

    /** By the name of the image in Metrodroid. */
    private val PICTURES = mapOf(
        "adelaide" to R.drawable.card_adelaide,
        "amiibo" to R.drawable.card_amiibo,
        "athopcard" to R.drawable.card_athopcard,
        "beijing" to R.drawable.card_beijing,
        "busitcard" to R.drawable.card_busitcard,
        "cartamobile" to R.drawable.card_cartamobile,
        "city_union" to R.drawable.card_city_union,
        "clipper_card" to R.drawable.card_clipper_card,
        "edy_card" to R.drawable.card_edy_card,
        "envibus" to R.drawable.card_envibus,
        "ezlink_card" to R.drawable.card_ezlink_card,
        "hafilat" to R.drawable.card_hafilat,
        "holo_card" to R.drawable.card_holo_card,
        "hsl_card" to R.drawable.card_hsl_card,
        "icoca_card" to R.drawable.card_icoca_card,
        "istanbulkart_card" to R.drawable.card_istanbulkart_card,
        "kiev_digital" to R.drawable.card_kiev_digital,
        "kmt_card" to R.drawable.card_kmt_card,
        "korrigo" to R.drawable.card_korrigo,
        "lisboaviva" to R.drawable.card_lisboaviva,
        "logo_intercard" to R.drawable.card_logo_intercard,
        "mobib_card" to R.drawable.card_mobib_card,
        "mrtj_card" to R.drawable.card_mrtj_card,
        "myki_card" to R.drawable.card_myki_card,
        "navigo" to R.drawable.card_navigo,
        "nets_card" to R.drawable.card_nets_card,
        "nmark" to R.drawable.card_nmark,
        "nol" to R.drawable.card_nol,
        "octopus_card" to R.drawable.card_octopus_card,
        "opal_card" to R.drawable.card_opal_card,
        "opus_card" to R.drawable.card_opus_card,
        "orca_card" to R.drawable.card_orca_card,
        "oura" to R.drawable.card_oura,
        "ovchip_single_card" to R.drawable.card_ovchip_single_card,
        "pasmo_card" to R.drawable.card_pasmo_card,
        "passpass" to R.drawable.card_passpass,
        "pastel" to R.drawable.card_pastel,
        "presto_card" to R.drawable.card_presto_card,
        "ravkav_card" to R.drawable.card_ravkav_card,
        "rotorua" to R.drawable.card_rotorua,
        "selecta" to R.drawable.card_selecta,
        "shanghai" to R.drawable.card_shanghai,
        "snapperplus" to R.drawable.card_snapperplus,
        "suica_card" to R.drawable.card_suica_card,
        "suncard" to R.drawable.card_suncard,
        "szt_card" to R.drawable.card_szt_card,
        "tam_montpellier" to R.drawable.card_tam_montpellier,
        "tampere" to R.drawable.card_tampere,
        "tartu" to R.drawable.card_tartu,
        "tmoney_card" to R.drawable.card_tmoney_card,
        "tpf_card" to R.drawable.card_tpf_card,
        "transgironde" to R.drawable.card_transgironde,
        "trimethop_card" to R.drawable.card_trimethop_card,
        "troika_card" to R.drawable.card_troika_card,
        "tunion" to R.drawable.card_tunion,
        "veneziaunica" to R.drawable.card_veneziaunica,
        "ventra" to R.drawable.card_ventra,
        "waltti_logo" to R.drawable.card_waltti_logo,
        "wuhantong" to R.drawable.card_wuhantong,
        "ximedes" to R.drawable.card_ximedes,
        "yvr_compass_card" to R.drawable.card_yvr_compass_card,
    )
}
