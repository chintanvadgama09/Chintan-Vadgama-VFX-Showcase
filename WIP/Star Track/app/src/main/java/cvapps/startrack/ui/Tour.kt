package cvapps.startrack.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import cvapps.startrack.cycle.Her
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Train
import cvapps.startrack.data.Update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The first look round. A spotlight moves over the real screens, one stop at a time, and a card says what each is for. It starts by itself once, on a new phone,
 * can be skipped at any moment, and is in the profile for whenever somebody wants to see it again.
 */
object Tour {
    /** [spot] is what the light falls on, [item] the part of the list it is in, which has to be in view first. */
    class Stop(val spot: String, val tab: Tab, val title: String, val text: String, val item: String? = null) { /** The page behind is what this one is about, so it stays easy to see. */ val light get() = spot.startsWith("tab.") }
    private val ALL = listOf(
        Stop("energy", Tab.Home, "Your day at a glance", "What is left of your calories today, with protein, carbs and fat. It fills up as you log what you eat.", "energy"),
        Stop("meals", Tab.Home, "Log a meal in seconds", "Tap + to search 13,000 foods. \u201cSay or type\u201d logs a whole meal at once, like \u201c2 roti, dal and chaas\u201d. \u201cWhat to eat?\u201d finds something that still fits today.", "meals"),
        Stop("scan", Tab.Home, "Scan any pack", "Point the camera at the nutrition table or the barcode, and you get a rating out of 10. What the ingredients mean is one tap more."),
        Stop("tab.Diary", Tab.Diary, "Everything you ate", "Each meal of the day, and how much salt, sugar and fat came with it. The button at the top right shows your trends."),
        Stop("tab.Cycle", Tab.Cycle, "Your cycle, only yours", "Period, fertile days, moods, a pregnancy or the years when it all changes, and an assistant that answers without internet. Nobody else sees it, and you can lock it."),
        Stop("tab.Train", Tab.Train, "Workouts made for you", "Gym, yoga or dance, every move shown in 3D. Say what hurts and what you own, and the plan is built around it. Skip a day and the rest moves along."),
        Stop("tab.Goals", Tab.Goals, "Goals, fasting and friends", "Stars, quests and your weekly report, a fasting timer with vrat days, and friends to compete with."),
        Stop("me", Tab.Home, "Everything about you", "Your goal, diet, allergies and injuries, reminders, your watch and your backup. You can take this tour again from there."))
    private val MEN = ALL.filter { it.tab != Tab.Cycle }
    private val GIRLS = ALL.map { if (it.tab == Tab.Cycle) Stop(it.spot, it.tab, it.title, "Your period, moods and signs, what is normal, and an assistant that answers without internet. Nobody else sees it, and you can lock it.") else it }
    /** The Cycle tab is there for women only, and it is left alone while it is locked. */
    val STOPS get() = if (Hub.profile.male || Her.own.lock) MEN else if (Her.teen) GIRLS else ALL

    /** -1 is off, 0 asks whether to start, the stops count from 1, and after them comes one last card. */
    var at by mutableIntStateOf(-1); private set
    val on get() = at >= 0
    internal val spots = HashMap<String, LayoutCoordinates>(); internal val lists = HashMap<Tab, LazyListState>()
    fun start(ask: Boolean = false) { Nav.stack.clear(); Hub.day = Hub.now; at = if (ask) 0 else 1 }
    fun go(by: Int) { at = (at + by).coerceIn(1, STOPS.size + 1) }
    fun end() { at = -1; Hub.note("tour", "done") }

    /** Called when the app is ready. Somebody new gets the tour. Somebody who knows the app hears once what came with this version, if there is anything in it for them: what 2.2.0 brought is for women. */
    fun begin(version: String) { if (on || Nav.stack.isNotEmpty()) return; val was = Hub.note("version") ?: "0"
        if (Hub.note("tour") == "todo") start(true) else if (was != version && (!Hub.profile.male || Update.newer("2.1.0", was))) Nav.open(Page.New); Hub.note("version", version) }
}
/** Marks what the tour can point at. */
fun Modifier.spot(key: String) = onPlaced { Tour.spots[key] = it }

