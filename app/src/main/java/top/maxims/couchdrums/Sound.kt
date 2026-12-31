package top.maxims.couchdrums

import android.annotation.SuppressLint
import android.content.Context
import android.media.*
import android.os.Process
import org.json.JSONObject
import top.maxims.couchdrums.core.*
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.max

const val RATE = 48000

/** Reads the kit from the assets: ogg to 48 kHz stereo. Takes about a second, so call it off the main thread. */
fun loadKit(c: Context): Map<Drum, List<Sample>> {
    val index = JSONObject(c.assets.open("kit/kit.json").bufferedReader().readText())
    return Drum.entries.associateWith { d ->
        val a = index.getJSONArray(d.key)
        (0 until a.length()).map { a.getJSONObject(it) }.map { Sample(it.getInt("layer"), decode(c, "kit/" + it.getString("file"))) }
    }
}

private fun decode(c: Context, path: String): ShortArray {
    val ex = MediaExtractor(); c.assets.openFd(path).use { ex.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
    val f = ex.getTrackFormat(0); ex.selectTrack(0)
    val codec = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME)!!)
    try {
        codec.configure(f, null, null, 0); codec.start()
        var out = ShortArray(RATE * 2); var n = 0; val info = MediaCodec.BufferInfo(); var fed = false
        while (true) {
            if (!fed) { val i = codec.dequeueInputBuffer(5000)
                if (i >= 0) { val k = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (k < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { codec.queueInputBuffer(i, 0, k, ex.sampleTime, 0); ex.advance() } } }
            val o = codec.dequeueOutputBuffer(info, 5000)
            if (o >= 0) {
                val b = codec.getOutputBuffer(o)!!.apply { position(info.offset); limit(info.offset + info.size) }.order(ByteOrder.nativeOrder()).asShortBuffer()
                val k = b.remaining(); if (n + k > out.size) out = out.copyOf(max(out.size * 2, n + k))
                b.get(out, n, k); n += k; codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return out.copyOf(n)
            }
        }
    } finally { runCatching { codec.stop() }; codec.release(); ex.release() }
}

/** Plays the mixer with the smallest delay the phone allows. */
class Speaker(c: Context, private val mixer: Mixer) {
    private val burst = c.getSystemService(AudioManager::class.java).getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull()?.coerceIn(48, 1024) ?: 192
    @Volatile private var on = true
    private val worker = thread(name = "speaker") {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val f = AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
        val t = AudioTrack.Builder().setAudioFormat(f).setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).setTransferMode(AudioTrack.MODE_STREAM)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setBufferSizeInBytes(max(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT), burst * 8 * 4)).build()
        t.setBufferSizeInFrames(burst * 2); t.play()
        val n = minOf(burst, 96); val buf = FloatArray(n * 2); var missed = 0
        try {
            while (on) {
                mixer.render(buf, n)
                if (t.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING) < 0) break
                val u = t.underrunCount; if (u > missed) { missed = u; t.setBufferSizeInFrames(t.bufferSizeInFrames + burst) }
            }
        } finally { runCatching { t.stop() }; t.release() }
    }
    fun close() { on = false; worker.join(500) }
}

/** Listens and calls [onBlock] every 2 ms with the time of the last sample on the System.nanoTime() clock. */
class Microphone(c: Context, private val onBlock: (FloatArray, Int, Long) -> Unit) {
    @Volatile private var on = true
    @Volatile var failed = false; private set
    private val am = c.getSystemService(AudioManager::class.java)
    @SuppressLint("MissingPermission") private val worker = thread(name = "microphone") {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        // raw sound if the phone has it: noise suppression eats blows on a pillow
        val raw = am.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        val rec = runCatching {
            AudioRecord.Builder().setAudioSource(if (raw) MediaRecorder.AudioSource.UNPROCESSED else MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                .setBufferSizeInBytes(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT) * 2).build()
        }.getOrNull()
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) { failed = true; rec?.release(); return@thread }
        am.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }?.let { rec.preferredDevice = it }
        val s = ShortArray(96); val f = FloatArray(96); val ts = AudioTimestamp(); var n = 0L; var base = 0L; var i = 0
        try {
            rec.startRecording()
            while (on) {
                val k = rec.read(s, 0, s.size); if (k <= 0) { failed = true; break }
                n += k
                if (i++ % 100 == 0 || base == 0L) base = if (rec.getTimestamp(ts, AudioTimestamp.TIMEBASE_MONOTONIC) == AudioRecord.SUCCESS && ts.nanoTime > 0)
                    ts.nanoTime - ts.framePosition * 1_000_000_000L / RATE else System.nanoTime() - n * 1_000_000_000L / RATE - 5_000_000L
                for (j in 0 until k) f[j] = s[j] / 32768f
                onBlock(f, k, base + n * 1_000_000_000L / RATE)
            }
        } finally { runCatching { rec.stop() }; rec.release() }
    }
    fun close() { on = false; worker.join(500) }
}

/** Headphones of any kind; [wireless] ones are late by a fifth of a second. */
fun headphones(c: Context): Pair<Boolean, Boolean> {
    val d = c.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }
    val bt = d.any { it == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it == 26 /* BLE headset */ }
    return (bt || d.any { it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it == AudioDeviceInfo.TYPE_WIRED_HEADSET || it == AudioDeviceInfo.TYPE_USB_HEADSET || it == AudioDeviceInfo.TYPE_USB_DEVICE }) to bt
}
