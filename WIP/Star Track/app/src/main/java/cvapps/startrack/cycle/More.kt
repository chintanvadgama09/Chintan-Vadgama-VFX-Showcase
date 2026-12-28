package cvapps.startrack.cycle

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Cloud
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Sync
import cvapps.startrack.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

// What the section is used for, what it may say and when, and who can see it.

@Composable
internal fun MorePage() { val p = pal; val h = hue; val ctx = LocalContext.current; val buzz = rememberBuzz(); val set = Her.setup; val own = Her.own; val adult = !Her.teen; val way = set.way; val b = Her.bump; val born = Her.birth; val now = Hub.now; var open by remember { mutableStateOf<String?>(null) }; val able = Gate.able(ctx); val cycles = way != Way.Bump && way != Way.After
    var len by remember(set.cycle) { mutableFloatStateOf(set.cycle.toFloat()) }; var days by remember(set.bleed) { mutableFloatStateOf(set.bleed.toFloat()) }
    // A line that shows a value and opens to change it.
    @Composable fun fold(id: String, icon: String, title: String, value: String, body: @Composable ColumnScope.() -> Unit) { val on = open == id; Column(Modifier.fillMaxWidth()) { Row(Modifier.fillMaxWidth().tap(if (on) "Close: $title" else "$title: $value") { open = if (on) null else id }.padding(vertical = 11.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Badge(icon, null); Column(Modifier.weight(1f)) { T(title, 15, 600, lines = 2); T(value, 13, 400, p.ink2, lines = 4) }; val turn by androidx.compose.animation.core.animateFloatAsState(if (on) 180f else 0f, snappy()); Ico("down", 18.dp, p.ink3, Modifier.graphicsLayer { rotationZ = turn }) }
        if (on) Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), content = body) } }
    Leaf("Your section") {
        item("way") { Card(Modifier.fillMaxWidth().animateContentSize(snappy()), PaddingValues(horizontal = 16.dp, vertical = 6.dp)) { val tone = h.way(way)
            if (b != null) { Lead("baby", "I am pregnant", "Due ${withYear(b.due)}" + (if (b.twins) ", twins" else "") + ". Tap to correct it", tone) { go(At.Start(Way.Bump)) }; Lead("heart", "My baby is born", "Then this section is about you and the first weeks", h.early) { go(At.Born()) }; Lead("undo", "The pregnancy has ended", "Or it was set up by mistake", null) { go(At.Ended()) } }
            else if (!adult) Lead("drop", "Follow my cycle", "Tap to go through the questions again", tone) { go(At.Start(Way.Track)) }
            else { fold("way", way.icon, "What you follow", way.label) { Way.entries.forEach { w -> Pick(w.label, w.sub, way == w, w.icon, Modifier.padding(bottom = 8.dp)) { open = null; if (w == way) return@Pick; if (w == Way.Bump || w == Way.After) go(At.Start(w)) else { Her.way(w); Say.it("${w.label}: all you wrote down is still there") } } } }
                if (born != null) Lead("calendar", if (born.name.isBlank()) "The birth" else "${born.name}\u2019s birth", withYear(born.over) + (if (set.feeds) ", you breastfeed" else ""), h.early) { go(At.Start(Way.After)) } } } }
        if (cycles) item("known") { Card(Modifier.fillMaxWidth().animateContentSize(snappy()), PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
            fold("len", "clock", "Usual length", "${set.cycle} days, ${days(set.bleed)} of bleeding" + (if (Her.story.good.size >= 3) ". Your own numbers count by now" else "")) { T("From one period to the next", 14, 550); Amount("${len.toInt()}", "days", 28, 750, m = Modifier.padding(top = 2.dp, bottom = 8.dp)); Dial(len, 18f, 60f, 1f, 7) { len = it }; T("How many days you bleed", 14, 550, m = Modifier.padding(top = 16.dp)); Amount("${days.toInt()}", if (days.toInt() == 1) "day" else "days", 28, 750, m = Modifier.padding(top = 2.dp, bottom = 8.dp)); Dial(days, 1f, 12f, 1f, 3) { days = it }
                Toggle("It changes a lot", "By more than a week from one time to the next", set.wavy, Modifier.padding(top = 16.dp)) { Her.set(set.copy(wavy = it)) }; if (len.toInt() != set.cycle || days.toInt() != set.bleed) Btn("Save", Modifier.fillMaxWidth().padding(top = 14.dp), "check", h.period.c, h.period.ink) { buzz.confirm(); Her.set(Her.setup.copy(cycle = len.toInt(), bleed = days.toInt())); open = null } }
            if (adult) { if (way != Way.Baby) fold("guard", "shield", "Birth control", set.guard.label) { Guard.entries.forEach { g -> Pick(g.label, g.sub, set.guard == g, m = Modifier.padding(bottom = 8.dp)) { Her.set(set.copy(guard = g)) } } }
                fold("known", "heart", "What a doctor has found", if (set.known.isEmpty()) "Nothing noted" else set.known.joinToString(", ") { it.label.substringBefore(" (") }) { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Known.entries.forEach { k -> Chip(k.label, k in set.known, fill = p.sunk) { buzz.tick(); Her.set(set.copy(known = if (k in set.known) set.known - k else set.known + k)) } } } }
                Toggle("Temperature, fluid and tests", "More to write down every day, and a sharper ovulation", set.signs || way == Way.Baby, Modifier.padding(vertical = 12.dp)) { if (way != Way.Baby) Her.set(set.copy(signs = it)) else Say.it("While you try for a baby these stay on") } } } }
        item("rings") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("bell", "Reminders", h.egg)
            Ring.entries.filter { r -> when (r) { Ring.Soon -> cycles; Ring.Egg -> cycles && adult && !set.guard.stops; Ring.Week -> b != null; Ring.Breast -> b == null && adult; else -> true } }.forEach { r -> val on = own.on(r); Lead(if (on) "bell" else "clock", r.label, if (on) "${r.sub}, at ${clock(own.at(r))}" else "Off", if (on) h.egg else null) { go(At.Ringer(r)) } }
            Lead("pill", "Tablets", Her.tablets.filter { it.on }.let { l -> if (l.isEmpty()) "Each one has its own time" else l.joinToString(", ") { "${it.name} at ${clock(it.min)}" } }, if (Her.tablets.any { it.on }) h.egg else null) { go(At.Tablets()) }
            Toggle("Say what it is about", if (own.plain) "\u201cYour period is likely in 2 days\u201d" else "Now only: \u201cThere is a reminder for you\u201d", own.plain, Modifier.padding(vertical = 12.dp)) { Her.set(own.copy(plain = it)) } } }
        item("safe") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("lock", "Privacy", h.early)
            Toggle("Lock this section", if (able) "Asks for your fingerprint, face or PIN. No other app can take pictures of it then" else "Set up a screen lock on this phone first", own.lock && able, Modifier.padding(vertical = 12.dp)) { on -> if (!able) Say.it("This phone has no screen lock yet") else { if (on) Gate.open = true; Her.set(own.copy(lock = on)) } }
            Lead("cloud", "A copy in my Google account", if (HerSync.on) (if (HerSync.waiting > 0) "On. ${HerSync.waiting} to go up" else "On, locked with your password") else if (HerSync.there) "There is one. Tap to open it" else "Off. Everything is only on this phone", if (HerSync.on) h.early else null) { go(At.Cloud()) }
            Lead("up2", "Backup file", "A file you keep yourself. It holds this section too, readable for whoever opens it", null) { Nav.open(Page.Profile) } } }
        item("rest") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("swap", "In the rest of Star Track", h.late)
            if (b == null) Toggle("Softer workouts on period days", "Your plan offers an easier version while you bleed", Hub.profile.periodDays, Modifier.padding(vertical = 12.dp)) { Hub.save(Hub.profile.copy(periodDays = it)) }
            if (Her.carry != null) T(if (b != null) "While you are pregnant the app plans no weight loss and no fasting, adds food from week 14 on, and leaves out workouts that are not for now." else "In the first weeks after a birth" + (if (set.feeds) ", and while you breastfeed," else "") + " the app plans no weight loss and no fasting" + (if (set.feeds) ", and adds food for the milk." else "."), 14, 400, p.ink2, Modifier.padding(vertical = 10.dp))
            Toggle("One line on Home", if (own.lock) "Only while the section is unlocked" else "For example \u201c${if (b != null) "Week ${b.week(now)} + ${b.age(now) % 7}" else "Day 12, period in 17 days"}\u201d. Whoever looks at your phone sees it", own.home, Modifier.padding(vertical = 12.dp)) { Her.set(own.copy(home = it)) } } }
        item("more") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 6.dp)) { Lead("up2", "Report for your doctor", "One or two pages as PDF", h.period) { go(At.Report()) }; Lead("info", "About this section", "How it counts, where it comes from", h.egg) { go(At.About()) }; Lead("trash", "Delete everything in it", "From this phone, and from the cloud", null) { go(At.Erase()) } } } } }

