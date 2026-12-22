package cvapps.startrack.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Catalog
import cvapps.startrack.data.Combo
import cvapps.startrack.data.Entry
import cvapps.startrack.data.Food
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Meal
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Port
import cvapps.startrack.data.date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ── diary ─────────────────────────────────────────────────────────────────────────────────────────────
@Composable
fun Diary() {
    val p = pal; val d = Hub.day; val all = Hub.entries(d); val n = remember(Hub.log, d) { Hub.total(d) }
    LazyColumn(Modifier.fillMaxSize(), tabList(Tab.Diary), pagePad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("title") { Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(dayName(d), 28, 750, m = Modifier.weight(1f), lines = 1); if (d != Hub.now) SoftBtn("Today") { Hub.day = Hub.now }; IcoBtn("trends", "Trends") { Nav.open(Page.Trends) } } }
        item("week") { WeekStrip() }
        item("totals") { Card(Modifier.padding(horizontal = 16.dp).reveal("totals"), onClick = { Nav.open(Page.AllNutrients) }) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Amount(f0(rolling(n[Nu.KCAL])), "/ ${f0(Hub.goal(d))} kcal", 30, 750); Row(verticalAlignment = Alignment.CenterVertically) { T("All nutrients", 13, 600, p.ink2); Ico("next", 16.dp, p.ink3) } }
            Spacer(Modifier.height(16.dp))
            listOf(Nu.PROTEIN, Nu.CARB, Nu.FAT, Nu.SAT, Nu.SUGAR, Nu.ADDED, Nu.SODIUM, Nu.FIBRE).chunked(2).forEach { r -> Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(20.dp)) { r.forEach { u -> val g = Hub.plan.of(u); Column(Modifier.weight(1f)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T(u.label, 13, 450, p.ink2, lines = 1); T("${amt(n[u], u)} ${u.unit}", 13, 650, if (u.cap && n[u] > g) p.warnText else p.ink, lines = 1) }; Meter(n[u] / g, p.nu(u), Modifier.padding(top = 6.dp), u.cap, 6.dp) } } } }
        } }
        if (all.isEmpty()) item("empty") { val y = Hub.entries(d - 1); Card(Modifier.padding(horizontal = 16.dp)) { Empty("diary", "Nothing logged", if (y.isEmpty()) "Add a meal below, or scan a pack." else "Same as the day before? Copy it over and adjust.", action = if (y.isEmpty()) null else "Copy ${y.size} items from the day before") { Hub.copy(d - 1, d); Say.it("Copied ${y.size} items") } } }
        Meal.entries.forEach { ml -> val e = all.filter { it.meal == ml }
            item("h$ml") { val a = rememberAnchor(); Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) { Ico(ml.icon, 20.dp, p.ink2); T(ml.label, 18, 650, m = Modifier.padding(start = 10.dp).weight(1f)); if (e.isNotEmpty()) Amount(f0(e.fold(0f) { s, x -> s + x.n[Nu.KCAL] }), "kcal", 15, 600, m = Modifier.padding(end = 12.dp)); if (e.size > 1) IcoBtn("keep", "Save ${ml.label} as a meal", Modifier.padding(end = 8.dp), size = 38.dp, ink = p.ink2) { Nav.open(Page.Keep(e, ml)) }; Box(Modifier.anchor(a)) { IcoBtn("plus", "Add to ${ml.label}", size = 38.dp) { Nav.open(Page.Add(ml, d), a.rect, 19.dp, p.card) } } } }
            items(e, { "e${it.id}" }) { x -> EntryRow(x, Modifier.animateItem()) }
        }
        item("move") { MoveCard(d, Modifier.padding(horizontal = 16.dp).padding(top = 8.dp)) }
    }
}

