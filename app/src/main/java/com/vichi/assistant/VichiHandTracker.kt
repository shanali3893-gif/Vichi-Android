package com.vichi.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.Executors

class VichiHandTracker(private val activity: MainActivity) {
    private val modelUrl = "https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/latest/hand_landmarker.task"
    private val executor = Executors.newSingleThreadExecutor()
    @Volatile private var running = false
    @Volatile private var landmarker: HandLandmarker? = null
    private var cameraProvider: ProcessCameraProvider? = null
    @Volatile private var lastSendMs = 0L
    @Volatile private var hadHand = false

    fun isModelReady(): Boolean = File(activity.filesDir, "hand_landmarker.task").length() > 100_000L

    fun start(): String {
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.CAMERA), 204)
            return "need_perm"
        }
        if (running) return if (landmarker != null) "ready" else "loading"
        running = true
        executor.execute { initModelAndCamera() }
        return if (isModelReady()) "starting" else "downloading"
    }

    private fun initModelAndCamera() {
        val f = File(activity.filesDir, "hand_landmarker.task")
        if (f.length() < 100_000L) {
            notifyState("HAND MODEL DOWNLOADING...")
            if (!downloadModel(f)) {
                notifyState("DOWNLOAD FAILED - WEB FALLBACK")
                running = false
                activity.evalJs("window.__onNativeHandFallback && window.__onNativeHandFallback();")
                return
            }
        }
        try {
            if (landmarker == null) {
                notifyState("LOADING AI TRACKER...")
                val bytes = f.readBytes()
                val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).apply { rewind() }
                val base = BaseOptions.builder().setModelAssetBuffer(buf).setDelegate(Delegate.CPU).build()
                val opts = HandLandmarker.HandLandmarkerOptions.builder()
                    .setBaseOptions(base).setRunningMode(RunningMode.IMAGE).setNumHands(1)
                    .setMinHandDetectionConfidence(0.42f).setMinHandPresenceConfidence(0.42f).setMinTrackingConfidence(0.42f).build()
                landmarker = HandLandmarker.createFromOptions(activity, opts)
            }
            if (running) activity.runOnUiThread { bindCamera() }
        } catch (_: Exception) {
            running = false
            activity.evalJs("window.__onNativeHandFallback && window.__onNativeHandFallback();")
        }
    }

    private fun downloadModel(dest: File): Boolean = try {
        val tmp = File(activity.cacheDir, "hl_tmp.task")
        val c = (URL(modelUrl).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true; connectTimeout = 20000; readTimeout = 120000
        }
        if (c.responseCode !in 200..299) false else {
            val cl = c.contentLengthLong; val tot = if (cl > 100000L) cl else 7_800_000L
            val buf = ByteArray(16384); var got = 0L; var lastP = -1; var lastTs = 0L
            c.inputStream.use { inp -> FileOutputStream(tmp).use { out ->
                while (true) {
                    val n = inp.read(buf); if (n == -1) break
                    out.write(buf, 0, n); got += n
                    val now = System.currentTimeMillis(); val pct = ((got * 100) / tot).toInt().coerceIn(0, 99)
                    if (pct >= lastP + 5 || now - lastTs >= 650L) {
                        lastP = pct; lastTs = now
                        val mb = String.format(Locale.US, "%.1f", got / 1048576.0)
                        notifyState("MODEL DL: $pct% (${mb}MB)")
                        activity.evalJs("window.__onLiveProgress && window.__onLiveProgress('HOLO', $pct, 'Holo Hand Model: $pct% (${mb}MB)');")
                    }
                }
            } }
            activity.evalJs("window.__onLiveProgress && window.__onLiveProgress('HOLO', 100, 'Holo Hand Model: 100% READY');")
            dest.delete(); tmp.renameTo(dest) && dest.length() > 100_000L
        }
    } catch (_: Exception) { false }

    private fun bindCamera() {
        if (!running) return
        val fut = ProcessCameraProvider.getInstance(activity)
        fut.addListener({
            try {
                val cp = fut.get(); cameraProvider = cp; cp.unbindAll()
                @Suppress("DEPRECATION")
                val ia = ImageAnalysis.Builder()
                    .setTargetResolution(Size(240, 180))
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                ia.setAnalyzer(executor) { proxy ->
                    var raw: Bitmap? = null
                    var bmp: Bitmap? = null
                    try {
                        val lmkr = landmarker
                        val now = System.currentTimeMillis()
                        if (running && lmkr != null && now - lastSendMs >= 55L) {
                            lastSendMs = now
                            raw = proxy.toBitmap()
                            val rot = proxy.imageInfo.rotationDegrees
                            bmp = if (rot != 0) Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(rot.toFloat()) }, true) else raw
                            val res = lmkr.detect(BitmapImageBuilder(bmp).build())
                            val hand = res.landmarks().firstOrNull()
                            if (hand != null && hand.size == 21) {
                                hadHand = true
                                val sb = StringBuilder("[")
                                for (i in 0 until 21) {
                                    if (i > 0) sb.append(',')
                                    sb.append(String.format(Locale.US, "%.3f,%.3f", hand[i].x(), hand[i].y()))
                                }
                                sb.append(']')
                                activity.evalJs("window.__onNativeHand && window.__onNativeHand($sb);")
                            } else if (hadHand) {
                                hadHand = false
                                activity.evalJs("window.__onNativeHand && window.__onNativeHand(null);")
                            }
                        }
                    } catch (_: Exception) {
                    } finally {
                        if (bmp != null && bmp !== raw) bmp.recycle()
                        raw?.recycle()
                        proxy.close()
                    }
                }
                cp.bindToLifecycle(activity, CameraSelector.DEFAULT_FRONT_CAMERA, ia)
                notifyState("OFFLINE AI READY")
            } catch (_: Exception) {
                running = false
                activity.evalJs("window.__onNativeHandFallback && window.__onNativeHandFallback();")
            }
        }, ContextCompat.getMainExecutor(activity))
    }

    private fun notifyState(msg: String) {
        activity.evalJs("window.__onNativeHandStatus && window.__onNativeHandStatus('${msg.replace("'", "")}');")
    }

    fun stop() {
        running = false; hadHand = false
        activity.runOnUiThread { try { cameraProvider?.unbindAll() } catch (_: Exception) {} }
    }

    fun shutdown() {
        stop()
        executor.execute { try { landmarker?.close() } catch (_: Exception) {}; landmarker = null }
    }
}
