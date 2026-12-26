package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.platform.PairingPinGenerator
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.StatusRed
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen consented CameraX + ZXing QR code scanner for HomeLink household pairing.
 * Always displays an explicit camera-active indicator and closes immediately once decoded or dismissed.
 */
@Composable
fun QrScannerDialog(
    onScanned: (PairingPinGenerator.ParsedPairingInvite) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var scanError by remember { mutableStateOf<String?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    val decodedOnce = remember { AtomicBoolean(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            scanError = "Camera permission is required to scan a pairing QR code."
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(text = "CAMERA ACTIVE", color = StatusRed, icon = Icons.Rounded.QrCodeScanner)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (boundCamera?.cameraInfo?.hasFlashUnit() == true) {
                            IconButton(
                                onClick = {
                                    val next = !torchOn
                                    torchOn = next
                                    boundCamera?.cameraControl?.enableTorch(next)
                                },
                                modifier = Modifier.testTag("qr_scanner_torch_button")
                            ) {
                                Icon(
                                    if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                    contentDescription = if (torchOn) "Turn flash off" else "Turn flash on"
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("qr_scanner_close_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close scanner")
                        }
                    }
                }

                Text(
                    "Scan Household Pairing QR",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Point the camera at the QR code shown on the Parent device. The invite code and 6-digit PIN will fill automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (hasCameraPermission) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        QrCameraPreview(
                            onCameraBound = { boundCamera = it },
                            onRawDecoded = { raw ->
                                val parsed = PairingPinGenerator.parsePairingUri(raw)
                                if (parsed != null) {
                                    if (decodedOnce.compareAndSet(false, true)) {
                                        onScanned(parsed)
                                    }
                                } else {
                                    scanError = "QR code is not a valid HomeLink pairing invite."
                                }
                            },
                            onError = { msg -> scanError = msg },
                            lifecycleOwner = lifecycleOwner
                        )
                        // Visual viewfinder border
                        Box(
                            modifier = Modifier
                                .size(196.dp)
                                .border(
                                    BorderStroke(2.5.dp, IndigoPrimary.copy(alpha = 0.9f)),
                                    RoundedCornerShape(20.dp)
                                )
                        )
                    }
                } else {
                    HomeLinkCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Rounded.QrCodeScanner,
                                contentDescription = null,
                                tint = IndigoPrimary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                "Camera access is needed only while this scanner is open.",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                                modifier = Modifier.testTag("qr_scanner_grant_camera_button")
                            ) {
                                Text("Grant Camera Permission")
                            }
                        }
                    }
                }

                if (scanError != null) {
                    Text(
                        text = scanError!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusRed,
                        textAlign = TextAlign.Center
                    )
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enter Code Manually Instead")
                }
            }
        }
    }
}

@Composable
private fun QrCameraPreview(
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    onCameraBound: (Camera) -> Unit,
    onRawDecoded: (String) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val previewView = remember { PreviewView(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val reader = remember {
        MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true
                )
            )
        }
    }

    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        val listener = Runnable {
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    val decoded = decodeQrFromProxy(imageProxy, reader)
                    imageProxy.close()
                    if (decoded != null) {
                        ContextCompat.getMainExecutor(context).execute {
                            onRawDecoded(decoded)
                        }
                    }
                }
                provider.unbindAll()
                val camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
                onCameraBound(camera)
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Unable to start camera preview.")
            }
        }
        future.addListener(listener, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { future.get().unbindAll() }
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize()
    )
}

private fun decodeQrFromProxy(imageProxy: ImageProxy, reader: MultiFormatReader): String? {
    val plane = imageProxy.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val data = ByteArray(buffer.remaining())
    buffer.get(data)

    val width = imageProxy.width
    val height = imageProxy.height
    val rowStride = plane.rowStride

    // Copy Y-plane respecting rowStride for accurate ZXing luminance decoding
    val yData = if (rowStride == width) {
        data
    } else {
        ByteArray(width * height).also { out ->
            for (row in 0 until height) {
                val srcOffset = row * rowStride
                val copyLen = minOf(width, data.size - srcOffset).coerceAtLeast(0)
                if (copyLen > 0) {
                    System.arraycopy(data, srcOffset, out, row * width, copyLen)
                }
            }
        }
    }

    val source = PlanarYUVLuminanceSource(
        yData,
        width,
        height,
        0,
        0,
        width,
        height,
        false
    )
    return try {
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        reader.decodeWithState(bitmap).text
    } catch (_: NotFoundException) {
        null
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}
