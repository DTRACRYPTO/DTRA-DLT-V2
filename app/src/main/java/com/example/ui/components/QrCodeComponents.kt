package com.example.ui.components

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.LatticeCyan
import com.example.ui.theme.QuantumTeal
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class QrScanMode {
    DTRA_ADDRESS,
    PEER_INVITE
}

/**
 * Compact crisp QR code thumbnail for permanent wallet addresses and P2P invite URIs.
 * Tapping opens [QrExpandedDialog] with a large scannable QR code and copy action.
 * Always keeps at least a 48.dp x 48.dp touch target for accessibility.
 */
@Composable
fun ExpandableTinyQrCode(
    value: String,
    dialogTitle: String,
    dialogSubtitle: String,
    modifier: Modifier = Modifier,
    thumbnailSize: Dp = 48.dp,
    accentColor: Color = EmeraldVerified,
    testTag: String = "tiny_qr_code",
    expandDialogTestTag: String = "expanded_qr_dialog"
) {
    if (value.isBlank()) return
    var showExpanded by remember { mutableStateOf(false) }

    val qrBitmap = remember(value) {
        QrCodeUtils.generateQrBitmap(content = value, sizePx = 220)
    }

    val touchSize = if (thumbnailSize < 48.dp) 48.dp else thumbnailSize
    val expandCd = stringResource(R.string.qr_expand_cd)

    Surface(
        modifier = modifier
            .size(touchSize)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = { showExpanded = true })
            .testTag(testTag),
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.7f)),
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            contentAlignment = Alignment.Center
        ) {
            if (qrBitmap != null) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = expandCd,
                    contentScale = ContentScale.Fit,
                    filterQuality = FilterQuality.None,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = expandCd,
                    tint = Color.Black,
                    modifier = Modifier.size(24.dp)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenInFull,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(9.dp)
                )
            }
        }
    }

    if (showExpanded) {
        QrExpandedDialog(
            title = dialogTitle,
            subtitle = dialogSubtitle,
            value = value,
            accentColor = accentColor,
            testTag = expandDialogTestTag,
            onDismiss = { showExpanded = false }
        )
    }
}

/**
 * Full-size high-contrast QR dialog for reliable camera-to-screen scanning.
 */
@Composable
fun QrExpandedDialog(
    title: String,
    subtitle: String,
    value: String,
    onDismiss: () -> Unit,
    accentColor: Color = EmeraldVerified,
    testTag: String = "expanded_qr_dialog"
) {
    val context = LocalContext.current
    val largeBitmap = remember(value) {
        QrCodeUtils.generateQrBitmap(content = value, sizePx = 768)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .testTag(testTag),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("expanded_qr_close_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.qr_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(2.dp, accentColor.copy(alpha = 0.8f)),
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .aspectRatio(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (largeBitmap != null) {
                            Image(
                                bitmap = largeBitmap.asImageBitmap(),
                                contentDescription = title,
                                contentScale = ContentScale.Fit,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = title,
                                tint = Color.Black,
                                modifier = Modifier.size(64.dp)
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        color = accentColor,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("expanded_qr_close_button")
                    ) {
                        Text(stringResource(R.string.qr_close))
                    }
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText(title, value))
                            Toast.makeText(context, "Copied to clipboard!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("expanded_qr_copy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.qr_copy_value))
                    }
                }
            }
        }
    }
}

/**
 * Offline CameraX + ZXing QR code scanner dialog with runtime CAMERA permission handling,
 * crisp scanning reticle, optional flashlight toggle, and strict format validation.
 */
@Composable
fun QrScannerDialog(
    mode: QrScanMode,
    onResult: (String) -> Unit,
    onDismiss: () -> Unit,
    testTag: String = "qr_scanner_dialog"
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val latestOnResult by rememberUpdatedState(onResult)

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var invalidHint by remember { mutableStateOf<String?>(null) }
    var lastHintTimeMs by remember { mutableLongStateOf(0L) }
    val invalidAddressMsg = stringResource(R.string.qr_invalid_address)
    val invalidPeerMsg = stringResource(R.string.qr_invalid_peer)
    val lifecycleOwner = LocalLifecycleOwner.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequested = true
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequested) {
            permissionRequested = true
            runCatching {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.message ?: "Unable to request camera permission.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val title = when (mode) {
        QrScanMode.DTRA_ADDRESS -> stringResource(R.string.qr_scanner_title_address)
        QrScanMode.PEER_INVITE -> stringResource(R.string.qr_scanner_title_peer)
    }
    val hint = when (mode) {
        QrScanMode.DTRA_ADDRESS -> stringResource(R.string.qr_scanner_hint_address)
        QrScanMode.PEER_INVITE -> stringResource(R.string.qr_scanner_hint_peer)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag(testTag),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, LatticeCyan.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("qr_scanner_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.qr_close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (hasCameraPermission) {
                    CameraQrPreviewBox(
                        onRawQrDecoded = { raw ->
                            val extracted = when (mode) {
                                QrScanMode.DTRA_ADDRESS -> QrCodeUtils.extractDtraAddress(raw)
                                QrScanMode.PEER_INVITE -> QrCodeUtils.extractPeerInviteOrEndpoint(raw)
                            }
                            if (extracted != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnResult(extracted)
                                true
                            } else {
                                val now = System.currentTimeMillis()
                                if (now - lastHintTimeMs > 1800L) {
                                    lastHintTimeMs = now
                                    invalidHint = when (mode) {
                                        QrScanMode.DTRA_ADDRESS -> invalidAddressMsg
                                        QrScanMode.PEER_INVITE -> invalidPeerMsg
                                    }
                                }
                                false
                            }
                        }
                    )

                    if (invalidHint != null) {
                        Text(
                            text = invalidHint.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = AmberWarning,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("qr_scanner_invalid_hint")
                        )
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = null,
                                tint = LatticeCyan,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.qr_camera_permission_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.qr_camera_permission_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    runCatching {
                                        permissionLauncher.launch(Manifest.permission.CAMERA)
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            err.message ?: "Unable to request camera permission.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = QuantumTeal),
                                modifier = Modifier.testTag("qr_grant_camera_button")
                            ) {
                                Text(stringResource(R.string.qr_camera_grant_button))
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(
                                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                            Uri.fromParts("package", context.packageName, null)
                                        )
                                        context.startActivity(intent)
                                    }.onFailure {
                                        Toast.makeText(
                                            context,
                                            "Unable to open app settings.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier.testTag("qr_open_settings_button")
                            ) {
                                Text(stringResource(R.string.qr_camera_settings_button))
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.qr_close))
                }
            }
        }
    }
}

