package cvapps.startrack.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.startrack.body.Move
import cvapps.startrack.body.Muscle
import cvapps.startrack.body.STAND
import cvapps.startrack.data.Ex
import cvapps.startrack.data.Worked
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Part
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The muscles from the shoulders down, the way they are looked for. */
private val DOWN = listOf(Muscle.Chest, Muscle.FrontDelt, Muscle.SideDelt, Muscle.RearDelt, Muscle.Biceps, Muscle.Triceps, Muscle.Forearm, Muscle.Abs, Muscle.Obliques, Muscle.Traps, Muscle.MidBack, Muscle.Lats, Muscle.LowBack, Muscle.HipFlexor, Muscle.Glutes, Muscle.SideGlute, Muscle.Quads, Muscle.Hams, Muscle.Inner, Muscle.Calves, Muscle.Shins, Muscle.Feet, Muscle.Neck)
private fun only(m: Muscle?) = FloatArray(Move.MUSCLES * 2) { if (m != null && it % Move.MUSCLES == m.ordinal) 1f else 0f }

/** Every exercise in pictures. Tap a muscle on the body to see what trains it. */
@Composable
fun LibraryPage(a: Page.Library) { val p = pal; val buzz = rememberBuzz(); var mode by remember { mutableStateOf(a.mode) }; var q by remember { mutableStateOf("") }; var g by remember { mutableStateOf<String?>(null) }; var at by remember { mutableStateOf(a.muscle) }; val st = rememberLazyGridState(); val scene = remember { Scene(Turn.Sway) }; val pool = remember(mode) { Moves.all.filter { it.mode == mode } }
    // Which muscles each one trains is read once, away from the screen.
    var found by remember { mutableStateOf<List<Pair<Ex, Int>>?>(null) }
    LaunchedEffect(mode, q, g, at) { found = withContext(Dispatchers.Default) { val w = q.trim().lowercase().split(' ').filter { it.isNotEmpty() }; pool.filter { e -> (g == null || e.part.group == g) && w.all { it in e.name.lowercase() || it in e.aka.lowercase() || it in e.part.label.lowercase() || it in e.part.group.lowercase() } }.map { it to (at?.let { m -> Worked.rank(it, m) } ?: 1) }.filter { it.second > 0 }.sortedBy { it.second } } }
    fun pick(m: Muscle?) { buzz.tick(); at = if (m == at) null else m; if (at != null) scene.show(m!!, true) else scene.reset() }
    LaunchedEffect(Unit) { a.muscle?.let { scene.show(it, true) } }; val row = rememberLazyListState(DOWN.indexOf(a.muscle).coerceAtLeast(0)); LaunchedEffect(at) { at?.let { row.animateScrollToItem((DOWN.indexOf(it) - 1).coerceAtLeast(0)) } }
    BoxWithConstraints(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) { val n = (maxWidth / 176.dp).toInt().coerceIn(2, 5); val w = (maxWidth - 32.dp - 10.dp * (n - 1)) / n
        Column { Top("All exercises"); Seg(Mode.entries.map { it.label }, mode.ordinal, Modifier.padding(horizontal = 16.dp), p.card) { mode = Mode.entries[it]; g = null }
            Field(q, { q = it }, "Search ${pool.size} ${mode.thing}s", Modifier.padding(horizontal = 16.dp).padding(top = 10.dp), icon = "search", fill = p.card, action = ImeAction.Search)
            LazyVerticalGrid(GridCells.Fixed(n), Modifier.fillMaxWidth().weight(1f).padding(top = 10.dp), st, PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
                if (!Studio.broken && q.isBlank()) item("body", full) { Card(Modifier.fillMaxWidth(), PaddingValues(top = 6.dp, bottom = 14.dp)) {
                    Box(Modifier.fillMaxWidth().height(showHeight(.34f, 230, 340))) { Model(scene, STAND, "A body to pick a muscle on. Drag to turn it.", head = .02f, foot = .1f, glow = remember(at) { only(at) }, onTouch = { it?.let(::pick) })
                        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).clip(CircleShape).background(p.sunk).padding(horizontal = 14.dp, vertical = 7.dp)) { T(at?.label ?: "Tap a muscle to see what trains it", 13, 600, if (at != null) p.ink else p.ink2, lines = 1) }
                        IcoBtn("turn", "See the other side", Modifier.align(Alignment.TopEnd).padding(end = 12.dp, top = 6.dp), fill = p.sunk, ink = p.ink2) { buzz.tick(); scene.other() } }
                    LazyRow(Modifier.padding(top = 10.dp), row, contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(DOWN) { m -> Chip(m.label, at == m, fill = p.sunk) { pick(m) } } } } }
                item("groups", full) { LazyRow(Modifier.bleed(16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(Part.groups(mode), { "$mode$it" }) { x -> Chip(x, g == x) { g = if (g == x) null else x } } } }
                val l = found; if (l != null) { item("count", full) { T(if (l.isEmpty()) "" else count(l.size, mode, at), 13, 600, p.ink2, Modifier.padding(horizontal = 4.dp)) }
                    if (l.isEmpty()) item("none", full) { Empty("search", "Nothing found", if (at != null) "No ${mode.thing} here trains your ${at!!.label.lowercase()}. Try another muscle or group." else "Try another word.") }
                    items(l, { it.first.id }) { (e, k) -> Cell(e, if (at == null) 0 else k, w) } } } } } }
