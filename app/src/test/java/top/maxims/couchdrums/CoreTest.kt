package top.maxims.couchdrums

import org.junit.Assert.*
import org.junit.Test
import top.maxims.couchdrums.core.*
import java.util.Random
import kotlin.math.*

/** A pretend drummer: limbs move between the drums in arcs, the camera sees them late and with noise. */
class Drummer(val hits: List<Pair<Long, Drum>>, seed: Long, val fps: Int = 30, val noise: Float = .006f, val bias: Float = 0f) {
    private val r = Random(seed); val zones = defaultZones(all = true)
    val byLimb: Map<Limb, List<Pair<Long, Drum>>>
    init {
        val m = Limb.entries.associateWith { ArrayList<Pair<Long, Drum>>() }; var left = false
        for (h in hits.sortedBy { it.first }) {
            val limb = when (h.second) {
                Drum.KickL -> Limb.FootL; Drum.KickR -> Limb.FootR
                Drum.Hat, Drum.Ride, Drum.Crash2 -> Limb.HandR
                Drum.Snare, Drum.Crash1 -> Limb.HandL
                else -> { left = !left; if (left) Limb.HandL else Limb.HandR }
            }
            m.getValue(limb) += h
        }
        byLimb = m
    }
    private fun at(l: Limb, t: Long): Pair<Float, Float> {
        val h = byLimb.getValue(l); val home = if (l.foot) (if (l == Limb.FootL) Drum.KickL else Drum.KickR) else if (l == Limb.HandL) Drum.Snare else Drum.Hat
        val a = h.lastOrNull { it.first <= t }; val b = h.firstOrNull { it.first > t }
        val za = zones.getValue(a?.second ?: home); val zb = zones.getValue(b?.second ?: a?.second ?: home)
        val top = if (l.foot) .035f else .22f
        if (b == null) { val dt = (t - (a?.first ?: 0)) / 1e9f; return za.x to za.y - (if (l.foot) .01f else .06f) * min(1f, dt / .2f) }
        val from = a?.first ?: (b.first - 600_000_000L); if (t < from) return zb.x to zb.y - (if (l.foot) .01f else .06f)
        val gap = (b.first - from) / 1e9f; val u = (t - from).toFloat() / (b.first - from)
        val s = u * u * (3 - 2 * u); val lift = top * min(1f, gap / .45f) * 4 * u.pow(1.3f) * (1 - u.pow(1.3f))
        return za.x + (zb.x - za.x) * s to za.y + (zb.y - za.y) * s - lift
    }
    /** time of the picture and time when it is known */
    fun frames(end: Long, delay: Long = 70_000_000L) = (0L..end step 1_000_000_000L / fps).map { t ->
        val xy = FloatArray(8); for (l in Limb.entries) { val (x, y) = at(l, t); val k = l.ordinal; val q = if (l.foot) .35f else 1f
            xy[2 * k] = x + bias + r.nextGaussian().toFloat() * noise * q; xy[2 * k + 1] = y + bias + r.nextGaussian().toFloat() * noise * q }
        Body(t, xy, FloatArray(4) { .9f }) to t + delay + (r.nextGaussian() * 6e6).toLong() }
}

fun groove(bpm: Int, bars: Int): List<Pair<Long, Drum>> {
    val e = 60_000_000_000L / bpm / 2; val out = ArrayList<Pair<Long, Drum>>(); val start = 1_000_000_000L
    for (b in 0 until bars) for (i in 0 until 8) {
        val t = start + (b * 8 + i) * e
        if (b % 4 == 3 && i >= 4) { out += t to listOf(Drum.Snare, Drum.Tom, Drum.Tom, Drum.Floor)[i - 4]; continue }
        out += t to if (b % 4 == 0 && i == 0) Drum.Crash2 else if (b % 8 >= 4) Drum.Ride else Drum.Hat
        if (i == 2 || i == 6) out += t to Drum.Snare
        if (i == 0 || i == 4 || i == 5) out += t to Drum.KickR
        if (i == 7) out += t to Drum.KickL
    }
    return out
}

class CoreTest {
    class Score { var ok = 0; var miss = 0; var extra = 0; val which = java.util.TreeMap<Drum, Int>()
        fun add(got: Set<Drum>, want: Set<Drum>) { ok += (got intersect want).size; miss += (want - got).size; extra += (got - want).size; (got - want).forEach { which.merge(it, 1, Int::plus) } }
        override fun toString() = "%3d%% right, %2d%% extra".format(100 * ok / (ok + miss), 100 * extra / (ok + miss)) }

