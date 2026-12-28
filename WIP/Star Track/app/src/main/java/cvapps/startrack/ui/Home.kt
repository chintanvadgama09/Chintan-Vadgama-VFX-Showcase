package cvapps.startrack.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.startrack.cycle.HomeLine
import cvapps.startrack.cycle.onHome
import cvapps.startrack.cycle.scaleLine
import cvapps.startrack.data.Bmi
import cvapps.startrack.data.Entry
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Meal
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import cvapps.startrack.data.Suggest
import cvapps.startrack.data.Update
import cvapps.startrack.data.Weekly
import cvapps.startrack.data.date
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import androidx.compose.foundation.layout.width

@Composable fun pagePad(top: Dp = 8.dp): PaddingValues { val i = WindowInsets.systemBars.asPaddingValues(); return PaddingValues(top = i.calculateTopPadding() + top, bottom = i.calculateBottomPadding() + 104.dp) }
@Composable fun tabList(t: Tab): LazyListState { val s = rememberLazyListState(); val n = Nav.again[t] ?: 0; LaunchedEffect(n) { if (n > 0) s.animateScrollToItem(0) }; androidx.compose.runtime.SideEffect { Tour.lists[t] = s }; return s }
fun dayName(d: Int) = when (d - Hub.now) { 0 -> "Today"; -1 -> "Yesterday"; else -> d.date().format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.ENGLISH)) }
/** The same, in the middle of a sentence: "today", but "Monday, 21 Dec". */
fun dayIn(d: Int) = if (d - Hub.now in -1..0) dayName(d).lowercase() else dayName(d)

/** The day at a glance: calories, the workout, meals, water and weight. Limits are in the Diary; stars, quests and friends are under Goals. */
@Composable
fun Home() {
    val d = Hub.day; val total = remember(Hub.log, d) { Hub.total(d) }; val tip = tip(total, d); val fasting = fastOnHome(d); val pad = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    LazyColumn(Modifier.fillMaxSize(), tabList(Tab.Home), pagePad(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("top") { Header() }
        item("week") { WeekStrip(Modifier.padding(top = 4.dp, bottom = 4.dp)) }
        Update.news?.let { r -> item("update") { UpdateCard(r, pad.reveal("update", 0)) } }
        item("energy") { EnergyCard(total, d, pad.spot("energy").reveal("energy", 0)) }
        // Something over its limit is worth a word right away; good news can wait at the end.
        if (tip?.icon == "warn") item("warn") { TipCard(tip, pad.reveal("warn", 1)) }
        if (d == Hub.now && Weekly.ready(d)) item("report") { WeekCard(pad.reveal("report", 1)) }
        if (d == Hub.now && onHome()) item("her") { HomeLine(pad.reveal("her", 1)) }
        if (fasting) item("fast") { FastCard(d, pad.reveal("fast", 1)) }
        if (d == Hub.now) item("gym") { GymCard(pad.reveal("gym", 1)) }
        item("meals") { MealsCard(pad.spot("meals").reveal("meals", 2)) }
        item("water") { WaterCard(pad.reveal("water", 3)) }
        item("weight") { WeightCard(pad.reveal("weight", 4)) }
        if (bodyOn(d)) item("body") { BodyCard(d, pad.reveal("body", 5)) }
        if (tip != null && tip.icon != "warn") item("tip") { TipCard(tip, pad.reveal("tip", 6)) }
    }
}

@Composable
private fun TipCard(t: Tip, m: Modifier) { val p = pal
    Card(m, PaddingValues(16.dp), p.accentSoft, onClick = { if (t.icon == "scan") Nav.open(Page.Scan) else t.nu?.let { Nav.metric = it; Nav.open(Page.Trends) } }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Ico(t.icon, 22.dp, p.accentText, w = 2.1f); Column { T(t.title, 15, 650); T(t.body, 13, 400, p.ink2, Modifier.padding(top = 2.dp)) } } } }