@Composable
internal fun RingSheet(r: Ring) { val h = hue; val close = LocalClose.current; val notify = rememberNotify(); val own = Her.own; val on = own.on(r)
    Tall(r.label, r.sub) { Toggle("Remind me", if (own.plain) "It says what it is about" else "It says nothing private", on) { x -> if (x) notify { Her.set(Her.own.with(r, true)) } else Her.set(Her.own.with(r, false)) }
        if (on) TimePick(own.at(r), Modifier.padding(top = 10.dp)) { m -> Her.set(Her.own.with(r, true, m)) }
        Btn("Done", Modifier.fillMaxWidth().padding(top = 18.dp), "check", h.egg.c, h.egg.ink) { close() } } }

/** A password: hidden, unless one wants to see it. The keyboard does not learn it. */
@Composable
private fun Secret(v: String, hint: String, m: Modifier = Modifier, action: ImeAction = ImeAction.Done, onDone: () -> Unit = {}, onV: (String) -> Unit) { val p = pal; var see by remember { mutableStateOf(false) }
    BasicTextField(v, { onV(it.take(64)) }, m.fillMaxWidth().clip(R16).background(p.sunk).padding(start = 16.dp, end = 4.dp).height(52.dp), textStyle = style(16, 500, p.ink), singleLine = true, cursorBrush = SolidColor(p.accentText), visualTransformation = if (see) VisualTransformation.None else PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = action, autoCorrectEnabled = false), keyboardActions = KeyboardActions(onDone = { onDone() }, onNext = { onDone() })) { inner ->
        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { if (v.isEmpty()) T(hint, 16, 400, p.ink3, lines = 1); inner() }; IcoBtn("eye", if (see) "Hide the password" else "Show the password", size = 44.dp, fill = androidx.compose.ui.graphics.Color.Transparent, ink = if (see) p.ink else p.ink3) { see = !see } } } }

