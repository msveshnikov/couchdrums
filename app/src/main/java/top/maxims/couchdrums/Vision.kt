package top.maxims.couchdrums

import android.content.Context
import android.graphics.Bitmap
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.os.SystemClock
import android.util.Log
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
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import top.maxims.couchdrums.core.*
import java.util.concurrent.Executors
import kotlin.math.*

/**
 * The camera. Finds the hands themselves (no face or body needed). The body model helps in two cases:
 * the kick is played with a foot, or the hands are too small and it knows better where they are.
 */
class Vision(private val c: Context, private val onBody: (Body) -> Unit, private val onSource: () -> Unit, private val onGrey: (Long, FloatArray, Int, Int) -> Unit) {
    @Volatile var sticks = true
    @Volatile var feet = false
    @Volatile var fps = 0f; private set
    /** What went wrong, in the words of the system: shown on the screen. */
    @Volatile var problem: String? = null; private set
    private val worker = Executors.newSingleThreadExecutor()
    private var hands: HandLandmarker? = null; private var pose: PoseLandmarker? = null
    private var bitmap: Bitmap? = null
    private var handMs = 0L; private var poseMs = 0L; private var lastAt = 0L; private var count = 0
    private var byPose = false; private var seenAt = 0L
    private val slot = arrayOfNulls<FloatArray>(2); private val slotAt = LongArray(2)
    private var provider: ProcessCameraProvider? = null