/** Scrolls until the item [key] is all in view, or to the top without one. */
private suspend fun bring(l: LazyListState, key: String?) { if (key == null) { l.animateScrollToItem(0); return }
    for (k in 0..14) { val v = l.layoutInfo; val i = v.visibleItemsInfo.firstOrNull { it.key == key }; if (i == null) { if (!l.canScrollForward) return; l.animateScrollBy(v.viewportSize.height * .5f); continue }
        val over = i.offset + i.size - (v.viewportEndOffset - v.afterContentPadding); if (i.offset < 0) l.animateScrollBy(i.offset.toFloat()) else if (over > 0) l.animateScrollBy(min(over, i.offset).toFloat()); return } }

@Composable
fun TourHost() { val on = Tour.on; val fade by animateFloatAsState(if (on) 1f else 0f, tween(260), label = "tour"); val held = remember { intArrayOf(0) }; if (on) held[0] = Tour.at; if (!on && fade < .01f) return
    val p = pal; val d = LocalDensity.current; val buzz = rememberBuzz(); val at = held[0]; val stop = Tour.STOPS.getOrNull(at - 1); val last = at > Tour.STOPS.size
    val hole = remember { Animatable(Rect.Zero, Rect.VectorConverter) }; var goal by remember { mutableStateOf<Rect?>(null) }; val round = stop != null && stop.item == null; val rad by animateFloatAsState(if (round) 1f else 0f, tween(300), label = "round"); val dim by animateFloatAsState(if (stop?.light == true) .42f else .66f, tween(300), label = "dim")
    BackHandler(on) { if (at > 1) Tour.go(-1) else Tour.end() }
    LaunchedEffect(at, on) { if (!on) return@LaunchedEffect
        if (stop == null) { goal = null; val c = hole.value.center; if (!hole.value.isEmpty) hole.animateTo(Rect(c, 0f), tween(220)); return@LaunchedEffect }
        if (Nav.tab != stop.tab) Nav.go(stop.tab); for (k in 0..40) { if (Tour.lists[stop.tab] != null) break; delay(30) }; Tour.lists[stop.tab]?.let { bring(it, stop.item) }
        // The page may still be sliding in. The light follows until it stands still.
        var was: Rect? = null; while (true) { val r = Tour.spots[stop.spot]?.takeIf { it.isAttached }?.boundsInRoot(); if (r != null && !r.isEmpty && r != was) { was = r; goal = r; launch { if (hole.value.isEmpty) hole.snapTo(Rect(r.center, 0f)); hole.animateTo(r, spring(.84f, 300f)) } }; delay(60) } }
    var tall by remember { mutableIntStateOf(0) }; var h by remember { mutableIntStateOf(0) }; val y = remember { Animatable(-1f) }; val e = remember(at) { Animatable(0f) }; LaunchedEffect(at) { e.animateTo(1f, tween(320, easing = EaseOut)) }
    val gap = with(d) { 18.dp.toPx() }; val rim = with(d) { 6.dp.toPx() }; val top = WindowInsets.statusBars.getTop(d) + gap; val foot = tall - WindowInsets.navigationBars.getBottom(d) - gap; val g = goal
    // Under what is lit up when there is room, above it otherwise.
    val want = if (g == null || stop == null) (tall - h) / 2f else if (g.bottom + rim + gap + h <= foot) g.bottom + rim + gap else if (g.top - rim - gap - h >= top) g.top - rim - gap - h else foot - h
    LaunchedEffect(want, h > 0) { if (h > 0) { if (y.value < 0) y.snapTo(want) else y.animateTo(want, snappy()) } }
    Box(Modifier.fillMaxSize().onSizeChanged { tall = it.height }.graphicsLayer { alpha = fade }.pointerInput(Unit) { detectTapGestures { o -> if (!hole.value.isEmpty && hole.value.inflate(rim).contains(o)) { buzz.tick(); Tour.go(1) } } }) {
        Spacer(Modifier.fillMaxSize().drawBehind { val r = hole.value; val x = r.inflate(rim); val c = CornerRadius((28.dp.toPx() + (x.minDimension / 2 - 28.dp.toPx()) * rad).coerceAtMost(x.minDimension / 2)); val open = r.width > 1f
            drawPath(Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); if (open) addRoundRect(RoundRect(x, c)) }, Color.Black, dim); if (open) drawRoundRect(p.accent, x.topLeft, x.size, c, Stroke(3.dp.toPx())) })
        Column(Modifier.align(Alignment.TopCenter).offset { IntOffset(0, y.value.coerceAtLeast(0f).roundToInt()) }.graphicsLayer { alpha = if (y.value < 0) 0f else 1f }.padding(horizontal = 16.dp).widthIn(max = 440.dp).fillMaxWidth().onSizeChanged { h = it.height }.pointerInput(Unit) { detectTapGestures { } }.clip(R24).background(p.card).padding(20.dp)) {
            if (stop != null) Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { for (i in 1..Tour.STOPS.size) Spacer(Modifier.weight(1f).height(4.dp).background(if (i <= at) p.accent else p.line, CircleShape)); Box(Modifier.padding(start = 8.dp).tap("Skip the tour") { Tour.end() }.padding(vertical = 4.dp, horizontal = 4.dp)) { T("Skip", 14, 600, p.ink2) } }
            Column(Modifier.graphicsLayer { alpha = e.value; translationY = (1 - e.value) * 12.dp.toPx() }) {
                if (stop != null) { T(stop.title, 21, 700); T(stop.text, 15, 400, p.ink2, Modifier.padding(top = 4.dp)) }
                else if (!last) { Logo(56.dp, p.mark, p.markCut); T(Hub.profile.name.trim().substringBefore(' ').let { if (it.isEmpty()) "Welcome" else "Welcome, $it" }, 26, 750, m = Modifier.padding(top = 12.dp)); T("Shall I show you round? ${if (Tour.STOPS.size == 8) "Eight" else "Seven"} stops, about a minute. You can also do it later from your profile.", 15, 400, p.ink2, Modifier.padding(top = 4.dp)) }
                else { val has = Train.plan != null; T(if (has) "That was it" else "Want a workout plan?", 24, 750); T(if (has) "Tap around and see what fits you." else "Pick one and answer a few questions. The plan is then made for your body, and leaves out what hurts.", 15, 400, p.ink2, Modifier.padding(top = 4.dp))
                    if (!has) Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp)) { Mode.entries.forEach { m -> Column(Modifier.weight(1f).tap(m.label, deep = true) { buzz.confirm(); Tour.end(); Shown.mode = m; if (Nav.tab != Tab.Train) Nav.go(Tab.Train); Nav.open(Page.Quiz(m)) }.clip(R16).background(p.accentSoft).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { Ico(m.icon, 26.dp, p.accentText, w = 2f); T(m.label, 15, 650, m = Modifier.padding(top = 6.dp)) } } } }
            }
            Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(10.dp)) {
                if (stop != null) { if (at > 1) SoftBtn("Back", Modifier.weight(.6f), tall = true) { buzz.tick(); Tour.go(-1) }; Btn("Next", Modifier.weight(1f)) { buzz.tick(); Tour.go(1) } }
                else if (!last) { SoftBtn("Skip", Modifier.weight(.6f), tall = true) { Tour.end() }; Btn("Show me round", Modifier.weight(1f)) { buzz.confirm(); Tour.go(1) } }
                else if (Train.plan != null) Btn("Done", Modifier.weight(1f)) { buzz.confirm(); Tour.end() } else SoftBtn("Not now", Modifier.weight(1f), tall = true) { Tour.end() } }
        } } }

