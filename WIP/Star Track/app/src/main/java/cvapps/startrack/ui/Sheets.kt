package cvapps.startrack.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.Remind
import cvapps.startrack.cycle.ScaleCard
import cvapps.startrack.data.Bmi
import cvapps.startrack.data.Food
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Meal
import cvapps.startrack.data.Move
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import cvapps.startrack.data.Vrats
import cvapps.startrack.data.date
import cvapps.startrack.scan.Flag
import cvapps.startrack.scan.Rater
import kotlinx.coroutines.flow.drop
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** The rating of a food, with your own avoid list taken into account. */
fun ratingOf(f: Food, salt: Float = 240f) = f.rate(Rater.allergens(f.ingredients).filter { it in Hub.profile.warnAbout }, salt)

@Composable
fun FlagRow(f: Flag, m: Modifier = Modifier) {
    val p = pal; val c = when (f.level) { -2 -> p.warn; -1 -> p.amber; else -> p.good }
    Row(m.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
        Box(Modifier.padding(top = 1.dp).size(28.dp).background(c.copy(alpha = if (p.dark) .2f else .24f), CircleShape), Alignment.Center) { Ico(if (f.level > 0) "check" else "warn", 16.dp, when { f.level > 0 -> p.goodText; f.level == -2 -> p.warnText; p.dark -> p.amber; else -> p.ink }, w = 2.3f) }
        Column(Modifier.weight(1f)) { T(f.title, 15, 650); T(f.detail, 13, 400, p.ink2) } }
}

