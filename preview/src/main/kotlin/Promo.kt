import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import org.jetbrains.skia.EncodedImageFormat
import top.maxims.couchdrums.core.*
import top.maxims.couchdrums.ui.*
import java.io.File
import kotlin.math.*

/** Frames of the promo video and the pictures for the store: the rendered sofa, the neon drums and the app's own screens over it.
 *  promo <promo/out> <fonts> frames a b | card | store <store> */
private const val BAR = 1.6; private const val BASE = 100_000_000_000L
private class Ev(val t: Double, val d: Drum, val v: Float)
private lateinit var out: File; private var EV = emptyList<Ev>(); private var pillow = emptyList<Double>()
private val zones = HashMap<Int, HashMap<Drum, FloatArray>>()
@OptIn(ExperimentalTextApi::class)
private fun family(f: File, vararg w: Int) = FontFamily(w.map { Font(f, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })
private fun load(dir: File, fonts: File) {
    out = dir; Fonts.head = family(File(fonts, "unbounded.ttf"), 700, 800); Fonts.body = family(File(fonts, "jetbrains.ttf"), 400, 600, 700); val key = Drum.entries.associateBy { it.key }
    val e = File(dir, "events.txt").readLines().map { it.split(" ") }; EV = e.filter { it[1] in key }.map { Ev(it[0].toDouble(), key.getValue(it[1]), it[2].toFloat()) }; pillow = e.filter { it[1] == "pillow" }.map { it[0].toDouble() }
    File(dir, "zones.txt").forEachLine { l -> val p = l.split(" "); zones.getOrPut(p[0].toInt()) { HashMap() }[key.getValue(p[1])] = floatArrayOf(p[2].toFloat(), p[3].toFloat(), p[4].toFloat(), p[5].toFloat()) }
}
/** Quiet shots are not drawn for every frame: then the last one before is taken. */
private fun raw(f: Int) = org.jetbrains.skia.Image.makeFromEncoded((f downTo 0).asSequence().map { File(out, "raw/%05d.jpg".format(it)) }.first { it.exists() }.readBytes()).toComposeImageBitmap()
private val vivid = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.28f) }.also { m -> for (r in 0..2) { for (c in 0..2) m[r, c] = m[r, c] * 1.10f; m[r, 4] = -9f } })
private fun ns(t: Double) = BASE + (t * 1e9).toLong()

private fun DrawScope.photo(i: ImageBitmap, zoom: Float = 1f) { val k = max(size.width / i.width, size.height / i.height) * zoom; val w = i.width * k; val h = i.height * k
    drawImage(i, dstOffset = IntOffset(((size.width - w) / 2).roundToInt(), ((size.height - h) / 2).roundToInt()), dstSize = IntSize(w.roundToInt(), h.roundToInt()), colorFilter = vivid, filterQuality = FilterQuality.High) }

/** The neon kit standing on the pillows. [t] in seconds; a drum appears with its first blow. */
private fun DrawScope.neon(f: Int, t: Double, all: Boolean = false, zoom: Float = 1f) {
    val z = zones[f] ?: zones[f - 1] ?: return
    for ((d, p) in z.entries.sortedByDescending { it.value[3] }) {
        val first = EV.firstOrNull { it.d == d && it.t >= 3 * BAR - .01 }?.t ?: 0.0; val seen = if (all || t >= 4 * BAR) 1f else ((t - first) / .12).toFloat().coerceIn(0f, 1f); if (seen <= 0f) continue
        val last = EV.lastOrNull { it.d == d && it.t <= t + .001 }; val fl = if (last == null) 0f else exp(-(t - last.t) / .16).toFloat() * (.5f + .5f * last.v)
        val r = p[2] * size.width * .92f * (1.5f - .5f * seen) * zoom; val c = Offset(((p[0] - .5f) * zoom + .5f) * size.width, ((p[1] - .5f) * zoom + .5f) * size.height)
        if (fl > .05f) for (i in 0 until 9) { val a = i * .698f + d.ordinal; val k = r * (1.1f + (1 - fl) * 1.5f); drawLine(Color(d.color).copy(alpha = fl), c + Offset(cos(a) * k, sin(a) * k * .6f), c + Offset(cos(a) * (k + r * .35f * fl), sin(a) * (k + r * .35f * fl) * .6f), 5f, StrokeCap.Round) }
        drum(d, c, Size(r, r * .78f), fl, seen)
    }
}

