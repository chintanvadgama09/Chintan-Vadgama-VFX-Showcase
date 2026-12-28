package cvapps.startrack.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import cvapps.startrack.Remind
import cvapps.startrack.cycle.Her
import cvapps.startrack.cycle.HerSync
import cvapps.startrack.data.Ask
import cvapps.startrack.data.Cloud
import cvapps.startrack.data.Comps
import cvapps.startrack.data.Friends
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Mate
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Qr
import cvapps.startrack.data.Rank
import cvapps.startrack.data.Sync
import cvapps.startrack.data.Tint
import cvapps.startrack.data.User
import cvapps.startrack.data.Wire
import cvapps.startrack.data.date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Work that has to finish even if the screen that started it closes. */
val AppScope = MainScope()
fun copy(ctx: Context, what: String, text: String) { ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(what, text)); if (Build.VERSION.SDK_INT < 33) Say.it("$what copied") } // newer phones say so themselves
private fun sorry(e: Throwable) = Say.it(Cloud.trouble(e).text.ifEmpty { "That did not work. Try again." })
private fun Int.dow() = date().dayOfWeek.value - 1

// ── Google ────────────────────────────────────────────────────────────────────────────────────────────
class GoogleIn(val busy: Boolean, val go: () -> Unit)
@Composable
fun rememberGoogle(): GoogleIn { val ctx = LocalContext.current; var busy by remember { mutableStateOf(false) }
    return GoogleIn(busy) { val a = ctx.activity(); if (!busy && a != null) { busy = true; AppScope.launch {
        try { val u = Sync.signIn(a); if (Sync.mixed(u)) Nav.open(Page.Mixed(u)) else { Sync.link(u); Say.it("Signed in. Your diary is in sync.") } }
        catch (e: CancellationException) { throw e }
        catch (e: Throwable) { runCatching { Cloud.signOut(ctx) }; val t = Cloud.trouble(e, "Sign-in"); if (t.text.isNotEmpty()) Say.it(t.text, if (t.setup) "Copy SHA-1" else null) { Cloud.fingerprint(ctx)?.let { copy(ctx, "SHA-1", it) } } }
        finally { busy = false } } } } }

private val G by lazy { listOf(0xFF4285F4 to "M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z", 0xFF34A853 to "M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z",
    0xFFFBBC05 to "M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.07H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.93l2.85-2.22.81-.62z", 0xFFEA4335 to "M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.07l3.66 2.84c.87-2.6 3.3-4.53 6.16-4.53z").map { (c, d) -> Color(c) to PathParser().parsePathString(d).toPath() } }
@Composable
fun GoogleBtn(g: GoogleIn, m: Modifier = Modifier, fill: Color = pal.sunk) { val p = pal
    Row(m.tap("Continue with Google", enabled = !g.busy, onClick = g.go).graphicsLayer { alpha = if (g.busy) .6f else 1f }.clip(CircleShape).background(fill).defaultMinSize(minHeight = 54.dp).padding(horizontal = 22.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Spacer(Modifier.size(20.dp).drawBehind { scale(size.width / 24f, Offset.Zero) { G.forEach { (c, d) -> drawPath(d, c) } } }); T(if (g.busy) "Signing in" else "Continue with Google", 16, 600, p.ink, lines = 1) } }

/** One line on how the sync is doing. */
fun syncLine(): String = when { Sync.state == Sync.State.Lapsed -> "Google signed you out. Sign in again to carry on syncing."; Sync.state == Sync.State.Refused -> "Firebase refused the last sync. Check the rules in SETUP.md."; Sync.state == Sync.State.Linking -> "Bringing your diary together"
    !Sync.online -> if (Sync.waiting > 0) "Offline. ${Sync.waiting} ${if (Sync.waiting == 1) "change goes" else "changes go"} up when you are back." else "Offline. Everything is saved."; Sync.waiting > 0 -> "Syncing ${Sync.waiting} ${if (Sync.waiting == 1) "change" else "changes"}"; else -> "In sync on all your phones" }

@Composable
fun AccountCard(m: Modifier) { val p = pal; val g = rememberGoogle(); val u = Sync.user
    Card(m.fillMaxWidth()) { if (u == null) { Title("Your account"); T(if (Sync.state == Sync.State.Lapsed) syncLine() else "Sign in and your diary, foods, weight and settings follow you to every phone, live. Without it, everything stays on this one.", 14, 400, p.ink2, Modifier.padding(top = 4.dp, bottom = 14.dp)); GoogleBtn(g, Modifier.fillMaxWidth()) }
        else { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Avatar(Hub.profile.name.ifBlank { u.name ?: "" }, Hub.hue, 48.dp); Column(Modifier.weight(1f)) { T(u.name ?: Hub.profile.name, 17, 650, lines = 1); T(u.email ?: "", 13, 400, p.ink2, lines = 1) } }
            Row(Modifier.padding(top = 14.dp).fillMaxWidth().clip(R16).background(p.sunk).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { val bad = Sync.state == Sync.State.Refused; Ico(if (bad) "warn" else if (Sync.online && Sync.waiting == 0) "check" else "cloud", 18.dp, if (bad) p.warnText else p.goodText, w = 2.2f); T(syncLine(), 13, 550, m = Modifier.weight(1f)) }
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("Friends", Modifier.weight(1f), "people") { Nav.open(Page.Friends) }; SoftBtn("Sign out", Modifier.weight(1f)) { Nav.open(Page.SignOut) } } } } }

