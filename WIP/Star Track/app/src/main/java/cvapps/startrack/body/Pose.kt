package cvapps.startrack.body

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** What one arm, leg or hand does. A number written as a star is worked out: "as far as it goes", or "until it touches". */
class Limb(val kind: String, val v: FloatArray, val star: Int = -1) { operator fun get(i: Int) = if (i < v.size) v[i] else 0f
    fun with(i: Int, x: Float) = Limb(kind, v.copyOf(max(v.size, i + 1)).also { it[i] = x }, -1) }

/**
 * One pose the way it is written: short words, each some letters and then numbers. Lengths are centimetres on the man, angles are degrees, and x always counts outwards, so one word does both sides. A word that ends in l or r is for the left or right only.
 *
 *  the hips     p leans them forward (90 is face down, -90 on the back), r tips them to the left, s rolls the body around itself to the left, y turns it to the left, X Y Z moves them, T turns the whole figure on the spot
 *  the back     c curls it forward, cu only the upper part, b bends it to the left, t twists it to the left
 *  the head     n nod, turn, tilt, or g how high it looks
 *  shoulders    sh lifts them, pr brings them forward
 *  held up by   up the feet (as it is without a word), lie whatever is lowest, quad hands and feet or knees, sit a seat this high, hang or prop straight arms, free nothing at all. Y then counts from straight legs, or straight arms.
 *  feet         f out, ahead, toes out, heel up, how high the floor is there, knee out: planted
 *  legs         l how far from hanging straight down, which way (0 ahead, 90 out), turned out, knee, toes pointed. L is the same from the room instead of from the hips.
 *  arms         a how far from hanging straight down, which way (0 ahead, 90 out), turned out, elbow, palm up, wrist. A is the same from the room instead of from the chest.
 *  hands        h and where from, then out, up, ahead, elbow (0 down, 90 out, 180 up, below 0 ahead): w the room, c the breastbone, n the belly, p the hips, h the head, s the shoulder, u the shoulder but up and ahead in the room, k the knee, K the other knee, f the foot, F the other foot, e the other elbow, o the other hand
 *  palms        o: how the hand is held (see [Solver.palm]), q how closed it is
 *  fit          leans the trunk until the arms are straight on hands that stay
 *  higher up    H and G are how high the thing is that the hands and the feet or knees are on, for quad
 *  staying      =h and =f keep the hands and feet where they were in the pose before, @h, @f and @s move the body so that the hands, the feet or the shoulders are. Feet that go somewhere else on the floor take a step, or slide there with sl.
 */
class Pose {
    val n = HashMap<String, Float>(); var mode = "up"; var anchor = ' '; var roll = false
    val arm = arrayOf(Limb("a", floatArrayOf(7f, 25f, 0f, 14f, 0f)), Limb("a", floatArrayOf(7f, 25f, 0f, 14f, 0f))); val leg = arrayOf(Limb("f", floatArrayOf(11f, 0f, 7f)), Limb("f", floatArrayOf(11f, 0f, 7f))); val palm = arrayOf(Limb("", FloatArray(0)), Limb("", FloatArray(0))); val curl = floatArrayOf(-1f, -1f)
    fun copy() = Pose().also { p -> p.n.putAll(n); p.n.remove("fit"); p.n.remove("sl"); p.mode = mode; p.roll = roll; for (i in 0..1) { p.arm[i] = arm[i]; p.leg[i] = leg[i]; p.palm[i] = palm[i]; p.curl[i] = curl[i] } }
    operator fun get(k: String, or: Float = 0f) = n[k] ?: or
    fun read(words: String): Pose { for (w in words.split(' ')) if (w.isNotEmpty()) word(w); return this }
    private fun word(w: String) { var i = 0; while (i < w.length && (w[i].isLetter() || w[i] in "=@:")) i++; val name = w.take(i); var star = -1
        val v = w.drop(i).let { if (it.isEmpty()) FloatArray(0) else it.split(',').mapIndexed { k, x -> if (x.startsWith("*")) { star = k; x.drop(1).toFloatOrNull() ?: Float.NaN } else x.toFloatOrNull() ?: throw IllegalArgumentException("$w: $x") }.toFloatArray() }
        /** Both sides, or the one the word ends in. */
        fun sides(base: String, set: (Int, Limb) -> Unit): Boolean { val s = when (name) { base -> 0..1; base + "l" -> 0..0; base + "r" -> 1..1; else -> return false }; for (k in s) set(k, Limb(base, v, star)); return true }
        when (name) {
            "p", "r", "s", "y", "c", "cu", "b", "t", "X", "Y", "Z", "T", "w", "hov", "H", "G", "shl", "shr", "prl", "prr" -> n[name] = v[0]
            "sh", "pr" -> { n[name + "l"] = v[0]; n[name + "r"] = v[0] }
            "n" -> { n.remove("g"); n["n"] = v[0]; n["nt"] = v.getOrElse(1) { 0f }; n["nb"] = v.getOrElse(2) { 0f } }; "g" -> { n["g"] = v[0]; n["nt"] = v.getOrElse(1) { 0f }; n["nb"] = v.getOrElse(2) { 0f } }
            "up", "lie", "quad", "hang", "prop", "free" -> mode = name; "sit" -> { mode = name; n["sit"] = v[0] }; "fitr" -> roll = true; "fit", "sl" -> n[name] = 1f
            "@h", "@f", "@s", "@p" -> anchor = name[1]
            else -> if (!(sides("f") { k, l -> leg[k] = l } || sides("l") { k, l -> leg[k] = l } || sides("L") { k, l -> leg[k] = l } || sides("=f") { k, _ -> leg[k] = Limb("=", v) } || sides("a") { k, l -> arm[k] = l } || sides("A") { k, l -> arm[k] = l } || sides("=h") { k, _ -> arm[k] = Limb("=", v) } || sides("q") { k, _ -> curl[k] = v[0] } ||
                    (name[0] == 'h' && name.length > 1 && sides(name.take(2)) { k, l -> arm[k] = l }) || (name.startsWith("o") && name.contains(':') && run { val s = when (name.substringBefore(':')) { "o" -> 0..1; "ol" -> 0..0; "or" -> 1..1; else -> return@run false }; for (k in s) palm[k] = Limb(name.substringAfter(':'), v); true }))) throw IllegalArgumentException("what is $w")
        } }
}

