package cvapps.startrack.body

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * How one exercise goes, as it is written in the lists: name;what else;poses;muscles;words.
 * The poses are parted by a slash, see [Pose]. A pose starts from the first one and says what is different; it can also start from the one before (^), from nothing (!), or from one of the [SHARED] ones (@name).
 * What else there is: t: the seconds to get to the second pose, to stay there, to get to the next and so on, back to the first at the end. flow for moves that never stop. cam: from where to look, 0 is the front and 90 its left. lower says that the first way is the easy one, the work comes on the way back.
 * both does the other side next. bare is without shoes. in says that the lungs fill on the way to the second pose, go that it is not held in a class but goes on. Everything else is something in the room or in the hands, see [things].
 * Muscles: the ones that do the work, then after - the ones that help, and after ~ the ones that are stretched. A . and l or r is for one side.
 * A name with < after it takes everything from another one and adds to it: its words go to every pose, or to one when they are parted by slashes too.
 */
class Move private constructor(val id: String, val flags: Map<String, FloatArray>, val poses: List<String>, private val muscleText: String, val words: List<String>) {
    val dance = id.startsWith("d."); private val calm = id.startsWith("y."); val flow = "flow" in flags; val lower = "lower" in flags; val both = "both" in flags; val bare = "bare" in flags; val slide = "slide" in flags
    /** Whether the lungs fill on the way to the second pose, and whether it goes on moving in a class instead of being held. */
    val filling = "in" in flags; val going = flow || "go" in flags
    val cam get() = flags["cam"]?.getOrNull(0) ?: 35f; val high get() = flags["cam"]?.getOrNull(1) ?: 9f
    fun nums(k: String) = flags[k]
    /** Which pose is on the picture in a list: the one that is held longest in yoga, else the second. */
    val pic = flags["pic"]?.getOrNull(0)?.toInt() ?: if (dance || flow || poses.size == 1) 1 else if (calm) poses.size else 2
    /** Beats one pose of a dance step takes, and beats until it starts over. */
    val beats = flags["b"]?.getOrNull(0) ?: 1f
    /** For every pose, the first one too: the seconds to get there and to stay. */
    val times: FloatArray = FloatArray(poses.size * 2).also { a -> val t = flags["t"]; val n = poses.size; for (i in 0 until n) { val k = ((i + n - 1) % n) * 2; val one = t != null && t.size <= 2 && n > 1; a[i * 2] = if (n == 1) 0f else if (t == null) (if (calm) (if (i == 0) 2.8f else 3.2f) else if (i == 1) 2f else 1.7f) else if (one) t[0] else t.getOrElse(k) { t[0] }; a[i * 2 + 1] = if (flow) 0f else if (t == null) (if (calm) (if (i == 0) .9f else if (i == n - 1) 4.6f else .4f) else .5f) else if (one) t.getOrElse(1) { .3f } else t.getOrElse(k + 1) { .3f } } }
    /** How the way to each pose speeds up and slows down: s soft at both ends, i starts slow, o ends slow, l even. */
    val pace = CharArray(poses.size) { i -> poses[i].split(' ').firstOrNull { it.startsWith("~") }?.getOrNull(1) ?: 's' }
    /** How strongly each muscle shows, left ones first and then right ones: 1 for the main ones, less for helpers, below 0 for stretched. */
    val glow = FloatArray(MUSCLES * 2).also { a -> var k = 1f; for (w in muscleText.split(' ')) { if (w.isEmpty()) continue; val c = w.trimStart('-', '~'); if (w[0] == '-') k = .45f else if (w[0] == '~') k = -1f; if (c.isEmpty()) continue; val m = Muscle.of(c.substringBefore('.')) ?: throw IllegalArgumentException("$id: which muscle is $c"); val s = c.substringAfter('.', ""); if (s != "r") a[m.ordinal] = k; if (s != "l") a[m.ordinal + MUSCLES] = k } }
    fun muscles(from: Float, to: Float) = Muscle.entries.filter { m -> max(glow[m.ordinal], glow[m.ordinal + MUSCLES]).let { x -> if (to <= 0) minOf(glow[m.ordinal], glow[m.ordinal + MUSCLES]) < 0 else x >= from && x < to } }
    /** Whether there is something in the hands or on the head that the camera should not cut off. */
    val held = flags.keys.any { it in CARRIED }
    /** Whether the hands are closed around something. Empty hands stay open, unless q closes them. */
    val grips = flags.keys.any { it in CARRIED && it != "pot" || it in GRIPPED }
    val main get() = muscles(.9f, 2f); val help get() = muscles(.1f, .9f); val stretch get() = muscles(-2f, 0f)
    override fun toString() = id