// ── versions ──────────────────────────────────────────────────────────────────────────────────────────
/** What came with 2.2.0, all of it for women. */
private fun forHer(teen: Boolean) = listOfNotNull(
    Triple("cycle", "A section of your own", "Cycle, the new button in the bar: your period, moods and signs, a calendar, and what is likely to come next."),
    Triple("egg", "Fertile days", "When they are likely, how sure that is, and what helps before a pregnancy.").takeIf { !teen },
    Triple("baby", "Pregnancy, week by week", "How the baby grows, check-ups, kicks and contractions, and the time after the birth.").takeIf { !teen },
    Triple("sun", "The years before menopause", "What changes in the body and in the mood, and what helps.").takeIf { !teen },
    Triple("sparkle", "An assistant for your questions", "It answers without internet, and it knows your own cycle."),
    Triple("note", "Journal and health records", "Notes, blood values, appointments and tablets, and a report for your doctor."),
    Triple("dumbbell", "It works with the rest", if (teen) "Softer workouts on the days of your period, if you like." else "Softer workouts on period days. In a pregnancy your plan and your calories change with you."),
    Triple("lock", "Only yours", "It stays on your phone until you switch sync on. Friends never see it, and you can lock it."))
/** What a man hears about it. */
private val FOR_HIM = listOf(Triple("cycle", "A section for women", "Women who use Star Track now have a place for their period, a pregnancy and the years when it all changes. For you everything is as it was."))
/** What came with 2.1.0, for everybody. */
private val BODY = listOf(
    Triple("man", "Every exercise in 3D", "A 3D body shows all 349 exercises, poses and dance steps. One finger turns it, two fingers come closer."),
    Triple("pulse", "See what works", "Red muscles do the job, orange ones help and blue ones are stretched. With when to breathe, and the common mistakes."),
    Triple("search", "All exercises", "A new library in Workouts. Tap a muscle on the body to see what trains it."),
    Triple("trends", "Your week on a body", "Which muscles you trained in the last 7 days, and which still wait."),
    Triple("video", "Real people too", "One tap opens videos of exactly that move on YouTube."),
    Triple("wind", "Calm yoga", "Sun salutations go at one easy breath a move. Nothing hurries any more."),
    Triple("check", "Fixed", "A class that began with a two-sided pose left out the right side."))

