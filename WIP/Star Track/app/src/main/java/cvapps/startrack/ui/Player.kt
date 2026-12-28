package cvapps.startrack.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Beat
import cvapps.startrack.data.Coach
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Speak
import cvapps.startrack.data.Item
import cvapps.startrack.data.Live
import cvapps.startrack.data.Maker
import cvapps.startrack.data.SetDone
import cvapps.startrack.data.Train
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.PaddingValues

private fun ms() = System.currentTimeMillis()
private fun mmss(s: Int) = "%d:%02d".format(s / 60, s % 60)
/** The clock, for as long as [on]. */
@Composable private fun rememberClock(on: Boolean, every: Long = 100): State<Long> = produceState(ms(), on) { value = ms(); while (on) { delay(every); value = ms() } }

/** The workout going on: one exercise at a time, one big button. Closing the page does not end it. */
@Composable
fun PlayerPage(end: Boolean = false) { val p = pal; val close = LocalClose.current; val v = LocalView.current; val live = Train.live; var ending by remember { mutableStateOf(end) }
    val ctx = LocalContext.current; DisposableEffect(v) { v.keepScreenOn = true; Sound.open(ctx); onDispose { v.keepScreenOn = false; Sound.close() } }
    val kept = remember { arrayOfNulls<Live>(1) }; if (live != null) kept[0] = live; val l = kept[0] ?: return; val over = ending || l.over && l.restTo == 0L
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("down", "Put it aside, it keeps going", onClick = close)
            Column(Modifier.weight(1f)) { T(l.session.name, 17, 700, lines = 1); if (l.session.guided) GuideLeft(l) else Elapsed(l) }; if (!over) { IcoBtn("sound", "Sound and voice") { Nav.open(Page.Sounds) }; SoftBtn("Finish") { ending = true } } }
        if (over || !l.session.guided) Track(l, Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        if (over) Ending(l, { ending = false; if (l.over && l.session.guided) guideAgain(); if (l.over) Train.edit(l.copy(restTo = 1L)) }, close) else if (l.session.guided) Guided(l) { ending = true } else Going(l)
    } }

@Composable private fun Elapsed(l: Live) { val t by rememberClock(true, 1000); T((if (l.left(t)) "" else mmss(((t - l.start) / 1000).toInt().coerceIn(0, 86_399)) + " \u00b7 ") + "${l.done} of ${l.of} sets", 13, 500, pal.ink2, lines = 1) }

/** One piece for each exercise, as long as it has sets. */
@Composable
private fun Track(l: Live, m: Modifier) { val p = pal; val done = rolling(l.done.toFloat(), 400)
    Spacer(m.fillMaxWidth().height(8.dp).drawBehind { val gap = 4.dp.toPx(); val n = l.session.items.size; val unit = (size.width - gap * (n - 1)) / l.of.coerceAtLeast(1); var x = 0f; val r = CornerRadius(size.height / 2); val lift = if (l.done > 0) done / l.done else 1f
        l.session.items.forEachIndexed { i, it -> val w = unit * it.sets; drawRoundRect(p.sunk, Offset(x, 0f), Size(w, size.height), r); val k = (l.sets[i].size.coerceAtMost(it.sets) * unit * lift.coerceAtMost(1f)); if (k > 0) drawRoundRect(p.accent, Offset(x, 0f), Size(k.coerceAtLeast(size.height), size.height), r)
            if (i == l.at) drawRoundRect(p.ink, Offset(x, 0f), Size(w, size.height), r, style = Stroke(1.5.dp.toPx())); x += w + gap } }) }

