package cvapps.startrack.ui

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.cycle.planWord
import cvapps.startrack.data.Active
import cvapps.startrack.data.Aim
import cvapps.startrack.data.Beat
import cvapps.startrack.data.Care
import cvapps.startrack.data.Dance
import cvapps.startrack.data.Fit
import cvapps.startrack.data.Focus
import cvapps.startrack.data.Gear
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Hurt
import cvapps.startrack.data.Lang
import cvapps.startrack.data.Maker
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Routine
import cvapps.startrack.data.Speak
import cvapps.startrack.data.Style
import cvapps.startrack.data.Train
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val HOME = setOf(Gear.Dumbbells); internal val FULL = setOf(Gear.Dumbbells, Gear.Barbell, Gear.Bench, Gear.Kettlebell, Gear.Bar, Gear.Dips, Gear.Cable, Gear.Machines, Gear.Treadmill, Gear.Bike, Gear.Cross)

/** Things to tick, as many as you like. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <X> Pills(all: List<X>, on: Set<X>, label: (X) -> String, m: Modifier = Modifier, fill: Color = pal.sunk, set: (Set<X>) -> Unit) { val p = pal; val buzz = rememberBuzz()
    FlowRow(m, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { all.forEach { x -> val y = x in on; Box(Modifier.tap(label(x)) { buzz.tick(); set(if (y) on - x else on + x) }.clip(CircleShape).background(if (y) p.ink else fill).padding(horizontal = 14.dp, vertical = 9.dp)) { T(label(x), 14, 600, if (y) p.bg else p.ink) } } } }

/** What hurts and how bad it is, then what else there is to look out for. Each joint says what the plan does about it. */
@Composable
fun Cares(on: Map<Care, Hurt>, set: (Map<Care, Hurt>) -> Unit) { val p = pal; val pick = { l: Set<Care> -> set(l.associateWith { on[it] ?: Hurt.Sore }) }
    Column(Modifier.fillMaxWidth().animateContentSize(snappy())) { Pills(Care.joints, on.keys, { it.label }, set = pick)
        Care.joints.forEach { c -> on[c]?.let { h -> Column(Modifier.padding(top = 14.dp).fillMaxWidth().clip(R16).background(p.sunk).padding(14.dp)) { T(c.label, 15, 650); Seg(listOf("Injured", "Often sore", "Old injury"), h.ordinal, Modifier.padding(top = 8.dp), p.card) { set(on + (c to Hurt.entries[it])) }; T(c.note(h).replaceFirstChar { it.uppercase() }, 13, 400, p.ink2, Modifier.padding(top = 8.dp)) } } }
        T("And your health", 15, 650, m = Modifier.padding(top = 18.dp, bottom = 10.dp)); Pills(Care.health, on.keys, { it.label }, set = pick) } }

/** A choice as a tile, two or three next to each other. */
@Composable
internal fun RowScope.Tile(label: String, on: Boolean, sub: String? = null, icon: String? = null, fill: Color = pal.sunk, onClick: () -> Unit) { val p = pal; val box = Modifier.weight(1f).tap(label, deep = icon != null, onClick = onClick).clip(R16).background(if (on) p.accentSoft else fill).then(if (on) Modifier.border(2.dp, p.accent, R16) else Modifier)
    if (icon != null) Column(box.height(82.dp).padding(6.dp), Arrangement.Center, Alignment.CenterHorizontally) { Ico(icon, 28.dp, if (on) p.accentText else p.ink2); T(label, 12, if (on) 700 else 550, if (on) p.ink else p.ink2, Modifier.padding(top = 6.dp), TextAlign.Center, 1) }
    else Column(box.fillMaxHeight().padding(14.dp)) { T(label, 15, 650); if (sub != null) T(sub, 12, 400, p.ink2) } }

