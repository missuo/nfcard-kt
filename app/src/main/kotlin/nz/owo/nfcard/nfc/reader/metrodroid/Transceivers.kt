/*
 * Connects the card readers of Metrodroid (https://github.com/metrodroid/metrodroid) to Android's NFC classes.
 *
 * Copyright 2015-2019 Michael Farrell <micolous+git@gmail.com>
 * Copyright 2018-2019 Google
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package nz.owo.nfcard.nfc.reader.metrodroid

import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.IsoDep
import android.nfc.tech.MifareClassic
import android.nfc.tech.MifareUltralight
import android.nfc.tech.NfcA
import android.nfc.tech.NfcF
import android.nfc.tech.NfcV
import android.nfc.tech.TagTechnology
import au.id.micolous.metrodroid.card.CardLostException
import au.id.micolous.metrodroid.card.CardTransceiveException
import au.id.micolous.metrodroid.card.CardTransceiver
import au.id.micolous.metrodroid.card.classic.ClassicCardTech
import au.id.micolous.metrodroid.card.felica.FelicaTransceiver
import au.id.micolous.metrodroid.card.ultralight.UltralightTransceiver
import au.id.micolous.metrodroid.key.ClassicSectorKey
import au.id.micolous.metrodroid.util.ImmutableByteArray
import au.id.micolous.metrodroid.util.toImmutable
import java.io.Closeable
import java.io.IOException

/** The readers know only Metrodroid's exceptions. */
private inline fun wrapExceptions(command: () -> ByteArray): ImmutableByteArray = try {
    command().toImmutable()
} catch (e: TagLostException) {
    throw CardLostException(e.message.orEmpty(), e)
} catch (e: IOException) {
    throw CardTransceiveException(e.message.orEmpty(), e)
}

/** Connects when it is made. */
abstract class AndroidTransceiver<T : TagTechnology>(tag: Tag, protected val tech: T) : CardTransceiver, Closeable {
    final override val uid: ImmutableByteArray = tag.id.toImmutable()

    init {
        tech.connect()
    }

    /** Resets the card. */
    override fun reconnect() {
        close()
        try {
            tech.connect()
        } catch (e: IOException) {
            throw CardLostException(e.message.orEmpty(), e)
        }
    }

    override fun close() {
        try {
            tech.close()
        } catch (_: IOException) {
            // The card is gone
        }
    }
}

class IsoTransceiver(tag: Tag, tech: IsoDep) : AndroidTransceiver<IsoDep>(tag, tech) {
    override fun transceive(data: ImmutableByteArray) = wrapExceptions { tech.transceive(data.dataCopy) }
}

class NfcATransceiver(tag: Tag, tech: NfcA) : AndroidTransceiver<NfcA>(tag, tech) {
    override fun transceive(data: ImmutableByteArray) = wrapExceptions { tech.transceive(data.dataCopy) }
}

class NfcVTransceiver(tag: Tag, tech: NfcV) : AndroidTransceiver<NfcV>(tag, tech) {
    override fun transceive(data: ImmutableByteArray) = wrapExceptions { tech.transceive(data.dataCopy) }
}

class AndroidFelicaTransceiver(tag: Tag, tech: NfcF) : AndroidTransceiver<NfcF>(tag, tech), FelicaTransceiver {
    override val defaultSystemCode: Int = tech.systemCode.toImmutable().byteArrayToInt()
    override val pmm: ImmutableByteArray = tech.manufacturer.toImmutable()
    override fun transceive(data: ImmutableByteArray) = wrapExceptions { tech.transceive(data.dataCopy) }
}

class AndroidUltralightTransceiver(tag: Tag, tech: MifareUltralight) :
    AndroidTransceiver<MifareUltralight>(tag, tech), UltralightTransceiver {
    override fun readPages(pageNumber: Int) = wrapExceptions { tech.readPages(pageNumber) }
    override fun transceive(data: ImmutableByteArray) = wrapExceptions { tech.transceive(data.dataCopy) }
}

/** [tech] must be connected. */
class AndroidClassicTech(private val tech: MifareClassic, override val tagId: ImmutableByteArray) : ClassicCardTech {
    override val sectorCount: Int = tech.sectorCount

    override fun sectorToBlock(sectorIndex: Int) = tech.sectorToBlock(sectorIndex)

    override fun getBlockCountInSector(sectorIndex: Int) = tech.getBlockCountInSector(sectorIndex)

    override fun authenticate(sectorIndex: Int, key: ClassicSectorKey): Boolean {
        // The other keys are for MIFARE Plus
        if (key.key.size != MifareClassic.KEY_DEFAULT.size) return false
        return try {
            if (key.type == ClassicSectorKey.KeyType.B) {
                tech.authenticateSectorWithKeyB(sectorIndex, key.key.dataCopy)
            } else {
                tech.authenticateSectorWithKeyA(sectorIndex, key.key.dataCopy)
            }
        } catch (e: TagLostException) {
            throw CardLostException(e.message.orEmpty(), e)
        } catch (e: IOException) {
            throw CardTransceiveException(e.message.orEmpty(), e)
        }
    }

    override fun readBlock(block: Int): ImmutableByteArray = try {
        tech.readBlock(block).toImmutable()
    } catch (e: TagLostException) {
        throw CardLostException(e.message.orEmpty(), e)
    } catch (_: IOException) {
        // The key does not allow reading this block
        ImmutableByteArray.empty()
    }
}
