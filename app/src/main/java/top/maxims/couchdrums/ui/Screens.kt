package top.maxims.couchdrums.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import top.maxims.couchdrums.core.*
import kotlin.math.*

@Composable fun App(s: Stage, a: Actions, camera: @Composable (Modifier) -> Unit) = Box(Modifier.fillMaxSize().background(C.back)) {
    when (s.page) {
        Page.Welcome -> Welcome(a)
        Page.Play, Page.Teach -> StageScreen(s, a, camera)
        Page.Takes -> TakesScreen(s, a)
        Page.Settings -> SettingsScreen(s, a)
    }
}

/* ---------- the stage ---------- */

@Composable private fun StageScreen(s: Stage, a: Actions, camera: @Composable (Modifier) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
    val teach = s.page == Page.Teach; val maxW = maxWidth; val maxH = maxHeight
    if (maxW > maxH) Row(Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val camW = min(maxH.value * 4 / 3, maxW.value - 290).dp
        View(s, a, camera, Modifier.width(camW).aspectRatio(4f / 3).align(Alignment.CenterVertically))
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (teach) TeachPanel(s, a, Modifier.weight(1f)) else {
                Counters(s); if (maxH > 420.dp) Wave(s, Modifier.fillMaxWidth().height(52.dp))
                Lanes(s, a, Modifier.weight(1f)); Bar(s, a) }
        }
    } else Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val rest = if (teach) 330 else 356
        val camH = min((maxW.value - 16) * 4 / 3, maxH.value - rest).dp
        if (!teach) Counters(s)
        View(s, a, camera, Modifier.height(camH).aspectRatio(3f / 4).align(Alignment.CenterHorizontally))
        if (teach) TeachPanel(s, a, Modifier.weight(1f)) else { Lanes(s, a, Modifier.weight(1f)); Bar(s, a) }
    }
}

@Composable private fun View(s: Stage, a: Actions, camera: @Composable (Modifier) -> Unit, m: Modifier) = Box(m.clip(RoundedCornerShape(18.dp)).background(C.panel)) {
    camera(Modifier.fillMaxSize())
    Kit(s, a, Modifier.fillMaxSize())
    val note = s.problem?.let(S::broken) ?: if (!s.ready) S.loading else s.hint ?: if (s.handsSeen == 0) S.noHands else null
    if (note != null) Box(Modifier.align(Alignment.TopCenter).padding(10.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xD90F1016)).padding(horizontal = 14.dp, vertical = 8.dp)) { T(note, 13, if (s.problem != null) C.red else C.text, center = true) }
    Status(s, Modifier.align(Alignment.BottomStart).padding(8.dp))
}

/** What the app notices right now: hands and sound. */
@Composable private fun Status(s: Stage, m: Modifier) = Row(m.clip(RoundedCornerShape(10.dp)).background(Color(0xB30F1016)).padding(horizontal = 10.dp, vertical = 5.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(if (s.handsSeen > 0) Color(0xFF2EE6B0) else C.dim)); T(S.hands(s.handsSeen), 11, lines = 1); Spacer(Modifier.width(4.dp)); T(S.mic, 11)
    Canvas(Modifier.size(54.dp, 8.dp)) { s.tick; val v = (s.mic / 2).coerceIn(0f, 1f); val r = CornerRadius(size.height / 2)
        drawRoundRect(C.line, cornerRadius = r); drawRoundRect(if (v >= .5f) C.hot else C.dim, size = Size(size.width * v, size.height), cornerRadius = r); drawLine(C.text, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.5.dp.toPx()) }
}