    companion object {
        const val MUSCLES = 24
        private val GRIPPED = setOf("cab", "cab2", "ends", "band", "bandb", "bandf", "bandh", "bandn", "strap", "pbar", "dips", "lever", "roll", "plate", "pads", "bike", "cross", "jump")
        private val CARRIED = setOf("db", "dbl", "dbr", "dbx", "dbg", "dbh", "bb", "bar", "kb", "kbd", "kb2", "kbl", "kbr", "kbrl", "kbrr", "kbg", "bag", "bot", "stk", "pot", "wheel")
        private fun flags(s: String) = s.split(' ').filter { it.isNotEmpty() }.associate { w -> w.substringBefore(':') to (if (':' in w) w.substringAfter(':').split(',').map { it.toFloat() }.toFloatArray() else FloatArray(0)) }
        /** Reads the [line] that [id] is in. [other] finds the move it takes things from. */
        fun read(id: String, line: String, other: (String) -> Move?): Move { val f = line.split(';').map { it.trim() }; val from = f[0].substringAfter('<', ""); val base = if (from.isEmpty()) null else other(from) ?: throw IllegalArgumentException("${f[0]}: no such base"); val fl = LinkedHashMap(base?.flags ?: emptyMap()); val poses = f.getOrElse(2) { "" }.split('/').map { it.trim() }
            for ((k, v) in flags(f.getOrElse(1) { "" })) if (k.startsWith("no")) fl.remove(k.drop(2)) else fl[k] = v
            return Move(id, fl, if (base == null) poses else if (poses.size == 1 && base.poses.size > 1) base.poses.map { it + " " + poses[0] } else base.poses.mapIndexed { i, p -> p + " " + poses.getOrElse(i) { "" } } + poses.drop(base.poses.size), f.getOrNull(3)?.ifEmpty { null } ?: base?.muscleText ?: "", f.getOrNull(4)?.ifEmpty { null }?.split('|') ?: base?.words ?: emptyList()) }
    }
}

/** The moment of a move that is on show: from one pose to another, how far, and for whom the work is. */
class Moment(@JvmField val from: Int, @JvmField val to: Int, @JvmField val u: Float, @JvmField val mirrored: Boolean, /** 1 while the muscles pull hardest. */ @JvmField val effort: Float, /** Whether it is standing still at [to]. */ @JvmField val still: Boolean, /** 1 while nothing shows, for the change to the other side when nobody could get there in one move. */ @JvmField val fade: Float = 0f)

/** What is held with closed hands. */
private val HELD = arrayOf("db", "dbl", "dbr", "dbx", "bb", "bar", "kb", "kbd", "kb2", "kbl", "kbr", "kbrl", "kbrr", "bag", "bot", "stk", "wheel", "cab", "cab2", "band", "bandf", "bandh", "bandb", "lever", "bike", "cross", "jump", "strap")