@Composable
private fun ColumnScope.Going(l: Live) { val p = pal; val buzz = rememberBuzz(); val i = l.item ?: return; val e = i.e; val sets = l.sets[l.at]; val coach = remember(i.ex, i.reps, i.sets) { Train.coach(i) }
    // The numbers for the next set: the last one of today, else what the coach suggests.
    var kg by remember(i.ex) { mutableFloatStateOf(sets.lastOrNull()?.kg ?: coach.kg) }; var reps by remember(i.ex) { mutableIntStateOf(sets.lastOrNull()?.reps?.takeIf { e.timed || e.minutes } ?: coach.reps) }
    fun log(n: Int) { val now = ms(); val s = l.sets.mapIndexed { k, x -> if (k == l.at) x + SetDone(n, if (e.loaded) kg else 0f) else x }; val y = l.copy(sets = s, last = now); val r = Maker.rest(e, Train.aim(Mode.Gym)) * l.session.slow / 100
        buzz.confirm(); Train.edit(if (y.over) y.copy(restTo = 0, rest = 0) else y.copy(at = if (y.full(y.at)) y.next() else y.at, restTo = now + r * 1000L, rest = r)) }
    val resting = l.restTo > 1L; LaunchedEffect(l.restTo) { if (l.restTo > 1L) { Sound.say(Speak.REST, true); val w = l.restTo - ms(); if (w > 0) { count(w); buzz.ring() }; Train.live?.let { if (it.restTo == l.restTo) Train.edit(it.copy(restTo = if (it.over) 1L else 0L)) } } }
    LaunchedEffect(l.at, sets.size, resting) { if (!resting && !l.full(l.at)) Sound.say(Speak.set(i, sets.size, if (e.loaded) kg else 0f, reps), true) }
    val mo = rememberMove(e); val scene = remember { Scene() }
    val page = rememberScrollState(); val scope = rememberCoroutineScope()
    /** Ticks an exercise off, this one with the numbers on screen, or opens it again. */
    fun tick(k: Int) { Train.edit(if (l.full(k)) l.untick(k) else l.tick(k, if (k == l.at) SetDone(reps, if (e.loaded) kg else 0f) else Train.target(l.session.items[k], l.sets[k]), ms())); if (k == l.at) scope.launch { page.animateScrollTo(0) } }
    fun go(k: Int) { buzz.tick(); scope.launch { page.animateScrollTo(0) }; Train.edit(l.copy(at = k.mod(l.session.items.size), restTo = if (l.over) 1L else 0L)) }
    Column(Modifier.weight(1f).verticalScroll(page).padding(horizontal = 16.dp)) {
        // The figure stays where it is and goes over to the next exercise by itself; it takes the room a taller phone has to spare.
        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(showHeight(.35f, 190, 360)).clip(R24).background(p.card)) {
            if (mo != null) { Model(scene, mo, "${e.name}, shown in 3D. Drag to turn it, tap to stop it.", foot = .1f) { buzz.tick(); scene.play(!scene.playing) }; Breath(scene, e, mo, Modifier.align(Alignment.BottomStart).padding(10.dp)) } else Box(Modifier.fillMaxSize().padding(10.dp)) { Figure(e) }
            Row(Modifier.align(Alignment.TopEnd).padding(10.dp), Arrangement.spacedBy(8.dp)) { val ctx = LocalContext.current; IcoBtn("video", "Real videos of ${e.name} on YouTube", size = 40.dp, fill = p.sunk, ink = p.ink2) { watch(ctx, e) }; IcoBtn("info", "How to do it", size = 40.dp, fill = p.sunk, ink = p.ink2) { Nav.open(Page.Exercise(i.ex)) }
                IcoBtn("swap", "Swap for another", size = 40.dp, fill = p.sunk, ink = p.ink2) { Nav.open(Page.Pick("Instead of ${e.name}", e.part, l.session.items.map { it.ex }.toSet()) { n -> swap(l.at, n) }) } }
            if (mo != null && !scene.playing) IcoBtn("play", "Go on", Modifier.align(Alignment.BottomEnd).padding(10.dp), 40.dp, p.accent, p.accentInk, solid = true) { buzz.tick(); scene.play(true) } }
        AnimatedContent(l.at, Modifier.fillMaxWidth(), transitionSpec = { val s = if (targetState >= initialState) 1 else -1; (slideInHorizontally(snappy()) { it / 3 * s } + fadeIn()) togetherWith (slideOutHorizontally(snappy()) { -it / 3 * s } + fadeOut()) }, label = "exercise") { at -> val x = l.session.items.getOrNull(at) ?: i; val now = rememberMove(x.e)
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(x.e.name, 24, 750, lines = 2, lh = 1.15f); T("Set ${(l.sets[at].size + 1).coerceAtMost(max(x.sets, l.sets[at].size))} of ${x.sets}" + if (now == null) " \u00b7 ${x.e.part.label.lowercase()}" else "", 14, 450, p.ink2)
                    if (now != null) Marks(now, Modifier.padding(top = 3.dp)) }
                IcoBtn("back", "Exercise before", size = 42.dp) { go(l.at - 1) }; IcoBtn("next", "Next exercise", size = 42.dp) { go(l.at + 1) } } }
        remember(i.ex) { Train.fit(Train.of(Mode.Gym)?.level ?: 1).against(e) }?.let { w -> Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(R16).background(p.card).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico("warn", 18.dp, p.warnText, w = 2.1f); T(w, 14, 500, m = Modifier.weight(1f)) } }
        Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(R16).background(p.accentSoft).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico("bolt", 18.dp, p.accentText, w = 2.1f); T(coach.why, 14, 500, m = Modifier.weight(1f)) }
        if (sets.isNotEmpty()) Row(Modifier.padding(top = 10.dp).fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { sets.takeLast(4).forEach { s -> Box(Modifier.clip(CircleShape).background(p.card).padding(horizontal = 12.dp, vertical = 7.dp)) { T(if (s.kg > 0) "${s.reps} \u00d7 ${Coach.kg(s.kg)} kg" else "${s.reps}" + if (e.timed) " s" else if (e.minutes) " min" else "", 13, 650, lines = 1) } }; Spacer(Modifier.weight(1f))
            Box(Modifier.tap("Take back the last set") { Train.edit(l.copy(sets = l.sets.mapIndexed { k, x -> if (k == l.at) x.dropLast(1) else x }, restTo = 0)) }.padding(8.dp)) { T("Undo", 13, 650, p.ink2) } }
        Card(Modifier.fillMaxWidth().padding(top = 12.dp), PaddingValues(start = 14.dp, end = 10.dp, top = 14.dp, bottom = 8.dp)) { Title("This workout") { T("${l.session.items.indices.count { l.full(it) }} of ${l.session.items.size}", 13, 600, p.ink2, Modifier.padding(end = 6.dp)) }; Spacer(Modifier.height(4.dp)); Checklist(l.session.items, l.sets, l.at, ::go, ::tick) }
        Spacer(Modifier.height(12.dp))
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp).animateContentSize(snappy())) {
        if (resting) Resting(l) else if (e.timed || e.minutes) Timed(i, reps, scene, { reps = it }, { buzz.confirm(); tick(l.at) }) { log(it) }
        else { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (e.loaded) Big("kg", kg, Coach.step(e, kg), Modifier.weight(1f)) { kg = it.coerceIn(0f, 500f) }; Big(if (e.sides) "reps each side" else "reps", reps.toFloat(), 1f, Modifier.weight(1f)) { reps = it.roundToInt().coerceIn(0, 200) } }
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) { SoftBtn("Set done", Modifier.weight(.75f), tall = true) { if (reps > 0) log(reps) else buzz.reject() }; Btn("Exercise done", Modifier.weight(1f), "check", enabled = reps > 0) { buzz.confirm(); tick(l.at) } } }
    } }