/** The neon drums over the camera picture. */
@Composable private fun Kit(s: Stage, a: Actions, m: Modifier) {
    val measure = rememberTextMeasurer(); val zones by rememberUpdatedState(s.zones); val teach = s.page == Page.Teach
    val label = TextStyle(fontFamily = Fonts.body, fontWeight = FontWeight(700), fontSize = 11.sp)
    fun drumAt(o: Offset, w: Float, h: Float) = zones.filter { it.value.on }.minByOrNull { (_, z) -> ((o.x / w - z.x) / z.rx).pow(2) + ((o.y / h - z.y) / z.ry).pow(2) }
        ?.takeIf { (_, z) -> ((o.x / w - z.x) / z.rx).pow(2) + ((o.y / h - z.y) / z.ry).pow(2) < 3f }?.key
    Canvas(m.semantics { contentDescription = Drum.entries.joinToString { S.name(it) } }
        .pointerInput(teach) {
            if (teach) { var d: Drum? = null
                detectDragGestures(onDragStart = { d = drumAt(it, size.width.toFloat(), size.height.toFloat()) }, onDragEnd = { d = null }) { c, by ->
                    d?.let { k -> val z = zones.getValue(k); a.move(k, (z.x + by.x / size.width).coerceIn(.03f, .97f), (z.y + by.y / size.height).coerceIn(.03f, .97f)) }; c.consume() }
            } else awaitEachGesture { val p = awaitFirstDown(); drumAt(p.position, size.width.toFloat(), size.height.toFloat())?.let(a::tap) }
        }.then(if (teach) Modifier.pointerInput(Unit) { detectTapGestures { drumAt(it, size.width.toFloat(), size.height.toFloat())?.let(a::teach) } } else Modifier)) {
        val now = s.tick
        drawRect(Brush.verticalGradient(listOf(Color(0x66080A12), Color(0x8C080A12))))
        // sparks where something moves
        val mo = s.motion; val mw = s.motionW; if (mo.isNotEmpty()) { val mh = mo.size / mw; for (i in mo.indices) if (mo[i] > 3f) drawCircle(C.hot.copy(alpha = min(.55f, mo[i] / 45f)), size.width / mw * .28f, Offset((i % mw + .5f) * size.width / mw, (i / mw + .5f) * size.height / mh)) }
        for (d in Drum.entries.filter { zones.getValue(it).on }.sortedBy { zones.getValue(it).y }) {
            val z = zones.getValue(d); val at = s.flashAt[d.ordinal]
            val f = if (at == 0L) 0f else exp(-(now - at).coerceAtLeast(0) / 1.6e8f) * (.5f + .5f * s.flashV[d.ordinal])
            val off = teach && s.teaching != null && s.teaching != d
            drum(d, Offset(z.x * size.width, z.y * size.height), Size(z.rx * size.width, z.ry * size.height), f, if (off) .3f else 1f)
            val t = measure.measure(AnnotatedString(S.short(d)), label.copy(color = if (f > .3f) Color(0xFF0F1016) else d.tint.copy(alpha = if (off) .35f else 1f)))
            val y = min(z.y * size.height + z.ry * size.height * (if (d.midi in CYMBALS) .6f else 1.15f) + 5.dp.toPx(), size.height - t.size.height - 6.dp.toPx()); val x = (z.x * size.width - t.size.width / 2f).coerceIn(4f, max(4f, size.width - t.size.width - 4f))
            drawRoundRect(if (f > .3f) d.tint else Color(0xCC0F1016), Offset(x - 5.dp.toPx(), y - 1.dp.toPx()), Size(t.size.width + 10.dp.toPx(), t.size.height + 2.dp.toPx()), CornerRadius(5.dp.toPx()))
            drawText(t, topLeft = Offset(x, y))
        }
        s.body?.let { b -> if (now - b.t < 400_000_000L) for (l in Limb.entries) if (b.seen[l.ordinal] > .35f) {
            val p = Offset(b.xy[2 * l.ordinal] * size.width, b.xy[2 * l.ordinal + 1] * size.height)
            drawCircle(Color.White.copy(alpha = .25f), 9.dp.toPx(), p); drawCircle(Color.White, 3.5f.dp.toPx(), p) } }
    }
}

private val CYMBALS = setOf(42, 51, 49, 57)

