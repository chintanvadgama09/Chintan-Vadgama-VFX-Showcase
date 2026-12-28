package cvapps.startrack.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.drop
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

val R24 = RoundedCornerShape(24.dp); val R16 = RoundedCornerShape(16.dp); val R12 = RoundedCornerShape(12.dp)

@Composable
fun Card(m: Modifier = Modifier, pad: PaddingValues = PaddingValues(18.dp), fill: Color = pal.card, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    Column((if (onClick != null) m.tap(onClick = onClick) else m).clip(R24).background(fill).padding(pad), content = content)

@Composable
fun Btn(label: String, m: Modifier = Modifier, icon: String? = null, fill: Color = pal.accent, ink: Color = pal.accentInk, enabled: Boolean = true, tall: Boolean = true, onClick: () -> Unit) =
    Row(m.tap(label, enabled = enabled, onClick = onClick).graphicsLayer { alpha = if (enabled) 1f else .4f }.clip(CircleShape).background(fill).defaultMinSize(minHeight = if (tall) 54.dp else 42.dp).padding(horizontal = if (tall) 22.dp else 16.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (icon != null) Ico(icon, 20.dp, ink, w = 2.2f); Fit(label, if (tall) 16 else 14, 600, ink) }
@Composable fun SoftBtn(label: String, m: Modifier = Modifier, icon: String? = null, tall: Boolean = false, onClick: () -> Unit) = Btn(label, m, icon, pal.sunk, pal.ink, tall = tall, onClick = onClick)

@Composable
fun IcoBtn(icon: String, label: String, m: Modifier = Modifier, size: Dp = 44.dp, fill: Color = pal.card, ink: Color = pal.ink, solid: Boolean = false, onClick: () -> Unit) =
    Box(m.size(size).tap(label, deep = true, onClick = onClick).clip(CircleShape).background(fill).semantics { contentDescription = label }, Alignment.Center) { Ico(icon, size * .48f, ink, fill = solid) }

@Composable
fun Chip(label: String, on: Boolean, m: Modifier = Modifier, dot: Color? = null, fill: Color = pal.card, onClick: () -> Unit) {
    val p = pal; val bg by animateColorAsState(if (on) p.ink else fill, tween(180), label = "chip"); val fg by animateColorAsState(if (on) p.bg else p.ink, tween(180), label = "chipInk")
    Row(m.tap(label, onClick = onClick).clip(CircleShape).background(bg).height(40.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (dot != null) Spacer(Modifier.size(8.dp).background(dot, CircleShape)); T(label, 14, 550, fg, lines = 1) }
}

/** Two to four choices with a thumb that slides between them. */
@Composable
fun Seg(options: List<String>, at: Int, m: Modifier = Modifier, fill: Color = pal.sunk, onPick: (Int) -> Unit) {
    val p = pal; val x by animateFloatAsState(at.toFloat(), snappy(), label = "seg"); val buzz = rememberBuzz()
    Row(m.clip(CircleShape).background(fill).height(46.dp).padding(4.dp).drawBehind { val w = size.width / options.size; drawRoundRect(p.ink, Offset(w * x, 0f), Size(w, size.height), CornerRadius(size.height / 2)) }) {
        options.forEachIndexed { i, o -> val c by animateColorAsState(if (i == at) p.bg else p.ink2, tween(160), label = "segInk")
            Box(Modifier.weight(1f).fillMaxHeight().tap(o) { if (i != at) { buzz.tick(); onPick(i) } }, Alignment.Center) { Fit(o, 14, 600, c, Modifier.padding(horizontal = 3.dp)) } } }
}

@Composable
fun Switch(on: Boolean, m: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val p = pal; val x by animateFloatAsState(if (on) 1f else 0f, spring(.7f, 600f), label = "switch"); val c by animateColorAsState(if (on) p.accent else p.sunk, tween(160), label = "track"); val buzz = rememberBuzz()
    Spacer(m.size(52.dp, 32.dp).tap { buzz.tick(); onChange(!on) }.drawBehind { drawRoundRect(c, cornerRadius = CornerRadius(size.height)); drawCircle(if (on) p.accentInk else p.ink3, 11.dp.toPx() * (.86f + .14f * x), Offset(16.dp.toPx() + (size.width - 32.dp.toPx()) * x, size.height / 2)) })
}

/** A number that rolls to its new value. */
@Composable
fun rolling(v: Float, ms: Int = 700): Float { val active = LocalActive.current.value; val a by animateFloatAsState(if (active) v else 0f, tween(ms, easing = EaseOdo), label = "roll"); return a }

/** 0 to 1 and beyond. Past the limit it turns coral and the bar shows where the limit was. */
@Composable
fun Meter(v: Float, c: Color, m: Modifier = Modifier, limit: Boolean = false, h: Dp = 8.dp) {
    val p = pal; val a by animateFloatAsState(if (LocalActive.current.value) v.coerceIn(0f, 2f) else 0f, tween(850, easing = EaseOdo), label = "meter")
    Spacer(m.fillMaxWidth().height(h).drawBehind {
        val r = CornerRadius(size.height / 2); drawRoundRect(p.sunk, cornerRadius = r); if (a <= .002f) return@drawBehind
        val over = limit && a > 1f; val w = (size.width * a.coerceAtMost(1f)).coerceAtLeast(size.height); drawRoundRect(if (over) p.warn else c, size = Size(w, size.height), cornerRadius = r)
        if (over) { val x = size.width / a; drawRect(p.card, Offset(x - 1.5f * density, 0f), Size(3f * density, size.height)) }
    })
}

@Composable
fun Title(s: String, m: Modifier = Modifier, right: @Composable (RowScope.() -> Unit)? = null) = Row(m.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(s, 19, 650, lines = 1); if (right != null) Row(verticalAlignment = Alignment.CenterVertically, content = right) }

@Composable
fun Field(v: String, onV: (String) -> Unit, hint: String, m: Modifier = Modifier, number: Boolean = false, icon: String? = null, unit: String? = null, fill: Color = pal.sunk, focus: FocusRequester? = null, action: ImeAction = ImeAction.Done, onDone: () -> Unit = {}) {
    val p = pal; val fm = LocalFocusManager.current
    // Keeps the cursor where it is, and selects a number when you tap it, so typing replaces it.
    var tf by remember { mutableStateOf(TextFieldValue(v, TextRange(v.length))) }; if (tf.text != v) tf = TextFieldValue(v, TextRange(v.length))
    BasicTextField(tf, { x -> val t = if (number) x.text.replace(',', '.').filterIndexed { i, c -> c.isDigit() || c == '.' && x.text.replace(',', '.').indexOf('.') == i }.take(7) else x.text; tf = x.copy(text = t, selection = TextRange(min(x.selection.start, t.length), min(x.selection.end, t.length))); if (t != v) onV(t) },
        (if (focus != null) m.focusRequester(focus) else m).onFocusSelect(number) { tf = tf.copy(selection = TextRange(0, tf.text.length)) }.clip(R16).background(fill).height(52.dp).padding(horizontal = 16.dp), textStyle = style(16, 500, p.ink), singleLine = true, cursorBrush = SolidColor(p.accentText),
        keyboardOptions = KeyboardOptions(capitalization = if (number) KeyboardCapitalization.None else KeyboardCapitalization.Sentences, keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text, imeAction = action), keyboardActions = KeyboardActions(onDone = { fm.clearFocus(); onDone() }, onSearch = { fm.clearFocus(); onDone() }, onNext = { fm.moveFocus(FocusDirection.Next) })) { inner ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (icon != null) Ico(icon, 20.dp, p.ink2)
            Box(Modifier.weight(1f)) { if (v.isEmpty()) T(hint, 16, 400, p.ink3, lines = 1); inner() }; if (unit != null) T(unit, 14, 500, p.ink2) } }
}
@Composable private fun Modifier.onFocusSelect(on: Boolean, f: () -> Unit): Modifier { if (!on) return this; val g by rememberUpdatedState(f); var had by remember { mutableStateOf(false) }
    LaunchedEffect(had) { if (had) { delay(60); g() } }
    return onFocusChanged { had = it.isFocused } }

/** The dial for weight and height: drag it, or flick it, and it clicks from mark to mark. */
@Composable
fun Dial(value: Float, from: Float, to: Float, step: Float, big: Int, m: Modifier = Modifier, label: (Float) -> String = { f0(it) }, onChange: (Float) -> Unit) {
    val p = pal; val n = ((to - from) / step).roundToInt() + 1; val gap = 12.dp; val buzz = rememberBuzz(); val set by rememberUpdatedState(onChange)
    val start = remember { ((value - from) / step).roundToInt().coerceIn(0, n - 1) }
    BoxWithConstraints(m.fillMaxWidth().height(92.dp)) {
        val side = maxWidth / 2 - gap / 2; val st = rememberLazyListState(start); val gapPx = with(LocalDensity.current) { gap.toPx() }
        val at by remember { derivedStateOf { (st.firstVisibleItemIndex + (st.firstVisibleItemScrollOffset / gapPx)).roundToInt().coerceIn(0, n - 1) } }
        LaunchedEffect(st) { snapshotFlow { at }.drop(1).collect { buzz.tick(); set(((from + it * step) * 10).roundToInt() / 10f) } }
        LazyRow(Modifier.fillMaxWidth().fillMaxHeight().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(Brush.horizontalGradient(0f to Color.Transparent, .3f to Color.Black, .7f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn) }, st, PaddingValues(horizontal = side), flingBehavior = rememberSnapFlingBehavior(st)) {
            items(n) { i -> Column(Modifier.width(gap).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                val major = i % big == 0; val half = big % 2 == 0 && i % (big / 2) == 0
                Spacer(Modifier.width(2.dp).height(if (major) 42.dp else if (half) 30.dp else 20.dp).background(if (major) p.ink2 else p.line, CircleShape))
                if (major) Box(Modifier.offset(y = 8.dp).graphicsLayer { clip = false }.width(gap), Alignment.Center) { T(label(from + i * step), 12, 500, p.ink3, Modifier.wide(), TextAlign.Center, 1) } } }
        }
        Spacer(Modifier.align(Alignment.TopCenter).width(4.dp).height(46.dp).background(p.accent, CircleShape))
    }
}
/** Lets a short label be wider than its narrow slot. */
private fun Modifier.wide() = layout { x, c -> val r = x.measure(c.copy(minWidth = 0, maxWidth = 200.dp.roundToPx())); layout(c.maxWidth, r.height) { r.place((c.maxWidth - r.width) / 2, 0) } }
/** Reaches [by] over the padding on both sides, for a row that scrolls out of the page. */
fun Modifier.bleed(by: Dp) = layout { x, c -> val o = by.roundToPx(); val w = c.maxWidth + 2 * o; val r = x.measure(c.copy(minWidth = w, maxWidth = w)); layout(c.maxWidth, r.height) { r.place(-o, 0) } }
/** Clear of the keyboard and of the system bar at the bottom. */
@Composable fun Modifier.imeNav() = windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))