/** Label on the left, value on the right, meter under it when there is a daily amount to compare with. */
@Composable
fun NuRow(n: Nu, v: Float?, goal: Float, m: Modifier = Modifier, bar: Boolean = true) {
    val p = pal; val sub = n in setOf(Nu.SUGAR, Nu.ADDED, Nu.SAT, Nu.TRANS, Nu.MUFA, Nu.PUFA); val r = if (v != null && goal > 0) v / goal else 0f; val over = n.cap && r > 1f
    Column(m.fillMaxWidth().padding(vertical = 7.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { T(n.label, 14, if (sub) 450 else 600, if (sub) p.ink2 else p.ink, Modifier.weight(1f).padding(start = if (sub) 14.dp else 0.dp), lines = 1)
            T(if (v == null) "not known" else "${amt(v, n)} ${n.unit}", 14, if (v == null) 400 else 650, if (v == null) p.ink3 else if (over) p.warnText else p.ink); T(if (v == null) "" else "${(r * 100).roundToInt()}%", 13, 450, p.ink3, Modifier.width(48.dp), TextAlign.End) }
        if (bar && v != null) Meter(r, p.nu(n), Modifier.padding(top = 6.dp), n.cap, 5.dp) }
}

// ── eating something ──────────────────────────────────────────────────────────────────────────────────
private val SALT = listOf("None" to 0f, "Light" to 120f, "Normal" to 240f, "Salty" to 400f)

@Composable
fun EatSheet(a: Page.Eat) {
    val p = pal; val close = LocalClose.current; val e = a.entry; val buzz = rememberBuzz(); val f = remember(Hub.mine) { if (e == null) Hub.food(a.food.id) ?: a.food else a.food }
    var amount by remember { mutableFloatStateOf(e?.amount ?: a.amount ?: Hub.lastAmount(f.id) ?: f.grams) }; var text by remember { mutableStateOf(Nutri.trim(amount)) }
    var meal by remember { mutableStateOf(e?.meal ?: a.meal ?: Meal.now()) }; var salt by remember { mutableIntStateOf(2) }; var all by remember { mutableStateOf(false) }
    fun set(v: Float) { amount = v.coerceIn(0f, 5000f); text = Nutri.trim(amount) }
    val k = amount / 100f; val n = if (e != null) e.n * (if (e.amount > 0) amount / e.amount else 0f) else { val b = f.n * k; if (f.unsalted) b.with(Nu.SODIUM, b[Nu.SODIUM] + SALT[salt].second * k) else b }; val r = remember(f, Hub.profile.warnAbout, salt) { ratingOf(f, SALT[salt].second) }
    Column(Modifier.fillMaxWidth().imeNav()) {
        Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp, bottom = 16.dp).size(38.dp, 4.dp).background(p.line, CircleShape))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Score(r?.score, size = 54.dp); Column(Modifier.weight(1f)) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { T(f.name, 20, 700, m = Modifier.weight(1f, false), lines = 2, lh = 1.2f); KindMark(f.kind, size = 15.dp) }; T(listOf(f.brand, f.alt.takeIf { !f.packaged } ?: "", f.source).filter { it.isNotEmpty() }.joinToString("  \u00b7  "), 13, 400, p.ink2, lines = 1) }
                if (e == null) IcoBtn("star", "Star", size = 40.dp, fill = p.sunk, ink = if (f.id in Hub.stars) p.amber else p.ink2, solid = f.id in Hub.stars) { buzz.tick(); Hub.star(f.id) }
                if (f.mine && e == null) IcoBtn("edit", "Edit", size = 40.dp, fill = p.sunk) { Nav.open(Page.Edit(f)) } }
            // what this portion gives you
            Row(Modifier.padding(top = 18.dp).clip(R24).background(p.sunk).padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1.25f)) { T(f0(rolling(n[Nu.KCAL], 300)), 34, 750, lh = 1.1f, lines = 1); T("kcal, ${(n[Nu.KCAL] / Hub.plan.kcal * 100).roundToInt()}% of a day", 12, 450, p.ink2, lines = 1) }
                for (u in listOf(Nu.PROTEIN, Nu.CARB, Nu.FAT)) Column(Modifier.weight(.8f)) { Spacer(Modifier.size(18.dp, 4.dp).background(p.nu(u), CircleShape)); T("${f1(rolling(n[u], 300))} g", 16, 700, m = Modifier.padding(top = 6.dp), lines = 1); T(if (u == Nu.CARB) "Carbs" else u.label.removePrefix("Total ").replaceFirstChar { it.uppercase() }, 12, 450, p.ink2, lines = 1) } }
            if (e == null) Hub.vrat(Hub.day)?.let { h -> Vrats.because(f)?.let { why -> FlagRow(Flag("Left out on ${h.name.substringBefore(", day")}", "It has $why.".replace("It has meat or fish", "It is not veg"), -1), Modifier.padding(top = 10.dp)) } }
            // how much
            Row(Modifier.padding(top = 16.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { val step = if (f.grams >= 20) f.grams / 2 else if (f.grams > 5) 5f else 1f
                IcoBtn("minus", "Less", size = 52.dp, fill = p.sunk) { buzz.tick(); set(max(step, amount - step)) }
                Field(text, { text = it; amount = it.toFloatOrNull()?.coerceIn(0f, 5000f) ?: 0f }, "0", Modifier.weight(1f), number = true, unit = f.u)
                IcoBtn("plus", "More", size = 52.dp, fill = p.sunk) { buzz.tick(); set(amount + step) } }
            Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { listOf(.5f to "\u00bd", 1f to "1", 1.5f to "1\u00bd", 2f to "2", 3f to "3").forEach { (x, l) -> val v = f.grams * x; Portion("$l ${f.serving}", abs(v - amount) < .05f) { buzz.tick(); set(v) } }; if (abs(f.grams - 100) > 1) Portion("100 ${f.u}", abs(amount - 100) < .05f) { buzz.tick(); set(100f) } }
            if (f.unsalted && e == null) { T("How salty was it?", 15, 650, m = Modifier.padding(top = 18.dp)); T("This recipe was measured without table salt.", 13, 400, p.ink2, Modifier.padding(bottom = 10.dp)); Seg(SALT.map { it.first }, salt) { salt = it } }
            T("Meal", 15, 650, m = Modifier.padding(top = 18.dp, bottom = 10.dp)); Seg(Meal.entries.map { it.label }, meal.ordinal) { meal = Meal.entries[it] }
            if (r != null) { Row(Modifier.padding(top = 20.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) { T(r.word, 18, 700); T(r.line, 13, 400, p.ink2, Modifier.padding(bottom = 1.dp), lines = 1) }; r.flags.take(if (all) 20 else 3).forEach { FlagRow(it) } }
            if (e == null && f.packaged) Better(f, r?.score, side = 0.dp) { Nav.open(Page.Eat(it, meal)) }
            Row(Modifier.fillMaxWidth().tap { all = !all }.padding(vertical = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(if (all) "Show less" else "Full nutrition", 15, 650); Ico(if (all) "minus" else "plus", 18.dp, p.ink2) }
            if (all) { T("In ${f1(amount)} ${f.u}, and its share of a day", 13, 400, p.ink2); Nu.all.filter { n.has(it) || it in Nu.label }.forEach { NuRow(it, n.orNull(it), Hub.plan.of(it)) }
                if ('E' in f.flags) T("Typical values for this dish. Real plates vary a lot.", 13, 400, p.ink2, Modifier.padding(top = 8.dp)); if (!f.ingredients.isNullOrBlank()) { T("Ingredients", 15, 650, m = Modifier.padding(top = 12.dp)); T(f.ingredients, 13, 400, p.ink2, Modifier.padding(top = 4.dp)) } }
            Spacer(Modifier.height(8.dp))
        }
        Row(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
            if (e != null) IcoBtn("trash", "Delete", size = 54.dp, fill = p.sunk, ink = p.warnText) { Hub.remove(e); close(); Say.it("${e.name} removed", "Undo") { Hub.put(e) } }
            Btn(if (e != null) "Save" else "Add to ${meal.label.lowercase()}", Modifier.weight(1f), enabled = amount > 0) { buzz.confirm(); if (e != null) Hub.change(e, amount, meal) else { Hub.put(f.entry(amount, meal, Hub.day, if (f.unsalted) SALT[salt].second else 0f)); Say.it("${f.name} added to ${meal.label.lowercase()}" + if (Hub.day != Hub.now) ", ${dayIn(Hub.day)}" else "") }; close() } }
    }
}
@Composable private fun Portion(l: String, on: Boolean, f: () -> Unit) { val p = pal; Box(Modifier.tap(l, onClick = f).clip(CircleShape).background(if (on) p.ink else p.sunk).padding(horizontal = 14.dp, vertical = 9.dp)) { T(l, 13, 600, if (on) p.bg else p.ink, lines = 1) } }

// ── weight ────────────────────────────────────────────────────────────────────────────────────────────
@Composable
fun WeighSheet() {
    val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val d = Hub.day; val before = Hub.weights.firstOrNull { it.first == d }?.second; val start = remember { before ?: Hub.kg(d) ?: 65f }; var kg by remember { mutableFloatStateOf(start) }; val b = Bmi.of(kg, Hub.profile.cm); val (lo, hi) = Bmi.range(Hub.profile.cm)
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet("Weigh in", dayName(d)) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Amount("%.1f".format(kg), "kg", 56, 750) }
        Dial(start, 25f, 220f, .1f, 10, Modifier.padding(top = 10.dp)) { kg = it }
        if (!ScaleCard(kg, Modifier.fillMaxWidth().padding(top = 8.dp))) Card(Modifier.fillMaxWidth().padding(top = 8.dp), PaddingValues(16.dp), p.sunk) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { T("BMI %.1f".format(b), 18, 700); T(Bmi.word(b), 14, 600, when (Bmi.level(b)) { 1 -> p.goodText; -1 -> if (p.dark) p.amber else p.ink2; else -> p.warnText }) }; Spacer(Modifier.height(8.dp)); BmiScale(b)
            T(when { kg < lo -> "${f1(lo - kg)} kg below the healthy range for your height"; kg > hi -> "${f1(kg - hi)} kg above the healthy range for your height"; else -> "Inside the healthy range, ${lo.roundToInt()}\u2013${hi.roundToInt()} kg" }, 13, 400, p.ink2, Modifier.padding(top = 8.dp)) }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).tap { Nav.open(Page.Clock("Weigh-in reminder", "weigh")) }.clip(R24).background(p.sunk).padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico("bell", 20.dp, p.ink2); T("Daily reminder", 15, 600, m = Modifier.weight(1f)); T(if (Hub.weighIn.on) clock(Hub.weighIn.at) else "Off", 15, 600, if (Hub.weighIn.on) p.accentText else p.ink2); Ico("next", 16.dp, p.ink3) }
        Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(10.dp)) { if (before != null) IcoBtn("trash", "Delete this weigh-in", size = 54.dp, fill = p.sunk, ink = p.warnText) { Hub.weigh(d, null); close(); Say.it("Weigh-in removed", "Undo") { Hub.weigh(d, before) } }
            Btn(if (before != null) "Update" else "Save", Modifier.weight(1f)) { buzz.confirm(); Hub.weigh(d, (kg * 10).roundToInt() / 10f); close() } }
        val w = Hub.weights; if (w.size > 1) { T("History", 18, 650, m = Modifier.padding(top = 24.dp, bottom = 8.dp)); WeightLine(w.takeLast(60), Hub.profile.target, h = 150.dp); w.takeLast(8).reversed().forEachIndexed { i, (day, v) -> val prev = w.getOrNull(w.size - 2 - i)?.second; Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.SpaceBetween) { T(dayName(day), 14, 450, p.ink2); T(f1(v) + " kg" + (if (prev != null && abs(v - prev) >= .05f) "  (${if (v > prev) "+" else "\u2212"}${f1(abs(v - prev))})" else ""), 14, 600) } } }
    } }
}

