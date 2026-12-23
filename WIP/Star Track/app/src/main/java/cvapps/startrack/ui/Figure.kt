package cvapps.startrack.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Ex
import cvapps.startrack.data.Train
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A little figure that shows how an exercise goes. Each motion is two or more poses on a 100-unit grid with the floor at 92: where the hip, shoulder, hand and foot are.
 * Elbows and knees are worked out from those, so limbs never change length and a foot that stays put stays put.
 */
class Motion(line: String) {
    private val f = line.split(';'); val id = f[0]
    private val flags = f[1].split(' ').filter { it.isNotEmpty() }.associate { it.substringBefore(':') to it.substringAfter(':', "") }
    private fun nums(k: String) = flags[k]?.split(',')?.map { it.toFloat() }
    /** Hip, shoulder, near hand, near foot, far hand, far foot, each as x and y, and how far the back bends. */
    val poses = f[2].split('/').map { p -> val n = p.trim().split(' ').map { it.toFloat() }; FloatArray(13) { i -> when { i == 12 -> if (n.size == 9) n[8] else if (n.size == 13) n[12] else 0f; i < 8 -> n[i]; n.size >= 12 -> n[i]; else -> n[i - 4] } } }
    val elbow = if ("e-" in flags) -1f else 1f; val knee = if ("k+" in flags) 1f else -1f; val mirror = "mir" in flags; val up = "up" in flags
    val head = nums("hd"); val box = nums("box"); val pad = nums("pad"); val line = nums("line"); val strap = nums("strap"); val wall = nums("wall")?.first(); val bar = nums("bar"); val toe = nums("toe"); val span = "span" in flags; val ms = nums("t")?.first()?.toInt() ?: 1500
    val hip = "hip" in flags; val back = "back" in flags; val one = "one" in flags

    companion object {
        private val all by lazy { DATA.trim().lines().map { Motion(it) }.associateBy { it.id } }
        fun of(id: String) = all[id]
        val ids get() = all.keys
        private const val DATA = """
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
"""
    }
}

private const val THIGH = 20f; private const val ARM = 14f; private const val FORE = 13f