/** A pose worked out for one body: the numbers to blend between, what stays in place, and how it is held up. */
class Key(val s: FloatArray, /** For the left and right hand, then the left and right foot: [LOOSE], [ROOM], or the bone it is on. */ val on: IntArray, /** Arms and legs whose angles can be blended as they are written: 1 from the body, 2 from the room. */ val plain: IntArray, val ang: Array<FloatArray>, val grip: BooleanArray, val rests: Boolean, /** What could not be reached, in centimetres. */ val miss: Float, val note: String, /** Which side elbows and knees are on, seen from the chest and the hips. */ val pole: Array<V3>, /** Which way hands are from their shoulders and ankles from their hips, seen the same way. */ val line: Array<V3>, /** How far the ankles are from the hips. */ val far: FloatArray, /** Feet slide to where they are, they do not step. */ val slide: Boolean = false) {
    /** The same to the other side. */
    fun mirror(): Key { val m = FloatArray(s.size); m[0] = -s[0]; m[1] = s[1]; m[2] = s[2]; m.put(At.TURN, flip(s.q(At.TURN))); m[7] = s[7]; m[8] = s[8]; m[9] = -s[9]; m[10] = -s[10]; m[11] = s[11]; m[12] = -s[12]; m[13] = -s[13]; m[At.STAGE] = -s[At.STAGE]
        for (k in 0..1) { val a = At.arm(k); val o = At.arm(1 - k); for (i in 0 until At.ARMS) m[a + i] = s[o + i]; for (i in intArrayOf(At.UP, At.HAND, At.PINQ)) m.put(a + i, flip(s.q(o + i))); m[a + At.PIN] = -s[o + At.PIN]
            val l = At.leg(k); val p = At.leg(1 - k); for (i in 0 until At.LEGS) m[l + i] = s[p + i]; for (i in intArrayOf(At.THIGH, At.FOOT, At.SOLEQ)) m.put(l + i, flip(s.q(p + i))); m[l + At.SOLE] = -s[p + At.SOLE] }
        fun over(p: Array<V3>) = Array(4) { val v = p[it xor 1]; V3(-v.x, v.y, v.z) }
        fun bone(b: Int) = if (b < Bone.L) b else if (b < Bone.R) b + 28 else b - 28
        return Key(m, intArrayOf(bone(on[1]), bone(on[0]), on[3], on[2]), intArrayOf(plain[1], plain[0], plain[3], plain[2]), arrayOf(ang[1], ang[0], ang[3], ang[2]), booleanArrayOf(grip[1], grip[0]), rests, miss, note, over(pole), over(line), floatArrayOf(far[1], far[0]), slide) }
    companion object { const val LOOSE = -2; const val ROOM = -1; private fun flip(q: Q) = Q(q.x, -q.y, -q.z, q.w) }
}

/** The points that feel for the floor, by the part of the body they are on. */
class Skin(val b: Body) {
    private val n = b.feel.size; private val p = Array(n) { b.point(b.feel[it]) }; private val main = IntArray(n) { b.bone(b.feel[it], 0) }
    private val bones = IntArray(n * 4) { b.bone(b.feel[it / 4], it % 4) }; private val weights = FloatArray(n * 4) { b.weight(b.feel[it / 4], it % 4) }
    private fun pick(f: (Int) -> Boolean) = (0 until n).filter(f).toIntArray()
        private fun of(i: Int, s: Int) = main[i] - Bone.side(s)
    val arms = Array(2) { s -> pick { of(it, s) in Bone.ARM..21 } }; val legs = Array(2) { s -> pick { of(it, s) in Bone.THIGH..Bone.TOE && !(of(it, s) == Bone.THIGH && p[it].y > b.legs[0].hip.y - 6) } }; val trunk = pick { i -> main[i] < Bone.L || of(i, 0) in 0..1 || of(i, 1) in 0..1 || (0..1).any { of(i, it) == Bone.THIGH && p[i].y > b.legs[0].hip.y - 6 } }
    val feet = Array(2) { s -> pick { of(it, s) in Bone.FOOT..Bone.TOE } }; val shins = Array(2) { s -> pick { of(it, s) in Bone.THIGH2..Bone.SHIN2 && p[it].y > b.legs[0].ankle.y + 5 } }
    val hips = pick { i -> main[i] <= 1 || (0..1).any { of(i, it) in Bone.THIGH..Bone.THIGH2 && p[i].y > b.legs[0].hip.y - 26 } }; val belly = pick { main[it] in 0..5 }; val all = pick { true }
    private val rest = b.rest; private val row = FloatArray(Bone.COUNT * 4)
    /** For every bone, what its points have to be multiplied with to get how high they are. */
    private fun rows(rig: Rig) { for (i in 0 until Bone.COUNT) { val q = rig.rot[i]; val r = rest[i]; val x = 2 * (q.x * q.y + q.w * q.z); val y = 1 - 2 * (q.x * q.x + q.z * q.z); val z = 2 * (q.y * q.z - q.w * q.x); row[i * 4] = x; row[i * 4 + 1] = y; row[i * 4 + 2] = z; row[i * 4 + 3] = rig.pos[i].y - x * r.x - y * r.y - z * r.z } }
    private fun find(rig: Rig, set: IntArray): Int { rows(rig); var m = 1e9f; var best = -1; for (i in set) { val v = p[i]; var y = 0f; for (k in i * 4 until i * 4 + 4) { val w = weights[k]; if (w > 0f) { val o = bones[k] * 4; y += w * (row[o] * v.x + row[o + 1] * v.y + row[o + 2] * v.z + row[o + 3]) } }; if (y < m) { m = y; best = i } }; lowY = m; return best }
    private var lowY = 0f
    fun low(rig: Rig, set: IntArray): Float { find(rig, set); return lowY }
    /** The lowest point and the bone it is on. */
    fun lowest(rig: Rig, set: IntArray): Pair<V3, Int> { val i = find(rig, set); var v = V3.O; for (k in i * 4 until i * 4 + 4) { val w = weights[k]; if (w > 0f) v += rig.at(bones[k], p[i]) * w }; return v to main[i] }
    /** How far the palm is over the floor when the hand lies flat on it, turned by [q]. */
    fun under(rig: Rig, s: Int, q: Q, press: V3): Float { val o = Bone.side(s) + Bone.HAND; rig.pos[o] = V3.O; rig.rot[o] = q; rig.fingers(s, .04f, .04f, .04f); var m = 0f; for (i in 0 until n) if ((0..3).all { weights[i * 4 + it] == 0f || bones[i * 4 + it] in o until o + 16 }) { var y = 0f; for (k in i * 4 until i * 4 + 4) if (weights[k] > 0f) y += rig.at(bones[k], p[i]).y * weights[k]; if (y < m) m = y }; return rig.at(o, press).y - m }
}

