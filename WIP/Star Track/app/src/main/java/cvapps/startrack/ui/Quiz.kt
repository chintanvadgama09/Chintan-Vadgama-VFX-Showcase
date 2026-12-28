package cvapps.startrack.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Aim
import cvapps.startrack.data.Care
import cvapps.startrack.data.Dance
import cvapps.startrack.data.Fit
import cvapps.startrack.data.Focus
import cvapps.startrack.data.Gear
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Hurt
import cvapps.startrack.data.Leave
import cvapps.startrack.data.Maker
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Question
import cvapps.startrack.data.Quiz
import cvapps.startrack.data.Routine
import cvapps.startrack.data.Style
import cvapps.startrack.data.Told
import cvapps.startrack.data.Topic
import cvapps.startrack.data.Train
import cvapps.startrack.data.date
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/** What was answered so far. Nothing is kept until the end, so leaving half way changes nothing. */
private class Answers(val mode: Mode, val old: Routine?) { private val me = Hub.profile; private val known = me.told.asked
    var aim by mutableStateOf(old?.aim); var level by mutableIntStateOf(old?.level ?: 0)
    /** Null means not answered yet, and an empty set that nothing is wrong. Ticks from before the app asked how bad it is are kept, and only that is asked. */
    var joints by mutableStateOf(me.cares.keys.filter { it.joint >= 0 }.toSet().takeIf { known || it.isNotEmpty() }); var health by mutableStateOf(me.cares.keys.filter { it.joint < 0 }.toSet().takeIf { known || it.isNotEmpty() })
    var how by mutableStateOf(if (known) me.cares.filterKeys { it.joint >= 0 } else emptyMap()); var still by mutableStateOf(known)
    var kg by mutableStateOf<Float?>(null); private val weighed = Hub.kg() != null
    var gear by mutableStateOf(old?.gear); var styles by mutableStateOf(Style.entries.filter { old != null && (old.styles.isEmpty() || it.code in old.styles) }.toSet())
    var days by mutableStateOf(old?.days); var mins by mutableStateOf(old?.mins)
    var told by mutableStateOf(me.told); var quiet by mutableStateOf(me.told.quiet.takeIf { known }); var focus by mutableStateOf(me.focus); var period by mutableStateOf(me.periodDays.takeIf { known || it }); var remind by mutableStateOf(false)

    /** A joint without an answer counts as injured until it has one. */
    val cares: Map<Care, Hurt> get() = (joints ?: emptySet()).associateWith { how[it] ?: Hurt.Now } + (health ?: emptySet()).associateWith { Hurt.Sore }
    val person get() = Hub.profile.copy(cares = cares, focus = focus, periodDays = period == true, told = told.copy(quiet = quiet == true, asked = true))
    val fit: Fit get() = Train.fit(max(1, level), person, kg)
    val week get() = days ?: fit.start(mode).first; val minutes get() = mins ?: fit.start(mode).second
    private fun healthy() = still || health != null && joints != null && joints!!.all { it in how }
    /** Why there can be no plan of this kind right now. */
    val wait get() = if (healthy()) fit.wait(mode) else null
    val must get() = Quiz.must(mode, joints ?: emptySet(), still, weighed).let { l -> if (wait == null) l else l.take(l.indexOfLast { it.topic == Topic.Health || it.topic == Topic.Still } + 1) }
    val list get() = must + (if (wait != null) emptyList() else Quiz.may(mode, cares, me.male, me.told, me.focus.isNotEmpty(), old != null)) + Question(Topic.End)
    fun has(q: Question) = when (q.topic) { Topic.Aim -> aim != null; Topic.Level -> level > 0; Topic.Joints -> joints != null; Topic.How -> q.care in how; Topic.Health -> health != null; Topic.Gear -> gear != null; Topic.Styles -> styles.isNotEmpty(); Topic.Days -> week != 0
        Topic.Push -> told.push >= 0; Topic.Hold -> told.hold >= 0; Topic.Legs -> told.legs >= 0; Topic.Wind -> told.wind >= 0; Topic.Bend -> told.bend >= 0; Topic.Steady -> told.steady >= 0; Topic.Focus -> focus.isNotEmpty(); Topic.Leave -> told.leave.isNotEmpty(); Topic.Quiet -> quiet != null; Topic.Sleep -> told.sleep >= 0; Topic.Drive -> told.drive >= 0; Topic.Time -> told.time >= 0; Topic.Period -> period != null; else -> true }
    /** Keeps what was said about the body, with or without a plan. */
    fun keep() { kg?.let { Hub.weigh(Hub.now, it) }; Hub.save(person); if (remind && told.time >= 0) Hub.alarm("gym", Hub.Alarm(true, Told.AT[told.time])) }
}