/** A move worked out for one body. Making one takes a few thousandths of a second for each pose, showing it hardly anything. */
class Take(val b: Body, val move: Move, shared: Map<String, String> = SHARED) {
    private val ring = move.dance && move.both; /** Whether the other side comes after this one. */ val both = move.both && !ring
    val mover = Mover(b); val rig get() = mover.rig; val keys: List<Key>; private val others: List<Key>; private val floors: Array<FloatArray>; private val floors2: Array<FloatArray>; val notes = ArrayList<String>()
    /** Whether the first pose is the same on both sides, so that the other side can start from it. */
    val even: Boolean; private val side: FloatArray; private val side2: FloatArray
    init { val solver = Solver(b, move.grips); val made = ArrayList<Pose>(); val out = ArrayList<Key>()
        for ((i, text) in move.poses.withIndex()) { val w = text.split(' ').filter { it.isNotEmpty() && it[0] != '~' }; val head = w.firstOrNull() ?: ""; val pose = when { head.startsWith("^") -> made[i - 1].copy(); head.startsWith("!") -> Pose(); head.startsWith("@") && head.drop(1) in shared -> Pose().read(shared.getValue(head.drop(1))); i == 0 -> Pose(); else -> made[0].copy() }; if (i == 0 || head.startsWith("!") || head.startsWith("@")) if (HELD.any { it in move.flags }) pose.curl.fill(.88f)
            pose.read((if (head.isNotEmpty() && (head[0] in "^!" || (head[0] == '@' && head.drop(1) in shared))) w.drop(1) else w).joinToString(" ")); made.add(pose.copy().also { it.anchor = pose.anchor })
            val k = solver.solve(pose, out.lastOrNull()); solver.solved?.let { made.last().n["p"] = it }; if (k.miss > 0 || k.note.isNotEmpty()) notes.add("${move.id} ${i + 1}: ${k.note}"); out.add(k) }
        // a dance step does both sides in one round
        keys = if (ring) out + out.map { it.mirror() } else out; others = keys.map { it.mirror() }; val n = keys.size; floors = Array(n) { mover.floor(keys[it], keys[(it + 1) % n]) }; floors2 = Array(n) { mover.floor(others[it], others[(it + 1) % n]) }
        even = !both || (0..2).all { abs(keys[0].s[it] - others[0].s[it]) < 1.5f } && (0..1).all { s -> val i = At.leg(s) + At.SOLE; val j = At.arm(s) + At.PIN; (keys[0].s.v(i) - others[0].s.v(i)).len < 2.5f && (keys[0].s.v(j) - others[0].s.v(j)).len < 4f }
        side = mover.floor(keys[0], others[0]); side2 = mover.floor(others[0], keys[0]) }
    internal fun floorsFor(i: Int) = floors[i]
    /** The seconds one repeat takes, and until everything starts over with both sides done. */
    private val time = move.times.sum().coerceAtLeast(.5f); val once get() = if (move.dance) round * beat else time; private val reps = if (both && !even && time < 5f) 2 else 1; /** Whether the other side starts with a cut: somebody on the floor would have to roll over. */ private val cut = !even && (keys[0].rests || keys[0].s.q(At.TURN).to(others[0].s.q(At.TURN)) > 40 || (0..1).any { val i = At.leg(it) + At.SOLE; (keys[0].s.v(i) - others[0].s.v(i)).len > 40 }); private val swap = if (even) 0f else if (cut) .8f else 1.5f; val whole get() = if (both) (time * reps + swap) * 2 else once
    /** Beats until a dance step starts over, and the seconds one takes when it shows itself: slow enough to learn it. */
    val round get() = keys.size * move.beats; var beat = .74f
    private val row = FloatArray(At.SIZE)
    private fun ease(c: Char, u: Float) = when (c) { 'i' -> u * u; 'o' -> 1 - (1 - u) * (1 - u); 'l' -> u; else -> wave(u) }

    /** What is on show [t] seconds after the start, over and over. */
    fun moment(t: Float): Moment { if (move.dance) return at(t / once, false); val n = keys.size; var x = ((t % whole) + whole) % whole; var other = false; if (both && x >= whole / 2) { x -= whole / 2; other = true }; if (reps > 1 && x >= once && x < once * reps) x -= once else if (reps > 1 && x >= once) x -= once * (reps - 1)
        if (n == 1) return Moment(0, 0, 0f, other, 1f, true)
        if (move.flow) { val step = once / n; val i = (x / step).toInt().coerceAtMost(n - 1); if (x >= once) return change(x - once, other); return Moment(i, (i + 1) % n, x / step - i, other, .8f, false) }
        for (j in 1..n) { val i = j % n; val go = move.times[i * 2]; val stay = move.times[i * 2 + 1]; val work = if (n > 2) true else (i == 0) == move.lower
            if (x < go) { val u = x / go; return Moment(j - 1, i, ease(move.pace[i], u), other, if (work) sin(u * PI.toFloat()) * .5f + .5f else .35f, false) }; x -= go; if (x < stay) return Moment(j - 1, i, 1f, other, if (work && i != 0) 1f else if (n == 2 && move.lower && i == 1) .7f else .3f, true); x -= stay }
        return if (swap == 0f) Moment(if (n > 1) n - 1 else 0, 0, 1f, other, .3f, true) else change(x, other) }
    /** The pose it stays in longest. */
    val longest: Int by lazy { keys.indices.maxByOrNull { move.times[it * 2 + 1] + if (it == 0) -.01f else 0f } ?: 0 }
    /** Whether that is long enough to be a hold, and not just the turn of a movement. */
    val holds: Boolean by lazy { keys.size == 1 || !move.dance && !move.flow && move.times[longest * 2 + 1] >= 1.5f }
    /** When it sets out for pose [i]. */
    fun startOf(i: Int): Float { val n = keys.size; if (i <= 0 || n == 1) return 0f; if (move.dance || move.flow) return once / n * (i - 1); var x = 0f; for (j in 1 until i) x += move.times[j * 2] + move.times[j * 2 + 1]; return x }
    private fun change(x: Float, other: Boolean) = if (cut) { val u = (x / swap).coerceIn(0f, 1f); Moment(keys.size - 1, 0, 1f, other != (u >= .5f), .3f, true, (if (u < .5f) u else 1 - u) * 2) } else Moment(-1, 0, wave((x / swap).coerceIn(0f, 1f)), other, 0f, false)