/** Why the plan is the way it is: an icon and a sentence for each thing about you that changed it. */
@Composable
internal fun Reasons(l: List<Pair<String, String>>) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { l.forEach { (i, t) -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Ico(i, 20.dp, pal.accentText, Modifier.padding(top = 1.dp), w = 2.1f); T(t, 14, 450, m = Modifier.weight(1f)) } } }

/** The days of a week and how long each of them is. */
@Composable
internal fun WeekPick(mode: Mode, days: Int, mins: Int, setDays: (Int) -> Unit, setMins: (Int) -> Unit) { val p = pal; val buzz = rememberBuzz(); val n = Integer.bitCount(days)
    Title("Which days?") { T(if (n == 0) "Pick at least one" else "$n a week", 13, 600, if (n == 0) p.warnText else p.ink2) }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) { listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday").forEachIndexed { i, l -> val on = days and (1 shl i) != 0; Box(Modifier.size(42.dp).tap(l, deep = true) { setDays(days xor (1 shl i)); buzz.tick() }.clip(CircleShape).background(if (on) p.ink else p.sunk), Alignment.Center) { T(l.take(1), 15, 700, if (on) p.bg else p.ink2) } } }
    T("How many minutes?", 15, 650, m = Modifier.padding(top = 18.dp, bottom = 8.dp)); val ls = if (mode == Mode.Gym) listOf(20, 30, 45, 60) else listOf(10, 20, 30, 45, 60); Seg(ls.map { "$it" }, ls.indexOf(mins).coerceAtLeast(0)) { setMins(ls[it]) } }

/** Follows [r], a plan just made, with the way back. [old] is the one it takes the place of. */
internal fun take(r: Routine, old: Routine?, text: String, new: Boolean = true) { val was = Train.plan; val kept = Train.kept; if (old == null) Train.set(r) else Train.put(r); val asked = if (new) Train.made(r.mode) else ({})
    Say.it(if (old != null) text else if (was != null) "${r.mode.label} it is. Your ${was.mode.label} plan waits." else "Your ${r.mode.label} plan is ready.", "Undo") { Train.restore(was, kept); asked() }; Shown.mode = r.mode; if (Nav.tab != Tab.Train) Nav.go(Tab.Train) }