/** Swipe left to delete. The row follows the finger and clicks when it is far enough. */
@Composable
private fun EntryRow(e: Entry, m: Modifier) {
    val p = pal; val x = remember { Animatable(0f) }; val scope = rememberCoroutineScope(); val buzz = rememberBuzz(); var armed by remember { mutableStateOf(false) }; val reach = with(androidx.compose.ui.platform.LocalDensity.current) { 120.dp.toPx() }
    Box(m.padding(horizontal = 16.dp).drawBehind { if (x.value < -1f) { drawRoundRect(p.warn, cornerRadius = CornerRadius(24.dp.toPx())); icon("trash", androidx.compose.ui.graphics.Color.White, 22.dp.toPx() * (if (armed) 1.2f else 1f), Offset(size.width - 44.dp.toPx(), size.height / 2 - 11.dp.toPx()), 2f, min(1f, -x.value / 60.dp.toPx())) } }) {
        Row(Modifier.offset { IntOffset(x.value.roundToInt(), 0) }.draggable(rememberDraggableState { dx -> val v = (x.value + dx).coerceAtMost(0f); scope.launch { x.snapTo(v) }; val far = v < -reach; if (far != armed) { armed = far; if (far) buzz.armed() } }, Orientation.Horizontal, onDragStopped = { if (armed) { x.animateTo(-2400f, tween(200)); Hub.remove(e); Say.it("${e.name} removed", "Undo") { Hub.put(e) } } else x.animateTo(0f, snappy()); armed = false })
            .fillMaxWidth().tap { Nav.open(Page.Eat(Hub.food(e.food) ?: Food(e.food, e.name, "", "", e.ml, "serving", e.amount, "", if (e.amount > 0) e.n * (100f / e.amount) else e.n), entry = e)) }.clip(R24).background(p.card).padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Score(e.score, size = 38.dp); Column(Modifier.weight(1f)) { T(e.name, 15, 600, lines = 1); T("${f1(e.amount)} ${if (e.ml) "ml" else "g"}  \u00b7  P ${f0(e.n[Nu.PROTEIN])}  C ${f0(e.n[Nu.CARB])}  F ${f0(e.n[Nu.FAT])}", 13, 400, p.ink2, lines = 1) }
            Column(horizontalAlignment = Alignment.End) { T(f0(e.n[Nu.KCAL]), 17, 700); if (e.n[Nu.SODIUM] >= 1) T("${f0(e.n[Nu.SODIUM])} mg Na", 12, 450, p.ink3) }
        }
    }
}

// ── foods ─────────────────────────────────────────────────────────────────────────────────────────────
@Composable
fun FoodRow(f: Food, m: Modifier = Modifier, amount: Float = f.grams, onAdd: (() -> Unit)?, onClick: () -> Unit) {
    val p = pal
    Row(m.fillMaxWidth().tap(onClick = onClick).padding(start = 20.dp, end = 16.dp, top = 9.dp, bottom = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        val r = f.rating?.score; if (r != null) Score(r, size = 40.dp) else Box(Modifier.size(40.dp).background(p.sunk, R12))
        Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically) { T(f.name, 15, 600, m = Modifier.weight(1f, false), lines = 1); if (f.id in Hub.stars) Ico("star", 13.dp, p.amber, Modifier.padding(start = 5.dp), fill = true); KindMark(f.kind, Modifier.padding(start = 6.dp)) }
            T((if (f.mine && f.brand.isNotEmpty()) f.brand + "  \u00b7  " else "") + "${f.serving}, ${f1(amount)} ${f.u}" + if (f.alt.isNotEmpty() && !f.packaged) "  \u00b7  ${f.alt}" else "", 13, 400, p.ink2, lines = 1) }
        Amount(f0(f.n[Nu.KCAL] * amount / 100), "kcal", 15, 650)
        if (onAdd != null) IcoBtn("plus", "Add ${f.name}", size = 38.dp, fill = p.sunk, onClick = onAdd)
    }
}

/** Runs the search off the main thread, a moment after typing stops. */
@Composable
private fun rememberHits(q: String, cat: String?) = produceState<List<Food>?>(null, q, cat, Hub.mine, Hub.catalog, Hub.profile.diet) { if (q.isBlank() && cat == null) { value = null; return@produceState }; if (q.isNotBlank()) delay(70); val mine = Hub.mine; val diet = Hub.profile.diet; value = withContext(Dispatchers.Default) { Catalog.search(q, cat, mine, diet = diet) } }

