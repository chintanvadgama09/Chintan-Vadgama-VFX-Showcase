package cvapps.startrack.cycle

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import cvapps.startrack.ui.LocalActive
import cvapps.startrack.ui.pal
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// The baby in its week, drawn and not photographed. Everything follows from the week: how big the head is against the body, how long and how round the limbs are, and how it lies.

/** Numbers that change with the week, set at a few of them and even in between. */
private fun key(w: Float, vararg k: Pair<Int, Float>): Float { if (w <= k[0].first) return k[0].second; for (i in 1 until k.size) if (w <= k[i].first) { val a = k[i - 1]; val b = k[i]; return a.second + (b.second - a.second) * (w - a.first) / (b.first - a.first) }; return k.last().second }
private class P3(val x: Float, val y: Float, val r: Float)
/** A soft tube through points, each with its own thickness. */
private fun tube(vararg p: P3) = Path().apply { for (i in 0 until p.size - 1) { val a = p[max(0, i - 1)]; val b = p[i]; val c = p[i + 1]; val d = p[min(p.size - 1, i + 2)]
    for (k in 0..14) { val t = k / 14f; val t2 = t * t; val t3 = t2 * t; fun cr(a: Float, b: Float, c: Float, d: Float) = .5f * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (3 * b - a - 3 * c + d) * t3)
        val s = t * t * (3 - 2 * t); addOval(Rect(Offset(cr(a.x, b.x, c.x, d.x), cr(a.y, b.y, c.y, d.y)), b.r + (c.r - b.r) * s)) } } }
private fun from(o: Offset, l: Float, deg: Float): Offset { val a = Math.toRadians(deg.toDouble()); return Offset(o.x + l * cos(a).toFloat(), o.y + l * sin(a).toFloat()) }

private class Skin(dark: Boolean) { val light = if (dark) Color(0xFFFFCFC0) else Color(0xFFFFDDD0); val base = if (dark) Color(0xFFEE9F93) else Color(0xFFF5AEA0); val deep = if (dark) Color(0xFFC46E72) else Color(0xFFDB7F7F); val line = if (dark) Color(0xFF7E3646) else Color(0xFFB25661)
    val cord = if (dark) Color(0xFFB9688A) else Color(0xFFD98BA6); val red = if (dark) Color(0xFFD94F6C) else Color(0xFFE0607A) }

private fun DrawScope.part(path: Path, s: Skin, at: Offset, r: Float, dim: Float = 0f) { drawPath(path, s.line, style = Stroke(.026f), alpha = .5f)
    drawPath(path, Brush.radialGradient(0f to s.light, .5f to s.base, 1f to s.deep, center = at, radius = r)); if (dim > 0) drawPath(path, s.deep, alpha = dim) }

/** The head in profile, looking right, in units of its own radius. [f] is how much of a face there is already. */
private fun head(f: Float) = Path().apply { moveTo(-.5f, .78f); cubicTo(-1.12f, .42f, -1.2f, -.52f, -.52f, -.92f); cubicTo(.02f, -1.2f, .82f, -1.02f, .94f, -.3f); cubicTo(.955f, -.16f, .9f, -.1f, .92f, -.02f)
    cubicTo(.92f + .09f * f, .05f, .93f + .17f * f, .13f, .92f + .11f * f, .2f); cubicTo(.92f + .06f * f, .25f, .93f - .02f * f, .22f, .92f, .28f); cubicTo(.92f + .07f * f, .3f, .92f + .08f * f, .37f, .92f + .01f * f, .4f); cubicTo(.92f + .06f * f, .43f, .92f + .04f * f, .5f, .88f, .53f)
    cubicTo(.9f, .68f, .76f, .82f, .55f, .8f); cubicTo(.3f, .84f, .1f, .84f, -.05f, .88f); cubicTo(-.2f, .92f, -.38f, .9f, -.5f, .78f); close() }

