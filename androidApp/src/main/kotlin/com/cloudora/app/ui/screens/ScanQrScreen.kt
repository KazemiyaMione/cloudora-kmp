package com.cloudora.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Size as AndroidSize
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn as AndroidXOptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentPasteGo
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cloudora.app.ui.theme.ExpressiveIconBadge
import com.cloudora.app.ui.theme.ExpressiveTonalCard
import com.cloudora.app.ui.theme.LocalExpressiveShapes
import com.cloudora.app.viewmodel.CloudoraUiState
import com.cloudora.app.viewmodel.CloudoraViewModel
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanQrScreen(
    uiState: CloudoraUiState,
    viewModel: CloudoraViewModel,
    onDeviceResolved: (String) -> Unit,
) {
    val context = LocalContext.current
    val shapes = LocalExpressiveShapes.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA,
            ) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var isScanning by remember { mutableStateOf(true) }
    var torchEnabled by remember { mutableStateOf(false) }
    var lastScannedRaw by remember { mutableStateOf<String?>(null) }
    var galleryError by remember { mutableStateOf<String?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var manualInput by rememberSaveable { mutableStateOf("") }

    val scanningGate = remember { AtomicBoolean(true) }
    val coroutineScope = rememberCoroutineScope()

    val galleryScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { galleryScanner.close() }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        if (granted) {
            cameraError = null
            scanningGate.set(true)
            isScanning = true
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        galleryError = null
        coroutineScope.launch {
            val raw = scanGalleryImageMultiPass(context, uri, galleryScanner)
            if (!raw.isNullOrBlank()) {
                isScanning = false
                scanningGate.set(false)
                lastScannedRaw = raw
                viewModel.resolveQrCode(raw, onDeviceResolved)
            } else {
                galleryError = "未在所选图片中识别到二维码，请确保二维码清晰完整或裁剪后重试"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("扫码识别设备") },
                actions = {
                    FilledTonalIconButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "从相册识别二维码",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (uiState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (hasCameraPermission && cameraError == null) {
                    ExpressiveTonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(310.dp)
                                    .clip(shapes.cardShape),
                            ) {
                                QrCameraPreview(
                                    scanningGate = scanningGate,
                                    torchEnabled = torchEnabled,
                                    onQrDetected = { raw ->
                                        isScanning = false
                                        lastScannedRaw = raw
                                        galleryError = null
                                        viewModel.resolveQrCode(raw, onDeviceResolved)
                                    },
                                    onCameraError = { err ->
                                        cameraError = err
                                    },
                                )

                                // Viewfinder frame + animated scan beam
                                ScannerViewfinderOverlay(
                                    isScanning = isScanning,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                )

                                // Top-right torch & gallery controls
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    FilledTonalIconButton(
                                        onClick = { torchEnabled = !torchEnabled },
                                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = if (torchEnabled) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                Color.Black.copy(alpha = 0.52f)
                                            },
                                            contentColor = if (torchEnabled) {
                                                MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                Color.White
                                            },
                                        ),
                                    ) {
                                        Icon(
                                            imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                            contentDescription = if (torchEnabled) "关闭手电筒" else "打开手电筒",
                                        )
                                    }
                                }

                                // Bottom status pill
                                val statusText = when {
                                    isScanning -> "轻触画面对焦 · 将二维码置于框内"
                                    uiState.isLoading -> "正在解析设备二维码..."
                                    else -> "扫码已暂停 · 点击下方重新扫码"
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.62f),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(12.dp),
                                ) {
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        lastScannedRaw = null
                                        galleryError = null
                                        scanningGate.set(true)
                                        isScanning = true
                                    },
                                    shape = shapes.buttonShape,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("重新扫码")
                                }

                                OutlinedButton(
                                    onClick = {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    },
                                    shape = shapes.buttonShape,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoLibrary,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("相册选图")
                                }
                            }
                        }
                    }
                } else {
                    ExpressiveTonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExpressiveIconBadge(
                                icon = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                size = 56.dp,
                                scalloped = true,
                            )
                            Text(
                                text = if (cameraError != null) "相机暂不可用" else "需要相机权限进行扫码",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = cameraError
                                    ?: "授予相机权限后可直接扫描设备二维码；也可以点击右上角从相册选图，或在下方手动输入链接。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = {
                                    cameraError = null
                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                },
                                shape = shapes.buttonShape,
                            ) {
                                Text(if (cameraError != null) "重试打开相机" else "授予相机权限")
                            }
                        }
                    }
                }

                // Show full scanned raw content (selectable + one-tap fill into manual input)
                if (!lastScannedRaw.isNullOrBlank() || !galleryError.isNullOrBlank()) {
                    ExpressiveTonalCard(
                        containerColor = if (galleryError != null) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = if (galleryError != null) "图片识别提示" else "最近识别到的原始内容",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (galleryError != null) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                            )
                            SelectionContainer {
                                Text(
                                    text = galleryError ?: lastScannedRaw.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (galleryError != null) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    },
                                )
                            }
                            if (!lastScannedRaw.isNullOrBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            manualInput = lastScannedRaw.orEmpty()
                                        },
                                        shape = shapes.buttonShape,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentPasteGo,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("填入下方输入框")
                                    }
                                }
                            }
                        }
                    }
                }

                // Always-available manual input card
                ExpressiveTonalCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            ExpressiveIconBadge(
                                icon = Icons.Rounded.QrCodeScanner,
                                contentDescription = null,
                                size = 38.dp,
                                scalloped = true,
                            )
                            Column {
                                Text(
                                    text = "手动输入二维码链接或设备号",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "支持完整链接、短链跳转或 15 位设备号",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        OutlinedTextField(
                            value = manualInput,
                            onValueChange = { manualInput = it },
                            label = { Text("二维码 URL / 设备 ID") },
                            placeholder = { Text("例如：https://cloud.hnkzy.com/h5/?atype=1&id=...") },
                            singleLine = false,
                            maxLines = 3,
                            shape = shapes.inputShape,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Button(
                            onClick = {
                                val trimmed = manualInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    viewModel.resolveQrCode(trimmed, onDeviceResolved)
                                }
                            },
                            enabled = manualInput.isNotBlank() && !uiState.isLoading,
                            shape = shapes.buttonShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text("识别 / 进入设备")
                        }
                    }
                }

                uiState.lastQrResult?.dev?.let { resolvedDev ->
                    ExpressiveTonalCard(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        onClick = {
                            resolvedDev.id?.takeIf { it.isNotBlank() }?.let(onDeviceResolved)
                        },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "上次解析设备（点击进入）",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = "${resolvedDev.name ?: "未命名设备"} (${resolvedDev.id ?: "--"})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScannerViewfinderOverlay(
    isScanning: Boolean,
    accentColor: Color,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "scan_beam")
    val beamProgress by infiniteTransition.animateFloat(
        initialValue = 0.15f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "beam_y",
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        val frameSize = size.minDimension * 0.64f
        val left = (size.width - frameSize) / 2f
        val top = (size.height - frameSize) / 2f - 10.dp.toPx()
        val right = left + frameSize
        val bottom = top + frameSize
        val cornerLen = 24.dp.toPx()
        val stroke = 4.dp.toPx()

        // 4 expressive rounded-cap corner brackets
        val bracketColor = accentColor
        // Top-left
        drawLine(bracketColor, Offset(left, top), Offset(left + cornerLen, top), stroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(left, top), Offset(left, top + cornerLen), stroke, StrokeCap.Round)
        // Top-right
        drawLine(bracketColor, Offset(right - cornerLen, top), Offset(right, top), stroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(right, top), Offset(right, top + cornerLen), stroke, StrokeCap.Round)
        // Bottom-left
        drawLine(bracketColor, Offset(left, bottom), Offset(left + cornerLen, bottom), stroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(left, bottom - cornerLen), Offset(left, bottom), stroke, StrokeCap.Round)
        // Bottom-right
        drawLine(bracketColor, Offset(right - cornerLen, bottom), Offset(right, bottom), stroke, StrokeCap.Round)
        drawLine(bracketColor, Offset(right, bottom - cornerLen), Offset(right, bottom), stroke, StrokeCap.Round)

        // Animated scan line
        if (isScanning) {
            val y = top + frameSize * beamProgress
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, accentColor, Color.Transparent),
                    startX = left + 8.dp.toPx(),
                    endX = right - 8.dp.toPx(),
                ),
                start = Offset(left + 8.dp.toPx(), y),
                end = Offset(right - 8.dp.toPx(), y),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@AndroidXOptIn(ExperimentalGetImage::class)
@Composable
private fun QrCameraPreview(
    scanningGate: AtomicBoolean,
    torchEnabled: Boolean,
    onQrDetected: (String) -> Unit,
    onCameraError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_AZTEC,
                Barcode.FORMAT_CODE_128,
            )
            .build()
        BarcodeScanning.getClient(options)
    }

    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { boundCamera?.cameraControl?.enableTorch(false) }
            runCatching { boundCameraProvider?.unbindAll() }
            runCatching { barcodeScanner.close() }
            runCatching { analysisExecutor.shutdown() }
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        update = {
            runCatching {
                boundCamera?.cameraControl?.enableTorch(torchEnabled)
            }
        },
        factory = { viewContext ->
            val previewView = PreviewView(viewContext).apply {
                // COMPATIBLE (TextureView) avoids SurfaceView window punch-through ghosting
                // when switching tabs in Compose NavHost.
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }

            // Tap-to-focus on preview
            previewView.setOnTouchListener { v, event ->
                if (event.action == MotionEvent.ACTION_UP) {
                    val camera = boundCamera
                    if (camera != null) {
                        val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                            .setAutoCancelDuration(3, TimeUnit.SECONDS)
                            .build()
                        runCatching { camera.cameraControl.startFocusAndMetering(action) }
                    }
                    v.performClick()
                }
                true
            }

            val cameraProviderFuture = ProcessCameraProvider.getInstance(viewContext)
            cameraProviderFuture.addListener(
                {
                    try {
                        val cameraProvider = cameraProviderFuture.get()
                        boundCameraProvider = cameraProvider

                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }

                        val resolutionSelector = ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    AndroidSize(1280, 720),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                                ),
                            )
                            .build()

                        val imageAnalysis = ImageAnalysis.Builder()
                            .setResolutionSelector(resolutionSelector)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()

                        imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                            val mediaImage = imageProxy.image
                            if (mediaImage == null || !scanningGate.get()) {
                                imageProxy.close()
                                return@setAnalyzer
                            }
                            val inputImage = InputImage.fromMediaImage(
                                mediaImage,
                                imageProxy.imageInfo.rotationDegrees,
                            )
                            barcodeScanner.process(inputImage)
                                .addOnSuccessListener { barcodes ->
                                    val rawValue = barcodes
                                        .firstOrNull { !it.rawValue.isNullOrBlank() }
                                        ?.rawValue
                                    if (!rawValue.isNullOrBlank() && scanningGate.compareAndSet(true, false)) {
                                        mainExecutor.execute {
                                            onQrDetected(rawValue)
                                        }
                                    }
                                }
                                .addOnCompleteListener {
                                    imageProxy.close()
                                }
                        }

                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageAnalysis,
                        )
                        boundCamera = camera
                        runCatching { camera.cameraControl.enableTorch(torchEnabled) }
                    } catch (e: Exception) {
                        onCameraError(e.message ?: "无法启动相机预览，请使用下方手动输入")
                    }
                },
                mainExecutor,
            )
            previewView
        },
    )
}

