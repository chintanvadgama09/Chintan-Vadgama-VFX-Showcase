package cvapps.startrack.body

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** Where everything of a [State] is in its row of numbers. */
object At {
    const val PLACE = 0; const val TURN = 3; const val SPINE = 7; const val HEAD = 11; const val STAGE = 14
    /** Of one arm: the collarbone up and forward, the upper arm, the elbow, the hand, how closed it is, and where it is when it is held in place. */
    const val ARM = 15; const val ARMS = 21; const val CLAV = 0; const val UP = 2; const val BEND = 6; const val HAND = 7; const val CURL = 11; const val PIN = 14; const val PINQ = 17
    /** Of one leg: the thigh, the knee, the foot, the toes, and where the ball of the foot is when it is held in place. */
    const val LEG = ARM + 2 * ARMS; const val LEGS = 18; const val THIGH = 0; const val KNEE = 4; const val FOOT = 5; const val TOE = 9; const val SOLE = 10; const val SOLEQ = 13; const val SOLETOE = 17
    const val SIZE = LEG + 2 * LEGS
    fun arm(s: Int) = ARM + s * ARMS
        fun leg(s: Int) = LEG + s * LEGS
    /** The numbers that are turns, four each. */
    val turns = intArrayOf(TURN, arm(0) + UP, arm(0) + HAND, arm(0) + PINQ, arm(1) + UP, arm(1) + HAND, arm(1) + PINQ, leg(0) + THIGH, leg(0) + FOOT, leg(0) + SOLEQ, leg(1) + THIGH, leg(1) + FOOT, leg(1) + SOLEQ)
}

fun FloatArray.v(i: Int) = V3(this[i], this[i + 1], this[i + 2])
fun FloatArray.q(i: Int) = Q(this[i], this[i + 1], this[i + 2], this[i + 3])
fun FloatArray.put(i: Int, v: V3) { this[i] = v.x; this[i + 1] = v.y; this[i + 2] = v.z }
fun FloatArray.put(i: Int, q: Q) { this[i] = q.x; this[i + 1] = q.y; this[i + 2] = q.z; this[i + 3] = q.w }

/** The skeleton of one body, posed. It holds where each bone is and how it is turned from how the mesh is stored. */
class Rig(val b: Body) {
    val pos = Array(Bone.COUNT) { V3.O }; val rot = Array(Bone.COUNT) { Q.ID }
    /** Where a point of the stored mesh is now, when it moves with [bone]. */
    fun at(bone: Int, p: V3) = pos[bone] + rot[bone] * (p - b.rest[bone])
    private fun hang(bone: Int, on: Int, r: Q) { pos[bone] = at(on, b.rest[bone]); rot[bone] = r }

    /** The hips, the back and the head. [s] is a row of numbers as [At] lays it out. */
    fun trunk(s: FloatArray) { pos[0] = s.v(At.PLACE); rot[0] = s.q(At.TURN); val c = s[At.SPINE]; val u = s[At.SPINE + 1]; val side = s[At.SPINE + 2]; val t = s[At.SPINE + 3]
        for (i in 0..4) hang(i + 1, i, rot[i] * (Q.z(-side * SIDE[i]) * Q.y(t * TWIST[i]) * Q.x(c * BEND[i] + u * UPPER[i])))
        val n = s[At.HEAD]; val turn = s[At.HEAD + 1]; val tilt = s[At.HEAD + 2]; for (i in 0..3) hang(i + 6, i + 5, rot[i + 5] * (Q.y(turn * NECK[i]) * Q.z(-tilt * NECK[i]) * Q.x(n * NECK[i]))) }