/** One baby in units: the circle around it has the radius 1. One light falls on all of it, so that arms and legs grow out of the body instead of lying on it. */
private fun DrawScope.baby(w: Float, s: Skin) { val nod = sin(w * 1.7f); val fat = key(w, 8 to 0f, 16 to .15f, 24 to .45f, 32 to .8f, 40 to 1f)
    val rh = key(w, 8 to .47f, 10 to .45f, 12 to .415f, 16 to .37f, 20 to .345f, 28 to .325f, 40 to .33f); val face = key(w, 9 to 0f, 12 to .6f, 16 to 1f, 40 to .85f); val tilt = key(w, 8 to 34f, 12 to 26f, 40 to 22f) + 3 * nod
    val hx = key(w, 8 to .1f, 14 to .12f, 40 to .13f); val hy = key(w, 8 to -.3f, 12 to -.42f, 20 to -.46f, 40 to -.44f)
    // The trunk, from the neck round the back to the bottom.
    val chest = P3(-.2f, key(w, 8 to .16f, 14 to .06f, 40 to .02f), key(w, 8 to .19f, 14 to .18f, 40 to .235f)); val belly = P3(key(w, 8 to -.2f, 40 to -.21f), key(w, 8 to .36f, 14 to .32f, 40 to .3f), key(w, 8 to .19f, 14 to .19f, 28 to .24f, 40 to .29f)); val hip = P3(key(w, 8 to -.06f, 40 to -.1f), key(w, 8 to .53f, 14 to .56f, 40 to .58f), key(w, 8 to .14f, 14 to .16f, 40 to .225f))
    val neck = P3(hx - rh * .42f, hy + rh * .62f, rh * .4f); val thick = .062f + .062f * fat; val leg = key(w, 8 to .17f, 12 to .27f, 20 to .38f, 40 to .43f); val arm = key(w, 8 to .15f, 12 to .22f, 20 to .3f, 40 to .33f)
    val light = Brush.radialGradient(0f to s.light, .42f to s.base, 1f to s.deep, center = Offset(.2f, -.12f), radius = 1.12f)
    fun fill(q: Path, edge: Float, dim: Float) { drawPath(q, s.line, style = Stroke(.022f), alpha = edge); drawPath(q, light); if (dim > 0) drawPath(q, s.deep, alpha = dim) }
    // Where a limb grows out of the body its edge is painted over.
    fun root(o: Offset, r: Float, dim: Float) { drawCircle(light, r, o); if (dim > 0) drawCircle(s.deep, r, o, alpha = dim) }
    fun legs(o: Offset, a1: Float, a2: Float, dim: Float) { val knee = from(o, leg, a1); val foot = from(knee, leg * .92f, a2); val ball = from(foot, leg * .34f, a2 - 66); val e = if (dim > 0) .3f else .5f
        fill(Path().apply { addPath(tube(P3(foot.x, foot.y, thick * .8f), P3((foot.x + ball.x) / 2, (foot.y + ball.y) / 2, thick * .7f), P3(ball.x, ball.y, thick * .66f))); if (w >= 13) for (i in 0..4) { val o2 = from(ball, thick * (.86f - .05f * i), a2 - 66 - 44 + 26f * i); addOval(Rect(o2, thick * (.33f - .035f * i))) } }, e, dim)
        fill(tube(P3(knee.x, knee.y, thick * 1.12f), P3((knee.x + foot.x) / 2 - .015f, (knee.y + foot.y) / 2, thick * (1.02f + .12f * fat)), P3(foot.x, foot.y, thick * .78f)), e, dim); root(from(foot, thick * .1f, a2 - 60), thick * .72f, dim)
        fill(tube(P3(o.x, o.y, thick * (1.5f + .3f * fat)), P3((o.x + knee.x) / 2, (o.y + knee.y) / 2 + .01f, thick * (1.38f + .25f * fat)), P3(knee.x, knee.y, thick * 1.14f)), e, dim); root(o, thick * (1.62f + .3f * fat), dim); root(from(knee, thick * .3f, a2), thick * 1.0f, dim) }
    fun arms(o: Offset, a1: Float, a2: Float, dim: Float) { val el = from(o, arm, a1); val h = from(el, arm * .86f, a2); val t = thick * .82f; val e = if (dim > 0) .3f else .5f; val palm = from(h, t * .7f, a2)
        fill(Path().apply { addPath(tube(P3(h.x, h.y, t * .6f), P3(palm.x, palm.y, t * .8f))); if (w >= 11) { for (i in 0..3) { val a = from(palm, t * .4f, a2 - 40 + 27f * i); val z = from(a, t * (1.15f + .25f * sin(i * 1.05f)), a2 + 6 + 9f * i); addPath(tube(P3(a.x, a.y, t * .3f), P3(z.x, z.y, t * .25f))) }; val th = from(palm, t * 1.25f, a2 - 82); addPath(tube(P3(palm.x, palm.y, t * .35f), P3(th.x, th.y, t * .26f))) } }, e, dim)
        fill(tube(P3(el.x, el.y, t), P3((el.x + h.x) / 2, (el.y + h.y) / 2, t * (.94f + .12f * fat)), P3(h.x, h.y, t * .66f)), e, dim); root(palm, t * .55f, dim); fill(tube(P3(o.x, o.y, t * 1.2f), P3((o.x + el.x) / 2, (o.y + el.y) / 2, t * 1.15f), P3(el.x, el.y, t * 1.02f)), e, dim); root(o, t * 1.32f, dim); root(from(el, t * .3f, a2), t * .92f, dim) }
    val at = Offset(hip.x + .03f, hip.y - .04f); val sh = Offset(chest.x + .06f, chest.y - .01f)
    legs(Offset(at.x + .03f, at.y - .02f), -20f + 8 * nod, 74f - 10 * nod, .26f); arms(Offset(sh.x + .08f, sh.y - .02f), 40f - 10 * nod, -46f + 12 * nod, .26f)
    fill(tube(neck, chest, belly, hip), .5f, 0f)
    withTransform({ translate(hx, hy); rotate(tilt, Offset.Zero); scale(rh, rh, Offset.Zero) }) { val hd = head(face); drawPath(hd, s.line, style = Stroke(.022f / rh), alpha = .5f); drawPath(hd, Brush.radialGradient(0f to s.light, .6f to s.base, 1f to s.deep, center = Offset(.34f, -.3f), radius = 1.75f))
        val st = Stroke(.055f, cap = StrokeCap.Round)
        if (w < 11) drawCircle(s.line, .1f, Offset(.56f, .02f), alpha = .75f) else { drawArc(s.line, 20f, 140f, false, Offset(.44f, -.12f), Size(.3f, .2f), alpha = .85f, style = st); if (w >= 20) drawArc(s.line, 215f, 95f, false, Offset(.42f, -.36f), Size(.34f, .22f), alpha = .3f, style = st) }
        if (w >= 10) { val a = ((w - 9) / 5f).coerceIn(0f, 1f); drawOval(s.deep, Offset(-.24f, -.02f), Size(.27f, .4f), alpha = .5f * a); drawArc(s.line, 150f, 230f, false, Offset(-.22f, .01f), Size(.23f, .33f), alpha = .5f * a, style = Stroke(.045f, cap = StrokeCap.Round)) }
        if (w >= 14) { drawCircle(s.red, .2f, Offset(.56f, .3f), alpha = .16f); drawLine(s.line, Offset(.8f, .41f), Offset(.91f, .395f), .035f, StrokeCap.Round, alpha = .6f) } }
    legs(at, -40f + 9 * nod, 92f + 8 * nod, 0f); arms(sh, 58f + 9 * nod, -58f - 9 * nod, 0f) }

