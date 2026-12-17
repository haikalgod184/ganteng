package com.omnivision.core

import androidx.activity.ComponentActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Hasil ukur nyata dari kamera. Nilai 0 atau -1 berarti belum ada data. */
data class FrameStats(
    val width: Int = 0,
    val height: Int = 0,
    val fps: Float = 0f,
    val latencyMs: Float = 0f,
    val luma: Int = -1
)

/**
 * Modul LIVE VISION ENGINE.
 * Preview dan analisis terikat ke siklus hidup Activity, jadi kamera dan
 * pemrosesan berhenti otomatis saat layar tidak aktif.
 */
class CameraEngine(
    private val activity: ComponentActivity,
    private val previewView: PreviewView,
    private val onBound: () -> Unit
) {
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    var useFront: Boolean = false
        private set

    @Volatile
    var stats: FrameStats = FrameStats()
        private set

    @Volatile
    var errorMessage: String? = null
        private set

    // Hanya disentuh dari thread analisis.
    private var windowStartNs = 0L
    private var framesInWindow = 0
    private var busyNs = 0L
    private var lastLuma = -1

    val hasFlash: Boolean
        get() = camera?.cameraInfo?.hasFlashUnit() == true

    val zoomRatio: Float
        get() = camera?.cameraInfo?.zoomState?.value?.zoomRatio ?: 1f

    val torchActive: Boolean
        get() = camera?.cameraInfo?.torchState?.value == TorchState.ON

    fun start() {
        val future = ProcessCameraProvider.getInstance(activity)
        future.addListener({
            try {
                provider = future.get()
                bind()
            } catch (e: Exception) {
                errorMessage = "Kamera gagal dimulai: ${e.message}"
                onBound()
            }
        }, ContextCompat.getMainExecutor(activity))
    }

    fun flip() {
        useFront = !useFront
        bind()
    }

    fun setTorch(on: Boolean) {
        val c = camera ?: return
        if (c.cameraInfo.hasFlashUnit()) {
            c.cameraControl.enableTorch(on)
        }
    }

    fun setLinearZoom(value: Float) {
        camera?.cameraControl?.setLinearZoom(value.coerceIn(0f, 1f))
    }

    fun shutdown() {
        provider?.unbindAll()
        executor.shutdown()
    }

    private fun bind() {
        val p = provider ?: return
        errorMessage = null
        val selector = if (useFront) {
            CameraSelector.DEFAULT_FRONT_CAMERA
        } else {
            CameraSelector.DEFAULT_BACK_CAMERA
        }
        try {
            if (!p.hasCamera(selector)) {
                errorMessage = if (useFront) {
                    "Kamera depan tidak ditemukan"
                } else {
                    "Kamera belakang tidak ditemukan"
                }
            } else {
                val preview = Preview.Builder().build()
                preview.setSurfaceProvider(previewView.surfaceProvider)

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { image -> analyze(image) }

                p.unbindAll()
                camera = p.bindToLifecycle(activity, selector, preview, analysis)
                resetStats()
            }
        } catch (e: Exception) {
            errorMessage = "Gagal mengikat kamera: ${e.message}"
        }
        onBound()
    }

    private fun resetStats() {
        stats = FrameStats()
        executor.execute {
            windowStartNs = 0L
            framesInWindow = 0
            busyNs = 0L
            lastLuma = -1
        }
    }

    /** Berjalan di thread analisis. Semua angka diukur dari frame nyata. */
    private fun analyze(image: ImageProxy) {
        val t0 = System.nanoTime()
        try {
            lastLuma = meanLuma(image)
            val t1 = System.nanoTime()

            if (windowStartNs == 0L) windowStartNs = t0
            framesInWindow++
            busyNs += t1 - t0

            val elapsed = t1 - windowStartNs
            if (elapsed >= 1_000_000_000L) {
                stats = FrameStats(
                    width = image.width,
                    height = image.height,
                    fps = framesInWindow * 1_000_000_000f / elapsed,
                    latencyMs = busyNs / framesInWindow / 1_000_000f,
                    luma = lastLuma
                )
                windowStartNs = t1
                framesInWindow = 0
                busyNs = 0L
            }
        } finally {
            image.close()
        }
    }

    /** Rata-rata kecerahan (0..255) dari bidang Y, diambil tiap 8 piksel. */
    private fun meanLuma(image: ImageProxy): Int {
        val plane = image.planes[0]
        val buf = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val w = image.width
        val h = image.height
        var sum = 0L
        var count = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val idx = y * rowStride + x * pixelStride
                if (idx < buf.limit()) {
                    sum += buf.get(idx).toInt() and 0xFF
                    count++
                }
                x += 8
            }
            y += 8
        }
        return if (count == 0) -1 else (sum / count).toInt()
    }
}
