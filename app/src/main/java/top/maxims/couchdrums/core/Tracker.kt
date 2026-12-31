package top.maxims.couchdrums.core

import kotlin.math.*

/** One picture: tips of both sticks and both feet, x,y pairs in the order of [Limb]; [seen] is how surely each is visible. */
class Body(val t: Long, val xy: FloatArray, val seen: FloatArray)

/** What the tracker knows of a limb for the moment t. y grows downwards. */
class Look(val x: Float, val y: Float, val vy: Float, val activity: Float, val low: Float)

class Choice(val drum: Drum, val limb: Limb, val score: Float, val look: Look)

/** Remembers the last second of movement and tells which drum a blow belongs to. */
class Tracker(var aspect: Float = 1.6f) {
    private val body = ArrayDeque<Body>()
    @Volatile var zones: Map<Drum, Zone> = defaultZones()
    /** The kick is played with feet; otherwise every drum is for hands. */
    @Volatile var feet = false
    private val armed = BooleanArray(4) { true }
    private val topY = FloatArray(4) { 1f }

    @get:Synchronized val lastTime get() = body.lastOrNull()?.t ?: 0L

    @Synchronized fun add(b: Body) {
        if (body.isNotEmpty() && b.t <= body.last().t) return
        body.addLast(b)
        while (body.size > 90 || b.t - body.first().t > 1_500_000_000L) body.removeFirst()
    }

    @Synchronized fun clear() { body.clear(); armed.fill(true) }

    /** The limb at the moment [t]: between pictures if there are later ones, otherwise carried on a little. */
    @Synchronized fun look(limb: Limb, t: Long): Look? {
        val k = limb.ordinal
        val near = body.filter { it.seen[k] > .35f && it.t > t - 450_000_000L && it.t < t + 60_000_000L }
        val before = near.filter { it.t <= t }
        if (before.size < 3) return null
        val after = near.firstOrNull { it.t > t }
        val a = before.last(); val p = before[before.size - 2]
        val dt = (a.t - p.t) / 1e9f
        val vx = (a.xy[2 * k] - p.xy[2 * k]) / dt; val vy = (a.xy[2 * k + 1] - p.xy[2 * k + 1]) / dt
        val x: Float; val y: Float
        if (after != null) {
            val u = (t - a.t).toFloat() / (after.t - a.t)
            x = a.xy[2 * k] + (after.xy[2 * k] - a.xy[2 * k]) * u
            // the blow is the lowest point, and it may fall between two pictures
            y = max(a.xy[2 * k + 1], after.xy[2 * k + 1])
        } else {
            val ahead = min((t - a.t) / 1e9f, .08f) * .75f
            x = a.xy[2 * k] + vx * ahead; y = a.xy[2 * k + 1] + max(vy, 0f) * ahead
        }
        var act = 0f; var hi = 1f; var lo = 0f
        for (i in 1 until before.size) {
            val b = before[i]; val c = before[i - 1]
            hi = min(hi, b.xy[2 * k + 1]); lo = max(lo, b.xy[2 * k + 1])
            if (b.t < t - 260_000_000L) continue
            val d = hypot((b.xy[2 * k] - c.xy[2 * k]) * aspect, b.xy[2 * k + 1] - c.xy[2 * k + 1]) / ((b.t - c.t) / 1e9f)
            act = max(act, d)
        }
        lo = max(lo, y)
        return Look(x, y, vy, act, if (lo - hi < .012f) .5f else ((y - hi) / (lo - hi)).coerceIn(0f, 1f))
    }

    /** Nearest drum of a limb and its squared distance in zone sizes. */
    private fun drumAt(limb: Limb, x: Float, y: Float): Pair<Drum, Float>? =
        zones.entries.filter { it.value.on && if (feet) it.key.foot == limb.foot else !limb.foot }.map { (d, z) -> val dx = (x - z.x) / z.rx; val dy = (y - z.y) / z.ry; d to dx * dx + dy * dy }.minByOrNull { it.second }

    val sees: Boolean @Synchronized get() = body.takeLast(8).any { b -> b.seen.any { it > .35f } }

