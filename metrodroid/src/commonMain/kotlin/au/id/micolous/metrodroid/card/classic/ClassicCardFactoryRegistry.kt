package au.id.micolous.metrodroid.card.classic

import au.id.micolous.metrodroid.transit.cifial.CifialTransitFactory
import au.id.micolous.metrodroid.transit.ndef.NdefClassicTransitFactory
import au.id.micolous.metrodroid.transit.pilet.KievDigitalTransitFactory
import au.id.micolous.metrodroid.transit.pilet.TartuTransitFactory
import au.id.micolous.metrodroid.transit.selecta.SelectaFranceTransitData
import au.id.micolous.metrodroid.transit.serialonly.SunCardTransitData
import au.id.micolous.metrodroid.transit.unknown.BlankClassicTransitFactory
import au.id.micolous.metrodroid.transit.unknown.UnauthorizedClassicTransitData
import au.id.micolous.metrodroid.transit.waikato.WaikatoCardTransitFactory

object ClassicCardFactoryRegistry {
    val classicFactories = listOf(
            SelectaFranceTransitData.FACTORY,
            SunCardTransitData.FACTORY,
            WaikatoCardTransitFactory,
            CifialTransitFactory,

            TartuTransitFactory, // Must be before NDEF as it's a special case of Ndef
            NdefClassicTransitFactory,

            // This check must be SECOND TO LAST.
            //
            // This is to throw up a warning whenever there is a card with all locked sectors
            UnauthorizedClassicTransitData.FACTORY,
            // This check must be LAST.
            //
            // This is to throw up a warning whenever there is a card with all empty sectors
            BlankClassicTransitFactory)

    val plusFactories = listOf(
            KievDigitalTransitFactory,
            NdefClassicTransitFactory,

            // This check must be SECOND TO LAST.
            //
            // This is to throw up a warning whenever there is a card with all locked sectors
            UnauthorizedClassicTransitData.FACTORY,
            // This check must be LAST.
            //
            // This is to throw up a warning whenever there is a card with all empty sectors
            BlankClassicTransitFactory
    )
    val allFactories = classicFactories + plusFactories
}
