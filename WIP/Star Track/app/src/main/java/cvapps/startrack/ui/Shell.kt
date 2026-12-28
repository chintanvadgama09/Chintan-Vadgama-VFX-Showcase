package cvapps.startrack.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import cvapps.startrack.cycle.Her
import cvapps.startrack.data.Comps
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import cvapps.startrack.data.Friends
import cvapps.startrack.data.Hub
import kotlinx.coroutines.delay
import kotlin.math.max
import cvapps.startrack.data.Train
import cvapps.startrack.data.Update

/** Short messages above the tab bar, with an undo where one makes sense. */
object Say {
    class Msg(val text: String, val action: String?, val run: () -> Unit)
    var now by mutableStateOf<Msg?>(null)
    fun it(text: String, action: String? = null, run: () -> Unit = {}) { now = Msg(text, action, run) }
}

@Composable
fun Shell() {
    val p = pal
    // News waits in line: one message at a time, and none over a celebration.
    val next = Friends.news.firstOrNull(); val free = Say.now == null && Fanfare.queue.isEmpty() && Hub.profile.setUp && !Tour.on
    // Somebody new is shown round once, right after the first questions. Coming back from an account or a backup on a new phone counts as new too.
    val ctx = androidx.compose.ui.platform.LocalContext.current; LaunchedEffect(Hub.ready, Hub.profile.setUp) { if (Hub.ready) { if (!Hub.profile.setUp) Hub.note("tour", "todo") else { delay(600); Tour.begin(Update.version(ctx)); Update.check(ctx) } } }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Tour.spots.clear(); Tour.lists.clear() } }
    LaunchedEffect(next, free) { if (next != null && free) { Friends.news.remove(next); val there = !next.comps && Nav.stack.lastOrNull()?.page is Page.Friends
        Say.it(next.text, if (there) null else "See") { if (next.comps) { Nav.stack.clear(); if (Nav.tab != Tab.Goals) Nav.go(Tab.Goals) } else Nav.open(Page.Friends) } } }
    // Back goes to the home tab first, and only then out of the app.
    BackHandler(Hub.ready && Hub.profile.setUp && Nav.stack.isEmpty() && Nav.tab != Tab.Home) { Nav.go(Tab.Home) }
    Box(Modifier.fillMaxSize().background(p.bg)) {
        if (Hub.ready) {
            // The Cycle section is there for women only.
            LaunchedEffect(Her.shown) { if (!Her.shown && Nav.tab == Tab.Cycle) Nav.go(Tab.Home) }
            val been = remember { mutableStateListOf(Tab.Home) }; if (Nav.tab !in been) been += Nav.tab
            Tab.entries.forEach { t -> if (t in been) Stage(t) }
            Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().height(56.dp).background(Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg)))); Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars).background(p.bg))
            Spacer(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(p.bg.copy(alpha = .94f)))
            BottomBar(Modifier.align(Alignment.BottomCenter))
            if (!Hub.profile.setUp) Welcome()
        }
        // Sheets wait for the data: a notification can open the weight sheet before the last weight is known.
        if (Hub.ready) Nav.stack.toList().forEachIndexed { i, o -> androidx.compose.runtime.key(o) { OverlayHost(o, i == Nav.stack.lastIndex) { PageContent(o.page) } } }
        // Messages stay readable over a celebration.
        if (Hub.ready && Hub.profile.setUp && !Tour.on && Nav.stack.none { it.page is Page.New }) Party()
        if (Hub.ready && Hub.profile.setUp) TourHost()
        Toasts()
        WipeHost()
    }
}

/** One tab. It stays in memory once visited, but costs nothing while hidden: it is not placed, and its animations wait. */
@Composable
private fun BoxScope.Stage(t: Tab) {
    val on = Nav.tab == t; val a = remember { Animatable(if (on) 1f else 0f) }; val active = rememberUpdatedState(on)
    LaunchedEffect(on) { if (on) a.animateTo(1f, tween(260, easing = EaseOut)) else a.animateTo(0f, tween(110)) }
    CompositionLocalProvider(LocalActive provides active, LocalReveals provides remember { Reveals() }) {
        Box(Modifier.fillMaxSize().layout { m, c -> val r = m.measure(c); layout(r.width, r.height) { if (a.value > 0f || on) r.place(0, 0) } }.graphicsLayer { alpha = a.value; translationY = (1 - a.value) * (if (on) 14.dp.toPx() else 0f); compositingStrategy = CompositingStrategy.ModulateAlpha }) {
            when (t) { Tab.Home -> Home(); Tab.Diary -> Diary(); Tab.Train -> Workouts(); Tab.Goals -> Goals(); Tab.Cycle -> cvapps.startrack.cycle.CycleTab() } }
    }
}