    /** What each limb was doing when a blow was heard, waiting for the exact answer. */
    private class Guess(val t: Long, val feat: Array<FloatArray?>)
    private class Memory(val feat: FloatArray, val drum: Drum?)
    private val guesses = ArrayDeque<Guess>()
    private val memory = Array(4) { ArrayDeque<Memory>() }

    @Synchronized fun forget() { memory.forEach { it.clear() }; guesses.clear() }

    /** How much a limb trembles on the pictures when it is still: the bend of its path, the middle value. */
    private fun tremble(k: Int): Float {
        val b = body.filter { it.seen[k] > .35f }; if (b.size < 8) return .004f
        val e = (1 until b.size - 1).map { abs(b[it - 1].xy[2 * k + 1] - 2 * b[it].xy[2 * k + 1] + b[it + 1].xy[2 * k + 1]) }.sorted()
        return e[e.size / 3] / 1.05f                    // a third of a normal spread, square root of 6
    }
    private fun travel(limb: Limb) = (4.2f * tremble(limb.ordinal)).let { if (limb.foot) it.coerceIn(.013f, .02f) else it.coerceIn(.045f, .075f) }

    /** Place and direction of a limb on the last pictures, carried on to the moment [t]. */
    private fun feature(k: Int, t: Long): FloatArray? {
        val b = body.filter { it.seen[k] > .35f && it.t <= t }.takeLast(4)
        if (b.size < 3 || t - b.last().t > 250_000_000L) return null
        val a = b.last(); val p = b[b.size - 3]; val dt = (a.t - p.t) / 1e9f
        val vx = (a.xy[2 * k] - p.xy[2 * k]) / dt; val vy = (a.xy[2 * k + 1] - p.xy[2 * k + 1]) / dt
        val age = min((t - a.t) / 1e9f, .12f); val s = if (k > 1) 3f else 1f
        return floatArrayOf((a.xy[2 * k] + vx * age * .6f) * s, (a.xy[2 * k + 1] + vy * age * .6f) * s, vx * .07f * s, vy * .07f * s)
    }

    /**
     * Who made the blow heard at [t], said at once. The camera is late, so the stick is usually seen still in the air:
     * the answer comes from earlier blows that began the same way ([settle] collects them), and from plain
     * movement while there are none.
     */
    @Synchronized fun decide(t: Long): List<Choice> {
        val g = Guess(t, Array(4) { feature(it, t) })
        guesses.addLast(g); if (guesses.size > 12) guesses.removeFirst()
        val all = ArrayList<Choice>()
        for (limb in Limb.entries) {
            val k = limb.ordinal; val f = g.feat[k] ?: continue; val l = look(limb, t) ?: continue
            val s = if (limb.foot) 3f else 1f
            // plain movement: going down is likely, going up is not
            val (drum, d) = drumAt(limb, l.x, l.y + max(0f, f[3] / s)) ?: continue
            val travel = travel(limb)
            val moving = (l.activity * .1f / travel).coerceIn(0f, 1f)
            val down = 1 / (1 + exp(-f[3] / (if (limb.foot) .012f else .03f)))
            val guess = moving * down * (.3f + .7f * exp(-d / 6f))
            // earlier blows
            val w = FloatArray(Drum.entries.size); var sum = 0f
            for (m in memory[k]) {
                var q = 0f; for (i in 0..3) { val e = (m.feat[i] - f[i]) / .045f; q += e * e }
                val x = exp(-q / 2); sum += x; if (m.drum != null) w[m.drum.ordinal] += x
            }
            val best = Drum.entries.maxBy { w[it.ordinal] }; val prior = .25f
            val p = w[best.ordinal] / (sum + prior) + if (best == drum || w[best.ordinal] == 0f) guess * prior / (sum + prior) else 0f
            val q = guess * prior / (sum + prior)
            all += if (w[best.ordinal] > 0f && p >= q) Choice(best, limb, p, l) else Choice(drum, limb, q, l)
        }
        all.sortByDescending { it.score }
        val first = all.firstOrNull { it.score > .04f } ?: return emptyList()
        return listOf(first) + all.filter { it !== first && it.score > .4f && it.drum != first.drum }.take(2)
    }

