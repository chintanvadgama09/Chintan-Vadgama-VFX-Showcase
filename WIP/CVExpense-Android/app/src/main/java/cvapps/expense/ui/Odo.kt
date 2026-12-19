package cvapps.expense.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.floor

/**
 * Digits that roll like a mechanical counter. Digits are matched by place value (units, tens, hundreds…),
 * so 999 → 1,000 rolls every wheel instead of starting over. Everything is drawn in one pass.
 */
@Composable
fun Odo(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, wait: Int = 0) {
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    val glyphs = remember(style, density) { HashMap<Char, TextLayoutResult>() }
    fun glyph(c: Char) = glyphs.getOrPut(c) { measurer.measure(c.toString(), style, density = density) }
    val wheels = remember { ArrayList<Animatable<Float, AnimationVector1D>>() }
    val digits = remember(text) { text.filter { it.isDigit() }.reversed() }
    while (wheels.size < digits.length) wheels += Animatable(0f)

    val active = LocalActive.current.value
    LaunchedEffect(text, active) {
        if (!active) return@LaunchedEffect
        digits.forEachIndexed { i, c ->
            val to = (c - '0').toFloat()
            if (wheels[i].targetValue != to || wheels[i].value != to) launch {
                delay(wait + i * 38L)
                wheels[i].animateTo(to, tween(950, easing = EaseOdo))
            }
        }
        for (i in digits.length until wheels.size) wheels[i].snapTo(0f)
    }

    var w = 0
    for (c in text) w += glyph(if (c.isDigit()) '0' else c).size.width
    val h = glyph('0').size.height
    Spacer(modifier
        .semantics { this.text = AnnotatedString(text) }
        .size(with(density) { w.toDp() }, with(density) { h.toDp() })
        .drawBehind {
            clipRect(left = -size.width, right = size.width * 2) {
                var x = 0f
                var d = digits.length
                for (c in text) {
                    if (!c.isDigit()) { val g = glyph(c); drawText(g, color, Offset(x, 0f)); x += g.size.width; continue }
                    val v = wheels[--d].value
                    val base = floor(v)
                    val f = v - base
                    val n = base.toInt()
                    if (n in 0..9) drawText(glyph('0' + n), color, Offset(x, -f * h), alpha = 1f - f * f)
                    if (f > .001f && n + 1 in 0..9) drawText(glyph('0' + n + 1), color, Offset(x, (1f - f) * h), alpha = 1f - (1f - f) * (1f - f))
                    x += glyph('0').size.width
                }
            }
        })
}
