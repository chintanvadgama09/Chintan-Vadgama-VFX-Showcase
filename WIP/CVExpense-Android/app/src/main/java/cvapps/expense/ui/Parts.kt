package cvapps.expense.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import cvapps.expense.data.Cat
import cvapps.expense.data.change
import cvapps.expense.data.num
import cvapps.expense.data.sym
import cvapps.expense.data.t
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// ── surfaces ──────────────────────────────────────────────────
fun DrawScope.rr(color: Color, r: Float, at: Offset = Offset.Zero, sz: Size = size, alpha: Float = 1f) = drawRoundRect(color, at, sz, CornerRadius(r), alpha = alpha)
fun Modifier.bg(c: Color, r: Dp) = drawBehind { rr(c, r.toPx()) }

fun DrawScope.cardFace(p: Pal, r: Float, at: Offset = Offset.Zero, sz: Size = size, fill: Color = p.card) {
    val w = 1.dp.toPx()
    drawRoundRect(p.line, at, sz, CornerRadius(r))
    drawRoundRect(fill, Offset(at.x + w, at.y + w), Size(sz.width - 2 * w, sz.height - 2 * w), CornerRadius(r - w))
}
val CardR = 18.dp
fun Modifier.card(p: Pal, r: Dp = CardR) = drawBehind { cardFace(p, r.toPx()) }

/** One slice of a tall card, so a long list can be one card and still be lazy. */
fun Modifier.slab(p: Pal, top: Boolean, bottom: Boolean) = drawBehind {
    val r = CardR.toPx()
    clipRect { cardFace(p, r, Offset(0f, if (top) 0f else -r), Size(size.width, size.height + (if (top) 0f else r) + (if (bottom) 0f else r))) }
}

@Composable
fun Card(modifier: Modifier = Modifier, pad: Dp = dims.pad, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().card(pal).padding(pad), content = content)

/** Diagonal hatching as a tiny repeating tile: it draws as cheaply as a flat colour. */
@Composable
fun rememberHatch(color: Color, gap: Dp = 4.dp, weight: Dp = 1.1.dp): Brush {
    val d = LocalDensity.current
    return remember(color, d.density, gap, weight) {
        val s = (gap.value * d.density * 1.4142f).roundToInt().coerceAtLeast(4)
        val bmp = ImageBitmap(s, s)
        val paint = Paint().apply { this.color = color; strokeWidth = weight.value * d.density; isAntiAlias = true }
        val f = s.toFloat()
        Canvas(bmp).run { for (k in -1..1) drawLine(Offset(k * f - f, f + f), Offset(k * f + f, 0f), paint) }
        ShaderBrush(ImageShader(bmp, TileMode.Repeated, TileMode.Repeated))
    }
}

// ── small pieces ──────────────────────────────────────────────
@Composable
fun CatIcon(c: Cat, size: Dp = 38.dp, fill: Color = pal.card2) {
    val tint = pal.tint(c.color)
    Spacer(Modifier.size(size).drawBehind {
        rr(fill, this.size.width * .28f)
        val px = this.size.width * .49f
        icon(c.icon, tint, px, Offset((this.size.width - px) / 2, (this.size.height - px) / 2))
    })
}

/** Arrow + percent, coloured by whether it is good news. */
@Composable
fun Delta(now: Double, before: Double, goodUp: Boolean = false) {
    val ch = change(now, before) ?: return
    val p = (ch * 1000).roundToInt() / 10.0
    val c = if (p == 0.0) pal.muted else if ((p > 0) == goodUp) pal.ok else pal.danger
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(if (p > 0) "up" else if (p < 0) "down" else "flat", c, 13.dp, weight = 2.4f)
        Spacer(Modifier.width(3.dp))
        Tx(if (abs(p) >= 1000) "999+%" else "${abs(p)}%", Ty.sm, c, maxLines = 1)
    }
}

/** Currency sign in grey, rolling digits next to it. */
@Composable
fun Figure(v: String, cur: String?, style: androidx.compose.ui.text.TextStyle, color: Color = pal.text, wait: Int = 0, modifier: Modifier = Modifier, unit: String = "") =
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        if (cur != null) { Tx(sym(cur), style.copy(fontFamily = Fonts.regular), if (color == pal.text) pal.dim else color, maxLines = 1); Spacer(Modifier.width(3.dp)) }
        Odo(v, style, color, wait = wait)
        if (unit.isNotEmpty()) Tx(unit, Ty.h3, pal.dim, Modifier.padding(start = 2.dp, bottom = 2.dp))
    }