/** Another exercise in place of the one at [at]. Sets already done of the old one are gone, so it is only for one not started, or the rest of it. */
private fun swap(at: Int, n: cvapps.startrack.data.Ex) { val l = Train.live ?: return; val old = l.session.items[at]; val done = l.sets[at]
    val x = Maker.item(n, Train.of(Mode.Gym), Train.fit(Train.of(Mode.Gym)?.level ?: 1)).copy(sets = (old.sets - done.size).coerceAtLeast(1)); val items = l.session.items.toMutableList(); val sets = l.sets.toMutableList()
    if (done.isEmpty()) items[at] = x else { items[at] = old.copy(sets = done.size); items.add(at + 1, x); sets.add(at + 1, emptyList()) }
    Train.edit(l.copy(session = l.session.copy(items = items), sets = sets, at = if (done.isEmpty()) at else at + 1, restTo = 0)); Say.it("${n.name} instead, today only") }

/** A big number to change with one thumb. Tap it to type. */
@Composable
private fun Big(label: String, v: Float, step: Float, m: Modifier, on: (Float) -> Unit) { val p = pal; val buzz = rememberBuzz(); var typing by remember { mutableStateOf(false) }; var text by remember { mutableStateOf("") }; val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    Column(m.clip(R24).background(p.card).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) { T(label, 13, 550, p.ink2, lines = 1)
        if (typing) { LaunchedEffect(Unit) { fr.requestFocus() }; Field(text, { text = it; it.toFloatOrNull()?.let(on) }, "0", Modifier.fillMaxWidth().padding(vertical = 2.dp), number = true, focus = fr) { typing = false } }
        else Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { IcoBtn("minus", "Less $label", size = 44.dp, fill = p.sunk) { buzz.tick(); on(max(0f, v - step)) }
            Box(Modifier.weight(1f).tap("Type the $label") { text = Coach.kg(v); typing = true }, Alignment.Center) { T(Coach.kg(v), if (Coach.kg(v).length > 4) 22 else 28, 750, lines = 1, align = TextAlign.Center) }
            IcoBtn("plus", "More $label", size = 44.dp, fill = p.sunk) { buzz.tick(); on(v + step) } } } }