    /** Moves one collarbone. Gives where the shoulder joint is then. */
    fun shoulder(s: Int, raise: Float, forward: Float): V3 { val a = b.arms[s]; val o = a.o; hang(o, Bone.CHEST, rot[Bone.CHEST] * (Q.z(a.sign * raise * .62f) * Q.y(-a.sign * forward))); hang(o + Bone.SHOULDER, o, rot[o] * Q.z(a.sign * raise * .38f)); return at(o + Bone.SHOULDER, a.shoulder) }
    /** One arm from the shoulder on: how the upper arm is turned, the bend of the elbow, and the hand next to a straight wrist. */
    fun arm(s: Int, up: Q, bend: Float, hand: Q) { val a = b.arms[s]; val o = a.o; val from = at(o + Bone.SHOULDER, a.shoulder); val e = bend * RAD
        rot[o + Bone.ARM2] = up; rot[o + Bone.ARM] = up * Q.turn(a.d1, -(rot[o + Bone.SHOULDER].back * up).around(a.d1) * .55f); pos[o + Bone.ARM] = from; pos[o + Bone.ARM2] = from + up * (b.rest[o + Bone.ARM2] - a.shoulder)
        val d = up * a.d1; val f = up * a.f1; val base = Q.frame(a.d2, a.f2, d * cos(e) + f * sin(e), f * cos(e) - d * sin(e)); val elbow = from + up * (a.elbow - a.shoulder); val twist = hand.around(a.d2)
        pos[o + Bone.FORE] = elbow; rot[o + Bone.FORE] = base * Q.turn(a.d2, twist * .2f); pos[o + Bone.FORE2] = elbow + base * (b.rest[o + Bone.FORE2] - a.elbow); rot[o + Bone.FORE2] = base * Q.turn(a.d2, twist * .7f); pos[o + Bone.HAND] = elbow + base * (a.wrist - a.elbow); rot[o + Bone.HAND] = base * hand }
    /** The forearm with a straight wrist. */
    fun fore(s: Int, up: Q, bend: Float): Q { val a = b.arms[s]; val e = bend * RAD; val d = up * a.d1; val f = up * a.f1; return Q.frame(a.d2, a.f2, d * cos(e) + f * sin(e), f * cos(e) - d * sin(e)) }
    /** Closes a hand: the fingers, the first finger and the thumb, each from 0 for flat to 1 for a fist. */
    fun fingers(s: Int, all: Float, first: Float, thumb: Float) { val o = Bone.side(s) + Bone.FINGER; val a = b.arms[s]
        for (f in 0..4) { val c = if (f == 0) thumb else if (f == 1) first else all; val spread = if (f == 0) 0f else (f - 2.4f) * 3.2f * a.sign * (1 - c).coerceIn(0f, 1f) * -1f
            for (j in 0..2) { val k = o + f * 3 + j; val on = if (j == 0) Bone.side(s) + Bone.HAND else k - 1; val here = b.rest[k]; val next = if (j == 2) b.tips[s * 5 + f] else b.rest[k + 1]; val dir = (next - here).unit()
                val r = if (f == 0) (if (j == 0) Q.turn(a.along, a.sign * 48f * c) * Q.turn((dir cross a.palm).unit(), 14f * c - 4f) else Q.turn((dir cross (a.palm - a.thumb * .8f).unit()).unit(), (if (j == 1) 34f else 48f) * c - 4f)) else Q.turn((dir cross a.palm).unit(), CLOSE[j] * c - OPEN[j]) * (if (j == 0) Q.turn(a.palm, spread) else Q.ID)
                hang(k, on, rot[on] * r) } } }

    fun hip(s: Int) = at(0, b.legs[s].hip)
    fun shin(s: Int, up: Q, bend: Float): Q { val l = b.legs[s]; val e = bend * RAD; val d = up * l.d1; val f = up * l.f1; return Q.frame(l.d2, l.f2, d * cos(e) + f * sin(e), f * cos(e) - d * sin(e)) }
    /** One leg: how the thigh is turned, the bend of the knee, the foot next to the shin, and how far the toes bend up. */
    fun leg(s: Int, up: Q, bend: Float, foot: Q, toe: Float) { val l = b.legs[s]; val o = l.o; val from = hip(s); val base = shin(s, up, bend); val knee = from + up * (l.knee - l.hip)
        rot[o + Bone.THIGH2] = up; rot[o + Bone.THIGH] = up * Q.turn(l.d1, -(rot[0].back * up).around(l.d1) * .5f); pos[o + Bone.THIGH] = from; pos[o + Bone.THIGH2] = from + up * (b.rest[o + Bone.THIGH2] - l.hip)
        val twist = foot.around(l.d2); pos[o + Bone.SHIN] = knee; rot[o + Bone.SHIN] = base; pos[o + Bone.SHIN2] = knee + base * (b.rest[o + Bone.SHIN2] - l.knee); rot[o + Bone.SHIN2] = base * Q.turn(l.d2, twist * .4f)
        pos[o + Bone.FOOT] = knee + base * (l.ankle - l.knee); rot[o + Bone.FOOT] = base * foot; hang(o + Bone.TOE, o + Bone.FOOT, rot[o + Bone.FOOT] * Q.turn(l.ahead cross V3.UP, toe)) }