/** One answer, with what it does to the plan. */
@Composable
private fun Opt(label: String, sub: String?, on: Boolean, tag: String? = null, icon: String? = null, onClick: () -> Unit) { val p = pal
    Row(Modifier.fillMaxWidth().tap(label, onClick = onClick).clip(R16).background(if (on) p.accentSoft else p.card).then(if (on) Modifier.border(2.dp, p.accent, R16) else Modifier).defaultMinSize(minHeight = 58.dp).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (icon != null) Ico(icon, 24.dp, if (on) p.accentText else p.ink2)
        Column(Modifier.weight(1f)) { T(label, 16, 650); if (sub != null) T(sub, 13, 400, p.ink2, Modifier.padding(top = 2.dp)) }; if (on) Ico("check", 20.dp, p.accentText, w = 2.6f) else if (tag != null) T(tag, 12, 650, p.accentText) } }

/** The questions before a plan, one on a page. The first ones are needed, the rest can be skipped, and every one of them changes something. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuizPage(mode: Mode) { val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val scope = rememberCoroutineScope(); val notify = rememberNotify(); val a = remember { Answers(mode, Train.of(mode)) }; var at by remember { mutableIntStateOf(0) }; var busy by remember(at) { mutableStateOf(false) }
    val l = a.list; val q = l[at.coerceAtMost(l.lastIndex)]; val must = a.must.size; val end = q.topic == Topic.End; val free = !end && at >= must
    BackHandler(at > 0) { at-- }
    fun next() { at = (at + 1).coerceAtMost(a.list.lastIndex) }
    /** The only answer of a page goes on by itself, after a moment to see what was picked. */
    fun one(f: () -> Unit) { if (busy) return; busy = true; buzz.tick(); f(); scope.launch { delay(240); next() } }
    fun told(f: Told.() -> Told) = one { a.told = a.told.f() }
    fun make() { buzz.confirm(); a.keep(); val old = a.old; val r = Maker.plan(mode, a.aim!!, a.minutes, a.week, a.gear ?: emptySet(), Style.entries.filter { it in a.styles }.joinToString("") { it.code.toString() }, Hub.now, System.nanoTime(), a.fit); close(); take(if (old != null) r.copy(off = old.off) else r, old, "New sessions made") }
    fun other(m: Mode) { a.keep(); close(); Nav.open(Page.Quiz(m)) }

    @Composable fun head(t: String, s: String? = null) { T(t, 28, 750, m = Modifier.padding(top = 10.dp), lh = 1.15f); if (s != null) T(s, 15, 400, p.ink2, Modifier.padding(top = 2.dp)); Spacer(Modifier.height(8.dp)) }
    @Composable fun face(id: String) = Moves.of(id)?.let { Box(Modifier.fillMaxWidth().height(showHeight(.25f, 160, 240)).clip(R24).background(p.card)) { Demo(it) } }
    /** Questions with one short answer: the labels, and what each does. */
    @Composable fun few(labels: List<String>, subs: List<String>, now: Int, set: Told.(Int) -> Told) = labels.forEachIndexed { i, t -> Opt(t, subs[i], now == i) { told { set(i) } } }

    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { IcoBtn(if (at == 0) "x" else "back", if (at == 0) "Close" else "Question before") { if (at == 0) close() else at-- }
            Meter((at + 1f) / l.size, p.accent, Modifier.weight(1f), h = 6.dp); if (free) SoftBtn("Skip the rest") { at = a.list.lastIndex } else if (!end) T("${at + 1} of $must", 13, 600, p.ink2, Modifier.padding(end = 8.dp)) }
        AnimatedContent(at to q, Modifier.weight(1f).fillMaxWidth(), transitionSpec = { val s = if (targetState.first >= initialState.first) 1 else -1; (slideInHorizontally(snappy()) { it / 3 * s } + fadeIn()) togetherWith (slideOutHorizontally(snappy()) { -it / 3 * s } + fadeOut()) }, label = "question") { (_, x) ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) { when (x.topic) {
                Topic.Aim -> { head("What do you want from ${when (mode) { Mode.Gym -> "the gym"; Mode.Yoga -> "yoga"; Mode.Dance -> "dancing" }}?", if (a.old == null) "A few short questions make your plan. After them come some you can skip, and each one you answer makes it fit you better." else "Change what is different now. The rest stays as you said before."); val best = a.fit.aims[mode]
                    Aim.of(mode).filter { a.fit.suits(it) }.forEach { o -> Opt(o.label, o.sub, a.aim == o, if (o == best) "Suggested" else null) { one { a.aim = o } } } }
                Topic.Level -> { head("How used to it are you?", "Be honest: too easy gets harder by itself within days, too hard hurts."); listOf("New, or back after a long break" to "Easy ones first, learned step by step", "On and off for some months" to "Medium ones, and steady progress", "Regular for a year or more" to "Harder ones and more of them").forEachIndexed { i, (t, s) -> Opt(t, s, a.level == i + 1) { one { a.level = i + 1 } } } }
                Topic.Joints -> { head("Does anything hurt?", "What loads it stays out of the whole plan. This syncs to your own account only, and friends never see it."); Opt("Nothing hurts", null, a.joints?.isEmpty() == true, icon = "check") { one { a.joints = emptySet() } }
                    T("Or tick everything that does", 14, 600, p.ink2, Modifier.padding(top = 8.dp)); Care.joints.chunked(2).forEach { r -> Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { r.forEach { c -> val on = a.joints?.contains(c) == true; Tile(c.label, on, fill = p.card) { buzz.tick(); a.joints = (a.joints ?: emptySet()).let { if (on) it - c else it + c }.ifEmpty { null } } } } } }
                Topic.How -> { val c = x.care!!; head("How is your ${c.label.lowercase()} right now?"); Hurt.entries.forEach { h -> Opt(h.label, c.note(h).replaceFirstChar { it.uppercase() }, a.how[c] == h) { one { a.how = a.how + (c to h) } } }; T("If it is swollen, locks or gives way, let a doctor look at it before you train.", 13, 400, p.ink3, Modifier.padding(top = 6.dp)) }
                Topic.Health -> { head("Do any of these fit you?", "Each one makes the plan safer in its own way."); Opt("None of these", null, a.health?.isEmpty() == true, icon = "check") { one { a.health = emptySet() } }
                    Care.health.forEach { c -> val on = a.health?.contains(c) == true; Opt(c.label, if (on) c.note(Hurt.Sore).replaceFirstChar { it.uppercase() } else null, on) { buzz.tick(); a.health = (a.health ?: emptySet()).let { if (on) it - c else it + c }.ifEmpty { null } } } }
                Topic.Still -> { head("Is this still right?", "What you said about your body the last time."); Card(Modifier.fillMaxWidth()) { if (a.cares.isEmpty()) T("Nothing hurts, and no conditions.", 16, 600) else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { a.cares.forEach { (c, h) -> Column { T(c.say(h), 16, 650); T(c.note(h).replaceFirstChar { it.uppercase() }, 13, 400, p.ink2) } } } }
                    Spacer(Modifier.height(4.dp)); Opt("Yes, still right", null, false, icon = "check") { one { } }; Opt("Something changed", null, false, icon = "edit") { buzz.tick(); a.still = false } }
                Topic.Weight -> { head("How much do you weigh?", "Your first weights are worked out from it. A guess is fine."); Card(Modifier.fillMaxWidth()) { val v = a.kg ?: 65f; Amount("%.1f".format(v), "kg", 52, 750, m = Modifier.align(Alignment.CenterHorizontally)); Dial(65f, 25f, 220f, .1f, 10, Modifier.padding(top = 10.dp)) { a.kg = it } } }
                Topic.Gear -> { head("What can you train with?", "At home or at your gym. Every exercise is picked to suit it."); Opt("Nothing, just me", "Your own weight, a wall and a chair", a.gear?.isEmpty() == true) { one { a.gear = emptySet() } }; Opt("A full gym", "Everything below", a.gear == FULL) { buzz.tick(); a.gear = FULL }
                    T("Or tick what you have", 14, 600, p.ink2, Modifier.padding(top = 8.dp)); Gear.entries.chunked(3).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEach { g -> val on = a.gear?.contains(g) == true; Tile(g.label, on, icon = g.icon, fill = p.card) { buzz.tick(); a.gear = (a.gear ?: emptySet()).let { if (on) it - g else it + g }.ifEmpty { null } } }; repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } } }
                Topic.Styles -> { head("What do you like to dance?", "Tick as many as you like. Each day belongs to one of them."); Style.entries.forEach { s -> val on = s in a.styles; Opt(s.label, remember(s) { Dance.all.filter { Dance.rhythm(it.id).style == s.code && it.level == 1 }.take(3).joinToString(", ") { it.name } }, on) { buzz.tick(); a.styles = if (on) a.styles - s else a.styles + s } } }
                Topic.Days -> { head("When can you train?", "Start small: the plan you keep up is the one that works."); Card(Modifier.fillMaxWidth()) { WeekPick(mode, a.week, a.minutes, { a.days = it }) { a.mins = it } } }

                Topic.Push -> { head("How many push-ups can you do in a row?", "On your toes, chest close to the floor. A guess is fine."); face("pushup"); few(Told.PUSH, listOf("You start at a wall or a table", "You start on your knees", "A few from the floor at a time", "The harder kinds are in"), a.told.push) { copy(push = it) } }
                Topic.Hold -> { head("How long can you hold a plank?", "On your forearms, back straight, still breathing."); face("plank"); few(Told.HOLD, listOf("15 seconds to begin with", "25 seconds to begin with", "40 seconds, and side planks", "A minute, and harder core work"), a.told.hold) { copy(hold = it) } }
                Topic.Legs -> { head("How many squats can you do in a row?", "Without holding on to anything."); face("squat"); few(Told.LEGS, listOf("You start by standing up from a chair", "Squats and lunges in steady sets", "The harder leg work is in"), a.told.legs) { copy(legs = it) } }
                Topic.Wind -> { head("Three flights of stairs. How are you at the top?"); few(Told.WIND, if (mode == Mode.Dance) listOf("Slower songs until that feels easier", "Songs at a normal speed", "Nothing is held back") else listOf("Longer rests and easy cardio", "Normal rests", "Harder cardio"), a.told.wind) { copy(wind = it) } }
                Topic.Bend -> { head("Legs straight, how far down do your hands reach?", "Warm or cold, just as you are now."); face("y.hasta"); few(Told.BEND, listOf("Soft knees in every forward bend", "Forward bends step by step", "The deeper bends are in"), a.told.bend) { copy(bend = it) } }
                Topic.Steady -> { head("How long can you stand on one leg?", "Next to a wall, so you can catch yourself."); face("y.ekapada"); few(Told.STEADY, listOf("Balance poses with a wall to hold", "Easy balances on your own", "The harder balances are in"), a.told.steady) { copy(steady = it) } }
                Topic.Focus -> { head("Want more of something?", "It gets extra time in every session."); Pills(Focus.entries, a.focus, { it.label }, fill = p.card) { a.focus = it } }
                Topic.Leave -> { head("Anything you never want to see?", "It stays out, whatever the goal."); Pills(Leave.of(mode), a.told.leave, { it.label }, fill = p.card) { a.told = a.told.copy(leave = it) } }
                Topic.Quiet -> { head("Does it have to be quiet?"); Opt("Yes, somebody lives below me", "No jumps and no stomping", a.quiet == true) { one { a.quiet = true } }; Opt("No, a bit of noise is fine", "Jumps are in when they suit you", a.quiet == false) { one { a.quiet = false } } }
                Topic.Sleep -> { head("How do you sleep these days?", "Muscles grow at night, not while you train."); few(Told.SLEEP, listOf("Longer rests and a little less work for now", "The normal amount", "The normal amount, you recover well"), a.told.sleep) { copy(sleep = it) } }
                Topic.Drive -> { head("How hard may it push you?"); few(Told.DRIVE, if (mode == Mode.Dance) listOf("Easy going, with time to breathe", "In between", "Faster songs") else listOf("Longer rests, and always something left", "In between", "Shorter rests, so more fits in"), a.told.drive) { copy(drive = it) } }
                // The reminder needs a time first, so this page waits for Continue.
                Topic.Time -> { head("When will you mostly train?"); Told.TIME.forEachIndexed { i, t -> Opt(t, if (i == 0 && mode != Mode.Dance) "A longer warm-up, bodies are stiff early" else null, a.told.time == i) { buzz.tick(); a.told = a.told.copy(time = i) } }
                    if (a.told.time >= 0) Row(Modifier.padding(top = 6.dp).fillMaxWidth().clip(R16).background(p.card).padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico("bell", 22.dp, p.ink2); Column(Modifier.weight(1f)) { T("Remind me at ${clock(Told.AT[a.told.time])}", 16, 650); T("On training days only", 13, 400, p.ink2) }; Switch(a.remind) { on -> if (on) notify { a.remind = true } else a.remind = false } } }
                Topic.Period -> { head("Softer sessions on period days?", "When you use one is not written down anywhere."); Opt("Yes, offer them", "One tap makes the session of that day lighter", a.period == true) { one { a.period = true } }; Opt("No, thanks", null, a.period == false) { one { a.period = false } } }
                Topic.End -> { val wait = a.wait; if (wait != null) { head("Not yet"); Card(Modifier.fillMaxWidth(), fill = p.accentSoft) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Ico("shield", 22.dp, p.accentText, w = 2.1f); T(wait, 16, 500, m = Modifier.weight(1f)) } }; Spacer(Modifier.height(4.dp))
                        Mode.entries.filter { it != mode && a.fit.wait(it) == null }.forEach { m -> Opt("Make a ${m.label} plan instead", if (Train.of(m) != null) "You have one, this changes it" else "It works around what hurts", false, icon = m.icon) { other(m) } } }
                    else { val f = a.fit; head("Made for you", "${f.age} years, ${f.cm.roundToInt()} cm, ${f1(f.kg)} kg. ${a.aim?.label ?: ""}, ${Integer.bitCount(a.week)} ${if (Integer.bitCount(a.week) == 1) "day" else "days"} a week, ${a.minutes} minutes."); Card(Modifier.fillMaxWidth()) { Reasons(f.why(mode)) }
                        T("General advice, not medical advice. Pregnant, or living with a heart, joint or back problem? Ask your doctor first. Stop if something hurts.", 12, 400, p.ink3, Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) } }
            } } }
        val done = a.has(q); val skip = free && !done
        Btn(when { end && a.wait != null -> "Save and close"; end && a.old != null -> "Make new sessions"; end -> "Make my ${mode.label} plan"; skip -> "Skip this one"; else -> "Continue" }, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), fill = if (skip) p.card else p.accent, ink = if (skip) p.ink else p.accentInk, enabled = done || free) { if (busy) return@Btn; if (!end) { buzz.tick(); if (q.topic == Topic.Weight && a.kg == null) a.kg = 65f; next() } else if (a.wait != null) { a.keep(); close(); Say.it("Saved. Come back when it has healed.") } else make() }
    } }