private fun stage(f: Int, t: Double, page: Page, rec: Double? = null) = Stage().apply {
    this.page = page; ready = true; handsSeen = 2; tick = ns(t); val past = EV.filter { it.t <= t + .001 }; for (h in past) flash(Hit(ns(h.t), h.d, h.v)); hits = past.size
    mic = past.lastOrNull()?.let { 2f * exp(-(t - it.t) / .12).toFloat() } ?: .1f; if (rec != null) recordingSince = ns(rec)
    zones = Drum.entries.associateWith { d -> val p = zones_(f, d); Zone(p[0], p[1], p[2] * .88f, p[2] * .88f * .75f * .78f, taught = true) }
}
private fun zones_(f: Int, d: Drum) = (zones[f] ?: zones[f - 1])?.get(d) ?: floatArrayOf(.5f, .5f, .1f, 1f)

@Composable private fun Phone(s: Stage, m: Modifier, density: Float, feed: ImageBitmap?) = Box(m.shadow(60.dp, RoundedCornerShape(64f)).clip(RoundedCornerShape(64f)).background(Color(0xFF050508)).border(3.dp, Color(0xFF3A3F55), RoundedCornerShape(64f)).padding(with(LocalDensity.current) { 16f.toDp() }).clip(RoundedCornerShape(50f)).background(C.back)) {
    CompositionLocalProvider(LocalDensity provides Density(density)) { Box(Modifier.fillMaxSize().padding(top = 6.dp, bottom = 6.dp)) { App(s, object : Actions {}) { mm -> Canvas(mm) { if (feed != null) photo(feed) } } } }
}

/** Big words that land on a beat. A part between * is orange. */
@Composable private fun Words(text: String, age: Double, m: Modifier = Modifier, size: Float = 92f, fast: Boolean = true) {
    val k = if (fast) (1 - exp(-age / .045)).toFloat() else 1f
    val s = buildAnnotatedString { text.split("*").forEachIndexed { i, p -> withStyle(SpanStyle(color = if (i % 2 == 1) C.hot else Color.White)) { append(p) } } }
    val d = LocalDensity.current; val st = TextStyle(fontFamily = Fonts.head, fontWeight = FontWeight(800), fontSize = with(d) { size.toSp() }, lineHeight = with(d) { (size * 1.12f).toSp() }, textAlign = TextAlign.Center, shadow = Shadow(Color(0xE6000000), Offset(0f, 6f), 34f))
    Text(s, m.graphicsLayer { val z = 1.5f - .5f * k; scaleX = z; scaleY = z; alpha = k.coerceIn(0f, 1f) }, style = st)
}
private class Cap(val a: Double, val b: Double, val text: String, val y: Float = 300f, val size: Float = 92f)
private val CAPS = listOf(Cap(.15, 1.0, "NO\n*DRUM KIT?*", 200f), Cap(1.0, 1.25, "YOU", 1190f), Cap(1.25, 1.5, "YOU HAVE", 1190f), Cap(1.5, 2.0, "YOU HAVE\n*A COUCH.*", 1190f), Cap(2.0, 3.0, "PROP UP\n*YOUR PHONE*"), Cap(3.0, 4.0, "HIT THE\n*PILLOWS*", 170f),
    Cap(4.0, 5.0, "PILLOWS IN.", 240f, size = 98f), Cap(5.0, 6.0, "*METAL OUT.*", 240f, size = 98f), Cap(6.0, 7.0, "CAMERA SEES *WHERE*", 210f, 62f), Cap(7.0, 8.0, "MIC HEARS *WHEN*", 210f, 62f), Cap(8.0, 10.0, "*DOUBLE KICK*\nINCLUDED"),
    Cap(10.0, 11.0, "*RECORD* YOUR TAKES", 210f, 62f), Cap(11.0, 12.0, "SHARE *WAV + MIDI*", 210f, 62f), Cap(12.0, 13.0, "NO INTERNET.\n*NO ADS.*", size = 84f), Cap(13.0, 14.0, "CAT\n*APPROVED.*"))