@Composable
fun Foods() {
    val p = pal; var q by remember { mutableStateOf("") }; var cat by remember { mutableStateOf<String?>(null) }; val hits by rememberHits(q, cat); val st = tabList(Tab.Foods); val buzz = rememberBuzz()
    LaunchedEffect(q, cat) { if (hits != null) st.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), st, pagePad()) {
        item("title") { Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T("Foods", 28, 750); T("${f0((Hub.catalog + Hub.mine.size).toFloat())} foods", 13, 500, p.ink2) } }
        item("search") { Field(q, { q = it }, "Search dal, thepla, Kurkure\u2026", Modifier.padding(horizontal = 16.dp, vertical = 12.dp), icon = "search", fill = p.card, action = ImeAction.Search) }
        if (q.isBlank()) item("mine") { MyDatabase(Modifier.reveal("mine")) }
        item("cats") { CatRow(cat) { cat = it } }
        fun where() = Meal.now().label.lowercase() + if (Hub.day != Hub.now) ", ${dayIn(Hub.day)}" else ""
        foodList(q, cat, hits, { f -> Nav.open(Page.Eat(f)) }, { c, open -> if (open) Nav.open(Page.Saved(c, Meal.now(), Hub.day)) else { buzz.confirm(); Hub.log(c, Meal.now()); Say.it("${c.name} added to ${where()}") } }) { f, a -> buzz.confirm(); Hub.add(f, a, Meal.now()); Say.it("${f.name} added to ${where()}") }
    }
}
@Composable private fun CatRow(cat: String?, pick: (String?) -> Unit) = LazyRow(Modifier.padding(vertical = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(Catalog.cats) { c -> Chip(c, cat == c) { pick(if (cat == c) null else c) } } }

private fun LazyListScope.foodList(q: String, cat: String?, hits: List<Food>?, open: (Food) -> Unit, combo: (Combo, Boolean) -> Unit, add: (Food, Float) -> Unit) {
    val saved = if (cat != null) emptyList() else if (q.isBlank()) Hub.combos else Hub.combos.filter { it.name.contains(q.trim(), true) }
    if (saved.isNotEmpty()) { item("hc") { T("Your meals", 18, 650, m = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp)) }; items(saved, { "c" + it.id }) { c -> ComboRow(c, { combo(c, false) }) { combo(c, true) } } }
    if (q.isBlank() && cat == null) {
        val usual = Hub.usual(); val stars = Hub.stars.mapNotNull { Hub.food(it) }
        if (stars.isNotEmpty()) { item("hs") { T("Starred", 18, 650, m = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp)) }; items(stars, { "s" + it.id }) { f -> val a = Hub.lastAmount(f.id) ?: f.grams; FoodRow(f, amount = a, onAdd = { add(f, a) }) { open(f) } } }
        if (usual.isNotEmpty()) { item("hu") { T("You eat these often", 18, 650, m = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp)) }; items(usual, { "u" + it.first.id }) { (f, a) -> FoodRow(f, amount = a, onAdd = { add(f, a) }) { open(f) } } }
        val start = listOf("ASC096", "u20045", "ASC165", "u1116", "BFP044", "ASC144", "ASC001", "u1129", "u9040", "e0", "ASC361").mapNotNull { Catalog.byId(it) }
        if (usual.size < 5) { item("hp") { T("Good places to start", 18, 650, m = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp)) }; items(start.distinctBy { it.id }.filter { f -> usual.none { it.first.id == f.id } }, { "p" + it.id }) { f -> FoodRow(f, onAdd = { add(f, f.grams) }) { open(f) } } }
    } else if (hits != null && hits.isEmpty() && saved.isEmpty()) item("none") { Empty("search", "No match for \u201c$q\u201d", "Scan its label, or type the values in once and it is yours to reuse.", action = "Add it by hand") { Nav.open(Page.Edit(Food("", q.trim().replaceFirstChar { it.uppercase() }, "", "Packaged", false, "serving", 100f, "", cvapps.startrack.data.Nutri.EMPTY))) } }
    else if (hits != null) items(hits, { "f" + it.id }) { f -> FoodRow(f, onAdd = { add(f, f.grams) }) { open(f) } }
}

