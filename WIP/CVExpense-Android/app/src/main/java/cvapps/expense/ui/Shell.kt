package cvapps.expense.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.data.Snap
import cvapps.expense.data.Trip
import cvapps.expense.data.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import kotlin.math.abs
import kotlin.math.sign

val TopH = 58.dp
val BarH = 64.dp
val MaxW = 600.dp

@Composable
fun Shell() {
    val p = pal
    val reveals = remember { Reveals() }
    var warm by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { delay(1400); for (i in 1..Tab.entries.size) { warm = i; delay(260) } } // build the other tabs while nothing is happening
    BackHandler(Nav.tab != Tab.Home) { if (Nav.tab == Tab.Ledger && Nav.ledger.day != null) Nav.ledger.day = null else Nav.go(Tab.Home) }
    LaunchedEffect(Hub.pendingShortcut) {
        val s = Hub.pendingShortcut ?: return@LaunchedEffect
        when {
            s.startsWith("join:") -> { delay(200); Nav.open(Page.Join(s.substring(5))) }
            s.startsWith("trip:") -> { delay(120); Nav.stack.clear(); Nav.open(Page.TripView(s.substring(5))) }
            s.startsWith("pay:") -> Hub.snap?.let { sn -> val x = sn.own.firstOrNull { it.id == s.substring(4) }; delay(120); if (x != null) Nav.open(Page.Entry(x)) else Nav.openDay(sn.a.t) }
            s == "ledger" -> Nav.openMonth(Nav.ledger.month)
            s == "lending" -> { Nav.stack.clear(); if (Nav.tab != Tab.Lending) Nav.go(Tab.Lending) }
            else -> { delay(120); Nav.open(Page.Entry(null, s == "income", lend = s == "lend")) }
        }
        Hub.pendingShortcut = null // last: clearing it restarts this effect
    }
    LaunchedEffect(Unit) { if (Hub.snap?.cloud == true) Trip.readCode(Hub.recall("join", ""))?.let { delay(600); Nav.open(Page.Join(it)) } } // an invitation that had to wait for signing in
    CompositionLocalProvider(LocalReveals provides reveals) {
        Box(Modifier.fillMaxSize().drawBehind { drawRect(p.bg) }) {
            val covered = Nav.stack.any { !it.leaving } // screen readers stay on the sheet that is open
            Box(Modifier.fillMaxSize().then(if (covered) Modifier.clearAndSetSemantics {} else Modifier).graphicsLayer {
                val o = Nav.stack.firstOrNull(); val k = o?.p?.value?.coerceIn(0f, 1f) ?: 0f
                val s = 1f - .035f * k; scaleX = s; scaleY = s
                if (o != null && o.full && k == 1f) alpha = 0f // fully covered: don't draw it
            }) {
                Tab.entries.forEachIndexed { i, tab -> key(tab) { TabHost(tab, i < warm) } }
                TopBar()
                TabBar(Modifier.align(Alignment.BottomCenter))
            }
            FanHost()
            Nav.stack.forEachIndexed { i, o -> key(o) { OverlayHost(o, i == Nav.stack.lastIndex) { OverlayBody(o.page) } } }
            ToastHost()
            PartyHost()
        }
    }
}

@Composable
private fun OverlayBody(page: Page) = when (page) {
    is Page.Entry -> EntrySheet(page)
    is Page.Limit -> LimitSheet(page)
    is Page.Owe -> OweSheet(page)
    is Page.Who -> WhoPage(page.id)
    is Page.EditWho -> EditWhoSheet(page.id)
    is Page.Due -> DueSheet(page.id)
    Page.Split -> SplitSheet()
    is Page.TripView -> TripPage(page.id)
    is Page.Spend -> SpendSheet(page)
    is Page.Settle -> SettleSheet(page)
    is Page.EditTrip -> EditTripSheet(page)
    is Page.Invite -> InviteSheet(page.id)
    is Page.Join -> JoinSheet(page)
    is Page.Member -> MemberSheet(page)
    is Page.Log -> LogPage(page.id)
    Page.AutoPay -> AutoPayPage()
    Page.PastPays -> PastPaysSheet()
    is Page.Recap -> RecapPage(page)
    Page.Balance -> BalancePage()
    Page.Goal -> GoalSheet()
    Page.Search -> SearchSheet()
    Page.Settings -> SettingsPage()
    Page.Currency -> CurrencySheet()
    Page.CatFilter -> CatFilterSheet()
    Page.Accent -> AccentSheet()
}

