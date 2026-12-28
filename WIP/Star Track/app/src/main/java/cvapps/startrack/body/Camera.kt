package cvapps.startrack.body

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Where to look from so that a whole move fills the picture, however it is turned. [hull] has the outermost places the body gets to, each as x, y, z and how big it is there.
 * [tight] is for pictures that stand still: it goes as close as it can from this side, without a thought for the others.
 */
class Camera(private val hull: FloatArray, private val tight: Boolean = false) {
    private val n = hull.size / 4
    /** The middle of it all on the floor, and the lowest and the highest place. */
    val at: V3; val floor: Float; val top: Float
    /** How far it reaches from the middle, on the floor. */
    val wide: Float
    init { var x0 = 1e9f; var x1 = -1e9f; var y0 = 1e9f; var y1 = -1e9f; var z0 = 1e9f; var z1 = -1e9f; for (i in 0 until n) { val x = hull[i * 4]; val y = hull[i * 4 + 1]; val z = hull[i * 4 + 2]; val r = hull[i * 4 + 3]; x0 = min(x0, x - r); x1 = max(x1, x + r); y0 = min(y0, y - r); y1 = max(y1, y + r); z0 = min(z0, z - r); z1 = max(z1, z + r) }
        at = V3((x0 + x1) / 2, 0f, (z0 + z1) / 2); floor = min(0f, y0 + 6); top = y1; wide = V3((x1 - x0) / 2, 0f, (z1 - z0) / 2).len }
    /** Low things are seen a little more from above. */
    val high = if (top < 95) 17f else if (top < 130) 12f else 8f
    var eye = V3.O; private set
    var right = V3.LEFT; private set
    var up = V3.UP; private set
    var ahead = V3.FRONT; private set
    /** How many times its distance something fills of half the height of the picture. */
    val lens = 1 / tan(VIEW / 2 * RAD)
    /** How far away the middle is. */
    var far = 0f; private set
    private var aside = 0f; private var over = 0f; private var most = 0f; private var mostAspect = 0f; private var mostAbove = 1e9f; private val middle = V3(at.x, (top + floor) / 2, at.z)

    private fun aim(yaw: Float, above: Float) { val y = yaw * RAD; val h = above * RAD; ahead = V3(-sin(y) * cos(h), -sin(h), -cos(y) * cos(h)); right = V3(cos(y), 0f, -sin(y)); up = right cross ahead }
    /** The distance from which everything just fits, and how far beside and over the middle that has to be. */
    private fun fit(aspect: Float): Float { val ty = 1 / lens; val tx = ty * aspect; var l = -1e9f; var r = -1e9f; var d = -1e9f; var u = -1e9f
        for (i in 0 until n) { val px = hull[i * 4] - middle.x; val py = hull[i * 4 + 1] - middle.y; val pz = hull[i * 4 + 2] - middle.z; val s = hull[i * 4 + 3]; val x = px * right.x + py * right.y + pz * right.z; val y = px * up.x + py * up.y + pz * up.z; val z = px * ahead.x + py * ahead.y + pz * ahead.z
            r = max(r, (s + x) / tx - z); l = max(l, (s - x) / tx - z); u = max(u, (s + y) / ty - z); d = max(d, (s - y) / ty - z) }
        aside = (r - l) * tx / 2; over = (u - d) * ty / 2; return max((r + l) / 2, (u + d) / 2) }

    /** Looks from [yaw] degrees around (0 the front, 90 the left of the figure), [above] degrees up. [zoom] above 1 is closer, [aspect] is width by height. [dx] and [dy] move it off the middle, to its right and up, in halves of the height of the picture. Turning brings it closer or takes it away only a little. */
    fun look(yaw: Float, above: Float, zoom: Float, aspect: Float, dx: Float = 0f, dy: Float = 0f) {
        if (!tight && (aspect != mostAspect || above != mostAbove)) { mostAspect = aspect; mostAbove = above; most = 0f; for (i in 0 until 12) { aim(i * 30f, above); most = max(most, fit(aspect)) } }
        aim(yaw, above); far = max(fit(aspect), if (tight) 0f else most * .84f) / zoom; eye = middle + right * (aside + dx * far / lens) + up * (over + dy * far / lens) - ahead * far }
    /** Where a point is in the picture: x and y from -1 to 1 for the height, and how far away it is. */
    fun see(p: V3): V3 { val d = p - eye; val z = d dot ahead; return V3((d dot right) * lens / z, (d dot up) * lens / z, z) }

    companion object { const val VIEW = 24f
        /** The outermost of [all] in every direction. */
        fun hull(all: List<FloatArray>): FloatArray { val keep = LinkedHashSet<Int>(); for (i in 0 until WAYS) { val y = 1 - 2 * (i + .5f) / WAYS; val r = kotlin.math.sqrt(1 - y * y); val a = i * 2.39996f; val nx = cos(a) * r; val nz = sin(a) * r; var best = -1e9f; var at = 0; for ((k, p) in all.withIndex()) { val d = p[0] * nx + p[1] * y + p[2] * nz + p[3]; if (d > best) { best = d; at = k } }; keep.add(at) }
            val out = FloatArray(keep.size * 4); for ((i, k) in keep.withIndex()) System.arraycopy(all[k], 0, out, i * 4, 4); return out }
        private const val WAYS = 140 }
}
