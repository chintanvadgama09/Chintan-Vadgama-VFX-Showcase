package cvapps.startrack.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import cvapps.startrack.data.Catalog
import cvapps.startrack.data.Food
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Report
import cvapps.startrack.data.WeekFood
import cvapps.startrack.data.Weekly
import cvapps.startrack.data.date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/** The week: a card made to be shared, what went well, one thing to try, and the food, workouts and weight behind it. */
@Composable
fun WeekPage(start: Int?) { val p = pal; val ctx = LocalContext.current; val close = LocalClose.current; val buzz = rememberBuzz(); val notify = rememberNotify(); val now = Hub.now; val here = Weekly.monday(now); val pad = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    var at by remember { mutableIntStateOf(start ?: Weekly.latest(now)) }; var kg by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; val layer = rememberGraphicsLayer(); val scope = rememberCoroutineScope()
    val r = remember(at, now, Hub.log, Hub.moves, Hub.goals, Hub.weights, Hub.water, Hub.profile) { Weekly.of(at) }; val first = remember(Hub.log) { Hub.log.filterValues { it.isNotEmpty() }.keys.minOrNull()?.let(Weekly::monday) ?: here }
    LaunchedEffect(Unit) { Weekly.looked() }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); T("Weekly report", 20, 700) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("step") { Row(pad, verticalAlignment = Alignment.CenterVertically) { @Composable fun step(icon: String, label: String, by: Int, on: Boolean) = if (on) IcoBtn(icon, label) { buzz.tick(); at += by } else Spacer(Modifier.size(44.dp))
                step("back", "The week before", -7, at > first)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { T(Weekly.range(at), 17, 700, lines = 1); T(when ((here - at) / 7) { 0 -> "This week so far"; 1 -> "Last week"; else -> "${(here - at) / 7} weeks ago" }, 13, 450, p.ink2, lines = 1) }
                step("next", "The week after", 7, at < here) } }
            if (r.empty) item("empty") { Card(pad) { Empty("calendar", "Nothing logged", if (at == here) "Come back when a few meals and a workout are in." else "There is no food, workout or weight in this week.") } }
            else {
                // This card is the picture: what you see here is exactly what is shared.
                item("poster") { key(at) { Poster(r, kg, pad.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }) } }
                item("share") { Column(pad) { Btn("Share as a picture", Modifier.fillMaxWidth(), "up2", enabled = !busy) { buzz.confirm(); busy = true; scope.launch { runCatching { share(ctx, layer.toImageBitmap().asAndroidBitmap(), p.bg.toArgb()) }.onFailure { Say.it("The picture could not be made") }; busy = false } }
                    if (r.to != null) Row(Modifier.fillMaxWidth().padding(top = 12.dp, start = 4.dp, end = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T("Show my weight in it", 14, 500, p.ink2, Modifier.weight(1f)); Switch(kg) { kg = it } } } }
                if (r.good.isNotEmpty()) item("good") { Card(pad) { Title("What went well"); r.good.forEach { Point(it) } } }
                item("next") { Card(pad, PaddingValues(16.dp), p.accentSoft) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Ico(r.next.icon, 22.dp, p.accentText, w = 2.1f); Column { T(if (r.next.icon == "check") r.next.title else "One thing to try: ${r.next.title.replaceFirstChar { it.lowercase() }}", 15, 650); T(r.next.text, 13, 400, p.ink2, Modifier.padding(top = 2.dp)) } } } }
                if (r.foods.isNotEmpty()) item("food") { Card(pad, PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 10.dp)) { Title("Best and worst food"); Spacer(Modifier.height(4.dp)); r.best?.let { Dish(it) }; if (r.best != null && r.worst != null) Line(); r.worst?.let { Dish(it) }
                    if (r.worst == null) T("Nothing you ate was rated below 5.", 13, 450, p.goodText, Modifier.padding(bottom = 8.dp)) else Swap(r.worst) } }
                val did = r.days.mapIndexedNotNull { i, d -> if (d.did.isEmpty()) null else (at + i).date().dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() } to d.did.joinToString(", ") }
                if (did.isNotEmpty()) item("moves") { Card(pad) { Title("Workouts") { T("${r.mins} min", 14, 600, p.ink2) }; did.forEach { (d, what) -> Row(Modifier.padding(top = 10.dp)) { T(d, 14, 600, p.ink2, Modifier.width(48.dp)); T(what, 14, 500, m = Modifier.weight(1f), lines = 2) } } } }
                val to = r.to; if (to != null) item("weight") { val w = Hub.weights.filter { it.first <= to.first }.takeLast(14); val c = r.change
                    Card(pad, PaddingValues(18.dp), onClick = { Nav.open(Page.Weigh) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Weight", 15, 600); Amount(f1(to.second), "kg", 24, m = Modifier.padding(top = 4.dp)); T(if (c == null) "The first weigh-in" else if (abs(c) < .05f) "The same as ${r.gap} ${if (r.gap == 1) "day" else "days"} before" else "${f1(abs(c))} kg ${if (c > 0) "more" else "less"} than ${r.gap} ${if (r.gap == 1) "day" else "days"} before", 13, 450, p.ink2) }
                        if (w.size > 1) Box(Modifier.width(110.dp)) { WeightLine(w, 0f, h = 50.dp, bare = true) } } } }
            }
            item("tell") { Card(pad, PaddingValues(horizontal = 18.dp, vertical = 14.dp)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Ico("bell", 20.dp, p.ink2); Column(Modifier.weight(1f)) { T("Tell me on Mondays", 15, 600); T("At ${clock(Hub.weekUp.at)}, when the week is ready", 13, 400, p.ink2) }; Switch(Hub.weekUp.on) { on -> if (on) notify { Hub.alarm("week", Hub.Alarm(true, Hub.weekUp.at)) } else Hub.alarm("week", Hub.Alarm(false, Hub.weekUp.at)) } } } }
            item("navbar") { Spacer(Modifier.navigationBarsPadding()) }
        }
    }
}

