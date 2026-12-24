package cvapps.startrack.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.startrack.Remind
import cvapps.startrack.data.Catalog
import cvapps.startrack.data.Combo
import cvapps.startrack.data.Entry
import cvapps.startrack.data.Food
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Meal
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Tint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Asks Android for notifications at the moment they are needed, and runs what was given once they are allowed. */
@Composable
fun rememberNotify(): (() -> Unit) -> Unit { val ctx = LocalContext.current; val then = remember { arrayOfNulls<() -> Unit>(1) }
    // Refused before, Android does not ask again. Then only the phone's settings help.
    fun off() = Say.it("Notifications are off for Star Track", "Settings") { runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (Remind.allowed(ctx)) then[0]?.invoke() else off() }
    return { f -> if (Remind.allowed(ctx)) f() else if (Build.VERSION.SDK_INT < 33) off() else { then[0] = f; ask.launch(Manifest.permission.POST_NOTIFICATIONS) } } }

/** India's own marks: a green dot for vegetarian, a brown triangle for meat and fish, and amber for egg. Nothing when it is not certain. */
@Composable
fun KindMark(k: Int?, m: Modifier = Modifier, size: Dp = 13.dp) { if (k == null) return; val c = when (k) { 0 -> Color(0xFF1FA34A); 1 -> Color(0xFFDB9A00); else -> Color(0xFFB5532A) }
    Spacer(m.size(size).semantics { contentDescription = when (k) { 0 -> "Vegetarian"; 1 -> "Has egg"; else -> "Not vegetarian" } }.drawBehind { val w = this.size.width; drawRoundRect(c, Offset(w * .06f, w * .06f), Size(w * .88f, w * .88f), CornerRadius(w * .16f), style = Stroke(w * .12f))
        if (k == 2) drawPath(Path().apply { moveTo(w * .5f, w * .26f); lineTo(w * .76f, w * .72f); lineTo(w * .24f, w * .72f); close() }, c) else drawCircle(c, w * .24f) }) }

/** Same kind of food, clearly better score. Worked out off the main thread. */
@Composable
fun Better(f: Food, score: Float?, m: Modifier = Modifier, side: Dp = 18.dp, open: (Food) -> Unit) { val p = pal; val diet = Hub.profile.diet; val cat = Hub.catalog
    val l by produceState(emptyList<Food>(), f.name, f.cat, f.ml, score, diet, cat) { value = if (score == null) emptyList() else withContext(Dispatchers.Default) { Catalog.better(f, score, diet) } }
    if (l.isEmpty()) return
    Column(m.fillMaxWidth().padding(vertical = 14.dp)) { T("Better picks", 18, 650, m = Modifier.padding(horizontal = side)); T("Same shelf, higher score", 13, 400, p.ink2, Modifier.padding(start = side, end = side, bottom = 6.dp))
        l.forEach { x -> Row(Modifier.fillMaxWidth().tap { open(x) }.padding(horizontal = side, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Score(x.rating?.score, size = 38.dp); Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { T(x.name, 15, 600, m = Modifier.weight(1f, false), lines = 1); KindMark(x.kind) }; T("${f0(x.n[Nu.KCAL])} kcal per 100 ${x.u}", 13, 400, p.ink2, lines = 1) }; Ico("next", 16.dp, p.ink3) } } } }

// ── saved meals ───────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun Items(l: List<Entry>) { val p = pal; l.forEach { e -> Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), Arrangement.spacedBy(12.dp)) { T(e.name, 15, 550, m = Modifier.weight(1f), lines = 1); T("${f1(e.amount)} ${if (e.ml) "ml" else "g"}", 14, 450, p.ink2); T("${f0(e.n[Nu.KCAL])} kcal", 14, 600) } } }

@Composable
fun KeepSheet(items: List<Entry>, meal: Meal) { val close = LocalClose.current; val buzz = rememberBuzz(); var name by remember { mutableStateOf("") }; val hint = "My usual ${meal.label.lowercase()}"
    Sheet("Save as a meal", "Next time it is one tap to log all of it") { Field(name, { name = it.take(40) }, hint, Modifier.fillMaxWidth()); Spacer(Modifier.height(10.dp)); Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) { Items(items) }
        Btn("Save", Modifier.fillMaxWidth().padding(top = 14.dp)) { buzz.confirm(); Hub.keep(Combo(Hub.newId(), name.trim().ifEmpty { hint }, items)); Say.it("Saved. Find it when you add food."); close() } } }

@Composable
fun MealSheet(c: Combo, meal: Meal, day: Int) { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz()
    Sheet(c.name, "${c.items.size} foods, ${f0(c.kcal)} kcal") { Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) { Items(c.items) }
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { IcoBtn("trash", "Delete", size = 54.dp, fill = p.sunk, ink = p.warnText) { Hub.remove(c); close(); Say.it("${c.name} removed", "Undo") { Hub.keep(c) } }; Btn("Add to ${meal.label.lowercase()}", Modifier.weight(1f)) { buzz.confirm(); Hub.log(c, meal, day); Say.it("${c.name} added to ${meal.label.lowercase()}"); close() } } } }

