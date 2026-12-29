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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.KeyOff
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Portrait
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
import nz.owo.nfcard.passport.PassportName
import nz.owo.nfcard.passport.PassportProgress
import nz.owo.nfcard.passport.PassportStep
import nz.owo.nfcard.passport.name
import nz.owo.nfcard.ui.components.DetailTopBar
import nz.owo.nfcard.ui.components.KeyValueRow
import nz.owo.nfcard.ui.components.SectionCard
import nz.owo.nfcard.ui.components.SectionHeader
import nz.owo.nfcard.ui.icons.AppIcons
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
        PassportState.READY -> if (progress == null) {
            PassportWaiting(onCancel = onReset)
        } else {
            PassportReading(progress)
        }
        PassportState.RESULT -> {
            if (passportData != null) {
                PassportResultScreen(data = passportData, onReset = onReset)
            } else {
                PassportError(error = error, onRetry = onRetry, onEditMrz = onReset)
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
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header with e-Passport chip mark
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = AppIcons.EPassportChip,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .size(width = 30.dp, height = 20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.passport_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.passport_instruction),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Camera MRZ Scanner Action / Preview
        if (showCamera) {
            SectionCard(contentPadding = 12.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DocumentScanner,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.passport_scan_mrz),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = { showCamera = false },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                MrzCameraPreview(
                    onMrzDetected = { mrz ->
                        docNumber = mrz.documentNumber
                        birthDate = yymmddToYyyymmdd(mrz.dateOfBirth)
                        expiryDate = yymmddToYyyymmdd(mrz.dateOfExpiry)
                        showCamera = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(12.dp)),
                )
            }
        } else {
            FilledTonalButton(
                onClick = {
                    if (hasCameraPermission) {
                        showCamera = true
                    } else {
                        permissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DocumentScanner,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.passport_scan_mrz))
            }
        }

        // MRZ Fields Card
        SectionCard {
            OutlinedTextField(
                value = docNumber,
                onValueChange = { docNumber = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(9) },
                label = { Text(stringResource(R.string.passport_doc_number)) },
                placeholder = { Text("E12345678") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Badge,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = birthDate,
                onValueChange = { birthDate = it.filter { c -> c.isDigit() }.take(8) },
                label = { Text(stringResource(R.string.passport_dob)) },
                placeholder = { Text("YYYYMMDD") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Cake,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = expiryDate,
                onValueChange = { expiryDate = it.filter { c -> c.isDigit() }.take(8) },
                label = { Text(stringResource(R.string.passport_expiry)) },
                placeholder = { Text("YYYYMMDD") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Event,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Button(
            onClick = {
                val dobYY = yyyymmddToYymmdd(birthDate)
                val expYY = yyyymmddToYymmdd(expiryDate)
                onStartScan(docNumber, dobYY, expYY)
            },
            enabled = docNumber.isNotEmpty() && birthDate.length == 8 && expiryDate.length == 8,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Nfc,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.passport_scan))
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun MrzCameraPreview(
    onMrzDetected: (nz.owo.nfcard.passport.MrzResult) -> Unit,
    modifier: Modifier = Modifier,
) {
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
                } catch (_: Exception) {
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
private fun PassportWaiting(onCancel: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "passportPulse")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "passportRing",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(164.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val baseRadius = 44.dp.toPx()
                val maxRadius = size.minDimension / 2f
                drawCircle(
                    color = primary.copy(alpha = 0.12f),
                    radius = baseRadius + 18.dp.toPx(),
                    style = Stroke(width = 1.dp.toPx()),
                )
                val waveRadius = baseRadius + (maxRadius - baseRadius) * pulse
                drawCircle(
                    color = primary.copy(alpha = (1f - pulse) * 0.24f),
                    radius = waveRadius,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
            Surface(
                modifier = Modifier.size(88.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, primary.copy(alpha = 0.2f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.EPassportChip,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(width = 44.dp, height = 30.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.passport_tap),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.passport_tap_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(28.dp))
        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(12.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.passport_edit_mrz))
        }
    }
}

@Composable
private fun PassportReading(progress: PassportProgress) {
    val fraction by animateFloatAsState(progress.fraction, label = "passportProgress")
    val stepIcon = when (progress.step) {
        PassportStep.CONNECTING -> Icons.Rounded.Sensors
        PassportStep.DETAILS -> Icons.Rounded.Description
        PassportStep.CERTIFICATE -> Icons.Rounded.VerifiedUser
        PassportStep.PHOTO -> Icons.Rounded.Portrait
    }
    val stepTitle = stringResource(
        when (progress.step) {
            PassportStep.CONNECTING -> R.string.passport_reading_connecting
            PassportStep.DETAILS -> R.string.passport_reading_details
            PassportStep.CERTIFICATE -> R.string.passport_reading_certificate
            PassportStep.PHOTO -> R.string.passport_reading_photo
        }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            modifier = Modifier.size(80.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = stepIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stepTitle,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(20.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            strokeCap = StrokeCap.Round,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.passport_reading_hint, (progress.fraction * 100).toInt()),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PassportResultScreen(
    data: PassportData,
    onReset: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(
            title = formatDocumentType(data.documentType),
            subtitle = data.documentNumber.takeIf { it.isNotEmpty() },
            onBack = onReset,
        )
        PassportDetailContent(
            data = data,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            bottomAction = {
                Button(
                    onClick = onReset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Nfc,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.passport_scan_another))
                }
            },
        )
    }
}

@Composable
private fun PassportNameText(name: PassportName) {
    Column {
        Text(
            text = name.surname.ifEmpty { name.givenNames },
            // A very long word would otherwise break in the middle
            style = if (name.surname.split(' ').any { it.length > 18 }) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.titleLarge
            },
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (name.surname.isNotEmpty() && name.givenNames.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = name.givenNames,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (name.mayBeTruncated) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.passport_name_truncated),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun PassportDetailContent(
    data: PassportData,
    modifier: Modifier = Modifier,
    bottomAction: (@Composable () -> Unit)? = null,
) {
    val ext = NFCardThemeDefaults.extendedColors
    val name = data.name
    val nameBelowPhoto = data.photo != null && name.isLong

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Prominent top warning when signing certificate is compromised or revoked
        if (data.certificateCheck?.isAffected == true) {
            CertificateWarningBanner(data.certificateCheck)
        }

        // Identity header card (Photo + Name + Certificate status pill)
        SectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                data.photo?.let { bitmap ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ext.cardBorder),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(96.dp)
                                .aspectRatio(0.78f),
                        )
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    if (!nameBelowPhoto) {
                        PassportNameText(name)
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Text(
                        text = formatDocumentType(data.documentType),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    CertificateStatusBadge(data.certificateCheck)
                }
            }

            if (nameBelowPhoto) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = ext.divider)
                Spacer(modifier = Modifier.height(10.dp))
                PassportNameText(name)
            }
        }

        // DG1 basic passport data
        val basicRows = buildList {
            if (data.documentNumber.isNotEmpty()) {
                add(Triple(stringResource(R.string.passport_field_doc_number), data.documentNumber, true))
            }
            if (data.nationality.isNotEmpty()) {
                add(Triple(stringResource(R.string.passport_field_nationality), data.nationality, false))
            }
            if (data.issuingState.isNotEmpty()) {
                add(Triple(stringResource(R.string.passport_field_issuer), data.issuingState, false))
            }
            if (data.gender.isNotEmpty()) {
                val genderLabel = when (data.gender) {
                    "M" -> stringResource(R.string.passport_gender_male)
                    "F" -> stringResource(R.string.passport_gender_female)
                    else -> data.gender
                }
                add(Triple(stringResource(R.string.passport_field_gender), genderLabel, false))
            }
            if (data.dateOfBirth.isNotEmpty()) {
                add(Triple(stringResource(R.string.passport_field_dob), data.dateOfBirth, false))
            }
            if (data.dateOfExpiry.isNotEmpty()) {
                add(Triple(stringResource(R.string.passport_field_expiry), data.dateOfExpiry, false))
            }
            if (data.personalNumber.isNotEmpty()) {
                add(Triple(stringResource(R.string.passport_field_personal_number), data.personalNumber, true))
            }
        }
        if (basicRows.isNotEmpty()) {
            SectionCard {
                basicRows.forEachIndexed { idx, (label, value, mono) ->
                    KeyValueRow(
                        label = label,
                        value = value,
                        monospaceValue = mono,
                        showDivider = idx < basicRows.lastIndex,
                    )
                }
            }
        }

        // EF.SOD Signing Certificate Check Card (with clear checkmark / warning / neutral icons)
        CertificateCheckCard(data.certificateCheck)

        // DG11 Additional personal details
        val personalRows = buildList {
            if (data.fullName.isNotEmpty() && !name.isFromFullName) add(stringResource(R.string.passport_field_full_name) to data.fullName)
            if (data.placeOfBirth.isNotEmpty()) add(stringResource(R.string.passport_field_place_of_birth) to data.placeOfBirth)
            if (data.permanentAddress.isNotEmpty()) add(stringResource(R.string.passport_field_address) to data.permanentAddress)
            if (data.telephone.isNotEmpty()) add(stringResource(R.string.passport_field_telephone) to data.telephone)
            if (data.profession.isNotEmpty()) add(stringResource(R.string.passport_field_profession) to data.profession)
        }
        if (personalRows.isNotEmpty()) {
            SectionCard {
                SectionHeader(
                    title = stringResource(R.string.passport_section_personal),
                    icon = Icons.Rounded.PersonOutline,
                )
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = ext.divider)
                personalRows.forEachIndexed { idx, (label, value) ->
                    KeyValueRow(
                        label = label,
                        value = value,
                        showDivider = idx < personalRows.lastIndex,
                    )
                }
            }
        }

        // DG12 + DG13 + DG16 Document & optional details
        val docRows = buildList {
            if (data.issuingAuthority.isNotEmpty()) add(stringResource(R.string.passport_field_issuing_authority) to data.issuingAuthority)
            if (data.dateOfIssue.isNotEmpty()) add(stringResource(R.string.passport_field_date_of_issue) to data.dateOfIssue)
            if (data.endorsements.isNotEmpty()) add(stringResource(R.string.passport_field_endorsements) to data.endorsements)
            if (data.optionalDetails.isNotEmpty()) add(stringResource(R.string.passport_field_optional_details) to data.optionalDetails)
            if (data.personsToNotify.isNotEmpty()) add(stringResource(R.string.passport_field_emergency_contact) to data.personsToNotify)
        }
        if (docRows.isNotEmpty()) {
            SectionCard {
                SectionHeader(
                    title = stringResource(R.string.passport_section_document),
                    icon = Icons.Rounded.Description,
                )
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = ext.divider)
                docRows.forEachIndexed { idx, (label, value) ->
                    KeyValueRow(
                        label = label,
                        value = value,
                        showDivider = idx < docRows.lastIndex,
                    )
                }
            }
        }

        // DG7 Displayed signature (rendered on clean paper backing for dark-mode readability)
        if (data.signature != null) {
            SectionCard {
                SectionHeader(
                    title = stringResource(R.string.passport_section_signature),
                    icon = Icons.Rounded.Draw,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = Color.White,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ext.cardBorder),
                ) {
                    Image(
                        bitmap = data.signature.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                }
            }
        }

        if (bottomAction != null) {
            Spacer(modifier = Modifier.height(4.dp))
            bottomAction()
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun CertificateStatusBadge(check: CertificateCheck?) {
    val ext = NFCardThemeDefaults.extendedColors
    val (bg, fg, icon, label) = when {
        check == null -> Quad(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.AutoMirrored.Rounded.HelpOutline,
            stringResource(R.string.passport_cert_badge_unknown),
        )
        check.isAffected -> Quad(
            ext.dangerContainer,
            ext.danger,
            Icons.Rounded.Warning,
            stringResource(R.string.passport_cert_badge_affected),
        )
        else -> Quad(
            ext.verifiedContainer,
            ext.verified,
            Icons.Rounded.CheckCircle,
            stringResource(R.string.passport_cert_badge_ok),
        )
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun CertificateWarningBanner(check: CertificateCheck) {
    val ext = NFCardThemeDefaults.extendedColors
    SectionCard(
        containerColor = ext.dangerContainer,
        borderColor = ext.danger.copy(alpha = 0.35f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = ext.danger,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.passport_cert_warning_title),
                style = MaterialTheme.typography.titleMedium,
                color = ext.onDangerContainer,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            check.issues.forEach { issue ->
                val issueIcon = when (issue) {
                    CertificateIssue.REVOKED -> Icons.Rounded.Block
                    CertificateIssue.CLOSE_PRIMES, CertificateIssue.SHARED_PRIME -> Icons.Rounded.KeyOff
                }
                val issueText = stringResource(
                    when (issue) {
                        CertificateIssue.REVOKED -> R.string.passport_cert_issue_revoked
                        CertificateIssue.CLOSE_PRIMES -> R.string.passport_cert_issue_close_primes
                        CertificateIssue.SHARED_PRIME -> R.string.passport_cert_issue_shared_prime
                    }
                )
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = issueIcon,
                        contentDescription = null,
                        tint = ext.danger,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = issueText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.onDangerContainer,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = ext.danger.copy(alpha = 0.2f))
        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.passport_cert_warning_advice),
            style = MaterialTheme.typography.bodySmall,
            color = ext.onDangerContainer.copy(alpha = 0.9f),
            lineHeight = 19.sp,
        )
    }
}

@Composable
private fun CertificateCheckCard(check: CertificateCheck?) {
    val ext = NFCardThemeDefaults.extendedColors
    var expanded by rememberSaveable { mutableStateOf(false) }

    SectionCard {
        SectionHeader(
            title = stringResource(R.string.passport_section_certificate),
            icon = Icons.Rounded.Security,
        )
        Spacer(modifier = Modifier.height(12.dp))

        val (statusBg, statusIconColor, statusTextColor, statusIcon, statusHeadline) = when {
            check == null -> Quint(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.onSurfaceVariant,
                MaterialTheme.colorScheme.onSurfaceVariant,
                Icons.Rounded.GppMaybe,
                stringResource(R.string.passport_cert_unavailable),
            )
            check.isAffected -> Quint(
                ext.dangerContainer,
                ext.danger,
                ext.onDangerContainer,
                Icons.Rounded.GppBad,
                stringResource(R.string.passport_cert_affected),
            )
            else -> Quint(
                ext.verifiedContainer,
                ext.verified,
                ext.onVerifiedContainer,
                Icons.Rounded.VerifiedUser,
                stringResource(R.string.passport_cert_not_affected),
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = statusBg,
            shape = RoundedCornerShape(12.dp),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = null,
                    tint = statusIconColor,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = statusHeadline,
                        style = MaterialTheme.typography.titleSmall,
                        color = statusTextColor,
                    )
                    if (check != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.passport_cert_scope),
                            style = MaterialTheme.typography.bodySmall,
                            color = statusTextColor.copy(alpha = 0.8f),
                        )
                    }
                }
            }
        }

        if (check != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        if (expanded) R.string.passport_cert_hide_details else R.string.passport_cert_show_details
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = ext.divider)
                    KeyValueRow(
                        label = stringResource(R.string.passport_field_cert_serial),
                        value = check.serialNumber,
                        monospaceValue = true,
                        showDivider = check.subject.isNotEmpty(),
                    )
                    if (check.subject.isNotEmpty()) {
                        KeyValueRow(
                            label = stringResource(R.string.passport_field_cert_subject),
                            value = check.subject,
                            showDivider = false,
                        )
                    }
                }
            }
        }
    }
}

private data class Quint<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E,
)

@Composable
private fun PassportError(
    error: String?,
    onRetry: () -> Unit,
    onEditMrz: () -> Unit,
) {
    val ext = NFCardThemeDefaults.extendedColors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            modifier = Modifier.size(80.dp),
            shape = CircleShape,
            color = ext.dangerContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = ext.danger,
                    modifier = Modifier.size(38.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = stringResource(R.string.passport_error),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        if (error != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onEditMrz,
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.passport_edit_mrz))
            }
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.passport_retry))
            }
        }
    }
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