/** Waits [w] milliseconds, with a tick for each of the last three seconds and a bell at the end. */
private suspend fun count(w: Long) { if (w > 3000) delay(w - 3000); for (k in (w.coerceAtMost(3000) / 1000).toInt() downTo 1) { Sound.chime(Beat.Chime.Tick); delay(if (w < 3000 && k == 1) w - (w / 1000 - 1) * 1000 else 1000) }; Sound.chime(Beat.Chime.Go) }

/** Seconds left on a ring. Only this redraws while it runs. */
@Composable
private fun Countdown(to: Long, whole: Float, word: (Int) -> String, m: Modifier = Modifier) { val p = pal; val t by rememberClock(true); val left = ((to - t) / 1000f).coerceAtLeast(0f)
    Box(m.size(112.dp).drawBehind { val w = 8.dp.toPx(); val s = Size(size.width - w, size.height - w); drawArc(p.sunk, 0f, 360f, false, Offset(w / 2, w / 2), s, style = Stroke(w)); drawArc(p.accent, -90f, 360f * (left / whole).coerceIn(0f, 1f), false, Offset(w / 2, w / 2), s, style = Stroke(w, cap = StrokeCap.Round)) }, Alignment.Center) { val n = ceil(left).toInt(); Column(horizontalAlignment = Alignment.CenterHorizontally) { T(word(n), 26, 750, lines = 1) } } }

@Composable
private fun Resting(l: Live) { val p = pal; val i = l.item ?: return; val fresh = l.sets[l.at].isEmpty()
    Row(Modifier.fillMaxWidth().clip(R24).background(p.card).padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { Countdown(l.restTo, l.rest.toFloat().coerceAtLeast(1f), ::mmss)
        Column(Modifier.weight(1f)) { T("Rest", 20, 700); T(if (fresh) "Next: ${i.e.name}" else "Then set ${l.sets[l.at].size + 1} of ${i.sets}", 14, 450, p.ink2, lines = 2)
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("+15 s") { Train.edit(l.copy(restTo = l.restTo + 15_000, rest = l.rest + 15)) }; Btn("Go", tall = false) { Train.edit(l.copy(restTo = if (l.over) 1L else 0L)) } } } } }

/** Something held or done for a time: a moment to get ready, the time itself, and the other side after it when there is one. */
@Composable
private fun Timed(i: Item, n: Int, scene: Scene, set: (Int) -> Unit, done: () -> Unit, log: (Int) -> Unit) { val e = i.e; val p = pal; val buzz = rememberBuzz(); val unit = if (e.minutes) 60 else 1; var to by remember(i.ex) { mutableLongStateOf(0L) }; var side by remember(i.ex) { mutableIntStateOf(1) }; val whole = n * unit
    LaunchedEffect(to) { if (to > 0) { val lead = to - ms() - whole * 1000L; if (lead > 0) { delay(lead); Sound.chime(Beat.Chime.Go) }; count(max(0, to - ms())); buzz.ring(); if (e.sides && side == 1) { side = 2; to = ms() + (whole + 5) * 1000L } else { to = 0; side = 1; log(n) } } }
    // While the time runs, the figure holds what has to be held, on the side that is on.
    LaunchedEffect(to > 0, side) { scene.stay(if (to > 0) side else 0) }; DisposableEffect(Unit) { onDispose { scene.stay(0) } }
    if (to == 0L) { Big(if (e.minutes) "minutes" else if (e.sides) "seconds each side" else "seconds", n.toFloat(), if (e.minutes) 1f else 5f, Modifier.fillMaxWidth()) { set(it.roundToInt().coerceIn(1, 600)) }
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) { SoftBtn("Done", Modifier.weight(.6f), "check", tall = true) { done() }; Btn("Start the timer", Modifier.weight(1f), "play", enabled = n > 0) { side = 1; to = ms() + (whole + 4) * 1000L } } }
    else Row(Modifier.fillMaxWidth().clip(R24).background(p.card).padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { val t by rememberClock(true, 250); val left = ceil((to - t) / 1000f).toInt()
        Countdown(to, whole.toFloat(), { if (it > whole) "${it - whole}" else mmss(it) }); Column(Modifier.weight(1f)) { T(if (left > whole) (if (side == 2) "Switch sides" else "Get ready") else if (side == 2) "Other side" else "Go", 20, 700)
            SoftBtn("Stop here", Modifier.padding(top = 10.dp)) { val got = ((whole - left).coerceAtLeast(0) / unit.toFloat()).let { if (e.minutes) it.roundToInt() else it.toInt() }; val was = side; to = 0; side = 1; if (was == 2) log(n) else if (got > 0) log(got) } } } }