@Composable
private fun CameraQrPreviewBox(
    onRawQrDecoded: (String) -> Boolean
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestCallback by rememberUpdatedState(onRawQrDecoded)

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val scanConsumed = remember { AtomicBoolean(false) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, previewView) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        var isDisposed = false
        var boundProvider: ProcessCameraProvider? = null
        var boundAnalysis: ImageAnalysis? = null

        val cameraProviderFutureResult = runCatching { ProcessCameraProvider.getInstance(context) }
        cameraProviderFutureResult.onSuccess { cameraProviderFuture ->
            cameraProviderFuture.addListener({
                if (isDisposed) return@addListener
                runCatching {
                    val provider = cameraProviderFuture.get()
                    if (isDisposed) return@runCatching
                    boundProvider = provider
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analyzerUseCase ->
                            analyzerUseCase.setAnalyzer(analysisExecutor) { imageProxy ->
                                try {
                                    if (!isDisposed && !scanConsumed.get()) {
                                        val text = QrCodeUtils.decodeQrFromImageProxy(imageProxy)
                                        if (!text.isNullOrBlank()) {
                                            mainExecutor.execute {
                                                if (!isDisposed && !scanConsumed.get() && latestCallback(text)) {
                                                    scanConsumed.set(true)
                                                }
                                            }
                                        }
                                    }
                                } catch (_: Exception) {
                                    // Ignore malformed frame buffers so analyzer thread never crashes app
                                } finally {
                                    imageProxy.close()
                                }
                            }
                        }
                    boundAnalysis = analysis

                    provider.unbindAll()
                    val selector = when {
                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> throw IllegalStateException("No camera hardware available on this device.")
                    }
                    camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                }.onFailure { err ->
                    if (!isDisposed) {
                        cameraError = err.message ?: "Unable to start camera preview."
                    }
                }
            }, mainExecutor)
        }.onFailure { err ->
            cameraError = err.message ?: "Camera service is unavailable on this device."
        }

        onDispose {
            isDisposed = true
            runCatching { boundAnalysis?.clearAnalyzer() }
            runCatching { boundProvider?.unbindAll() }
            runCatching { analysisExecutor.shutdown() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
    ) {
        if (cameraError != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CameraAlt,
                    contentDescription = null,
                    tint = AmberWarning,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = cameraError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Crisp translucent mask with rounded scan cutout and corner brackets
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(alpha = 0.99f)
            ) {
                val frameSide = size.minDimension * 0.68f
                val left = (size.width - frameSide) / 2f
                val top = (size.height - frameSide) / 2f
                val radius = 16.dp.toPx()

                drawRect(color = Color.Black.copy(alpha = 0.45f))
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(left, top),
                    size = Size(frameSide, frameSide),
                    cornerRadius = CornerRadius(radius, radius),
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = QuantumTeal.copy(alpha = 0.4f),
                    topLeft = Offset(left, top),
                    size = Size(frameSide, frameSide),
                    cornerRadius = CornerRadius(radius, radius),
                    style = Stroke(width = 1.5.dp.toPx())
                )

                val bracketLen = 28.dp.toPx()
                val stroke = 4.dp.toPx()
                val right = left + frameSide
                val bottom = top + frameSide
                val bracketColor = LatticeCyan

                // Top-left
                drawLine(bracketColor, Offset(left, top + bracketLen), Offset(left, top + radius / 2f), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(left + radius / 2f, top), Offset(left + bracketLen, top), stroke, StrokeCap.Round)
                // Top-right
                drawLine(bracketColor, Offset(right - bracketLen, top), Offset(right - radius / 2f, top), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(right, top + radius / 2f), Offset(right, top + bracketLen), stroke, StrokeCap.Round)
                // Bottom-left
                drawLine(bracketColor, Offset(left, bottom - bracketLen), Offset(left, bottom - radius / 2f), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(left + radius / 2f, bottom), Offset(left + bracketLen, bottom), stroke, StrokeCap.Round)
                // Bottom-right
                drawLine(bracketColor, Offset(right - bracketLen, bottom), Offset(right - radius / 2f, bottom), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(right, bottom - radius / 2f), Offset(right, bottom - bracketLen), stroke, StrokeCap.Round)
            }

            if (camera?.cameraInfo?.hasFlashUnit() == true) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    IconButton(
                        onClick = {
                            val next = !torchEnabled
                            runCatching {
                                camera?.cameraControl?.enableTorch(next)
                                torchEnabled = next
                            }
                        },
                        modifier = Modifier.testTag("qr_toggle_torch_button")
                    ) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Filled.FlashOff else Icons.Filled.FlashOn,
                            contentDescription = stringResource(R.string.qr_toggle_torch_cd),
                            tint = if (torchEnabled) AmberWarning else Color.White
                        )
                    }
                }
            }
        }
    }
}