    /** The order of events is the same as in the app: pictures, a blow, the quick answer, later the exact one. */
    private fun play(hits: List<Pair<Long, Drum>>, d: Drummer, wait: Long, quick: List<Score>, exact: Score, tr: Tracker = Tracker().apply { zones = defaultZones(all = true); feet = true }) {
        val groups = hits.groupBy({ it.first }, { it.second }).toSortedMap()
        val events = ArrayList<Triple<Long, Int, () -> Unit>>()
        for ((b, now) in d.frames(hits.last().first + 500_000_000L)) events += Triple(now, 0) { tr.add(b) }
        var i = 0
        for ((t, w) in groups) { val part = quick[i++ * quick.size / groups.size]
            events += Triple(t + 6_000_000L + wait, 1) { part.add(tr.decide(t).map { it.drum }.toSet(), w.toSet()) }
            events += Triple(t + 190_000_000L, 2) { exact.add(tr.settle(t).map { it.drum }.toSet(), w.toSet()) } }
        events.sortedWith(compareBy({ it.first }, { it.second })).forEach { it.third() }
    }

    @Test fun whichDrum() {
        for ((title, noise, fps) in listOf(Triple("normal", .006f, 30), Triple("noisy", .014f, 30), Triple("slow phone", .008f, 18))) for (bpm in listOf(80, 140)) for (wait in listOf(0L, 25L)) {
            val q = List(3) { Score() }; val e = Score()
            for (s in 1L..5L) { val h = groove(bpm, 24); play(h, Drummer(h, s, fps, noise), wait * 1_000_000L, q, e) }
            println("$title live ${q[2].which}, $bpm bpm, wait $wait ms: start $q end; exact $e ${e.which}")
            assertTrue("exact", e.ok > e.miss * 4); assertTrue("live", q[2].ok > q[2].miss * 2.5)
        }
    }

    private fun thump(buf: FloatArray, at: Int, amp: Float, f: Double, r: Random) {
        for (i in 0 until 7000) if (at + i < buf.size) { val t = i / 48000.0
            buf[at + i] += (amp * exp(-t * 38) * (.75 * sin(2 * PI * f * t) + .35 * r.nextGaussian() * exp(-t * 200)) * min(1.0, i / 60.0)).toFloat() }
    }

    @Test fun blowsInTheMicrophone() {
        val r = Random(5); val buf = FloatArray(48000 * 40) { (r.nextGaussian() * .0015).toFloat() }
        val truth = ArrayList<Pair<Int, Float>>(); var t = 48000
        while (t < buf.size - 9000) { val a = 10f.pow(-1.3f + r.nextFloat() * 1.1f); thump(buf, t, a, 90 + r.nextInt(120).toDouble(), r); truth += t to a; t += 4300 + r.nextInt(14000) }
        val found = ArrayList<Pair<Long, Float>>()
        val d = OnsetDetector(48000) { s, v -> found += s to v }
        val block = FloatArray(96); for (o in 0 until buf.size / 96) { buf.copyInto(block, 0, o * 96, o * 96 + 96); d.process(block, 96) }
        var ok = 0; var late = 0L; val pairs = ArrayList<Pair<Float, Float>>()
        for ((s, a) in truth) found.firstOrNull { it.first - s in -200..1500 }?.let { ok++; late += it.first - s; pairs += ln(a) to it.second }
        val ma = pairs.map { it.first }.average(); val mv = pairs.map { it.second }.average()
        val corr = pairs.sumOf { (it.first - ma) * (it.second - mv) } / sqrt(pairs.sumOf { (it.first - ma).pow(2) } * pairs.sumOf { (it.second - mv).pow(2) })
        println("blows ${truth.size}, found $ok, false ${found.size - ok}, mark is ${late / max(ok, 1) / 48.0} ms late, strength correlation ${"%.2f".format(corr)}")
        assertTrue(ok >= truth.size * .93); assertTrue(found.size - ok <= truth.size * .04); assertTrue(corr > .75)
    }