/** Weeks 6 and 7: a curved little body with buds for arms and legs. */
private fun DrawScope.bud(w: Float, s: Skin) { val k = w - 6; val r = .27f + .08f * k
    part(tube(P3(.18f, .62f, .035f), P3(-.02f, .6f, .08f), P3(-.26f, .36f, .14f + .02f * k), P3(-.28f, .04f, .18f), P3(-.08f, -.24f, .22f)), s, Offset(-.05f, .1f), .7f)
    part(tube(P3(-.02f, -.28f, r), P3(.2f, -.2f, r * .82f)), s, Offset(.12f, -.36f), .75f); drawCircle(s.line, .05f, Offset(.24f, -.2f), alpha = .8f)
    part(tube(P3(-.14f, .1f, .07f), P3(-.02f + .05f * k, .16f + .03f * k, .055f)), s, Offset(0f, .1f), .2f); part(tube(P3(-.12f, .42f, .065f), P3(.02f + .04f * k, .44f + .02f * k, .05f)), s, Offset(0f, .4f), .2f)
    drawCircle(s.red, .1f, Offset(.0f, .02f), alpha = .4f) }

/** What there is to see before there is a baby to see. */
private fun DrawScope.cells(w: Float, s: Skin) { if (w < 5) { for (i in 0 until 7) { val o = if (i == 6) Offset.Zero else from(Offset.Zero, .2f, i * 60f + 12); drawCircle(s.line, .135f, o, alpha = .35f); drawCircle(Brush.radialGradient(listOf(s.light, s.base, s.deep), Offset(o.x - .03f, o.y - .04f), .17f), .125f, o); drawCircle(s.deep, .035f, o, alpha = .6f) } }
    else { drawCircle(Brush.radialGradient(listOf(s.light, s.base), Offset(-.36f, .26f), .26f), .2f, Offset(-.34f, .28f), alpha = .75f); part(tube(P3(-.12f, .34f, .06f), P3(-.02f, .14f, .1f), P3(.02f, -.1f, .12f), P3(.16f, -.22f, .11f)), s, Offset(.08f, -.12f), .5f); drawCircle(s.red, .05f, Offset(.05f, .0f), alpha = .55f) } }