/** Turns written poses into ones that stand, sit, lie and hang the way a body does. */
/** [full] is whether there is something in the hands to close them around. */
class Solver(val b: Body, private val full: Boolean = true) {
    val rig = Rig(b); val skin = Skin(b); private val k = b.unitScale; private val u = k
    /** How much higher the middle of the palm is than the floor under a flat hand. */
    private val flat = FloatArray(2) { s -> val a = b.arms[s]; skin.under(Rig(b), s, Q.frame(a.along, a.thumb, V3.FRONT, V3(-a.sign, 0f, 0f)), a.press) }
    /** What is added to a hand so that it does not go through the floor. */
    private val over = FloatArray(2)

    private fun swing(s: Int, v: Limb, frame: Q): Q { val a = b.arms[s]; val (d, f) = Rig.aim(a.sign, v[0], v[1], v[2], V3.FRONT); return Q.frame(a.d1, a.f1, frame * d, frame * f) }
    private fun stride(s: Int, v: Limb, frame: Q): Q { val l = b.legs[s]; val (d, f) = Rig.aim(l.sign, v[0], v[1], v[2], -V3.FRONT); return Q.frame(l.d1, l.f1, frame * d, frame * f) }

    /** How a palm is held. [fore] is the way the forearm points. flat is on the floor and wall against one, bar and und hold a bar from above or below, in faces the other palm, pray is in with the fingers up, dn and sup face the floor and the ceiling, fw and bk the front and the back, up holds something upright, st a stick that leans in so far, hd faces the head. */
    private fun palm(s: Int, o: Limb, fore: V3, base: Q, v: Limb, from: Int): Q { val a = b.arms[s]; val g = a.sign; val c = rig.rot[Bone.CHEST]; val out = c * V3(g, 0f, 0f); val h = o[0] * RAD
        fun facing(n: V3, f: V3): Q { val z = f.off(n, c * V3.UP); return Q.frame(a.along, a.thumb, z, (n cross z) * g) }
        fun holding(t: V3): Q = Q.frame(a.along, a.thumb, fore.off(t, c * V3.FRONT), t)
        return when (o.kind) {
            "flat" -> facing(V3.DOWN, V3(g * sin(h), 0f, cos(h))); "wall" -> facing(V3.FRONT, V3(g * sin(h), cos(h), 0f)); "wallb" -> facing(-V3.FRONT, V3(g * sin(h), cos(h), 0f)); "side" -> facing(V3(g, 0f, 0f), V3(0f, cos(h), sin(h)))
            "bar" -> holding(-out); "und" -> holding(out); "up" -> holding(c * V3(0f, cos(h), sin(h))); "in" -> facing(-out, fore); "pray" -> facing(-out, c * V3(0f, cos(h), sin(h))); "dn" -> facing(V3.DOWN, fore); "sup" -> facing(V3.UP, fore); "fw" -> facing(c * V3.FRONT, fore); "bk" -> facing(-(c * V3.FRONT), fore)
            "par" -> Q.frame(a.along, a.thumb, (c * V3(g * .8f, -.6f, 0f)).off(c * V3.FRONT), c * V3.FRONT); "hip" -> facing(-out, c * V3(-g * .1f, -.45f, 1f)); "cup" -> facing(fore, c * V3(-g * .75f, .65f, 0f)); "tu" -> holding(V3.UP); "td" -> holding(V3.DOWN); "tf" -> holding(V3.FRONT); "tb" -> holding(-V3.FRONT); "ti" -> holding(-out); "st" -> holding(c * V3(-g * sin(h), cos(h), .3f).unit())
            "hd" -> facing((rig.at(Bone.HEAD, b.rest[Bone.HEAD] + V3(0f, 6f * u, 0f)) - rig.pos[a.o + Bone.HAND]).unit(), Q.turn(c * V3.FRONT, 0f) * (c * V3(-g * cos(h), sin(h), 0f)))
            else -> { val f2 = base * a.f2; val t = Q.turn(fore, -g * v[from]) * f2; val n = (fore cross t) * g; val w = v[from + 1] * RAD; Q.frame(a.along, a.thumb, fore * cos(w) + n * sin(w), t) }
        } }
    private val gripped = setOf("bar", "und", "up", "in", "par", "tu", "td", "tf", "tb", "ti", "st"); private fun order(p: Pose) = if (p.arm[0].kind == "he" || p.arm[0].kind == "ho") ONE_ZERO else ZERO_ONE
    private fun point(s: Int, o: Limb) = if (o.kind in gripped) b.arms[s].grip else b.arms[s].press

