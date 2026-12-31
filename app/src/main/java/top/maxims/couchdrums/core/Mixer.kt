package top.maxims.couchdrums.core

import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.*

/** A recorded blow: 48 kHz stereo, interleaved. */
class Sample(val layer: Int, val pcm: ShortArray)

class Mixer(private val kit: Map<Drum, List<Sample>>) {
    private class Voice(val s: ShortArray, val gain: Float, val drum: Drum, var pos: Int = 0, var fade: Float = 1f, var dying: Boolean = false)

    @Volatile var volume = 1f
    /** Loudness of the last block. */
    @Volatile var level = 0f; private set
    private val queue = ConcurrentLinkedQueue<Pair<Drum, Float>>()
    private val voices = ArrayList<Voice>()
    private val last = HashMap<Drum, Int>()

    fun hit(drum: Drum, velocity: Float) { queue.add(drum to velocity.coerceIn(0f, 1f)) }

    private fun start(drum: Drum, v: Float) {
        val all = kit[drum].orEmpty(); if (all.isEmpty()) return
        val layers = all.maxOf { it.layer } + 1
        val same = all.filter { it.layer == min((v * layers).toInt(), layers - 1) }
        val n = ((last[drum] ?: -1) + 1); last[drum] = n
        for (o in voices) if (o.drum == drum) o.dying = true
        if (voices.size > 24) voices.removeAt(0)
        voices += Voice(same[n % same.size].pcm, .18f + .82f * v.pow(1.5f), drum)
    }

    /** Fills [out] with [frames] stereo frames. */
    fun render(out: FloatArray, frames: Int) {
        out.fill(0f, 0, frames * 2)
        while (true) { val (d, v) = queue.poll() ?: break; start(d, v) }
        val it = voices.iterator()
        while (it.hasNext()) {
            val v = it.next(); val g = v.gain / 32768f
            // a cymbal keeps ringing under the next blow, a drum is damped sooner
            val fall = if (!v.dying) 1f else if (v.drum in RINGING) .99997f else .9992f
            for (i in 0 until min(frames, v.s.size / 2 - v.pos)) {
                val p = (v.pos + i) * 2
                out[2 * i] += v.s[p] * g * v.fade; out[2 * i + 1] += v.s[p + 1] * g * v.fade
                v.fade *= fall
            }
            v.pos += frames
            if (v.pos * 2 >= v.s.size || v.fade < .001f) it.remove()
        }
        var top = 0f
        for (i in 0 until frames * 2) {
            val x = out[i] * volume * .8f; val a = abs(x)
            val y = if (a < .6f) x else sign(x) * (.6f + .4f * tanh((a - .6f) / .4f))
            out[i] = y; top = max(top, abs(y))
        }
        level = top
    }

    val silent get() = voices.isEmpty() && queue.isEmpty()

    private companion object { val RINGING = setOf(Drum.Ride, Drum.Crash1, Drum.Crash2) }
}