/** Thin progress bar that sweeps to its value. */
@Composable
fun Track(v: Float, color: Color, modifier: Modifier = Modifier, h: Dp = 4.dp, back: Color = pal.card3, wait: Int = 0) {
    val active = LocalActive.current.value
    val a = remember { Animatable(0f) }
    LaunchedEffect(v, active) { if (active) { if (a.value == 0f) delay(wait.toLong()); a.animateTo(v.coerceIn(0f, 1f), spring(.85f, 160f)) } }
    Spacer(modifier.fillMaxWidth().height(h).drawBehind {
        val r = size.height / 2
        rr(back, r)
        val w = size.width * a.value
        if (w > .5f) rr(color, r, sz = Size(w.coerceAtLeast(size.height), size.height))
    })
}

enum class Look { Plain, Solid, Danger }
@Composable
fun Btn(text: String, icon: String? = null, look: Look = Look.Plain, modifier: Modifier = Modifier, h: Dp = 44.dp, onClick: () -> Unit) {
    val p = pal
    val fill = when (look) { Look.Solid -> p.accent; Look.Danger -> p.danger.copy(alpha = .14f); else -> p.card2 }
    val ink = when (look) { Look.Solid -> p.accentInk; Look.Danger -> p.danger; else -> p.text }
    Row(modifier.tap(onClick = onClick).bg(fill, 13.dp).height(h).padding(horizontal = 16.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, ink, 17.dp); Spacer(Modifier.width(8.dp)) }
        Tx(text, if (h > 46.dp) Ty.btn else Ty.bodyM, ink, maxLines = 1)
    }
}

/** Destructive buttons ask for a second tap; the question times out after three seconds. */
@Composable
fun ArmedBtn(text: String, ask: String, icon: String? = "trash", modifier: Modifier = Modifier, h: Dp = 44.dp, onClick: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    val buzz = rememberBuzz()
    LaunchedEffect(armed) { if (armed) { delay(3000); armed = false } }
    Btn(if (armed) ask else text, icon, Look.Danger, modifier, h) { if (armed) { armed = false; buzz.confirm(); onClick() } else { armed = true; buzz.armed() } }
}

@Composable
fun IconBtn(icon: String, label: String, modifier: Modifier = Modifier, size: Dp = 40.dp, fill: Color = Color.Transparent, tint: Color = pal.muted, iconSize: Dp = 20.dp, onClick: () -> Unit) =
    Box(modifier.semantics { contentDescription = label }.tap(deep = true, onClick = onClick).bg(fill, 12.dp).size(size), Alignment.Center) { Icon(icon, tint, iconSize) }

@Composable
fun Chip(text: String, on: Boolean, icon: String? = null, tint: Color = pal.muted, onClick: () -> Unit) {
    val p = pal
    val a by animateFloatAsState(if (on) 1f else 0f, spring(.9f, 700f), label = "chip")
    Row(Modifier.semantics { selected = on }.tap(role = Role.RadioButton, onClick = onClick)
        .drawBehind { rr(lerp(p.card2, p.text, a), size.height / 2) }
        .height(38.dp).padding(start = if (icon != null) 11.dp else 15.dp, end = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Spacer(Modifier.size(17.dp).drawBehind { icon(icon, lerp(tint, p.bg, a), size.width) }); Spacer(Modifier.width(8.dp)) }
        BasicText(text, style = if (on) Ty.smM else Ty.sm, maxLines = 1, color = { lerp(p.muted, p.bg, a) })
    }
}