    /** How far the collarbone follows the arm. */
    private fun follow(s: Int, dir: V3, p: Pose) { val d = rig.rot[Bone.CHEST].back * dir; val el = acos((-d.y).coerceIn(-1f, 1f)) / RAD; val i = At.arm(s); st[i] = 32 * ramp(el, 45f, 175f) + p[if (s == 0) "shl" else "shr"]; st[i + 1] = (if (d.z > 0) 17 else 12) * d.z + p[if (s == 0) "prl" else "prr"]; rig.shoulder(s, st[i], st[i + 1]) }

    private var st = FloatArray(At.SIZE); private val on = IntArray(4); private val plain = IntArray(4); private val ang = Array(4) { FloatArray(3) }; private val grip = BooleanArray(2); private var miss = 0f; private var note = ""; private var lost = false; private var prev: Key? = null; private val yaw get() = Q.y(heading); private var heading = 0f
    /** How far the last pose leaned in the end, when that was worked out. */
    var solved: Float? = null; private set
    private fun short(what: String, d: Float) { if (d > .8f) { note += " $what ${"%.1f".format(d)}"; miss = max(miss, d) } }

    /** How much too far a hand is turned against its forearm, and what of it the shoulder takes over: a straight arm turns as a whole. */
    private fun wring(s: Int, rel: Q, bend: Float): Float { val a = b.arms[s]; val t = rel * a.thumb; val x = atan2(t dot (a.d2 cross a.f2), t dot a.f2) / RAD; return (if (x > 78) x - 78 else if (x < -78) x + 78 else 0f) * (1 - ramp(bend, 16f, 55f)) }
    private fun arm(s: Int, p: Pose) { val v = p.arm[s]; val a = b.arms[s]; val i = At.arm(s); val c = rig.rot[Bone.CHEST]; val o = p.palm[s]; plain[s] = 0; on[s] = Key.LOOSE; grip[s] = o.kind in gripped
        fun set(up: Q, bend: Float, hand: (Q) -> Q) { val base = rig.fore(s, up, bend); val rel = base.back * hand(base); rig.arm(s, up, bend, rel); st.put(i + At.UP, c.back * up); st[i + At.BEND] = bend; st.put(i + At.HAND, rel) }
        when (v.kind) {
            "a", "A" -> { val f = if (v.kind == "a") c else yaw; val up = swing(s, v, f); follow(s, up * a.d1, p); set(up, v[3]) { base -> palm(s, o, base * a.d2, base, v, 4) }; val more = wring(s, st.q(i + At.HAND), v[3]); val out = v[2] - a.sign * more; if (abs(more) > .5f) set(swing(s, v.with(2, out), f), v[3]) { base -> palm(s, o, base * a.d2, base, v, 4) }; plain[s] = if (v.kind == "a") 1 else 2; for (j in 0..2) ang[s][j] = if (j == 2) out else v[j] }
            "=" -> { val from = prev ?: return; val j = At.arm(s); val at = from.s.v(j + At.PIN); val q = from.s.q(j + At.PINQ); grip[s] = from.grip[s]; val bone = from.on[s]; val world = if (bone >= 0) rig.pos[bone] + rig.rot[bone] * at else at; val turn = if (bone >= 0) rig.rot[bone] * q else q; place(s, p, world, V3.O, false, if (grip[s]) a.grip else a.press, v[0]) { _, _ -> turn }; on[s] = if (bone >= 0) bone else Key.ROOM }
            else -> { val where = v.kind[1]; val g = a.sign; fun num(j: Int) = if (j == v.star) 0f else v[j]
            val star = when (v.star) { 0 -> V3(g, 0f, 0f); 1 -> V3.UP; 2 -> V3.FRONT; else -> V3.O }; val back = v.star >= 0 && v[v.star] < 0
                fun body(bone: Int, at: V3, x: Float) = Triple(rig.at(bone, at) + rig.rot[bone] * V3(g * num(0) * x, num(1) * x, num(2) * x), rig.rot[bone] * star, bone)
                    fun room(at: V3) = at + yaw * V3(g * num(0) * k, num(1) * k, num(2) * k)
                val ka = b.armScale; val other = 1 - s; val lk = Bone.side(s); val lo = Bone.side(other)
                val (to, axis, bone) = when (where) { 'w' -> Triple(V3(g * num(0) * k, num(1) * k + if (o.kind == "flat") flat[s] else 0f, num(2) * k), star, Key.ROOM); 'c' -> body(Bone.CHEST, b.sternum, u); 'n' -> body(2, b.navel, u); 'p' -> body(0, b.rest[0], u); 'h' -> body(Bone.HEAD, b.rest[Bone.HEAD] + V3(0f, 6f * u, 0f), u); 's' -> { val e = rig.at(Bone.CHEST, V3(a.shoulder.x, a.shoulder.y, a.shoulder.z)); Triple(e + c * V3(g * num(0) * ka, num(1) * ka, num(2) * ka), c * star, Bone.CHEST) }
                    'u' -> Triple(room(rig.at(Bone.CHEST, a.shoulder)), star, Key.LOOSE); 'k' -> Triple(room(rig.pos[lk + Bone.SHIN]), star, lk + Bone.THIGH2); 'K' -> Triple(room(rig.pos[lo + Bone.SHIN]), star, lo + Bone.THIGH2); 'f' -> Triple(room(rig.pos[lk + Bone.FOOT]), star, lk + Bone.FOOT); 'F' -> Triple(room(rig.pos[lo + Bone.FOOT]), star, lo + Bone.FOOT)
                    'e' -> body(lo + Bone.FORE, b.arms[other].elbow, u); 'o' -> body(lo + Bone.HAND, b.arms[other].press, u); else -> throw IllegalArgumentException(v.kind) }
                place(s, p, to + V3.UP * over[s], axis, back, point(s, o), v[3]) { fore, base -> palm(s, o, fore, base, v, 4) }; on[s] = if (where == 'w') Key.ROOM else if (where in "kKfFeo") bone else Key.LOOSE }
        }
        val c0 = p.curl[s]; val q = if (c0 >= 0) c0 else if (o.kind in gripped && full) .88f else if (o.kind == "" || o.kind == "hd") .3f else .04f; st[i + At.CURL] = q; st[i + At.CURL + 1] = q; st[i + At.CURL + 2] = if (o.kind == "" && c0 < 0) .2f else q; rig.fingers(s, q, st[i + At.CURL + 1], st[i + At.CURL + 2]) }