/** The phone holds one person's diary and somebody else signs in. Never mixed without asking. */
@Composable
fun MixedSheet(u: User) { val p = pal; val close = LocalClose.current; var busy by remember { mutableStateOf(false) }; val who = u.email ?: "this account"
    fun go(fresh: Boolean) { if (busy) return; busy = true; AppScope.launch { try { Sync.link(u, fresh); Say.it("Signed in. Your diary is in sync."); close() } catch (e: Throwable) { sorry(e); busy = false } } }
    Sheet("Whose diary is this?", "The diary on this phone was last kept by another Google account.") { Btn("Start with $who", Modifier.fillMaxWidth(), enabled = !busy) { go(true) }; T("The diary now on this phone is removed from it. The other account keeps its copy." + if (Her.used) (if (HerSync.on) " Your cycle data goes from this phone too, and its locked copy stays there." else " Your cycle data goes too, and it is nowhere else. Save a backup file first if you want to keep it.") else "", 13, 400, p.ink2, Modifier.padding(top = 8.dp, bottom = 18.dp)); SoftBtn("Put both together", Modifier.fillMaxWidth(), tall = true) { go(false) }; T("Everything on this phone is added to $who.", 13, 400, p.ink2, Modifier.padding(top = 8.dp)) } }

@Composable
fun SignOutSheet() { val p = pal; val close = LocalClose.current; var busy by remember { mutableStateOf(false) }; var sure by remember { mutableStateOf(false) }
    fun go(f: suspend () -> String?) { if (busy) return; busy = true; AppScope.launch { try { val r = f(); if (r != null) { Say.it(r); close() } else busy = false } catch (e: Throwable) { sorry(e); busy = false } } }
    Sheet("Sign out", Sync.user?.email) { Btn("Keep the diary on this phone", Modifier.fillMaxWidth(), enabled = !busy) { go { Sync.flush(); Sync.signOut(true); "Signed out" } }; Spacer(Modifier.height(10.dp))
        SoftBtn("Remove it from this phone", Modifier.fillMaxWidth(), tall = true) { go { if (Sync.flush()) { Sync.signOut(false); "Signed out. Your account keeps the diary." } else { Say.it("Some changes are not uploaded yet. Go online first."); null } } }
        if (Her.used) T(if (HerSync.on) "Your cycle data goes from this phone too. Its locked copy stays in your account." else "Your cycle data goes too, and it is only on this phone. Save a backup file first if you want to keep it: Profile, Your data.", 13, 500, if (HerSync.on) p.ink2 else p.warnText, Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp))
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).tap { if (sure) go { Sync.deleteCloud(); "Deleted from the cloud. This phone keeps its copy." } else sure = true }.padding(vertical = 10.dp), Arrangement.Center) { T(if (sure) "Tap again to delete the cloud copy for good" else "Delete my data from the cloud", 14, 600, p.warnText) } } }

