package com.senorita.app.ui.screens.order

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

internal class TableQrCodeAnalyzer(
    private val callbackExecutor: Executor,
    private val onQrDetected: (String) -> Unit
) : ImageAnalysis.Analyzer {

    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
    )
    private val isClosed = AtomicBoolean(false)

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        if (isClosed.get()) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )

        try {
            scanner.process(inputImage)
                .addOnSuccessListener(callbackExecutor) { barcodes ->
                    if (isClosed.get()) return@addOnSuccessListener
                    val rawValue = barcodes.firstNotNullOfOrNull { barcode ->
                        barcode.rawValue?.takeIf { it.isNotBlank() }
                    }
                    if (rawValue != null) {
                        onQrDetected(rawValue)
                    }
                }
                .addOnCompleteListener {
                    imageProxy.close()
                }
        } catch (_: Exception) {
            imageProxy.close()
        }
    }

    fun close() {
        if (isClosed.compareAndSet(false, true)) {
            runCatching { scanner.close() }
        }
    }
}