/** Tabs stay alive once opened, so switching is instant. Off-screen ones are not placed, drawn or updated. */
@Composable
private fun TabHost(tab: Tab, warm: Boolean) {
    val active = Nav.tab == tab
    val shown = remember { booleanArrayOf(false) }
    if (!active && !warm && !shown[0]) return
    shown[0] = true
    val x = remember { Animatable(if (active) 0f else 1f) }
    val was = remember { booleanArrayOf(active) }
    LaunchedEffect(Nav.tab) {
        val to = (tab.ordinal - Nav.tab.ordinal).sign.toFloat()
        val had = was[0]; was[0] = to == 0f
        if (to == 0f) { x.snapTo((tab.ordinal - Nav.prev.ordinal).sign.toFloat()); x.animateTo(0f, spring(.84f, 340f)) }
        else if (had) x.animateTo(to, tween(190)) else x.snapTo(to)
    }
    val visible by remember { derivedStateOf { abs(x.value) < .995f } }
    CompositionLocalProvider(LocalActive provides rememberUpdatedState(active)) {
        Box(Modifier.fillMaxSize().layout { m, c ->
            val pl = m.measure(c)
            layout(pl.width, pl.height) {
                if (visible) pl.placeWithLayer(0, 0) {
                    val v = x.value
                    translationX = v * 64.dp.toPx()
                    val z = 1f - .045f * abs(v).coerceAtMost(1f); scaleX = z; scaleY = z
                    alpha = (1f - abs(v) * (if (active) 1.1f else 2f)).coerceIn(0f, 1f)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            }
        }) {
            when (tab) { Tab.Home -> HomeTab(); Tab.Ledger -> LedgerTab(); Tab.Lending -> LendingTab(); Tab.Insights -> InsightsTab() }
        }
    }
}

// ── page scaffold ─────────────────────────────────────────────
@Composable fun topInset(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TopH
@Composable fun bottomInset(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + BarH + 36.dp

/** A scrolling column of cards. Cards are added one per frame when first built, so opening a page never drops frames. */
@Composable
fun TabPage(tab: Tab, title: String, top: Any = Unit, content: @Composable ColumnScope.() -> Unit) {
    val s = rememberScrollState()
    LaunchedEffect(s) { Nav.scroll[tab] = { s.value } }
    SideEffect { if (Nav.titles[tab] != title) Nav.titles[tab] = title }
    val n = Nav.again[tab] ?: 0
    val first = remember { n }
    LaunchedEffect(n) { if (n != first) s.animateScrollTo(0, spring(1f, 300f)) }
    LaunchedEffect(top) { if (s.value > 0) s.scrollTo(0) }
    Box(Modifier.fillMaxSize().verticalScroll(s).padding(top = topInset(), bottom = bottomInset()).padding(horizontal = 12.dp), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = MaxW).fillMaxWidth(), Arrangement.spacedBy(dims.gap), content = content)
    }
}

/** Counts up one per frame to [of]. */
@Composable
fun rememberStage(of: Int): Int {
    var n by remember { mutableIntStateOf(2) }
    LaunchedEffect(Unit) { while (n < of) { withFrameNanos { }; n++ } }
    return n
}

// ── top bar ───────────────────────────────────────────────────
@Composable
private fun TopBar() {
    val p = pal
    val sn = rememberSnap()
    val search = rememberAnchor(); val me = rememberAnchor()
    val away = { (Nav.scroll[Nav.tab]?.invoke() ?: 0).toFloat() }
    val px = LocalDensity.current.density
    Box(Modifier.fillMaxWidth().drawBehind {
        val solid = size.height - 14.dp.toPx()
        val a = (away() / 24.dp.toPx()).coerceIn(0f, 1f)
        drawRect(p.bg, size = Size(size.width, solid), alpha = if (a > 0f) 1f else 0f)
        if (a > 0f) drawRect(Brush.verticalGradient(listOf(p.bg, p.bg.copy(alpha = 0f)), solid, size.height), Offset(0f, solid), Size(size.width, 14.dp.toPx()), a)
    }.statusBarsPadding(), Alignment.TopCenter) {
        Row(Modifier.widthIn(max = MaxW).fillMaxWidth().height(TopH).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Mark(34.dp)
            Box(Modifier.weight(1f).padding(horizontal = 12.dp), Alignment.CenterStart) {
                val k = { ((away() / px - 30f) / 22f).coerceIn(0f, 1f) }
                Box(Modifier.graphicsLayer { alpha = 1f - k(); translationY = -k() * 10.dp.toPx() }) { SyncPill(sn) }
                Tx(Nav.titles[Nav.tab] ?: "", Ty.h3, modifier = Modifier.graphicsLayer { alpha = k(); translationY = (1f - k()) * 12.dp.toPx() }, maxLines = 1)
            }
            IconBtn("search", t("app.search"), Modifier.anchor(search), tint = p.text) { Nav.open(Page.Search, search.rect, 12.dp) }
            Spacer(Modifier.width(6.dp))
            Box(Modifier.anchor(me).semantics { contentDescription = t("who.aria") }.tap(deep = true) { Nav.open(Page.Settings, me.rect, 18.dp, p.card3) }) { Avatar(sn, 36.dp) }
        }
    }
}

/** Only speaks up when there is something to say: uploading, offline, or a sync problem. */
@Composable
private fun SyncPill(sn: Snap) {
    val p = pal
    val on = sn.cloud && sn.status != "synced"
    val a = remember { Animatable(0f) }
    LaunchedEffect(on) { if (on) delay(700); a.animateTo(if (on) 1f else 0f, tween(220)) } // quick uploads never flash it
    val c = when (sn.status) { "error" -> p.danger; "offline" -> p.warnF; else -> p.ok }
    Row(Modifier.graphicsLayer { alpha = a.value }.bg(p.card, 99.dp).padding(start = 10.dp, end = 12.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(7.dp).drawBehind { drawCircle(c) }); Spacer(Modifier.width(7.dp))
        Tx(if (sn.cloud) t("sync.${sn.status}") else "", Ty.xs, p.muted, maxLines = 1)
    }
}

// ── account picture, loaded without an image library ──────────
@Composable
fun rememberPhoto(url: String?): ImageBitmap? = produceState<ImageBitmap?>(null, url) {
    if (url == null) { value = null; return@produceState }
    value = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(Hub.ctx.cacheDir, "me-" + url.hashCode())
            if (!f.exists()) {
                val c = URL(url).openConnection().apply { connectTimeout = 8000; readTimeout = 8000 }
                val bytes = c.getInputStream().use { it.readBytes() }
                f.writeBytes(bytes)
            }
            BitmapFactory.decodeFile(f.path)?.asImageBitmap()
        }.getOrNull()
    }
}.value

