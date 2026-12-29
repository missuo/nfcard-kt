package nz.owo.nfcard.history

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import nz.owo.nfcard.nfc.bean.Application
import nz.owo.nfcard.nfc.bean.Card
import nz.owo.nfcard.passport.CertificateCheck
import nz.owo.nfcard.passport.CertificateIssue
import nz.owo.nfcard.passport.PassportData
import nz.owo.nfcard.passport.PassportName
import nz.owo.nfcard.spec.Spec
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class HistoryKind(val code: Int) {
    CARD(1),
    PASSPORT(2);

    companion object {
        fun fromCode(code: Int): HistoryKind = entries.firstOrNull { it.code == code } ?: CARD
    }
}

enum class CertificateStatus(val code: Int) {
    UNKNOWN(0),
    OK(1),
    AFFECTED(2);

    companion object {
        fun fromCode(code: Int): CertificateStatus = entries.firstOrNull { it.code == code } ?: UNKNOWN

        fun from(check: CertificateCheck?): CertificateStatus = when {
            check == null -> UNKNOWN
            check.isAffected -> AFFECTED
            else -> OK
        }
    }
}

data class HistoryEntry(
    val id: String,
    val timestamp: Long,
    val kind: HistoryKind,
    val title: String,
    val subtitle: String,
    val badge: String,
    val certStatus: CertificateStatus = CertificateStatus.UNKNOWN,
    val plainText: String = "",
) {
    val formattedTime: String
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))

    val formattedFullTime: String
        get() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
}

data class CardField(
    val label: String,
    val value: String,
)

data class CardBalance(
    val label: String,
    val amount: String,
    val currency: String,
    val accessDenied: Boolean = false,
)

data class CardApplicationSnapshot(
    val name: String,
    val primaryBalances: List<CardBalance>,
    val metadata: List<CardField>,
    val logs: List<String>,
) {
    companion object {
        fun fromCard(card: Card): List<CardApplicationSnapshot> =
            card.getApplications().map { fromApplication(it) }

        fun fromApplication(app: Application): CardApplicationSnapshot {
            val name = app.getProperty(Spec.PROP.ID)?.toString().orEmpty()
            val currencyObj = app.getProperty(Spec.PROP.CURRENCY)
            val currency = currencyObj?.toString().orEmpty()

            val primaryBalances = buildList {
                extractSpecialBalance(Spec.PROP.BALANCE, app, currencyObj, currency)?.let(::add)
                extractSpecialBalance(Spec.PROP.ECASH, app, currencyObj, currency)?.let(::add)
            }

            val metadata = buildList {
                addTextField(Spec.PROP.SERIAL, app)
                addTextField(Spec.PROP.PARAM, app)
                addTextField(Spec.PROP.VERSION, app)
                addTextField(Spec.PROP.DATE, app)
                addTextField(Spec.PROP.COUNT, app)
                addBalanceField(Spec.PROP.TLIMIT, app, currencyObj, currency)
                addBalanceField(Spec.PROP.DLIMIT, app, currencyObj, currency)
                addBalanceField(Spec.PROP.OLIMIT, app, currencyObj, currency)
            }

            val logs = (app.getProperty(Spec.PROP.TRANSLOG) as? Array<*>)
                ?.mapNotNull { it?.toString()?.takeIf(String::isNotEmpty) }
                .orEmpty()

            return CardApplicationSnapshot(
                name = name,
                primaryBalances = primaryBalances,
                metadata = metadata,
                logs = logs,
            )
        }

        private fun cleanLabel(prop: Spec.PROP): String =
            prop.toString().trim().trimEnd(':', '：')

        private fun extractSpecialBalance(
            prop: Spec.PROP,
            app: Application,
            currencyObj: Any?,
            currency: String,
        ): CardBalance? {
            val balance = app.getProperty(prop) as? Float ?: return null
            return if (balance.isNaN()) {
                CardBalance(
                    label = cleanLabel(prop),
                    amount = Spec.PROP.ACCESS.toString(),
                    currency = "",
                    accessDenied = true,
                )
            } else {
                CardBalance(
                    label = cleanLabel(prop),
                    amount = Spec.formatAmount(balance, currencyObj),
                    currency = currency,
                    accessDenied = false,
                )
            }
        }

        private fun MutableList<CardField>.addTextField(prop: Spec.PROP, app: Application) {
            val value = app.getStringProperty(prop)
            if (value.isNotEmpty()) {
                add(CardField(label = cleanLabel(prop), value = value))
            }
        }

        private fun MutableList<CardField>.addBalanceField(
            prop: Spec.PROP,
            app: Application,
            currencyObj: Any?,
            currency: String,
        ) {
            val amount = app.getProperty(prop) as? Float
            if (amount != null && !amount.isNaN()) {
                val formatted = Spec.formatAmount(amount, currencyObj)
                val value = if (currency.isNotEmpty()) "$formatted $currency" else formatted
                add(CardField(label = cleanLabel(prop), value = value))
            }
        }
    }
}