// ── faces and stars ───────────────────────────────────────────────────────────────────────────────────
@Composable
fun Avatar(name: String, hue: Int, size: Dp, m: Modifier = Modifier) { val p = pal; val l = remember(hue, p.dark) { Tint.look(hue, p.dark) }
    Box(m.size(size).clip(CircleShape).background(Color(l.fill)), Alignment.Center) { val c = name.trim().take(1).uppercase(); if (c.isEmpty()) Ico("user", size * .5f, Color(l.ink)) else T(c, (size.value * .42f).toInt(), 750, Color(l.ink), lines = 1) } }

/** Seven days, up to three stars stacked in each. */
@Composable
fun WeekStars(week: List<Int>, c: Color, m: Modifier = Modifier, dot: Dp = 6.dp) { val p = pal
    Spacer(m.size(dot * 11.9f, dot * 4.5f).semantics { contentDescription = "${week.sum()} stars this week" }.drawBehind { val w = size.width / 7; val h = size.height / 3; for (i in 0..6) for (k in 0..2) drawCircle(if (week[i] > k) c else p.ink.copy(alpha = .16f), dot.toPx() / 2, Offset(w * (i + .5f), size.height - h * (k + .5f))) }) }

/** One of the day's three stars. It pops, throws a few sparks and buzzes at the moment it is earned. */
@Composable
private fun Star(on: Boolean, day: Int, size: Dp) { val p = pal; val a = remember(day) { Animatable(if (on) 1f else 0f) }; val burst = remember { Animatable(1f) }; val was = remember(day) { booleanArrayOf(on) }; val buzz = rememberBuzz(); val active = LocalActive.current.value
    LaunchedEffect(on, day, active) { if (!active) return@LaunchedEffect; if (on && !was[0]) { buzz.confirm(); launch { burst.snapTo(0f); burst.animateTo(1f, tween(700, easing = EaseOut)) } }; was[0] = on; a.animateTo(if (on) 1f else 0f, bouncy()) }
    Spacer(Modifier.size(size).drawBehind { val s = this.size.minDimension; starShape(p.sunk, center, s * 1.32f); if (a.value > .01f) starShape(p.accent, center, s * 1.32f * a.value)
        val b = burst.value; if (b < 1f) for (i in 0..7) { val g = i * PI.toFloat() / 4 + .3f; val r = s * (.45f + .4f * b); drawCircle(p.accent, 3.dp.toPx() * (1 - b), Offset(center.x + r * cos(g), center.y + r * sin(g))) } }) }

@Composable
fun StarsCard(m: Modifier) { val p = pal; val d = Hub.day; val log = Hub.log; val water = Hub.water; val plan = Hub.plan; val e = remember(log, water, plan, d) { Hub.earned(d) }; val week = remember(log, water, plan, d) { Hub.week(d).sum() }; val n = Hub.entries(d).size; val t = remember(log, d) { Hub.total(d) }
    val over = listOf(Nu.SODIUM to "Sodium", Nu.ADDED to "Sugar", Nu.SAT to "Sat fat").firstOrNull { t[it.first] > it.first.day }?.second
    Card(m) { Title("Daily stars") { T("$week of 21 this week", 13, 600, p.ink2) }; Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { @Composable fun goal(on: Boolean, l: String, s: String) = Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Star(on, d, 56.dp); T(l, 14, 600, m = Modifier.padding(top = 8.dp), align = TextAlign.Center, lines = 1); T(s, 12, 450, p.ink2, align = TextAlign.Center, lines = 1) }
            goal(e.log, "Log", if (n >= 3) "$n things" else "$n of 3 things"); goal(e.water, "Water", if (e.water) "Goal met" else "${f1((water[d] ?: 0) / 1000f)} of ${f1(plan.water / 1000f)} L"); goal(e.limits, "Limits", if (over != null) "$over is over" else if (n < 3) "After 3 things" else "All under") } } }

