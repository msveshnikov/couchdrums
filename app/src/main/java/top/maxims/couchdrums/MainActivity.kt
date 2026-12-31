package top.maxims.couchdrums

import android.Manifest.permission.CAMERA
import android.Manifest.permission.RECORD_AUDIO
import android.content.*
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.camera.view.PreviewView
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.lifecycle.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*
import org.json.JSONObject
import top.maxims.couchdrums.core.*
import top.maxims.couchdrums.ui.*
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalTextApi::class)
private fun family(id: Int, vararg w: Int) = FontFamily(w.map { Font(id, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })

class MainActivity : ComponentActivity(), Actions {
    private val stage = Stage()
    private lateinit var engine: Engine
    private lateinit var takes: Takes
    private lateinit var store: SharedPreferences
    private var spot = ""            // the camera and the way the phone is held: each has its own places of drums
    private val ask = registerForActivityResult(RequestMultiplePermissions()) { if (allowed()) begin() else if (!shouldShowRequestPermissionRationale(CAMERA) || !shouldShowRequestPermissionRationale(RECORD_AUDIO))
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }

    private fun allowed() = listOf(CAMERA, RECORD_AUDIO).all { checkSelfPermission(it) == PERMISSION_GRANTED }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        S.ru = resources.configuration.locales[0].language in setOf("ru", "be", "uk", "kk")
        Fonts.head = family(R.font.unbounded, 700, 800); Fonts.body = family(R.font.jetbrains, 400, 600, 700)
        store = getSharedPreferences("prefs", MODE_PRIVATE); takes = Takes(this)
        stage.prefs = Prefs(store.getBoolean("air", false), store.getBoolean("sticks", true), store.getBoolean("front", false), store.getFloat("sens", .55f), store.getFloat("volume", .9f), store.getInt("wait", 10), store.getBoolean("feet", false)); S.feet = stage.prefs.feet
        engine = Engine(this, stage) { h -> stage.hint = h; if (h != null) lifecycleScope.launch { delay(5000); if (stage.hint == h) stage.hint = null } }
        engine.onTaught = { d, z -> stage.zones = stage.zones + (d to z); saveZones(); engine.zones(stage.zones, false)
            val next = Drum.entries.firstOrNull { stage.zones.getValue(it).let { z -> z.on && !z.taught } }; engine.teach(next) }
        stage.page = if (allowed()) Page.Play else Page.Welcome
        setContent { Root() }
        if (allowed()) begin()
    }

    private fun begin() {
        if (stage.page == Page.Welcome) stage.page = Page.Teach      // first the places of the drums
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.Default) { runCatching { engine.load() }.isSuccess }
            stage.ready = ok
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) engine.start()
        }
    }

    @Composable private fun Root() {
        val turn = LocalConfiguration.current.orientation; val front = stage.prefs.front; val playing = stage.page != Page.Welcome
        val view = remember { PreviewView(this).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER } }
        LaunchedEffect(turn, front) { spot = "places-$turn-$front"; stage.zones = readZones(); engine.zones(stage.zones, true) }
        var side by remember { mutableIntStateOf(windowManager.defaultDisplay.rotation) }      // also notices a turn upside down
        val moving = stage.page == Page.Play || stage.page == Page.Teach
        LaunchedEffect(moving) { var seen = 0L; while (moving) withFrameNanos { stage.tick = System.nanoTime(); side = windowManager.defaultDisplay.rotation
            val n = stage.body?.takeIf { stage.tick - it.t < 600_000_000L }?.let { b -> (0..1).count { b.seen[it] > .35f } } ?: 0
            if (n >= stage.handsSeen || stage.tick - seen > 900_000_000L) { stage.handsSeen = n; seen = stage.tick }
            stage.problem = engine.vision.problem; stage.fps = engine.vision.fps } }
        LifecycleResumeEffect(side, front, playing) {
            if (playing) { engine.vision.start(this@MainActivity, view, front, side); engine.start() }
            onPauseOrDispose { engine.vision.stop() }
        }
        BackHandler(stage.page != Page.Play && stage.page != Page.Welcome) { open(Page.Play) }
        App(stage, this) { m -> AndroidView({ (view.parent as? android.view.ViewGroup)?.removeView(view); view }, m) }
    }

    override fun onPause() { super.onPause(); if (stage.recordingSince != 0L) record(); engine.playTake(null) {}; stage.playingTake = null; engine.stop() }
    override fun onDestroy() { super.onDestroy(); engine.vision.close() }

    /* ---------- places of the drums ---------- */

    private fun readZones(): Map<Drum, Zone> {
        val base = defaultZones(stage.prefs.front); val s = store.getString(spot, null) ?: return base
        return runCatching { val o = JSONObject(s); base.mapValues { (d, z) -> o.optJSONArray(d.key)?.let { Zone(it.getDouble(0).toFloat(), it.getDouble(1).toFloat(), it.getDouble(2).toFloat(), it.getDouble(3).toFloat(), it.getBoolean(4), it.getBoolean(5)) } ?: z } }.getOrDefault(base)
    }
    private fun saveZones() { val o = JSONObject(); for ((d, z) in stage.zones) o.put(d.key, org.json.JSONArray(listOf(z.x.toDouble(), z.y.toDouble(), z.rx.toDouble(), z.ry.toDouble(), z.taught, z.on))); store.edit().putString(spot, o.toString()).apply() }

    /* ---------- what the screens ask for ---------- */

    override fun allow() = ask.launch(arrayOf(CAMERA, RECORD_AUDIO))
    /** Opens in the browser: the app itself has no internet. */
    override fun policy() { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maxims.top/couchdrums/privacy.html"))) } }
    override fun tap(d: Drum) = engine.tap(d)
    override fun move(d: Drum, x: Float, y: Float) { stage.zones = stage.zones + (d to stage.zones.getValue(d).copy(x = x, y = y)); saveZones(); engine.zones(stage.zones, true) }
    override fun resetZones() { stage.zones = defaultZones(stage.prefs.front); saveZones(); engine.zones(stage.zones, true); engine.teach(null) }
    override fun teach(d: Drum?) {
        if (d != null && !stage.zones.getValue(d).on) { stage.zones = stage.zones + (d to stage.zones.getValue(d).copy(on = true)); saveZones(); engine.zones(stage.zones, false) }
        engine.teach(d)
    }
    override fun remove(d: Drum) { stage.zones = stage.zones + (d to stage.zones.getValue(d).copy(on = false, taught = false)); saveZones(); engine.zones(stage.zones, false); engine.teach(null) }
    override fun open(p: Page) {
        if (p != Page.Teach) engine.teach(null)
        if (stage.page == Page.Takes) { engine.playTake(null) {}; stage.playingTake = null }
        if (p == Page.Takes) list(); stage.page = p
    }
    override fun set(p: Prefs) {
        stage.prefs = p; S.feet = p.feet; engine.apply(p)
        store.edit().putBoolean("air", p.air).putBoolean("sticks", p.sticks).putBoolean("front", p.front).putFloat("sens", p.sensitivity).putFloat("volume", p.volume).putInt("wait", p.wait).putBoolean("feet", p.feet).apply()
    }
    override fun record() {
        if (stage.recordingSince == 0L) { stage.hits = 0; engine.record(true); stage.recordingSince = System.nanoTime(); return }
        stage.recordingSince = 0; val t = engine.record(false); if (t != null) takes.save(t)
        Toast.makeText(this, if (t != null) S.saved else S.nothing, Toast.LENGTH_SHORT).show()
    }
    private fun list() { val f = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT); stage.takes = takes.all().map { TakeInfo(it.name, f.format(Date(it.name.toLong())), it.length, it.notes.size) } }
    override fun playTake(id: String) {
        if (stage.playingTake == id) { engine.playTake(null) {}; stage.playingTake = null; return }
        val t = takes.get(id) ?: return; stage.playingTake = id; engine.playTake(t) { if (stage.playingTake == id) stage.playingTake = null }
    }
    override fun deleteTake(id: String) { if (stage.playingTake == id) playTake(id); takes.delete(id); list() }
    override fun shareTake(id: String, midi: Boolean) {
        val t = takes.get(id) ?: return
        lifecycleScope.launch {
            val f = withContext(Dispatchers.IO) { File(cacheDir, "share").apply { deleteRecursively(); mkdirs() }.let { File(it, "couch-drums-$id.${if (midi) "mid" else "wav"}") }.apply { if (midi) writeBytes(t.midi()) else outputStream().buffered().use { t.wav(engine.kit, it) } } }
            val u = FileProvider.getUriForFile(this@MainActivity, "$packageName.files", f)
            val send = Intent(Intent.ACTION_SEND).setType(if (midi) "audio/midi" else "audio/wav").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri("", u); startActivity(Intent.createChooser(send, null))
        }
    }
}