/**
 * Robust multi-pass gallery QR decoder:
 * 1) Decodes bitmap via ContentResolver with safe downsampling (handles Photo Picker URIs & huge 4K photos).
 * 2) Tries full image (up to 1600px), then 960px downscaled, then center 70% crop, and finally InputImage.fromFilePath.
 */
private suspend fun scanGalleryImageMultiPass(
    context: Context,
    uri: Uri,
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner,
): String? = withContext(Dispatchers.IO) {
    val bitmapsToRecycle = mutableListOf<Bitmap>()
    try {
        val decoded = decodeSampledBitmap(context, uri, maxSide = 1600)
        if (decoded != null) {
            bitmapsToRecycle.add(decoded)

            // Pass 1: full decoded bitmap
            processBitmapForQr(scanner, decoded)?.let { return@withContext it }

            // Pass 2: smaller scale (MLKit sometimes handles dense QR better at ~960px)
            if (maxOf(decoded.width, decoded.height) > 960) {
                val scale = 960f / maxOf(decoded.width, decoded.height).toFloat()
                val smaller = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
                bitmapsToRecycle.add(smaller)
                processBitmapForQr(scanner, smaller)?.let { return@withContext it }
            }

            // Pass 3: center 70% crop (helps when QR is embedded in a full-screen screenshot)
            val cropW = (decoded.width * 0.72f).toInt().coerceAtLeast(1)
            val cropH = (decoded.height * 0.72f).toInt().coerceAtLeast(1)
            val startX = ((decoded.width - cropW) / 2).coerceAtLeast(0)
            val startY = ((decoded.height - cropH) / 2).coerceAtLeast(0)
            val centerCrop = Bitmap.createBitmap(decoded, startX, startY, cropW, cropH)
            bitmapsToRecycle.add(centerCrop)
            processBitmapForQr(scanner, centerCrop)?.let { return@withContext it }
        }

        // Pass 4: fallback to MLKit's native EXIF-aware file path loader
        val fileImage = runCatching { InputImage.fromFilePath(context, uri) }.getOrNull()
        if (fileImage != null) {
            processInputImageForQr(scanner, fileImage)?.let { return@withContext it }
        }
        null
    } finally {
        bitmapsToRecycle.forEach { runCatching { if (!it.isRecycled) it.recycle() } }
    }
}

private fun decodeSampledBitmap(context: Context, uri: Uri, maxSide: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sampleSize = 1
    val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
    while (maxDim > 0 && (maxDim / sampleSize) > maxSide * 2) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        ?: return@runCatching null
    val curMax = maxOf(raw.width, raw.height)
    if (curMax > maxSide) {
        val scale = maxSide.toFloat() / curMax.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            raw,
            (raw.width * scale).toInt().coerceAtLeast(1),
            (raw.height * scale).toInt().coerceAtLeast(1),
            true,
        )
        raw.recycle()
        scaled
    } else {
        raw
    }
}.getOrNull()

private suspend fun processBitmapForQr(
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    bitmap: Bitmap,
): String? = processInputImageForQr(scanner, InputImage.fromBitmap(bitmap, 0))

private suspend fun processInputImageForQr(
    scanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    image: InputImage,
): String? = suspendCancellableCoroutine { cont ->
    scanner.process(image)
        .addOnSuccessListener { barcodes ->
            val value = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
            if (cont.isActive) cont.resume(value)
        }
        .addOnFailureListener {
            if (cont.isActive) cont.resume(null)
        }
}
