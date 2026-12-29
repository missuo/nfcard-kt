package nz.owo.nfcard.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import nz.owo.nfcard.R
import nz.owo.nfcard.passport.CertificateCheck
import nz.owo.nfcard.passport.CertificateIssue
import nz.owo.nfcard.passport.MrzAnalyzer
import nz.owo.nfcard.passport.PassportData
import nz.owo.nfcard.passport.PassportProgress
import nz.owo.nfcard.passport.PassportStep
import nz.owo.nfcard.ui.theme.NFCardThemeDefaults
import java.util.concurrent.Executors

enum class PassportState {
    INPUT,
    READY,
    RESULT,
}

@Composable
fun PassportScreen(
    state: PassportState,
    passportData: PassportData?,
    error: String?,
    progress: PassportProgress?,
    onStartScan: (documentNumber: String, dateOfBirth: String, dateOfExpiry: String) -> Unit,
    onRetry: () -> Unit,
    onReset: () -> Unit,
) {
    when (state) {
        PassportState.INPUT -> PassportInputForm(onStartScan = onStartScan)
        PassportState.READY -> if (progress == null) PassportWaiting() else PassportReading(progress)
        PassportState.RESULT -> {
            if (passportData != null) {
                PassportResult(data = passportData, onReset = onReset)
            } else {
                PassportError(error = error, onRetry = onRetry)
            }
        }
    }
}

@Composable
private fun PassportInputForm(onStartScan: (String, String, String) -> Unit) {
    var docNumber by rememberSaveable { mutableStateOf("") }
    var birthDate by rememberSaveable { mutableStateOf("") }
    var expiryDate by rememberSaveable { mutableStateOf("") }
    var showCamera by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
                    == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (granted) showCamera = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
    ) {
        Text(
            text = stringResource(R.string.passport_title),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.passport_instruction),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 20.sp,
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Scan MRZ button
        OutlinedButton(
            onClick = {
                if (hasCameraPermission) {
                    showCamera = true
                } else {
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.passport_scan_mrz))
        }

        // Camera preview for MRZ scanning
        if (showCamera) {
            Spacer(modifier = Modifier.height(8.dp))
            MrzCameraPreview(
                onMrzDetected = { mrz ->
                    docNumber = mrz.documentNumber
                    // Convert YYMMDD to YYYYMMDD
                    birthDate = yymmddToYyyymmdd(mrz.dateOfBirth)
                    expiryDate = yymmddToYyyymmdd(mrz.dateOfExpiry)
                    showCamera = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp)),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = docNumber,
            onValueChange = { docNumber = it.uppercase().take(9) },
            label = { Text(stringResource(R.string.passport_doc_number)) },
            placeholder = { Text("E12345678") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = birthDate,
            onValueChange = { birthDate = it.filter { c -> c.isDigit() }.take(8) },
            label = { Text(stringResource(R.string.passport_dob)) },
            placeholder = { Text("YYYYMMDD") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = expiryDate,
            onValueChange = { expiryDate = it.filter { c -> c.isDigit() }.take(8) },
            label = { Text(stringResource(R.string.passport_expiry)) },
            placeholder = { Text("YYYYMMDD") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = {
                // Convert YYYYMMDD to YYMMDD for BAC
                val dobYY = yyyymmddToYymmdd(birthDate)
                val expYY = yyyymmddToYymmdd(expiryDate)
                onStartScan(docNumber, dobYY, expYY)
            },
            enabled = docNumber.isNotEmpty() && birthDate.length == 8 && expiryDate.length == 8,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.passport_scan))
        }
    }
}