    /** Brings a point of the hand to a place, and the elbow with it. With [axis] the place moves along it until the arm is straight. */
    private fun place(s: Int, p: Pose, to0: V3, axis: V3, back: Boolean, hold: V3, swing: Float, turn: (V3, Q) -> Q) { val a = b.arms[s]; val i = At.arm(s); val c = rig.rot[Bone.CHEST]; val g = a.sign; val e = swing * RAD; var to = to0
        /** Where the elbow goes: at a right angle to the arm, down when the hand is in front, to the front when it is overhead, back when it hangs. */
        fun pole(n: V3): V3 { val d = c.back * n; val low = V3(0f, -1f, -.35f).unit(); val rest = low.mix(V3(0f, -d.z, d.y), if (d.y > 0) ramp(d.y, .3f, .6f) else ramp(-d.z, 0f, .25f) * ramp(-d.y, .45f, .8f)); return c * (if (swing >= 0) rest * cos(e) + V3(g, 0f, 0f) * sin(e) else V3(0f, -cos(e), -sin(e))) }
         val free = axis.len > .5f
        val from0 = rig.at(Bone.CHEST, a.shoulder); var fore = if (free) (if (back) -axis else axis) else (to - from0).unit(); var d1 = fore; var base = rig.rot[Bone.CHEST]; var up = Q.ID; var bend = 0f; var q = Q.ID; var from: V3; var roll = 0f
        for (step in 0..9) { follow(s, d1, p); from = rig.at(a.o + Bone.SHOULDER, a.shoulder); q = turn(fore, base); val off = q * (hold - a.wrist)
            if (free) { val w = to0 - off - from; val t = w dot axis; val r = (a.upper + a.lower) * .985f; val root = sqrt(max(0f, r * r - (w dot w) + t * t)); to = to0 + axis * (if (back) -t - root else -t + root) }
            val wrist = to - off; val r = Rig.reach(from, wrist, a.upper, a.lower, (wrist - from).unit().let { n -> Q.turn(n, roll) * pole(n) }); d1 = r[0]; fore = r[1]; bend = Rig.angle(r[0], r[1]); up = Q.frame(a.d1, a.f1, r[0], r[2]); base = rig.fore(s, up, bend); rig.pos[a.o + Bone.HAND] = from + d1 * a.upper + fore * a.lower
            if (step < 7) roll += wring(s, base.back * q, bend) * .8f
            if (step == 9) short(if (s == 0) "left hand" else "right hand", (from + d1 * a.upper + fore * a.lower - wrist).len) }
        val rel = base.back * q; rig.arm(s, up, bend, rel); st.put(i + At.UP, c.back * up); st[i + At.BEND] = bend; st.put(i + At.HAND, rel) }

    /** Where a planted foot is: the ball of the foot, how it is turned and how far the toes bend. */
    private fun sole(s: Int, v: Limb): Triple<V3, Q, Float> { val l = b.legs[s]; val h = v[2] * RAD; val ahead = V3(l.sign * sin(h), 0f, cos(h)); val flat = Q.frame(l.ahead, V3.UP, ahead, V3.UP); val at = V3(l.sign * v[0] * b.legScale, v[4] * k, v[1] * b.legScale); val under = V3(l.ankle.x, 0f, l.ankle.z); val lift = v[3]; val q = Q.turn(V3.UP cross ahead, lift) * flat
        return if (lift >= 0) Triple(at + flat * (l.ball - under), q, if (lift < 65) lift else 65 * ((100 - lift) / 35).coerceIn(0f, 1f)) else { val heel = at + flat * (l.heel - under); Triple(heel + q * (l.ball - l.heel), q, 0f) } }
    private fun plant(s: Int, ball: V3, q: Q, toe: Float, out: Float) { val l = b.legs[s]; val i = At.leg(s); val ankle = ball + q * (l.ankle - l.ball); val from = rig.hip(s); val ahead = ((q * (V3.UP cross l.ahead)) cross V3.UP).unit(V3.FRONT); val n = (ankle - from).unit(V3.DOWN); val pole = Q.turn(n, -l.sign * out) * Rig.carry(ahead, V3.DOWN, n).off(n, V3.FRONT); val r = Rig.reach(from, ankle, l.upper, l.lower, pole); val up = Q.frame(l.d1, l.f1, r[0], r[2]); val bend = Rig.angle(r[0], r[1]); val rel = rig.shin(s, up, bend).back * q
        rig.leg(s, up, bend, rel, toe); st.put(i + At.THIGH, rig.rot[0].back * up); st[i + At.KNEE] = bend; st.put(i + At.FOOT, rel); st[i + At.TOE] = toe; reachMiss[s] = (from + r[0] * l.upper + r[1] * l.lower - ankle).len }
    private val reachMiss = FloatArray(2)
    private fun leg(s: Int, p: Pose) { val v = p.leg[s]; val l = b.legs[s]; val i = At.leg(s); plain[s + 2] = 0; on[s + 2] = Key.LOOSE; reachMiss[s] = 0f
        when (v.kind) {
            "f" -> { val (ball, q, toe) = sole(s, v); plant(s, ball, q, toe, v[5]); on[s + 2] = Key.ROOM }
            "=" -> { val from = prev ?: return; val j = At.leg(s); plant(s, from.s.v(j + At.SOLE), from.s.q(j + At.SOLEQ), from.s[j + At.SOLETOE], v[0]); on[s + 2] = Key.ROOM }
            else -> { val f = if (v.kind == "l") rig.rot[0] else yaw; val up = stride(s, v, f); val base = rig.shin(s, up, v[3]); val d2 = base * l.d2; val cap = -(base * l.f2); val q = if (v.star == 4) Q.frame(l.ahead, V3.UP, cap.flat.unit(V3.FRONT), V3.UP) else { val e = v[4] * RAD; Q.frame(l.ahead, V3.UP, cap * cos(e) + d2 * sin(e), cap * sin(e) - d2 * cos(e)) }; val rel = base.back * q
                rig.leg(s, up, v[3], rel, v[5]); st.put(i + At.THIGH, rig.rot[0].back * up); st[i + At.KNEE] = v[3]; st.put(i + At.FOOT, rel); st[i + At.TOE] = v[5]; plain[s + 2] = if (v.kind == "l") 1 else 2; for (j in 0..2) ang[s + 2][j] = v[j] }
        } }

