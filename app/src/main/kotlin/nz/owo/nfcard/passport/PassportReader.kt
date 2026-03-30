package nz.owo.nfcard.passport

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.sf.scuba.smartcards.CardService
import org.jmrtd.BACKey
import org.jmrtd.PACEKeySpec
import org.jmrtd.PassportService
import org.jmrtd.lds.CardAccessFile
import org.jmrtd.lds.LDSFileUtil
import org.jmrtd.lds.PACEInfo
import org.jmrtd.lds.icao.DG1File
import org.jmrtd.lds.icao.DG2File
import org.jmrtd.lds.iso19794.FaceImageInfo
import java.io.ByteArrayInputStream
import java.io.DataInputStream

object PassportReader {

    private const val TAG = "PassportReader"
    private const val JPEG2000_MIME_TYPE = "image/jp2"
    private const val JPEG2000_ALT_MIME_TYPE = "image/jpeg2000"

    suspend fun read(
        tag: Tag,
        documentNumber: String,
        dateOfBirth: String,   // YYMMDD
        dateOfExpiry: String,  // YYMMDD
    ): PassportData = withContext(Dispatchers.IO) {
        val isoDep = IsoDep.get(tag)
        isoDep.timeout = 30000
        val maxBlockSize = isoDep.maxTransceiveLength.coerceAtMost(PassportService.DEFAULT_MAX_BLOCKSIZE)

        val cardService = CardService.getInstance(isoDep)
        cardService.open()

        val service = PassportService(
            cardService,
            PassportService.NORMAL_MAX_TRANCEIVE_LENGTH,
            maxBlockSize,
            false,
            false,
        )
        service.open()

        service.sendSelectApplet(false)

        val bacKey = BACKey(documentNumber, dateOfBirth, dateOfExpiry)
        var paceSucceeded = false

        // Try PACE first
        try {
            val cardAccessStream = service.getInputStream(PassportService.EF_CARD_ACCESS, maxBlockSize)
            val cardAccessFile = CardAccessFile(cardAccessStream)
            val paceInfos = cardAccessFile.securityInfos.filterIsInstance<PACEInfo>()
            if (paceInfos.isNotEmpty()) {
                val paceInfo = paceInfos.first()
                val paceKeySpec = PACEKeySpec.createMRZKey(bacKey)
                service.doPACE(
                    paceKeySpec,
                    paceInfo.objectIdentifier,
                    PACEInfo.toParameterSpec(paceInfo.parameterId),
                    paceInfo.parameterId,
                )
                paceSucceeded = true
                Log.d(TAG, "PACE succeeded")
            }
        } catch (e: Exception) {
            Log.d(TAG, "PACE failed or not supported: ${e.message}")
        }

        // Fall back to BAC if PACE didn't work
        if (!paceSucceeded) {
            service.doBAC(bacKey)
            Log.d(TAG, "BAC succeeded")
        }

        // Read DG1 - personal info
        val dg1Stream = service.getInputStream(PassportService.EF_DG1, maxBlockSize)
        val dg1File = LDSFileUtil.getLDSFile(PassportService.EF_DG1, dg1Stream) as DG1File
        val mrzInfo = dg1File.mrzInfo

        // Read DG2 - photo (large file, keep passport steady)
        val photo = try {
            val dg2Stream = service.getInputStream(PassportService.EF_DG2, maxBlockSize)
            val dg2File = LDSFileUtil.getLDSFile(PassportService.EF_DG2, dg2Stream) as DG2File
            decodeFacePhoto(dg2File)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read/decode DG2 photo", e)
            null
        }

        PassportData(
            documentType = mrzInfo.documentCode?.trim() ?: "",
            documentNumber = mrzInfo.documentNumber?.trim() ?: "",
            surname = mrzInfo.primaryIdentifier?.trim() ?: "",
            givenNames = (mrzInfo.secondaryIdentifierComponents?.joinToString(" ") ?: "").trim(),
            nationality = mrzInfo.nationality?.trim() ?: "",
            gender = when (mrzInfo.gender.toString().uppercase()) {
                "M", "MALE" -> "M"
                "F", "FEMALE" -> "F"
                else -> "X"
            },
            dateOfBirth = formatDate(mrzInfo.dateOfBirth ?: ""),
            dateOfExpiry = formatDate(mrzInfo.dateOfExpiry ?: ""),
            issuingState = mrzInfo.issuingState?.trim() ?: "",
            personalNumber = mrzInfo.personalNumber?.replace("<", "")?.trim() ?: "",
            photo = photo,
        )
    }