@Composable
private fun MrzCameraPreview(
    onMrzDetected: (nz.owo.nfcard.passport.MrzResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val cameraProviderRef = remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val analyzerRef = remember { mutableStateOf<MrzAnalyzer?>(null) }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                val cameraProvider = cameraProviderFuture.get()
                cameraProviderRef.value = cameraProvider
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analyzer = MrzAnalyzer { mrz -> onMrzDetected(mrz) }
                analyzerRef.value = analyzer
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { it.setAnalyzer(executor, analyzer) }

                try {
                    cameraProvider.unbindAll()
                    cameraProvider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                } catch (e: Exception) {
                    // Camera binding failed
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
        modifier = modifier,
    )

    DisposableEffect(Unit) {
        onDispose {
            cameraProviderRef.value?.unbindAll()
            analyzerRef.value?.close()
            executor.shutdown()
        }
    }
}

@Composable
private fun PassportWaiting() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.passport_tap),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.passport_tap_hint),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PassportReading(progress: PassportProgress) {
    val fraction by animateFloatAsState(progress.fraction, label = "passportProgress")
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(
                when (progress.step) {
                    PassportStep.CONNECTING -> R.string.passport_reading_connecting
                    PassportStep.DETAILS -> R.string.passport_reading_details
                    PassportStep.CERTIFICATE -> R.string.passport_reading_certificate
                    PassportStep.PHOTO -> R.string.passport_reading_photo
                }
            ),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.passport_reading_hint, (progress.fraction * 100).toInt()),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PassportResult(data: PassportData, onReset: () -> Unit) {
    val ext = NFCardThemeDefaults.extendedColors

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            // Photo + name
            Row(modifier = Modifier.fillMaxWidth()) {
                data.photo?.let { bitmap ->
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .width(110.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = data.surname,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        softWrap = true,
                    )
                    if (data.givenNames.isNotEmpty()) {
                        Text(
                            text = data.givenNames,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            softWrap = true,
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatDocumentType(data.documentType),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // If no photo, names already have full width above.
            // If names were too long even with photo, show full name below as fallback.
            if (data.photo != null && (data.surname.length + data.givenNames.length > 30)) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${data.surname}, ${data.givenNames}",
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    softWrap = true,
                )
            }

            if (data.certificateCheck?.isAffected == true) {
                Spacer(modifier = Modifier.height(16.dp))
                CertificateWarning(data.certificateCheck)
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = ext.splitter)
            Spacer(modifier = Modifier.height(12.dp))

            // Basic info (DG1)
            InfoRow(stringResource(R.string.passport_field_doc_number), data.documentNumber)
            InfoRow(stringResource(R.string.passport_field_nationality), data.nationality)
            InfoRow(stringResource(R.string.passport_field_issuer), data.issuingState)
            InfoRow(stringResource(R.string.passport_field_gender), when (data.gender) {
                "M" -> stringResource(R.string.passport_gender_male)
                "F" -> stringResource(R.string.passport_gender_female)
                else -> data.gender
            })
            InfoRow(stringResource(R.string.passport_field_dob), data.dateOfBirth)
            InfoRow(stringResource(R.string.passport_field_expiry), data.dateOfExpiry)
            InfoRow(stringResource(R.string.passport_field_personal_number), data.personalNumber)

            // DG11 - Additional personal details
            if (data.fullName.isNotEmpty() || data.placeOfBirth.isNotEmpty() ||
                data.permanentAddress.isNotEmpty() || data.telephone.isNotEmpty() ||
                data.profession.isNotEmpty()
            ) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = ext.splitter)
                Spacer(modifier = Modifier.height(12.dp))
                SectionLabel(stringResource(R.string.passport_section_personal))
                Spacer(modifier = Modifier.height(4.dp))
                InfoRow(stringResource(R.string.passport_field_full_name), data.fullName)
                InfoRow(stringResource(R.string.passport_field_place_of_birth), data.placeOfBirth)
                InfoRow(stringResource(R.string.passport_field_address), data.permanentAddress)
                InfoRow(stringResource(R.string.passport_field_telephone), data.telephone)
                InfoRow(stringResource(R.string.passport_field_profession), data.profession)
            }

            // DG12 - Document details
            if (data.issuingAuthority.isNotEmpty() || data.dateOfIssue.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = ext.splitter)
                Spacer(modifier = Modifier.height(12.dp))
                SectionLabel(stringResource(R.string.passport_section_document))
                Spacer(modifier = Modifier.height(4.dp))
                InfoRow(stringResource(R.string.passport_field_issuing_authority), data.issuingAuthority)
                InfoRow(stringResource(R.string.passport_field_date_of_issue), data.dateOfIssue)
                InfoRow(stringResource(R.string.passport_field_endorsements), data.endorsements)
            }

            // DG13 - Optional details
            InfoRow(stringResource(R.string.passport_field_optional_details), data.optionalDetails)

            // DG16 - Persons to notify
            InfoRow(stringResource(R.string.passport_field_emergency_contact), data.personsToNotify)

            // EF.SOD - Document Signer certificate
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = ext.splitter)
            Spacer(modifier = Modifier.height(12.dp))
            SectionLabel(stringResource(R.string.passport_section_certificate))
            Spacer(modifier = Modifier.height(4.dp))
            CertificateDetails(data.certificateCheck)

            // DG7 - Signature
            if (data.signature != null) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = ext.splitter)
                Spacer(modifier = Modifier.height(12.dp))
                SectionLabel(stringResource(R.string.passport_section_signature))
                Spacer(modifier = Modifier.height(8.dp))
                Image(
                    bitmap = data.signature.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp)),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onReset,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.passport_scan_another))
            }
        }
    }
}