private val ICON = listOf(0xFFFF6B2C to "M33,50 V41 a8,8 0 0 1 8,-8 h26 a8,8 0 0 1 8,8 v9 a9,5 0 0 0 -4,3 a17,7.5 0 0 0 -34,0 a9,5 0 0 0 -4,-3z",
    0xFFFF6B2C to "M29,53 a5.5,5.5 0 0 1 5.5,5.5 v7 a19.5,8 0 0 0 39,0 v-7 a5.5,5.5 0 1 1 8,4.9 v8.1 a5,5 0 0 1 -5,5 h-45 a5,5 0 0 1 -5,-5 v-8.1 a5.5,5.5 0 0 1 2.5,-10.4z", 0xFFF3F1EC to "M38.5,56 a15.5,6.3 0 1 1 31,0 a15.5,6.3 0 1 1 -31,0z")
private fun DrawScope.icon(c: Offset, w: Float) { val k = w / 72f; withTransform({ translate(c.x, c.y); scale(k, k, Offset.Zero); translate(-54f, -54f) }) {
    for ((col, p) in ICON) drawPath(PathParser().parsePathString(p).toPath(), Color(col)); drawLine(Color(0xFFF3F1EC), Offset(56f, 55f), Offset(72f, 27f), 2.6f, StrokeCap.Round) } }

@Composable private fun End(t: Double, line: String, sub: String) = Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF2A2140), Color(0xFF0B0B12)), radius = 1300f))) {
    val a = t - 16 * BAR; val f = exp(-a / .45).toFloat()
    Canvas(Modifier.fillMaxSize()) { val w = 900f; withTransform({ translate(90f, 795f); scale(1f + .05f * f, 1f + .05f * f, Offset(450f, 360f)) }) { val o = drawContext.size; drawContext.size = Size(w, w / 1.25f); sofa(); drawContext.size = o }
        for (i in 0 until 40) { val an = i * 2.399f; val r = 260f + 900f * (1 - exp(-a / .6).toFloat()) * (.4f + (i * 37 % 60) / 60f); drawCircle(Color(Drum.entries[i % 9].color).copy(alpha = f * .9f), 7f, Offset(540f + cos(an) * r, 1150f + sin(an) * r * .9f)) } }
    Column(Modifier.fillMaxWidth().padding(top = with(LocalDensity.current) { 330f.toDp() }), horizontalAlignment = Alignment.CenterHorizontally) {
        Words("*COUCH*\nDRUMS", a, size = 150f); Spacer(Modifier.height(with(LocalDensity.current) { 26f.toDp() })); if (a > .4) Words(line, a - .4, size = 50f) }
    if (a > .8) Text(sub, Modifier.align(Alignment.BottomCenter).padding(bottom = with(LocalDensity.current) { 330f.toDp() }), style = TextStyle(color = C.text, fontFamily = Fonts.body, fontWeight = FontWeight(700), fontSize = with(LocalDensity.current) { 40f.toSp() }, textAlign = TextAlign.Center))
    Text("Drum samples provided by DrumGizmo.org: MuldjordKit, CC BY 4.0", Modifier.align(Alignment.BottomCenter).padding(bottom = with(LocalDensity.current) { 270f.toDp() }), style = TextStyle(color = C.dim, fontFamily = Fonts.body, fontSize = with(LocalDensity.current) { 21f.toSp() }))
}