    /** The lowest point of a limb next to the moment [t], if it really was a blow: x, y, height of the fall in usual blows. */
    private fun bottom(limb: Limb, t: Long): FloatArray? {
        val k = limb.ordinal
        val b = body.filter { it.seen[k] > .35f && it.t in t - 320_000_000L..t + 110_000_000L }
        val at = b.filter { abs(it.t - t) < 48_000_000L }.maxByOrNull { it.xy[2 * k + 1] } ?: return null
        val y = at.xy[2 * k + 1]
        val drop = y - (b.filter { it.t < at.t }.minOfOrNull { it.xy[2 * k + 1] } ?: return null)
        val further = (b.filter { it.t > at.t }.maxOfOrNull { it.xy[2 * k + 1] } ?: y) - y
        val travel = travel(limb)
        return if (further > drop * .25f + travel * .3f) null else floatArrayOf(at.xy[2 * k], y, drop / travel)
    }

    private fun learn(t: Long, answer: (Limb) -> Drum?) {
        val g = guesses.firstOrNull { it.t == t } ?: return
        guesses.remove(g)
        for (limb in Limb.entries) {
            val f = g.feat[limb.ordinal] ?: continue; val m = memory[limb.ordinal]
            m.addLast(Memory(f, answer(limb))); if (m.size > 90) m.removeFirst()
        }
    }

    /** The exact answer, when the pictures up to 100 ms after the blow are here. The tracker learns from it. */
    @Synchronized fun settle(t: Long): List<Choice> {
        val out = ArrayList<Choice>()
        for (limb in Limb.entries) {
            val p = bottom(limb, t) ?: continue; val l = look(limb, t) ?: continue
            val (drum, d) = drumAt(limb, p[0], p[1]) ?: continue
            out += Choice(drum, limb, (p[2] - .6f).coerceIn(0f, 1.5f) * (.3f + .7f * exp(-d / 8f)), l)
        }
        out.sortByDescending { it.score }
        val sure = out.filterIndexed { i, c -> c.score > if (i == 0) .12f else .38f }.distinctBy { it.drum }.take(3)
        if (sure.isNotEmpty()) learn(t) { limb -> sure.firstOrNull { it.limb == limb }?.drum }
        return sure
    }

    /** The player was asked to hit [drum] and did it at [t]: returns where that was. Call [decide] first, at the blow. */
    @Synchronized fun teach(t: Long, drum: Drum): Pair<Float, Float>? {
        val (limb, p) = Limb.entries.filter { it.foot == (drum.foot && feet) }.mapNotNull { l -> bottom(l, t)?.let { l to it } }.maxByOrNull { it.second[2] } ?: return null
        if (p[2] < .5f) return null
        learn(t) { if (it == limb) drum else null }
        return p[0] to p[1]
    }

    /** Blows seen by the camera alone: for playing in the air and for quiet feet. Call after [add]. */
    @Synchronized fun strikes(now: Long, feetOnly: Boolean): List<Choice> {
        val last = body.lastOrNull() ?: return emptyList()
        val out = ArrayList<Choice>()
        for (limb in Limb.entries) {
            val k = limb.ordinal
            val l = look(limb, last.t) ?: continue
            topY[k] = min(topY[k], l.y)
            val speed = if (limb.foot) .22f else .9f; val travel = if (limb.foot) .014f else .05f
            if (!armed[k]) { if (l.vy < speed * .1f) { armed[k] = true; topY[k] = l.y }; continue }
            if (l.vy < 0) { topY[k] = l.y; continue }
            val ahead = min((now - last.t) / 1e9f + .02f, .1f)
            val y = l.y + l.vy * ahead
            if (l.vy < speed || y - topY[k] < travel) continue
            val (drum, _) = drumAt(limb, l.x, y) ?: continue
            val z = zones.getValue(drum)
            if (abs(l.x - z.x) > z.rx * 1.5f || y < z.y - z.ry * .6f || l.y > z.y + z.ry * 2.5f) continue
            armed[k] = false
            if (limb.foot || !feetOnly) out += Choice(drum, limb, (l.vy / (speed * 4)).coerceIn(.3f, 1f), l)
        }
        return out
    }
}