/** The home screen's way in: who leads this week, or an invitation. */
@Composable
fun FriendsCard(m: Modifier) { val p = pal; val a = rememberAnchor(); val all = Friends.mates; val now = Hub.now; val monday = now - now.dow(); val mine = remember(Hub.log, Hub.water, Hub.plan, now) { Hub.week(now).sum() }; val news = Friends.asks.size + Friends.unread
    Card(m.anchor(a), PaddingValues(16.dp), onClick = { Nav.open(Page.Friends, a.rect) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!Friends.on || all.isEmpty()) Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico("people", 22.dp, p.ink2) }
        else Box(Modifier.width((42 + 26 * (minOf(all.size, 3) - 1)).dp)) { all.sortedByDescending { it.week(monday).sum() }.take(3).forEachIndexed { i, f -> Box(Modifier.offset(x = (26 * i).dp).size(42.dp).background(p.card, CircleShape), Alignment.Center) { Avatar(f.name, f.hue, 37.dp) } } }
        Column(Modifier.weight(1f)) { T("Friends", 16, 600); val top = all.maxByOrNull { it.week(monday).sum() }; val best = top?.week(monday)?.sum() ?: 0
            T(when { !Friends.on -> "Collect daily stars together"; Friends.asks.isNotEmpty() -> "${Friends.asks[0].name} wants to be friends"; Friends.unread > 0 && Friends.cheers.isNotEmpty() -> "${Friends.cheers[0].name}: ${Friends.CHEERS[Friends.cheers[0].kind]}"; top == null -> "Share your code to add someone"; mine > best -> "You lead this week with $mine"; mine == best -> "You and ${top.name} are level on $mine"; else -> "${top.name} leads with $best, you have $mine" }, 13, 400, p.ink2, lines = 1) }
        if (news > 0) Box(Modifier.size(22.dp).background(p.accent, CircleShape), Alignment.Center) { T("$news", 12, 750, p.accentInk, lines = 1) } else Ico("next", 18.dp, p.ink3) } } }

// ── the page ──────────────────────────────────────────────────────────────────────────────────────────
@Composable
fun FriendsPage() { val p = pal; val close = LocalClose.current; val ctx = LocalContext.current; val notify = rememberNotify()
    // Whatever the notifications said is on screen here.
    LaunchedEffect(Friends.asks, Friends.cheers) { Remind.read(ctx); delay(900); Friends.read() }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); T("Friends", 20, 700) }
        if (Friends.on && Sync.user != null) Crowd(notify) else Invite(notify) } }

@Composable
private fun ColumnScope.Invite(notify: (() -> Unit) -> Unit) { val p = pal; val g = rememberGoogle(); val u = Sync.user; var busy by remember { mutableStateOf(false) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Row(Modifier.padding(top = 28.dp), Arrangement.spacedBy((-14).dp)) { listOf(4, 2, Hub.hue).forEach { h -> val c = Color(Tint.look(h, p.dark).fill); Spacer(Modifier.size(76.dp).drawBehind { starShape(p.bg, center, size.minDimension * 1.5f); starShape(c, center, size.minDimension * 1.3f) }) } }
        T("Eating well is easier with company", 30, 750, m = Modifier.padding(top = 18.dp), lh = 1.15f); T("Everyone can earn three stars a day: for logging, for water, and for staying under the limits. You compare stars, never kilos.", 16, 400, p.ink2, Modifier.padding(top = 10.dp))
        @Composable fun fact(i: String, t: String, s: String) = Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(14.dp)) { Ico(i, 24.dp, p.accentText); Column { T(t, 16, 650); T(s, 14, 400, p.ink2, Modifier.padding(top = 2.dp)) } }
        fact("check", "Friends see", "Your name, level, streak and stars. Today's meals only if you switch that on. In a competition, your totals for what it counts."); fact("shield", "Friends never see", "Your weight, BMI, calorie goal or anything else in your diary."); fact("people", "You choose who", "Both of you have to agree first, and you can remove anyone at any time."); Spacer(Modifier.height(24.dp)) }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) { if (u == null) { T("Friends need a Google account, so your card can reach them.", 13, 400, p.ink2, Modifier.fillMaxWidth().padding(bottom = 10.dp), TextAlign.Center); GoogleBtn(g, Modifier.fillMaxWidth(), p.card) }
        else Btn(if (busy) "Setting up" else "Turn on friends", Modifier.fillMaxWidth(), enabled = !busy) { busy = true; AppScope.launch { try { Friends.join(); notify { } } catch (e: Throwable) { sorry(e) } finally { busy = false } } } } }