    /** The moment on show. */
    var now = Moment(0, 0, 0f, false, 0f, true); private set
    fun show(m: Moment) { now = m; val n = keys.size; if (m.from < 0) { if (m.mirrored) mover.show(others[0], keys[0], m.u, side2) else mover.show(keys[0], others[0], m.u, side); return }
        val l = if (m.mirrored) others else keys; val f = if (m.mirrored) floors2 else floors; val a = l[m.from]; val z = l[m.to]; if (n == 1) { mover.show(a, a, 0f, f[0]); return }
        if (move.flow && n > 2) { Mover.flow(l[(m.from + n - 1) % n].s, a.s, z.s, l[(m.to + 1) % n].s, m.u, row); mover.show(a, z, m.u, f[m.from], row, move.slide) } else mover.show(a, z, if (move.flow) wave(m.u) else m.u, if (m.from == m.to) f[m.from] else f[m.from], null, move.slide) }
    /** The body at [x]: 0 is the first pose and 1 the last, or for a dance step once round. For when somebody else keeps the time. */
    fun at(x: Float, mirrored: Boolean): Moment { val n = keys.size; if (n == 1) return Moment(0, 0, 0f, mirrored, 1f, true); if (!move.dance) { val y = x.coerceIn(0f, 1f) * (n - 1); val i = y.toInt().coerceAtMost(n - 2); return Moment(i, i + 1, y - i, mirrored, .5f + .5f * (y - i), y - i > .95f) }
        val y = (x - kotlin.math.floor(x)) * n; val i = y.toInt().coerceAtMost(n - 1); val u = y - i; return Moment(i, (i + 1) % n, if (move.flow) u else ease(move.pace[(i + 1) % n % move.poses.size], ((u - .12f) / .88f).coerceIn(0f, 1f)), mirrored, .8f, false) }

    /** How full the lungs are at [m], [t] seconds after the start: they empty with the effort, and in a pose that is held they just go on. */
    fun lungs(m: Moment, t: Float): Float { fun free(secs: Float) = .5f - .5f * cos(t * 2 * PI.toFloat() / secs)
        if (move.dance || move.flow) return free(2.8f); if (keys.size != 2 || move.times[3] > 3f || m.from < 0) return free(4.4f)
        fun at(i: Int) = if ((i == 1) == (move.lower || move.filling)) 1f else 0f
            val a = at(m.from); return a + (at(m.to) - a) * m.u }