/** What came with this version. */
@Composable
fun NewSheet() { val p = pal; val close = LocalClose.current; val v = Update.version(LocalContext.current); val him = Hub.profile.male
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet("New in $v") { NewLines(if (him) FOR_HIM else forHer(Her.teen)); if (him) { T("Since 2.1.0", 13, 600, p.ink2, Modifier.padding(top = 4.dp, bottom = 12.dp)); NewLines(BODY) }
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) { SoftBtn("Close", Modifier.weight(.6f), tall = true) { close() }; if (him) Btn("Show me round", Modifier.weight(1f)) { Tour.start() } else Btn("Take a look", Modifier.weight(1f)) { Nav.stack.clear(); if (Nav.tab != Tab.Cycle) Nav.go(Tab.Cycle) } } } } }
@Composable
private fun NewLines(l: List<Triple<String, String, String>>) { val p = pal; l.forEach { (i, t, s) -> Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico(i, 21.dp, p.ink) }; Column(Modifier.weight(1f)) { T(t, 15, 650); T(s, 13, 400, p.ink2) } } } }

private fun mb(bytes: Long) = if (bytes > 0) ", ${(bytes / 1e6).roundToInt()} MB" else ""
@Composable
private fun rememberGet(): (Update.Release) -> Unit { val ctx = LocalContext.current; return { r -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.url))) }.onFailure { Say.it("No browser found to download it") } } }

/** The last card of the profile: which version this is, and whether there is a newer one. */
@Composable
fun VersionCard(m: Modifier) { val p = pal; val ctx = LocalContext.current; val buzz = rememberBuzz(); val v = Update.version(ctx); val new = Update.new; val get = rememberGet()
    Card(m) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Logo(40.dp, p.mark, p.markCut, trail = false); Column(Modifier.weight(1f)) { T("Star Track $v", 17, 700)
            T(if (new != null) "Version ${new.version} is out${mb(new.bytes)}" else when (Update.look) { Update.Look.Looking -> "Looking for a newer version\u2026"; Update.Look.Done -> "This is the newest version"; Update.Look.Failed -> "Could not look for a newer version. Are you online?"; Update.Look.Idle -> "Looks for a newer version once a day" }, 13, 450, if (new != null) p.accentText else p.ink2) } }
        if (new != null) { Btn("Download ${new.version}", Modifier.fillMaxWidth().padding(top = 14.dp), "down2") { buzz.confirm(); get(new) }; T("Open the file when it is there. Your diary and settings stay as they are.", 13, 400, p.ink2, Modifier.padding(top = 8.dp)) }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("What's new", Modifier.weight(1f)) { Nav.open(Page.New) }; SoftBtn("Show me round", Modifier.weight(1f)) { Tour.start() } }
        if (new == null) SoftBtn("Look for a newer version", Modifier.fillMaxWidth().padding(top = 8.dp)) { buzz.tick(); Update.check(ctx, true) } } }

/** On Home, when a newer version is out. Waving it away is for that version only. */
@Composable
fun UpdateCard(r: Update.Release, m: Modifier) { val p = pal; val get = rememberGet()
    Card(m, PaddingValues(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), p.accentSoft) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Star Track ${r.version} is out", 15, 650, lines = 1); T("You have ${Update.version(LocalContext.current)}${mb(r.bytes)}", 13, 400, p.ink2, lines = 1) }; Btn("Download", tall = false) { get(r) }; IcoBtn("x", "Not now", size = 38.dp, fill = Color.Transparent, ink = p.ink2) { Update.wave() } } } }