private class Line3(val m: Mate?, val name: String, val hue: Int, val week: List<Int>) { val sum = week.sum() }
@Composable
private fun ColumnScope.Crowd(notify: (() -> Unit) -> Unit) { val p = pal; val ctx = LocalContext.current; val now = Hub.now; val monday = now - now.dow(); val mine = remember(Hub.log, Hub.water, Hub.plan, now) { Hub.week(now) }; val buzz = rememberBuzz()
    val rows = remember(Friends.mates, mine, Hub.hue, Hub.profile.name, monday) { (Friends.mates.map { Line3(it, it.name, it.hue, it.week(monday)) } + Line3(null, Hub.profile.name.ifBlank { "You" }, Hub.hue, mine)).sortedWith(compareByDescending<Line3> { it.sum }.thenBy { it.name }) }
    var told by remember { mutableStateOf(true) }; LifecycleResumeEffect(Unit) { told = Remind.allowed(ctx); onPauseOrDispose { } }
    // A code scanned before friends were on.
    LaunchedEffect(Unit) { Friends.later?.let { c -> Friends.later = null; AppScope.launch { Say.it(Friends.add(c)) } } }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Keeps the list at the top when a request or a cheer arrives. Without it, the new card would slide in above the edge of the screen.
        item("top") { Spacer(Modifier.height(1.dp)) }
        if (!told) item("told") { Row(Modifier.animateItem().fillMaxWidth().clip(R24).background(p.card).padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico("bell", 22.dp, p.accentText); Column(Modifier.weight(1f)) { T("Notifications are off", 16, 650, lines = 1); T("Requests and cheers only show in here", 13, 400, p.ink2, lines = 2) }; Btn("Turn on", tall = false) { notify { told = true } } } }
        Friends.asks.forEach { a -> item("a" + a.uid) { AskCard(a, Modifier.animateItem()) } }
        Friends.cheers.forEach { c -> item("c" + c.uid) { Row(Modifier.animateItem().fillMaxWidth().tap("Answer ${c.name}", enabled = Friends.mates.any { it.uid == c.uid }) { Nav.open(Page.Friend(c.uid)) }.clip(R24).background(p.accentSoft).padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico("heart", 22.dp, p.accentText); Column(Modifier.weight(1f)) { T(Friends.CHEERS[c.kind], 16, 650, lines = 1); T("from ${c.name}", 13, 400, p.ink2, lines = 1) }; IcoBtn("x", "Clear", size = 38.dp, fill = Color.Transparent, ink = p.ink2) { Friends.clear(c) } } } }
        item("board") { Card(pad = PaddingValues(vertical = 18.dp)) { val left = 7 - now.dow(); Title("This week", Modifier.padding(horizontal = 18.dp)) { T("$left ${if (left == 1) "day" else "days"} left", 13, 600, p.ink2) }; Spacer(Modifier.height(6.dp))
            rows.forEach { r -> val place = rows.count { it.sum > r.sum } + 1; val look = remember(r.hue, p.dark) { Tint.look(r.hue, p.dark) }
                Row((if (r.m != null) Modifier.tap { Nav.open(Page.Friend(r.m.uid)) } else Modifier).fillMaxWidth().background(if (r.m == null) p.accentSoft else p.card).padding(horizontal = 18.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T("$place", 15, 700, if (place == 1 && r.sum > 0) p.accentText else p.ink3, Modifier.width(18.dp), lines = 1); Avatar(r.name, r.hue, 42.dp)
                    Column(Modifier.weight(1f)) { T(if (r.m == null) "You" else r.name, 16, 650, lines = 1); val s = r.m?.streak(now) ?: Hub.streak(); T(listOfNotNull(r.m?.badge ?: "Level ${Hub.game().level}", if (s > 0) "$s day streak" else null).joinToString(" \u00b7 "), 13, 400, p.ink2, lines = 1) }
                    WeekStars(r.week, Color(if (p.dark) look.fill else look.text)); T("${r.sum}", 20, 750, m = Modifier.width(30.dp), align = TextAlign.End, lines = 1) } }
            if (Friends.mates.isEmpty()) T("Add someone below and you will both show up here.", 14, 400, p.ink2, Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp)) } }
        item("race") { val live = Comps.all.filter { it.id !in Comps.hidden && !it.over(now) }; val a = rememberAnchor()
            Card(Modifier.anchor(a), PaddingValues(start = 18.dp, end = 14.dp, top = 16.dp, bottom = if (live.isEmpty()) 16.dp else 8.dp), onClick = if (live.isEmpty()) ({ Nav.open(Page.NewComp(), a.rect) }) else null) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.accentSoft, CircleShape), Alignment.Center) { Ico("trophy", 22.dp, p.accentText) }
                    Column(Modifier.weight(1f)) { T("Competitions", 16, 600); T(if (live.isEmpty()) "Steps, water or your own goals, for a week or longer" else "${live.size} going on", 13, 400, p.ink2, lines = 1) }
                    if (live.isEmpty()) Ico("next", 18.dp, p.ink3) else Btn("New", icon = "plus", tall = false) { Nav.open(Page.NewComp(), a.rect) } }
                live.forEach { c -> androidx.compose.runtime.key(c.id) { CompRow(c) } } } }
        item("add") { AddFriend() }
        item("code") { MyCode() }
        item("see") { Card { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Column(Modifier.weight(1f)) { T("Show friends today's meals", 16, 600); T("Names and calories, for today only", 13, 400, p.ink2) }; Switch(Friends.showMeals) { Friends.meals(it) } } } }
        item("late") { Row(Modifier.fillMaxWidth().tap { runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) } }.padding(horizontal = 6.dp, vertical = 4.dp), Arrangement.spacedBy(10.dp)) { Ico("info", 18.dp, p.ink3); T("While the app is closed, news takes up to a quarter of an hour. If none ever comes, tap here and let Star Track run in the background: under Battery, or Autostart on some phones.", 13, 400, p.ink2, Modifier.weight(1f)) } }
        item("off") { var sure by remember { mutableStateOf(false) }; Row(Modifier.fillMaxWidth().tap { if (!sure) sure = true else { buzz.reject(); AppScope.launch { try { Friends.leave(); Say.it("Friends are off, and your card is deleted") } catch (e: Throwable) { sorry(e) } } } }.padding(14.dp), Arrangement.Center) { T(if (sure) "Tap again: this removes all friends and your card" else "Turn friends off", 14, 600, if (sure) p.warnText else p.ink2) } }
    } }

