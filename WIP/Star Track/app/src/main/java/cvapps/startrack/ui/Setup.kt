package cvapps.startrack.ui

import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Active
import cvapps.startrack.data.Aim
import cvapps.startrack.data.Beat
import cvapps.startrack.data.Care
import cvapps.startrack.data.Dance
import cvapps.startrack.data.Fit
import cvapps.startrack.data.Focus
import cvapps.startrack.data.Gear
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Lang
import cvapps.startrack.data.Maker
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Routine
import cvapps.startrack.data.Speak
import cvapps.startrack.data.Style
import cvapps.startrack.data.Train
import kotlin.math.roundToInt

private val HOME = setOf(Gear.Dumbbells); private val FULL = setOf(Gear.Dumbbells, Gear.Barbell, Gear.Bench, Gear.Kettlebell, Gear.Bar, Gear.Dips, Gear.Cable, Gear.Machines, Gear.Treadmill, Gear.Bike, Gear.Cross)

/** Things to tick, as many as you like. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <X> Pills(all: List<X>, on: Set<X>, label: (X) -> String, m: Modifier = Modifier, set: (Set<X>) -> Unit) { val p = pal; val buzz = rememberBuzz()
    FlowRow(m, Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { all.forEach { x -> val y = x in on; Box(Modifier.tap(label(x)) { buzz.tick(); set(if (y) on - x else on + x) }.clip(CircleShape).background(if (y) p.ink else p.sunk).padding(horizontal = 14.dp, vertical = 9.dp)) { T(label(x), 14, 600, if (y) p.bg else p.ink) } } } }

/** A choice as a tile, two or three next to each other. */
@Composable
private fun RowScope.Tile(label: String, on: Boolean, sub: String? = null, icon: String? = null, onClick: () -> Unit) { val p = pal; val box = Modifier.weight(1f).tap(label, deep = icon != null, onClick = onClick).clip(R16).background(if (on) p.accentSoft else p.sunk).then(if (on) Modifier.border(2.dp, p.accent, R16) else Modifier)
    if (icon != null) Column(box.height(82.dp).padding(6.dp), Arrangement.Center, Alignment.CenterHorizontally) { Ico(icon, 28.dp, if (on) p.accentText else p.ink2); T(label, 12, if (on) 700 else 550, if (on) p.ink else p.ink2, Modifier.padding(top = 6.dp), TextAlign.Center, 1) }
    else Column(box.fillMaxHeight().padding(14.dp)) { T(label, 15, 650); if (sub != null) T(sub, 12, 400, p.ink2) } }

/** Why the plan is the way it is: an icon and a sentence for each thing about you that changed it. */
@Composable
private fun Reasons(l: List<Pair<String, String>>) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { l.forEach { (i, t) -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Ico(i, 20.dp, pal.accentText, Modifier.padding(top = 1.dp), w = 2.1f); T(t, 14, 450, m = Modifier.weight(1f)) } } }