/** The baby in the womb in a certain [week], about as it looks and lies. It is a drawing, no scan. */
@Composable
internal fun Womb(week: Int, m: Modifier = Modifier, twins: Boolean = false) { val dark = pal.dark; val s = remember(dark) { Skin(dark) }; val w = week.coerceIn(4, 42).toFloat(); val on = LocalActive.current
    // It floats a little. The time runs only while somebody looks, and nothing is composed for it.
    val t = remember { mutableFloatStateOf(0f) }; LaunchedEffect(on) { snapshotFlow { on.value }.collectLatest { yes -> if (yes) { var last = 0L; while (true) withFrameNanos { n -> if (last != 0L) t.floatValue += ((n - last) / 1e9f).coerceAtMost(.1f); last = n } } } }
    Spacer(m.aspectRatio(1f).semantics { contentDescription = "Drawing of a baby in week $week" }.drawWithCache { val r = size.minDimension / 2; val round = Path().apply { addOval(Rect(Offset(size.width / 2, size.height / 2), r)) }
        onDrawBehind { drawPath(round, Brush.radialGradient(if (dark) listOf(Color(0xFF6B2C44), Color(0xFF45192C), Color(0xFF2A101C)) else listOf(Color(0xFFFFF3EE), Color(0xFFFCDFE0), Color(0xFFF3BFCB)), Offset(center.x, center.y - r * .15f), r * 1.1f))
            clipPath(round) { withTransform({ translate(center.x, center.y); scale(r, r, Offset.Zero) }) { val near = if (dark) Color(0xFF8E3C5A) else Color(0xFFE79BB0); val bob = sin(t.floatValue * .9f) * .014f; val sway = sin(t.floatValue * .55f) * 1.6f
                // From about week 30 on most babies lie with the head down.
                val turn = key(w, 26 to 0f, 29 to 40f, 32 to 150f, 34 to 172f, 42 to 176f); val big = key(w, 4 to .5f, 5 to .55f, 6 to .5f, 7 to .6f, 8 to .58f, 12 to .72f, 20 to .82f, 30 to .87f, 40 to .88f)
                fun one(k: Float, at: Offset, flip: Boolean, add: Float) = withTransform({ translate(at.x, at.y); rotate(turn + add, Offset.Zero); if (flip) scale(-1f, 1f, Offset.Zero) }) {
                    // The placenta at the wall, and the cord that leads to it.
                    drawCircle(near, .42f, Offset(1.1f, .5f) * (if (at == Offset.Zero) 1f else .92f), alpha = .8f); drawCircle(near, .3f, Offset(1.02f, .12f) * (if (at == Offset.Zero) 1f else .92f), alpha = .5f)
                    if (w >= 7) { val b = Offset(-.02f * k, .27f * k + bob); val z = Offset(.84f, .42f); val cord = Path().apply { moveTo(b.x, b.y); cubicTo(b.x + .38f * k, b.y + .1f, b.x + .3f * k, b.y - .34f * k, b.x + (z.x - b.x) * .55f, b.y - .12f * k); cubicTo(z.x - .02f, b.y + .02f, z.x - .3f, z.y + .16f, z.x, z.y) }
                        drawPath(cord, s.line, style = Stroke(.074f, cap = StrokeCap.Round), alpha = .3f); drawPath(cord, s.cord, style = Stroke(.06f, cap = StrokeCap.Round)); drawPath(cord, Color.White, style = Stroke(.012f, cap = StrokeCap.Round), alpha = .4f) }
                    withTransform({ translate(0f, bob); rotate(sway, Offset.Zero); scale(k, k, Offset.Zero); translate(-.02f, if (w < 8) 0f else -.05f) }) { if (w < 6) cells(w, s) else if (w < 8) bud(w, s) else baby(w, s) } }
                if (twins && w >= 6) { one(big * .64f, Offset(-.36f, -.12f), true, -8f); one(big * .64f, Offset(.36f, .16f), false, if (w > 30) -172f else 6f) } else one(big, Offset.Zero, false, 0f) } } } }) }