/** A score out of 10 in its colour. */
@Composable
fun Score(s: Float?, m: Modifier = Modifier, size: Dp = 40.dp) { val p = pal; if (s == null) return
    Box(m.size(size).clip(RoundedCornerShape(size * .32f)).background(p.score(s)).semantics { contentDescription = "Rated ${f1(s)} out of 10" }, Alignment.Center) { T(if (s >= 10) "10" else "%.1f".format(s), (size.value * .38f).roundToInt(), 750, p.scoreInk(s), lines = 1) } }

@Composable fun Sheet(title: String, sub: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().imeNav().padding(horizontal = 20.dp).padding(bottom = 18.dp)) {
    Spacer(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp, bottom = 16.dp).size(38.dp, 4.dp).background(pal.line, CircleShape))
    T(title, 24, 700, lines = 2); if (sub != null) T(sub, 14, 400, pal.ink2, Modifier.padding(top = 2.dp)); Spacer(Modifier.height(18.dp)); content() }

@Composable
fun Empty(icon: String, title: String, sub: String, m: Modifier = Modifier, action: String? = null, onClick: () -> Unit = {}) = Column(m.fillMaxWidth().padding(vertical = 28.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(56.dp).background(pal.sunk, CircleShape), Alignment.Center) { Ico(icon, 26.dp, pal.ink2) }; Spacer(Modifier.height(14.dp)); T(title, 17, 650, align = TextAlign.Center); T(sub, 14, 400, pal.ink2, Modifier.padding(top = 4.dp), TextAlign.Center)
    if (action != null) { Spacer(Modifier.height(16.dp)); Btn(action, tall = false, onClick = onClick) } }

@Composable
fun Line(m: Modifier = Modifier) = Spacer(m.fillMaxWidth().height(1.dp).background(pal.line))
