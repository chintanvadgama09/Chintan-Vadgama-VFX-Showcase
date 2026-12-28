package cvapps.startrack.ui

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Who is being drawn: the near side of the body, the far side, things in the hands, and the room. */
enum class Ink { Near, Far, Prop, Room }
/** What a figure is drawn with. The app draws on its canvas, the tests on a sheet with every pose on it. */
interface Pen {
    fun line(p: FloatArray, ink: Ink, w: Float); fun dot(x: Float, y: Float, r: Float, ink: Ink); fun ring(x: Float, y: Float, r: Float, ink: Ink, w: Float); fun box(l: Float, t: Float, r: Float, b: Float, ink: Ink, round: Float)
    /** A closed shape, filled, with its edge [w] wide so the corners are round. */
    fun shape(p: FloatArray, ink: Ink, w: Float)
}

/**
 * A little figure that shows how a move goes. Each motion is two or more poses on a 100-unit grid with the floor at 92: where the hip, shoulder, hand and foot are.
 * Elbows and knees are worked out from those, so limbs never change length and a foot that stays put stays put. There is no Android in here.
 *
 * After the numbers a pose can say: @x,y where the head is from the shoulders, and k K e E followed by a number for which way the near knee, far knee, near elbow and far elbow bend (0 is towards you).
 * Dance steps are not numbers but words for the body, the two hands and the feet, see [step].
 */
class Motion(line: String) {
    private val f = line.split(';'); val id = f[0]
    private val flags = f[1].split(' ').filter { it.isNotEmpty() }.associate { it.substringBefore(':') to it.substringAfter(':', "") }
    private fun nums(k: String) = flags[k]?.split(',')?.map { it.toFloat() }
    /** A dance step goes round and round to the beat, everything else goes there and back. */
    val dance = id.startsWith("d.")
    val top = "top" in flags; val wide = dance || top || "wide" in flags; val elbow = if ("e-" in flags) -1f else 1f; val knee = if ("k+" in flags) 1f else -1f; val mirror = "mir" in flags; val up = "up" in flags
    private val head = nums("hd"); val room = nums("box"); val pad = nums("pad"); val line = nums("line"); val strap = nums("strap"); val wall = nums("wall")?.first(); val bar = nums("bar"); val toe = nums("toe"); private val toeTo = nums("toe2") ?: toe; val span = "span" in flags; val ms = nums("t")?.first()?.toInt() ?: 1500
    val hip = "hip" in flags; val back = "back" in flags; val one = "one" in flags; val sticks = "stick" in flags
    /** How many beats one pose of a dance step takes. */
    val beats = nums("b")?.first() ?: 1f

    /** For each pose: hip, shoulder, near hand, near foot, far hand, far foot, each as x and y; 12 how far the back bends; 13 and 14 the head; 15 to 18 the knees and elbows, near and far. */
    val poses: List<FloatArray> = f[2].split('/').map { if (dance) step(it.trim()) else read(it.trim()) }.let { l -> if ("both" in flags) l + l.map { flip(it) } else l }
    /** Beats until a dance step starts over. */
    val round get() = poses.size * beats
    /** The moment that shows best what it is: the last pose, the first of a dance step, and downward dog for the sun salutation. */
    val still get() = if (dance) 0f else if (id == "sun") 7 / 11f else if (id == "moon") 5 / 8f else if (poses.size > 5) 1 / (poses.size - 1f) else 1f