    /** Moves the whole body. */
    fun shift(d: V3) { for (i in pos.indices) pos[i] = pos[i] + d }
    /** The middle of the weight. */
    fun middle(): V3 { var m = V3.O; for ((bone, p, k) in b.masses) m += at(bone, p) * k; return m }
    /** Where a point of the skin is. */
    fun skin(i: Int): V3 { var r = V3.O; val p = b.point(i); for (k in 0..3) { val w = b.weight(i, k); if (w > 0f) r += at(b.bone(i, k), p) * w }; return r }

    companion object {
        private val BEND = floatArrayOf(.12f, .22f, .24f, .22f, .2f); private val UPPER = floatArrayOf(0f, 0f, .1f, .4f, .5f); private val SIDE = floatArrayOf(.15f, .22f, .23f, .2f, .2f); private val TWIST = floatArrayOf(.05f, .12f, .2f, .33f, .3f); private val NECK = floatArrayOf(.22f, .2f, .2f, .38f)
        private val CLOSE = floatArrayOf(74f, 96f, 58f); private val OPEN = floatArrayOf(10f, 9f, 5f)

        /** Which way a limb goes and which way it folds, for an arm or a leg that is [el] degrees from hanging, towards [az], turned out by [out]. [fold] is the way it folds when it hangs. */
        fun aim(sign: Float, el: Float, az: Float, out: Float, fold: V3): Pair<V3, V3> { val a = az * RAD; val r = Q.turn(V3(-cos(a), 0f, sign * sin(a)), el); val d = r * V3.DOWN; return d to Q.turn(d, -sign * out) * (r * fold) }
        /** [v] after the shortest turn that takes [a] to [b]. */
        fun carry(v: V3, a: V3, b: V3): V3 { val s = a + b; val c = 1 + (a dot b); return if (c < .02f) v else v - s * ((s dot v) / c) + b * (2 * (a dot v)) }
        /** Which side the joint of a limb is on, [u] of the way between two poses. [a] and [z] are the sides at both ends, [an] and [zn] the ways the limb points there, [n] the way it points now. It goes round one way only, so that an elbow or a knee never flips over. */
        fun side(a: V3, an: V3, z: V3, zn: V3, n: V3, u: Float): V3 { if (u <= 0f) return a.off(n); if (u >= 1f) return z.off(n); val first = wide(a, carry(z, zn, an), an); val p = carry(a, an, n); val x = wide(p, carry(z, zn, n), n) - first; return Q.turn(n, (first + x - 360 * round(x / 360)) * u) * p }
        private fun wide(p: V3, q: V3, n: V3) = atan2((p cross q) dot n, p dot q) / RAD
        /** Bends a limb with parts [a] and [b] long from [from] to [to], its joint towards [pole]. Gives the directions of both parts and the way the second one turns off. */
        fun reach(from: V3, to: V3, a: Float, b: Float, pole: V3): Array<V3> { val d = to - from; val n = d.unit(V3.DOWN); val l = d.len.coerceIn(abs(a - b) + .5f, (a + b) * .9995f); val k = (a * a - b * b + l * l) / (2 * l); val h = sqrt(max(0f, a * a - k * k)); val p = pole.off(n, V3.FRONT); val j = n * k + p * h; val d1 = j.unit(); return arrayOf(d1, (n * l - j).unit(), (-p).off(d1)) }
        fun angle(a: V3, b: V3) = acos((a dot b).coerceIn(-1f, 1f)) / RAD
    }
}