// ── activity ──────────────────────────────────────────────────────────────────────────────────────────
private val MOVES = listOf("Walk" to 3.3f, "Brisk walk" to 4.5f, "Run" to 9f, "Gym" to 5f, "Yoga" to 2.6f, "Cycling" to 7f, "Cricket" to 4.8f, "Badminton" to 5.5f, "Football" to 7.5f, "Garba" to 6.5f, "Dance" to 5.5f, "Swimming" to 6.5f, "Skipping" to 10.5f, "Stairs" to 7.5f, "Housework" to 3f)
@Composable
fun MoveSheet() {
    val p = pal; val buzz = rememberBuzz(); val d = Hub.day; var at by remember { mutableIntStateOf(1) }; var mins by remember { mutableFloatStateOf(30f) }; val kg = Hub.kg() ?: 65f; val kcal = ((MOVES[at].second - 1) * kg * mins / 60).roundToInt()
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet("Activity", dayName(d)) {
        MOVES.indices.chunked(4).forEach { r -> Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) { r.forEach { i -> Box(Modifier.weight(1f).tap { buzz.tick(); at = i }.clip(R16).background(if (i == at) p.ink else p.sunk).height(44.dp), Alignment.Center) { T(MOVES[i].first, 13, 600, if (i == at) p.bg else p.ink, lines = 1) } }; repeat(4 - r.size) { Spacer(Modifier.weight(1f)) } } }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween, Alignment.Bottom) { Amount(f0(mins), "min", 40, 750); Amount("$kcal", "kcal", 24, 700, p.ink) }
        Dial(30f, 5f, 240f, 5f, 6) { mins = it }
        Btn("Log ${MOVES[at].first.lowercase()}", Modifier.fillMaxWidth().padding(top = 14.dp)) { buzz.confirm(); Hub.put(Move(0, d, MOVES[at].first, mins.roundToInt(), kcal)) }
        T("Estimated from your weight, on top of what you burn at rest. " + if (Hub.addsBurned) "It is added to the day's calorie goal." else "Your calorie goal stays the same.", 13, 400, p.ink2, Modifier.padding(top = 12.dp))
        (Hub.moves[d] ?: emptyList()).forEach { m -> Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico("run", 20.dp, p.ink2); T("${m.name}, ${m.mins} min", 15, 600, m = Modifier.weight(1f)); T("${m.kcal} kcal", 14, 600, p.ink2); IcoBtn("trash", "Delete", size = 38.dp, fill = p.sunk, ink = p.ink2) { cvapps.startrack.data.Train.remove(m) { t, undo -> Say.it(t, "Undo", undo) } } } }
    } }
}