@Composable
fun Avatar(sn: Snap, size: Dp) {
    val p = pal
    val img = rememberPhoto(sn.user?.photo)
    val letter = (sn.user?.name ?: sn.user?.email ?: t("who.guest")).take(1).uppercase()
    val clip = remember { Path() }
    Box(Modifier.size(size).drawBehind {
        drawCircle(p.card3)
        if (img != null) {
            clip.rewind(); clip.addOval(Rect(Offset.Zero, this.size))
            clipPath(clip) { drawImage(img, dstOffset = IntOffset.Zero, dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt())) }
        }
    }, Alignment.Center) { if (img == null) Tx(letter, if (size > 44.dp) Ty.h3 else Ty.smM) }
}

// ── tab bar ───────────────────────────────────────────────────
@Composable
private fun TabBar(modifier: Modifier) {
    val p = pal
    val buzz = rememberBuzz()
    // the marker's leading edge runs ahead of its trailing edge, so it stretches towards the new tab
    fun slot(tab: Tab) = if (tab.ordinal < 2) tab.ordinal else tab.ordinal + 1
    val at = slot(Nav.tab).toFloat()
    val l = remember { Animatable(at) }; val r = remember { Animatable(at) }
    LaunchedEffect(at) {
        val right = at > l.value
        launch { l.animateTo(at, spring(.8f, if (right) 260f else 620f)) }
        launch { r.animateTo(at, spring(.8f, if (right) 620f else 260f)) }
    }
    Box(modifier.fillMaxWidth().drawBehind { drawRect(Brush.verticalGradient(listOf(p.bg.copy(alpha = 0f), p.bg.copy(alpha = .92f)))) }
        .navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 22.dp, bottom = 10.dp), Alignment.TopCenter) {
        Row(Modifier.widthIn(max = 480.dp).fillMaxWidth().height(BarH).drawBehind {
            cardFace(p, 22.dp.toPx())
            val w = size.width / 5; val pw = 52.dp.toPx(); val ph = 31.dp.toPx()
            val x0 = l.value * w + (w - pw) / 2; val x1 = r.value * w + (w + pw) / 2
            rr(p.card3, ph / 2, Offset(x0, 7.dp.toPx()), Size(x1 - x0, ph))
        }) {
            for (tab in Tab.entries) {
                if (tab == Tab.Lending) AddButton(Modifier.weight(1f))
                val on = Nav.tab == tab
                val a by animateFloatAsState(if (on) 1f else 0f, spring(.55f, 500f), label = "tab")
                val pen = remember { Animatable(1f) }; val was = remember { booleanArrayOf(on) }
                LaunchedEffect(on) { if (on && !was[0]) { pen.snapTo(0f); pen.animateTo(1f, tween(520, easing = EaseOut)) }; was[0] = on }
                Column(Modifier.weight(1f).semantics { selected = on }.tap(deep = true, role = Role.Tab) { buzz.tick(); Nav.go(tab) }.height(BarH), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.padding(top = 12.dp).size(21.dp).drawBehind {
                        val c = lerp(p.dim, p.text, a.coerceIn(0f, 1f)); val s = 1f + .07f * a
                        val px = size.width * s
                        val o = Offset((size.width - px) / 2, (size.height - px) / 2); val q = pen.value
                        if (q < 1f) icon(tab.icon, p.dim, px, o, 1.7f, .45f)
                        iconDrawn(tab.icon, c, px, o, 1.7f + .3f * a, q)
                    })
                    Spacer(Modifier.height(7.dp))
                    BasicText(tab.label, style = Ty.tab, maxLines = 1, color = { lerp(p.dim, p.text, a.coerceIn(0f, 1f)) })
                }
            }
        }
    }
}