@Composable
private fun Header() {
    val p = pal; val h = LocalTime.now().hour; val name = Hub.profile.name.trim().substringBefore(' '); val g = Hub.game(); val streak = g.streak; val a = rememberAnchor()
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(40.dp, p.mark, p.markCut, trail = false); Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) { T(when { h < 5 -> "Up late"; h < 12 -> "Good morning"; h < 17 -> "Good afternoon"; else -> "Good evening" }, 13, 450, p.ink2, lines = 1); T(name.ifEmpty { levelName(g.level) }, 20, 700, lines = 1) }
        // The flame flickers while the streak is at risk tonight.
        if (streak > 0) { val risk = g.atRisk; val f = if (risk) rememberFlicker() else null
            Row(Modifier.padding(end = 10.dp).tap("Streak and goals", deep = true) { Nav.go(Tab.Goals) }.clip(CircleShape).background(if (risk) p.warn.copy(alpha = .16f) else p.card).padding(horizontal = 12.dp).height(42.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { Ico("flame", 18.dp, p.warn, Modifier.graphicsLayer { val s = 1f + .12f * (f?.value ?: 0f); scaleX = s; scaleY = s; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 1f) }, w = 2.1f); T("$streak", 15, 700) } }
        Box(Modifier.size(42.dp).spot("me").anchor(a).tap("Profile", deep = true) { Nav.open(Page.Profile, a.rect, 21.dp, p.ink) }.clip(CircleShape).background(p.ink), Alignment.Center) { if (name.isEmpty()) Ico("user", 20.dp, p.bg) else T(name.take(1).uppercase(), 17, 700, p.bg) }
    }
}

@Composable
private fun EnergyCard(n: Nutri, d: Int, m: Modifier) {
    val p = pal; val burn = Hub.burned(d); val goal = Hub.goal(d); val left = goal - n[Nu.KCAL]; val adds = Hub.addsBurned
    Card(m, PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Orbit(if (goal > 0) n[Nu.KCAL] / goal else 0f, Modifier.size(196.dp)) { Column(horizontalAlignment = Alignment.CenterHorizontally) { T(f0(abs(rolling(left))), 40, 750, lh = 1.1f, lines = 1); T(if (left >= 0) "kcal left" else "kcal over", 13, 550, if (left >= 0) p.ink2 else p.warnText) } }
            // Read from the top these always add up to what is left: the goal, less what was eaten, and what was burned only when it counts.
            Column(Modifier.weight(1f).padding(start = 18.dp), Arrangement.spacedBy(14.dp)) {
                @Composable fun fact(l: String, v: String, note: String = "", m: Modifier = Modifier) = Column(m) { T(l, 13, 450, p.ink2, lines = 1); T(v, 19, 700, lines = 1); if (note.isNotEmpty()) T(note, 12, 450, p.ink3, lines = 1) }
                fact("Goal", f0(Hub.plan.kcal)); fact("Eaten", f0(n[Nu.KCAL])); fact("Burned", (if (adds && burn > 0) "+" else "") + f0(burn.toFloat()), if (burn > 0 && !adds) "not added" else "", Modifier.tap("Burned, log an activity") { Nav.open(Page.Moves) }) }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { for (u in listOf(Nu.PROTEIN, Nu.CARB, Nu.FAT)) Column(Modifier.weight(1f)) { val g = Hub.plan.of(u)
            T(when (u) { Nu.CARB -> "Carbs"; Nu.FAT -> "Fat"; else -> "Protein" }, 13, 450, p.ink2, lines = 1); Amount(f0(n[u]), "/ ${f0(g)} g", 17); Meter(if (g > 0) n[u] / g else 0f, p.nu(u), Modifier.padding(top = 8.dp)) } }
    }
}

/** The three things Indian packaged food has too much of. Ten cells each; they turn coral past the limit. */
@Composable
fun Limits(n: Nutri, m: Modifier = Modifier) {
    val p = pal
    Column(m) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { for (u in listOf(Nu.SODIUM, Nu.ADDED, Nu.SAT)) Column(Modifier.weight(1f)) { val r = n[u] / u.day; val c = if (r > 1f) p.warn else if (r > .8f) p.amber else p.good
            val e = rememberEnter(u, 900); val shown = rolling(r)
            Spacer(Modifier.fillMaxWidth().height(34.dp).drawBehind { val gap = 3.dp.toPx(); val w = (size.width - 9 * gap) / 10; for (i in 0..9) { val on = (shown * 10 - i).coerceIn(0f, 1f); val rr = androidx.compose.ui.geometry.CornerRadius(w / 2.2f); val at = Offset(i * (w + gap), 0f); val s = androidx.compose.ui.geometry.Size(w, size.height); drawRoundRect(p.sunk, at, s, rr); if (on > 0) drawRoundRect(c, Offset(at.x, size.height * (1 - on)), androidx.compose.ui.geometry.Size(w, size.height * on), rr) } })
            T(u.label, 13, 450, p.ink2, Modifier.padding(top = 8.dp), lines = 1); Amount(amt(n[u], u), u.unit, 18, c = if (r > 1f) p.warnText else p.ink); T("${Math.round(r * 100)}% of limit", 12, 450, p.ink3, lines = 1) } }
    }
}

