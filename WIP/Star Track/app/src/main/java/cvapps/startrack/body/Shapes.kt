package cvapps.startrack.body

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** What a thing in the room is made of. The app gives each its colour in the light and the dark theme. */
enum class Paint { Iron, Steel, Pad, Accent, Wood, Room, Band, Mat, Soft, Water, Clay }

/**
 * Something in the room or in the hands. All of them are made the same way, which keeps every edge a little round: a point of the shape is corner * (half - r) + normal * r.
 * A [Shapes.BOX] with a big [r] is a ball or a capsule, a [Shapes.ROD] is a bar or a plate, a [Shapes.RING] a handle.
 */
class Thing(@JvmField val shape: Int, @JvmField val at: V3, @JvmField val q: Q, @JvmField val half: V3, @JvmField val r: Float, @JvmField val paint: Paint) {
    @JvmField var alpha = 1f; private var face = V3.O
    /** Whether it is in the hands, so that the camera looks after it too. */
    @JvmField var held = false
    /** Walls and doors can only be seen from this side, so that they never stand in the way. */
    fun facing(n: V3): Thing { face = n; return this }
    /** Posts fade while they are between the camera and the figure. */
    fun post(): Thing { face = V3.UP; return this }
    /** Can be seen through from the front, where it would hide the legs. */
    fun glass(): Thing { face = V3.DOWN; return this }
    fun seen(eye: V3): Float = if (face === V3.O) alpha else if (face === V3.UP) { val e = eye.flat; val n = e.unit(V3.FRONT); val along = at.flat dot n; val aside = (at.flat - n * along).len; alpha * (1 - .88f * ramp(along, 6f, 22f) * (1 - ramp(aside, 22f, 46f))) } else if (face === V3.DOWN) alpha * (1 - .66f * ramp(eye.flat.unit(V3.FRONT).z, .15f, .7f)) else alpha * ramp((eye - at).unit() dot face, -.04f, .1f)
}

/** The three shapes, each a list of corner x y z and normal x y z, and which points make its triangles. */
class Shapes(val points: FloatArray, val index: ShortArray) {
    companion object {
        const val BOX = 0; const val ROD = 1; const val RING = 2
        val all by lazy { arrayOf(box(5), rod(28, 3), ring(28, 10)) }
        private fun box(n: Int): Shapes { val p = ArrayList<Float>(); val t = ArrayList<Short>()
            // six sides, each a grid whose middle row and column are doubled: the halves go to their own corners
            for (side in 0 until 6) { val start = p.size / 6; val cols = 2 * n
                fun put(i: Int, j: Int) { val ci = if (i < n) -1f else 1f; val cj = if (j < n) -1f else 1f; val a = (if (i < n) i.toFloat() / (n - 1) - 1 else (i - n).toFloat() / (n - 1)) * PI.toFloat() / 4; val b = (if (j < n) j.toFloat() / (n - 1) - 1 else (j - n).toFloat() / (n - 1)) * PI.toFloat() / 4
                    val v = V3(sin(a) / cos(a), sin(b) / cos(b), 1f).unit(); val c = V3(ci, cj, 1f); fun turn(o: V3) = when (side) { 0 -> o; 1 -> V3(-o.x, o.y, -o.z); 2 -> V3(o.z, o.y, -o.x); 3 -> V3(-o.z, o.y, o.x); 4 -> V3(o.x, o.z, -o.y); else -> V3(o.x, -o.z, o.y) }
                    val e = turn(c); val m = turn(v); p.addAll(listOf(e.x, e.y, e.z, m.x, m.y, m.z)) }
                for (i in 0 until cols) for (j in 0 until cols) put(i, j)
                for (i in 0 until cols - 1) for (j in 0 until cols - 1) { val a = start + i * cols + j; val b = a + cols; for (x in intArrayOf(a, b, b + 1, a, b + 1, a + 1)) t.add(x.toShort()) } }
            return Shapes(p.toFloatArray(), t.toShortArray()) }
        private fun rod(n: Int, m: Int): Shapes { val p = ArrayList<Float>(); val t = ArrayList<Short>(); val rows = 2 * (m + 1)
            for (i in 0 until n) { val a = i * 2 * PI.toFloat() / n; for (j in 0 until rows) { val up = j > m; val b = (if (up) (j - m - 1).toFloat() / m else (j.toFloat() / m - 1)) * PI.toFloat() / 2; p.addAll(listOf(cos(a), if (up) 1f else -1f, sin(a), cos(a) * cos(b), sin(b), sin(a) * cos(b))) } }
            val low = p.size / 6; p.addAll(listOf(0f, -1f, 0f, 0f, -1f, 0f, 0f, 1f, 0f, 0f, 1f, 0f))
            for (i in 0 until n) { val a = i * rows; val b = ((i + 1) % n) * rows; for (j in 0 until rows - 1) for (x in intArrayOf(a + j, a + j + 1, b + j + 1, a + j, b + j + 1, b + j)) t.add(x.toShort()); for (x in intArrayOf(low, a, b, low + 1, b + rows - 1, a + rows - 1)) t.add(x.toShort()) }
            return Shapes(p.toFloatArray(), t.toShortArray()) }
        private fun ring(n: Int, m: Int): Shapes { val p = ArrayList<Float>(); val t = ArrayList<Short>()
            for (i in 0 until n) { val a = i * 2 * PI.toFloat() / n; for (j in 0 until m) { val b = j * 2 * PI.toFloat() / m; p.addAll(listOf(cos(a), 0f, sin(a), cos(a) * cos(b), sin(b), sin(a) * cos(b))) } }
            for (i in 0 until n) for (j in 0 until m) { val a = i * m + j; val b = ((i + 1) % n) * m + j; val c = i * m + (j + 1) % m; val d = ((i + 1) % n) * m + (j + 1) % m; for (x in intArrayOf(a, c, d, a, d, b)) t.add(x.toShort()) }
            return Shapes(p.toFloatArray(), t.toShortArray()) }

        fun box(at: V3, w: Float, h: Float, d: Float, paint: Paint, q: Q = Q.ID, r: Float = 1.2f) = Thing(BOX, at, q, V3(w / 2, h / 2, d / 2), minOf(r, w / 2, h / 2, d / 2), paint)
        fun ball(at: V3, r: Float, paint: Paint) = Thing(BOX, at, Q.ID, V3(r, r, r), r, paint)
        /** A round bar or a plate from [a] to [b]. */
        fun rod(a: V3, b: V3, r: Float, paint: Paint, edge: Float = .4f): Thing { val d = b - a; val y = d.unit(); return Thing(ROD, a.mix(b, .5f), along(y), V3(r, d.len / 2, r), minOf(edge, r, d.len / 2), paint) }
        fun ring(at: V3, axis: V3, radius: Float, r: Float, paint: Paint) = Thing(RING, at, along(axis.unit()), V3(radius + r, 0f, radius + r), r, paint)
        /** The turn that points the z axis along [z], upright. */
        fun facing(z: V3): Q { val x = V3.UP.cross(z).unit(V3.LEFT); return Q.of(x, z cross x, z) }
        /** The turn that stands the y axis along [y]. */
        fun along(y: V3): Q { val x = V3.LEFT.off(y, V3.FRONT); return Q.of(x, y, x cross y) }
    }
}