/** Opens the entry sheet, which grows out of it; after a save it answers with a tick. */
@Composable
private fun AddButton(modifier: Modifier) {
    val p = pal
    val buzz = rememberBuzz()
    val a = rememberAnchor()
    val tick = remember { Animatable(0f) }
    val pop = remember { Animatable(0f) }
    val pulse = Hub.savedPulse
    val first = remember { pulse }
    LaunchedEffect(pulse) {
        if (pulse == first) return@LaunchedEffect
        tick.snapTo(1f); while (Nav.stack.isNotEmpty()) delay(16)
        launch { pop.snapTo(1f); pop.animateTo(0f, tween(620, easing = EaseOut)) }
        delay(900); tick.animateTo(0f, spring(.7f, 300f))
    }
    val add by rememberUpdatedState { buzz.key(); Nav.open(Page.Entry(null, lend = Nav.tab == Tab.Lending), a.rect, 17.dp, p.accent, "plus") }
    val sink = remember { Animatable(0f) }; val scope = rememberCoroutineScope()
    Box(modifier.height(BarH).semantics { contentDescription = t("app.add_entry"); role = Role.Button; onClick { add(); true }; onLongClick { Fan.show(a.rect); true } }.pointerInput(Unit) {
        // a tap adds an entry; holding fans out the four kinds, and you can slide straight onto one
        awaitEachGesture {
            val d = awaitFirstDown(); d.consume()
            scope.launch { sink.animateTo(1f, spring(.9f, 1500f)) }
            var slipped = false
            val up = withTimeoutOrNull(260) { waitForUpOrCancellation().also { if (it == null) slipped = true } }
            if (slipped) Unit else if (up == null) {
                buzz.armed(); Fan.show(a.rect)
                val origin = a.rect?.center ?: Offset.Zero; val here = Offset(size.width / 2f, size.height / 2f)
                while (true) {
                    val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == d.id } ?: break
                    val s = Fan.near(origin + (c.position - here), density)
                    if (s != Fan.sel) { Fan.sel = s; if (s >= 0) buzz.tick() }
                    c.consume()
                    if (!c.pressed) { if (Fan.sel >= 0) { buzz.confirm(); Fan.pick(Fan.sel, density) }; break }
                }
            } else add()
            scope.launch { sink.animateTo(0f, spring(.48f, 520f)) }
        }
    }.graphicsLayer { val s = 1f - .1f * sink.value; scaleX = s; scaleY = s }, Alignment.Center) {
        Spacer(Modifier.size(50.dp).anchor(a).drawBehind {
            if (Nav.stack.any { it.icon == "plus" }) return@drawBehind // it has become the sheet
            val k = pop.value
            if (k > 0f) { val g = (1f - k) * 16.dp.toPx(); rr(p.accent, 17.dp.toPx() + g, Offset(-g, -g), Size(size.width + 2 * g, size.height + 2 * g), k * .4f) }
            rr(p.accent, 17.dp.toPx())
            val px = 24.dp.toPx(); val o = Offset((size.width - px) / 2, (size.height - px) / 2); val v = tick.value
            if (v < 1f) rotate(-90f * v + 135f * Fan.a.value) { icon("plus", p.accentInk, px, o, 2.2f, 1f - v) }
            if (v > 0f) rotate(60f * (1f - v)) { icon("check", p.accentInk, px, o, 2.4f, v) }
        })
    }
}

