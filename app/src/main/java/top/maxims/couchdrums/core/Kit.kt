package top.maxims.couchdrums.core

/** The nine drums. Default places are for a camera that looks at the sofa from behind the player's shoulder. */
enum class Drum(val key: String, val midi: Int, val color: Long, val foot: Boolean, val x: Float, val y: Float) {
    KickL("kickL", 35, 0xFF8C9BFF, true, .30f, .77f),
    KickR("kickR", 36, 0xFF35D6F5, true, .58f, .78f),
    Snare("snare", 38, 0xFFC6FF3D, false, .42f, .60f),
    Tom("tom", 48, 0xFF2EE6B0, false, .47f, .38f),
    Floor("floor", 43, 0xFFA78BFF, false, .66f, .52f),
    Hat("hat", 42, 0xFFFFB02E, false, .24f, .46f),
    Ride("ride", 51, 0xFFFF6FAE, false, .84f, .50f),
    Crash1("crash1", 49, 0xFFFF7A45, false, .30f, .20f),
    Crash2("crash2", 57, 0xFFFFD84A, false, .72f, .22f);
}

enum class Limb(val foot: Boolean) { HandL(false), HandR(false), FootL(true), FootR(true) }

/** Where a drum is on the picture (0..1). */
data class Zone(val x: Float, val y: Float, val rx: Float = .085f, val ry: Float = .07f, val taught: Boolean = false, val on: Boolean = true)

/** Enough to play a song; the rest are added when wanted. */
val STARTER = setOf(Drum.Hat, Drum.Snare, Drum.Floor, Drum.Crash1, Drum.KickR)

fun defaultZones(mirror: Boolean = false, all: Boolean = false): Map<Drum, Zone> =
    Drum.entries.associateWith { Zone(if (mirror) 1 - it.x else it.x, it.y, if (it.foot) .075f else .085f, if (it.foot) .06f else .07f, on = all || it in STARTER) }

/** [t] is in nanoseconds of System.nanoTime(). */
data class Hit(val t: Long, val drum: Drum, val velocity: Float, val limb: Limb? = null)