@Composable
fun ComboRow(c: Combo, onAdd: () -> Unit, onClick: () -> Unit) { val p = pal
    Row(Modifier.fillMaxWidth().tap(onClick = onClick).padding(start = 20.dp, end = 16.dp, top = 9.dp, bottom = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(40.dp).background(p.sunk, R12), Alignment.Center) { Ico("foods", 22.dp, p.ink2) }
        Column(Modifier.weight(1f)) { T(c.name, 15, 600, lines = 1); T(c.items.joinToString(", ") { it.name }, 13, 400, p.ink2, lines = 1) }; Amount(f0(c.kcal), "kcal", 15, 650); IcoBtn("plus", "Add ${c.name}", size = 38.dp, fill = p.sunk, onClick = onAdd) } }

// ── accent colours ────────────────────────────────────────────────────────────────────────────────────
@Composable
fun AccentPicker() { val p = pal; val v = LocalView.current; val buzz = rememberBuzz(); val now = Hub.accent
    fun pick(id: Int, at: Offset?) { if (id != Hub.accent) { buzz.confirm(); Wipe.run(v, at) { Hub.accent(id) } } }
    Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 12.dp), Arrangement.SpaceBetween) { T("Accent", 15, 600); T(when { now == Tint.WALL -> "Wallpaper"; now >= Tint.OWN -> "Your own"; else -> Tint.NAMES[now.coerceIn(0, 9)] }, 14, 500, p.ink2) }
    Tint.NAMES.indices.chunked(5).forEach { r -> Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.SpaceBetween) { r.forEach { i -> val look = remember(i, p.dark) { Tint.look(i, p.dark) }; val a = rememberAnchor(); val on = now == i
        Box(Modifier.size(50.dp).anchor(a).tap(Tint.NAMES[i], deep = true) { pick(i, a.rect?.center) }.semantics { contentDescription = Tint.NAMES[i] }.then(if (on) Modifier.border(2.5.dp, p.ink, CircleShape) else Modifier).padding(5.dp).background(Color(look.fill), CircleShape), Alignment.Center) { if (on) Ico("check", 20.dp, Color(look.ink), w = 2.6f) } } } }
    if (Build.VERSION.SDK_INT >= 31) { val a = rememberAnchor(); Row(Modifier.fillMaxWidth().padding(top = 4.dp).anchor(a), Arrangement.SpaceBetween, Alignment.CenterVertically) { Column { T("Match my wallpaper", 15, 600); T("Changes with it", 13, 400, p.ink2) }; Switch(now == Tint.WALL) { on -> pick(if (on) Tint.WALL else 0, a.rect?.centerRight) } } }
    // Any hue at all. It is applied when you let go, so dragging stays smooth.
    var h by remember(now) { mutableFloatStateOf(Tint.hue(Hub.hue).toFloat()) }; val a = rememberAnchor(); val stops = remember(p.dark) { (0..71).map { Color(Tint.look(Tint.OWN + it * 5, p.dark).fill) } }
    T("Or pick your own", 15, 600, m = Modifier.padding(top = 16.dp, bottom = 10.dp))
    Spacer(Modifier.fillMaxWidth().height(40.dp).anchor(a).semantics { contentDescription = "Accent hue" }
        .pointerInput(now) { detectTapGestures { o -> h = (o.x / size.width * 359).coerceIn(0f, 359f); pick(Tint.OWN + h.toInt(), a.rect?.let { it.topLeft + o }) } }
        .pointerInput(now) { var last = Offset.Zero; detectHorizontalDragGestures(onDragEnd = { pick(Tint.OWN + h.toInt(), a.rect?.let { it.topLeft + last }) }) { c, _ -> last = c.position; val was = h.toInt() / 15; h = (c.position.x / size.width * 359).coerceIn(0f, 359f); if (h.toInt() / 15 != was) buzz.tick() } }
        .drawBehind { val y = size.height / 2; val t = 14.dp.toPx(); val w = (size.width - t) / stops.size; drawCircle(stops.first(), t / 2, Offset(t / 2, y)); drawCircle(stops.last(), t / 2, Offset(size.width - t / 2, y)); stops.forEachIndexed { i, c -> drawRect(c, Offset(t / 2 + w * i, y - t / 2), Size(w + .5f, t)) }; val x = (h / 359 * size.width).coerceIn(15.dp.toPx(), size.width - 15.dp.toPx())
            drawCircle(p.card, 17.dp.toPx(), Offset(x, y)); drawCircle(Color(Tint.look(Tint.OWN + h.toInt(), p.dark).fill), 13.dp.toPx(), Offset(x, y)) }) }