    // ── in a class, where somebody else keeps the time ──
    /** On the way into the pose, [x] seconds after setting out, and then staying in it. */
    fun into(x: Float, mirrored: Boolean): Moment { val n = keys.size; if (n == 1) return Moment(0, 0, 0f, mirrored, 1f, true); if (x <= 0f) return Moment(0, 1, 0f, mirrored, .3f, true); var t = x
        for (j in 1 until n) { val go = move.times[j * 2]; val stay = move.times[j * 2 + 1]; if (t < go) return Moment(j - 1, j, ease(move.pace[j], t / go), mirrored, .3f + .7f * t / go, false); t -= go; if (j < n - 1) { if (t < stay) return Moment(j - 1, j, 1f, mirrored, .8f, true); t -= stay } }
        return Moment(n - 2, n - 1, 1f, mirrored, 1f, true) }
    /** The seconds [into] takes to get there. */
    val reach: Float get() { var x = 0f; for (j in 1 until keys.size) x += move.times[j * 2] + if (j < keys.size - 1) move.times[j * 2 + 1] else 0f; return x }
    /** Back out of the pose again. [u] goes from 0 to 1. */
    fun out(u: Float, mirrored: Boolean) = if (keys.size == 1) Moment(0, 0, 0f, mirrored, 1f, true) else Moment(keys.size - 1, 0, ease(move.pace[0], u.coerceIn(0f, 1f)), mirrored, 1 - .7f * u.coerceIn(0f, 1f), u >= 1f)
    /** One pose for every breath: [n] of them have gone by since the start, an even one fills the lungs, and this one is at [u]. */
    fun breath(n: Int, u: Float): Moment { val c = keys.size; if (c == 1) return Moment(0, 0, 0f, false, .6f, true); val k = n + if (move.filling) 1 else 0; val to = k % c; if (k == 0) return Moment(c - 1, 0, 1f, false, .3f, true)
        val x = (u / .9f).coerceIn(0f, 1f); return Moment((k - 1) % c, to, ease(move.pace[to], x), both && (k - 1) / c % 2 == 1, if (to == 0) .4f else .4f + .5f * x, x >= 1f) }
    /** Pose [i] of a salutation, on the way there from the one before. */
    fun step(i: Int, u: Float, mirrored: Boolean): Moment { val n = keys.size; val k = i.coerceIn(0, n - 1); return Moment((k + n - 1) % n, k, ease(move.pace[k], u.coerceIn(0f, 1f)), mirrored, .8f, u >= 1f) }
    /** Shows how it goes and is back in the first pose before [secs] are over, however much of it fits. */
    fun demo(x: Float, secs: Float): Moment { if (move.going) return moment(x); val n = keys.size; if (n == 1) return into(0f, false); var t = 0f; var end = 0f
        for (j in 1..n) { t += move.times[j % n * 2] + move.times[j % n * 2 + 1]; if (t > secs - 1.2f) break; if (j == n || home(j)) end = t }; val at = x - .5f; return if (at <= 0f || at >= end) into(0f, false) else moment(at) }
    /** Whether pose [i] is the first one again. */
    private fun home(i: Int): Boolean { val a = keys[0].s; val b = keys[i].s; for (k in a.indices) if (abs(a[k] - b[k]) > .02f) return false; return true }

    /** Which part of the room the body needs for the whole move: from and to on x, y and z. */
    val room: FloatArray
    /** The outermost places it gets to, for the [Camera]. */
    val hull: FloatArray
    init { val l = (if (keys.size == 1) 1 else 6 * keys.size).let { n -> (0 until n).map { moment(once * it / n) } }; val p = ArrayList<FloatArray>(); for (m in l) reach(m, p); room = FloatArray(6) { i -> val c = i / 2; if (i % 2 == 0) p.minOf { it[c] - it[3] } else p.maxOf { it[c] + it[3] } }
        if (move.held) for (m in l) carried(m, p); if (both) p.addAll(p.map { floatArrayOf(-it[0], it[1], it[2], it[3]) }); hull = Camera.hull(p) }
    private fun reach(m: Moment, to: MutableList<FloatArray>) { show(m); fun see(v: V3, r: Float) { to.add(floatArrayOf(v.x, v.y, v.z, r)) }
        see(rig.at(Bone.HEAD, b.tips[10]), 3f); see(rig.pos[Bone.HEAD], 9f); see(rig.pos[0], 13f); for (s in 0..1) { val o = Bone.side(s); see(rig.pos[o + Bone.HAND + 7], 7f); see(rig.pos[o + Bone.FORE], 5f); see(rig.pos[o + Bone.SHIN], 6f); see(rig.pos[o + Bone.TOE], 7f); see(rig.pos[o + Bone.FOOT], 6f) } }
    /** The ends of what it carries. */
    private fun carried(m: Moment, to: MutableList<FloatArray>) { show(m); for (t in things()) if (t.held) for (k in -1..1 step 2) { val v = t.at + t.q * V3(0f, k * (t.half.y - 4).coerceAtLeast(0f), 0f); to.add(floatArrayOf(v.x, v.y, v.z, minOf(t.half.x, 12f))) } }
    /** Like [hull], for one moment only. */
    fun hull(m: Moment): FloatArray { val p = ArrayList<FloatArray>(); reach(m, p); if (move.held) carried(m, p); return Camera.hull(p) }
    /** The moment that says best what this is, for a picture that stands still. */
    val still: Moment get() = pose(move.pic - 1)
    fun pose(i: Int): Moment { val k = i.coerceIn(keys.indices); return Moment((k + keys.size - 1) % keys.size, k, 1f, false, 1f, true) }
}