/** What it came to, and saving it. */
@Composable
private fun ColumnScope.Ending(l: Live, back: () -> Unit, close: () -> Unit) { val p = pal; val buzz = rememberBuzz(); var mins by remember { mutableIntStateOf(l.mins(Train.aim(l.session.mode))) }; val w = remember(l) { l.workout() }; val kcal = Train.kcal(l.session.met(Train.aim(l.session.mode)), mins); var sure by remember { mutableStateOf(false) }; val ask = remember(l) { Train.whole(l) }; var feel by remember { mutableStateOf<Int?>(null) }
    val best = remember(l) { val h = Train.history(); if (l.session.mode == Mode.Dance) emptyList() else Coach.records(w) { id -> h.flatMap { (_, x) -> x.done.filter { it.first == id }.flatMap { it.second } } } }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(84.dp).background(if (l.done > 0) p.accent else p.sunk, CircleShape), Alignment.Center) { Ico(if (l.over) "trophy" else "check", 38.dp, if (l.done > 0) p.accentInk else p.ink2, w = 2.2f) }
            T(if (l.over) "All of it, done" else if (l.done > 0) "Good work" else "Nothing done yet", 26, 750, m = Modifier.padding(top = 14.dp)); T(if (l.done == 0) "Go back and do some of it, or throw it away." else if (l.over) l.session.name else "${l.session.name}, ${l.tell}. Some is always better than none.", 14, 400, p.ink2, align = TextAlign.Center) }
        if (l.done > 0) { Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) { Card(Modifier.weight(1.3f), PaddingValues(12.dp)) { T("Time", 13, 550, p.ink2); Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { IcoBtn("minus", "Less time", size = 38.dp, fill = p.sunk) { buzz.tick(); mins = (mins - 1).coerceAtLeast(1) }; Amount("$mins", "min", 24, 750); IcoBtn("plus", "More time", size = 38.dp, fill = p.sunk) { buzz.tick(); mins = (mins + 1).coerceAtMost(300) } } }
                Card(Modifier.weight(1f).fillMaxHeight(), PaddingValues(12.dp)) { T("Burned", 13, 550, p.ink2); Spacer(Modifier.weight(1f)); Amount("$kcal", "kcal", 24, 750) } }
            if (ask) Card(Modifier.fillMaxWidth()) { Title("How was it?"); Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { listOf("Too hard" to -1, "Just right" to 0, "Too easy" to 1).forEach { (t, v) -> val on = feel == v; Box(Modifier.weight(1f).tap(t) { buzz.tick(); feel = if (on) null else v }.clip(CircleShape).background(if (on) p.ink else p.sunk).height(44.dp), Alignment.Center) { T(t, 14, 600, if (on) p.bg else p.ink, lines = 1) } } }
                T("The next one is made to match.", 13, 400, p.ink2, Modifier.padding(top = 10.dp)) }
            if (best.isNotEmpty()) Card(Modifier.fillMaxWidth(), fill = p.accentSoft) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Ico("trophy", 20.dp, p.accentText, w = 2.1f); T(if (best.size == 1) "A new best" else "${best.size} new bests", 17, 700) }; best.forEach { (e, s) -> Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) { T(e.name, 15, 550, m = Modifier.weight(1f), lines = 1); T(if (s.kg > 0) "${s.reps} \u00d7 ${Coach.kg(s.kg)} kg" else "${s.reps} ${e.word}", 15, 700) } } }
            Card(Modifier.fillMaxWidth()) { Title("What you did") { if (w.volume > 0) T("${f0(w.volume)} kg lifted", 13, 600, p.ink2) }; DoneList(w) } }
        Row(Modifier.fillMaxWidth().tap { if (!sure) sure = true else { buzz.reject(); Train.drop(); close(); Say.it("Workout thrown away") } }.padding(vertical = 12.dp), Arrangement.Center) { T(if (sure) "Tap again to throw it away" else "Throw it away", 14, 600, if (sure) p.warnText else p.ink2) }
    }
    Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp)) { SoftBtn("Go back", Modifier.weight(.6f), tall = true, onClick = back)
        Btn("Save workout", Modifier.weight(1f), "check", enabled = l.done > 0) { buzz.confirm(); val first = best.firstOrNull(); Train.finish(l, mins); val then = feel?.let { Train.felt(l.session, it) }; close(); Say.it("${l.session.name} saved: $mins min, $kcal kcal." + if (then != null) " $then" else "")
            if (first != null) Fanfare.cheer("trophy", if (best.size == 1) "New best" else "${best.size} new bests", first.let { (e, s) -> "${e.name}: ${s.reps} ${e.word}" + (if (s.kg > 0) " at ${Coach.kg(s.kg)} kg" else "") + if (best.size > 1) ", and ${best.size - 1} more." else "." }) } } }