@Composable
private fun AskCard(a: Ask, m: Modifier) { val p = pal; val buzz = rememberBuzz(); var busy by remember { mutableStateOf(false) }
    Card(m) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Avatar(a.name, a.hue, 46.dp); Column(Modifier.weight(1f)) { T(a.name, 17, 650, lines = 1); T("Wants to see your stars, and share theirs", 13, 400, p.ink2, lines = 2) } }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("Decline", Modifier.weight(1f)) { if (!busy) { busy = true; AppScope.launch { Friends.decline(a)?.let { Say.it(it) }; busy = false } } }; Btn(if (busy) "One moment" else "Accept", Modifier.weight(1f), tall = false, enabled = !busy) { busy = true; buzz.confirm(); AppScope.launch { Say.it(Friends.accept(a)); busy = false } } } } }

@Composable
private fun AddFriend() { val p = pal; var code by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val close = LocalClose.current
    fun ask() { if (busy || code.isBlank()) return; busy = true; AppScope.launch { val r = Friends.add(code); if (r.startsWith("Asked") || r.startsWith("You ")) code = ""; Say.it(r); busy = false } }
    Card { Title("Add a friend"); Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Field(code, { code = it }, "Their code", Modifier.weight(1f), onDone = { ask() }); Btn("Ask", enabled = !busy && code.isNotBlank()) { ask() } }
        if (Friends.open > 0) T(if (Friends.open == 1) "One person you asked has not answered yet." else "${Friends.open} people you asked have not answered yet.", 13, 400, p.ink2, Modifier.padding(top = 10.dp))
        Row(Modifier.fillMaxWidth().tap { close(); Nav.open(Page.Scan) }.padding(top = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico("scan", 20.dp, p.ink2); T("Or scan the QR code on their phone", 14, 600, m = Modifier.weight(1f)); Ico("next", 16.dp, p.ink3) } } }