private fun save(scene: ImageComposeScene, f: File, at: Long, png: Boolean) { f.parentFile.mkdirs(); scene.render(at).use { f.writeBytes(it.encodeToData(if (png) EncodedImageFormat.PNG else EncodedImageFormat.JPEG, 95)!!.bytes) } }

@Composable private fun Movie(f: Int) { val t = f / 30.0; val bar = t / BAR
    if (bar >= 16) { End(t, "Free for Android", "maxims.top/couchdrums"); val w = exp(-(t - 16 * BAR) / .12).toFloat(); Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = w.coerceIn(0f, 1f)))); return }
    val img = remember(f) { raw(f) }; val app = bar >= 6 && bar < 8 || bar >= 10 && bar < 12
    val punch = 1f + .022f * (EV.filter { it.t <= t + .001 && t - it.t < .4 && (it.d == Drum.Snare || it.d == Drum.Crash1 || it.d == Drum.Crash2) }.maxOfOrNull { exp(-(t - it.t) / .07).toFloat() } ?: 0f)
    if (app) { Canvas(Modifier.fillMaxSize().blur(26.dp)) { photo(img, 1.25f); drawRect(Color(0x990B0B14)) }
        val px = { v: Float -> (v / 2).dp }; Phone(stage(f, t, Page.Play, if (bar >= 10) 10 * BAR else null), Modifier.offset(px(100f), px(330f)).size(px(880f), px(1500f)).graphicsLayer { scaleX = punch; scaleY = punch }, 2.0f, img)
    } else { Canvas(Modifier.fillMaxSize()) { photo(img, if (bar < 1) 1f + .07f * bar.toFloat() else punch); if (bar >= 3) neon(f, t, zoom = punch); drawRect(Brush.verticalGradient(0f to Color(0x99000000), .34f to Color.Transparent, .8f to Color.Transparent, 1f to Color(0x80000000))) } }
    if (bar >= 4 && t - 4 * BAR < .5) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = (.85f * exp(-(t - 4 * BAR) / .1).toFloat()))))
    CAPS.firstOrNull { bar >= it.a - 1e-6 && bar < it.b - 1e-6 }?.let { c -> Box(Modifier.fillMaxWidth().padding(top = (c.y / 2).dp), Alignment.TopCenter) { Words(c.text, t - c.a * BAR, size = c.size) } }
}

private class Pic(val name: String, val en: String, val ru: String, val f: Int, val make: Stage.() -> Unit)
private val PICS = listOf(
    Pic("1-play", "YOUR COUCH IS\n*A DRUM KIT*", "ТВОЙ ДИВАН —\n*УДАРНАЯ УСТАНОВКА*", 289) {},
    Pic("2-teach", "PUT EACH DRUM\n*WHERE YOU LIKE*", "СТАВЬ БАРАБАНЫ\n*КУДА ХОЧЕШЬ*", 325) { page = Page.Teach; teaching = Drum.Snare; teachCount = 2 },
    Pic("3-record", "HIT, PLAY,\n*RECORD*", "БЕЙ, ИГРАЙ,\n*ЗАПИСЫВАЙ*", 361) { recordingSince = tick - 14_370_000_000L },
    Pic("4-takes", "SHARE YOUR TAKES\n*WAV + MIDI*", "ДЕЛИСЬ ЗАПИСЬЮ\n*WAV + MIDI*", 361) { page = Page.Takes; takes = listOf(TakeInfo("1", if (S.ru) "31 дек. 2026 г., 11:42" else "Dec 31, 2026, 11:42 AM", 74_000, 312), TakeInfo("2", if (S.ru) "31 дек. 2026 г., 11:20" else "Dec 31, 2026, 11:20 AM", 21_000, 64)) },
    Pic("5-settings", "ON THE COUCH\n*OR IN THE AIR*", "ПО ДИВАНУ\n*ИЛИ ПО ВОЗДУХУ*", 361) { page = Page.Settings },
    Pic("6-private", "NO INTERNET.\n*NO ADS.*", "БЕЗ ИНТЕРНЕТА.\n*БЕЗ РЕКЛАМЫ.*", 361) { page = Page.Welcome })