/** The copy in her own Google account. It is locked on the phone, with a password that never leaves it. */
@Composable
internal fun CloudSheet() { val p = pal; val h = hue; val close = LocalClose.current; val buzz = rememberBuzz(); val g = rememberGoogle(); val user = Sync.user; var busy by remember { mutableStateOf(false) }; var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }; var bad by remember { mutableStateOf("") }; var sure by remember { mutableStateOf(false) }; var lost by remember { mutableStateOf(false) }; val second = remember { FocusRequester() }
    var seen by remember { mutableStateOf<Boolean?>(null) }; var again by remember { mutableIntStateOf(0) }; val on = HerSync.on; val there = HerSync.there
    LaunchedEffect(user?.uid, HerSync.linked, again) { bad = ""; if (user != null && HerSync.linked && !on) { seen = null; seen = try { HerSync.look() } catch (e: CancellationException) { throw e } catch (e: Throwable) { bad = Cloud.trouble(e).text.ifEmpty { "That did not work. Are you online?" }; null } } }
    fun run(f: suspend () -> Unit) { if (busy) return; busy = true; bad = ""; AppScope.launch { try { f() } catch (e: CancellationException) { throw e } catch (e: Throwable) { bad = Cloud.trouble(e).text.ifEmpty { "That did not work. Are you online?" } } finally { busy = false } } }
    fun make() { if (a.length < Vault.SHORTEST) { bad = "Take at least ${Vault.SHORTEST} characters."; return }; if (a != b) { bad = "The two are not the same."; return }; run { HerSync.create(a); buzz.confirm(); Say.it("Your copy is on its way up"); close() } }
    Tall("A copy in my Google account", when { on -> user?.email; user == null -> "For a new phone, or a second one"; else -> user.email }) {
        when {
            user == null -> { T("Before anything leaves this phone it is locked with a password that only you know. Google keeps the copy, but nobody can read it there: not Google, not the maker of this app, not your friends.", 15, 400, p.ink2, Modifier.padding(bottom = 16.dp), lh = 1.45f); GoogleBtn(g, Modifier.fillMaxWidth()); T("Signing in also syncs your food diary.", 13, 400, p.ink2, Modifier.padding(top = 10.dp)) }
            on -> { Row(Modifier.fillMaxWidth().clip(R16).background(p.sunk).padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico(if (HerSync.waiting > 0) "cloud" else "check", 20.dp, h.early.text, w = 2.2f); T(if (HerSync.waiting > 0) "${HerSync.waiting} ${if (HerSync.waiting == 1) "change goes" else "changes go"} up as soon as you are online" else "Everything is up, locked with your password", 14, 550, m = Modifier.weight(1f)) }
                T("On another phone: sign in with the same account, open this page and type your password.", 14, 400, p.ink2, Modifier.padding(top = 12.dp, bottom = 16.dp)); SoftBtn("Stop on this phone", Modifier.fillMaxWidth(), tall = true) { run { HerSync.leave(); Say.it("This phone goes on alone. The copy stays"); close() } }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp).tap(enabled = !busy) { if (sure) run { HerSync.delete(); Say.it("The copy is deleted. This phone keeps everything"); close() } else sure = true }.padding(vertical = 12.dp), Arrangement.Center) { T(if (sure) "Tap again to delete the copy for good" else "Delete the copy", 14, 600, p.warnText) } }
            seen == null && bad.isEmpty() -> T("Looking whether there is a copy already\u2026", 15, 400, p.ink2, Modifier.padding(vertical = 16.dp))
            seen == null -> SoftBtn("Try again", Modifier.fillMaxWidth(), tall = true) { again++ }
            there && !lost -> { T("There is a copy in this account, from another phone or from before. Type its password, and both are put together.", 15, 400, p.ink2, Modifier.padding(bottom = 14.dp)); val join = { run { if (HerSync.join(a)) { buzz.confirm(); Say.it("Everything is here"); close() } else { buzz.reject(); bad = "That is not the password of this copy." } } }
                Secret(a, "Password", onDone = join) { a = it; bad = "" }; Btn(if (busy) "Opening it" else "Open the copy", Modifier.fillMaxWidth().padding(top = 14.dp), "lock", h.early.c, h.early.ink, enabled = a.isNotEmpty() && !busy) { join() }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).tap { lost = true; a = ""; b = ""; bad = "" }.padding(vertical = 12.dp), Arrangement.Center) { T("I forgot the password", 14, 600, p.ink2) } }
            else -> { T(if (lost) "Without its password nobody can open the old copy, not even you. With a new password a new copy is made from this phone, and the old one is deleted." else "Choose a password. Everything is locked with it on this phone before it goes up.", 15, 400, p.ink2, Modifier.padding(bottom = 14.dp)); Secret(a, "Password", action = ImeAction.Next, onDone = { runCatching { second.requestFocus() } }) { a = it; bad = "" }; Secret(b, "The same once more", Modifier.padding(top = 8.dp).focusRequester(second), onDone = { make() }) { b = it; bad = "" }
                if (lost && !Her.used) T("This phone has nothing of yours yet. If your old phone still has it, make the new copy there. From here the old copy would only be deleted, and nobody can bring it back.", 14, 550, p.warnText, Modifier.padding(top = 12.dp))
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) { Ico("warn", 17.dp, p.ink2, Modifier.padding(top = 2.dp), 2.2f); T("Write it down somewhere safe. Nobody can reset it. If you forget it, only the copy is lost, not what is on this phone.", 13, 450, p.ink2, Modifier.weight(1f)) }
                Btn(if (busy) "Locking it" else if (lost) "Replace the old copy" else "Make the copy", Modifier.fillMaxWidth().padding(top = 16.dp), "lock", h.early.c, h.early.ink, enabled = a.isNotEmpty() && b.isNotEmpty() && !busy) { make() } } }
        if (bad.isNotEmpty()) T(bad, 14, 550, p.warnText, Modifier.padding(top = 12.dp)) } }