    private fun fail(where: String, e: Throwable) { Log.e("CouchDrums", where, e); var x = e; while (x.cause != null && x.cause !== x) x = x.cause!!; problem = "$where: ${x.javaClass.simpleName} ${x.message.orEmpty()}".take(160) }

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
                (ranges.firstOrNull { it == Range(30, 60) } ?: ranges.firstOrNull { it == Range(30, 30) })
                    ?.let { Camera2Interop.Extender(b).setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, it) }
                val preview = b.build().apply { surfaceProvider = view.surfaceProvider }
                val look = ImageAnalysis.Builder().setTargetRotation(rotation).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).setOutputImageRotationEnabled(true)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setResolutionSelector(shape.setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()).build()
                look.setAnalyzer(worker) { img -> img.use { see(it, front) } }
                p.unbindAll(); p.bindToLifecycle(owner, sel, preview, look)
            }.onFailure { fail("camera", it) }
        }, ContextCompat.getMainExecutor(c))
    }

    private fun handModel() = hands ?: HandLandmarker.createFromOptions(c, HandLandmarker.HandLandmarkerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand.task").build()).setRunningMode(RunningMode.VIDEO).setNumHands(2)
        .setMinHandDetectionConfidence(.3f).setMinHandPresenceConfidence(.3f).setMinTrackingConfidence(.3f).build()).also { hands = it }

    private fun poseModel() = pose ?: PoseLandmarker.createFromOptions(c, PoseLandmarker.PoseLandmarkerOptions.builder()
        .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose.task").build()).setRunningMode(RunningMode.VIDEO).setNumPoses(1)
        .setMinPoseDetectionConfidence(.4f).setMinPosePresenceConfidence(.4f).setMinTrackingConfidence(.4f).build()).also { pose = it }

    private fun see(img: ImageProxy, front: Boolean) {
        val now = System.nanoTime()
        // the camera counts from boot or like System.nanoTime(), depending on the phone
        val stamp = img.imageInfo.timestamp; val shift = SystemClock.elapsedRealtimeNanos() - now
        val t = if (abs(now - stamp) <= abs(now + shift - stamp)) stamp else stamp - shift
        runCatching { grey(t, img, front) }.onFailure { fail("picture", it) }
        runCatching {
            val plane = img.planes[0]
            val bmp = if (plane.rowStride == img.width * 4) (bitmap?.takeIf { it.width == img.width && it.height == img.height } ?: Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888).also { bitmap = it })
                .apply { plane.buffer.rewind(); copyPixelsFromBuffer(plane.buffer) } else img.toBitmap()
            val mp = BitmapImageBuilder(bmp).build(); val aspect = img.width.toFloat() / img.height; count++
            if (seenAt == 0L) seenAt = t
            val lost = t - seenAt > 1_000_000_000L
            // the other model has a look now and then while this one sees nothing
            if (lost && count % 4 == 0) { val b = if (byPose) byHands(t, mp, aspect, front) else byBody(t, mp, aspect, front)
                if (b.seen[0] > .5f || b.seen[1] > .5f) { byPose = !byPose; seenAt = t; slot.fill(null); onSource() } }
            else if (byPose) use(byBody(t, mp, aspect, front), t)
            else if (feet && count % 3 == 0) onBody(byBody(t, mp, aspect, front).also { it.seen[0] = 0f; it.seen[1] = 0f })
            else use(byHands(t, mp, aspect, front), t)
            problem = null
        }.onFailure { fail("hands", it) }
        if (lastAt != 0L) fps += (1e9f / max(1, now - lastAt) - fps) * .1f; lastAt = now
    }

    private fun use(b: Body, t: Long) { if (b.seen[0] > .35f || b.seen[1] > .35f) seenAt = t; onBody(b) }

    private fun byHands(t: Long, img: MPImage, aspect: Float, mirror: Boolean): Body {
        val ms = max(handMs + 1, t / 1_000_000); handMs = ms
        val r = handModel().detectForVideo(img, ms); val xy = FloatArray(8); val seen = FloatArray(4)
        val found = r.landmarks().map { tip(it, aspect) }.onEach { if (mirror) { it[0] = 1 - it[0]; it[2] = 1 - it[2] } }
        // the same hand stays the same limb: by nearness to where it was, at first by side
        for (i in 0..1) if (t - slotAt[i] > 500_000_000L) slot[i] = null
        fun far(p: FloatArray, i: Int): Float { val s = slot[i]; return if (s != null) hypot((p[2] - s[2]) * aspect, p[3] - s[3]) else if ((p[2] < .5f) == (i == 0)) .3f else .4f }
        val order = when (found.size) { 0 -> return Body(t, xy, seen); 1 -> listOf(if (far(found[0], 0) <= far(found[0], 1)) 0 else 1)
            else -> if (far(found[0], 0) + far(found[1], 1) <= far(found[0], 1) + far(found[1], 0)) listOf(0, 1) else listOf(1, 0) }
        for ((k, i) in order.withIndex()) { val p = found[k]; slot[i] = p; slotAt[i] = t; xy[2 * i] = p[0]; xy[2 * i + 1] = p[1]; seen[i] = 1f }
        return Body(t, xy, seen)
    }

    /** End of the stick and the wrist. The stick goes from the little finger past the thumb. */
    private fun tip(l: List<NormalizedLandmark>, aspect: Float): FloatArray {
        fun x(i: Int) = l[i].x() * aspect
        fun y(i: Int) = l[i].y()
        if (!sticks) return floatArrayOf(l[9].x() * .5f + l[12].x() * .5f, l[9].y() * .5f + l[12].y() * .5f, l[0].x(), l[0].y())
        val gx = (x(4) + x(6)) / 2; val gy = (y(4) + y(6)) / 2
        val dx = gx - (x(17) + x(18) + x(19)) / 3; val dy = gy - (y(17) + y(18) + y(19)) / 3; val n = max(hypot(dx, dy), 1e-4f)
        val size = hypot(x(9) - x(0), y(9) - y(0)) * 1.8f
        return floatArrayOf((gx + dx / n * size) / aspect, gy + dy / n * size, l[0].x(), l[0].y())
    }

    private fun byBody(t: Long, img: MPImage, aspect: Float, mirror: Boolean): Body {
        val ms = max(poseMs + 1, t / 1_000_000); poseMs = ms
        val xy = FloatArray(8); val seen = FloatArray(4)
        val l = poseModel().detectForVideo(img, ms).landmarks().firstOrNull() ?: return Body(t, xy, seen)
        for (side in 0..1) {
            val elbow = l[13 + side]; val wrist = l[15 + side]; val finger = l[19 + side]; val toe = l[31 + side]
            if (sticks) {
                // the stick goes on from the fist: between the direction of the forearm and of the hand
                val ax = (wrist.x() - elbow.x()) * aspect; val ay = wrist.y() - elbow.y(); val arm = hypot(ax, ay)
                val hx = (finger.x() - wrist.x()) * aspect; val hy = finger.y() - wrist.y(); val h = max(hypot(hx, hy), 1e-4f)
                xy[2 * side] = wrist.x() + (ax * .55f + hx / h * arm * .45f) / aspect
                xy[2 * side + 1] = wrist.y() + ay * .55f + hy / h * arm * .45f
            } else { xy[2 * side] = finger.x(); xy[2 * side + 1] = finger.y() }
            seen[side] = wrist.visibility().orElse(0f)
            xy[4 + 2 * side] = toe.x(); xy[5 + 2 * side] = toe.y()
            seen[2 + side] = if (!feet || toe.y() > 1f || toe.x() !in 0f..1f) 0f else toe.visibility().orElse(0f)
        }
        if (mirror) for (i in 0..3) xy[2 * i] = 1 - xy[2 * i]
        return Body(t, xy, seen)
    }

    /** A small grey copy, every point is the middle of four. */
    private fun grey(t: Long, img: ImageProxy, mirror: Boolean) {
        val w = if (img.width > img.height) 64 else 48; val h = 112 - w; val out = FloatArray(w * h); val p = img.planes[0]; val b = p.buffer
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0
            for (k in 0..3) {
                val u = ((if (mirror) w - 1 - x else x) + .25f + .5f * (k and 1)) / w; val v = (y + .25f + .5f * (k shr 1)) / h
                val i = (v * img.height).toInt() * p.rowStride + (u * img.width).toInt() * 4
                s += (b[i].toInt() and 255) + 2 * (b[i + 1].toInt() and 255) + (b[i + 2].toInt() and 255)
            }
            out[y * w + x] = s / 16f
        }
        onGrey(t, out, w, h)
    }

    fun stop() { provider?.unbindAll() }
    fun close() { stop(); worker.execute { hands?.close(); pose?.close(); hands = null; pose = null }; worker.shutdown() }
}