@Composable private fun Shot(p: Pic) { val img = remember(p) { raw(p.f) }; val px = { v: Float -> (v / 2).dp }
    Canvas(Modifier.fillMaxSize().blur(26.dp)) { photo(img, 1.25f); drawRect(Color(0xA60B0B14)) }
    Phone(stage(p.f, p.f / 30.0, Page.Play).apply(p.make), Modifier.offset(px(140f), px(370f)).size(px(800f), px(1500f)), 2f, img)
    Box(Modifier.fillMaxWidth().padding(top = px(110f)), Alignment.TopCenter) { Words(if (S.ru) p.ru else p.en, 1.0, size = 68f, fast = false) } }
@Composable private fun Feature(img: ImageBitmap) { Canvas(Modifier.fillMaxSize()) { photo(img); neon(9000, 194 / 30.0, all = true); drawRect(Brush.horizontalGradient(0f to Color(0xD90B0B12), .5f to Color.Transparent)) }
    Column(Modifier.fillMaxHeight().padding(start = 48.dp), Arrangement.Center) { Words("*COUCH*\nDRUMS", 1.0, size = 80f, fast = false) } }

fun main(a: Array<String>) {
    load(File(a[0]), File(a[1])); S.ru = false
    if (a[2] == "phone") { val s = Stage().apply { page = Page.Welcome }; ImageComposeScene(710, 1540, Density(1.9f)) { Box(Modifier.fillMaxSize().background(C.back)) { App(s, object : Actions {}) {} } }.also { save(it, File(out, "phone.png"), 0, true); it.close() }; return }
    if (a[2] == "card") { val img = org.jetbrains.skia.Image.makeFromEncoded(File(out, "raw/feature.jpg").readBytes()).toComposeImageBitmap()
        ImageComposeScene(2048, 1000, Density(2f)) { Canvas(Modifier.fillMaxSize()) { photo(img); neon(9000, 194 / 30.0, all = true) } }.also { save(it, File(out, "card.png"), 0, true); it.close() }; return }
    if (a[2] == "store") { val store = File(a[3])
        if (File(out, "raw/feature.jpg").exists()) ImageComposeScene(1024, 500, Density(1f)) { Feature(org.jetbrains.skia.Image.makeFromEncoded(File(out, "raw/feature.jpg").readBytes()).toComposeImageBitmap()) }.also { save(it, File(store, "feature-1024x500.jpg"), 0, false); it.close() }
        ImageComposeScene(512, 512, Density(1f)) { Canvas(Modifier.fillMaxSize()) { drawRect(C.back); icon(Offset(256f, 262f), 512f * .98f) } }.also { save(it, File(store, "icon-512.png"), 0, true); it.close() }
        for (ru in listOf(false, true)) for (p in PICS) { S.ru = ru; ImageComposeScene(1080, 1920, Density(2f)) { Shot(p) }.also { sc -> sc.render(0).close(); save(sc, File(store, (if (ru) "ru/" else "en/") + p.name + ".jpg"), 200_000_000, false); sc.close() } }
        return }
    if (a[2] == "frames") { var f by mutableIntStateOf(a[3].toInt()); val scene = ImageComposeScene(1080, 1920, Density(2f)) { key(f) { Movie(f) } }
        for (i in a[3].toInt() until a[4].toInt()) { f = i; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); save(scene, File(out, "frames/%05d.jpg".format(i)), i * 33_333_333L, false) }; scene.close(); return }
}