/** One drum in perspective: a shell, a cymbal or a pedal. [f] is how fresh the last blow is, 0..1. */
fun DrawScope.drum(d: Drum, c: Offset, r: Size, f: Float, alpha: Float = 1f) {
    val ink = lerp(d.tint, Color.White, f * .6f).copy(alpha = alpha); val u = 1.dp.toPx(); val k = 1 + f * .12f
    fun ring(w: Float, h: Float, dy: Float, a: Float = 1f, thick: Float = 2f) {
        val tl = Offset(c.x - w * k, c.y + dy - h * k); val sz = Size(2 * w * k, 2 * h * k)
        drawOval(ink.copy(alpha = ink.alpha * .13f * a), tl, sz, style = Stroke((thick + 9) * u)); drawOval(ink.copy(alpha = ink.alpha * .22f * a), tl, sz, style = Stroke((thick + 4) * u)); drawOval(ink.copy(alpha = ink.alpha * a), tl, sz, style = Stroke(thick * u))
    }
    if (f > .02f) drawOval(Brush.radialGradient(listOf(d.tint.copy(alpha = .75f * f), Color.Transparent), c, max(r.width, 1f) * (1.3f + f)), Offset(c.x - r.width * 2.4f, c.y - r.height * 2.4f), Size(r.width * 4.8f, r.height * 4.8f))
    if (f > .02f) ring(r.width * (1 + (1 - f) * .9f), r.height * (1 + (1 - f) * .9f), 0f, f, 1.5f)
    when {
        d.foot -> { val p = Path().apply { moveTo(c.x, c.y - r.height * k); lineTo(c.x + r.width * k, c.y); lineTo(c.x, c.y + r.height * k); lineTo(c.x - r.width * k, c.y); close() }
            drawPath(p, ink.copy(alpha = alpha * (.12f + .4f * f))); drawPath(p, ink.copy(alpha = alpha * .2f), style = Stroke(8 * u, join = StrokeJoin.Round)); drawPath(p, ink, style = Stroke(2 * u, join = StrokeJoin.Round)); ring(r.width * .3f, r.height * .3f, 0f, .8f, 1.5f) }
        d.midi in CYMBALS -> { drawOval(ink.copy(alpha = alpha * (.10f + .5f * f)), Offset(c.x - r.width * k, c.y - r.height * .55f * k), Size(2 * r.width * k, 1.1f * r.height * k))
            ring(r.width, r.height * .55f, 0f); ring(r.width * .62f, r.height * .33f, 0f, .4f, 1f); ring(r.width * .2f, r.height * .13f, -r.height * .08f, .9f, 1.5f) }
        else -> { val h = r.height * .6f; val top = -h * .5f
            drawOval(ink.copy(alpha = alpha * (.12f + .5f * f)), Offset(c.x - r.width * k, c.y + top - r.height * .62f * k), Size(2 * r.width * k, 1.24f * r.height * k))
            ring(r.width, r.height * .62f, top); val tl = Offset(c.x - r.width * k, c.y + top + h - r.height * .62f * k); val sz = Size(2 * r.width * k, 1.24f * r.height * k)
            drawArc(ink.copy(alpha = ink.alpha * .2f), 0f, 180f, false, tl, sz, style = Stroke(7 * u)); drawArc(ink, 0f, 180f, false, tl, sz, style = Stroke(2 * u))
            for (i in 0..6) { val an = PI * i / 6; val x = c.x + r.width * k * cos(an).toFloat(); val y = c.y + top + r.height * .62f * k * sin(an).toFloat(); drawLine(ink.copy(alpha = alpha * .7f), Offset(x, y), Offset(x, y + h), 1.5f * u) } }
    }
}