/** Making a plan for one mode, or changing it. Everything about the body comes from the profile. */
@Composable
fun SetupPage(mode: Mode) { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val old = remember { Train.of(mode) }; val me = Hub.profile; val (day0, min0) = remember { Train.fit(1).start(mode) }
    var gear by remember { mutableStateOf(old?.gear ?: emptySet()) }; var styles by remember { mutableStateOf(Style.entries.filter { s -> old == null || old.styles.isEmpty() || s.code in old.styles }.toSet()) }
    var days by remember { mutableIntStateOf(old?.days ?: day0) }; var mins by remember { mutableIntStateOf(old?.mins ?: min0) }; var level by remember { mutableIntStateOf(old?.level ?: if (mode == Mode.Gym && me.active >= Active.Mid) 2 else 1) }
    var cares by remember { mutableStateOf(me.cares) }; var focus by remember { mutableStateOf(me.focus) }; var period by remember { mutableStateOf(me.periodDays) }; var picked by remember { mutableStateOf(old?.aim) }
    val fit = Train.fit(level, me.copy(cares = cares, focus = focus)); val aim = picked ?: fit.aims.getValue(mode); val n = Integer.bitCount(days); val code = Style.entries.filter { it in styles }.joinToString("") { it.code.toString() }
    val same = old != null && old.gear == gear && old.mins == mins && old.aim == aim && old.level == level && old.perWeek == n && old.fit == fit.sign && (mode != Mode.Dance || old.styles == code); val ready = n > 0 && (mode != Mode.Dance || styles.isNotEmpty())
    fun save() { if (!ready) return; buzz.confirm(); if (cares != me.cares || focus != me.focus || period != me.periodDays) Hub.save(Hub.profile.copy(cares = cares, focus = focus, periodDays = period))
        val r = if (same) old!!.copy(days = days) else Maker.plan(mode, aim, mins, days, gear, code, Hub.now, System.nanoTime(), fit).let { x -> if (old != null) x.copy(off = old.off) else x }
        val was = Train.plan; val kept = Train.kept; if (old == null) Train.set(r) else Train.put(r)
        Say.it(if (old == null) (if (was != null) "${mode.label} it is. Your ${was.mode.label} plan waits." else "Your ${mode.label} plan is ready.") else if (same) "Your days are changed" else "New sessions made", "Undo") { Train.restore(was, kept) }
        Shown.mode = mode; close(); if (Nav.tab != Tab.Train) Nav.go(Tab.Train) }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); T(if (old == null) "Your ${mode.label} plan" else "Change your ${mode.label} plan", 20, 700, m = Modifier.weight(1f), lines = 1) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
            if (mode == Mode.Gym) Card { Title("What do you have?") { T(if (gear.isEmpty()) "Nothing is fine" else "${gear.size} ticked", 13, 600, p.ink2) }; T("At home or at your gym. Exercises are picked to suit it.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 12.dp))
                Row(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) { listOf("Nothing" to emptySet(), "Dumbbells" to HOME, "Full gym" to FULL).forEach { (l, g) -> val on = gear == g; Box(Modifier.weight(1f).tap(l) { gear = g; buzz.tick() }.clip(CircleShape).background(if (on) p.ink else p.sunk).height(40.dp), Alignment.Center) { T(l, 14, 600, if (on) p.bg else p.ink, lines = 1) } } }
                Gear.entries.chunked(3).forEach { r -> Row(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) { r.forEach { g -> Tile(g.label, g in gear, icon = g.icon) { gear = if (g in gear) gear - g else gear + g; buzz.tick() } }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } } }
            if (mode == Mode.Dance) Card { Title("What do you like to dance?") { T(if (styles.isEmpty()) "Pick at least one" else "", 13, 600, p.warnText) }; T("Each day belongs to one of them, with a song from the others in between.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 12.dp))
                Style.entries.chunked(2).forEach { r -> Row(Modifier.padding(bottom = 8.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { r.forEach { s -> val on = s in styles; Tile(s.label, on, remember(s) { Dance.all.filter { Dance.rhythm(it.id).style == s.code && it.level == 1 }.take(3).joinToString(", ") { it.name } }) { styles = if (on) styles - s else styles + s; buzz.tick() } } } } }
            Card { Title("Which days?") { T(if (n == 0) "Pick at least one" else "$n a week", 13, 600, if (n == 0) p.warnText else p.ink2) }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) { listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday").forEachIndexed { i, l -> val on = days and (1 shl i) != 0; Box(Modifier.size(42.dp).tap(l, deep = true) { days = days xor (1 shl i); buzz.tick() }.clip(CircleShape).background(if (on) p.ink else p.sunk), Alignment.Center) { T(l.take(1), 15, 700, if (on) p.bg else p.ink2) } } }
                T("How many minutes?", 15, 650, m = Modifier.padding(top = 18.dp, bottom = 8.dp)); val ls = if (mode == Mode.Gym) listOf(20, 30, 45, 60) else listOf(10, 20, 30, 45, 60); Seg(ls.map { "$it" }, ls.indexOf(mins).coerceAtLeast(0)) { mins = ls[it] } }
            Card { Title("What for?"); Spacer(Modifier.height(10.dp)); Aim.of(mode).chunked(2).forEach { r -> Row(Modifier.padding(bottom = 8.dp).height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { r.forEach { a -> Tile(a.label, a == aim, a.sub) { picked = a; buzz.tick() } }; if (r.size < 2) Spacer(Modifier.weight(1f)) } }
                T("How used to it are you?", 15, 650, m = Modifier.padding(top = 12.dp, bottom = 8.dp)); Seg(listOf("New to it", "Some months", "Years"), level - 1) { level = it + 1 } }
            Card { Title("Anything to look out for?"); T("What does not suit it is left out. This stays in your own account, and friends never see it.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, bottom = 12.dp)); Pills(Care.entries, cares, { it.label }) { cares = it }
                if (!me.male) Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Period-friendly days", 15, 600); T("Offers a softer version of each session. When you use it is not written down.", 13, 400, p.ink2) }; Switch(period) { period = it } } }
            Card { Title("More of something?"); Pills(Focus.entries, focus, { it.label }, Modifier.padding(top = 12.dp)) { focus = it } }
            Card(fill = p.accentSoft) { Title("Made for you") { Box(Modifier.tap("Change your profile") { Nav.open(Page.Profile) }.padding(6.dp)) { T("Change", 13, 650, p.accentText) } }; T("${fit.age} years, ${fit.cm.roundToInt()} cm, ${f1(fit.kg)} kg, BMI ${"%.1f".format(fit.bmi)}" + if (Hub.kg() == null) ". Add your weight to make it fit." else "", 13, 500, p.ink2, Modifier.padding(top = 2.dp, bottom = 14.dp)); Reasons(fit.why(mode)) }
            T("General advice, not medical advice. Pregnant, or living with a heart, joint or back problem? Ask your doctor first. Stop if something hurts.", 12, 400, p.ink3, Modifier.padding(horizontal = 6.dp))
            if (old != null) Box(Modifier.fillMaxWidth().tap("Delete this plan") { val was = Train.plan; val kept = Train.kept; Train.delete(mode); Say.it("${mode.label} plan deleted. What you did stays in your diary.", "Undo") { Train.restore(was, kept) }; close() }.padding(vertical = 10.dp), Alignment.Center) { T("Delete this plan", 14, 600, p.ink2) }
        }
        Btn(if (old == null) "Make my ${mode.label} plan" else if (same) "Save" else if (old.fit.isEmpty()) "Fit it to me" else "Make new sessions", Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(vertical = 12.dp), enabled = ready && (old == null || !same || days != old.days)) { save() }
    } }

/** Which mode the Workouts tab shows. Without a choice it is the one that is followed. */
object Shown { var mode by mutableStateOf<Mode?>(null) }

private fun shown(motion: String) = Moves.all.first { it.motion == motion }
/** A mode that has no plan yet. */
@Composable
fun Intro(mode: Mode, m: Modifier) { val p = pal; val now = Train.plan?.mode
    val (title, text, points) = when (mode) {
        Mode.Gym -> Triple("A workout for each day", "Tick what you have at home or at the gym, even if that is nothing. Every training day gets exercises that suit it and your body, and the weights rise as you get stronger.", listOf("swap" to "Skip a day and everything after it moves along", "check" to "Tick exercises off, or go set by set with a rest timer", "dumbbell" to "Starting weights worked out for you"))
        Mode.Yoga -> Triple("Yoga that fits your body", "A class for each of your days, put together for your age, your weight, your health and how much time you have. Just follow along.", listOf("sound" to "A voice leads you in English, Hindi or Gujarati", "wind" to "Breathing exercises and a real rest at the end", "shield" to "Poses that do not suit you are left out"))
        Mode.Dance -> Triple("Dance yourself fit", "Bollywood, Bhangra, Garba and Latin. Every song teaches its steps slowly first, then plays them with the beat, at a speed made for you.", listOf("music" to "A beat made on your phone, or your own music", "people" to "The figure dances in time, you copy it", "heart" to "Easy on the knees when you need it")) }
    Card(m) { Row(Modifier.fillMaxWidth().height(150.dp)) { (when (mode) { Mode.Gym -> listOf("goblet", "pushup", "bridge"); Mode.Yoga -> listOf("ytriangle", "ytree", "ywar1"); Mode.Dance -> listOf("d.dhamaal", "d.garba", "d.thumka") }).forEach { Figure(remember(it) { shown(it) }, Modifier.weight(1f)) } }
        T(title, 24, 750, m = Modifier.padding(top = 10.dp)); T(text, 15, 400, p.ink2, Modifier.padding(top = 6.dp))
        points.forEach { (i, t) -> Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico(i, 20.dp, p.accentText, w = 2.1f); T(t, 14, 550) } }
        Btn("Make my ${mode.label} plan", Modifier.fillMaxWidth().padding(top = 20.dp)) { Nav.open(Page.Setup(mode)) }
        if (now != null) T("Your ${now.label} plan waits while you follow this one. You can switch back whenever you like.", 13, 400, p.ink2, Modifier.padding(top = 12.dp)) } }

/** A plan that waits: take it up again, or do a single session of it in between. */
@Composable
fun Waiting(r: Routine, m: Modifier) { val p = pal; val buzz = rememberBuzz(); val now = Train.plan?.mode?.label ?: ""; val name = r.mode.label
    Card(m) { T("Waiting", 13, 600, p.accentText); T("You follow $now right now", 24, 750); T("One plan at a time keeps a week doable. Switch, and $now waits instead. Nothing gets lost.", 14, 400, p.ink2, Modifier.padding(top = 4.dp))
        Btn("Follow $name now", Modifier.fillMaxWidth().padding(top = 16.dp), r.mode.icon) { val was = Train.plan; val kept = Train.kept; buzz.confirm(); Train.follow(r.mode); Say.it("$name from today. $now waits.", "Undo") { Train.restore(was, kept) } }
        T("Or just do one of these today", 15, 650, m = Modifier.padding(top = 20.dp, bottom = 4.dp)); r.sessions.forEach { s -> Row(Modifier.fillMaxWidth().tap(s.name) { Nav.open(Page.Day(s.id)) }.padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { s.face?.let { Thumb(it) }; Column(Modifier.weight(1f)) { T(s.name, 15, 600, lines = 1); T("${s.count} \u00b7 about ${Train.mins(s)} min", 13, 400, p.ink2, lines = 1) }; Ico("next", 16.dp, p.ink3) } } } }

/** The body has changed since the plan was made, or the plan is older than all this. Nothing changes without asking. */
@Composable
fun Refit(r: Routine, m: Modifier) { val p = pal; val buzz = rememberBuzz(); val fit: Fit = Train.fit(r.level); val why = fit.changed(r.fit); val key = r.mode.name + fit.sign; var no by remember { mutableStateOf(Hub.note("fit.no")) }; if (why == null || no == key) return
    Card(m, fill = p.accentSoft) { T("Fit this plan to you?", 18, 700); T("$why Your days and your goal stay, the sessions are made new.", 14, 400, p.ink2, Modifier.padding(top = 2.dp))
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) { Btn("Not now", Modifier.weight(.6f), fill = p.card, ink = p.ink, tall = false) { Hub.note("fit.no", key); no = key }
            Btn("Fit it to me", Modifier.weight(1f), tall = false) { if (r.fit.isEmpty()) Nav.open(Page.Setup(r.mode)) else { val was = Train.plan; val kept = Train.kept; buzz.confirm(); Train.put(Train.refit(r)); Say.it("New sessions made", "Undo") { Train.restore(was, kept) } } } } } }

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