    private fun read(p: String): FloatArray { val w = p.split(' '); val n = w.filter { it[0].isDigit() || it[0] == '-' || it[0] == '.' }.map { it.toFloat() }; val a = FloatArray(19)
        for (i in 0 until 12) a[i] = if (i < 8) n[i] else if (n.size >= 12) n[i] else n[i - 4]; a[12] = if (n.size == 9) n[8] else if (n.size == 13) n[12] else 0f
        val h = w.firstOrNull { it[0] == '@' }?.drop(1)?.split(',')?.map { it.toFloat() } ?: head; val dx = a[2] - a[0]; val dy = a[3] - a[1]; val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1f); a[13] = h?.get(0) ?: (dx / d * 11.5f); a[14] = h?.get(1) ?: (dy / d * 11.5f)
        fun turn(c: Char, usual: Float) = w.firstOrNull { it[0] == c }?.drop(1)?.toFloat() ?: usual
        a[15] = turn('k', knee); a[16] = turn('K', if (mirror || wide) -knee else knee)
        a[17] = turn('e', if (wide) out(a, 2, 4, 1f) else elbow); a[18] = turn('E', if (wide) out(a, 2, 8, -1f) else if (mirror) -elbow else elbow); return a }
    /** From the front elbows point away from the body, whether the hand is up or down. Level with the shoulder they point at you. */
    private fun out(a: FloatArray, sh: Int, hand: Int, side: Float): Float { val (sx, sy) = joint(a, side); val dx = a[hand] - sx; val dy = a[hand + 1] - sy; return (-dy / sqrt(dx * dx + dy * dy).coerceAtLeast(1f) * 2.5f).coerceIn(-1f, 1f) * side }
    private fun joint(a: FloatArray, side: Float): Pair<Float, Float> { val (x, y) = across(a); return a[2] + x * 6f * side to a[3] + y * 6f * side }
    /** The line through the shoulders, pointing to the near side. */
    private fun across(a: FloatArray): Pair<Float, Float> { val dx = a[2] - a[0]; val dy = a[3] - a[1]; val d = sqrt(dx * dx + dy * dy); if (d < 3f) return 1f to 0f; val s = if (dy > 0) -1f else 1f; return -dy / d * s to dx / d * s }

    /** Three things make a dance pose: what the body does, where each hand is and where the feet are. "r up hip a" is the hip to the right, one hand up, one on the hip and the feet apart. */
    private fun step(p: String): FloatArray { val w = p.split(' '); val a = FloatArray(19); a[0] = 50f; a[1] = 52f; a[2] = 50f; a[3] = 26f; val l = FEET.getValue(w[3]); a[6] = 50f + l[0]; a[7] = 92f + l[1]; a[10] = 50f + l[2]; a[11] = 92f + l[3]; if (w[3] == "w") { a[1] += 3f; a[3] += 3f }
        for (c in w[0]) when (c) { 'l' -> { a[0] -= 5f; a[2] += 1.5f }; 'r' -> { a[0] += 5f; a[2] -= 1.5f }; 'd' -> { a[1] += 4f; a[3] += 4f }; 'D' -> { a[1] += 10f; a[3] += 10f }; 'a' -> { a[2] -= 7f; a[3] += 1f }; 'b' -> { a[2] += 7f; a[3] += 1f }; 'z' -> a[3] -= 2f
            'L', 'R' -> for (i in 0 until 12 step 2) a[i] += if (c == 'L') -10f else 10f; 'h' -> for (i in 1 until 12 step 2) a[i] -= 7f }
        for ((k, s) in listOf(1 to 1f, 2 to -1f)) { val h = HANDS.getValue(w[k]); val (x, y) = joint(a, s); a[k * 4] = x + h.first * s; a[k * 4 + 1] = y + h.second }
        val dx = a[2] - a[0]; val dy = a[3] - a[1]; val d = sqrt(dx * dx + dy * dy); a[13] = dx / d * 6f; a[14] = -11.5f; a[15] = -1f; a[16] = 1f; a[17] = out(a, 2, 4, 1f); a[18] = out(a, 2, 8, -1f); return a }
    /** The same pose to the other side. */
    private fun flip(a: FloatArray) = FloatArray(19) { i -> when (i) { 0, 2 -> 100 - a[i]; 4, 6 -> 100 - a[i + 4]; 8, 10 -> 100 - a[i - 4]; 5, 7 -> a[i + 4]; 9, 11 -> a[i - 4]; 12, 13 -> -a[i]; 15 -> -a[16]; 16 -> -a[15]; 17 -> -a[18]; 18 -> -a[17]; else -> a[i] } }

    /** The body at [t]: 0 is the first pose and 1 the last, or for a dance step once round. */
    fun at(t: Float): FloatArray { val n = if (dance) poses.size else poses.size - 1; val x = (if (dance) t - kotlin.math.floor(t) else t.coerceIn(0f, 1f)) * n; val i = min(x.toInt(), n - 1); val a = poses[i]; val b = poses[(i + 1) % poses.size]
        // A dancer is there on the beat: a short stop, then on to the next pose in time.
        val u = (if (dance) ((x - i - .2f) / .8f).coerceIn(0f, 1f) else x - i).let { it * it * (3 - 2 * it) }; return FloatArray(19) { a[it] + (b[it] - a[it]) * u } }

    /** Draws the body at [t]. [gear] is what the hands hold: D, B, K or R. [swap] shows the other side of the body doing it. */
    fun draw(pen: Pen, t: Float, gear: String = "", swap: Boolean = false) { val v = at(t).let { if (swap) (if (wide) flip(it) else it) else it }; val w = 5.4f; val hx = v[0]; val hy = v[1]; val sx = v[2]; val sy = v[3]; val near = if (swap && !wide) Ink.Far else Ink.Near; val far = if (swap && !wide) Ink.Near else Ink.Far
        fun seg(x: Float, y: Float, p: Float, q: Float, c: Ink, t: Float = w) = pen.line(floatArrayOf(x, y, p, q), c, t)
        /** Bends a limb between two points. Gives the joint and where it really ends. */
        fun limb(x: Float, y: Float, tx: Float, ty: Float, l1: Float, l2: Float, side: Float, c: Ink): FloatArray { val dx = tx - x; val dy = ty - y; val len = sqrt(dx * dx + dy * dy).coerceAtLeast(.01f); val d = len.coerceIn(abs(l1 - l2) + .6f, l1 + l2 - .05f); val ex = dx / len; val ey = dy / len
            val k = (l1 * l1 - l2 * l2 + d * d) / (2 * d); val h = sqrt(max(0f, l1 * l1 - k * k)) * side; val r = floatArrayOf(x + ex * k - ey * h, y + ey * k + ex * h, x + ex * d, y + ey * d); pen.line(floatArrayOf(x, y, r[0], r[1], r[2], r[3]), c, w); return r }
        val (ax, ay) = if (wide) across(v) else 0f to 0f
        fun leg(i: Int, side: Float, c: Ink, s: Float) { val r = limb(hx + ax * 3.5f * s, hy + ay * 3.5f * s, v[i], v[i + 1], THIGH, THIGH, side, c); val gx: Float; val gy: Float
            if (wide || mirror) { gx = if (r[2] > hx) 4f else -4f; gy = 0f } else if (toe != null && toeTo != null) { val q = t * t * (3 - 2 * t); gx = toe[0] + (toeTo[0] - toe[0]) * q - r[2]; gy = toe[1] + (toeTo[1] - toe[1]) * q - r[3] } else { val ux = (r[2] - r[0]) / THIGH; val uy = (r[3] - r[1]) / THIGH; if (up) { gx = -uy * 6f; gy = ux * 6f } else { gx = uy * 6f; gy = -ux * 6f } }
            if (!top) seg(r[2], r[3], r[2] + gx, r[3] + gy, c) }
        // the room
        if (top) pen.box(27f, -3f, 73f, 101f, Ink.Room, 6f) else seg(4f, 97f, 96f, 97f, Ink.Room, 1.6f)
        wall?.let { seg(it, 0f, it, 96f, Ink.Room, 3f) }; room?.let { pen.box(it[0], it[2] + 3, it[1], 97f, Ink.Room, 3f) }; pad?.let { seg(it[0], it[1], it[2], it[3], Ink.Room, 5f) }; bar?.let { pen.dot(it[0], it[1], 3.6f, Ink.Prop) }
        // the far side first, then the body, then the near side
        fun hold(x: Float, y: Float, c: Ink) { if ('K' in gear) { seg(x, y, x, y + 4, c, 3f); pen.dot(x, y + 8, 5.6f, c) } else if ('D' in gear) { val qx = if (mirror) 0f else 5.5f; val qy = if (mirror) 5f else 0f; seg(x - qx, y - qy, x + qx, y + qy, c, 3f)
            for (s in listOf(-1f, 1f)) seg(x + qx * s + qy * .5f, y + qy * s + qx * .5f, x + qx * s - qy * .5f, y + qy * s - qx * .5f, c, 4.4f) } }
        fun stick(r: FloatArray) { val dx = r[2] - r[0]; val dy = r[3] - r[1]; val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1f); seg(r[2] - dx / d * 2, r[3] - dy / d * 2, r[2] + dx / d * 13, r[3] + dy / d * 13, Ink.Prop, 2.4f) }
        leg(10, v[16], far, -1f); val h2 = if (one) null else limb(sx - ax * 6f, sy - ay * 6f, v[8], v[9], ARM, FORE, v[18], far); if (sticks) h2?.let { stick(it) }
        if (mirror) hold(v[8], v[9], Ink.Prop)
        leg(6, v[15], near, 1f)
        if (wide) pen.shape(floatArrayOf(sx + ax * 6f, sy + ay * 6f, hx + ax * 3.5f, hy + ay * 3.5f, hx - ax * 3.5f, hy - ay * 3.5f, sx - ax * 6f, sy - ay * 6f), Ink.Near, w)
        else { val dx = sx - hx; val dy = sy - hy; val d = sqrt(dx * dx + dy * dy).coerceAtLeast(1f); val b = v[12] * 2; val mx = (hx + sx) / 2 + dy / d * b; val my = (hy + sy) / 2 - dx / d * b; pen.line(FloatArray(26) { i -> val q = (i / 2) / 12f; val p = 1 - q; if (i % 2 == 0) p * p * hx + 2 * p * q * mx + q * q * sx else p * p * hy + 2 * p * q * my + q * q * sy }, Ink.Near, w * 1.35f) }
        pen.dot(sx + v[13], sy + v[14], 6.2f, Ink.Near)
        val h1 = limb(sx + ax * 6f, sy + ay * 6f, v[4], v[5], ARM, FORE, v[17], near); val x = h1[2]; val y = h1[3]; if (sticks) stick(h1)
        line?.let { seg(it[0], it[1], x, y, Ink.Prop, 1.8f) }; strap?.let { seg(it[0], it[1], v[6], v[7], Ink.Prop, 1.8f) }; if (span) seg(x, y, v[8], v[9], Ink.Prop, 2f)
        if ('B' in gear) { val px = if (hip) hx else if (back) sx - 3 else x; val py = if (hip) hy - 6 else if (back) sy + 1 else y; pen.ring(px, py, 8f, Ink.Prop, 3.4f); pen.dot(px, py, 2.4f, Ink.Prop) } else if (hip) hold(hx, hy - 6, Ink.Prop) else hold(x, y, Ink.Prop)
        if ('R' in gear && line == null && !span && strap == null && !mirror && !wide) seg(50f, 95f, x, y, Ink.Prop, 1.8f)
    }

    companion object {
        private const val THIGH = 20f; private const val ARM = 14f; private const val FORE = 13f
        private val all by lazy { (GYM.trim().lines() + YOGA.trim().lines() + DANCE.trim().lines()).map { Motion(it) }.associateBy { it.id } }
        fun of(id: String) = all[id]
        val ids get() = all.keys
        /** Feet: near and far, from the middle of the floor. */
        private val FEET = mapOf("n" to floatArrayOf(5f, 0f, -5f, 0f), "a" to floatArrayOf(11f, 0f, -11f, 0f), "w" to floatArrayOf(20f, 0f, -20f, 0f), "k" to floatArrayOf(9f, -23f, -4f, 0f), "K" to floatArrayOf(4f, 0f, -9f, -23f), "x" to floatArrayOf(-9f, 1f, -2f, -2f), "X" to floatArrayOf(2f, -2f, 9f, 1f),
            "s" to floatArrayOf(19f, 0f, -4f, 0f), "S" to floatArrayOf(4f, 0f, -19f, 0f), "t" to floatArrayOf(11f, 2f, -4f, 0f), "f" to floatArrayOf(21f, -15f, -4f, 0f), "F" to floatArrayOf(4f, 0f, -21f, -15f), "b" to floatArrayOf(9f, -6f, -4f, 0f), "B" to floatArrayOf(4f, 0f, -9f, -6f))
        /** Hands, from their own shoulder: how far out and how far down. */
        private val HANDS = mapOf("up" to (1f to -26f), "vup" to (13f to -23f), "side" to (26f to -2f), "w" to (13f to -12f), "low" to (13f to 21f), "down" to (3f to 25f), "hip" to (-1f to 23f), "chest" to (-3f to 11f), "clap" to (-5.5f to 9f), "top" to (-5f to -25f), "ear" to (1f to -9f), "eye" to (-3f to -10f),
            "roll1" to (-3f to 5f), "roll2" to (-3f to 15f), "cross" to (-15f to 12f), "push" to (5f to 3f), "bulb" to (8f to -20f), "dog" to (14f to 14f), "back" to (-4f to 19f), "pot" to (-3f to -21f), "flow" to (21f to -14f), "sweep" to (21f to 12f), "over" to (-13f to -22f), "punch" to (3f to -25f), "high" to (3f to -14f), "lowst" to (3f to 14f), "topst" to (1f to -20f))
        private const val GYM = """
squat;;50 52 50 26 60 48 48 92/38 72 52 50 78 48 48 92
dbsquat;;50 52 50 26 50 53 48 92/38 72 50 49 50 76 48 92
goblet;;50 52 50 26 57 38 48 92/38 72 50 49 58 60 48 92
bbsquat;back;50 52 50 26 46 27 48 92/38 72 54 51 50 51 48 92
jumpsquat;t:700;38 72 52 50 66 66 48 92/50 44 50 18 44 43 50 86
pistol;;50 52 50 26 72 36 48 92 72 36 66 86/38 73 53 52 79 52 48 92 79 52 78 80
sitstand;box:16,40,73;34 70 36 44 52 62 52 92/48 52 49 26 56 50 52 92
wallsit;wall:30 t:3000;36 72 36 46 50 66 56 92/36 72 36 45.5 50 66 56 92
legpress;pad:12,56,30,82;34 76 17 56 36 74 56 57/34 76 17 56 36 74 66 53
hinge;;50 52 50 26 52 53 50 92/38 54 60 40 59 67 50 92
deadlift;;50 52 50 26 52 53 50 92/36 66 56 49 56 76 50 92
goodm;;50 52 50 26 44 22 50 92/38 54 61 42 58 34 50 92
sldl;;50 52 50 26 50 53 50 92 50 53 48 92/49 53 73 43 72 70 50 92 72 70 11 50
swing;t:800;38 56 59 41 46 64 50 92/50 52 48 26 74 32 50 92
pullthrough;line:4,88;37 57 58 42 42 63 50 92/50 52 49 26 52 52 50 92
backext;pad:40,64,54,60;46 58 66 74 60 62 16 80/46 58 71 50 64 58 16 80
splitsquat;;38 58 38 32 40 58 60 92 40 58 12 88/42 71 42 45 44 71 60 92 44 71 12 88
lunge;;56 52 56 26 57 53 60 92 57 53 54 92/44 71 44 45 45 72 60 92 45 72 12 88
lungegob;;56 52 56 26 63 38 60 92 63 38 54 92/44 71 44 45 52 56 60 92 52 56 12 88
lungebar;back;56 52 56 26 52 27 60 92 52 27 54 92/44 71 44 45 40 46 60 92 40 46 12 88
bulgarian;box:2,18,74;44 55 45 29 46 56 56 92 46 56 12 72/40 72 44 46 45 73 56 92 45 73 12 72
stepup;box:52,84,82;44 54 47 28 46 55 60 82 46 55 42 92/61 43 61 17 61 44 62 82 61 44 56 78
sidelunge;mir;50 52 50 26 52 40 45 92 48 40 55 92/62 69 59 43 62 57 76 92 56 57 27 89
bridge;hd:-11,0;48 88 22 88 48 91 68 92/47 75 24 88 50 91 68 92
bridgeload;hd:-11,0 hip;48 87 22 88 44 80 68 92/47 74 24 88 45 68 68 92
slbridge;hd:-11,0;48 88 22 88 48 91 68 92 48 91 84 78/47 75 24 88 50 91 68 92 50 91 82 58
hipthrust;pad:10,74,28,74 hd:-10,-5 hip;42 87 24 68 40 81 66 92/50 69 24 68 48 64 66 92
donkey;hd:10,-3;40 70 66 66 66 92 21 90/40 70 66 66 66 92 20 50 66 92 21 90
bandwalk;mir;50 55 50 29 52 44 44 92 48 44 56 92/50 57 50 31 52 46 32 92 48 46 68 92
cabkick;pad:78,44,78,44 strap:96,90;48 52 54 27 76 42 50 92 76 42 48 92/48 53 57 29 76 42 24 82 76 42 48 92
slidecurl;hd:-11,0;47 76 24 88 50 91 66 92/50 85 24 88 50 91 86 92
bandlegcurl;pad:78,40,78,40 strap:92,90;50 52 52 26 76 40 50 92 76 40 48 92/50 52 52 26 76 40 32 74 76 40 48 92
legcurl;pad:12,70,60,70;40 64 66 64 72 80 1 66/40 64 66 64 72 80 22 45
legext;pad:24,70,46,70;34 64 31 38 36 63 54 84/34 64 31 38 36 63 72 60
calf;toe:57,92;50 52 50 26 51 53 50 91/50 46 50 20 51 47 50 85
pushup;hd:9,-5;50 74 75 65 76 92 12 88/52 84 77 81 76 92 12 88
kneepush;hd:9,-5;49 79 72 66 74 92 16 80/51 86 75 80 74 92 16 80
pushinc;box:70,96,60 hd:7,-8;43 60 60 41 78 60 16 90/48 66 69 50 78 60 16 90
pushdec;box:2,20,68 hd:9,-2;54 66 79 66 80 92 14 66/53 73 78 80 80 92 14 66
dand;hd:8,2 t:1100;46 60 64 78 86 92 20 92/52 82 77 82 80 92 14 88/48 84 68 67 80 92 10 88 4
planktap;hd:9,-5 t:900;50 75 75 66 76 92 12 88 76 92 12 88/50 75 75 66 76 92 12 88 68 70 12 88
climber;hd:9,-5 t:420;50 72 75 65 76 92 12 88 76 92 46 86/50 72 75 65 76 92 46 86 76 92 12 88
plank;hd:9,-4 t:2600;47 81 72 75 86 90 8 90/47 80 72 74.5 86 90 8 90
sideplank;hd:9,-6 t:2000;44 80 70 72 80 90 6 90 66 45 6 90/46 75 70 68 80 90 6 90 72 41 6 90
bench;pad:12,71,58,71 hd:-11,0;52 65 26 65 30 55 72 92/52 65 26 65 27 38 72 92
floor;hd:-11,0;52 88 26 88 30 78 72 92/52 88 26 88 27 61 72 92
pressinc;pad:22,48,46,76;46 70 29 50 38 42 68 92/46 70 29 50 38 25 68 92
chestm;pad:24,38,30,72;36 70 34 44 44 48 56 92/36 70 34 44 61 45 56 92
cabpress;line:4,30;48 52 50 26 58 34 60 92 58 34 38 92/50 52 52 26 79 28 60 92 79 28 38 92
flybench;mir pad:44,74,56,74 hd:0,-11;50 72 50 64 72 56 62 92 28 56 38 92/50 72 50 64 54 39 62 92 46 39 38 92
flyfloor;mir hd:0,-11;50 90 50 82 74 80 80 92 26 80 20 92/50 90 50 82 54 57 80 92 46 57 20 92
fly;mir;50 52 50 26 76 28 56 92 24 28 44 92/50 52 50 26 54 46 56 92 46 46 44 92
bardip;pad:40,56,62,56;50 54 52 28 52 54 36 88/48 68 54 43 52 54 30 90
pike;;46 59 64 77 86 92 24 92/50 61 69 80 86 92 24 92
handstand;wall:64 hd:3,11 t:2600;54 39 52 65 53 92 60 1/54 38.6 52 64.6 53 92 60 1
ohp;;50 52 50 26 56 24 50 92/50 52 50 26 51 -1 50 92
shoulderm;pad:26,40,26,74 one;36 72 34 46 42 42 56 92/36 72 34 46 36 19 56 92
armcircle;mir t:500;50 52 50 26 76 22 56 92 24 22 44 92/50 52 50 26 75 31 56 92 25 31 44 92
latraise;mir;50 52 50 26 58 52 56 92 42 52 44 92/50 52 50 26 76 28 56 92 24 28 44 92
yraise;hd:10,-1;40 88 66 88 92 90 2 90/40 88 66 87 90 76 2 90
rearfly;;36 54 60 43 60 70 48 92 58 70 48 92/36 54 60 43 38 30 48 92 84 34 48 92
facepull;e- line:98,22;50 52 50 26 77 26 50 92/50 52 49 26 60 22 50 92
pullapart;mir span;50 52 50 26 60 40 56 92 40 40 44 92/50 52 50 26 76 30 56 92 24 30 44 92
row;;36 54 60 42 60 69 48 92/36 54 60 42 50 52 48 92
dbrow;box:66,96,62;36 54 60 44 60 71 48 92 78 64 40 92/36 54 60 44 48 54 48 92 78 64 40 92
supprow;pad:34,68,62,52;36 62 59 48 60 75 22 92/36 62 59 48 50 56 22 92
seatrow;line:98,64;36 78 37 52 62 60 72 84/36 78 34 52 44 64 72 84
superman;hd:10,-3;40 88 66 88 92 90 2 90/40 88 65 82 88 70 3 80 3
invrow;up bar:68,40 hd:8,-6;45 78 69 67 68 40 5 90/39 67 61 53 68 40 5 90
snowangel;hd:10,-1;40 88 66 87 92 84 2 90/40 88 66 85 42 78 2 90
pullup;bar:53,6 one;50 60 50 33 53 6 42 92/50 43 50 17 53 6 40 76
pulldown;pad:32,76,50,76 line:56,-2 one;42 70 40 44 50 19 60 92/42 70 39 44 48 40 60 92
pullover;hd:-11,0;52 88 26 88 27 61 72 92/52 88 26 88 2 78 72 92
strpull;line:98,4;44 53 52 28 76 17 48 92/44 53 52 28 57 54 48 92
curl;;50 52 50 26 52 53 50 92/50 52 50 26 59 32 50 92
inclcurl;pad:26,46,44,76;44 70 32 47 32 74 66 92/44 70 32 47 42 52 66 92
chairdip;box:10,33,64;38 62 36 36 31 63 70 90/42 77 38 51 31 63 70 90
ohext;;50 52 50 26 42 18 50 92/50 52 50 26 51 -1 50 92
kick;;36 54 60 42 48 58 48 92/36 54 60 42 34 48 48 92
skull;pad:12,71,58,71 hd:-11,0;52 65 26 65 14 48 72 92/52 65 26 65 26 38 72 92
pushdown;line:64,-2;50 52 50 26 63 38 50 92/50 52 50 26 57 52 50 92
crunch;;48 87 22 88 14 80 68 92/48 87 27 73 18 67 68 92 -2
deadbug;hd:-11,0;52 88 26 88 27 61 72 68 27 61 72 68/52 88 26 88 27 61 90 82 1 80 72 68
legraise;hd:-11,0;50 88 24 88 49 91 88 80/50 88 24 88 49 91 58 49
hollow;hd:-9,-6 t:2600;50 88 25 81 1 71 88 76/50 88 25 80 1 69 88 74
hangraise;bar:52,4 one;50 58 50 31 52 4 47 92/47 58 50 31 52 4 66 66
wheelroll;hd:9,-3;36 67 58 53 62 80 15 90/50 78 76 73 98 86 15 90
cabcrunch;line:62,-2 hd:8,-8;38 70 44 45 52 34 20 90/38 70 58 57 60 47 20 90 -4
birddog;hd:10,-3;40 70 66 66 66 92 21 90/40 70 66 66 66 92 3 64 92 60 21 90
twist;t:900;42 84 31 60 54 66 70 86/42 84 32 60 44 82 70 86
bicycle;hd:-9,-6 t:800;50 86 26 77 17 72 88 80 17 72 58 66/50 86 26 76 17 71 58 66 17 71 88 80
walk;t:620;50 52 50 26 51 53 62 91 51 53 37 90/50 52 50 26 51 53 37 90 51 53 62 91
pallof;;50 52 50 26 60 37 56 92 60 37 44 92/50 52 50 26 77 30 56 92 77 30 44 92
highknees;t:380;50 52 51 26 42 48 50 92 64 34 66 74/50 52 51 26 64 34 66 74 42 48 50 92
jacks;mir t:420;50 52 50 26 60 50 53 92 40 50 47 92/50 53 50 27 62 3 68 90 38 3 32 90
shadowbox;t:300;48 53 50 27 58 32 60 92 77 28 36 92/50 53 52 27 79 28 60 92 60 32 36 92
skater;mir t:520;62 56 56 32 66 54 66 92 36 46 34 82/38 56 44 32 64 46 66 82 34 54 34 92
burpee;t:520;50 52 50 26 52 0 50 92/36 76 56 60 64 86 44 92/50 74 75 65 76 92 12 88
rope;t:260;50 53 50 27 60 50 50 92/50 47 50 21 60 45 51 85
treadwalk;pad:16,95,90,82 t:560;50 46 53 20 62 42 66 86 46 44 34 91/50 46 53 20 46 44 34 91 62 42 66 86
treadrun;pad:12,92,90,92 t:300;50 50 55 25 42 46 68 82 68 38 30 74/50 50 55 25 68 38 30 74 42 46 68 82
bike;pad:26,54,40,54 bar:58,78 t:420;34 50 49 29 72 42 58 87 72 42 58 69/34 50 49 29 72 42 58 69 72 42 58 87
cross;t:520;50 51 51 25 74 34 64 88 62 38 36 88/50 51 51 25 62 38 36 88 74 34 64 88
catcow;hd:9,2 t:1900;38 70 63 67 65 92 20 90 7/38 70 63 67 65 92 20 90 -4
child;hd:10,3 t:2600;30 78 54 85 80 91 20 91 3/30 78 54 86.5 80 91 20 91 3
hipflexor;t:2200;42 70 42 44 52 66 62 92 52 66 16 90/47 71 46 45 56 67 62 92 56 67 16 90
fold;t:2200;28 86 34 61 56 76 68 86/28 86 50 73 70 84 68 86 3
doorway;wall:66 t:2200;46 52 48 26 64 12 46 92/50 52 54 27 64 10 42 92
cobra;hd:5,-9 t:2200;40 88 64 82 72 91 2 90 2/40 88 61 71 68 91 2 90 5
downdog;t:2400;46 59 64 77 86 92 24 92/46 57.5 64 76 86 92 24 92
thread;hd:9,4 t:2200;38 70 63 68 64 92 20 90 64 92 20 90/38 70 62 78 82 90 20 90 40 90 20 90
worldstretch;t:2000;40 71 62 58 66 84 72 92 70 84 4 90/40 71 62 58 66 84 72 92 64 31 4 90
surya;t:1100;50 52 50 26 52 0 50 92/42 54 60 72 56 90 50 92/50 74 75 65 76 92 12 88/40 87 61 71 68 91 2 90 5/46 59 64 77 86 92 24 92
wallpush;wall:74;42 53.6 51 29 72 36 28 91/47 56 60 33 72 36 28 91
palmpress;wide t:2200;50 52 50 26 54 41 56 92 46 41 44 92/50 52 50 26 51 40 56 92 49 40 44 92
wallslide;wide t:1700;50 52 50 26 71 17 56 92 29 17 44 92/50 52 50 26 63 1 56 92 37 1 44 92
standw;wide t:1500;50 52 50 26 66 4 56 92 34 4 44 92/50 52 50 26 72 18 56 92 28 18 44 92
frontraise;;50 52 50 26 52 53 50 92/50 52 50 26 76 27 50 92
seatext;box:16,40,73;34 70 34 44 40 69 53 92 40 69 52 92/34 70 34 44 40 69 73 72 40 69 52 92
standcurl;box:66,88,46;50 52 50 26 67 45 49 92 67 45 50 92/50 52 50 26 67 45 33 73 67 45 50 92
sidelegs;wide box:12,30,48;50 52 50 26 54 50 54 92 28 46 47 92/49 52 49 26 54 50 80 81 28 46 47 92
backkick;wall:78;50 52 52 26 75 36 50 92 75 36 50 92/50 52 56 27 75 36 25 82 75 36 50 92
wallplank;wall:74 t:2600;41 54 51 30 71 20 26 91/41.5 54.3 51.5 30.5 71 20 26 91
kneelift;box:16,40,73;34 70 35 44 32 70 53 92 32 70 52 92/34 70 35 44 32 70 55 76 32 70 52 92
standside;wide t:1200;50 52 50 26 57 11 56 92 41 49 44 92/49 52 57 28 63 14 67 71 37 45 45 92
chairmarch;box:16,40,73 t:480;34 70 35 44 58 52 55 76 38 68 52 92/34 70 35 44 38 68 52 92 58 52 55 76
onelegstand;wall:72 t:2200;50 52 50 26 69 38 50 92 52 53 48 92/50 52 50 26 69 38 50 92 52 53 58 76
calfstretch;wall:78 t:2200;48 54 54 29 75 40 62 92 75 40 30 90/52 56 60 31 75 40 62 92 75 40 30 90
sidelift;hd:10,-5 t:1600;44 86 69 85 60 91 5 88 86 90 5 91/44 86 69 85 60 91 10 65 86 90 5 91
clam;hd:10,-5 t:1500;44 86 69 85 60 91 16 88 86 90 16 91 k0 K0/44 86 69 85 60 91 16 88 86 90 16 91 k1 K0
squeeze;hd:-11,0 t:2400;50 88 24 88 50 91 89 90/50 86 24 88 50 91 89 90
pronelift;hd:10,-2 t:1700;40 88 66 88 80 91 1 90 80 91 1 90/40 88 66 88 80 91 4 72 80 91 1 90
slr;hd:-11,0 t:1800;50 88 24 88 50 91 89 90 50 91 66 92/50 88 24 88 50 91 85 70 50 91 66 92
quadset;t:2000;28 87 25 61 19 87 62 90 19 87 67 89/28 87 25 61 19 87 67.5 89 19 87 67 89
seatcalf;box:16,40,73 toe:60,92 t:1300;34 70 34 44 45 68 53 91 45 68 53 91/34 70 34 44 45 65 55 84 45 65 55 84
toeraise;wall:36 toe:62,92 toe2:60,85 t:1300;43 53 41 27 44 53 55 91/43 53 41 27 44 53 55 91
seatbox;box:16,40,73 t:320;34 70 36 44 44 50 53 92 61 45 52 92/34 70 37 44 63 45 53 92 45 50 52 92
"""
        private const val YOGA = """
yneck;wide t:2000;50 52 50 26 58 51 56 92 42 51 44 92 @7,-9/50 52 50 26 58 51 56 92 42 51 44 92 @-7,-9
yshoulder;wide t:1000;50 52 50 26 59 25 56 92 41 25 44 92/50 52 50 26 54 23 56 92 46 23 44 92
ysidebend;wide t:1900;50 52 60 28 70 5 56 92 67 5 44 92/50 52 50 26 51 1 56 92 49 1 44 92/50 52 40 28 33 5 56 92 30 5 44 92
ytwiststand;wide t:1500;50 52 51 26 82 29 58 92 63 33 42 92 @4,-11/50 52 49 26 37 33 58 92 18 29 42 92 @-4,-11
yhalfsquat;t:1700;50 52 50 26 77 28 48 92/42 64 51 40 77 42 48 92
ybutterfly;wide t:900;50 81 50 58 55 83 57 90 45 83 43 90/50 81 50 58 54 83 51 90 46 83 49 90
ytada;wide t:2200;50 52 50 26 58 51 54 92 42 51 46 92/50 48 50 22 51 -3 54 88 49 -3 46 88
yfoldstand;t:2400;50 52 50 26 52 0 50 92 @0,-11/46 52 63 72 60 90 50 92 @5,10
yhalfwheel;t:2400;50 52 50 26 46 50 50 92 @0,-11/54 53 44 29 48 52 50 92 -4 @-8,-7
ytriangle;wide t:2400;50 55 50 29 82 29 70 92 18 29 30 92/47 57 70 45 72 77 71 92 68 13 29 91
ywar1;t:2400;50 52 50 26 52 53 52 92 52 53 48 92/46 66 47 40 49 14 66 92 49 14 16 92
ywar2;wide t:2400;50 57 50 31 81 31 73 91 19 31 27 92/50 66 50 40 82 40 73 91 18 40 16 92
yangle;wide t:2400;50 66 50 40 82 40 73 91 18 40 16 92/48 66 69 51 72 69 73 91 87 31 16 92
ychairpose;t:2200;50 52 50 26 52 53 48 92/38 68 48 44 60 20 48 92
ygoddess;wide t:2200;50 55 50 29 81 29 72 92 19 29 28 92/50 67 50 41 70 27 73 91 30 27 27 91
ywidefold;wide t:2400;50 55 50 29 57 53 71 92 43 53 29 92 @0,-12/50 55 50 79 60 92 71 92 40 92 29 92 @0,11
ylowlunge;t:2400;42 70 53 47 60 71 66 92 60 71 14 90/46 72 45 46 42 20 66 92 42 20 14 90 -2
ygarland;wide t:2200;50 60 50 34 51 45 64 92 49 45 36 92/50 80 50 54 51 65 62 92 49 65 38 92
ytree;wide t:2400;50 52 50 26 51 37 54 92 49 37 46 92/50 52 50 26 51 1 50 73 49 1 48 92
ywalltree;wide wall:80 t:2400;50 52 50 26 77 33 54 92 42 51 46 92/50 52 50 26 77 33 50 80 41 49 48 92
ywar3;t:2400;48 53 60 30 82 16 46 92 82 16 30 88/44 53 69 47 95 43 46 92 95 43 5 47
yeagle;wide t:2400;50 54 50 28 58 53 55 92 42 53 45 92/50 60 50 34 48 16 43 86 52 16 50 92 e-1 E1
ydancer;t:2400;48 52 48 26 38 50 46 92 74 24 40 74/46 53 58 30 34 36 46 92 82 18 33 36
yhalfmoon;wide box:73,91,78 t:2400;50 52 68 34 80 58 56 92 58 10 28 86/54 50 79 46 80 79 56 92 78 13 14 43
ycrow;t:2400;40 80 56 60 60 86 46 92/38 62 60 72 60 92 28 74 @9,-3
yseat;wide t:3200;50 80 50 54 67 78 49 88 33 78 51 88/50 80 50 52.5 67 78 49 88 33 78 51 88
yanulom;wide t:3200;50 80 50 54 53 45 49 88 33 78 51 88/50 80 50 52.5 53 43.5 49 88 33 78 51 88
ybhramari;wide t:3200;50 80 50 54 59 42 49 88 41 42 51 88/50 80 50 52.5 59 40.5 49 88 41 40.5 51 88
ybhastrika;wide t:900;50 80 50 54 62 48 49 88 38 48 51 88/50 80 50 54 62 29 49 88 38 29 51 88
ykapal;wide t:450;50 80 50 54 67 78 49 88 33 78 51 88/50 80 50 55.5 67 78 49 88 33 78 51 88 @0,-11
ybelly;wide t:3200;50 80 50 54 51 72 49 88 49 60 51 88/50 80 50 52.5 53 71 49 88 47 59 51 88
ystaff;t:2400;30 86 25 61 36 84 70 88 3/30 86 30 60 35 85 70 88
yvajra;t:2600 toe:28,92;38 78 36 52 50 74 34 90 2/38 78 38 52 51 75 34 90
yheadknee;t:2400;28 86 28 60 50 72 68 88 50 72 46 90 K-.3/28 86 50 73 70 84 68 88 70 84 46 90 3 K-.3
ycowface;wide t:2400;50 82 50 56 67 78 34 91 33 78 66 91 k0 K0/50 82 50 56 52 51 34 91 48 64 66 91 k0 K0
ywideseat;wide t:2400;50 84 50 58 60 82 91 90 40 82 9 90 k0 K0/50 84 50 67 63 90 91 90 37 90 9 90 k0 K0
yboat;t:2200;42 86 28 64 52 72 66 92/44 84 28 63 54 63 74 58
ycamel;t:2400 toe:26,92;50 71 50 45 50 70 30 91 @0,-11/54 73 34 60 31 87 32 91 -5 @-9,-2
yhalfcamel;t:2400 toe:26,92;50 71 50 45 50 70 30 91 @0,-11/53 71 42 48 48 69 31 91 -4 @-8,-7
yfrog;wide t:2400;50 80 50 54 67 78 51 90 33 78 49 90/50 80 50 54 46 50 51 90 54 50 49 90
ytwist;t:2400;30 86 30 60 48 72 70 89 48 72 50 92/30 86 31 60 19 82 70 89 49 72 50 92 @-4,-11
yfishtwist;t:2400;30 86 30 60 48 70 14 91 48 70 46 92 k-.3/30 86 31 60 19 82 14 91 49 70 46 92 k-.3 @-4,-11
ychairtwist;box:16,40,73 pad:17,46,17,74 t:2200;34 70 35 44 52 66 53 92 52 66 52 92/34 70 35 44 19 60 53 92 48 64 52 92 @-4,-11
ysupinetwist;top t:2600;50 56 50 30 82 30 60 84 18 30 40 84/50 56 50 30 82 30 67 82 18 30 62 86 K-1 @-5,-11
ycroc;t:3000 hd:10,-3;40 88 66 87 78 90 2 90 e0 E0/40 88 66 86 78 90 2 90 e0 E0
ysphinx;t:2600 hd:4,-11;40 88 65 84 80 91 2 90/40 88 62 75 77 91 2 90 -3
ylocust;hd:9,-5 t:2200;40 88 66 88 44 91 2 90/40 88 65 80 40 82 4 76 -3
ybow;hd:6,-9 t:2200;44 88 69 84 42 84 20 72/44 86 62 68 36 63 35 63 -5
yplank;hd:9,-5 t:2800;50 74 75 65 76 92 12 88/50 73.5 75 64.5 76 92 12 88
ypuppy;hd:9,4 t:2600;38 70 60 62 66 88 20 90/38 70 60 81 85 91 20 90 -2
ywind;hd:-11,0 t:2200;50 88 24 88 50 91 89 90/50 88 24 88 39 70 54 66
yonewind;hd:-11,0 t:2200;50 88 24 88 50 91 89 90 50 91 89 90/50 88 24 88 39 70 54 66 39 70 89 90
yraisedlegs;hd:-11,0 t:2200;50 88 24 88 50 91 89 90/50 88 24 88 50 91 84 68
yoneleg;hd:-11,0 t:2200;50 88 24 88 50 91 89 90 50 91 89 90/50 88 24 88 50 91 54 49 50 91 89 90
yhalfplough;hd:-11,0 t:2200;50 88 24 88 50 91 89 90/50 88 24 88 50 91 52 48.5
yfish;t:2400;50 88 24 88 48 91 89 90 @-11,0/50 88 27 79 48 91 89 90 -5 @-8,7
yhappybaby;hd:-11,0 t:2200;50 88 24 88 46 74 58 66/50 86 24 88 42 68 41 67
yfigure4;hd:-11,0 t:2200;50 88 24 88 50 91 68 92 50 91 66 92/50 88 24 88 47 76 64 71 47 76 66 92 k-.4
ylegstretch;hd:-11,0 t:2200;50 88 24 88 50 91 68 92 50 91 89 90/50 88 24 88 39 66 45 49 39 66 89 90
ycycle;hd:-11,0 t:700;50 88 24 88 50 91 80 64 50 91 58 64/50 88 24 88 50 91 58 64 50 91 80 64
ylegswall;wall:64 hd:-11,0 t:2600;50 88 24 88 50 91 60 68/56 88 30 88 52 91 58 48.5
yshoulderstand;t:2600 hd:-11,0;50 86 26 89 48 91 40 47/44 64 40 90 45 76 46 24.5
yplough;t:2600 hd:-11,0;44 64 40 90 45 76 46 24.5/48 63 44 88 68 91 14 85
ylyingbutterfly;top t:3000;50 60 50 34 72 48 52 82 28 48 48 82/50 60 50 33 73 47 51 81 27 47 49 81
yrest;top t:3200;50 54 50 28 68 48 60 93 32 48 40 93/50 54 50 27 68.5 47 60 93 31.5 47 40 93
yside;hd:10,-4 t:3200;44 86 69 86 82 90 20 88 84 91 20 91 k0 K0/44 86 69 85 82 90 20 88 84 91 20 91 k0 K0
ychseat;box:16,40,73 t:3200;34 70 34 45 50 68 52 92/34 70 34 43.5 50 68 52 92
ychtada;box:16,40,73 t:2200;34 70 35 44 50 68 52 92/34 70 35 44 38 18 52 92
ychcat;box:16,40,73 t:1900;34 70 38 45 50 67 52 92 -4 @4,-11/34 70 34 47 50 67 52 92 6 @7,-8
ychside;wide box:36,64,70 t:1900;50 67 59 43 68 20 66 92 66 20 34 92/50 67 50 41 51 16 66 92 49 16 34 92/50 67 41 43 34 20 66 92 32 20 34 92
ychfold;box:16,40,73 t:2200;34 70 36 44 50 68 52 92/34 70 55 56 62 80 52 92 3
ychhip;box:16,40,73 t:2200;34 70 34 44 50 68 54 69 50 68 52 92 k-.4/34 70 45 47 56 68 54 69 56 68 52 92 k-.4
ychtree;box:68,92,68 pad:68,46,68,92 t:2400;50 52 50 26 67 44 50 92 52 53 48 92/50 52 50 26 67 44 50 92 52 53 53 78
ychdog;box:76,98,70 t:2400;48 53 58 29 80 44 44 92/40 54 63 66 84 71 44 92
ychwarrior;box:16,40,73 t:2400;34 70 35 44 50 68 52 92 50 68 52 92/34 70 35 44 38 18 53 92 38 18 4 92 K-1
sun;t:1300;50 52 50 26 60 37 50 92 @0,-11/53 52 47 27 40 1 50 92 -2 @-3,-11/46 52 63 72 60 90 50 92 @5,10/38 74 60 66 62 92 4 90 62 92 56 92 @7,-9/50 74 75 65 76 92 12 88 @9,-5/46 72 66 85 68 92 18 90 @10,0/40 88 61 71 68 91 2 90 -4 @5,-10/46 59 64 77 86 92 24 92 @5,9/38 74 60 66 62 92 56 92 62 92 4 90 @7,-9/46 52 63 72 60 90 50 92 @5,10/53 52 47 27 40 1 50 92 -2 @-3,-11/50 52 50 26 52 53 50 92 @0,-11
halfsun;t:1300;50 52 50 26 60 37 50 92 @0,-11/52 52 48 27 43 1 50 92 -1 @-2,-11/46 52 63 72 60 90 50 92 @5,10/40 54 65 47 58 70 48 92 @11,-3/46 52 63 72 60 90 50 92 @5,10/52 52 48 27 43 1 50 92 -1 @-2,-11/50 52 50 26 52 53 50 92 @0,-11
ychsun;box:16,40,73 t:1300;34 70 35 44 45 56 52 92 @0,-11/34 70 34 44 36 18 52 92 @0,-11/34 70 55 56 62 80 52 92 3 @9,5/34 70 34 44 46 60 50 68 46 60 52 92 @2,-11/34 70 34 44 36 18 52 92 @0,-11/34 70 55 56 62 80 52 92 3 @9,5/34 70 34 44 46 60 52 92 46 60 50 68 @2,-11/34 70 35 44 45 56 52 92 @0,-11
moon;wide t:1300;50 52 50 26 51 1 55 92 49 1 45 92/50 52 60 28 70 5 55 92 67 5 45 92/50 52 40 28 33 5 55 92 30 5 45 92/50 67 50 41 70 27 73 91 30 27 27 91/50 55 50 29 82 29 71 92 18 29 29 92/47 57 70 45 72 77 71 92 68 13 29 91/53 57 30 45 32 13 71 91 28 77 29 92/50 67 50 41 70 27 73 91 30 27 27 91/50 52 50 26 51 37 55 92 49 37 45 92
"""
        private const val DANCE = """
d.march;both;0 chest low k
d.step;both;0 sweep sweep a/R clap clap n
d.roll;b:2;0 down down a/z hip hip a
d.reach;both;r up hip a/d hip hip a
d.heel;both;0 push push t/d hip hip n
d.hips;;r hip hip a/d hip hip a/l hip hip a/0 hip hip a
d.sway;b:2;r side low a/l low side a
d.breath;b:4;0 down down a/0 side side a/0 top top a/0 side side a
d.side;b:4 both;b hip over a/0 hip hip a
d.chest;b:4;0 side side a/d clap clap a
d.shake;b:.5;l low sweep a/r sweep low a
d.thumka;both;r hip vup a/0 hip w a/r hip vup a/d hip w a
d.bulb;both;b bulb dog a/0 w dog a/b bulb dog a/d w dog a
d.latka;b:.5;dl w w a/dr w w a
d.hero;both;0 cross side a/R vup vup n
d.nazar;both;l eye hip a/r flow hip a
d.dhak;;d chest chest a/0 back back a
d.naagin;;dr top top a/dl top top a/Dr top top w/Dl top top w
d.matka;both;r pot hip n/0 pot hip n
d.taal;both;R sweep sweep X/R clap clap n
d.bahein;;0 chest chest n/0 flow flow a/r flow flow a/l flow flow a
d.hook;both;0 roll1 roll2 k/d roll2 roll1 a
d.dhoom;;D chest chest a/h vup vup w/D chest chest a/h top top n
d.dhamaal;both;0 vup vup k/d w w a
d.dhamaalj;both;h vup vup k/d w w a
d.phuman;;z vup vup a/d bulb bulb a
d.chaal;both;0 side w f/d w side a
d.jhummar;b:2 both;r vup side s/d w side a
d.chaffa;both;Db clap clap w/0 side side a
d.mirza;both;b vup chest k/d side chest a
d.faslan;b:2 both;b flow over a/d low low a
d.morni;both;d back back a/0 flow flow k
d.luddi;both;0 ear back f/d ear back a
d.punjab;both;h vup vup k/D hip hip w
d.betaali;both;R sweep sweep a/Db clap clap X
d.trantaali;both;Dl clap clap a/0 clap clap a/r top top n/0 side side a
d.dodhiyu;both;b vup low s/0 clap clap n/a low vup S/b flow low k
d.hinch;both;b sweep sweep f/d clap clap a
d.popat;both;0 bulb bulb k/R clap clap n
d.garba;both;R flow low X/R low flow a
d.fudardi;z;0 side side a/0 cross cross x/0 side side a/0 cross cross X
d.dandiya;stick both;b high high a/a high high a/0 lowst lowst k/0 topst topst a
d.raas;stick both;b flow over s/d lowst lowst a
d.raaslow;stick;D lowst lowst w/0 topst topst n
d.merengue;;r roll1 roll2 n/l roll2 roll1 n
d.salsa;both;r w chest b/0 chest w n
d.cumbia;both;b flow chest B/d chest chest a
d.reggae;both;Dr push chest w/d chest push w
d.chacha;both;r chest w x/0 w chest n/r chest w a/0 w chest n
d.mambo;both;b sweep chest x/d chest chest a
d.grape;both;0 side side a/R hip hip X/R side side a/R clap clap n
d.vstep;;b vup hip s/0 vup vup w/a hip vup S/0 hip hip n
d.box;;0 push push x/R chest chest a/0 low low a/L chest chest n
d.knee;both;b vup vup S/0 chest chest k
d.kick;both;0 chest punch f/d chest chest a
d.squat;b:2;D chest chest w/0 up up w
d.twist;;dr cross sweep a/dl sweep cross a
d.jack;both;0 vup down s/d down down n
d.jumpjack;;h vup vup w/0 down down n
"""
    }
}
