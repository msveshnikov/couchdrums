package top.maxims.couchdrums.core

import kotlin.math.*

/**
 * Finds blows in the microphone signal. Works in hops of 2 ms, reports a blow about 6 ms after its start.
 * A blow is judged against the noise of the room, in all sound and separately below 500 Hz: a pillow gives only a dull quiet thud.
 */
class OnsetDetector(private val rate: Int, private val onHit: (sample: Long, velocity: Float) -> Unit) {
    /** 0 = only strong blows, 1 = the lightest touch. */
    @Volatile var sensitivity = .5f
    /** How loud the app's own sound is expected to be in the microphone right now (loudspeaker only). */
    @Volatile var echo = 0f
    /** What the camera says: 1 = something moves fast, listen closer; 0 = nothing moves, it is only noise; -1 = unknown. */
    @Volatile var moving = -1
    @Volatile var level = 0f; private set
    /** Loudness against the room, 1 = just enough for a blow. */
    @Volatile var ratio = 0f; private set

    private class Band { var floor = .001f; var slow = 0f; var peak = 0f
        fun end() { slow += (peak - slow) * .03f; floor = (floor + (peak - floor) * if (peak < floor) .02f else .0006f).coerceIn(.00008f, .05f); peak = 0f } }
    private val full = Band(); private val low = Band()
    private val hop = rate / 500
    private var n = 0L; private var inHop = 0
    private var hpX = 0f; private var hpY = 0f; private var lp1 = 0f; private var lp2 = 0f
    private val hpA = exp(-2 * PI * 45 / rate).toFloat(); private val lpA = (1 - exp(-2 * PI * 500 / rate)).toFloat()
    private var mask = 0f; private var pending = -1; private var best = 0f; private var pendingAt = 0L; private var quiet = 100
    private var top = 30f           // the strongest usual blow against the noise, follows the player

    fun process(buf: FloatArray, len: Int) {
        for (i in 0 until len) {
            val x = buf[i]
            hpY = hpA * (hpY + x - hpX); hpX = x
            lp1 += (hpY - lp1) * lpA; lp2 += (lp1 - lp2) * lpA
            full.peak = max(full.peak, abs(hpY)); low.peak = max(low.peak, abs(lp2))
            n++
            if (++inHop == hop) { step(); inHop = 0 }
        }
    }

    private fun step() {
        val p = full.peak; val snr = max(p / full.floor, low.peak / low.floor)
        level = max(p, level * .93f)
        val need = (10f - 7f * sensitivity) * when (moving) { 1 -> .75f; 0 -> 2.5f; else -> 1f }
        ratio = max(snr / need, ratio * .9f)
        if (pending >= 0) {
            best = max(best, snr)
            if (--pending < 0) {
                top = if (best > top) top + (best - top) * .5f else max(12f, top * .99f)
                val lo = 20 * log10(need); val hi = max(20 * log10(top), lo + 12)
                mask = best * .7f; quiet = 20
                onHit(pendingAt, .15f + .85f * ((20 * log10(best) - lo) / (hi - lo)).coerceIn(0f, 1f).pow(1.2f))
            }
        } else if (quiet <= 0 && snr > need && snr > mask && p > .0005f && p > echo * 1.6f && (p > full.slow * 2.6f || low.peak > low.slow * 2.6f)) {
            pending = 2; best = snr; pendingAt = n - hop
        }
        if (quiet > 0) quiet--
        mask *= .955f                                   // about 45 ms
        full.end(); low.end()
    }
}