@Composable
private fun MyCode() { val p = pal; val ctx = LocalContext.current; val c = Friends.code; var qr by remember { mutableStateOf(false) }; var sure by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().animateContentSize(snappy())) { Title("Your code"); if (c == null) T("Getting your code", 14, 400, p.ink2, Modifier.padding(top = 8.dp)) else {
        T(Wire.pretty(c), 36, 800, m = Modifier.padding(top = 6.dp), track = .02f, lines = 1); T("Give it to people you want to add. You still have to accept them.", 13, 400, p.ink2)
        if (qr) { val m = remember(c) { Qr.make(Wire.QR + c) }; Box(Modifier.padding(top = 14.dp).align(Alignment.CenterHorizontally).clip(R24).background(Color.White).padding(22.dp)) { Spacer(Modifier.size(190.dp).semantics { contentDescription = "Your friend code as a QR code" }.drawBehind { val s = size.width / Qr.SIZE; m.forEachIndexed { r, row -> row.forEachIndexed { k, on -> if (on) drawRect(Color(0xFF11130F), Offset(k * s, r * s), Size(s + .6f, s + .6f)) } } }) } }
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) { SoftBtn("Send", Modifier.weight(1f), "up2") { runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Let's collect stars together on Star Track. My friend code is ${Wire.pretty(c)}"), null)) } }; SoftBtn("Copy", Modifier.weight(1f), "copy") { copy(ctx, "Code", Wire.pretty(c)) }; SoftBtn(if (qr) "Hide" else "QR", Modifier.weight(1f), "qr") { qr = !qr } }
        if (qr) Row(Modifier.padding(top = 12.dp).tap { if (!sure) sure = true else { sure = false; AppScope.launch { try { Friends.newCode(); Say.it("New code. The old one no longer works.") } catch (e: Throwable) { sorry(e) } } } }.padding(vertical = 6.dp)) { T(if (sure) "Tap again to replace it" else "Get a new code", 14, 600, if (sure) p.warnText else p.ink2) } } } }

@Composable
fun FriendSheet(uid: String) { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val kept = remember { arrayOfNulls<Mate>(1) }; Friends.mates.firstOrNull { it.uid == uid }?.let { kept[0] = it }; var sure by remember { mutableStateOf(false) }; val now = Hub.now; val monday = now - now.dow()
    val f = kept[0]; if (f == null) { Sheet("Not friends any more") { }; return }; val week = f.week(monday)
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet(f.name, f.badge) {
        Row(Modifier.fillMaxWidth().clip(R24).background(p.sunk).padding(18.dp), Arrangement.SpaceBetween) { @Composable fun n(v: String, l: String) = Column { T(v, 28, 750, lh = 1.1f); T(l, 13, 450, p.ink2) }
            n("${week.sum()}", "stars this week"); n("${f.streak(now)}", "day streak"); n("${f.days}", "days logged") }
        Btn("Challenge ${f.name}", Modifier.fillMaxWidth().padding(top = 12.dp), "trophy") { close(); Nav.open(Page.NewComp(f.uid)) }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.SpaceBetween) { val c = Color(Tint.look(f.hue, p.dark).fill); week.forEachIndexed { i, k -> Column(horizontalAlignment = Alignment.CenterHorizontally) { for (s in 2 downTo 0) Spacer(Modifier.padding(top = 3.dp).size(26.dp).drawBehind { starShape(if (k > s) c else p.sunk, center, size.minDimension * 1.3f) }); T("MTWTFSS"[i].toString(), 12, 600, if (monday + i == now) p.accentText else p.ink3, Modifier.padding(top = 6.dp)) } } }
        if (f.mealsDay == now && f.meals.isNotEmpty()) { T("Eaten today", 17, 650, m = Modifier.padding(top = 20.dp, bottom = 4.dp)); f.meals.forEach { T(it, 14, 450, p.ink2, Modifier.padding(vertical = 4.dp), lines = 1) } }
        T("Send a cheer", 17, 650, m = Modifier.padding(top = 20.dp, bottom = 10.dp)); Friends.CHEERS.forEachIndexed { i, c -> Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).tap { buzz.confirm(); AppScope.launch { Say.it(Friends.cheer(f, i)) }; close() }.clip(R16).background(p.sunk).padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(c, 15, 600); Ico("heart", 18.dp, p.accentText) } }
        Row(Modifier.fillMaxWidth().tap { if (sure) { AppScope.launch { Say.it(Friends.remove(f)) }; close() } else sure = true }.padding(vertical = 12.dp), Arrangement.Center) { T(if (sure) "Tap again to remove ${f.name}" else "Remove friend", 14, 600, if (sure) p.warnText else p.ink2, lines = 1) } } } }
