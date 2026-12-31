package top.maxims.couchdrums

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.os.SystemClock
import android.util.Range
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.*
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import top.maxims.couchdrums.core.*
import java.util.concurrent.Executors
import kotlin.math.*

/** The camera and the body tracker. Everything happens on the phone. */
class Vision(private val c: Context, private val onBody: (Body) -> Unit, private val onGrey: (Long, ByteArray, Int, Int) -> Unit) {
    @Volatile var sticks = true
    @Volatile var fps = 0f; private set
    @Volatile var problem: String? = null; private set
    private val worker = Executors.newSingleThreadExecutor()
    private var pose: PoseLandmarker? = null
    private var bitmap: Bitmap? = null
    private var lastMs = 0L; private var lastAt = 0L
    private var provider: ProcessCameraProvider? = null

    @OptIn(ExperimentalCamera2Interop::class, ExperimentalCameraInfo::class)
    fun start(owner: LifecycleOwner, view: PreviewView, front: Boolean, rotation: Int) {
        val f = ProcessCameraProvider.getInstance(c)
        f.addListener({
            runCatching {
                val p = f.get(); provider = p
                val sel = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val info = p.getCameraInfo(sel)
                val shape = ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                val b = Preview.Builder().setTargetRotation(rotation).setResolutionSelector(shape.build())
                // more pictures a second = less waiting and less blur
                val ranges = Camera2CameraInfo.from(info).getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty()
                (ranges.firstOrNull { it == Range(30, 60) } ?: ranges.firstOrNull { it == Range(60, 60) } ?: ranges.firstOrNull { it == Range(30, 30) })
                    ?.let { Camera2Interop.Extender(b).setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                val preview = b.build().apply { surfaceProvider = view.surfaceProvider }
                val look = ImageAnalysis.Builder().setTargetRotation(rotation).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).setOutputImageRotationEnabled(true)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setResolutionSelector(shape.setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()).build()
                look.setAnalyzer(worker) { img -> img.use { runCatching { see(it, front) }.onFailure { e -> problem = e.message ?: e.toString() } } }
                p.unbindAll(); p.bindToLifecycle(owner, sel, preview, look); problem = null
            }.onFailure { problem = it.message ?: it.toString() }
        }, ContextCompat.getMainExecutor(c))
    }

    private fun landmarker() = pose ?: PoseLandmarker.createFromOptions(c, PoseLandmarker.PoseLandmarkerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose.task").build()).setRunningMode(RunningMode.VIDEO).setNumPoses(1)
        .setMinPoseDetectionConfidence(.4f).setMinPosePresenceConfidence(.4f).setMinTrackingConfidence(.4f).build()).also { pose = it }

    @SuppressLint("UnsafeOptInUsageError")
    private fun see(img: ImageProxy, front: Boolean) {
        val now = System.nanoTime()
        // the camera counts from boot or like System.nanoTime(), depending on the phone
        val stamp = img.imageInfo.timestamp; val shift = SystemClock.elapsedRealtimeNanos() - now
        val t = if (abs(now - stamp) <= abs(now + shift - stamp)) stamp else stamp - shift
        grey(t, img, front)
        val plane = img.planes[0]
        val bmp = if (plane.rowStride == img.width * 4) (bitmap?.takeIf { it.width == img.width && it.height == img.height } ?: Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888).also { bitmap = it })
            .apply { plane.buffer.rewind(); copyPixelsFromBuffer(plane.buffer) } else img.toBitmap()
        val ms = max(lastMs + 1, t / 1_000_000); lastMs = ms
        val r = landmarker().detectForVideo(BitmapImageBuilder(bmp).build(), ms)
        val upright = img.width.toFloat() / img.height
        r.landmarks().firstOrNull()?.let { onBody(body(t, it, upright, front)) } ?: onBody(Body(t, FloatArray(8), FloatArray(4)))
        if (lastAt != 0L) fps += (1e9f / max(1, now - lastAt) - fps) * .1f; lastAt = now
    }

    private fun body(t: Long, l: List<NormalizedLandmark>, aspect: Float, mirror: Boolean): Body {
        val xy = FloatArray(8); val seen = FloatArray(4)
        for (side in 0..1) {
            val elbow = l[13 + side]; val wrist = l[15 + side]; val finger = l[19 + side]; val toe = l[31 + side]
            if (sticks) {
                // the stick goes on from the fist: between the direction of the forearm and of the hand
                val ax = (wrist.x() - elbow.x()) * aspect; val ay = wrist.y() - elbow.y(); val arm = hypot(ax, ay)
                val hx = (finger.x() - wrist.x()) * aspect; val hy = finger.y() - wrist.y(); val h = max(hypot(hx, hy), 1e-4f)
                xy[2 * side] = wrist.x() + (ax * .55f + hx / h * arm * .45f) * 1.2f / aspect
                xy[2 * side + 1] = wrist.y() + (ay * .55f + hy / h * arm * .45f) * 1.2f
            } else { xy[2 * side] = finger.x(); xy[2 * side + 1] = finger.y() }
            seen[side] = wrist.visibility().orElse(0f)
            xy[4 + 2 * side] = toe.x(); xy[5 + 2 * side] = toe.y()
            seen[2 + side] = if (toe.y() > 1f || toe.x() !in 0f..1f) 0f else toe.visibility().orElse(0f)
        }
        if (mirror) for (i in 0..3) xy[2 * i] = 1 - xy[2 * i]
        return Body(t, xy, seen)
    }

    /** A small grey copy. */
    private fun grey(t: Long, img: ImageProxy, mirror: Boolean) {
        val w = if (img.width > img.height) 64 else 48; val h = 112 - w; val out = ByteArray(w * h); val p = img.planes[0]; val b = p.buffer
        for (y in 0 until h) for (x in 0 until w) {
            val u = ((if (mirror) w - 1 - x else x) + .5f) / w; val v = (y + .5f) / h
            val i = (v * img.height).toInt() * p.rowStride + (u * img.width).toInt() * 4
            out[y * w + x] = (((b[i].toInt() and 255) + 2 * (b[i + 1].toInt() and 255) + (b[i + 2].toInt() and 255)) shr 2).toByte()
        }
        onGrey(t, out, w, h)
    }

    fun stop() { provider?.unbindAll() }
    fun close() { stop(); worker.execute { pose?.close(); pose = null }; worker.shutdown() }
}