@Composable
private fun MyDatabase(m: Modifier) {
    val p = pal; val mine = Hub.mine; val io = rememberFiles(); var more by remember { mutableStateOf(false) }; val a = rememberAnchor()
    Column(m.padding(horizontal = 16.dp).clip(R24).background(p.card).padding(vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Your database", 18, 650); T(if (mine.isEmpty()) "Packs you scan are kept here" else "${mine.size} saved. Always first in search.", 13, 400, p.ink2, lines = 1) }
            Box(Modifier.anchor(a)) { IcoBtn("scan", "Scan a pack", size = 40.dp, fill = p.accent, ink = p.accentInk) { Nav.open(Page.Scan, a.rect, 20.dp, p.accent, "scan") } }; Spacer(Modifier.width(8.dp)); IcoBtn("plus", "Type one in", size = 40.dp, fill = p.sunk) { Nav.open(Page.Edit(null)) } }
        if (mine.isNotEmpty()) LazyRow(Modifier.padding(top = 14.dp), contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(mine, { it.id }) { f -> Column(Modifier.animateItem().width(138.dp).tap { Nav.open(Page.Eat(f)) }.clip(R16).background(p.sunk).padding(12.dp)) { Score(f.rating?.score, size = 34.dp); if (f.rating == null) Spacer(Modifier.height(34.dp)); T(f.name, 14, 600, m = Modifier.padding(top = 10.dp).height(37.dp), lines = 2); T("${f0(f.n[Nu.KCAL])} kcal / 100 ${f.u}", 12, 450, p.ink2, lines = 1) } } }
        Row(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("Import", Modifier.weight(1f), "down2") { io.open() }; SoftBtn("Export", Modifier.weight(1f), "up2") { if (mine.isEmpty()) Say.it("Nothing to export yet") else more = !more } }
        if (more) Row(Modifier.padding(start = 18.dp, end = 18.dp, top = 8.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("Star Track file", Modifier.weight(1f)) { more = false; io.save("star-track-foods.json", "application/json") { Hub.export(true) } }; SoftBtn("Excel / CSV", Modifier.weight(1f)) { more = false; io.save("star-track-foods.csv", "text/csv") { Port.csv(Hub.mine) } } }
    }
}

/** Opens and saves files through Android's own picker, so Google Drive and WhatsApp folders work and no storage permission is needed. */
class Files(val open: () -> Unit, private val saver: (String, String, () -> String) -> Unit) { fun save(name: String, type: String, text: () -> String) = saver(name, type, text) }
@Composable
fun rememberFiles(onSaved: () -> Unit = {}): Files {
    val ctx = LocalContext.current.applicationContext; val scope = rememberCoroutineScope(); var pending by remember { mutableStateOf<(() -> String)?>(null) }
    val get = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { val t = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(u)!!.use { it.readBytes() }.let { b -> require(b.size < 40_000_000); String(b, Charsets.UTF_8) } }.getOrNull() }; if (t == null) Say.it("Could not open that file") else Hub.import(t) { Say.it(it) } } }
    val done: (Uri?) -> Unit = { u -> val f = pending; pending = null; if (u != null && f != null) scope.launch { val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(u, "wt")!!.use { it.write(f().toByteArray()) } }.isSuccess }; if (ok) onSaved(); Say.it(if (ok) "Saved" else "Could not save there") } }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json"), done); val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv"), done)
    return remember(get, json, csv) { Files({ get.launch(arrayOf("application/json", "text/*", "application/octet-stream", "application/vnd.ms-excel")) }) { n, t, f -> pending = f; if (t == "text/csv") csv.launch(n) else json.launch(n) } }
}