// ── water ─────────────────────────────────────────────────────────────────────────────────────────────
@Composable
fun WaterSheet() {
    val p = pal; val buzz = rememberBuzz(); val d = Hub.day; val ml = Hub.water[d] ?: 0; val goal = Hub.plan.water
    Sheet("Water", dayName(d)) {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { Orbit(ml.toFloat() / goal, Modifier.size(210.dp), color = p.water, over = p.water) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Amount("%.2f".format(rolling(ml / 1000f, 500)), "L", 40, 750); T("of ${f1(goal / 1000f)} L", 13, 500, p.ink2) } } }
        listOf(listOf("Cup" to 150, "Glass" to 250), listOf("Bottle" to 500, "Big bottle" to 1000)).forEach { r -> Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) { r.forEach { (l, v) -> Row(Modifier.weight(1f).tap { buzz.confirm(); Hub.drink(d, v) }.clip(R24).background(p.sunk).padding(16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico("drop", 20.dp, p.water, w = 2.2f); Column { T(l, 15, 650); T("$v ml", 13, 400, p.ink2) } } } } }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(10.dp)) { SoftBtn("Take back 250 ml", Modifier.weight(1f), "minus") { buzz.tick(); Hub.drink(d, -250) }; SoftBtn(if (Hub.drink.on) "Every ${span(Hub.drink.at)}" else "Remind me", Modifier.weight(1f), "bell") { Nav.open(Page.Clock("Water reminder", "drink")) } }
        T("Your goal is 35 ml per kg of body weight. Drink more on hot days and when you train.", 13, 400, p.ink2, Modifier.padding(top = 14.dp))
    }
}