    /** A pillow two metres away: a thud of 90..160 Hz only a little louder than the room, with somebody talking nearby. */
    @Test fun quietPillow() {
        for ((room, blow) in listOf(.0004f to .006f, .001f to .012f, .003f to .035f)) {
            val r = Random(9); var hum = 0f; val buf = FloatArray(48000 * 30) { hum += (r.nextGaussian().toFloat() - hum) * .3f; hum * room * 1.6f }
            val truth = ArrayList<Int>(); var t = 96000; while (t < buf.size - 9000) { thump(buf, t, blow * (.6f + r.nextFloat()), 90 + r.nextInt(70).toDouble(), r); truth += t; t += 9000 + r.nextInt(12000) }
            val found = ArrayList<Long>(); val d = OnsetDetector(48000) { s, _ -> found += s }; d.sensitivity = .55f; d.moving = 1
            val b = FloatArray(96); for (o in 0 until buf.size / 96) { buf.copyInto(b, 0, o * 96, o * 96 + 96); d.process(b, 96) }
            val ok = truth.count { s -> found.any { it - s in -200..1500 } }; println("room $room pillow $blow: heard $ok of ${truth.size}, false ${found.size - ok}")
            assertTrue(ok >= truth.size * .9); assertTrue(found.size - ok <= truth.size * .1)
        }
    }

    /** Something bright falls on one of three places; the camera is late. No hands are known. */
    @Test fun movementAlone() {
        val r = Random(4); val z = defaultZones(); val drums = listOf(Drum.Hat, Drum.Snare, Drum.Floor); val m = Motion(); var ok = 0; var all = 0
        var now = 0L; var place = floatArrayOf(.5f, .2f)
        fun picture(x: Float, y: Float) { now += 33_000_000L; m.add(now, now, FloatArray(64 * 48) { i -> val dx = (i % 64 + .5f) / 64 - x; val dy = (i / 64 + .5f) / 48 - y; 90f + (i % 7) * 3 + (if (abs(dx) < .05f && dy in -.25f..0f) 80f else 0f) + r.nextGaussian().toFloat() * 1.5f }, 64, 48) }
        repeat(12) { picture(.5f, .2f) }
        for (n in 0 until 60) { val d = if (n < 12) drums[n / 4] else drums[r.nextInt(3)]; val q = z.getValue(d); val from = place
            for (i in 1..8) { val u = i / 10f; picture(from[0] + (q.x - from[0]) * u, from[1] + (q.y - from[1]) * u - .5f * u * (1 - u)) }      // the last 70 ms are not seen yet
            val t = now + 66_000_000L; val g = m.decide(t, z)?.first
            for (i in 9..10) picture(from[0] + (q.x - from[0]) * i / 10f, from[1] + (q.y - from[1]) * i / 10f); picture(q.x, q.y - .06f)
            if (n < 12) { val p = m.place(t)!!; if (n % 4 == 3) println("$d is at ${q.x} ${q.y}, movement at ${"%.2f %.2f".format(p.first, p.second)}"); m.learn(t, d) } else { all++; if (g == d) ok++ }
            place = floatArrayOf(q.x, q.y - .06f) }
        println("movement alone: $ok of $all"); assertTrue(ok >= all * .75)
    }

    @Test fun air() {
        for (bpm in listOf(80, 110)) { val h = groove(bpm, 16); val d = Drummer(h, 3); val tr = Tracker().apply { zones = defaultZones(all = true); feet = true }; val got = ArrayList<Pair<Long, Drum>>()
            for ((b, now) in d.frames(h.last().first + 500_000_000L)) { tr.add(b); tr.strikes(now, false).forEach { got += now to it.drum } }
            val left = got.toMutableList(); var ok = 0; var late = 0L
            for ((t, w) in h) left.firstOrNull { it.second == w && it.first - t in -90_000_000L..150_000_000L }?.let { ok++; late += it.first - t; left.remove(it) }
            println("air $bpm: right ${100 * ok / h.size}%, extra ${100 * left.size / h.size}%, ${late / max(ok, 1) / 1_000_000} ms late") }
    }

    @Test fun takeSurvives() {
        val t = Take("a", 2000, listOf(Take.Note(0, Drum.KickR, 1f), Take.Note(500, Drum.Snare, .5f)))
        val b = Take.read(t.write())!!; assertEquals(2, b.notes.size); assertEquals(Drum.Snare, b.notes[1].drum); assertEquals(500L, b.notes[1].ms)
        val m = b.midi(); assertEquals("MThd", String(m, 0, 4)); assertEquals(m.size - 22, (m[20].toInt() and 255) * 256 + (m[21].toInt() and 255))
        assertNull(Take.read("nonsense"))
    }
}