/** The four kinds of entry, fanned out around the add button while it is held. */
object Fan {
    var open by mutableStateOf(false); private set
    var sel by mutableIntStateOf(-1)
    val a = Animatable(0f)
    var at = Offset.Zero; private set
    class Kind(val label: String, val icon: String, val angle: Double, val page: () -> Page)
    val kinds = listOf(Kind("tx.expense", "up", 207.0) { Page.Entry(null) }, Kind("tx.income", "down", 249.0) { Page.Entry(null, true) },
        Kind("nav.lending", "lend", 291.0) { Page.Entry(null, lend = true) }, Kind("ln.split_s", "split", 333.0) { Page.Split })

    fun show(r: Rect?) { at = r?.center ?: return; sel = -1; open = true }
    fun hide() { open = false }
    fun spot(i: Int, density: Float, q: Float = 1f): Offset { val g = Math.toRadians(kinds[i].angle); val d = 130 * density * q; return Offset(at.x + (cos(g) * d).toFloat(), at.y + (sin(g) * d).toFloat()) }
    fun near(o: Offset, density: Float): Int {
        if ((o - at).getDistance() < 52 * density) return -1
        return kinds.indices.minBy { (o - spot(it, density)).getDistance() }.takeIf { (o - spot(it, density)).getDistance() < 74 * density } ?: -1
    }
    fun pick(i: Int, density: Float) { hide(); val c = spot(i, density); val r = 28 * density; Nav.open(kinds[i].page(), Rect(c, r), 28.dp) }
}

@Composable
private fun FanHost() {
    val p = pal; val d = LocalDensity.current.density; val buzz = rememberBuzz()
    LaunchedEffect(Fan.open) { if (Fan.open) Fan.a.animateTo(1f, spring(.62f, 330f)) else { Fan.a.animateTo(0f, tween(150)); Fan.sel = -1 } }
    val show by remember { derivedStateOf { Fan.open || Fan.a.value > .01f } }
    if (!show) return
    BackHandler(Fan.open) { Fan.hide() }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(p.bg, alpha = .93f * Fan.a.value.coerceIn(0f, 1f)) }.pointerInput(Unit) { detectTapGestures { Fan.hide() } }) {
        // the button itself stays lit, turned into a cross
        Spacer(Modifier.size(50.dp).graphicsLayer { translationX = Fan.at.x - 25.dp.toPx(); translationY = Fan.at.y - 25.dp.toPx(); alpha = Fan.a.value.coerceIn(0f, 1f) }.drawBehind {
            drawRoundRect(p.accent, cornerRadius = androidx.compose.ui.geometry.CornerRadius(17.dp.toPx()))
            val z = 22.dp.toPx(); rotate(135f * Fan.a.value) { icon("plus", p.accentInk, z, Offset((size.width - z) / 2, (size.height - z) / 2), 2.2f) }
        })
        Fan.kinds.forEachIndexed { i, k ->
            val on by animateFloatAsState(if (Fan.sel == i) 1f else 0f, spring(.55f, 600f), label = "fan")
            val r = 28.dp
            Column(Modifier.width(96.dp).graphicsLayer {
                val q = Fan.a.value; val c = Fan.spot(i, d, q.coerceAtLeast(0f))
                translationX = c.x - 48.dp.toPx(); translationY = c.y - r.toPx()
                val s = (.4f + .6f * q).coerceAtLeast(0f); scaleX = s; scaleY = s; alpha = (q * 1.6f - .2f).coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(.5f, .3f)
            }.semantics { role = Role.Button }.pointerInput(Unit) { detectTapGestures { buzz.confirm(); Fan.pick(i, d) } }, horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.size(r * 2).drawBehind {
                    val rr = size.width / 2 * (1f + .16f * on)
                    drawCircle(p.line2, rr); drawCircle(lerp(p.card2, p.accent, on.coerceIn(0f, 1f)), rr - 1.dp.toPx())
                    val z = 22.dp.toPx(); icon(k.icon, lerp(p.text, p.accentInk, on.coerceIn(0f, 1f)), z, Offset((size.width - z) / 2, (size.height - z) / 2), 2f)
                })
                Tx(t(k.label), Ty.smM, modifier = Modifier.padding(top = 7.dp), maxLines = 1)
            }
        }
    }
}