private fun count(n: Int, mode: Mode, at: Muscle?) = "$n ${mode.thing}${if (n == 1) "" else "s"}" + if (at != null) " \u00b7 ${at.label.lowercase()}" else ""

/** One exercise as a picture with its name. [rank] says what it does for the muscle that was picked. */
@Composable
private fun Cell(e: Ex, rank: Int, w: Dp) { val p = pal; val mo = rememberMove(e)
    Column(Modifier.fillMaxWidth().tap(e.name) { Nav.open(Page.Exercise(e.id)) }.clip(R24).background(p.card)) { Box(Modifier.fillMaxWidth().height(w * .92f)) { if (mo != null) Still(mo, w, w * .92f) else Figure(e, Modifier.padding(16.dp), false)
            if (rank > 0) Mark(rank, Modifier.padding(10.dp)) }
        Column(Modifier.height(66.dp).padding(horizontal = 14.dp), Arrangement.Center) { T(e.name, 15, 650, lines = 2, lh = 1.2f); if (e.name.length < 20) T(e.aka.ifEmpty { e.part.label }, 13, 400, p.ink2, lines = 1) } } }
@Composable
private fun Mark(rank: Int, m: Modifier) = Row(m.clip(CircleShape).background(pal.sunk).padding(start = 9.dp, end = 11.dp, top = 5.dp, bottom = 5.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Spacer(Modifier.size(8.dp).background(listOf(WORKS, PULLS, HELPS)[rank - 1], CircleShape)); T(listOf("Works", "Stretches", "Helps")[rank - 1], 12, 600, pal.ink2, lines = 1) }

/** The front and the back of a body with the muscles that something trains, and their names. Tap it to see it big. */
@Composable
fun BodyMap(title: String, load: Worked, mode: Mode, m: Modifier = Modifier, lot: Float? = null, tall: Dp = 124.dp) { if (Studio.broken || load.empty) return; val p = pal; val g = remember(load, lot) { load.glow(lot) }
    Row(m.fillMaxWidth().tap("See the muscles") { Nav.open(Page.Muscles(title, load, mode, lot)) }.clip(R24).background(p.sunk).padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { Still(STAND, tall * .5f, tall, yaw = 0f, glow = g); Still(STAND, tall * .5f, tall, yaw = 180f, glow = g)
        Column(Modifier.weight(1f).padding(start = 8.dp), Arrangement.spacedBy(8.dp)) { for ((c, t) in told(load, lot)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Spacer(Modifier.padding(top = 6.dp).size(8.dp).background(c, CircleShape)); T(t, 13, 500, p.ink2, lines = 3, lh = 1.35f) } }
        Ico("next", 16.dp, p.ink3) } }
/** What the colours of a map stand for, with the first few names. */
private fun told(l: Worked, lot: Float?): List<Pair<Color, String>> { fun names(x: List<Muscle>, n: Int) = x.take(n).joinToString { it.label.lowercase() }.replaceFirstChar { it.uppercase() } + if (x.size > n) " and ${x.size - n} more" else ""
    val red = if (lot != null) l.worked.filter { l.of(it) >= lot } else l.aims; val rest = l.worked - red.toSet(); return listOf(WORKS to red, HELPS to if (red.size > 2) emptyList() else rest, PULLS to l.stretched).filter { it.second.isNotEmpty() }.map { (c, x) -> c to names(x, if (c == WORKS) 5 else 3) } }

/** The muscles something trained, on a body to turn around, with how many sets each got. */
@Composable
fun MusclesSheet(a: Page.Muscles) { val p = pal; val buzz = rememberBuzz(); val scene = remember { Scene(Turn.Round) }; var at by remember { mutableStateOf<Muscle?>(null) }; val l = a.load; fun sets(m: Muscle) = l.of(m).let { x -> if (x == 0f) if (m in l.stretched) "only stretched" else "nothing yet" else "${f1(x)} ${if (x == 1f) "set" else "sets"}" }
    Sheet(a.title, "Tap a muscle, or drag to turn. One that only helps gets half a set.") {
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(showHeight(.42f, 260, 430)).clip(R24).background(p.sunk)) { Model(scene, STAND, "The muscles that were trained. Drag to turn the body.", foot = .1f, glow = remember(a) { l.glow(a.lot) }, onTouch = { if (it != null) { buzz.tick(); at = it } })
            at?.let { m -> Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).tap("Exercises for ${m.label.lowercase()}", deep = true) { Nav.open(Page.Library(a.mode, m)) }.clip(CircleShape).background(p.card).height(42.dp).padding(start = 18.dp, end = 13.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T("${m.label} \u00b7 ${sets(m)}", 14, 600, lines = 1); Ico("next", 15.dp, p.ink2) } } }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(16.dp)) { for ((c, t) in listOf(WORKS to if (a.lot != null) "${f1(a.lot)} sets or more" else "Trained", HELPS to if (a.lot != null) "Less" else "Helps", PULLS to "Stretched")) Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { Spacer(Modifier.size(9.dp).background(c, CircleShape)); T(t, 13, 500, p.ink2, lines = 1) } }
        FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { for (m in l.worked + l.stretched) Chip(m.label + if (l.of(m) > 0) "  ${f1(l.of(m))}" else "", at == m, fill = p.sunk) { at = m; scene.show(m, true) } }
        if (l.missing.isNotEmpty() && a.lot != null) T("Nothing yet for: ${l.missing.joinToString { it.label.lowercase() }}.", 14, 400, p.ink2, Modifier.padding(top = 14.dp)) } }