@Composable
private fun CertificateWarning(check: CertificateCheck) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = RoundedCornerShape(8.dp),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.passport_cert_warning_title),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            check.issues.forEach { issue ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "• " + stringResource(
                        when (issue) {
                            CertificateIssue.REVOKED -> R.string.passport_cert_issue_revoked
                            CertificateIssue.CLOSE_PRIMES -> R.string.passport_cert_issue_close_primes
                            CertificateIssue.SHARED_PRIME -> R.string.passport_cert_issue_shared_prime
                        }
                    ),
                    fontSize = 14.sp,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.passport_cert_warning_advice),
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
    }
}

@Composable
private fun CertificateDetails(check: CertificateCheck?) {
    val affected = check?.isAffected == true
    Text(
        text = stringResource(
            when {
                check == null -> R.string.passport_cert_unavailable
                affected -> R.string.passport_cert_affected
                else -> R.string.passport_cert_not_affected
            }
        ),
        fontSize = 15.sp,
        color = if (affected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
    if (check == null) return

    var expanded by rememberSaveable { mutableStateOf(false) }
    TextButton(
        onClick = { expanded = !expanded },
        contentPadding = PaddingValues(0.dp),
    ) {
        Text(
            stringResource(
                if (expanded) R.string.passport_cert_hide_details else R.string.passport_cert_show_details
            )
        )
    }
    if (expanded) {
        InfoRow(stringResource(R.string.passport_field_cert_serial), check.serialNumber)
        InfoRow(stringResource(R.string.passport_field_cert_subject), check.subject)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.passport_cert_scope),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PassportError(error: String?, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.passport_error),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error,
        )
        if (error != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = error,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onRetry) {
            Text(stringResource(R.string.passport_retry))
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    if (value.isNotEmpty()) {
        val ext = NFCardThemeDefaults.extendedColors
        Row(modifier = Modifier.padding(vertical = 4.dp)) {
            Text(
                text = label,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = ext.label,
                modifier = Modifier.width(110.dp),
            )
            Text(
                text = value,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val ext = NFCardThemeDefaults.extendedColors
    Text(
        text = text,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        color = ext.label.copy(alpha = 0.7f),
    )
}

// YYMMDD -> YYYYMMDD (for MRZ OCR auto-fill, always treat as recent dates)
private fun yymmddToYyyymmdd(yymmdd: String): String {
    if (yymmdd.length != 6) return yymmdd
    val yy = yymmdd.substring(0, 2).toIntOrNull() ?: return yymmdd
    val currentYY = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) % 100
    val prefix = if (yy <= currentYY) "20" else "19"
    return "$prefix$yymmdd"
}

// YYYYMMDD -> YYMMDD
private fun yyyymmddToYymmdd(yyyymmdd: String): String {
    if (yyyymmdd.length != 8) return yyyymmdd
    return yyyymmdd.substring(2)
}

@Composable
private fun formatDocumentType(code: String): String {
    // Check sub-type first (e.g. PO, PD, PS)
    if (code.length >= 2 && code[0] == 'P') {
        when (code[1]) {
            'O' -> return stringResource(R.string.passport_sub_ordinary)
            'D' -> return stringResource(R.string.passport_sub_diplomatic)
            'S' -> return stringResource(R.string.passport_sub_service)
        }
    }
    return when {
        code.startsWith("P") -> stringResource(R.string.passport_type_passport)
        code.startsWith("I") -> stringResource(R.string.passport_type_id)
        code.startsWith("V") -> stringResource(R.string.passport_type_visa)
        code.startsWith("C") -> stringResource(R.string.passport_type_crew)
        else -> code
    }
}