// ── toast ─────────────────────────────────────────────────────
@Composable
fun BoxScope.ToastHost(above: Dp = BarH + 8.dp) {
    val p = pal
    val msg = Hub.toast
    var shown by remember { mutableStateOf(msg) }
    val a = remember { Animatable(0f) }
    var dx by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val far = with(LocalDensity.current) { 70.dp.toPx() }
    LaunchedEffect(msg) {
        if (msg == null) { a.animateTo(0f, tween(170)); shown = null; return@LaunchedEffect }
        if (shown != null && shown !== msg) a.animateTo(0f, tween(90))
        shown = msg; dx = 0f
        a.animateTo(1f, spring(.72f, 420f))
        delay(msg.ms.toLong())
        if (Hub.toast === msg) Hub.toast = null
    }
    val m = shown ?: return
    // clear of the tab bar, and of the buttons at the foot of a person's page
    val lifted = Nav.stack.lastOrNull { !it.leaving }.let { it == null || it.page is Page.Who || it.page is Page.TripView }
    val lift by animateFloatAsState(if (lifted) 1f else 0f, snappy(), label = "lift")
    Row(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 14.dp)
        .graphicsLayer {
            translationY = (1f - a.value) * 70.dp.toPx() - lift * above.toPx()
            translationX = dx
            alpha = (a.value * (1f - abs(dx) / size.width)).coerceIn(0f, 1f)
            val s = .92f + .08f * a.value; scaleX = s; scaleY = s
        }
        .draggable(rememberDraggableState { dx += it }, Orientation.Horizontal, onDragStopped = { v ->
            if (abs(dx) > far || abs(v) > 1400f) { scope.launch { animate(dx, sign(if (dx == 0f) v else dx) * 1400f, animationSpec = tween(180)) { x, _ -> dx = x }; Hub.toast = null } }
            else scope.launch { animate(dx, 0f, animationSpec = snappy()) { x, _ -> dx = x } }
        })
        .semantics { liveRegion = LiveRegionMode.Polite }
        .widthIn(max = 480.dp).bg(p.text, 16.dp).padding(start = 16.dp, end = if (m.action != null) 6.dp else 16.dp).padding(vertical = 5.dp).heightAtLeast(40.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (m.error) { Spacer(Modifier.size(8.dp).drawBehind { drawCircle(p.danger) }); Spacer(Modifier.width(10.dp)) }
        Tx(m.text, Ty.smM, p.bg, Modifier.weight(1f, fill = false).padding(vertical = 5.dp), maxLines = 4)
        if (m.action != null) {
            Spacer(Modifier.width(10.dp))
            Box(Modifier.tap { Hub.toast = null; m.onAction() }.bg(p.bg.copy(alpha = .12f), 11.dp).padding(horizontal = 14.dp, vertical = 8.dp)) { Tx(m.action, Ty.smM, p.bg, maxLines = 1) }
        }
    }
}

fun Modifier.heightAtLeast(h: Dp) = layout { m, c ->
    val pl = m.measure(c); val hh = maxOf(pl.height, h.roundToPx())
    layout(pl.width, hh) { pl.place(0, (hh - pl.height) / 2) }
}