/** Changing a plan. Everything about the body comes from the profile. */
@Composable
fun SetupPage(mode: Mode) { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val old = remember { Train.of(mode) }; val me = Hub.profile; val (day0, min0) = remember { Train.fit(1).start(mode) }
    var gear by remember { mutableStateOf(old?.gear ?: emptySet()) }; var styles by remember { mutableStateOf(Style.entries.filter { s -> old == null || old.styles.isEmpty() || s.code in old.styles }.toSet()) }
    var days by remember { mutableIntStateOf(old?.days ?: day0) }; var mins by remember { mutableIntStateOf(old?.mins ?: min0) }; var level by remember { mutableIntStateOf(old?.level ?: if (mode == Mode.Gym && me.active >= Active.Mid) 2 else 1) }
    var cares by remember { mutableStateOf(me.cares) }; var focus by remember { mutableStateOf(me.focus) }; var period by remember { mutableStateOf(me.periodDays) }; var picked by remember { mutableStateOf(old?.aim) }
    val fit = Train.fit(level, me.copy(cares = cares, focus = focus)); val aim = picked?.takeIf { fit.suits(it) } ?: fit.aims.getValue(mode); val n = Integer.bitCount(days); val code = Style.entries.filter { it in styles }.joinToString("") { it.code.toString() }
    val same = old != null && old.gear == gear && old.mins == mins && old.aim == aim && old.level == level && old.perWeek == n && old.fit == fit.sign(mode) && (mode != Mode.Dance || old.styles == code); val ready = n > 0 && (mode != Mode.Dance || styles.isNotEmpty())
    fun save() { if (!ready) return; buzz.confirm(); if (cares != me.cares || focus != me.focus || period != me.periodDays) Hub.save(Hub.profile.copy(cares = cares, focus = focus, periodDays = period))
        val r = if (same) old!!.copy(days = days) else Maker.plan(mode, aim, mins, days, gear, code, Hub.now, System.nanoTime(), fit).let { x -> if (old != null) x.copy(off = old.off) else x }
        close(); take(r, old, if (same) "Your days are changed" else "New sessions made", !same) }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); T(if (old == null) "Your ${mode.label} plan" else "Change your ${mode.label} plan", 20, 700, m = Modifier.weight(1f), lines = 1) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            if (mode == Mode.Gym) Card { Title("What do you have?") { T(if (gear.isEmpty()) "Nothing is fine" else "${gear.size} ticked", 13, 600, p.ink2) }; T("At home or at your gym. Exercises are picked to suit it.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 12.dp))
                Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) { listOf("Nothing" to emptySet(), "Dumbbells" to HOME, "Full gym" to FULL).forEach { (l, g) -> val on = gear == g; Box(Modifier.weight(1f).tap(l) { gear = g; buzz.tick() }.clip(CircleShape).background(if (on) p.ink else p.sunk).height(40.dp), Alignment.Center) { T(l, 14, 600, if (on) p.bg else p.ink, lines = 1) } } }
                Gear.entries.chunked(3).forEach { r -> Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) { r.forEach { g -> Tile(g.label, g in gear, icon = g.icon) { gear = if (g in gear) gear - g else gear + g; buzz.tick() } }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } } }
            if (mode == Mode.Dance) Card { Title("What do you like to dance?") { T(if (styles.isEmpty()) "Pick at least one" else "", 13, 600, p.warnText) }; T("Each day belongs to one of them, with a song from the others in between.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 12.dp))
                Style.entries.chunked(2).forEach { r -> Row(Modifier.padding(bottom = 8.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { r.forEach { s -> val on = s in styles; Tile(s.label, on, remember(s) { Dance.all.filter { Dance.rhythm(it.id).style == s.code && it.level == 1 }.take(3).joinToString(", ") { it.name } }) { styles = if (on) styles - s else styles + s; buzz.tick() } } } } }
            Card { WeekPick(mode, days, mins, { days = it }) { mins = it } }
            Card { Title("What for?"); Spacer(Modifier.height(10.dp)); Aim.of(mode).filter { fit.suits(it) }.chunked(2).forEach { r -> Row(Modifier.padding(bottom = 8.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { r.forEach { a -> Tile(a.label, a == aim, a.sub) { picked = a; buzz.tick() } }; if (r.size < 2) Spacer(Modifier.weight(1f)) } }
                T("How used to it are you?", 15, 650, m = Modifier.padding(top = 12.dp, bottom = 8.dp)); Seg(listOf("New to it", "Some months", "Years"), level - 1) { level = it + 1 } }
            Card { Title("Does something hurt?"); T("What does not suit it is left out. This stays in your own account, and friends never see it.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 12.dp)); Cares(cares) { cares = it }
                if (!me.male) Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Period-friendly days", 15, 600); T("On the days of your period a softer version of the session is ready. When you use it is not written down.", 13, 400, p.ink2) }; Switch(period) { period = it } } }
            Card { Title("More of something?"); Pills(Focus.entries, focus, { it.label }, Modifier.padding(top = 12.dp)) { focus = it } }
            Card(fill = p.accentSoft) { Title("Made for you") { Box(Modifier.tap("Change your profile") { Nav.open(Page.Profile) }.padding(6.dp)) { T("Change", 13, 650, p.accentText) } }; T("${fit.age} years, ${fit.cm.roundToInt()} cm, ${f1(fit.kg)} kg, BMI ${"%.1f".format(fit.bmi)}" + if (Hub.kg() == null) ". Add your weight to make it fit." else "", 13, 500, p.ink2, Modifier.padding(top = 2.dp, bottom = 14.dp)); Reasons(fit.why(mode))
                Btn(if (me.told.asked) "Go through the questions again" else "Answer a few questions", Modifier.fillMaxWidth().padding(top = 16.dp), fill = p.card, ink = p.ink, tall = false) { close(); Nav.open(Page.Quiz(mode)) } }
            T("General advice, not medical advice. Pregnant, or living with a heart, joint or back problem? Ask your doctor first. Stop if something hurts.", 12, 400, p.ink3, Modifier.padding(horizontal = 6.dp))
            if (old != null) Box(Modifier.fillMaxWidth().tap("Delete this plan") { val was = Train.plan; val kept = Train.kept; Train.delete(mode); Say.it("${mode.label} plan deleted. What you did stays in your diary.", "Undo") { Train.restore(was, kept) }; close() }.padding(vertical = 10.dp), Alignment.Center) { T("Delete this plan", 14, 600, p.ink2) }
        }
        Btn(if (old == null) "Make my ${mode.label} plan" else if (same) "Save" else if (old.fit.isEmpty()) "Fit it to me" else "Make new sessions", Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(vertical = 12.dp), enabled = ready && (old == null || !same || days != old.days)) { save() }
    } }

/** Which mode the Workouts tab shows. Without a choice it is the one that is followed. */
object Shown { var mode by mutableStateOf<Mode?>(null) }

/** A mode that has no plan yet. */
@Composable
fun Intro(mode: Mode, m: Modifier) { val p = pal; val now = Train.plan?.mode
    val (title, text, points) = when (mode) {
        Mode.Gym -> Triple("A workout for each day", "Tick what you have at home or at the gym, even if that is nothing. Every training day gets exercises that suit it and your body, and the weights rise as you get stronger.", listOf("swap" to "Skip a day and everything after it moves along", "check" to "Tick exercises off, or go set by set with a rest timer", "dumbbell" to "Starting weights worked out for you"))
        Mode.Yoga -> Triple("Yoga that fits your body", "A class for each of your days, put together for your age, your weight, your health and how much time you have. Just follow along.", listOf("sound" to "A voice leads you in English, Hindi or Gujarati", "wind" to "Breathing exercises and a real rest at the end", "shield" to "Poses that do not suit you are left out"))
        Mode.Dance -> Triple("Dance yourself fit", "Bollywood, Bhangra, Garba and Latin. Every song teaches its steps slowly first, then plays them with the beat, at a speed made for you.", listOf("music" to "A beat made on your phone, or your own music", "people" to "A 3D figure dances in time, you copy it", "heart" to "Easy on the knees when you need it")) }
    // One figure that goes through a few of them, a while each.
    val some = remember(mode) { when (mode) { Mode.Gym -> listOf("squat", "pushup", "dbpress", "bridge", "pullup"); Mode.Yoga -> listOf("y.vira2", "y.tree", "y.trikona", "y.boat"); Mode.Dance -> listOf("d.garba", "d.dhamaal", "d.thumka", "d.salsa") }.mapNotNull(Moves::of) }; var at by remember(mode) { mutableIntStateOf(0) }; val front = inFront(); LaunchedEffect(mode, front) { while (front) { delay(9000); at = (at + 1) % some.size } }
    Card(m) { Box(Modifier.fillMaxWidth().height(showHeight(.3f, 200, 300)).clip(R24).background(p.sunk)) { Demo(some[at], foot = .1f); Box(Modifier.align(Alignment.BottomStart).padding(10.dp).clip(CircleShape).background(p.card).padding(horizontal = 14.dp, vertical = 7.dp)) { T(some[at].name, 13, 600, p.ink2, lines = 1) } }
        T(title, 24, 750, m = Modifier.padding(top = 10.dp)); T(text, 15, 400, p.ink2, Modifier.padding(top = 6.dp))
        points.forEach { (i, t) -> Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico(i, 20.dp, p.accentText, w = 2.1f); T(t, 14, 550) } }
        Btn("Make my ${mode.label} plan", Modifier.fillMaxWidth().padding(top = 20.dp)) { Nav.open(Page.Quiz(mode)) }
        if (now != null) T("Your ${now.label} plan waits while you follow this one. You can switch back whenever you like.", 13, 400, p.ink2, Modifier.padding(top = 12.dp)) } }

/** A plan that waits: take it up again, or do a single session of it in between. */
@Composable
fun Waiting(r: Routine, m: Modifier) { val p = pal; val buzz = rememberBuzz(); val now = Train.plan?.mode?.label ?: ""; val name = r.mode.label
    Card(m) { T("Waiting", 13, 600, p.accentText); T("You follow $now right now", 24, 750); T("One plan at a time keeps a week doable. Switch, and $now waits instead. Nothing gets lost.", 14, 400, p.ink2, Modifier.padding(top = 4.dp))
        Btn("Follow $name now", Modifier.fillMaxWidth().padding(top = 16.dp), r.mode.icon) { val was = Train.plan; val kept = Train.kept; buzz.confirm(); Train.follow(r.mode); Say.it("$name from today. $now waits.", "Undo") { Train.restore(was, kept) } }
        T("Or just do one of these today", 15, 650, m = Modifier.padding(top = 20.dp, bottom = 4.dp)); r.sessions.forEach { s -> Row(Modifier.fillMaxWidth().tap(s.name) { Nav.open(Page.Day(s.id)) }.padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { s.face?.let { Thumb(it) }; Column(Modifier.weight(1f)) { T(s.name, 15, 600, lines = 1); T("${s.count} \u00b7 about ${Train.mins(s)} min", 13, 400, p.ink2, lines = 1) }; Ico("next", 16.dp, p.ink3) } } } }

/** Exercises as a list in a sentence: "Squats, Lunges and 3 more". */
private fun some(l: List<cvapps.startrack.data.Ex>) = l.map { it.name }.let { if (it.size > 4) it.take(3).joinToString(", ") + " and ${it.size - 3} more" else if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString(", ") + " and " + it.last() }
/** The plan has something in it that this body should not do now, or the body has changed since it was made. Nothing changes without asking. */
@Composable
fun Refit(r: Routine, m: Modifier) { if (planWord(r, m)) return; val p = pal; val buzz = rememberBuzz(); val me = Hub.profile; val fit: Fit = Train.fit(r.level); var no by remember { mutableStateOf(Hub.note("fit.no")) }; var keep by remember { mutableStateOf(Hub.note("fit.keep")) }
    val wait = fit.wait(r.mode); if (wait != null) { Card(m, fill = p.accentSoft) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Ico("shield", 22.dp, p.accentText, w = 2.1f); T(wait, 15, 550, m = Modifier.weight(1f)) } }; return }
    val bad = remember(r, me, fit.kg) { Maker.wrong(r, fit) }; val these = bad.joinToString(" ") { it.id }
    if (bad.isNotEmpty() && keep != these) { val joints = bad.mapNotNull { fit.hurts(it) }.distinct(); val n = if (bad.size == 1) "One ${r.mode.thing} in this plan" else "${bad.size} ${r.mode.thing}s in this plan"
        Card(m, fill = p.accentSoft) { T(if (joints.isEmpty()) "Swap what does not suit you?" else "Swap what loads your ${joints.joinToString(" and ") { it.label.lowercase() }}?", 18, 700); T("$n ${if (joints.isEmpty()) (if (bad.size == 1) "does not suit you" else "do not suit you") else if (bad.size == 1) "is too much for it" else "are too much for it"}: ${some(bad)}. The rest stays as it is.", 14, 400, p.ink2, Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) { Btn("Keep", Modifier.weight(.6f), fill = p.card, ink = p.ink, tall = false) { Hub.note("fit.keep", these); keep = these }
                Btn("Swap", Modifier.weight(1f), "swap", tall = false) { val was = Train.plan; val kept = Train.kept; buzz.confirm(); Train.put(Maker.mend(r, fit, System.nanoTime())); Say.it("Swapped. The rest is as it was.", "Undo") { Train.restore(was, kept) } } } }; return }
    val why = fit.changed(r.fit, r.mode); val key = r.mode.name + fit.sign(r.mode)
    // Plans from before there were questions. Said no once, it stays quiet.
    if (!me.told.asked) { if (no == "quiz") return
        Card(m, fill = p.accentSoft) { T("Make this plan fit you better?", 18, 700); T("What you can do today, how bad it hurts, what you want more of. It takes two minutes, and you can skip half of it.", 14, 400, p.ink2, Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) { Btn("Not now", Modifier.weight(.6f), fill = p.card, ink = p.ink, tall = false) { Hub.note("fit.no", "quiz"); no = "quiz" }; Btn("Answer them", Modifier.weight(1f), tall = false) { Nav.open(Page.Quiz(r.mode)) } } }; return }
    if (why == null || no == key) return
    Card(m, fill = p.accentSoft) { T("Fit this plan to you?", 18, 700); T("$why Your days and your goal stay, the sessions are made new.", 14, 400, p.ink2, Modifier.padding(top = 2.dp))
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) { Btn("Not now", Modifier.weight(.6f), fill = p.card, ink = p.ink, tall = false) { Hub.note("fit.no", key); no = key }
            Btn("Fit it to me", Modifier.weight(1f), tall = false) { if (r.fit.isEmpty()) Nav.open(Page.Quiz(r.mode)) else { val was = Train.plan; val kept = Train.kept; buzz.confirm(); Train.put(Train.refit(r)); Say.it("New sessions made", "Undo") { Train.restore(was, kept) } } } } } }

/** What is heard during a workout. */
@Composable
fun SoundSheet() { val p = pal; val ctx = LocalContext.current; DisposableEffect(Unit) { Sound.open(ctx); Sound.check(); onDispose { Sound.close() } }
    @Composable fun row(t: String, s: String, on: Boolean, set: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(t, 16, 650); T(s, 13, 400, p.ink2) }; Switch(on, onChange = set) }
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet("Sound", "Your own music can keep playing. It gets quieter while the voice speaks.") {
        row("Voice", "Says what comes next, and when to breathe", Sound.voice) { Sound.set(voice = it) }
        if (Sound.voice) { Seg(Lang.entries.map { it.own }, Sound.lang.ordinal) { Sound.set(lang = Lang.entries[it]); Sound.say(Speak.TEST, true) }
            val has = Sound.speaks; if (has != null && Sound.lang !in has) Row(Modifier.padding(top = 10.dp).fillMaxWidth().clip(R16).background(p.sunk).padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(if (has.isEmpty()) "This phone has no voice set up yet." else "This phone has no ${Sound.lang.label} voice yet, so you hear English. It is a free download from your phone's own settings.", 13, 450, p.ink2, Modifier.weight(1f))
                SoftBtn("Get it") { runCatching { ctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.recoverCatching { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Say.it("Look for text-to-speech in your phone's settings") } } }
            SoftBtn("Hear it", Modifier.fillMaxWidth().padding(top = 10.dp), "sound") { Sound.say(Speak.TEST, true) }; Spacer(Modifier.height(8.dp)) }
        Line(); row("Beat", if (Sound.beat && Sound.other) "Quiet now, because your own music was playing. Switch it off and on to hear it." else "Plays along in Dance", Sound.beat) { Sound.set(beat = it) }
        Line(); row("Tanpura", "A soft drone behind Yoga", Sound.drone) { Sound.set(drone = it) }
        Line(); row("Chimes", "Bells when something begins, and ticks for the last seconds", Sound.chimes) { Sound.set(chimes = it); if (it) Sound.chime(Beat.Chime.Ding) } } } }