/** Adding to a meal: search on top, what you usually eat below it. */
@Composable
fun AddPage(meal0: Meal, day: Int) {
    val p = pal; val close = LocalClose.current; var meal by remember { mutableStateOf(meal0) }; var q by remember { mutableStateOf("") }; var cat by remember { mutableStateOf<String?>(null) }; val hits by rememberHits(q, cat); val st = rememberLazyListState(); val buzz = rememberBuzz()
    val added = remember { androidx.compose.runtime.mutableIntStateOf(0) }; val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(q, cat) { st.scrollToItem(0) }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); Column(Modifier.weight(1f)) { T("Add to ${meal.label.lowercase()}", 20, 700, lines = 1); if (day != Hub.now) T(dayName(day), 13, 450, p.ink2) }; if (added.intValue > 0) Btn("Done (${added.intValue})", tall = false, onClick = close) else IcoBtn("scan", "Scan", fill = p.accent, ink = p.accentInk) { close(); Nav.open(Page.Scan) } }
        Seg(Meal.entries.map { it.label }, meal.ordinal, Modifier.padding(horizontal = 16.dp), p.card) { meal = Meal.entries[it] }
        Field(q, { q = it }, "Search ${f0((Hub.catalog + Hub.mine.size).toFloat())} foods", Modifier.padding(horizontal = 16.dp, vertical = 10.dp), icon = "search", fill = p.card, focus = fr, action = ImeAction.Search)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), st, PaddingValues(bottom = 20.dp)) { item("cats") { CatRow(cat) { cat = it } }
            foodList(q, cat, hits, { f -> Hub.day = day; Nav.open(Page.Eat(f, meal)) }, { c, open -> if (open) Nav.open(Page.Saved(c, meal, day)) else { buzz.confirm(); Hub.log(c, meal, day); added.intValue += c.items.size; Say.it("${c.name} added") } }) { f, a -> buzz.confirm(); Hub.add(f, a, meal, day); added.intValue++; Say.it("${f.name} added") } }
    }
}

// ── trends ────────────────────────────────────────────────────────────────────────────────────────────
/** Trends, as a page of its own: opened from the chart button on Home and the Diary, from a tip, or from one nutrient. */
@Composable
fun TrendsPage() { val p = pal; val close = LocalClose.current
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); T("Trends", 20, 700) }
        Box(Modifier.weight(1f)) { Trends() } } }