    private fun trunk(p: Pose, at: V3, pitch: Float, roll: Float) { st.put(At.PLACE, at); st.put(At.TURN, Q.y(p["y"]) * Q.x(pitch) * Q.z(-roll) * Q.y(p["s"])); st[At.SPINE] = p["c"]; st[At.SPINE + 1] = p["cu"]; st[At.SPINE + 2] = p["b"]; st[At.SPINE + 3] = p["t"]; st[At.HEAD] = p["n"]; st[At.HEAD + 1] = p["nt"]; st[At.HEAD + 2] = p["nb"]; st[At.STAGE] = p["T"]; rig.trunk(st)
        p.n["g"]?.let { g -> val c = rig.rot[Bone.CHEST]; val a = (c * V3.FRONT).y; val e = (c * V3.UP).y; val r = sqrt(a * a + e * e); val f = atan2(e, a) / RAD; val h = acos((sin(g * RAD) / max(r, .05f)).coerceIn(-1f, 1f)) / RAD; fun near(x: Float): Float { var y = x; while (y > 180) y -= 360; while (y < -180) y += 360; return y }; val one = near(h - f); val two = near(-h - f); st[At.HEAD] = (if (abs(one) < abs(two)) one else two).coerceIn(-62f, 58f); rig.trunk(st) } }

    /** Looks for the angle near [from] where [f] is 0, or as close to it as it gets. */
    private fun find(from: Float, far: Float, f: (Float) -> Float): Float { val a = f(from); if (abs(a) < .02f) return from; var step = 0f; var lo = from; var hi = from; var flo = a; var fhi = a; var best = from; var least = abs(a)
        while (step < far) { step += 4f; val p = f(from + step); if (p * fhi <= 0) return cut(hi, from + step, fhi, f); hi = from + step; fhi = p; if (abs(p) < least) { least = abs(p); best = hi }; val m = f(from - step); if (m * flo <= 0) return cut(lo, from - step, flo, f); lo = from - step; flo = m; if (abs(m) < least) { least = abs(m); best = lo } }
        for (i in -7..7) { val x = best + i * .5f; val y = abs(f(x)); if (y < least) { least = y; best = x } }
        if (least > 1.2f) lost = true; return best }
    private fun cut(a: Float, z: Float, fa: Float, f: (Float) -> Float): Float { var x = a; var y = z; repeat(16) { val m = (x + y) / 2; if (f(m) * fa > 0) x = m else y = m }; return (x + y) / 2 }