/** Segmented control. The thumb's leading edge moves faster than its trailing edge, so it stretches as it travels. */
@Composable
fun <T> Seg(options: List<Pair<T, String>>, value: T, modifier: Modifier = Modifier, fill: Boolean = false, onPick: (T) -> Unit) {
    val p = pal
    val buzz = rememberBuzz()
    val at = options.indexOfFirst { it.first == value }.coerceAtLeast(0)
    val l = remember { Animatable(at.toFloat()) }
    val r = remember { Animatable(at.toFloat()) }
    LaunchedEffect(at) {
        val right = at > l.value
        launch { l.animateTo(at.toFloat(), spring(.82f, if (right) 330f else 780f)) }
        launch { r.animateTo(at.toFloat(), spring(.82f, if (right) 780f else 330f)) }
    }
    Layout(content = {
        options.forEachIndexed { i, (v, label) ->
            Box(Modifier.semantics { selected = i == at }.tap(role = Role.Tab) { if (i != at) { buzz.tick(); onPick(v) } }.padding(horizontal = 14.dp), Alignment.Center) {
                BasicText(label, style = Ty.smM, maxLines = 1, color = { lerp(p.muted, p.bg, (1f - abs((l.value + r.value) / 2 - i)).coerceIn(0f, 1f)) })
            }
        }
    }, modifier = modifier.drawBehind {
        rr(p.card2, size.height / 2)
        val pad = 3.dp.toPx(); val w = (size.width - 2 * pad) / options.size
        rr(p.text, size.height / 2 - pad, Offset(pad + l.value * w, pad), Size((r.value - l.value + 1) * w, size.height - 2 * pad))
    }) { ms, c ->
        val pad = 3.dp.roundToPx(); val h = 30.dp.roundToPx()
        val w = if (fill) (c.maxWidth - 2 * pad) / ms.size
        else ms.maxOf { it.maxIntrinsicWidth(h) }.coerceAtMost((c.maxWidth - 2 * pad) / ms.size)
        val ps = ms.map { it.measure(Constraints.fixed(w, h)) }
        layout(w * ms.size + 2 * pad, h + 2 * pad) { ps.forEachIndexed { i, x -> x.place(pad + i * w, pad) } }
    }
}

// ── text input ────────────────────────────────────────────────
@Composable
fun Field(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, icon: String? = null, max: Int = 80,
    focus: FocusRequester? = null, fill: Color = pal.card2, onFocus: (Boolean) -> Unit = {}, phone: Boolean = false, trailing: (@Composable () -> Unit)? = null, onDone: (() -> Unit)? = null,
) {
    val p = pal
    val fm = LocalFocusManager.current
    BasicTextField(value, { if (it.length <= max) onChange(it) }, modifier.then(if (focus != null) Modifier.focusRequester(focus) else Modifier).onFocusChanged { onFocus(it.isFocused) },
        textStyle = Ty.body.copy(color = p.text), singleLine = true, cursorBrush = SolidColor(p.accent),
        keyboardOptions = if (phone) KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done) else KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { fm.clearFocus(); onDone?.invoke() },
        decorationBox = { inner ->
            Row(Modifier.bg(fill, 13.dp).height(46.dp).padding(start = if (icon != null) 13.dp else 15.dp, end = if (trailing != null) 4.dp else 13.dp), verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) { Icon(icon, p.dim, 17.dp); Spacer(Modifier.width(10.dp)) }
                Box(Modifier.weight(1f)) { if (value.isEmpty()) Tx(hint, Ty.body, p.dim, maxLines = 1); inner() }
                trailing?.invoke()
            }
        })
}

// ── page furniture ────────────────────────────────────────────
@Composable
fun CardHead(title: String, sub: String? = null, modifier: Modifier = Modifier, end: (@Composable () -> Unit)? = null) =
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Top) {
        Column(Modifier.weight(1f, fill = false)) {
            Tx(title, Ty.body, pal.muted, maxLines = 1)
            if (sub != null) Tx(sub, Ty.mono, pal.dim, maxLines = 1)
        }
        end?.invoke()
    }