@Composable
private fun Trends() {
    val p = pal; var range by remember { mutableStateOf(0) }; var nu by remember { mutableStateOf(Nu.KCAL) }; Nav.metric?.let { nu = it; Nav.metric = null }
    val days = listOf(7, 30, 91)[range]; val now = Hub.now; val log = Hub.log; var picked by remember(range, nu) { mutableStateOf<Int?>(null) }
    val per = remember(log, days, nu) { (now - days + 1..now).map { d -> d to Hub.total(d)[nu] } }
    val bars = remember(per, range) { if (range < 2) per.map { it.second } else per.chunked(7).map { w -> w.filter { it.second > 0 }.map { it.second }.let { if (it.isEmpty()) 0f else it.average().toFloat() } } }
    val labels = remember(per, range) { if (range == 0) per.map { (d, _) -> d.dateLetter() } else if (range == 1) per.mapIndexed { i, (d, _) -> if ((per.size - 1 - i) % 7 == 0) d.short() else "" } else per.chunked(7).mapIndexed { i, w -> if (i % 4 == 0) w.first().first.short() else "" } }
    val logged = per.filter { it.second > 0 }; val avg = if (logged.isEmpty()) 0f else logged.map { it.second }.average().toFloat(); val goal = Hub.plan.of(nu)
    LazyColumn(Modifier.fillMaxSize(), rememberLazyListState(), PaddingValues(top = 4.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("range") { Seg(listOf("7 days", "30 days", "3 months"), range, Modifier.padding(horizontal = 16.dp), p.card) { range = it } }
        item("nu") { Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { listOf(Nu.KCAL, Nu.SODIUM, Nu.FAT, Nu.SAT, Nu.ADDED, Nu.SUGAR, Nu.PROTEIN, Nu.CARB, Nu.FIBRE).forEach { n -> Chip(n.label, nu == n, dot = p.nu(n)) { nu = n } } } }
        item("bars") { Card(Modifier.padding(horizontal = 16.dp).reveal("bars")) {
            val i = picked; val shown = if (i != null) bars[i] else avg
            T(if (i == null) "Average on logged days" else if (range < 2) dayName(per[i].first) else "Week of ${per[i * 7].first.short()}", 13, 450, p.ink2); Amount(amt(rolling(shown, 400), nu), nu.unit, 34, 750)
            T(if (avg <= 0f) "Nothing logged in this stretch" else { val r = shown / goal; val x = Math.round(abs(r - 1) * 100); if (x < 3) "Right at your ${if (nu.cap) "limit" else "goal"} of ${amt(goal, nu)} ${nu.unit}" else "$x% ${if (r > 1) "over" else "under"} your ${if (nu.cap) "limit" else "goal"} of ${amt(goal, nu)} ${nu.unit}" }, 13, 500, if (nu.cap && shown > goal) p.warnText else p.ink2, Modifier.padding(bottom = 16.dp))
            Bars(bars, labels, goal, p.nu(nu), nu.cap || nu == Nu.KCAL, picked) { picked = it } } }
        item("top") { val top = remember(log, days, nu) { val m = HashMap<String, Float>(); (now - days + 1..now).forEach { d -> Hub.entries(d).forEach { m.merge(it.name, it.n[nu], Float::plus) } }; val sum = m.values.sum(); m.entries.sortedByDescending { it.value }.take(5).filter { it.value > 0 }.map { Triple(it.key, it.value, if (sum > 0) it.value / sum else 0f) } }
            if (top.isNotEmpty()) Card(Modifier.padding(horizontal = 16.dp).reveal("top", 1)) { Title("Where your ${nu.label.lowercase()} comes from"); top.forEach { (k, v, s) -> Column(Modifier.padding(top = 14.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T(k, 14, 550, m = Modifier.weight(1f).padding(end = 12.dp), lines = 1); T("${Math.round(s * 100)}%", 14, 700) }; Meter(s / top[0].third, p.nu(nu), Modifier.padding(top = 6.dp), h = 6.dp) } } } }
        item("weight") { Card(Modifier.padding(horizontal = 16.dp).reveal("weight", 2), onClick = { Nav.open(Page.Weigh) }) { val w = Hub.weights.filter { it.first >= now - max(days, 30) }.ifEmpty { Hub.weights.takeLast(1) }
            Title("Weight") { if (w.isNotEmpty()) Amount(f1(w.last().second), "kg", 18) }; Spacer(Modifier.height(10.dp)); if (w.size < 2) T("Two weigh-ins and a line appears here. Mornings, before breakfast, give the steadiest numbers.", 14, 400, p.ink2) else { val t = Hub.profile.target; val away = w.last().second - t; if (t > 0) T(if (abs(away) < .05f) "You are at your target" else "${f1(abs(away))} kg ${if (away > 0) "above" else "below"} your target of ${f1(t)} kg", 13, 450, p.ink2, Modifier.padding(bottom = 8.dp)); WeightLine(w, t) } } }
        item("dots") { Card(Modifier.padding(horizontal = 16.dp).reveal("dots", 3)) { Title("Days logged") { T("${Hub.daysLogged()}", 18, 700) }; Spacer(Modifier.height(14.dp)); DotMonths() } }
        item("plan") { PlanTrend(days, Modifier.padding(horizontal = 16.dp).reveal("plan", 4)) }
        item("navbar") { Spacer(Modifier.navigationBarsPadding()) }
    }
}
private fun Int.dateLetter() = "MTWTFSS"[date().dayOfWeek.value - 1].toString()
private fun Int.short() = date().format(DM)

@Composable
fun RankCard(m: Modifier) { val p = pal; val g = Hub.game()
    Card(m.fillMaxWidth(), onClick = { Nav.open(Page.Badges) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Ring(g.into.toFloat() / g.span.coerceAtLeast(1), 54.dp, p.accent, thick = 4.dp) { Spacer(Modifier.size(30.dp).drawBehind { starShape(if (p.dark) p.accent else p.ink, center, size.minDimension * 1.25f) }) }
        Column(Modifier.weight(1f)) { T("Level ${g.level} \u00b7 ${levelName(g.level)}", 18, 700); T("${f0((g.span - g.into).toFloat())} XP to level ${g.level + 1} \u00b7 ${g.badgesGot} badges \u00b7 ${Hub.daysLogged()} days logged", 13, 400, p.ink2) }; Ico("next", 18.dp, p.ink3) } } }
