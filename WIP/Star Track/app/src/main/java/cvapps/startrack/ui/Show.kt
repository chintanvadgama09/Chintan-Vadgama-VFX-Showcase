package cvapps.startrack.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.startrack.body.Move
import cvapps.startrack.body.Muscle
import cvapps.startrack.data.Ex
import cvapps.startrack.data.Learn
import cvapps.startrack.data.Train

/** The colours muscles have on the figure: the ones that do the work, the ones that help, and the ones that are stretched. */
val WORKS = Color(0xFFF4442B); val HELPS = Color(0xFFFF9E5C); val PULLS = Color(0xFF2FB2C6)

/** How this exercise goes in 3D, or null where the flat figure has to do. */
@Composable
fun rememberMove(e: Ex): Move? = if (Studio.broken) null else remember(e.id, Train.plan) { e.move3() }

/** Opens YouTube with videos of people doing exactly this. */
fun watch(c: Context, e: Ex) { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Learn.video(e)))) }.onFailure { Say.it("No browser found to open YouTube") } }

/** One round button on the figure, dark while it is on. */
@Composable
private fun Knob(label: String, on: Boolean, off: Color, size: Dp, onClick: () -> Unit, face: @Composable (Color) -> Unit) { val p = pal; val buzz = rememberBuzz()
    Box(Modifier.size(size).tap(label, deep = true) { buzz.tick(); onClick() }.clip(CircleShape).background(if (on) p.ink else off).semantics { contentDescription = label; selected = on }, Alignment.Center) { face(if (on) p.bg else p.ink2) } }

/** The figure, big. A finger turns it, a tap stops it. The buttons on it say who shows it, from where, and how fast. */
@Composable
fun Show(scene: Scene, e: Ex, mo: Move, m: Modifier = Modifier, fill: Color = pal.sunk) { val p = pal; val buzz = rememberBuzz(); val plate = if (p.dark) Color(0xFF363A32) else p.card; val none = Color.Transparent
    Box(m.clip(R24).background(fill)) { Model(scene, mo, "${e.name}, shown in 3D. Drag to turn it, tap to stop it.", foot = .13f) { buzz.tick(); scene.play(!scene.playing) }
        Row(Modifier.padding(10.dp).clip(CircleShape).background(plate).padding(3.dp)) { val w = womanShows
            Knob("Shown by a man", !w, none, 38.dp, { womanShows = false }) { Ico("man", 21.dp, it) }
            Knob("Shown by a woman", w, none, 38.dp, { womanShows = true }) { Ico("woman", 21.dp, it) } }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Row(Modifier.clip(CircleShape).background(plate).padding(3.dp), verticalAlignment = Alignment.CenterVertically) { val round = scene.turn == Turn.Round
                Knob("Let it turn by itself", round, none, 38.dp, { scene.view(Turn.Round, null) }) { Ico("turn", 20.dp, it, w = 2.1f) }
                for ((l, a) in VIEWS) { val on = !round && scene.side == a && !scene.moved; Box(Modifier.height(38.dp).tap("See it from there", deep = true) { buzz.tick(); scene.view(Turn.Still, a) }.clip(CircleShape).background(if (on) p.ink else none).semantics { selected = on }.padding(horizontal = 11.dp), Alignment.Center) { T(l, 13, 600, if (on) p.bg else p.ink2, lines = 1) } } }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Knob("Half speed", scene.slow, plate, 44.dp, { scene.slow(!scene.slow) }) { T("\u00bd\u00d7", 15, 700, if (scene.slow) it else p.ink) }
                val run = scene.playing; IcoBtn(if (run) "pause" else "play", if (run) "Stop" else "Go on", fill = if (run) plate else p.accent, ink = if (run) p.ink else p.accentInk, solid = !run) { buzz.tick(); scene.play(!run) } } } } }
private val VIEWS = listOf("Front" to 0f, "Side" to 90f, "Back" to 180f)

