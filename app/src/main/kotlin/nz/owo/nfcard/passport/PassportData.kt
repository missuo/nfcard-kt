package nz.owo.nfcard.passport

import android.graphics.Bitmap

data class PassportData(
    // DG1 - MRZ basic info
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

    // DG2 - Face photo
    val photo: Bitmap? = null,

    // DG7 - Displayed signature
    val signature: Bitmap? = null,

    // DG11 - Additional personal details
    val fullName: String = "",          // Full name without MRZ truncation
    val placeOfBirth: String = "",
    val permanentAddress: String = "",
    val telephone: String = "",
    val profession: String = "",
    val custodyInfo: String = "",

    // DG12 - Additional document details
    val issuingAuthority: String = "",
    val dateOfIssue: String = "",
    val endorsements: String = "",

    // DG13 - Optional details (issuing state custom)
    val optionalDetails: String = "",

    // DG16 - Persons to notify
    val personsToNotify: String = "",

    // EF.SOD - Document Signer certificate check; null if it could not be read
    val certificateCheck: CertificateCheck? = null,
)