data class PassportRecord(
    val documentType: String,
    val documentNumber: String,
    val surname: String,
    val givenNames: String,
    val nationality: String,
    val gender: String,
    val dateOfBirth: String,
    val dateOfExpiry: String,
    val issuingState: String,
    val personalNumber: String = "",
    val photoBytes: ByteArray? = null,
    val signatureBytes: ByteArray? = null,
    val fullName: String = "",
    val placeOfBirth: String = "",
    val permanentAddress: String = "",
    val telephone: String = "",
    val profession: String = "",
    val custodyInfo: String = "",
    val issuingAuthority: String = "",
    val dateOfIssue: String = "",
    val endorsements: String = "",
    val optionalDetails: String = "",
    val personsToNotify: String = "",
    val certificateCheck: CertificateCheck? = null,
) {
    fun displayName(): String =
        PassportName.of(documentType, surname, givenNames, fullName).toString().ifEmpty { documentNumber }

    fun toPlainText(): String = buildString {
        appendLine(displayName())
        if (documentNumber.isNotEmpty()) appendLine("Document No.: $documentNumber")
        if (documentType.isNotEmpty()) appendLine("Type: $documentType")
        if (nationality.isNotEmpty()) appendLine("Nationality: $nationality")
        if (issuingState.isNotEmpty()) appendLine("Issuer: $issuingState")
        if (gender.isNotEmpty()) appendLine("Gender: $gender")
        if (dateOfBirth.isNotEmpty()) appendLine("Date of Birth: $dateOfBirth")
        if (dateOfExpiry.isNotEmpty()) appendLine("Date of Expiry: $dateOfExpiry")
        if (personalNumber.isNotEmpty()) appendLine("Personal No.: $personalNumber")
        if (fullName.isNotEmpty()) appendLine("Full Name: $fullName")
        if (placeOfBirth.isNotEmpty()) appendLine("Place of Birth: $placeOfBirth")
        if (permanentAddress.isNotEmpty()) appendLine("Address: $permanentAddress")
        if (telephone.isNotEmpty()) appendLine("Telephone: $telephone")
        if (profession.isNotEmpty()) appendLine("Profession: $profession")
        if (issuingAuthority.isNotEmpty()) appendLine("Issuing Authority: $issuingAuthority")
        if (dateOfIssue.isNotEmpty()) appendLine("Date of Issue: $dateOfIssue")
        if (endorsements.isNotEmpty()) appendLine("Endorsements: $endorsements")
        if (optionalDetails.isNotEmpty()) appendLine("Additional Info: $optionalDetails")
        if (personsToNotify.isNotEmpty()) appendLine("Emergency Contact: $personsToNotify")
        certificateCheck?.let { check ->
            appendLine(
                "Signing Certificate: " +
                    if (check.isAffected) "AFFECTED (${check.issues.joinToString()})" else "No known problem found"
            )
            if (check.serialNumber.isNotEmpty()) appendLine("Certificate Serial: ${check.serialNumber}")
            if (check.subject.isNotEmpty()) appendLine("Certificate Subject: ${check.subject}")
        }
    }.trimEnd()

    fun toPassportData(): PassportData = PassportData(
        documentType = documentType,
        documentNumber = documentNumber,
        surname = surname,
        givenNames = givenNames,
        nationality = nationality,
        gender = gender,
        dateOfBirth = dateOfBirth,
        dateOfExpiry = dateOfExpiry,
        issuingState = issuingState,
        personalNumber = personalNumber,
        photo = photoBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) },
        signature = signatureBytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) },
        fullName = fullName,
        placeOfBirth = placeOfBirth,
        permanentAddress = permanentAddress,
        telephone = telephone,
        profession = profession,
        custodyInfo = custodyInfo,
        issuingAuthority = issuingAuthority,
        dateOfIssue = dateOfIssue,
        endorsements = endorsements,
        optionalDetails = optionalDetails,
        personsToNotify = personsToNotify,
        certificateCheck = certificateCheck,
    )

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PassportRecord) return false
        return documentType == other.documentType &&
            documentNumber == other.documentNumber &&
            surname == other.surname &&
            givenNames == other.givenNames &&
            nationality == other.nationality &&
            gender == other.gender &&
            dateOfBirth == other.dateOfBirth &&
            dateOfExpiry == other.dateOfExpiry &&
            issuingState == other.issuingState &&
            personalNumber == other.personalNumber &&
            photoBytes.contentEquals(other.photoBytes) &&
            signatureBytes.contentEquals(other.signatureBytes) &&
            fullName == other.fullName &&
            placeOfBirth == other.placeOfBirth &&
            permanentAddress == other.permanentAddress &&
            telephone == other.telephone &&
            profession == other.profession &&
            custodyInfo == other.custodyInfo &&
            issuingAuthority == other.issuingAuthority &&
            dateOfIssue == other.dateOfIssue &&
            endorsements == other.endorsements &&
            optionalDetails == other.optionalDetails &&
            personsToNotify == other.personsToNotify &&
            certificateCheck == other.certificateCheck
    }

    override fun hashCode(): Int {
        var result = documentType.hashCode()
        result = 31 * result + documentNumber.hashCode()
        result = 31 * result + surname.hashCode()
        result = 31 * result + givenNames.hashCode()
        result = 31 * result + nationality.hashCode()
        result = 31 * result + (photoBytes?.contentHashCode() ?: 0)
        result = 31 * result + (signatureBytes?.contentHashCode() ?: 0)
        result = 31 * result + (certificateCheck?.hashCode() ?: 0)
        return result
    }

    companion object {
        private const val MAX_IMAGE_SIDE = 640

        fun from(data: PassportData): PassportRecord = PassportRecord(
            documentType = data.documentType,
            documentNumber = data.documentNumber,
            surname = data.surname,
            givenNames = data.givenNames,
            nationality = data.nationality,
            gender = data.gender,
            dateOfBirth = data.dateOfBirth,
            dateOfExpiry = data.dateOfExpiry,
            issuingState = data.issuingState,
            personalNumber = data.personalNumber,
            photoBytes = data.photo?.let { encodeBitmap(it, Bitmap.CompressFormat.JPEG, 84) },
            signatureBytes = data.signature?.let { encodeBitmap(it, Bitmap.CompressFormat.PNG, 100) },
            fullName = data.fullName,
            placeOfBirth = data.placeOfBirth,
            permanentAddress = data.permanentAddress,
            telephone = data.telephone,
            profession = data.profession,
            custodyInfo = data.custodyInfo,
            issuingAuthority = data.issuingAuthority,
            dateOfIssue = data.dateOfIssue,
            endorsements = data.endorsements,
            optionalDetails = data.optionalDetails,
            personsToNotify = data.personsToNotify,
            certificateCheck = data.certificateCheck,
        )

        private fun encodeBitmap(
            bitmap: Bitmap,
            format: Bitmap.CompressFormat,
            quality: Int,
        ): ByteArray? = try {
            val scaled = downscaleIfNeeded(bitmap)
            val baos = ByteArrayOutputStream()
            scaled.compress(format, quality, baos)
            if (scaled !== bitmap) scaled.recycle()
            baos.toByteArray()
        } catch (_: Exception) {
            null
        }

        private fun downscaleIfNeeded(bitmap: Bitmap): Bitmap {
            val maxDim = max(bitmap.width, bitmap.height)
            if (maxDim <= MAX_IMAGE_SIDE || maxDim <= 0) return bitmap
            val ratio = MAX_IMAGE_SIDE.toFloat() / maxDim
            val w = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
            val h = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
            return bitmap.scale(w, h)
        }
    }
}

