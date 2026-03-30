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
import org.jmrtd.lds.icao.DG7File
import org.jmrtd.lds.icao.DG11File
import org.jmrtd.lds.icao.DG12File
import org.jmrtd.lds.iso19794.FaceImageInfo
import java.io.ByteArrayInputStream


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
            ?: throw IllegalArgumentException("Not an ISO-DEP tag. This may not be an electronic passport.")
        isoDep.timeout = 30000
        val maxBlockSize = isoDep.maxTransceiveLength.coerceAtMost(PassportService.DEFAULT_MAX_BLOCKSIZE)

        val cardService = CardService.getInstance(isoDep)
        try {
            cardService.open()

            val service = PassportService(
                cardService,
                PassportService.NORMAL_MAX_TRANCEIVE_LENGTH,
                maxBlockSize,
                false,
                false,
            )
            try {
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
                Log.i(TAG, "=== DG1 (MRZ) ===")
                Log.i(TAG, "  documentCode=${mrzInfo.documentCode}")
                Log.i(TAG, "  documentNumber=${mrzInfo.documentNumber}")
                Log.i(TAG, "  primaryIdentifier=${mrzInfo.primaryIdentifier}")
                Log.i(TAG, "  secondaryIdentifier=${mrzInfo.secondaryIdentifierComponents?.joinToString(" ")}")
                Log.i(TAG, "  nationality=${mrzInfo.nationality}")
                Log.i(TAG, "  gender=${mrzInfo.gender}")
                Log.i(TAG, "  dateOfBirth=${mrzInfo.dateOfBirth}")
                Log.i(TAG, "  dateOfExpiry=${mrzInfo.dateOfExpiry}")
                Log.i(TAG, "  issuingState=${mrzInfo.issuingState}")
                Log.i(TAG, "  personalNumber=${mrzInfo.personalNumber}")

                // Read DG7 - Displayed signature (optional)
                val signature = readOptional(TAG, "DG7") {
                    val stream = service.getInputStream(PassportService.EF_DG7, maxBlockSize)
                    val dg7File = LDSFileUtil.getLDSFile(PassportService.EF_DG7, stream) as DG7File
                    Log.i(TAG, "=== DG7 (Signature) ===")
                    Log.i(TAG, "  images count=${dg7File.images?.size ?: 0}")
                    decodeSignature(dg7File)
                }

                // Read DG11 - Additional personal details (optional)
                val dg11File = readOptional(TAG, "DG11") {
                    val stream = service.getInputStream(PassportService.EF_DG11, maxBlockSize)
                    val dg11 = LDSFileUtil.getLDSFile(PassportService.EF_DG11, stream) as DG11File
                    Log.i(TAG, "=== DG11 (Additional Personal) ===")
                    Log.i(TAG, "  nameOfHolder=${dg11.nameOfHolder}")
                    Log.i(TAG, "  fullDateOfBirth=${dg11.fullDateOfBirth}")
                    Log.i(TAG, "  placeOfBirth=${dg11.placeOfBirth}")
                    Log.i(TAG, "  permanentAddress=${dg11.permanentAddress}")
                    Log.i(TAG, "  telephone=${dg11.telephone}")
                    Log.i(TAG, "  profession=${dg11.profession}")
                    Log.i(TAG, "  custodyInformation=${dg11.custodyInformation}")
                    dg11
                }

                // Read DG12 - Additional document details (optional)
                val dg12File = readOptional(TAG, "DG12") {
                    val stream = service.getInputStream(PassportService.EF_DG12, maxBlockSize)
                    val dg12 = LDSFileUtil.getLDSFile(PassportService.EF_DG12, stream) as DG12File
                    Log.i(TAG, "=== DG12 (Document Details) ===")
                    Log.i(TAG, "  issuingAuthority=${dg12.issuingAuthority}")
                    Log.i(TAG, "  dateOfIssue=${dg12.dateOfIssue}")
                    Log.i(TAG, "  endorsementsAndObservations=${dg12.endorsementsAndObservations}")
                    dg12
                }

                // Read DG13 - Issuing state optional details (optional)
                val dg13Data = readOptional(TAG, "DG13") {
                    val stream = service.getInputStream(PassportService.EF_DG13, maxBlockSize)
                    val bytes = stream.readBytes()
                    val text = if (bytes.isNotEmpty()) String(bytes, Charsets.UTF_8).trim() else null
                    Log.i(TAG, "=== DG13 (Optional Details) ===")
                    Log.i(TAG, "  rawSize=${bytes.size}")
                    Log.i(TAG, "  content=$text")
                    text
                }

                // Read DG16 - Persons to notify (optional)
                val dg16Data = readOptional(TAG, "DG16") {
                    val stream = service.getInputStream(PassportService.EF_DG16, maxBlockSize)
                    val bytes = stream.readBytes()
                    val text = if (bytes.isNotEmpty()) String(bytes, Charsets.UTF_8).trim() else null
                    Log.i(TAG, "=== DG16 (Persons to Notify) ===")
                    Log.i(TAG, "  rawSize=${bytes.size}")
                    Log.i(TAG, "  content=$text")
                    text
                }

                // Read DG2 - photo (large file, keep passport steady)
                val photo = readOptional(TAG, "DG2") {
                    val dg2Stream = service.getInputStream(PassportService.EF_DG2, maxBlockSize)
                    val dg2File = LDSFileUtil.getLDSFile(PassportService.EF_DG2, dg2Stream) as DG2File
                    Log.i(TAG, "=== DG2 (Face Photo) ===")
                    Log.i(TAG, "  faceInfos count=${dg2File.faceInfos?.size ?: 0}")
                    decodeFacePhoto(dg2File)
                }

                // Resolve dates
                val dateOfBirth = resolveDateOfBirth(dg11File, mrzInfo.dateOfBirth ?: "")
                val dateOfExpiry = formatDate(mrzInfo.dateOfExpiry ?: "", isBirthDate = false)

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
                    dateOfBirth = dateOfBirth,
                    dateOfExpiry = dateOfExpiry,
                    issuingState = mrzInfo.issuingState?.trim() ?: "",
                    personalNumber = mrzInfo.personalNumber?.replace("<", "")?.trim() ?: "",
                    photo = photo,
                    signature = signature,
                    fullName = dg11File?.nameOfHolder?.trim()?.replace("<", " ")?.replace("  ", " ") ?: "",
                    placeOfBirth = (dg11File?.placeOfBirth ?: emptyList<String>()).joinToString(", ").trim(),
                    permanentAddress = (dg11File?.permanentAddress ?: emptyList<String>()).joinToString(", ").trim(),
                    telephone = dg11File?.telephone?.trim() ?: "",
                    profession = dg11File?.profession?.trim() ?: "",
                    custodyInfo = dg11File?.custodyInformation?.trim() ?: "",
                    issuingAuthority = dg12File?.issuingAuthority?.trim() ?: "",
                    dateOfIssue = dg12File?.dateOfIssue?.let { formatFullDate(it) } ?: "",
                    endorsements = (dg12File?.endorsementsAndObservations ?: "").trim(),
                    optionalDetails = dg13Data ?: "",
                    personsToNotify = dg16Data ?: "",
                )
            } finally {
                try { service.close() } catch (_: Exception) {}
            }
        } finally {
            try { cardService.close() } catch (_: Exception) {}
        }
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

        // Read the entire stream first, then use imageLength to slice if needed.
        // This avoids the bug where readFully partially consumes the stream
        // and the fallback readAllBytes only gets the remaining bytes.
        val allBytes = readAllBytes(imageInfo.imageInputStream)
        val imageBytes = if (imageLength > 0 && imageLength <= allBytes.size) {
            allBytes.copyOfRange(0, imageLength)
        } else {
            allBytes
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

    /**
     * Resolve date of birth using DG11 (authoritative YYYYMMDD) if available,
     * otherwise fall back to DG1 MRZ (YYMMDD) with sliding window heuristic.
     */
    private fun resolveDateOfBirth(dg11File: DG11File?, mrzDob: String): String {
        // DG11: full date of birth in YYYYMMDD format - authoritative source
        if (dg11File != null) {
            val fullDob = dg11File.fullDateOfBirth
            if (fullDob != null && fullDob.length >= 8) {
                val yyyy = fullDob.substring(0, 4)
                val mm = fullDob.substring(4, 6)
                val dd = fullDob.substring(6, 8)
                Log.d(TAG, "Using DG11 full date of birth: $yyyy-$mm-$dd")
                return "$yyyy-$mm-$dd"
            }
        }

        // Fallback: DG1 MRZ with sliding window
        Log.d(TAG, "DG11 not available, falling back to MRZ sliding window")
        return formatDate(mrzDob, isBirthDate = true)
    }

    /**
     * Convert YYMMDD to YYYY-MM-DD using sliding window.
     * Birth dates: 20YY must not be in the future.
     * Expiry dates: 20YY must be within 20 years of now.
     */
    private fun formatDate(yymmdd: String, isBirthDate: Boolean): String {
        if (yymmdd.length != 6) return yymmdd
        val yyStr = yymmdd.substring(0, 2)
        val yy = yyStr.toIntOrNull() ?: return yymmdd
        val mm = yymmdd.substring(2, 4)
        val dd = yymmdd.substring(4, 6)
        val currentYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val currentYY = currentYear % 100
        val prefix = if (isBirthDate) {
            // Birth date must be in the past: if 20YY > current year, it's 19YY
            if (yy <= currentYY) "20" else "19"
        } else {
            // Expiry date: 20YY unless absurdly far in the future (>20 years)
            if (2000 + yy <= currentYear + 20) "20" else "19"
        }
        return "$prefix$yyStr-$mm-$dd"
    }

    // Format YYYYMMDD to YYYY-MM-DD
    private fun formatFullDate(yyyymmdd: String): String {
        if (yyyymmdd.length < 8) return yyyymmdd
        return "${yyyymmdd.substring(0, 4)}-${yyyymmdd.substring(4, 6)}-${yyyymmdd.substring(6, 8)}"
    }

    private fun decodeSignature(dg7File: DG7File): Bitmap? {
        val images = dg7File.images ?: return null
        if (images.isEmpty()) return null
        val imageInfo = images[0]
        val imageLength = imageInfo.imageLength
        val mimeType = imageInfo.mimeType
        Log.d(TAG, "Signature image: mimeType=$mimeType, length=$imageLength")
        val allBytes = readAllBytes(imageInfo.imageInputStream)
        val imageBytes = if (imageLength > 0 && imageLength <= allBytes.size) {
            allBytes.copyOfRange(0, imageLength)
        } else {
            allBytes
        }
        if (imageBytes.isEmpty()) return null
        return decodeImage(imageBytes, mimeType)
    }

    private fun <T> readOptional(tag: String, name: String, block: () -> T?): T? {
        return try {
            val result = block()
            if (result != null) Log.d(tag, "$name read successfully")
            result
        } catch (e: Exception) {
            Log.d(tag, "$name not available: ${e.message}")
            null
        }
    }
}