@Composable private fun Counters(s: Stage) = Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    T("COUCH\nDRUMS", 13, C.hot, 800, head = true); Spacer(Modifier.weight(1f))
    Column(horizontalAlignment = Alignment.End) { T(S.hits, 11, C.dim); T(s.hits.toString().padStart(3, '0'), 22, weight = 700, lines = 1) }
    Spacer(Modifier.width(20.dp))
    val sec by remember { derivedStateOf { if (s.recordingSince == 0L) 0L else max(0, (s.tick - s.recordingSince) / 100_000_000) } }
    Column(horizontalAlignment = Alignment.End) { T(S.time, 11, C.dim); T("%d:%02d.%d".format(sec / 600, sec / 10 % 60, sec % 10), 22, if (s.recordingSince != 0L) C.red else C.text, 700, lines = 1) }
}

@Composable private fun Wave(s: Stage, m: Modifier) = Canvas(m.clip(RoundedCornerShape(12.dp)).background(C.panel)) {
    s.tick; val n = s.wave.size; val w = size.width / n; val at = s.waveAt
    for (i in 0 until n) { val v = s.wave[(at + i) % n].coerceIn(0f, 1f).pow(.5f) * size.height * .46f + .5f
        drawLine(lerp(C.dim, C.hot, (v / size.height * 3).coerceIn(0f, 1f)), Offset(i * w, size.height / 2 - v), Offset(i * w, size.height / 2 + v), w) }
}

/** The last three seconds of every drum and the strength of its last blow. */
@Composable private fun Lanes(s: Stage, a: Actions, m: Modifier) = Column(m.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.panel).padding(horizontal = 10.dp, vertical = 4.dp)) {
    for (d in ORDER.filter { s.zones.getValue(it).on }) Row(Modifier.fillMaxWidth().weight(1f, false).heightIn(max = 56.dp).clickable(role = Role.Button) { a.tap(d) }, verticalAlignment = Alignment.CenterVertically) {
        T(S.short(d), 12, d.tint, 600, Modifier.width(76.dp), lines = 1)
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val now = s.tick; val u = 1.dp.toPx(); val span = 3e9f; val bar = 46 * u; val w = size.width - bar - 10 * u; val y = size.height / 2
            drawLine(C.line, Offset(0f, y), Offset(w, y), u)
            for (h in s.history) if (h.drum == d && now - h.t < span) { val x = w * (1 - (now - h.t).coerceAtLeast(0) / span); val l = size.height * (.14f + .28f * h.velocity)
                drawLine(d.tint.copy(alpha = .35f + .65f * h.velocity), Offset(x, y - l), Offset(x, y + l), 2.5f * u, StrokeCap.Round) }
            val f = s.flashV[d.ordinal] * if (s.flashAt[d.ordinal] == 0L) 0f else exp(-(now - s.flashAt[d.ordinal]).coerceAtLeast(0) / 5e8f)
            for (i in 0 until 10) drawRoundRect(if (f * 10 > i + .3f) d.tint else C.line, Offset(size.width - bar + i * bar / 10, y - 4 * u), Size(bar / 10 - 1.5f * u, 8 * u), CornerRadius(u))
        }
    }
}
private val ORDER = listOf(Drum.Crash1, Drum.Crash2, Drum.Ride, Drum.Hat, Drum.Tom, Drum.Floor, Drum.Snare, Drum.KickL, Drum.KickR)

@Composable private fun Bar(s: Stage, a: Actions) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val rec = s.recordingSince != 0L
    Row(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(if (rec) C.red else C.hot).clickable(role = Role.Button, onClick = a::record), Arrangement.Center, Alignment.CenterVertically) {
        val ink = if (rec) Color.White else Color(0xFF1B0B03)
        Box(Modifier.size(13.dp).clip(if (rec) RoundedCornerShape(3.dp) else CircleShape).background(ink)); Spacer(Modifier.width(10.dp)); T(if (rec) S.stop else S.record, 15, ink, 700, lines = 1) }
    if (!rec) { Btn(S.setup, { a.open(Page.Teach) }, Modifier.height(52.dp), Icons.target, wide = false); Btn(S.takes, { a.open(Page.Takes) }, Modifier.height(52.dp), Icons.list, wide = false); Btn(S.settings, { a.open(Page.Settings) }, Modifier.height(52.dp), Icons.sliders, wide = false) }
}

