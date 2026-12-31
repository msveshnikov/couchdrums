package top.maxims.couchdrums

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import top.maxims.couchdrums.core.*
import top.maxims.couchdrums.ui.*
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.*

/** Joins the microphone, the camera and the kit: hears a blow, asks the tracker whose it is, plays the drum. */
class Engine(private val c: Context, val stage: Stage, private val say: (String?) -> Unit) {
    var kit: Map<Drum, List<Sample>> = emptyMap(); private set
    private val tracker = Tracker(); private val motion = Motion()
    private val main = Handler(Looper.getMainLooper())
    private var mixer: Mixer? = null; private var speaker: Speaker? = null; private var mic: Microphone? = null
    val vision = Vision(c, ::onBody, { tracker.clear(); tracker.forget() }) { t, g, w, h ->
        motion.add(t, System.nanoTime(), g, w, h); tracker.aspect = w.toFloat() / h; stage.motion = motion.last; stage.motionW = motion.gw }

    /** A blow that was heard: played at [due], checked at [settle]. */
    private class Blow(val t: Long, val v: Float, val due: Long, val settle: Long, var played: Boolean = false, val hits: ArrayList<Hit> = ArrayList())
    private val blows = ArrayList<Blow>()
    private val lastHit = LongArray(9)
    private val lock = Any()
    private var record: ArrayList<Hit>? = null
    private var recordFrom = 0L
    @Volatile private var teachDrum: Drum? = null
    private val teachAt = ArrayList<Pair<Float, Float>>()

    // the app's own sound in the microphone, when it plays through the loudspeaker
    @Volatile private var echoGain = 0f
    private var echo = 0f
    private var probe = 0; private var probeMic = 0f; private var probeOut = 0f