// ── all nutrients of the day ──────────────────────────────────────────────────────────────────────────
@Composable
fun NutrientSheet() {
    val p = pal; val close = LocalClose.current; val n = remember(Hub.log, Hub.day) { Hub.total(Hub.day) }; val e = Hub.entries(Hub.day)
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet("All nutrients", dayName(Hub.day)) {
        @Composable fun group(t: String, l: List<Nu>) { T(t, 16, 650, m = Modifier.padding(top = 14.dp, bottom = 4.dp)); l.forEach { u -> NuRow(u, n.orNull(u) ?: if (e.isEmpty()) 0f else null, Hub.plan.of(u), Modifier.tap { Nav.metric = u.takeIf { it in setOf(Nu.KCAL, Nu.SODIUM, Nu.FAT, Nu.SAT, Nu.ADDED, Nu.SUGAR, Nu.PROTEIN, Nu.CARB, Nu.FIBRE) }; if (Nav.metric != null) { close(); Nav.open(Page.Trends) } }) } }
        group("Limits", listOf(Nu.SODIUM, Nu.ADDED, Nu.SUGAR, Nu.SAT, Nu.TRANS, Nu.CHOL)); group("Energy and macros", listOf(Nu.KCAL, Nu.PROTEIN, Nu.CARB, Nu.FIBRE, Nu.FAT, Nu.MUFA, Nu.PUFA)); group("Vitamins and minerals", Nu.micros)
        val gaps = e.count { !it.n.has(Nu.IRON) }; T("Shares are of the FSSAI and ICMR reference day, and of your own goals for energy and macros." + if (gaps > 0) " $gaps of today's ${e.size} foods do not list vitamins and minerals, so those totals are at least this much." else "", 13, 400, p.ink2, Modifier.padding(top = 14.dp))
    } }
}

