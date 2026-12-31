package top.maxims.couchdrums.core

import kotlin.math.*

/**
 * Plain movement in the picture, whatever is moving: sticks, rulers, palms, feet. Remembers how the picture moves
 * before a blow on each drum ([teach], [learn]) and recognises it later. Used when the hands are not seen well.
 */
class Motion {
    private class Frame(val t: Long, val e: FloatArray)
    private class Memory(val f: FloatArray, val drum: Drum)
    private var prev: FloatArray? = null
    private var noise = FloatArray(0)
    private val frames = ArrayDeque<Frame>()
    private val memory = ArrayDeque<Memory>()
    private val asked = ArrayDeque<Pair<Long, FloatArray>>()
    private var usual = 1f
    /** Movement of the last picture, [gw] x [gh] cells: the screen shows it as sparks. */
    @Volatile var last = FloatArray(0); private set
    @Volatile var gw = 32; private set
    @Volatile var gh = 24; private set
    @Volatile private var movedAt = 0L; @Volatile private var pictureAt = 0L

    /** For the microphone: see [OnsetDetector.moving]. */
    fun moving(now: Long) = if (now - pictureAt > 500_000_000L) -1 else if (now - movedAt < 350_000_000L) 1 else 0

    /** [grey] is w x h, cells are made of 2 x 2 of its points. */
    @Synchronized fun add(t: Long, now: Long, grey: FloatArray, w: Int, h: Int) {
        val p = prev; prev = grey; pictureAt = now
        if (p == null || p.size != grey.size || w / 2 != gw) { gw = w / 2; gh = h / 2; noise = FloatArray(gw * gh) { 2f }; frames.clear(); memory.clear(); asked.clear(); return }
        val e = FloatArray(gw * gh); var sum = 0f
        for (y in 0 until gh) for (x in 0 until gw) {
            var s = 0f
            for (j in 0..1) for (i in 0..1) { val k = (2 * y + j) * w + 2 * x + i; s += abs(grey[k] - p[k]) }
            val c = y * gw + x; s /= 4
            e[c] = max(0f, s - noise[c] * 1.8f - 1.5f); noise[c] += (min(s, noise[c] + 4) - noise[c]) * .02f; sum += e[c]
        }
        frames.addLast(Frame(t, e)); while (frames.size > 30) frames.removeFirst()
        last = e; if (sum > max(12f, usual * .5f)) movedAt = now
        if (sum > 12f) usual += (sum - usual) * .02f
    }

    private fun feature(t: Long): FloatArray? {
        val f = frames.filter { it.t <= t && it.t > t - 260_000_000L }.takeLast(3).reversed(); if (f.size < 2) return null
        val v = FloatArray(gw * gh * 3); var n = 0f
        for ((k, fr) in f.withIndex()) for (y in 0 until gh) for (x in 0 until gw) {
            var s = 0f; for (j in -1..1) for (i in -1..1) if (y + j in 0 until gh && x + i in 0 until gw) s += fr.e[(y + j) * gw + x + i] * (if (i == 0) 2 else 1) * (if (j == 0) 2 else 1)
            val q = sqrt(s) * (1 - .2f * k); v[k * gw * gh + y * gw + x] = q; n += q * q
        }
        n = sqrt(n); if (n < 6f) return null
        for (i in v.indices) v[i] /= n
        return v
    }

    /** The drum that this movement looks like and how sure it is, 0..1. */
    @Synchronized fun decide(t: Long, zones: Map<Drum, Zone>): Pair<Drum, Float>? {
        val f = feature(t) ?: return null
        asked.addLast(t to f); if (asked.size > 12) asked.removeFirst()
        val w = FloatArray(Drum.entries.size); val cnt = IntArray(Drum.entries.size)
        for (m in memory) if (m.f.size == f.size && zones[m.drum]?.on == true) { var d = 0f; for (i in f.indices) d += f[i] * m.f[i]; w[m.drum.ordinal] += exp((d - 1) * 18); cnt[m.drum.ordinal]++ }
        if (cnt.count { it > 0 } >= 2) {
            for (i in w.indices) if (cnt[i] > 0) w[i] /= sqrt(cnt[i].toFloat())
            val best = w.indices.maxBy { w[it] }; return Drum.entries[best] to w[best] / (w.sum() + 1e-6f)
        }
        // nothing learned yet: the drum nearest to the movement
        val (x, y) = place(t) ?: return null
        val z = zones.entries.filter { it.value.on }.minByOrNull { (_, z) -> ((x - z.x) / z.rx).pow(2) + ((y - z.y) / z.ry).pow(2) } ?: return null
        return z.key to .3f
    }

    /** The middle of the strongest movement around the moment [t]. */
    @Synchronized fun place(t: Long): Pair<Float, Float>? {
        val f = frames.filter { it.t > t - 75_000_000L && it.t < t + 45_000_000L }.ifEmpty { frames.toList().takeLast(2) }; if (f.isEmpty()) return null
        var sx = 0f; var sy = 0f; var s = 0f
        for (y in 0 until gh) for (x in 0 until gw) { var e = 0f; for (fr in f) e += fr.e[y * gw + x]; val q = e * e * (1 + 1.5f * y / gh); sx += q * (x + .5f) / gw; sy += q * (y + .5f) / gh; s += q }
        return if (s < 20f) null else sx / s to sy / s
    }

    /** The movement [decide] was asked about at [t] was this drum. */
    @Synchronized fun learn(t: Long, drum: Drum) {
        val a = asked.firstOrNull { it.first == t } ?: return; asked.remove(a)
        memory.addLast(Memory(a.second, drum))
        val same = memory.count { it.drum == drum }; if (same > 14) memory.remove(memory.first { it.drum == drum })
    }
    @Synchronized fun forget() { memory.clear(); asked.clear() }
    @Synchronized fun forget(d: Drum) { memory.removeAll { it.drum == d } }
}