@Composable
private fun BottomBar(m: Modifier) {
    val p = pal; val buzz = rememberBuzz(); val anchor = rememberAnchor()
    Row(m.navigationBarsPadding().padding(bottom = 10.dp, start = 16.dp, end = 16.dp).widthIn(max = 480.dp).fillMaxWidth().shadow(if (p.dark) 0.dp else 14.dp, CircleShape, ambientColor = p.ink3, spotColor = p.ink3).clip(CircleShape).background(if (p.dark) p.sunk else p.card).height(68.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // The tab's icon lifts and a small pill grows under it when picked. A dot means a workout is going on, or something is left on today's plan.
        @Composable fun item(t: Tab, dot: Boolean = false) { val on = Nav.tab == t; val c = if (on) p.accentText else p.ink2; val k by animateFloatAsState(if (on) 1f else 0f, bouncy(), label = "tab")
            Column(Modifier.weight(1f).spot("tab.${t.name}").tap(t.label, deep = true) { buzz.tick(); Nav.go(t) }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(48.dp, 28.dp).drawBehind { if (k > .01f) { val w = size.width * (.45f + .55f * k.coerceAtMost(1.1f)); drawRoundRect(p.accentSoft, Offset((size.width - w) / 2, 0f), Size(w, size.height), CornerRadius(size.height / 2), alpha = k.coerceIn(0f, 1f)) }
                    if (dot) drawCircle(p.warn, 3.5.dp.toPx(), Offset(size.width / 2 + 13.dp.toPx(), 4.dp.toPx())) }, Alignment.Center) { Ico(t.icon, 24.dp, c, Modifier.graphicsLayer { translationY = -1.5.dp.toPx() * k }, w = if (on) 2.2f else 1.8f) }
                Fit(t.label, 11, if (on) 700 else 500, c, Modifier.padding(top = 2.dp)) } }
        val left = Comps.invites().isNotEmpty() || Friends.asks.isNotEmpty() || Friends.unread > 0 || java.time.LocalTime.now().hour >= 17 && Hub.planned(Hub.now).any { !it.done(Hub.value(Hub.now, it)) }
        item(Tab.Home); item(Tab.Diary)
        Box(Modifier.padding(horizontal = 4.dp).size(56.dp).spot("scan").anchor(anchor).tap("Scan a pack", deep = true) { buzz.key(); Nav.open(Page.Scan, anchor.rect, 28.dp, p.accent, "scan") }.clip(CircleShape).background(p.accent), Alignment.Center) { Ico("scan", 26.dp, p.accentInk, w = 2.2f) }
        if (Her.shown) item(Tab.Cycle, Her.used && Her.dot && Nav.tab != Tab.Cycle)
        item(Tab.Train, Train.live != null && Nav.tab != Tab.Train); item(Tab.Goals, left && Nav.tab != Tab.Goals)
    }
}

@Composable
private fun BoxScope.Toasts() {
    val m = Say.now ?: return; val p = pal; val a = remember(m) { Animatable(0f) }
    LaunchedEffect(m) { a.animateTo(1f, snappy()); delay(if (m.action != null) 4800 else max(2600L, m.text.length * 62L)); a.animateTo(0f, tween(180)); if (Say.now === m) Say.now = null }
    Row(Modifier.align(Alignment.BottomCenter).imeNav().padding(bottom = 92.dp, start = 20.dp, end = 20.dp).graphicsLayer { alpha = a.value.coerceIn(0f, 1f); translationY = (1 - a.value) * 40.dp.toPx() }.clip(CircleShape).background(p.ink).padding(start = 20.dp, end = if (m.action != null) 8.dp else 20.dp).height(50.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        T(m.text, 14, 550, p.bg, Modifier.weight(1f, false), lines = 2)
        if (m.action != null) Box(Modifier.tap(m.action) { m.run(); Say.now = null }.clip(CircleShape).background(p.bg.copy(alpha = .16f)).padding(horizontal = 14.dp, vertical = 8.dp)) { T(m.action, 14, 700, p.bg) }
    }
}

@Composable
private fun PageContent(page: Page) {
    when (page) {
        Page.Scan -> ScanPage(); Page.Profile -> ProfilePage(); is Page.Add -> AddPage(page.meal, page.day); is Page.Ate -> AtePage(page.meal, page.day); is Page.Ideas -> IdeasSheet(page.meal, page.day); is Page.Eat -> EatSheet(page); is Page.Edit -> EditPage(page.food, page.then)
        Page.Weigh -> WeighSheet(); Page.Moves -> MoveSheet(); Page.Water -> WaterSheet(); Page.Body -> BodySheet(); is Page.Fast -> FastPage(page.vrat); Page.AllNutrients -> NutrientSheet(); is Page.Clock -> ClockSheet(page.title, page.key)
        Page.Friends -> FriendsPage(); is Page.Friend -> FriendSheet(page.uid); is Page.Mixed -> MixedSheet(page.user); Page.SignOut -> SignOutSheet(); is Page.Keep -> KeepSheet(page.items, page.meal); is Page.Saved -> MealSheet(page.combo, page.meal, page.day)
        Page.Trends -> TrendsPage(); Page.New -> NewSheet(); is Page.Week -> WeekPage(page.monday); is Page.Habit -> HabitSheet(page.habit); is Page.Tally -> TallySheet(page.habit, page.day); Page.Badges -> BadgesSheet(); is Page.NewComp -> NewCompPage(page.with); is Page.Comp -> CompPage(page.id)
        Page.Foods -> FoodsPage(); is Page.Library -> LibraryPage(page); is Page.Muscles -> MusclesSheet(page); is Page.Ingredients -> IngredientsPage(page.then); is Page.Setup -> SetupPage(page.mode); is Page.Quiz -> QuizPage(page.mode); Page.Sounds -> SoundSheet(); is Page.Day -> DayPage(page.id); is Page.Player -> PlayerPage(page.end); is Page.Skip -> SkipSheet(page.day); is Page.Exercise -> ExerciseSheet(page.id); is Page.Pick -> PickPage(page); is Page.Her -> cvapps.startrack.cycle.HerPage(page.at)
    }
}