// ── reminders ─────────────────────────────────────────────────────────────────────────────────────────
fun clock(m: Int) = "%d:%02d %s".format(((m / 60) + 11) % 12 + 1, m % 60, if (m < 720) "am" else "pm")
fun span(m: Int) = if (m < 60) "$m min" else if (m == 60) "hour" else "${f1(m / 60f)} hours"
@Composable
fun ClockSheet(title: String, key: String) {
    val p = pal; val ctx = LocalContext.current; val close = LocalClose.current; val buzz = rememberBuzz(); val now = when (key) { "weigh" -> Hub.weighIn; "log" -> Hub.logUp; "gym" -> Hub.trainUp; "week" -> Hub.weekUp; else -> Hub.drink }
    var h by remember { mutableIntStateOf(now.at / 60) }; var m by remember { mutableIntStateOf(now.at % 60) }; var every by remember { mutableIntStateOf(now.at) }
    fun save(on: Boolean) = Hub.alarm(key, Hub.Alarm(on, if (key == "drink") every else h * 60 + m))
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) { save(true); close() } else Say.it("Notifications are off for Star Track in your phone's settings") }
    Sheet(title, when (key) { "weigh" -> "Skipped on days you have already weighed in"; "log" -> "Skipped once you have logged three things"; "gym" -> "Only on training days, and not once you are done"; "week" -> "What went well, your workouts, and the best and worst food"; else -> "Between 8 am and 10 pm" }) {
        if (key == "drink") Seg(listOf("1 hour", "2 hours", "3 hours"), listOf(60, 120, 180).indexOf(every).coerceAtLeast(0)) { every = listOf(60, 120, 180)[it] }
        else Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) { Wheel(24, h, { val x = (it + 11) % 12 + 1; "$x ${if (it < 12) "am" else "pm"}" }, Modifier.width(140.dp)) { h = it }; T(":", 28, 700, p.ink3); Wheel(12, m / 5, { "%02d".format(it * 5) }, Modifier.width(100.dp)) { m = it * 5 } }
        Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(10.dp)) { if (now.on) SoftBtn("Turn off", Modifier.weight(.7f), tall = true) { save(false); close() }
            Btn(if (now.on) "Save" else "Turn on", Modifier.weight(1f)) { buzz.confirm(); if (Remind.allowed(ctx) || Build.VERSION.SDK_INT < 33) { save(true); close() } else ask.launch(Manifest.permission.POST_NOTIFICATIONS) } }
        T("Android may deliver it a few minutes late to save battery.", 13, 400, p.ink3, Modifier.padding(top = 12.dp))
    }
}

/** A column of values that stops on one, like the dial, but upright. */
@Composable
fun Wheel(n: Int, at: Int, label: (Int) -> String, m: Modifier, onPick: (Int) -> Unit) {
    val p = pal; val st = rememberLazyListState(at); val buzz = rememberBuzz(); val set by rememberUpdatedState(onPick); val rowPx = with(LocalDensity.current) { 48.dp.toPx() }
    val now by remember { derivedStateOf { (st.firstVisibleItemIndex + st.firstVisibleItemScrollOffset / rowPx).roundToInt().coerceIn(0, n - 1) } }
    LaunchedEffect(st) { snapshotFlow { now }.drop(1).collect { buzz.tick(); set(it) } }
    LazyColumn(m.height(192.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to Color.Transparent, .36f to Color.Black, .64f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn) }, st, PaddingValues(vertical = 72.dp), flingBehavior = rememberSnapFlingBehavior(st), horizontalAlignment = Alignment.CenterHorizontally) {
        items(n) { i -> Box(Modifier.height(48.dp), Alignment.Center) { T(label(i), 26, if (i == now) 700 else 500, if (i == now) p.ink else p.ink3, lines = 1) } } }
}
