import androidx.compose.foundation.Canvas
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.*
import org.jetbrains.skia.EncodedImageFormat
import top.maxims.couchdrums.core.*
import top.maxims.couchdrums.ui.*
import java.io.File
import kotlin.math.*

@OptIn(ExperimentalTextApi::class)
private fun family(f: File, vararg w: Int) = FontFamily(w.map { Font(f, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })

private fun stage(page: Page) = Stage().apply {
    this.page = page; ready = true; handsSeen = 2; mic = 1.5f; hits = 78; tick = 20_000_000_000L; recordingSince = 0
    val beat = 230_000_000L
    for (i in 14 downTo 0) { val t = tick - i * beat - 40_000_000L
        flash(Hit(t, if (i == 14) Drum.Crash2 else Drum.Hat, .5f + .4f * (i % 2))); if (i % 4 == 2) flash(Hit(t, Drum.Snare, .9f)); if (i % 4 == 0 || i % 8 == 3) flash(Hit(t, Drum.KickR, .85f)); if (i == 9) flash(Hit(t, Drum.Tom, .7f)) }
    for (i in wave.indices) { val k = (i * 10) % 230 / 230f; wave[i] = .55f * exp(-k * 5) * (.6f + .4f * sin(i * 1.7f)) + .003f }
    body = Body(tick, floatArrayOf(.41f, .57f, .25f, .44f, .35f, .85f, .58f, .89f), FloatArray(4) { 1f })
    motionW = 32; motion = FloatArray(32 * 24) { i -> val x = i % 32; val y = i / 32; val d = hypot(x - 7.5f - (y - 8) * .3f, (y - 8f) * .6f); if (d < 2.6f) 40f * (1 - d / 2.6f) else 0f }
    takes = listOf(TakeInfo("1", "31 дек. 2026 г., 11:42", 74_000, 312), TakeInfo("2", "31 дек. 2026 г., 11:20", 21_000, 64))
}

fun main(a: Array<String>) {
    val out = File(a[0]).apply { mkdirs() }; Fonts.head = family(File(a[1], "unbounded.ttf"), 700, 800); Fonts.body = family(File(a[1], "jetbrains.ttf"), 400, 600, 700)
    fun shot(name: String, w: Int, h: Int, s: Stage) {
        val scene = ImageComposeScene((w * 2), (h * 2), Density(2f)) { App(s, object : Actions {}) { m -> Canvas(m) {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF8B8478), Color(0xFF6B5B4B)))); val k = min(size.width, size.height * 1.25f) * 1.05f
            drawContext.canvas.save(); drawContext.transform.translate((size.width - k) / 2, (size.height - k / 1.25f) * .6f); val old = drawContext.size; drawContext.size = Size(k, k / 1.25f); sofa(false); drawContext.size = old; drawContext.canvas.restore() } } }
        try { scene.render().close(); scene.render(200_000_000).use { File(out, "$name.png").writeBytes(it.encodeToData(EncodedImageFormat.PNG)!!.bytes) } } finally { scene.close() }
    }
    shot("welcome", 400, 860, stage(Page.Welcome)); shot("welcome-wide", 860, 390, stage(Page.Welcome))
    shot("play", 400, 860, stage(Page.Play)); shot("play-wide", 860, 390, stage(Page.Play).apply { recordingSince = tick - 14_370_000_000L })
    shot("teach", 400, 860, stage(Page.Teach).apply { teaching = Drum.Snare; teachCount = 2; zones = zones + (Drum.Hat to zones.getValue(Drum.Hat).copy(taught = true)) }); shot("teach-wide", 860, 390, stage(Page.Teach))
    shot("takes", 400, 860, stage(Page.Takes)); shot("settings", 400, 860, stage(Page.Settings)); shot("small", 340, 640, stage(Page.Play))
    shot("error", 400, 860, stage(Page.Play).apply { handsSeen = 0; problem = "hands: IllegalStateException no caller found" }); shot("nohands", 860, 390, stage(Page.Play).apply { handsSeen = 0; mic = .4f })
    S.ru = false; shot("play-wide-en", 860, 390, stage(Page.Play)); shot("settings-en", 400, 860, stage(Page.Settings))
}