@Composable
private fun Point(l: Report.Line) { val p = pal; Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico(l.icon, 21.dp, p.ink) }; Column(Modifier.weight(1f)) { T(l.title, 15, 650); T(l.text, 13, 400, p.ink2) } } }

@Composable
private fun Dish(f: WeekFood) { val p = pal; Row(Modifier.fillMaxWidth().tap(f.name) { Hub.food(f.id)?.let { Nav.open(Page.Eat(it)) } }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Score(f.score, size = 44.dp); Column(Modifier.weight(1f)) { T(f.name, 15, 600, lines = 2); T(when (f.times) { 1 -> "Eaten once"; 2 -> "Eaten twice"; else -> "Eaten ${f.times} times" }, 13, 400, p.ink2) } } }

/** Something from the same shelf that is rated clearly better. */
@Composable
private fun Swap(w: WeekFood) { val p = pal; val diet = Hub.profile.diet; val b by produceState<Food?>(null, w.id, diet) { value = withContext(Dispatchers.Default) { Hub.food(w.id)?.let { f -> Catalog.better(f, w.score, diet, 1).firstOrNull() } } }
    b?.let { f -> Row(Modifier.fillMaxWidth().tap("Instead: ${f.name}") { Nav.open(Page.Eat(f)) }.padding(bottom = 10.dp).clip(R16).background(p.sunk).padding(horizontal = 14.dp, vertical = 11.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico("swap", 17.dp, p.ink2); T("Try ${f.name}", 14, 550, m = Modifier.weight(1f), lines = 1); T(f1(f.rating?.score ?: 0f), 14, 700, p.goodText) } } }

/** The card that is shared. It never names anybody, and holds the weight only when asked to. */
@Composable
private fun Poster(r: Report, kg: Boolean, m: Modifier) { val p = pal
    Column(m.clip(R24).background(p.card).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Logo(24.dp, p.mark, p.markCut, trail = false); Spacer(Modifier.width(8.dp)); T("Star Track", 14, 650, m = Modifier.weight(1f)); T(Weekly.range(r.monday), 13, 600, p.ink2, lines = 1) }
        T(r.title, 32, 750, m = Modifier.padding(top = 16.dp), lines = 1); T("Calories, day by day", 13, 450, p.ink2, Modifier.padding(top = 2.dp)); Days(r)
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(8.dp)) { r.facts(kg).forEach { f -> Column(Modifier.weight(1f)) { Amount(f.v, f.unit, 21, 750); T(f.label, 12, 450, p.ink2, lines = 1) } } }
        r.best?.let { b -> Row(Modifier.fillMaxWidth().padding(top = 18.dp).clip(R16).background(p.sunk).padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Score(b.score, size = 40.dp); Column(Modifier.weight(1f)) { T("Best food of the week", 12, 450, p.ink2, lines = 1); T(b.name, 15, 650, lines = 1) } } }
    } }

