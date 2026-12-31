package top.maxims.couchdrums.ui

import androidx.compose.runtime.*
import top.maxims.couchdrums.core.*

enum class Page { Welcome, Play, Teach, Takes, Settings }

/** Settings that are kept between starts. */
data class Prefs(val air: Boolean = false, val sticks: Boolean = true, val front: Boolean = false, val sensitivity: Float = .55f,
                 val volume: Float = .9f, val wait: Int = 10, val showBody: Boolean = true)

class TakeInfo(val id: String, val title: String, val length: Long, val hits: Int)

/** Everything the screens show. Fast things are plain arrays, read while drawing after [tick] changes. */
class Stage {
    var page by mutableStateOf(Page.Play)
    var prefs by mutableStateOf(Prefs())
    var zones by mutableStateOf(defaultZones())
    var ready by mutableStateOf(false)
    var recordingSince by mutableLongStateOf(0L)
    var hits by mutableIntStateOf(0)
    var hint by mutableStateOf<String?>(null)
    var takes by mutableStateOf<List<TakeInfo>>(emptyList())
    var playingTake by mutableStateOf<String?>(null)
    var teaching by mutableStateOf<Drum?>(null)
    var teachCount by mutableIntStateOf(0)
    var bodySeen by mutableStateOf(false)
    var fps by mutableFloatStateOf(0f)

    /** Changes with every picture on the screen. */
    var tick by mutableLongStateOf(0L)
    val flashAt = LongArray(9); val flashV = FloatArray(9)
    @Volatile var body: Body? = null
    /** The microphone, one value every 10 ms. */
    val wave = FloatArray(300); @Volatile var waveAt = 0
    val history = java.util.concurrent.ConcurrentLinkedDeque<Hit>()

    fun flash(h: Hit) { flashAt[h.drum.ordinal] = h.t; flashV[h.drum.ordinal] = h.velocity; history.addLast(h); while (history.size > 200) history.pollFirst() }
}

/** What the screens can ask for. */
interface Actions {
    fun tap(d: Drum) {}
    fun move(d: Drum, x: Float, y: Float) {}
    fun record() {}
    fun open(p: Page) {}
    fun set(p: Prefs) {}
    fun teach(d: Drum?) {}
    fun resetZones() {}
    fun allow() {}
    fun playTake(id: String) {}
    fun shareTake(id: String, midi: Boolean) {}
    fun deleteTake(id: String) {}
}