/* ---------- teaching ---------- */

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun TeachPanel(s: Stage, a: Actions, m: Modifier) = Column(m.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val d = s.teaching
    T(if (d == null) S.teachTitle else S.teachNow(d), 17, d?.tint ?: C.text, 700, head = true)
    if (d == null) T(S.teachText, 13, C.dim) else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(4) { i -> Box(Modifier.weight(1f).height(10.dp).clip(CircleShape).background(if (i < s.teachCount) d.tint else C.raised)) } }
    FlowRow(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (x in ORDER) { val on = x == d; val here = s.zones.getValue(x).on
            Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) x.tint else if (here) C.raised else C.panel).clickable(role = Role.Button) { a.teach(if (on) null else x) }.padding(horizontal = 13.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                if (s.zones.getValue(x).taught) Glyph(Icons.check, if (on) C.back else x.tint, 16.dp)
                T(S.short(x), 13, if (on) C.back else if (here) C.text else C.dim, 600, lines = 1) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (d != null) Btn(S.remove, { a.remove(d) }) else Btn(S.reset, a::resetZones); Btn(S.done, { a.open(Page.Play) }, Modifier.weight(1f), fill = C.hot, ink = Color(0xFF1B0B03)) }
}

/* ---------- the other pages ---------- */

@Composable private fun PageFrame(title: String, a: Actions, body: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), Alignment.TopCenter) {
    Column(Modifier.widthIn(max = 620.dp).fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Btn(S.back, { a.open(Page.Play) }, icon = Icons.back, wide = false); T(title, 20, weight = 700, head = true) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp), Arrangement.spacedBy(10.dp), content = body)
    }
}

@Composable private fun TakesScreen(s: Stage, a: Actions) = PageFrame(S.takes, a) {
    if (s.takes.isEmpty()) T(S.noTakes, 15, C.dim, modifier = Modifier.padding(top = 12.dp))
    for (t in s.takes) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.panel).padding(14.dp), Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { val on = s.playingTake == t.id
            Box(Modifier.size(48.dp).clip(CircleShape).background(C.hot).clickable(role = Role.Button) { a.playTake(t.id) }.semantics { contentDescription = if (on) S.stop else S.play }, Alignment.Center) { Glyph(if (on) Icons.stop else Icons.play, Color(0xFF1B0B03)) }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) { T(t.title, 15, weight = 700, lines = 1); T("%d:%02d · %s".format(t.length / 60000, t.length / 1000 % 60, S.takeHits(t.hits)), 13, C.dim) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("WAV", { a.shareTake(t.id, false) }, Modifier.weight(1f)); Btn("MIDI", { a.shareTake(t.id, true) }, Modifier.weight(1f)); Btn(S.delete, { a.deleteTake(t.id) }, icon = Icons.trash, wide = false) }
    }
}