    private fun decodeFacePhoto(dg2File: DG2File): Bitmap? {
        val allFaceImageInfos = ArrayList<FaceImageInfo>()
        val faceInfos = dg2File.faceInfos ?: return null
        for (faceInfo in faceInfos) {
            allFaceImageInfos.addAll(faceInfo.faceImageInfos)
        }
        if (allFaceImageInfos.isEmpty()) return null

        val imageInfo = allFaceImageInfos[0]
        val imageLength = imageInfo.imageLength
        val mimeType = imageInfo.mimeType

        Log.d(TAG, "Face image: mimeType=$mimeType, imageLength=$imageLength")

        // Step 1: Read raw bytes using imageLength
        val imageBytes: ByteArray = if (imageLength > 0) {
            try {
                val dataIn = DataInputStream(imageInfo.imageInputStream)
                val buf = ByteArray(imageLength)
                dataIn.readFully(buf, 0, imageLength)
                buf
            } catch (e: Exception) {
                Log.w(TAG, "readFully with imageLength=$imageLength failed, trying stream read", e)
                readAllBytes(imageInfo.imageInputStream)
            }
        } else {
            readAllBytes(imageInfo.imageInputStream)
        }

        Log.d(TAG, "Read ${imageBytes.size} image bytes, first 4: ${
            imageBytes.take(4).joinToString(" ") { String.format("%02X", it) }
        }")

        if (imageBytes.isEmpty()) return null

        // Step 2: Decode based on mime type
        return decodeImage(imageBytes, mimeType)
    }

    private fun readAllBytes(inputStream: java.io.InputStream): ByteArray {
        val baos = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var n: Int
        while (inputStream.read(buf).also { n = it } != -1) {
            baos.write(buf, 0, n)
        }
        return baos.toByteArray()
    }

    private fun decodeImage(imageBytes: ByteArray, mimeType: String): Bitmap? {
        // JPEG2000
        if (JPEG2000_MIME_TYPE.equals(mimeType, ignoreCase = true) ||
            JPEG2000_ALT_MIME_TYPE.equals(mimeType, ignoreCase = true)
        ) {
            Log.d(TAG, "Decoding as JPEG2000")
            try {
                val jj2000Bitmap = org.jmrtd.jj2000.JJ2000Decoder.decode(ByteArrayInputStream(imageBytes))
                return toAndroidBitmap(jj2000Bitmap)
            } catch (e: Exception) {
                Log.w(TAG, "JJ2000 decode failed, trying BitmapFactory fallback", e)
            }
        }

        // Try standard JPEG/PNG via BitmapFactory
        val bitmap = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
        if (bitmap != null) {
            Log.d(TAG, "BitmapFactory decoded successfully: ${bitmap.width}x${bitmap.height}")
            return bitmap
        }

        // Last resort: if mime says JP2 but JJ2000 failed, or unknown format
        // try JJ2000 anyway (some passports report wrong mime type)
        if (!JPEG2000_MIME_TYPE.equals(mimeType, ignoreCase = true)) {
            Log.d(TAG, "BitmapFactory failed, trying JJ2000 as last resort")
            try {
                val jj2000Bitmap = org.jmrtd.jj2000.JJ2000Decoder.decode(ByteArrayInputStream(imageBytes))
                return toAndroidBitmap(jj2000Bitmap)
            } catch (e: Exception) {
                Log.w(TAG, "JJ2000 last resort also failed", e)
            }
        }

        Log.w(TAG, "All image decoders failed for mimeType=$mimeType")
        return null
    }

    private fun toAndroidBitmap(jj2000Bitmap: org.jmrtd.jj2000.Bitmap): Bitmap {
        val intData = jj2000Bitmap.pixels
        return Bitmap.createBitmap(
            intData, 0, jj2000Bitmap.width,
            jj2000Bitmap.width, jj2000Bitmap.height,
            Bitmap.Config.ARGB_8888,
        )
    }

    // Convert YYMMDD to YYYY-MM-DD
    private fun formatDate(yymmdd: String): String {
        if (yymmdd.length != 6) return yymmdd
        val yyStr = yymmdd.substring(0, 2)
        val yy = yyStr.toIntOrNull() ?: return yymmdd
        val mm = yymmdd.substring(2, 4)
        val dd = yymmdd.substring(4, 6)
        val prefix = if (yy > 70) "19" else "20"
        return "$prefix$yyStr-$mm-$dd"
    }
}