/** Seven bars that fill up to the calorie goal, which is the dashed line. */
@Composable
private fun Days(r: Report) { val p = pal; val tm = rememberTextMeasurer(); val grow = rememberEnter(r.monday, 900); val v = r.days.map { if (it.goal > 0) it.n[Nu.KCAL] / it.goal else 0f }
    Spacer(Modifier.fillMaxWidth().padding(top = 14.dp).height(118.dp).semantics { contentDescription = "Share of the calorie goal: " + v.mapIndexed { i, x -> "${DAYS[i]} ${(x * 100).toInt()}%" }.joinToString() }.drawWithCache {
        val foot = 24.dp.toPx(); val h = size.height - foot; val slot = size.width / 7; val w = min(slot * .56f, 30.dp.toPx()); val c = CornerRadius(w * .42f); val top = 1.3f; val names = DAYS.map { tm.measure(it.take(1).uppercase(Locale.ENGLISH), style(12, 600, p.ink3)) }
        onDrawBehind { val g = grow.value
            for (i in 0..6) { val cx = slot * (i + .5f); val x = v.getOrElse(i) { 0f }; drawRoundRect(p.sunk, Offset(cx - w / 2, 0f), Size(w, h), c); val bh = (h * (x / top).coerceAtMost(1f) * stagger(g, i, 7, .45f)).coerceAtLeast(if (x > 0) w * .84f else 0f)
                if (x > 0) drawRoundRect(if (x > 1.08f) p.warn else p.accent, Offset(cx - w / 2, h - bh), Size(w, bh), c); drawText(names[i], topLeft = Offset(cx - names[i].size.width / 2f, h + 7.dp.toPx())) }
            val y = h - h / top; drawLine(p.ink2, Offset(0f, y), Offset(size.width, y), 1.4f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())), alpha = .7f) }
    }) }
private val DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

/** Hands the card over as a PNG. It gets a border in the colour of the app, because round corners turn black in most chats. */
private suspend fun share(ctx: Context, card: Bitmap, bg: Int) { val f = withContext(Dispatchers.IO) { val b = card.copy(Bitmap.Config.ARGB_8888, false); val pad = b.width / 16; val out = Bitmap.createBitmap(b.width + 2 * pad, b.height + 2 * pad, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).run { drawColor(bg); drawBitmap(b, pad.toFloat(), pad.toFloat(), null) }; File(File(ctx.cacheDir, "share").apply { mkdirs() }, "star-track-week.png").also { x -> x.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", f)
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", uri) }, null)) }

/** On Home, for the first days of a new week. */
@Composable
fun WeekCard(m: Modifier) { val p = pal; val last = Weekly.monday(Hub.now) - 7; val r = remember(Hub.log, Hub.moves, last) { Weekly.of(last, false) }
    Card(m, PaddingValues(16.dp), p.accentSoft, onClick = { Nav.open(Page.Week(last)) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Ico("trends", 22.dp, p.accentText, w = 2.1f)
        Column(Modifier.weight(1f)) { T("Your week is ready", 15, 650, lines = 1); T("${r.logged} days logged, ${r.stars} stars" + if (r.workouts > 0) ", ${r.workouts} ${if (r.workouts == 1) "workout" else "workouts"}" else "", 13, 400, p.ink2, lines = 1) }; Ico("next", 16.dp, p.ink3) } } }

/** Under Goals. */
@Composable
fun WeekRow() { val p = pal; Row(Modifier.fillMaxWidth().tap("Weekly report") { Nav.open(Page.Week()) }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico("trends", 21.dp, p.ink2) }
    Column(Modifier.weight(1f)) { T("Weekly report", 16, 600, lines = 1); T("What went well, best and worst food", 13, 400, p.ink2, lines = 1) }; Ico("next", 16.dp, p.ink3) } }
