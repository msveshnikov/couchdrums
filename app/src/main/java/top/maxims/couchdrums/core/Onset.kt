package top.maxims.couchdrums.core

import kotlin.math.*

/** Finds blows in the microphone signal. Works in hops of 2 ms, reports a blow about 6 ms after its start. */
class OnsetDetector(private val rate: Int, private val onHit: (sample: Long, velocity: Float) -> Unit) {
    /** 0 = only strong blows, 1 = the lightest touch. */
    @Volatile var sensitivity = .5f
    /** How loud the app's own sound is expected to be in the microphone right now (loudspeaker only). */
    @Volatile var echo = 0f
    @Volatile var level = 0f; private set
    val noise get() = floor

    private val hop = rate / 500
    private var n = 0L
    private var inHop = 0
    private var peak = 0f
    private var hpX = 0f; private var hpY = 0f
    private val hpA = exp(-2 * PI * 45 / rate).toFloat()
    private var floor = .002f
    private var slow = 0f
    private var mask = 0f
    private var pending = -1; private var pendingPeak = 0f; private var pendingAt = 0L
    private var quiet = 0
    private var top = .12f          // the loudest usual blow, follows the player

    fun process(buf: FloatArray, len: Int) {
        for (i in 0 until len) {
            val x = buf[i]
            hpY = hpA * (hpY + x - hpX); hpX = x
            val a = abs(hpY); if (a > peak) peak = a
            n++
            if (++inHop == hop) { step(peak); inHop = 0; peak = 0f }
        }
    }

    private fun step(p: Float) {
        level = max(p, level * .93f)
        if (pending >= 0) {
            pendingPeak = max(pendingPeak, p)
            if (--pending < 0) {
                top = if (pendingPeak > top) top + (pendingPeak - top) * .5f else max(.03f, top * .995f)
                val lo = 20 * log10(threshold()); val hi = max(20 * log10(top), lo + 14)
                val v = ((20 * log10(pendingPeak) - lo) / (hi - lo)).coerceIn(0f, 1f)
                mask = pendingPeak * .7f; quiet = 20
                onHit(pendingAt, .12f + .88f * v.pow(1.2f))
            }
        } else {
            val limit = max(max(threshold(), slow * 2.6f), max(mask, echo * 1.6f))
            if (quiet <= 0 && p > limit) { pending = 2; pendingPeak = p; pendingAt = n - hop }
        }
        if (quiet > 0) quiet--
        mask *= .955f                                   // about 45 ms
        slow += (p - slow) * .03f                       // about 65 ms
        floor += (p - floor) * if (p < floor) .02f else .0006f
        floor = floor.coerceIn(.0004f, .05f)
    }

    private fun threshold() = max(floor * (8f - 5f * sensitivity), .02f * 10f.pow(-1.4f * sensitivity))
}