@Composable
internal fun EraseSheet() { val p = pal; val buzz = rememberBuzz(); val on = HerSync.on; var busy by remember { mutableStateOf(false) }; var sure by remember { mutableIntStateOf(0) }; var bad by remember { mutableStateOf("") }; val n = Her.logs.size; val k = Her.periods.size
    fun gone() { buzz.confirm(); Paper.clear(); Her.wipe(); Nav.stack.clear(); if (Nav.tab != Tab.Cycle) Nav.go(Tab.Cycle); Say.it("Everything in this section is deleted") }
    // The copy goes first. If that fails, nothing has happened yet.
    fun all() { if (busy) return; busy = true; bad = ""; AppScope.launch { try { HerSync.delete(); gone() } catch (e: CancellationException) { throw e } catch (e: Throwable) { bad = Cloud.trouble(e).text.ifEmpty { "The copy could not be deleted. Are you online?" }; sure = 0 } finally { busy = false } } }
    Tall("Delete everything?", "Only this section. Your diary and workouts stay.") { T("$k ${if (k == 1) "period" else "periods"}, $n ${if (n == 1) "day" else "days"} with notes, and everything about pregnancies, records, appointments and tablets. It cannot be brought back, unless you have a backup file.", 15, 400, p.ink2, Modifier.padding(bottom = 18.dp), lh = 1.45f)
        if (on) { Btn(if (busy) "Deleting" else if (sure == 1) "Tap again: here and in the cloud" else "Delete here and in the cloud", Modifier.fillMaxWidth(), "trash", p.warn, p.warn.over(), enabled = !busy) { if (sure == 1) all() else { buzz.tick(); sure = 1 } }; Spacer(Modifier.height(8.dp)); SoftBtn(if (sure == 2) "Tap again: only on this phone" else "Only on this phone", Modifier.fillMaxWidth(), tall = true) { if (sure == 2) { if (!busy) gone() } else { buzz.tick(); sure = 2 } }; if (sure == 2) T("The locked copy stays in your account. You can open it again with your password.", 13, 400, p.ink2, Modifier.padding(top = 8.dp)) }
        else Btn(if (sure == 1) "Tap again to delete" else "Delete everything", Modifier.fillMaxWidth(), "trash", p.warn, p.warn.over()) { if (sure == 1) gone() else { buzz.tick(); sure = 1 } }
        if (HerSync.there && !on) T("There is also a locked copy in your Google account. Open it first if you want to delete that one too.", 13, 400, p.ink2, Modifier.padding(top = 10.dp))
        if (bad.isNotEmpty()) T(bad, 14, 550, p.warnText, Modifier.padding(top = 12.dp)) } }