@Composable private fun Part(title: String, note: String? = null, body: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(8.dp)) { T(title, 14, weight = 700); body(); if (note != null) T(note, 12, C.dim) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Line(v: Float, name: String, set: (Float) -> Unit) = Slider(v, set, Modifier.semantics { contentDescription = name }, colors = SliderDefaults.colors(thumbColor = C.hot, activeTrackColor = C.hot, inactiveTrackColor = C.raised))

@Composable private fun SettingsScreen(s: Stage, a: Actions) = PageFrame(S.settings, a) {
    val p = s.prefs
    Part(S.mode, if (p.air) S.airText else S.couchText) { Pick(S.couch, S.air, p.air) { a.set(p.copy(air = it)) } }
    Part(S.with) { Pick(S.sticks, S.hands, !p.sticks) { a.set(p.copy(sticks = !it)) } }
    Part(S.kick, if (p.feet) S.kickText else null) { Pick(S.byHand, S.byFoot, p.feet) { a.set(p.copy(feet = it)) } }
    Part(S.camera) { Pick(S.rear, S.front, p.front) { a.set(p.copy(front = it)) } }
    Part(S.answer) { Pick(S.fast, S.exact, p.wait > 20) { a.set(p.copy(wait = if (it) 35 else 10)) } }
    Part(S.sens) { Line(p.sensitivity, S.sens) { a.set(p.copy(sensitivity = it)) } }
    Part(S.volume) { Line(p.volume, S.volume) { a.set(p.copy(volume = it)) } }
    T(S.privacy, 12, C.dim, modifier = Modifier.padding(top = 12.dp)); Btn(S.policy, a::policy); T(S.credits, 12, C.dim)
}

@Composable private fun Welcome(a: Actions) = BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp)) {
    val wide = maxWidth > maxHeight; val narrow = maxWidth < 340.dp
    val art = @Composable { m: Modifier -> Canvas(m) { sofa() } }
    val words = @Composable { m: Modifier -> Column(m, Arrangement.spacedBy(16.dp)) { T(S.welcome, if (narrow) 24 else 30, weight = 800, head = true); T(S.welcomeText, 15, C.text); T(S.privacy, 13, C.dim)
        Btn(S.allow, a::allow, Modifier.fillMaxWidth(), fill = C.hot, ink = Color(0xFF1B0B03)) } }
    if (wide) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) { art(Modifier.weight(1f).aspectRatio(1.25f)); words(Modifier.weight(1f).verticalScroll(rememberScrollState())) }
    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(20.dp, Alignment.CenterVertically)) { art(Modifier.fillMaxWidth().aspectRatio(1.25f)); words(Modifier.fillMaxWidth()) }
}

/** A sofa with pillows that are drums. */
fun DrawScope.sofa(lit: Boolean = true) {
    val w = size.width; val h = size.height
    fun box(x: Float, y: Float, a: Float, b: Float, r: Float, c: Color) = drawRoundRect(c, Offset(x * w, y * h), Size(a * w, b * h), CornerRadius(r * w))
    drawOval(Color(0xFF090A0E), Offset(.05f * w, .84f * h), Size(.9f * w, .12f * h))
    box(.13f, .82f, .04f, .09f, .01f, Color(0xFF5A3B28)); box(.83f, .82f, .04f, .09f, .01f, Color(0xFF5A3B28))
    box(.10f, .22f, .80f, .50f, .07f, Color(0xFF343A55)); box(.14f, .27f, .355f, .36f, .04f, Color(0xFF3F4666)); box(.505f, .27f, .355f, .36f, .04f, Color(0xFF3F4666))
    box(.09f, .60f, .82f, .25f, .04f, Color(0xFF2B3048)); box(.15f, .56f, .345f, .16f, .035f, Color(0xFF4A5278)); box(.505f, .56f, .345f, .16f, .035f, Color(0xFF4A5278))
    box(.03f, .42f, .13f, .44f, .055f, Color(0xFF3A4060)); box(.84f, .42f, .13f, .44f, .055f, Color(0xFF3A4060))
    if (!lit) return
    fun d(d: Drum, x: Float, y: Float, r: Float, f: Float) = drum(d, Offset(x * w, y * h), Size(r * w, r * .8f * h), f)
    d(Drum.Crash1, .25f, .20f, .10f, 0f); d(Drum.Crash2, .75f, .18f, .10f, .5f); d(Drum.Hat, .16f, .43f, .085f, 0f); d(Drum.Tom, .44f, .40f, .085f, 0f); d(Drum.Ride, .84f, .42f, .10f, 0f)
    d(Drum.Floor, .66f, .60f, .10f, 0f); d(Drum.Snare, .35f, .62f, .10f, .8f); d(Drum.KickR, .52f, .88f, .08f, 0f)
}