/** Weight and BMI on one line, with where it is going. The rest is one tap away. */
@Composable
private fun WeightCard(m: Modifier) {
    val p = pal; val w = Hub.weights; val now = Hub.kg(); val a = rememberAnchor(); val past = w.lastOrNull { it.first <= (w.lastOrNull()?.first ?: 0) - 6 } ?: w.firstOrNull(); val diff = if (now != null && past != null && w.size > 1) w.last().second - past.second else 0f
    Card(m.anchor(a), PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 16.dp), onClick = { Nav.open(Page.Weigh, a.rect) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Ico("scale", 18.dp, p.ink2, w = 2.1f); T("Weight", 15, 600) }
            if (now == null) T("Weigh in to see your BMI and where it is going", 13, 400, p.ink2, Modifier.padding(top = 4.dp))
            else { val b = Bmi.of(now, Hub.profile.cm); Amount(f1(rolling(now)), "kg", 24, m = Modifier.padding(top = 4.dp)); val own = scaleLine(now); T((own ?: "BMI ${"%.1f".format(b)}, ${Bmi.word(b).lowercase()}") + if (w.size < 2 || own != null) "" else " \u00b7 " + if (abs(diff) < .05f) "steady" else "${if (diff > 0) "+" else "\u2212"}${f1(abs(diff))} kg " + (w.last().first - past!!.first).let { if (it in 5..9) "this week" else if (it == 1) "in a day" else "in $it days" }, 13, 450, p.ink2, lines = 1) } }
        if (w.size > 1) Box(Modifier.width(96.dp)) { WeightLine(w.takeLast(14), 0f, h = 44.dp, bare = true) } else Ico(if (now == null) "plus" else "next", 18.dp, p.ink3) } }
}

@Composable
private fun WaterCard(m: Modifier) {
    val p = pal; val d = Hub.day; val ml = Hub.water[d] ?: 0; val goal = Hub.plan.water; val buzz = rememberBuzz(); val lv = remember { Animatable(0f) }; val slosh = remember { Animatable(0f) }; val active = LocalActive.current.value; val scope = rememberCoroutineScope()
    LaunchedEffect(ml, active, goal) { if (active) { launch { slosh.snapTo(1f); slosh.animateTo(0f, androidx.compose.animation.core.tween(1500)) }; lv.animateTo((ml.toFloat() / goal).coerceIn(0f, 1f), spring(.6f, 60f)) } }
    Box(m.tap { Nav.open(Page.Water) }.clip(R24).background(p.card)) {
        val w = remember { Path() }
        Spacer(Modifier.matchParentSize().drawBehind { val x = size.width * lv.value; if (lv.value <= .002f) return@drawBehind // the surface is only in motion just after a pour
            w.rewind(); w.moveTo(0f, 0f); val amp = 9.dp.toPx() * slosh.value; val n = 24; for (i in 0..n) { val y = size.height * i / n; w.lineTo(x + amp * sin(i / n.toFloat() * 2.4f * PI.toFloat() + slosh.value * 9f), y) }; w.lineTo(0f, size.height); w.close(); drawPath(w, p.water, if (p.dark) .22f else .2f) })
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Ico("drop", 18.dp, p.water, w = 2.2f); T("Water", 15, 600) }; Amount("%.2f".format(rolling(ml / 1000f, 500)).trimEnd('0').trimEnd('.'), "/ ${f1(goal / 1000f)} L", 24, m = Modifier.padding(top = 4.dp)) }
            IcoBtn("minus", "Remove a glass", size = 44.dp, fill = p.sunk) { buzz.tick(); Hub.drink(d, -250) }
            Btn("250 ml", icon = "plus", fill = p.water, ink = if (p.dark) p.bg else androidx.compose.ui.graphics.Color.White, tall = false) { buzz.confirm(); Hub.drink(d, 250) }
        }
    }
}

