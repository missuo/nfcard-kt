package nz.owo.nfcard.passport

import android.graphics.Bitmap

data class PassportData(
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
    val photo: Bitmap? = null,
)