sealed interface HistoryDetail {
    data class CardDetail(
        val applications: List<CardApplicationSnapshot>,
        val plainText: String,
    ) : HistoryDetail

    data class PassportDetail(
        val record: PassportRecord,
    ) : HistoryDetail

    data class LegacyText(
        val plainText: String,
    ) : HistoryDetail
}

/**
 * Compact, versioned binary codec for encrypted history index and detail blobs.
 * Uses pure java.io so it runs identically on Android and JVM unit tests.
 */
object HistoryCodec {
    private val INDEX_MAGIC = byteArrayOf('N'.code.toByte(), 'F'.code.toByte(), 'H'.code.toByte(), 'I'.code.toByte())
    private val DETAIL_MAGIC = byteArrayOf('N'.code.toByte(), 'F'.code.toByte(), 'H'.code.toByte(), 'D'.code.toByte())
    private const val FORMAT_VERSION = 1

    private const val DETAIL_TYPE_CARD = 1
    private const val DETAIL_TYPE_PASSPORT = 2
    private const val DETAIL_TYPE_LEGACY = 3

    fun encodeIndex(entries: List<HistoryEntry>): ByteArray {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.write(INDEX_MAGIC)
            out.writeInt(FORMAT_VERSION)
            out.writeInt(entries.size)
            for (entry in entries) {
                out.writeString(entry.id)
                out.writeLong(entry.timestamp)
                out.writeInt(entry.kind.code)
                out.writeString(entry.title)
                out.writeString(entry.subtitle)
                out.writeString(entry.badge)
                out.writeInt(entry.certStatus.code)
                out.writeString(entry.plainText)
            }
        }
        return baos.toByteArray()
    }

    fun decodeIndex(bytes: ByteArray): List<HistoryEntry> {
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            input.expectMagic(INDEX_MAGIC)
            val version = input.readInt()
            if (version != FORMAT_VERSION) {
                throw IOException("Unsupported history index version: $version")
            }
            val count = input.readInt()
            if (count < 0 || count > 1000) throw IOException("Invalid history count: $count")
            return List(count) {
                HistoryEntry(
                    id = input.readString(),
                    timestamp = input.readLong(),
                    kind = HistoryKind.fromCode(input.readInt()),
                    title = input.readString(),
                    subtitle = input.readString(),
                    badge = input.readString(),
                    certStatus = CertificateStatus.fromCode(input.readInt()),
                    plainText = input.readString(),
                )
            }
        }
    }

    fun encodeDetail(detail: HistoryDetail): ByteArray {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.write(DETAIL_MAGIC)
            out.writeInt(FORMAT_VERSION)
            when (detail) {
                is HistoryDetail.CardDetail -> {
                    out.writeInt(DETAIL_TYPE_CARD)
                    out.writeString(detail.plainText)
                    out.writeInt(detail.applications.size)
                    for (app in detail.applications) {
                        out.writeString(app.name)
                        out.writeInt(app.primaryBalances.size)
                        for (bal in app.primaryBalances) {
                            out.writeString(bal.label)
                            out.writeString(bal.amount)
                            out.writeString(bal.currency)
                            out.writeBoolean(bal.accessDenied)
                        }
                        out.writeInt(app.metadata.size)
                        for (field in app.metadata) {
                            out.writeString(field.label)
                            out.writeString(field.value)
                        }
                        out.writeInt(app.logs.size)
                        for (log in app.logs) {
                            out.writeString(log)
                        }
                    }
                }
                is HistoryDetail.PassportDetail -> {
                    out.writeInt(DETAIL_TYPE_PASSPORT)
                    val r = detail.record
                    out.writeString(r.documentType)
                    out.writeString(r.documentNumber)
                    out.writeString(r.surname)
                    out.writeString(r.givenNames)
                    out.writeString(r.nationality)
                    out.writeString(r.gender)
                    out.writeString(r.dateOfBirth)
                    out.writeString(r.dateOfExpiry)
                    out.writeString(r.issuingState)
                    out.writeString(r.personalNumber)
                    out.writeNullableBytes(r.photoBytes)
                    out.writeNullableBytes(r.signatureBytes)
                    out.writeString(r.fullName)
                    out.writeString(r.placeOfBirth)
                    out.writeString(r.permanentAddress)
                    out.writeString(r.telephone)
                    out.writeString(r.profession)
                    out.writeString(r.custodyInfo)
                    out.writeString(r.issuingAuthority)
                    out.writeString(r.dateOfIssue)
                    out.writeString(r.endorsements)
                    out.writeString(r.optionalDetails)
                    out.writeString(r.personsToNotify)
                    val check = r.certificateCheck
                    out.writeBoolean(check != null)
                    if (check != null) {
                        out.writeString(check.serialNumber)
                        out.writeString(check.subject)
                        out.writeInt(check.issues.size)
                        for (issue in check.issues) {
                            out.writeString(issue.name)
                        }
                    }
                }
                is HistoryDetail.LegacyText -> {
                    out.writeInt(DETAIL_TYPE_LEGACY)
                    out.writeString(detail.plainText)
                }
            }
        }
        return baos.toByteArray()
    }

    fun decodeDetail(bytes: ByteArray): HistoryDetail {
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            input.expectMagic(DETAIL_MAGIC)
            val version = input.readInt()
            if (version != FORMAT_VERSION) {
                throw IOException("Unsupported history detail version: $version")
            }
            return when (val type = input.readInt()) {
                DETAIL_TYPE_CARD -> {
                    val plainText = input.readString()
                    val appCount = input.readInt()
                    val apps = List(appCount) {
                        val name = input.readString()
                        val balCount = input.readInt()
                        val balances = List(balCount) {
                            CardBalance(
                                label = input.readString(),
                                amount = input.readString(),
                                currency = input.readString(),
                                accessDenied = input.readBoolean(),
                            )
                        }
                        val metaCount = input.readInt()
                        val metadata = List(metaCount) {
                            CardField(label = input.readString(), value = input.readString())
                        }
                        val logCount = input.readInt()
                        val logs = List(logCount) { input.readString() }
                        CardApplicationSnapshot(name, balances, metadata, logs)
                    }
                    HistoryDetail.CardDetail(apps, plainText)
                }
                DETAIL_TYPE_PASSPORT -> {
                    val documentType = input.readString()
                    val documentNumber = input.readString()
                    val surname = input.readString()
                    val givenNames = input.readString()
                    val nationality = input.readString()
                    val gender = input.readString()
                    val dateOfBirth = input.readString()
                    val dateOfExpiry = input.readString()
                    val issuingState = input.readString()
                    val personalNumber = input.readString()
                    val photoBytes = input.readNullableBytes()
                    val signatureBytes = input.readNullableBytes()
                    val fullName = input.readString()
                    val placeOfBirth = input.readString()
                    val permanentAddress = input.readString()
                    val telephone = input.readString()
                    val profession = input.readString()
                    val custodyInfo = input.readString()
                    val issuingAuthority = input.readString()
                    val dateOfIssue = input.readString()
                    val endorsements = input.readString()
                    val optionalDetails = input.readString()
                    val personsToNotify = input.readString()
                    val hasCheck = input.readBoolean()
                    val certCheck = if (hasCheck) {
                        val serial = input.readString()
                        val subject = input.readString()
                        val issueCount = input.readInt()
                        val issues = buildSet {
                            repeat(issueCount) {
                                val name = input.readString()
                                CertificateIssue.entries.firstOrNull { it.name == name }?.let(::add)
                            }
                        }
                        CertificateCheck(serial, subject, issues)
                    } else null
                    HistoryDetail.PassportDetail(
                        PassportRecord(
                            documentType = documentType,
                            documentNumber = documentNumber,
                            surname = surname,
                            givenNames = givenNames,
                            nationality = nationality,
                            gender = gender,
                            dateOfBirth = dateOfBirth,
                            dateOfExpiry = dateOfExpiry,
                            issuingState = issuingState,
                            personalNumber = personalNumber,
                            photoBytes = photoBytes,
                            signatureBytes = signatureBytes,
                            fullName = fullName,
                            placeOfBirth = placeOfBirth,
                            permanentAddress = permanentAddress,
                            telephone = telephone,
                            profession = profession,
                            custodyInfo = custodyInfo,
                            issuingAuthority = issuingAuthority,
                            dateOfIssue = dateOfIssue,
                            endorsements = endorsements,
                            optionalDetails = optionalDetails,
                            personsToNotify = personsToNotify,
                            certificateCheck = certCheck,
                        )
                    )
                }
                DETAIL_TYPE_LEGACY -> HistoryDetail.LegacyText(input.readString())
                else -> throw IOException("Unknown detail type: $type")
            }
        }
    }

    private fun DataOutputStream.writeString(value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readString(): String {
        val len = readInt()
        if (len < 0 || len > 4 * 1024 * 1024) throw IOException("Invalid string length: $len")
        val bytes = ByteArray(len)
        readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    private fun DataOutputStream.writeNullableBytes(bytes: ByteArray?) {
        if (bytes == null) {
            writeInt(-1)
        } else {
            writeInt(bytes.size)
            write(bytes)
        }
    }

    private fun DataInputStream.readNullableBytes(): ByteArray? {
        val len = readInt()
        if (len < 0) return null
        if (len > 16 * 1024 * 1024) throw IOException("Invalid byte array length: $len")
        val bytes = ByteArray(len)
        readFully(bytes)
        return bytes
    }

    private fun DataInputStream.expectMagic(expected: ByteArray) {
        val actual = ByteArray(expected.size)
        readFully(actual)
        if (!actual.contentEquals(expected)) {
            throw IOException("Invalid history file header")
        }
    }
}
