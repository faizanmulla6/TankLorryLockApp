package com.tanklockapp.ui.transactions

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.tanklockapp.databinding.ActivityBarcodeScanBinding
import com.tanklockapp.utils.LockIdUtils
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class BarcodeScanActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBarcodeScanBinding
    private lateinit var cameraExecutor: ExecutorService
    private var camera: Camera? = null
    private var torchEnabled = false
    private var scannedSingle = false
    private var batchAllowed = false
    private var lastScanElapsed = 0L
    private var lastScannedValue = ""
    private val batchBarcodes = ArrayList<String>()

    companion object {
        const val RESULT_BARCODE = "barcode_result"
        const val RESULT_BARCODES = "barcodes_result"
        const val EXTRA_ALLOW_BATCH = "allow_batch_mode"
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera() else finish()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBarcodeScanBinding.inflate(layoutInflater)
        setContentView(binding.root)

        cameraExecutor = Executors.newSingleThreadExecutor()
        batchAllowed = intent.getBooleanExtra(EXTRA_ALLOW_BATCH, false)

        if (batchAllowed) {
            binding.switchBatchMode.visibility = View.VISIBLE
            binding.switchBatchMode.setOnCheckedChangeListener { _, isChecked ->
                binding.btnDoneBatch.visibility = if (isChecked) View.VISIBLE else View.GONE
                binding.tvBatchStatus.visibility =
                    if (isChecked && batchBarcodes.isNotEmpty()) View.VISIBLE else View.GONE
            }
        }

        binding.btnTorch.setOnClickListener {
            val cam = camera ?: return@setOnClickListener
            if (cam.cameraInfo.hasFlashUnit()) {
                torchEnabled = !torchEnabled
                cam.cameraControl.enableTorch(torchEnabled)
                binding.btnTorch.text = if (torchEnabled) "🔦 Flash ON" else "🔦 Flash"
            }
        }

        binding.btnCancel.setOnClickListener { finish() }

        binding.btnDoneBatch.setOnClickListener {
            finishWithBatch()
        }

        // Tap preview to autofocus
        binding.previewView.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_UP) {
                val factory = binding.previewView.meteringPointFactory
                val point = factory.createPoint(event.x, event.y)
                val action = FocusMeteringAction.Builder(point).build()
                camera?.cameraControl?.startFocusAndMetering(action)
            }
            true
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build()
                .also { it.setSurfaceProvider(binding.previewView.surfaceProvider) }

            val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { analysis ->
                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        processImageProxy(imageProxy)
                    }
                }

            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalyzer
                )
                val hasFlash = camera?.cameraInfo?.hasFlashUnit() == true
                binding.btnTorch.visibility = if (hasFlash) View.VISIBLE else View.GONE
            } catch (e: Exception) {
                Log.e("Barcode", "Camera bind failed", e)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    private fun processImageProxy(imageProxy: ImageProxy) {
        if (scannedSingle) {
            imageProxy.close()
            return
        }
        val mediaImage = imageProxy.image ?: run { imageProxy.close(); return }
        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
        BarcodeScanning.getClient().process(image)
            .addOnSuccessListener { barcodes ->
                val raw = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                    ?: return@addOnSuccessListener
                val normalized = LockIdUtils.normalizeManual(raw, usePrefix = false)
                if (normalized.isEmpty()) return@addOnSuccessListener

                if (batchAllowed && binding.switchBatchMode.isChecked) {
                    val now = SystemClock.elapsedRealtime()
                    if (normalized == lastScannedValue && (now - lastScanElapsed) < 1200L) {
                        return@addOnSuccessListener
                    }
                    lastScannedValue = normalized
                    lastScanElapsed = now

                    if (!batchBarcodes.contains(normalized)) {
                        batchBarcodes.add(normalized)
                        binding.root.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        binding.btnDoneBatch.text = "DONE (${batchBarcodes.size})"
                        binding.tvBatchStatus.text = "✅ Added: $normalized  (Total: ${batchBarcodes.size})"
                        binding.tvBatchStatus.visibility = View.VISIBLE
                    } else {
                        binding.tvBatchStatus.text = "ℹ️ Already scanned: $normalized"
                        binding.tvBatchStatus.visibility = View.VISIBLE
                    }
                } else {
                    scannedSingle = true
                    binding.root.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    if (batchBarcodes.isEmpty()) {
                        val result = Intent().apply {
                            putExtra(RESULT_BARCODE, normalized)
                        }
                        setResult(Activity.RESULT_OK, result)
                        finish()
                    } else {
                        if (!batchBarcodes.contains(normalized)) batchBarcodes.add(normalized)
                        finishWithBatch()
                    }
                }
            }
            .addOnCompleteListener { imageProxy.close() }
    }

    private fun finishWithBatch() {
        val result = Intent().apply {
            putStringArrayListExtra(RESULT_BARCODES, batchBarcodes)
            batchBarcodes.firstOrNull()?.let { putExtra(RESULT_BARCODE, it) }
        }
        setResult(Activity.RESULT_OK, result)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