    private var now = 0L
    private val detector = OnsetDetector(RATE) { _, v -> heard(v) }

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(a: Array<out AudioDeviceInfo>) = checkSound()
        override fun onAudioDevicesRemoved(a: Array<out AudioDeviceInfo>) = checkSound()
    }

    fun load() { if (kit.isEmpty()) kit = loadKit(c) }

    fun zones(z: Map<Drum, Zone>, forget: Boolean) { tracker.zones = z; if (forget) { tracker.clear(); tracker.forget(); motion.forget() } }

    fun apply(p: Prefs) { detector.sensitivity = p.sensitivity; mixer?.volume = p.volume; vision.sticks = p.sticks; vision.feet = p.feet; tracker.feet = p.feet }

    fun start() {
        if (speaker != null || kit.isEmpty()) return
        val m = Mixer(kit); mixer = m; apply(stage.prefs)
        speaker = Speaker(c, m); mic = Microphone(c, ::onSound)
        c.getSystemService(AudioManager::class.java).registerAudioDeviceCallback(devices, main)
    }

    fun stop() {
        c.getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(devices)
        main.removeCallbacksAndMessages(null)
        mic?.close(); speaker?.close(); mic = null; speaker = null; mixer = null
        synchronized(lock) { blows.clear() }; tracker.clear()
    }

    /** Without headphones: plays one drum and measures how loud it comes back. */
    private fun checkSound() {
        main.removeCallbacksAndMessages(PROBE)
        val (any, wireless) = headphones(c)
        if (any) { echoGain = 0f; probe = 0; say(if (wireless) S.wireless else null); return }
        say(S.noHeadphones)
        main.postAtTime({ probeMic = 0f; probeOut = 0f; probe = 200; mixer?.hit(Drum.Snare, .7f) }, PROBE, android.os.SystemClock.uptimeMillis() + 700)
    }

    private var waveN = 0; private var waveTop = 0f

    private fun onSound(b: FloatArray, n: Int, end: Long) {
        now = end
        val out = mixer?.level ?: 0f
        echo = max(out, echo * .985f)                                   // the sound reaches the microphone 20..50 ms later
        if (probe > 0) {
            probeOut = max(probeOut, out); for (i in 0 until n) probeMic = max(probeMic, abs(b[i]))
            if (--probe == 0 && probeOut > .05f) echoGain = (probeMic / probeOut).coerceIn(0f, 1.5f)
        }
        detector.echo = echo * echoGain; detector.moving = if (teachDrum != null) -1 else motion.moving(System.nanoTime())
        detector.process(b, n)
        stage.mic = detector.ratio; waveTop = max(waveTop, detector.level); if (++waveN == 5) { stage.wave[stage.waveAt % stage.wave.size] = waveTop; stage.waveAt++; waveN = 0; waveTop = 0f }
        synchronized(lock) {
            val clock = System.nanoTime(); val i = blows.iterator()
            while (i.hasNext()) { val w = i.next()
                if (!w.played && clock >= w.due) { w.played = true; choose(w) }
                if (clock >= w.settle) { i.remove(); settle(w) } }
        }
    }

    private fun heard(v: Float) {
        if (probe > 0) return
        if (stage.prefs.air && teachDrum == null) return
        val t = now - 6_000_000L
        synchronized(lock) { blows += Blow(t, v, System.nanoTime() + stage.prefs.wait * 1_000_000L, t + 200_000_000L) }
    }

    private fun choose(w: Blow) {
        val teach = teachDrum
        val who = tracker.decide(w.t); val m = motion.decide(w.t, tracker.zones)
        if (teach != null) { hit(Hit(w.t, teach, w.v), w); return }
        // the hands say it, and the plain movement when they are unsure or not seen
        if (who.isNotEmpty() && (who[0].score > .2f || m == null || m.second < .6f)) { for ((i, x) in who.withIndex()) if (w.t - lastHit[x.drum.ordinal] > 60_000_000L) hit(Hit(w.t, x.drum, if (i == 0) w.v else max(.45f, w.v * .85f), x.limb), w) }
        else if (m != null && w.t - lastHit[m.first.ordinal] > 60_000_000L) hit(Hit(w.t, m.first, w.v), w)
    }

    private fun settle(w: Blow) {
        val teach = teachDrum
        if (teach != null) { val at = tracker.teach(w.t, teach) ?: motion.place(w.t); motion.learn(w.t, teach); if (at != null) main.post { taught(teach, at) }; return }
        val sure = tracker.settle(w.t); if (sure.isEmpty()) return
        if (sure.size == 1) motion.learn(w.t, sure[0].drum)
        val r = record ?: return
        // the take keeps what was really hit, even if the quick answer was wrong
        r.removeAll(w.hits.toSet()); for (x in sure) if (r.none { it.drum == x.drum && abs(it.t - w.t) < 90_000_000L }) r += Hit(w.t, x.drum, w.v, x.limb)
    }

    private fun onBody(b: Body) {
        tracker.add(b); stage.body = b
        if (teachDrum != null) return
        val air = stage.prefs.air; val t = System.nanoTime(); if (!air && !stage.prefs.feet) return
        for (s in tracker.strikes(t, feetOnly = !air)) synchronized(lock) {
            if (t - lastHit[s.drum.ordinal] > (if (air) 70_000_000L else 220_000_000L)) hit(Hit(t, s.drum, s.score, s.limb), null)
        }
    }

    private fun hit(h: Hit, w: Blow?) {
        mixer?.hit(h.drum, h.velocity)
        lastHit[h.drum.ordinal] = h.t; w?.hits?.add(h); record?.add(h); stage.flash(h)
        main.post { stage.hits++ }
    }

    fun tap(d: Drum) = synchronized(lock) { hit(Hit(System.nanoTime(), d, .8f), null) }

    fun teach(d: Drum?) { if (d != null) motion.forget(d); teachAt.clear(); teachDrum = d; stage.teaching = d; stage.teachCount = 0 }

    private fun taught(d: Drum, at: Pair<Float, Float>) {
        if (teachDrum != d) return
        teachAt += at; stage.teachCount = teachAt.size
        if (teachAt.size < BLOWS) return
        fun mid(l: List<Float>) = l.sorted().let { (it[1] + it[2]) / 2 }
        val x = mid(teachAt.map { it.first }); val y = mid(teachAt.map { it.second })
        val rx = (teachAt.maxOf { abs(it.first - x) } * 1.4f).coerceIn(.06f, .11f); val ry = (teachAt.maxOf { abs(it.second - y) } * 1.4f).coerceIn(.05f, .09f)
        onTaught(d, Zone(x.coerceIn(.03f, .97f), y.coerceIn(.03f, .97f), rx, ry, true))
    }
    var onTaught: (Drum, Zone) -> Unit = { _, _ -> }

    fun record(on: Boolean): Take? = synchronized(lock) {
        if (on) { record = ArrayList(); recordFrom = System.nanoTime(); return null }
        val r = record ?: return null; record = null
        val hits = r.sortedBy { it.t }.filter { it.t >= recordFrom - 50_000_000L }; if (hits.isEmpty()) return null
        Take(System.currentTimeMillis().toString(), (System.nanoTime() - recordFrom) / 1_000_000, hits.map { Take.Note(max(0, (it.t - recordFrom) / 1_000_000), it.drum, it.velocity) })
    }

    private var player: Thread? = null
    fun playTake(t: Take?, done: () -> Unit) {
        player?.interrupt(); player = null; if (t == null) return
        player = Thread {
            try {
                val from = System.nanoTime() + 100_000_000L
                for (n in t.notes) { val wait = (from + n.ms * 1_000_000 - System.nanoTime()) / 1_000_000; if (wait > 0) Thread.sleep(wait)
                    mixer?.hit(n.drum, n.velocity); stage.flash(Hit(System.nanoTime(), n.drum, n.velocity)) }
                Thread.sleep(600); main.post(done)
            } catch (_: InterruptedException) {}
        }.apply { start() }
    }

    companion object { const val BLOWS = 4; private val PROBE = Any() }
}

/** Takes on the phone, one small text file each. */
class Takes(c: Context) {
    private val dir = File(c.filesDir, "takes").apply { mkdirs() }
    fun all(): List<Take> = dir.listFiles().orEmpty().sortedByDescending { it.name }.mapNotNull { Take.read(it.readText()) }
    fun save(t: Take) = File(dir, "${t.name}.txt").writeText(t.write())
    fun get(id: String) = File(dir, "$id.txt").takeIf { it.exists() }?.let { Take.read(it.readText()) }
    fun delete(id: String) { File(dir, "$id.txt").delete() }
}
