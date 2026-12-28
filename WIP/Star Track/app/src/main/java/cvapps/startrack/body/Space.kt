package cvapps.startrack.body

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A point or a direction in the room, in centimetres: x to the left of the figure, y up, z to its front. */
class V3(@JvmField val x: Float, @JvmField val y: Float, @JvmField val z: Float) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = V3(x * k, y * k, z * k)
    operator fun unaryMinus() = V3(-x, -y, -z)
    infix fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val len get() = sqrt(x * x + y * y + z * z)
    /** The same direction, 1 long. */
    fun unit(or: V3 = UP): V3 { val l = len; return if (l < 1e-5f) or else V3(x / l, y / l, z / l) }
    /** What is left of it when the part along [n] is taken away, 1 long. */
    fun off(n: V3, or: V3 = UP) = (this - n * (this dot n)).let { if (it.len < 1e-4f) (or - n * (or dot n)).unit(if (abs(n.x) < .9f) LEFT else UP) else it.unit() }
    fun mix(o: V3, t: Float) = V3(x + (o.x - x) * t, y + (o.y - y) * t, z + (o.z - z) * t)
    val flat get() = V3(x, 0f, z)
    override fun toString() = "(%.1f %.1f %.1f)".format(x, y, z)
    companion object { val O = V3(0f, 0f, 0f); val UP = V3(0f, 1f, 0f); val DOWN = V3(0f, -1f, 0f); val LEFT = V3(1f, 0f, 0f); val FRONT = V3(0f, 0f, 1f) }
}

const val RAD = (PI / 180).toFloat()
fun wave(x: Float) = x * x * (3 - 2 * x)
/** From 0 at [a] to 1 at [b], soft at both ends. */
fun ramp(x: Float, a: Float, b: Float) = wave(((x - a) / (b - a)).coerceIn(0f, 1f))
fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/** A turn. */
class Q(@JvmField val x: Float, @JvmField val y: Float, @JvmField val z: Float, @JvmField val w: Float) {
    operator fun times(o: Q) = Q(w * o.x + x * o.w + y * o.z - z * o.y, w * o.y - x * o.z + y * o.w + z * o.x, w * o.z + x * o.y - y * o.x + z * o.w, w * o.w - x * o.x - y * o.y - z * o.z)
    operator fun times(v: V3): V3 { val tx = 2 * (y * v.z - z * v.y); val ty = 2 * (z * v.x - x * v.z); val tz = 2 * (x * v.y - y * v.x); return V3(v.x + w * tx + y * tz - z * ty, v.y + w * ty + z * tx - x * tz, v.z + w * tz + x * ty - y * tx) }
    val back get() = Q(-x, -y, -z, w)
    fun unit(): Q { val l = sqrt(x * x + y * y + z * z + w * w); return if (l < 1e-6f) ID else Q(x / l, y / l, z / l, w / l) }
    /** How far it turns around [n], in degrees. */
    fun around(n: V3): Float { val d = 2 * atan2(x * n.x + y * n.y + z * n.z, w) / RAD; return if (d > 180) d - 360 else if (d < -180) d + 360 else d }
    /** The angle between two turns, in degrees. */
    fun to(o: Q) = 2 * acos(abs(x * o.x + y * o.y + z * o.z + w * o.w).coerceIn(0f, 1f)) / RAD
    companion object {
        val ID = Q(0f, 0f, 0f, 1f)
        fun turn(n: V3, deg: Float): Q { val h = deg * RAD / 2; val s = sin(h); return Q(n.x * s, n.y * s, n.z * s, cos(h)) }
        fun x(d: Float) = turn(V3.LEFT, d)
            fun y(d: Float) = turn(V3.UP, d)
                fun z(d: Float) = turn(V3.FRONT, d)
        /** The turn that takes one pair of directions at right angles to another. */
        fun frame(a: V3, b: V3, toA: V3, toB: V3): Q = of(toA, toB, toA cross toB) * of(a, b, a cross b).back
        /** The turn whose x, y and z axes point along these. */
        fun of(a: V3, b: V3, c: V3): Q { val t = a.x + b.y + c.z
            return (if (t > 0) { val s = sqrt(t + 1f) * 2; Q((b.z - c.y) / s, (c.x - a.z) / s, (a.y - b.x) / s, s / 4) } else if (a.x > b.y && a.x > c.z) { val s = sqrt(1f + a.x - b.y - c.z) * 2; Q(s / 4, (b.x + a.y) / s, (c.x + a.z) / s, (b.z - c.y) / s) }
            else if (b.y > c.z) { val s = sqrt(1f + b.y - a.x - c.z) * 2; Q((b.x + a.y) / s, s / 4, (c.y + b.z) / s, (c.x - a.z) / s) } else { val s = sqrt(1f + c.z - a.x - b.y) * 2; Q((c.x + a.z) / s, (c.y + b.z) / s, s / 4, (a.y - b.x) / s) }).unit() }
    }
}