    fun solve(p: Pose, before: Key?): Key { prev = before; st = FloatArray(At.SIZE); for (i in At.turns) st[i + 3] = 1f; miss = 0f; note = ""; lost = false; solved = null; heading = p["y"].let { if (p.mode == "up" || p.mode == "sit") it else 0f }; val pitch = p["p"]; val roll = p["r"]; val off = V3(p["X"] * k, 0f, p["Z"] * k); var at = V3(off.x, 95f, off.z); val arms = 0..1; val legs = 0..1; var rests = false
        fun starred(l: Limb) = l.star in 0..1 && l.kind in "alAL"
        fun held(l: Limb) = l.kind == "f" || l.kind == "="
        when (p.mode) {
            "up" -> { val feet = legs.filter { held(p.leg[it]) }; var goal = V3.O; var sum = 0f; at = V3(0f, b.legs[0].hip.y, 0f)
                for (s in feet) { val l = b.legs[s]; val (ball, q) = if (p.leg[s].kind == "f") sole(s, p.leg[s]) else { val f = before!!.s; Triple(f.v(At.leg(s) + At.SOLE), f.q(At.leg(s) + At.SOLEQ), 0f) }; val lifted = (q * V3.UP).y < .96f; val c = if (lifted) ball else ball + q * (l.ankle - l.ball) * .62f; val w = if (feet.size == 1) 1f else if (s == 0) p["w", .5f] else 1 - p["w", .5f]; goal += c.flat * w; sum += w }; goal += off
                repeat(14) { trunk(p, at, pitch, roll); for (s in legs) leg(s, p); for (s in order(p)) arm(s, p); miss = 0f; note = ""; val m = rig.middle(); var lift = 1e9f
                    for (s in feet) { val l = b.legs[s]; val q = if (p.leg[s].kind == "f") sole(s, p.leg[s]) else { val f = before!!.s; val j = At.leg(s); Triple(f.v(j + At.SOLE), f.q(j + At.SOLEQ), 0f) }; val ankle = q.first + q.second * (l.ankle - l.ball); val hip = rig.hip(s); val flat = (ankle - hip).flat.len; val r = (l.upper + l.lower) * .9985f; lift = minOf(lift, ankle.y + sqrt(max(1f, r * r - flat * flat)) - hip.y) }
                    at = V3(at.x + (goal.x - m.x) * .9f, at.y + lift + p["Y"] * b.legScale, at.z + (goal.z - m.z) * .9f) } }
            "sit", "free" -> { rests = p.mode == "sit" && p["sit"] < 1; at = V3(off.x, 95f, off.z); if (p.mode == "free") { at = V3(off.x, p["Y"] * k, off.z); trunk(p, at, pitch, roll) } else { trunk(p, at, pitch, roll); for (s in legs) if (!held(p.leg[s])) leg(s, p) else { st.put(At.leg(s) + At.THIGH, Q.x(-80f)); rig.leg(s, rig.rot[0] * Q.x(-80f), 80f, Q.ID, 0f) }; at = V3(at.x, at.y - skin.low(rig, skin.hips) + p["sit"] * k + p["Y"] * k, at.z) } }
            "hang", "prop" -> { at = V3(off.x, 95f, off.z); repeat(10) { trunk(p, at, pitch, roll); var d = if (p.mode == "hang") 1e9f else -1e9f; for (s in arms) if (p.arm[s].kind == "hw" || p.arm[s].kind == "=") { arm(s, p); val a = b.arms[s]; val hand = if (p.arm[s].kind == "=") before!!.s.v(At.arm(s) + At.PIN) else V3(a.sign * p.arm[s][0] * k, p.arm[s][1] * k, p.arm[s][2] * k); val hold = if (grip[s]) a.grip else a.press; val wrist = hand - rig.rot[a.o + Bone.HAND] * (hold - a.wrist); val from = rig.pos[a.o + Bone.ARM]; val flat = (wrist - from).flat.len; val r = (a.upper + a.lower) * .985f; val h = sqrt(max(1f, r * r - flat * flat)); val y = if (p.mode == "hang") wrist.y - h else wrist.y + h; d = if (p.mode == "hang") minOf(d, y - from.y) else maxOf(d, y - from.y) }
                val held = arms.filter { p.arm[it].kind == "hw" || p.arm[it].kind == "=" }; val shift = held.map { s -> val hand = if (p.arm[s].kind == "=") before!!.s[At.arm(s) + At.PIN + 2] else p.arm[s][2] * k; hand - rig.pos[b.arms[s].o + Bone.ARM].z }.average().toFloat(); at = V3(at.x, at.y + d + p["Y"] * b.armScale, at.z + shift + off.z) } }
            else -> { rests = true; var angle = if (p.roll) roll else pitch; val loose = legs.filter { !held(p.leg[it]) }; val hands = arms.filter { p.arm[it].kind in "aA" }
                fun lay(x: Float) { trunk(p, V3(off.x, 0f, off.z), if (p.roll) pitch else x, if (p.roll) x else roll); for (s in loose) leg(s, p); for (s in hands) arm(s, p) }
                val high = p["H"] * k - p["G"] * k

                fun lowLegs() = loose.minOfOrNull { skin.low(rig, if (p["G"] > 0) skin.feet[it] else skin.legs[it]) } ?: 0f
                if (p.mode == "quad") { val hov = p.n["hov"]; angle = if (hov != null) find(angle, 48f) { lay(it); skin.low(rig, skin.belly) - lowLegs() - hov * k } else if (p.n["fit"] != null && before != null) find(angle, 60f) { x -> lay(x); val low = lowLegs(); val to = (before.s.v(At.leg(0) + At.SOLE) + before.s.v(At.leg(1) + At.SOLE)) * .5f; val from = (rig.at(b.legs[0].o + Bone.FOOT, b.legs[0].ball) + rig.at(b.legs[1].o + Bone.FOOT, b.legs[1].ball)) * .5f; val move = V3(to.x - from.x, p["G"] * k - low, to.z - from.z)
                    arms.sumOf { s -> val a = b.arms[s]; val i = At.arm(s); (before.s.v(i + At.PIN) - before.s.q(i + At.PINQ) * (a.press - a.wrist) - (rig.at(Bone.CHEST, a.shoulder) + move)).len.toDouble() - (a.upper + a.lower) * .985 }.toFloat() } else if (hands.isEmpty()) angle else find(angle, 48f) { lay(it); hands.minOf { s -> skin.low(rig, skin.arms[s]) } - lowLegs() - high } }
                if (p.mode == "quad" && !p.roll) solved = angle; lay(angle); var low = 1e9f; if (p.mode == "quad") { low = lowLegs() - p["G"] * k; if (hands.isNotEmpty() && p.n["hov"] == null) low = minOf(low, hands.minOf { skin.low(rig, skin.arms[it]) } - p["H"] * k) } else { low = skin.low(rig, skin.trunk); for (s in loose) if (!starred(p.leg[s])) low = minOf(low, skin.low(rig, skin.legs[s])); for (s in hands) if (!starred(p.arm[s])) low = minOf(low, skin.low(rig, skin.arms[s])) }
                at = V3(off.x, -low + p["Y"] * k, off.z); trunk(p, at, if (p.roll) pitch else angle, if (p.roll) angle else roll) }
        }
        /** Everything in place, with the hips at [at]. The parts written with a star go down until they touch. */
        val turn = st.q(At.TURN)
        fun rest(l: Limb, set: IntArray, put: (Limb) -> Unit): Limb { val j = l.star; val from = l[j].let { if (it.isNaN()) (if (j == 0) 0f else 90f) else it }; val x = find(from, 60f) { put(l.with(j, it)); skin.low(rig, set) }; return l.with(j, x) }
        fun build() { st.put(At.PLACE, at); st.put(At.TURN, turn); rig.trunk(st); for (s in legs) { if (starred(p.leg[s])) p.leg[s] = rest(p.leg[s], skin.legs[s]) { q -> val o = p.leg[s]; p.leg[s] = q; leg(s, p); p.leg[s] = o }; leg(s, p) }; miss = 0f; note = ""; for (s in legs) if (held(p.leg[s])) short(if (s == 0) "left foot" else "right foot", reachMiss[s]); for (s in order(p)) { if (starred(p.arm[s])) p.arm[s] = rest(p.arm[s], skin.arms[s]) { q -> val o = p.arm[s]; p.arm[s] = q; arm(s, p); p.arm[s] = o }; arm(s, p)
            if (p.arm[s].kind[0] == 'h' && p.arm[s].kind[1] != 'w' && p.arm[s].star < 0) { over[s] = 0f; for (n in 0..3) { val f = skin.low(rig, skin.arms[s]); if (f > -.1f) break; over[s] -= f; note = note.replace(Regex(if (s == 0) " left hand [\\d.]+" else " right hand [\\d.]+"), ""); arm(s, p) }; over[s] = 0f } } }
        build()
        if (p.anchor != ' ' && before != null) {
            /** The middle of what is planted in both: hands and feet that are lifted do not count. */
            fun spots(): V3 { var sum = V3.O; var n = 0; for (s in arms) { val i = if (p.anchor == 'h') At.arm(s) + At.PIN else At.leg(s) + At.SOLE; val was = before.s.v(i); val now = st.v(i); if (abs(was.y - now.y) < 9f) { sum += was - now; n++ } }; return if (n == 0) V3.O else sum * (1f / n) }
            val d: V3; if (p.anchor == 's') { val now = back(); rig.trunk(before.s); d = (back() - now).let { if (p.mode == "free") it else it.flat } + off } else { pins(); d = (if (p.anchor == 'p') before.s.v(At.PLACE) - st.v(At.PLACE) else spots()).flat + off }; at += d; build() }
        pins()
        for (s in arms) if (p.mode == "quad" && p.arm[s].kind in "aA" && p.n["hov"] == null && skin.low(rig, skin.arms[s]) < p["H"] * k + 4) { on[s] = Key.ROOM; plain[s] = 0; st[At.arm(s) + At.PIN + 1] -= skin.low(rig, skin.arms[s]) - p["H"] * k }
        for (s in legs) if (p.mode == "quad" && !held(p.leg[s]) && skin.low(rig, skin.legs[s]) < p["G"] * k + 4 && st[At.leg(s) + At.SOLE + 1] < p["G"] * k + 14f) { on[s + 2] = Key.ROOM; plain[s + 2] = 0; st[At.leg(s) + At.SOLE + 1] -= skin.low(rig, skin.legs[s]) - p["G"] * k }
        for (s in arms) if (on[s] >= 0) { val i = At.arm(s); val bone = on[s]; val r = rig.rot[bone].back; st.put(i + At.PIN, r * (st.v(i + At.PIN) - rig.pos[bone])); st.put(i + At.PINQ, r * st.q(i + At.PINQ)) }
        val line = Array(4) { i -> if (i < 2) { val o = b.arms[i].o; rig.rot[Bone.CHEST].back * (rig.pos[o + Bone.HAND] - rig.pos[o + Bone.ARM]).unit() } else rig.rot[0].back * (rig.pos[b.legs[i - 2].o + Bone.FOOT] - rig.hip(i - 2)).unit() }
        val pole = Array(4) { i -> (if (i < 2) { val a = b.arms[i]; val up = rig.rot[a.o + Bone.ARM2]; rig.rot[Bone.CHEST].back * (up * a.d1 - up * a.f1) } else { val l = b.legs[i - 2]; val up = rig.rot[l.o + Bone.THIGH2]; rig.rot[0].back * (up * l.d1 - up * l.f1) }).off(line[i]) }
        return Key(st, on.copyOf(), plain.copyOf(), Array(4) { ang[it].copyOf() }, grip.copyOf(), rests, miss, (note + if (lost) " no angle" else "").trim(), pole, line, FloatArray(2) { (rig.pos[b.legs[it].o + Bone.FOOT] - rig.hip(it)).len }, p.n["sl"] != null) }

    private fun back() = (rig.at(Bone.CHEST, b.arms[0].shoulder) + rig.at(Bone.CHEST, b.arms[1].shoulder)) * .5f

    /** Notes where the hands and feet ended up, in the room. */
    private fun pins() { for (s in 0..1) { val a = b.arms[s]; val i = At.arm(s); st.put(i + At.PIN, rig.at(a.o + Bone.HAND, if (grip[s]) a.grip else a.press)); st.put(i + At.PINQ, rig.rot[a.o + Bone.HAND]); val l = b.legs[s]; val j = At.leg(s); st.put(j + At.SOLE, rig.at(l.o + Bone.FOOT, l.ball)); st.put(j + At.SOLEQ, rig.rot[l.o + Bone.FOOT]); st[j + At.SOLETOE] = st[j + At.TOE] } }
    private companion object { val ZERO_ONE = intArrayOf(0, 1); val ONE_ZERO = intArrayOf(1, 0) }
}