/** Draws [m] at [t], 0 for the first pose and 1 for the last. [gear] is what the hands hold: D, B or K. */
fun DrawScope.figure(m: Motion, t: Float, near: Color, far: Color, prop: Color, ground: Color, gear: String) {
    val n = m.poses.size - 1; val x = t.coerceIn(0f, 1f) * n; val i = min(x.toInt(), n - 1); val u = (x - i).let { it * it * (3 - 2 * it) }; val a = m.poses[i]; val b = m.poses[i + 1]
    fun v(k: Int) = a[k] + (b[k] - a[k]) * u
    fun at(k: Int) = Offset(v(k * 2), v(k * 2 + 1))
    val s = min(size.width, size.height) / 106f
    withTransform({ translate((size.width - 100 * s) / 2, (size.height - 106 * s) / 2 + 7 * s); scale(s, s, Offset.Zero) }) {
        val hip = at(0); val sh = at(1); val w = 5.4f
        fun seg(p: Offset, q: Offset, c: Color, t: Float = w) = drawLine(c, p, q, t, StrokeCap.Round)
        fun limb(from: Offset, to0: Offset, l1: Float, l2: Float, side: Float, c: Color): Pair<Offset, Offset> { val d0 = to0 - from; val len = d0.getDistance().coerceAtLeast(.01f); val d = len.coerceIn(kotlin.math.abs(l1 - l2) + .6f, l1 + l2 - .05f); val e = d0 / len; val to = from + e * d
            val k = (l1 * l1 - l2 * l2 + d * d) / (2 * d); val h = sqrt(max(0f, l1 * l1 - k * k)) * side; val j = Offset(from.x + e.x * k - e.y * h, from.y + e.y * k + e.x * h)
            drawPath(Path().apply { moveTo(from.x, from.y); lineTo(j.x, j.y); lineTo(to.x, to.y) }, c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)); return j to to }
        fun leg(to: Offset, side: Float, c: Color) { val (k, f) = limb(hip, to, THIGH, THIGH, side, c); val g = m.toe?.let { Offset(it[0], it[1]) - f } ?: ((f - k) / THIGH).let { if (m.up) Offset(-it.y, it.x) * 6f else Offset(it.y, -it.x) * 6f }; if (!m.mirror) seg(f, f + g, c) else seg(f, f + Offset(if (f.x > hip.x) 4f else -4f, 0f), c) }
        // the room
        seg(Offset(4f, 97f), Offset(96f, 97f), ground, 1.6f)
        m.wall?.let { seg(Offset(it, 0f), Offset(it, 96f), ground, 3f) }; m.box?.let { drawRoundRect(ground, Offset(it[0], it[2] + 3), androidx.compose.ui.geometry.Size(it[1] - it[0], 94f - it[2]), androidx.compose.ui.geometry.CornerRadius(3f)) }
        m.pad?.let { seg(Offset(it[0], it[1]), Offset(it[2], it[3]), ground, 5f) }; m.bar?.let { drawCircle(prop, 3.6f, Offset(it[0], it[1])) }
        // the far side first, then the body, then the near side
        val h1 = at(2); val h2 = at(4)
        leg(at(5), if (m.mirror) -m.knee else m.knee, far); if (!m.one) limb(sh, h2, ARM, FORE, if (m.mirror) -m.elbow else m.elbow, far)
        fun hold(p: Offset, c: Color) { when { 'K' in gear -> { seg(p, p + Offset(0f, 4f), c, 3f); drawCircle(c, 5.6f, p + Offset(0f, 8f)) }
            'D' in gear -> { val q = if (m.mirror) Offset(0f, 5f) else Offset(5.5f, 0f); seg(p - q, p + q, c, 3f); seg(p - q + Offset(q.y, q.x) * .5f, p - q - Offset(q.y, q.x) * .5f, c, 4.4f); seg(p + q + Offset(q.y, q.x) * .5f, p + q - Offset(q.y, q.x) * .5f, c, 4.4f) } } }
        if (m.mirror) hold(h2, prop)
        leg(at(3), m.knee, near)
        val bend = v(12); val mid = (hip + sh) / 2f; val dir = (sh - hip) / (sh - hip).getDistance().coerceAtLeast(1f)
        drawPath(Path().apply { moveTo(hip.x, hip.y); quadraticTo(mid.x + dir.y * bend * 2, mid.y - dir.x * bend * 2, sh.x, sh.y) }, near, style = Stroke(w * 1.35f, cap = StrokeCap.Round))
        drawCircle(near, 6.2f, sh + (m.head?.let { Offset(it[0], it[1]) } ?: (dir * 11.5f)))
        val hand = limb(sh, h1, ARM, FORE, m.elbow, near).second
        m.line?.let { seg(Offset(it[0], it[1]), hand, prop, 1.8f) }; m.strap?.let { seg(Offset(it[0], it[1]), at(3), prop, 1.8f) }; if (m.span) seg(hand, h2, prop, 2f)
        if ('B' in gear) { val p = if (m.hip) hip + Offset(0f, -6f) else if (m.back) sh + Offset(-3f, 1f) else hand; drawCircle(prop, 8f, p, style = Stroke(3.4f)); drawCircle(prop, 2.4f, p) } else if (m.hip) hold(hip + Offset(0f, -6f), prop) else hold(hand, prop)
        if ('R' in gear && m.line == null && !m.span && m.strap == null && !m.mirror) seg(Offset(50f, 95f), hand, prop, 1.8f)
    }
}

/** What the hands hold in the picture: the equipment you would use for it. */
private fun Ex.held(): String = uses(Train.plan?.gear ?: emptySet()).filter { it in "DBKR" }

/** The figure, moving. Only the drawing runs each frame. */
@Composable
fun Figure(e: Ex, m: Modifier = Modifier, moving: Boolean = true) { val p = pal; val mo = remember(e.id) { Motion.of(e.motion) }; val gear = remember(e.id, Train.plan) { e.held() }
    if (mo == null) { Box(m, Alignment.Center) { Ico("dumbbell", 56.dp, p.ink3) }; return }
    val t = if (moving) rememberInfiniteTransition(label = "figure").animateFloat(0f, 1f, infiniteRepeatable(tween(mo.ms * (mo.poses.size - 1), 120, LinearEasing), RepeatMode.Reverse), label = "figure") else null
    val far = if (p.dark) Color(0xFF7E8478) else Color(0xFFA9AFA0); val prop = if (p.dark) p.accent else p.accentText
    Spacer(m.fillMaxSize().drawBehind { figure(mo, t?.value ?: 1f, p.ink, far, prop, p.line, gear) }) }

/** A still of the figure, for lists. */
@Composable
fun Thumb(e: Ex, size: Dp = 48.dp, m: Modifier = Modifier) = Box(m.size(size).clip(R12).background(pal.sunk), Alignment.Center) { if (e.motion.isEmpty()) Ico("dumbbell", size * .5f, pal.ink2) else Figure(e, moving = false) }
