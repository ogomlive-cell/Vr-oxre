package com.example.tracking

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.model.TrackedHand
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class HandTracker(
    private val context: Context,
    private val onResult: (hands: List<TrackedHand>, fps: Int) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private var landmarker: HandLandmarker? = null
    private val executor: ExecutorService = Executors.newSingleThreadExecutor()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    @Volatile
    var isReady: Boolean = false
        private set

    @Volatile
    var isPaused: Boolean = false

    @Volatile
    var swapLR: Boolean = false

    @Volatile
    private var viewportWidth: Float = 1080f

    @Volatile
    private var viewportHeight: Float = 2400f

    private var frameCount = 0
    private var lastFpsTime = SystemClock.uptimeMillis()
    private var currentFps = 0
    private val initializing = AtomicBoolean(false)

    fun updateViewport(width: Float, height: Float) {
        if (width > 10f && height > 10f) {
            viewportWidth = width
            viewportHeight = height
        }
    }

    suspend fun initialize(): Boolean = withContext(Dispatchers.IO) {
        if (isReady) return@withContext true
        if (!initializing.compareAndSet(false, true)) return@withContext false
        try {
            val modelFile = ensureModelFile() ?: run {
                onStatus("Hand model unavailable — touch mode active")
                return@withContext false
            }
            val modelBuffer = loadFileAsDirectBuffer(modelFile)
            onStatus("Starting hand tracking…")
            val created = createLandmarker(modelBuffer, Delegate.GPU)
                ?: run {
                    onStatus("GPU busy, using CPU…")
                    createLandmarker(modelBuffer, Delegate.CPU)
                }
            if (created != null) {
                landmarker = created
                isReady = true
                onStatus("Hand tracking ready")
                true
            } else {
                onStatus("Hand tracking unavailable — touch mode active")
                false
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to initialize HandLandmarker", t)
            onStatus("Hand tracking unavailable — touch mode active")
            false
        } finally {
            initializing.set(false)
        }
    }

    private fun ensureModelFile(): File? {
        val dir = File(context.filesDir, "models").apply { mkdirs() }
        val file = File(dir, MODEL_FILENAME)
        if (file.exists() && file.length() > 1_000_000L) return file
        onStatus("Loading hand tracking (~8 MB)…")
        return runCatching {
            val req = Request.Builder().url(MODEL_URL).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body ?: return null
                val tmp = File(dir, "$MODEL_FILENAME.tmp")
                tmp.outputStream().use { out ->
                    body.byteStream().copyTo(out)
                }
                if (tmp.length() > 1_000_000L) {
                    tmp.renameTo(file)
                    file
                } else {
                    tmp.delete()
                    null
                }
            }
        }.onFailure {
            Log.w(TAG, "Model download failed", it)
        }.getOrNull()
    }

    private fun loadFileAsDirectBuffer(file: File): ByteBuffer {
        FileInputStream(file).use { fis ->
            val channel = fis.channel
            val size = channel.size().toInt()
            val buffer = ByteBuffer.allocateDirect(size)
            while (buffer.hasRemaining()) {
                if (channel.read(buffer) <= 0) break
            }
            buffer.flip()
            return buffer
        }
    }

    private fun createLandmarker(buffer: ByteBuffer, delegate: Delegate): HandLandmarker? {
        return runCatching {
            buffer.rewind()
            val baseOptions = BaseOptions.builder()
                .setModelAssetBuffer(buffer)
                .setDelegate(delegate)
                .build()
            val options = HandLandmarker.HandLandmarkerOptions.builder()
                .setBaseOptions(baseOptions)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumHands(2)
                .setMinHandDetectionConfidence(0.5f)
                .setMinTrackingConfidence(0.5f)
                .setResultListener { result, input -> handleResult(result, input.width, input.height) }
                .setErrorListener { err -> Log.w(TAG, "HandLandmarker error: ${err.message}") }
                .build()
            HandLandmarker.createFromOptions(context, options)
        }.onFailure {
            Log.w(TAG, "Delegate $delegate failed", it)
        }.getOrNull()
    }

    fun createImageAnalysis(): ImageAnalysis {
        return ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .build()
            .apply {
                setAnalyzer(executor) { imageProxy ->
                    processFrame(imageProxy)
                }
            }
    }

    private fun processFrame(imageProxy: ImageProxy) {
        try {
            val lm = landmarker
            if (isPaused || !isReady || lm == null) {
                return
            }
            val bitmap = imageProxy.toBitmap()
            val rotation = imageProxy.imageInfo.rotationDegrees
            val rotated = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            } else {
                bitmap
            }
            val mpImage = BitmapImageBuilder(rotated).build()
            val ts = SystemClock.uptimeMillis()
            lm.detectAsync(mpImage, ts)
            if (rotated !== bitmap) {
                bitmap.recycle()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Frame analysis error", t)
        } finally {
            imageProxy.close()
        }
    }

    private fun handleResult(result: HandLandmarkerResult, imgW: Int, imgH: Int) {
        frameCount++
        val now = SystemClock.uptimeMillis()
        if (now - lastFpsTime >= 1000L) {
            currentFps = frameCount
            frameCount = 0
            lastFpsTime = now
        }

        val w = viewportWidth
        val h = viewportHeight
        val scale = maxOf(w / imgW.coerceAtLeast(1), h / imgH.coerceAtLeast(1))
        val offX = (w - imgW * scale) * 0.5f
        val offY = (h - imgH * scale) * 0.5f

        val handednessList = result.handednesses()
        val hands = result.landmarks().mapIndexed { idx, landmarks ->
            val pts = landmarks.map { p ->
                (p.x() * imgW * scale + offX) to (p.y() * imgH * scale + offY)
            }
            val cat = handednessList.getOrNull(idx)?.firstOrNull()?.categoryName()
            val side = if (cat != null) {
                if ((cat == "Left") != swapLR) "L" else "R"
            } else "?"
            TrackedHand(pts, side)
        }
        onResult(hands, currentFps)
    }

    fun close() {
        isReady = false
        runCatching { landmarker?.close() }
        landmarker = null
        executor.shutdownNow()
    }

    companion object {
        private const val TAG = "HandTracker"
        private const val MODEL_FILENAME = "hand_landmarker.task"
        private const val MODEL_URL =
            "https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task"
    }
}
