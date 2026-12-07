package com.senorita.app.ui.screens.order

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview as ComposePreview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import com.senorita.app.data.local.PreferencesManager
import com.senorita.app.data.repository.SenoritaRepository
import com.senorita.app.ui.theme.ErrorRed
import com.senorita.app.ui.theme.SENORITATheme
import com.senorita.app.ui.theme.SuccessGreen
import com.senorita.app.ui.viewmodel.OrderViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val CAMERA_PERMISSION_PREFERENCES = "camera_permission_preferences"
private const val CAMERA_PERMISSION_REQUESTED_KEY = "camera_permission_requested"
private const val DUPLICATE_SCAN_DEBOUNCE_MS = 2000L
private const val INVALID_FEEDBACK_RESET_MS = 2500L

private enum class CameraPermissionStatus {
    GRANTED,
    NOT_REQUESTED,
    DENIED,
    PERMANENTLY_DENIED
}

private enum class CameraPreviewStatus {
    INITIALIZING,
    READY,
    ERROR
}

private sealed interface ScanFeedbackState {
    data object Scanning : ScanFeedbackState
    data class Success(val tableNumber: String) : ScanFeedbackState
    data class Error(val message: String) : ScanFeedbackState
}

@Composable
fun ScanQrScreen(
    orderViewModel: OrderViewModel,
    onBackClick: () -> Unit,
    onScanComplete: () -> Unit
) {
    var tableNumber by rememberSaveable { mutableStateOf(orderViewModel.tableNumberInput) }
    var scanFeedback by remember { mutableStateOf<ScanFeedbackState>(ScanFeedbackState.Scanning) }
    var lastRawScan by remember { mutableStateOf<String?>(null) }
    var lastScanTimestamp by remember { mutableLongStateOf(0L) }

    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hapticFeedback = LocalHapticFeedback.current
    val permissionPreferences = remember(context) {
        context.getSharedPreferences(CAMERA_PERMISSION_PREFERENCES, Context.MODE_PRIVATE)
    }

    var cameraPermissionGranted by remember(context, isPreview) {
        mutableStateOf(
            if (isPreview) {
                false
            } else {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        )
    }
    var permissionRequestedBefore by remember(context) {
        mutableStateOf(permissionPreferences.getBoolean(CAMERA_PERMISSION_REQUESTED_KEY, false))
    }
    var permissionRequestInProgress by remember { mutableStateOf(false) }
    var permissionCheckVersion by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRequestInProgress = false
        cameraPermissionGranted = granted
    }

    val requestCameraPermission: () -> Unit = {
        permissionRequestedBefore = true
        permissionPreferences.edit()
            .putBoolean(CAMERA_PERMISSION_REQUESTED_KEY, true)
            .apply()
        permissionRequestInProgress = true
        permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    // Ask on first entry
    LaunchedEffect(cameraPermissionGranted, permissionRequestedBefore, isPreview) {
        if (!isPreview && !cameraPermissionGranted && !permissionRequestedBefore && !permissionRequestInProgress) {
            requestCameraPermission()
        }
    }

    // Auto-reset error message so user can continue scanning cleanly
    LaunchedEffect(scanFeedback) {
        if (scanFeedback is ScanFeedbackState.Error) {
            delay(INVALID_FEEDBACK_RESET_MS)
            scanFeedback = ScanFeedbackState.Scanning
        }
    }

    // Recheck permission when returning from Settings after a permanent denial.
    DisposableEffect(lifecycleOwner, context, isPreview) {
        if (isPreview) {
            onDispose { }
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    cameraPermissionGranted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                    permissionCheckVersion++
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }

    val cameraPermissionStatus = remember(
        cameraPermissionGranted,
        permissionRequestedBefore,
        permissionCheckVersion
    ) {
        when {
            cameraPermissionGranted -> CameraPermissionStatus.GRANTED
            !permissionRequestedBefore -> CameraPermissionStatus.NOT_REQUESTED
            (context as? Activity)?.shouldShowRequestPermissionRationale(
                Manifest.permission.CAMERA
            ) == true -> CameraPermissionStatus.DENIED
            else -> CameraPermissionStatus.PERMANENTLY_DENIED
        }
    }

    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var previewStatus by remember { mutableStateOf(CameraPreviewStatus.INITIALIZING) }
    var previewError by remember { mutableStateOf<String?>(null) }
    var previewRetryCount by remember { mutableIntStateOf(0) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    val onQrDetectedCallback by rememberUpdatedState(newValue = { rawValue: String ->
        val now = System.currentTimeMillis()
        val isDuplicateWithinCooldown =
            rawValue == lastRawScan && now - lastScanTimestamp < DUPLICATE_SCAN_DEBOUNCE_MS
        if (!isDuplicateWithinCooldown) {
            lastRawScan = rawValue
            lastScanTimestamp = now

            when (val result = TableQrParser.parse(rawValue)) {
                is TableQrParseResult.Valid -> {
                    val shouldVibrate = tableNumber != result.tableNumber ||
                        scanFeedback !is ScanFeedbackState.Success
                    tableNumber = result.tableNumber
                    orderViewModel.setTableFromScan(result.tableNumber)
                    scanFeedback = ScanFeedbackState.Success(result.tableNumber)
                    if (shouldVibrate) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
                is TableQrParseResult.Invalid -> {
                    scanFeedback = ScanFeedbackState.Error(result.reason)
                }
            }
        }
    })

    LaunchedEffect(cameraPermissionGranted, previewRetryCount, isPreview) {
        if (isPreview || !cameraPermissionGranted) {
            cameraProvider = null
            boundCamera = null
            hasFlashUnit = false
            previewStatus = CameraPreviewStatus.INITIALIZING
            previewError = null
            return@LaunchedEffect
        }

        previewStatus = CameraPreviewStatus.INITIALIZING
        previewError = null
        try {
            cameraProvider = ProcessCameraProvider.getInstance(context.applicationContext)
                .await(ContextCompat.getMainExecutor(context))
        } catch (exception: Exception) {
            cameraProvider = null
            boundCamera = null
            hasFlashUnit = false
            previewStatus = CameraPreviewStatus.ERROR
            previewError = exception.localizedMessage ?: "Kamera tidak dapat dimulai."
        }
    }

    LaunchedEffect(boundCamera, orderViewModel.isFlashOn) {
        val camera = boundCamera ?: return@LaunchedEffect
        if (camera.cameraInfo.hasFlashUnit()) {
            camera.cameraControl.enableTorch(orderViewModel.isFlashOn)
        }
    }

    DisposableEffect(cameraProvider, previewView, lifecycleOwner, cameraPermissionGranted, previewRetryCount) {
        val provider = cameraProvider
        val view = previewView
        if (isPreview || !cameraPermissionGranted || provider == null || view == null) {
            onDispose { }
        } else {
            val previewUseCase = Preview.Builder().build()
            val analysisExecutor = Executors.newSingleThreadExecutor()
            val qrAnalyzer = TableQrCodeAnalyzer(
                callbackExecutor = ContextCompat.getMainExecutor(context),
                onQrDetected = { rawValue -> onQrDetectedCallback(rawValue) }
            )
            val imageAnalysisUseCase = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .apply {
                    setAnalyzer(analysisExecutor, qrAnalyzer)
                }

            var isBound = false
            val streamObserver = Observer<PreviewView.StreamState> { streamState ->
                if (streamState == PreviewView.StreamState.STREAMING) {
                    previewStatus = CameraPreviewStatus.READY
                    previewError = null
                } else if (streamState == PreviewView.StreamState.IDLE) {
                    previewStatus = CameraPreviewStatus.INITIALIZING
                }
            }
            view.previewStreamState.observe(lifecycleOwner, streamObserver)

            try {
                val cameraSelector = when {
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> throw IllegalStateException("Perangkat tidak memiliki kamera yang tersedia.")
                }

                previewUseCase.setSurfaceProvider(view.surfaceProvider)
                provider.unbindAll()
                val camera = provider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    previewUseCase,
                    imageAnalysisUseCase
                )
                boundCamera = camera
                hasFlashUnit = camera.cameraInfo.hasFlashUnit()
                if (hasFlashUnit && orderViewModel.isFlashOn) {
                    camera.cameraControl.enableTorch(true)
                }
                isBound = true
                previewStatus = CameraPreviewStatus.INITIALIZING
            } catch (exception: Exception) {
                boundCamera = null
                hasFlashUnit = false
                previewStatus = CameraPreviewStatus.ERROR
                previewError = exception.localizedMessage ?: "Kamera tidak dapat dimulai."
            }

            onDispose {
                view.previewStreamState.removeObserver(streamObserver)
                boundCamera?.takeIf { it.cameraInfo.hasFlashUnit() }?.cameraControl?.enableTorch(false)
                orderViewModel.isFlashOn = false
                boundCamera = null
                hasFlashUnit = false
                imageAnalysisUseCase.clearAnalyzer()
                if (isBound) {
                    provider.unbind(previewUseCase, imageAnalysisUseCase)
                }
                qrAnalyzer.close()
                analysisExecutor.shutdown()
            }
        }
    }

    val frameBorderColor = when (scanFeedback) {
        is ScanFeedbackState.Success -> SuccessGreen
        is ScanFeedbackState.Error -> ErrorRed
        ScanFeedbackState.Scanning -> MaterialTheme.colorScheme.primaryContainer
    }
    val frameBorderWidth = if (scanFeedback == ScanFeedbackState.Scanning) 2.dp else 3.dp

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary)
                    .statusBarsPadding()
                    .height(64.dp)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Kembali",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Text(
                    text = "Pilih Meja",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                IconButton(
                    onClick = { orderViewModel.isFlashOn = !orderViewModel.isFlashOn },
                    enabled = hasFlashUnit && previewStatus == CameraPreviewStatus.READY
                ) {
                    Icon(
                        imageVector = if (orderViewModel.isFlashOn) {
                            Icons.Filled.FlashOn
                        } else {
                            Icons.Filled.FlashOff
                        },
                        contentDescription = "Flashlight",
                        tint = if (hasFlashUnit && previewStatus == CameraPreviewStatus.READY) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.45f)
                        }
                    )
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFF21101F)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    Text(
                        text = "Scan QR meja untuk melanjutkan.",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )

                    Box(
                        modifier = Modifier.size(250.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (cameraPermissionStatus == CameraPermissionStatus.GRANTED) {
                            AndroidView(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(24.dp)),
                                factory = { viewContext ->
                                    PreviewView(viewContext).apply {
                                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                                        scaleType = PreviewView.ScaleType.FILL_CENTER
                                    }
                                },
                                update = { previewView = it }
                            )

                            when (previewStatus) {
                                CameraPreviewStatus.INITIALIZING -> CameraLoadingOverlay()
                                CameraPreviewStatus.READY -> Unit
                                CameraPreviewStatus.ERROR -> CameraErrorOverlay(
                                    message = previewError ?: "Kamera tidak dapat dimulai.",
                                    onRetry = { previewRetryCount++ }
                                )
                            }
                        } else {
                            CameraPermissionContent(
                                status = cameraPermissionStatus,
                                requestInProgress = permissionRequestInProgress,
                                onRequestPermission = requestCameraPermission,
                                onOpenSettings = {
                                    val settingsIntent = Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    )
                                    context.startActivity(settingsIntent)
                                }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .border(
                                    width = frameBorderWidth,
                                    color = frameBorderColor,
                                    shape = RoundedCornerShape(24.dp)
                                )
                        )
                    }

                    ScanStatusBadge(feedback = scanFeedback)
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "Atau masukkan nomor meja secara manual",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Nomor meja",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = tableNumber,
                            onValueChange = { updated ->
                                tableNumber = updated
                                val successState = scanFeedback as? ScanFeedbackState.Success
                                if (successState != null && successState.tableNumber != updated.trim().uppercase()) {
                                    scanFeedback = ScanFeedbackState.Scanning
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Contoh: A-01") },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.QrCodeScanner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            },
                            trailingIcon = if (scanFeedback is ScanFeedbackState.Success) {
                                {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Hasil scan QR",
                                        tint = SuccessGreen
                                    )
                                }
                            } else {
                                null
                            },
                            supportingText = if (scanFeedback is ScanFeedbackState.Success) {
                                {
                                    Text(
                                        text = "Terisi otomatis dari hasil scan QR meja",
                                        color = SuccessGreen
                                    )
                                }
                            } else {
                                null
                            }
                        )
                    }

                    Button(
                        onClick = {
                            orderViewModel.setTableFromScan(tableNumber.trim())
                            onScanComplete()
                        },
                        enabled = tableNumber.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(
                            text = "Lanjut",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanStatusBadge(feedback: ScanFeedbackState) {
    val backgroundColor = when (feedback) {
        is ScanFeedbackState.Success -> SuccessGreen.copy(alpha = 0.24f)
        is ScanFeedbackState.Error -> ErrorRed.copy(alpha = 0.28f)
        ScanFeedbackState.Scanning -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
    }

    Surface(
        shape = RoundedCornerShape(50.dp),
        color = backgroundColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (feedback) {
                is ScanFeedbackState.Success -> {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFFA5D6A7),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Meja ${feedback.tableNumber} berhasil dipindai",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
                is ScanFeedbackState.Error -> {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFFFCDD2),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = feedback.message,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
                ScanFeedbackState.Scanning -> {
                    Text(
                        text = "Arahkan kamera ke QR di atas meja",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraPermissionContent(
    status: CameraPermissionStatus,
    requestInProgress: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF21101F))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Akses kamera diperlukan",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = when (status) {
                CameraPermissionStatus.PERMANENTLY_DENIED ->
                    "Izinkan kamera dari Pengaturan aplikasi untuk menampilkan pratinjau."
                else -> "Izinkan kamera agar pratinjau langsung dapat ditampilkan."
            },
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))

        when {
            requestInProgress -> CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                strokeWidth = 3.dp
            )
            status == CameraPermissionStatus.PERMANENTLY_DENIED -> Button(
                onClick = onOpenSettings,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("Buka Pengaturan", textAlign = TextAlign.Center)
            }
            else -> Button(
                onClick = onRequestPermission,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("Izinkan kamera", textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun CameraLoadingOverlay() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xCC21101F)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(
                modifier = Modifier.size(36.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                strokeWidth = 3.dp
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Menyiapkan kamera...",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun CameraErrorOverlay(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xF221101F))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Kamera tidak tersedia",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 3
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = onRetry,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text("Coba lagi")
        }
    }
}

private suspend fun <T> ListenableFuture<T>.await(executor: Executor): T =
    suspendCancellableCoroutine { continuation ->
        addListener(
            {
                if (continuation.isActive) {
                    try {
                        continuation.resume(get())
                    } catch (exception: Exception) {
                        continuation.resumeWithException(exception)
                    }
                }
            },
            executor
        )
    }

@ComposePreview(showBackground = true, showSystemUi = true)
@Composable
fun ScanQrScreenPreview() {
    val context = LocalContext.current
    val prefManager = remember { PreferencesManager(context) }
    val repo = remember { SenoritaRepository(prefManager) }
    val orderViewModel = remember { OrderViewModel(repo) }
    SENORITATheme {
        ScanQrScreen(
            orderViewModel = orderViewModel,
            onBackClick = {},
            onScanComplete = {}
        )
    }
}