@Composable
private fun MealsCard(m: Modifier) {
    val p = pal; val d = Hub.day; val all = Hub.entries(d)
    Card(m, PaddingValues(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)) {
        Title("Meals"); Spacer(Modifier.height(6.dp))
        Meal.entries.forEach { ml -> val e = all.filter { it.meal == ml }; val a = rememberAnchor()
            Row(Modifier.fillMaxWidth().tap { Nav.go(Tab.Diary) }.padding(vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico(ml.icon, 21.dp, p.ink2) }
                Column(Modifier.weight(1f)) { T(ml.label, 16, 600); T(if (e.isEmpty()) "About ${f0(Hub.plan.kcal * ml.share)} kcal" else e.joinToString(", ") { it.name }, 13, 400, p.ink2, lines = 1) }
                if (e.isNotEmpty()) Amount(f0(e.fold(0f) { s, x -> s + x.n[Nu.KCAL] }), "kcal", 16, 650)
                Box(Modifier.anchor(a)) { IcoBtn("plus", "Add to ${ml.label}", size = 40.dp, fill = p.sunk) { Nav.open(Page.Add(ml, d), a.rect, 20.dp, p.sunk) } } } }
        Row(Modifier.padding(top = 6.dp, end = 6.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("Say or type", Modifier.weight(1f), "mic") { Nav.open(Page.Ate(Meal.now(), d)) }; if (d == Hub.now) SoftBtn("What to eat?", Modifier.weight(1f), "sparkle") { Nav.open(Page.Ideas(Suggest.next(Hub.plate(d), Meal.now()), d)) } }
    }
}

@Composable
fun MoveCard(d: Int, m: Modifier) {
    val p = pal; val v = Hub.moves[d] ?: emptyList()
    Card(m, onClick = { Nav.open(Page.Moves) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico("run", 22.dp, p.ink2) }
        Column(Modifier.weight(1f)) { T("Activity", 16, 600); T(if (v.isEmpty()) "Log a walk, a run or a cricket match" else v.joinToString(", ") { "${it.name} ${it.mins} min" }, 13, 400, p.ink2, lines = 1) }; if (v.isNotEmpty()) Amount("${v.sumOf { it.kcal }}", "kcal", 16, 650); Ico("plus", 20.dp, p.ink2) } }
}

private data class Tip(val icon: String, val title: String, val body: String, val nu: Nu?)
/** One honest sentence about the day, picked by what matters most. */
private fun tip(n: Nutri, d: Int): Tip? {
    val e = Hub.entries(d); if (e.isEmpty()) return if (d != Hub.now) null else if (Hub.mine.isEmpty()) Tip("scan", "Scan your first pack", "Point the camera at any nutrition table. You get a rating out of 10 and it lands in your log.", null) else null
    fun most(u: Nu): Entry = e.maxBy { it.n[u] }
    for (u in listOf(Nu.SODIUM, Nu.ADDED, Nu.SAT, Nu.TRANS)) { val r = n[u] / u.day; if (r > .85f) { val t = most(u); val share = Math.round(t.n[u] / max(n[u], .001f) * 100); return Tip("warn", "${u.label} is at ${Math.round(r * 100)}% of the day's limit", if (share >= 25) "${t.name} brought $share% of it." else "It came from a bit of everything.", u) } }
    val pr = Hub.plan.protein - n[Nu.PROTEIN]; val h = LocalTime.now().hour
    if (d == Hub.now && h >= 15 && pr > 15) return Tip("target", "${f0(pr)} g of protein to go", when (Hub.profile.diet) { cvapps.startrack.data.Diet.Veg -> if (pr > 35) "Paneer, soya chunks, dal, chana or a big bowl of curd would all help tonight." else "A bowl of dal with curd, or a handful of roasted chana, covers it."; cvapps.startrack.data.Diet.Egg -> if (pr > 35) "Paneer, eggs, soya chunks, dal or a bowl of curd would all help tonight." else "A bowl of dal with curd, or two eggs, covers it."; else -> if (pr > 35) "Paneer, eggs, chicken, dal or a bowl of curd would all help tonight." else "A bowl of dal with curd, or two eggs, covers it." }, Nu.PROTEIN)
    if (n[Nu.FIBRE] > 0 && d == Hub.now && h >= 17 && n[Nu.FIBRE] < 15) return Tip("leaf", "Fibre is low today", "${f0(n[Nu.FIBRE])} g of 30 g. A guava has 5 g, a bowl of rajma has 13 g.", Nu.FIBRE)
    val s = e.mapNotNull { it.score }; if (s.size >= 3) return Tip("star", "${if (d == Hub.now) "Today's" else "That day's"} food averages ${f1(s.average().toFloat())} out of 10", e.filter { it.score != null }.maxBy { it.score!! }.name + " was the best thing you ate.", null)
    return null
}
