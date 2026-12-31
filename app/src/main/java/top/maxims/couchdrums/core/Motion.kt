package top.maxims.couchdrums.core

import kotlin.math.abs

/** Plain movement on a small grey picture. Helps when the camera sees the sofa and the sticks but not the whole person. */
class Motion {
    private class Frame(val t: Long, val by: FloatArray)
    private var prev: ByteArray? = null
    private val frames = ArrayDeque<Frame>()
    private val usual = FloatArray(Drum.entries.size) { 2f }

    @Synchronized fun add(t: Long, grey: ByteArray, w: Int, h: Int, zones: Map<Drum, Zone>) {
        val p = prev
        if (p != null && p.size == grey.size) {
            val e = FloatArray(Drum.entries.size)
            for ((d, z) in zones) {
                var s = 0f; var n = 0
                for (y in ((z.y - z.ry) * h).toInt().coerceIn(0, h - 1)..((z.y + z.ry) * h).toInt().coerceIn(0, h - 1))
                    for (x in ((z.x - z.rx) * w).toInt().coerceIn(0, w - 1)..((z.x + z.rx) * w).toInt().coerceIn(0, w - 1)) {
                        s += abs((grey[y * w + x].toInt() and 255) - (p[y * w + x].toInt() and 255)); n++
                    }
                e[d.ordinal] = s / n
                usual[d.ordinal] += (e[d.ordinal] - usual[d.ordinal]) * .02f
            }
            frames.addLast(Frame(t, e)); while (frames.size > 20) frames.removeFirst()
        }
        prev = grey
    }

    @Synchronized fun decide(t: Long): Drum? {
        val near = frames.filter { it.t > t - 160_000_000L && it.t < t + 40_000_000L }; if (near.isEmpty()) return null
        val best = Drum.entries.maxBy { d -> near.maxOf { it.by[d.ordinal] } / (usual[d.ordinal] + 1.5f) }
        return best.takeIf { near.maxOf { f -> f.by[best.ordinal] } > 4f }
    }
}