@Composable
fun Link(text: String, onClick: () -> Unit) = Row(Modifier.tap(onClick = onClick).padding(start = 12.dp, top = 1.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
    Tx(text, Ty.sm, pal.muted); Icon("chevR", pal.dim, 15.dp)
}

@Composable
fun Key(color: Color, text: String, dashed: Boolean = false, square: Boolean = false) = Row(verticalAlignment = Alignment.CenterVertically) {
    Spacer(Modifier.size(if (square) 9.dp else 14.dp, 9.dp).drawBehind {
        if (square) rr(color, 2.5.dp.toPx())
        else if (dashed) for (i in 0..2) rr(color, 9f, Offset(i * size.width * .37f, size.height / 2 - 1.dp.toPx()), Size(size.width * .24f, 2.dp.toPx()))
        else rr(color, 9f, Offset(0f, size.height / 2 - 1.dp.toPx()), Size(size.width, 2.dp.toPx()))
    })
    Spacer(Modifier.width(6.dp)); Tx(text, Ty.xs, pal.muted, maxLines = 1)
}

@Composable
fun None(text: String, modifier: Modifier = Modifier) = Tx(text, Ty.body, pal.dim, modifier.padding(vertical = 18.dp))

/** Month title with arrows. Swiping sideways on it changes the month too, and the title slides the way time moves. */
@Composable
fun MonthHead(month: Int, title: String, modifier: Modifier = Modifier, onStep: (Int) -> Unit) {
    val buzz = rememberBuzz()
    val step by rememberUpdatedState(onStep)
    Row(modifier.fillMaxWidth().pointerInput(Unit) {
        var sum = 0f; var fired = false
        detectHorizontalDragGestures(onDragStart = { sum = 0f; fired = false }) { c, d ->
            sum += d; c.consume()
            if (!fired && abs(sum) > 48.dp.toPx()) { fired = true; buzz.tick(); step(if (sum < 0) 1 else -1) }
        }
    }.padding(start = 4.dp, top = 6.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(month to title, Modifier.weight(1f), transitionSpec = {
            val d = if (targetState.first >= initialState.first) 1 else -1
            (slideInHorizontally(spring(.85f, 420f)) { it / 3 * d } + fadeIn(tween(220))) togetherWith (slideOutHorizontally(spring(.9f, 420f)) { -it / 3 * d } + fadeOut(tween(140)))
        }, label = "month") { Tx(it.second, Ty.h1, maxLines = 1) }
        IconBtn("chevL", t("l.prev"), fill = pal.card) { buzz.tick(); onStep(-1) }
        Spacer(Modifier.width(8.dp))
        IconBtn("chevR", t("l.next"), fill = pal.card) { buzz.tick(); onStep(1) }
    }
}

/** Nine dots with one lit. While [busy], a wave runs through them. */
@Composable
fun Mark(size: Dp, busy: Boolean = false, tile: Boolean = true) {
    val p = pal
    val w = remember { Animatable(0f) }
    LaunchedEffect(busy) { if (busy) while (true) { w.snapTo(0f); w.animateTo(1f, tween(1100)) } else w.animateTo(0f, tween(200)) }
    Spacer(Modifier.size(size).drawBehind {
        if (tile) { rr(p.line2, this.size.width * .28f); val o = 1.dp.toPx(); rr(p.card2, this.size.width * .28f - o, Offset(o, o), Size(this.size.width - 2 * o, this.size.height - 2 * o)) }
        val cell = this.size.width * (if (tile) .125f else .22f); val gap = this.size.width * (if (tile) .08f else .17f)
        val o = (this.size.width - 3 * cell - 2 * gap) / 2
        for (i in 0..8) {
            val d = (i % 3 + i / 3) / 4f
            val k = if (w.value == 0f) 0f else (1f - abs(w.value * 1.6f - d - .3f) / .3f).coerceIn(0f, 1f)
            val s = cell * (1f - .45f * k)
            rr(if (i == 5) p.accent else p.text, s * .3f, Offset(o + (i % 3) * (cell + gap) + (cell - s) / 2, o + (i / 3) * (cell + gap) + (cell - s) / 2), Size(s, s), 1f - .65f * k)
        }
    })
}

/** Lays children out in rows of [cols] equal cells. */
@Composable
fun Grid(cols: Int, gap: Dp, modifier: Modifier = Modifier, rowH: Dp? = null, content: @Composable () -> Unit) = Layout(content, modifier) { ms, c ->
    val g = gap.roundToPx(); val w = (c.maxWidth - g * (cols - 1)) / cols
    val rows = ms.chunked(cols).map { row ->
        val h = rowH?.roundToPx() ?: row.maxOf { it.minIntrinsicHeight(w) }
        h to row.map { it.measure(Constraints.fixed(w, h)) }
    }
    layout(c.maxWidth, rows.sumOf { it.first } + g * (rows.size - 1).coerceAtLeast(0)) {
        var y = 0
        for ((h, row) in rows) { row.forEachIndexed { i, x -> x.place(IntOffset(i * (w + g), y)) }; y += h + g }
    }
}
