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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import kotlin.math.min

/** Draws figures on the canvas of the app. */
private class Brush(val d: DrawScope, val near: Color, val far: Color, val prop: Color, val room: Color) : Pen {
    private fun of(i: Ink) = when (i) { Ink.Near -> near; Ink.Far -> far; Ink.Prop -> prop; Ink.Room -> room }
    private fun path(p: FloatArray) = Path().apply { moveTo(p[0], p[1]); for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1]) }
    override fun line(p: FloatArray, ink: Ink, w: Float) = if (p.size == 4) d.drawLine(of(ink), Offset(p[0], p[1]), Offset(p[2], p[3]), w, StrokeCap.Round) else d.drawPath(path(p), of(ink), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    override fun shape(p: FloatArray, ink: Ink, w: Float) { val x = path(p).apply { close() }; d.drawPath(x, of(ink)); d.drawPath(x, of(ink), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    override fun dot(x: Float, y: Float, r: Float, ink: Ink) = d.drawCircle(of(ink), r, Offset(x, y))
    override fun ring(x: Float, y: Float, r: Float, ink: Ink, w: Float) = d.drawCircle(of(ink), r, Offset(x, y), style = Stroke(w))
    override fun box(l: Float, t: Float, r: Float, b: Float, ink: Ink, round: Float) = d.drawRoundRect(of(ink), Offset(l, t), Size(r - l, b - t), CornerRadius(round))
}

/** Draws [m] at [t] in the middle of the space there is. */
private fun DrawScope.figure(m: Motion, t: Float, near: Color, far: Color, prop: Color, room: Color, gear: String, swap: Boolean = false) { val s = min(size.width, size.height) / 106f
    withTransform({ translate((size.width - 100 * s) / 2, (size.height - 106 * s) / 2 + 7 * s); scale(s, s, Offset.Zero) }) { m.draw(Brush(this, near, far, prop, room), t, gear, swap) } }

/** What the hands hold in the picture: the equipment you would use for it. */
private fun Ex.held(): String = uses(Train.plan?.gear ?: emptySet()).filter { it in "DBKR" }

/** The figure, moving. Only the drawing runs each frame. */
@Composable
fun Figure(e: Ex, m: Modifier = Modifier, moving: Boolean = true) { val p = pal; val mo = remember(e.id) { Motion.of(e.motion) }; val gear = remember(e.id, Train.plan) { e.held() }
    if (mo == null) { Box(m, Alignment.Center) { Ico("dumbbell", 56.dp, p.ink3) }; return }
    val t = if (moving) rememberInfiniteTransition(label = "figure").animateFloat(0f, 1f, if (mo.dance) infiniteRepeatable(tween((mo.round * 560).toInt(), 0, LinearEasing)) else infiniteRepeatable(tween(mo.ms * (mo.poses.size - 1), 120, LinearEasing), RepeatMode.Reverse), label = "figure") else null
    FigureAt(mo, m, gear) { t?.value ?: mo.still } }

/** The figure at a moment somebody else decides: the guided player keeps it in time with the breath or the beat. */
@Composable
fun FigureAt(mo: Motion, m: Modifier = Modifier, gear: String = "", swap: Boolean = false, t: () -> Float) { val p = pal; val far = if (p.dark) Color(0xFF7E8478) else Color(0xFFA9AFA0); val prop = if (p.dark) p.accent else p.accentText
    Spacer(m.fillMaxSize().drawBehind { figure(mo, t(), p.ink, far, prop, p.line, gear, swap) }) }

/** A still of the figure, for lists. */
@Composable
fun Thumb(e: Ex, size: Dp = 48.dp, m: Modifier = Modifier) = Box(m.size(size).clip(R12).background(pal.sunk), Alignment.Center) { if (e.motion.isEmpty()) Ico("dumbbell", size * .5f, pal.ink2) else Figure(e, moving = false) }