/** What happens right now and how to breathe with it, or for a dance step the count. */
@Composable
fun Now(scene: Scene, e: Ex, mo: Move, m: Modifier = Modifier) { val p = pal
    Row(m.fillMaxWidth().height(50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (mo.dance) for (k in 1..8) { val on = scene.count == k; Box(Modifier.weight(1f).height(38.dp).clip(CircleShape).background(if (on) p.accent else p.sunk), Alignment.Center) { T("$k", 15, if (on) 750 else 550, if (on) p.accentInk else p.ink2) } }
        else { val said by remember(e, mo) { derivedStateOf { Learn.says(e, mo, scene.pose, scene.still) } }; val out = said.second == "Breathe out"
            Box(Modifier.size(42.dp).background(p.accentSoft, CircleShape), Alignment.Center) { Ico("wind", 21.dp, p.accentText, w = 2.1f) }
            Column(Modifier.weight(1f)) { T(said.first, 17, 700, lines = 1); T(said.second, 14, 500, if (out) p.accentText else p.ink2, lines = 1) }
            if (mo.both) Box(Modifier.clip(CircleShape).background(p.sunk).padding(horizontal = 12.dp, vertical = 7.dp)) { T(if (scene.mirrored) "Right side" else "Left side", 13, 600, p.ink2, lines = 1) } } } }

/** A picture of every pose. Tap one and the figure goes there and waits. */
@Composable
fun Steps(scene: Scene, e: Ex, mo: Move, m: Modifier = Modifier, side: Dp = 20.dp) { if (mo.flow || mo.poses.size < 2) return; val p = pal; val buzz = rememberBuzz(); val names = remember(e, mo) { Learn.steps(e, mo) }; val at = scene.pose % names.size; val st = rememberLazyListState()
    LaunchedEffect(at) { if (names.size > 3 && !st.isScrollInProgress) st.animateScrollToItem((at - 1).coerceAtLeast(0)) }
    LazyRow(m.fillMaxWidth(), st, PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(names.size) { i -> val on = i == at
        Column(Modifier.width(96.dp).tap("${i + 1}: ${names[i]}", deep = true) { buzz.tick(); scene.upTo(i) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(96.dp, 112.dp).clip(R16).background(p.sunk).border(2.dp, if (on) p.accent else Color.Transparent, R16)) { Still(mo, 96.dp, 112.dp, pose = i)
                if (names.size > 2 && !mo.dance) Box(Modifier.padding(6.dp).size(20.dp).background(if (on) p.accent else p.card, CircleShape), Alignment.Center) { T("${i + 1}", 11, 700, if (on) p.accentInk else p.ink2) } }
            T(names[i], 12, if (on) 650 else 500, if (on) p.ink else p.ink2, Modifier.padding(top = 5.dp), TextAlign.Center, 2, 1.2f) } } } }

/** How to breathe right now, on a small plate. */
@Composable
fun Breath(scene: Scene, e: Ex, mo: Move, m: Modifier = Modifier, fill: Color = pal.sunk) { val p = pal; val s by remember(e, mo) { derivedStateOf { Learn.says(e, mo, scene.pose, scene.still).second } }
    Row(m.clip(CircleShape).background(fill).padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Ico("wind", 16.dp, p.ink2, w = 2.2f); T(s, 13, 600, if (s == "Breathe out") p.accentText else p.ink2, lines = 1) } }

/** What is coloured on the figure, in one line: what works and what is stretched. */
@Composable
fun Marks(mo: Move, m: Modifier = Modifier) { val l = remember(mo) { listOf(WORKS to mo.main, PULLS to mo.stretch).filter { it.second.isNotEmpty() } }; if (l.isEmpty()) return
    Row(m, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { l.forEach { (c, x) -> Row(Modifier.weight(1f, fill = false), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { Spacer(Modifier.size(8.dp).background(c, CircleShape)); T(x.joinToString { it.label.lowercase() }.replaceFirstChar { it.uppercase() }, 14, 450, pal.ink2, lines = 1) } } } }

/** Which muscles do the work, which help and which are stretched. Tap one and the figure turns so that it can be seen. */
@Composable
fun Works(mo: Move, m: Modifier = Modifier, onPick: ((Muscle) -> Unit)? = null) { val p = pal; val buzz = rememberBuzz(); val rows = remember(mo) { listOf(Triple("Works", WORKS, mo.main), Triple("Helps", HELPS, mo.help), Triple("Stretches", PULLS, mo.stretch)).filter { it.third.isNotEmpty() } }; if (rows.isEmpty()) return
    Column(m.fillMaxWidth(), Arrangement.spacedBy(10.dp)) { rows.forEach { (l, c, muscles) -> Row(Modifier.fillMaxWidth()) { Row(Modifier.width(92.dp).height(36.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Spacer(Modifier.size(10.dp).background(c, CircleShape)); T(l, 14, 600, p.ink2, lines = 1) }
        FlowRow(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { muscles.forEach { x -> Muscled(x, onPick?.let { f -> { buzz.tick(); f(x) } }) } } } } } }
@Composable
private fun Muscled(x: Muscle, onClick: (() -> Unit)?) = Box((if (onClick != null) Modifier.tap("Show ${x.label.lowercase()}", deep = true, onClick = onClick) else Modifier).clip(CircleShape).background(pal.sunk).height(36.dp).padding(horizontal = 13.dp), Alignment.Center) { T(x.label, 14, 550, lines = 1) }

/** What people often get wrong, and what to do instead. */
@Composable
fun Mistakes(e: Ex, m: Modifier = Modifier) { val l = remember(e.id) { Learn.tips(e) }; if (l.isEmpty()) return; val p = pal
    Column(m.fillMaxWidth()) { T("Common mistakes", 16, 650); l.forEach { t -> val i = t.indexOf(". ").let { if (it < 0) t.length - 1 else it } + 1
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp)) { Box(Modifier.padding(top = 1.dp).size(24.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico("x", 12.dp, p.warnText, w = 3f) }; Column(Modifier.weight(1f)) { T(t.take(i), 15, 600); if (i < t.length) T(t.drop(i).trim(), 14, 400, p.ink2) } } } } }

/** The way to real people doing it. */
@Composable
fun Videos(e: Ex, m: Modifier = Modifier) { val p = pal; val ctx = LocalContext.current
    Row(m.fillMaxWidth().tap("Real videos of ${e.name} on YouTube") { watch(ctx, e) }.clip(R24).background(p.sunk).padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(46.dp).background(p.accent, CircleShape), Alignment.Center) { Ico("video", 23.dp, p.accentInk, w = 2.1f) }
        Column(Modifier.weight(1f)) { T("Watch real people do it", 16, 650, lines = 1); T("Opens videos of this on YouTube", 13, 400, p.ink2, lines = 1) }; Ico("next", 18.dp, p.ink3) } }

/** Only the figure, with nothing to press, showing [e] and swaying a little. With another exercise it goes over to that one. */
@Composable
fun Demo(e: Ex, m: Modifier = Modifier, foot: Float = 0f) { val mo = rememberMove(e); val s = remember { Scene(Turn.Sway) }; if (mo != null) Model(s, mo, "${e.name}, shown in 3D", m, foot = foot) else if (e.motion.isNotEmpty()) Figure(e, m) }

/** How high the figure is on this screen: about [share] of it. */
@Composable
fun showHeight(share: Float, from: Int, to: Int) = (LocalConfiguration.current.screenHeightDp * share).coerceIn(from.toFloat(), to.toFloat()).dp
