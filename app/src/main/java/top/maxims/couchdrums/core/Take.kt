package top.maxims.couchdrums.core

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.math.roundToInt

/** A recorded performance. Times are in milliseconds from its start. */
class Take(val name: String, val length: Long, val notes: List<Note>) {
    class Note(val ms: Long, val drum: Drum, val velocity: Float)

    fun write() = buildString {
        append("couchdrums 1\n$name\n$length\n")
        for (n in notes) append("${n.ms} ${n.drum.key} ${(n.velocity * 127).roundToInt()}\n")
    }

    /** A standard MIDI file on the drum channel: 480 ticks a quarter at 120 BPM, so 960 ticks are a second. */
    fun midi(): ByteArray {
        val tr = ByteArrayOutputStream()
        fun v(n: Long) { var shift = 28; var started = false
            while (shift >= 0) { val b = ((n shr shift) and 0x7F).toInt(); if (b != 0 || started || shift == 0) { started = true; tr.write(if (shift == 0) b else b or 0x80) }; shift -= 7 } }
        tr.write(byteArrayOf(0, 0xFF.toByte(), 0x51, 3, 0x07, 0xA1.toByte(), 0x20))
        val ev = notes.flatMap { n -> val v = (n.velocity * 127).roundToInt().coerceIn(1, 127)
            listOf(Triple(n.ms * 960 / 1000, n.drum.midi, v), Triple(n.ms * 960 / 1000 + 60, n.drum.midi, 0)) }.sortedWith(compareBy({ it.first }, { it.third }))
        var t = 0L
        for ((at, note, vel) in ev) { v(at - t); t = at; tr.write(0x99); tr.write(note); tr.write(vel) }
        tr.write(byteArrayOf(0, 0xFF.toByte(), 0x2F, 0))
        val o = ByteArrayOutputStream()
        fun i(n: Int, bytes: Int) { for (s in bytes - 1 downTo 0) o.write(n shr (8 * s)) }
        o.write("MThd".toByteArray()); i(6, 4); i(0, 2); i(1, 2); i(480, 2)
        o.write("MTrk".toByteArray()); i(tr.size(), 4); tr.writeTo(o)
        return o.toByteArray()
    }

    fun wav(kit: Map<Drum, List<Sample>>, to: OutputStream, rate: Int = 48000) {
        val m = Mixer(kit); val block = 48; val buf = FloatArray(block * 2); val bytes = ByteArray(block * 4)
        val blocks = ((length + 2500) * rate / 1000 / block).toInt(); val data = blocks * bytes.size
        fun le(n: Int, k: Int) { for (s in 0 until k) to.write(n shr (8 * s)) }
        to.write("RIFF".toByteArray()); le(36 + data, 4); to.write("WAVEfmt ".toByteArray()); le(16, 4); le(1, 2); le(2, 2)
        le(rate, 4); le(rate * 4, 4); le(4, 2); le(16, 2); to.write("data".toByteArray()); le(data, 4)
        val sorted = notes.sortedBy { it.ms }; var next = 0
        for (b in 0 until blocks) {
            while (next < sorted.size && sorted[next].ms <= b.toLong() * block * 1000 / rate) sorted[next++].let { m.hit(it.drum, it.velocity) }
            m.render(buf, block)
            for (i in buf.indices) { val s = (buf[i] * 32767).toInt().coerceIn(-32768, 32767); bytes[2 * i] = s.toByte(); bytes[2 * i + 1] = (s shr 8).toByte() }
            to.write(bytes)
        }
    }

    companion object {
        fun read(s: String): Take? = runCatching {
            val l = s.lines(); require(l[0] == "couchdrums 1")
            Take(l[1], l[2].toLong(), l.drop(3).filter { it.isNotBlank() }.map { val (t, d, v) = it.split(" "); Note(t.toLong(), Drum.entries.first { x -> x.key == d }, v.toInt() / 127f) })
        }.getOrNull()
    }
}
