package cvapps.startrack.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Fast
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Routine
import cvapps.startrack.data.Train
import cvapps.startrack.ui.Btn
import cvapps.startrack.ui.Card
import cvapps.startrack.ui.Ico
import cvapps.startrack.ui.Nav
import cvapps.startrack.ui.R16
import cvapps.startrack.ui.Say
import cvapps.startrack.ui.SoftBtn
import cvapps.startrack.ui.T
import cvapps.startrack.ui.Tab
import cvapps.startrack.ui.f0
import cvapps.startrack.ui.f1
import cvapps.startrack.ui.pal
import cvapps.startrack.ui.rememberBuzz
import cvapps.startrack.ui.tap

// What other pages of the app say because of this section. While it is locked they only say that something is different, never what. Men never see any of it.

private val carry get() = if (Hub.profile.male) null else Her.carry
/** Why there is no fasting for now, or null. */
fun noFast(): String? = Fast.off(carry)

/** What the profile says about it under "Health and training", or null. */
fun careWord(): String? { val c = carry ?: return null; return when { !Gentle.on(c) -> null; c.hush -> "Gentler for now"; c.pregnant -> "Pregnancy, week ${c.week}"; else -> "The weeks after a birth" } }

/** One quiet line on Home, if she wants it: the day of the cycle and what comes next. Never while the section is locked. */
fun onHome() = Her.used && Her.own.home && !Her.own.lock
@Composable
fun HomeLine(m: Modifier) { val p = pal; val h = hue; val s = Her.story; val now = Hub.now; val b = Her.bump; val since = Her.since
    val (icon, title, text) = when { b != null -> Triple("baby", "Week ${b.week(now)}", (b.due - now).let { if (it > 0) "${days(it)} until ${dayMonth(b.due)}" else "Any day now" }); since != null -> Triple("heart", old(now - since, now), "since the birth")
        s.on != null -> Triple("drop", "Day ${now - s.on!!.start + 1} of your period", "How are you today?"); s.day == null || s.anyDay || s.setup.guard.stops -> Triple("cycle", "How are you today?", "Mood, signs and notes")
        else -> Triple("cycle", "Cycle day ${s.day}", s.next?.let { n -> if (s.late > 0) "Period ${days(s.late)} late" else "Period ${span(n.from, n.to).let { if (n.from <= now) "likely now" else "around ${dayMonth(n.start)}" }}" } ?: "") }
    Card(m, PaddingValues(horizontal = 16.dp, vertical = 14.dp), onClick = { Nav.go(Tab.Cycle) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Badge(icon, if (icon == "cycle") h.late else h.period, 42.dp)
        Column(Modifier.weight(1f)) { T(title, 16, 650, lines = 2); if (text.isNotEmpty()) T(text, 13, 400, p.ink2, lines = 2) }; Ico("next", 16.dp, p.ink3) } } }

// ── workouts ──
/** A word above today's workout while she bleeds, if she asked for softer days. */
fun softToday(): String? { if (!Her.used || !Hub.profile.periodDays || Her.bump != null) return null; val on = Her.story.on ?: return null; return if (Her.own.lock) "A softer version is ready for today." else "Day ${Hub.now - on.start + 1} of your period. A softer version is ready." }
@Composable
fun SoftStrip(text: String, m: Modifier, onClick: () -> Unit) { val p = pal
    Row(m.fillMaxWidth().clip(R16).background(p.accentSoft).padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico(if (Her.own.lock) "leaf" else "drop", 20.dp, p.accentText, w = 2.1f); T(text, 14, 550, m = Modifier.weight(1f)); Btn("Softer", tall = false, onClick = onClick) } }

/** What the plan of today says about a pregnancy or a birth, before anything else. False when there is nothing to say. */
@Composable
fun planWord(r: Routine, m: Modifier): Boolean { val p = pal; val buzz = rememberBuzz(); val c = carry; val wait = Gentle.wait(c, r.mode)
    if (wait != null) { Card(m, fill = p.accentSoft) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Ico("heart", 22.dp, p.accentText, w = 2.1f); Column(Modifier.weight(1f)) { T(if (c!!.hush) "Your plan rests for now" else "Time to heal", 18, 700); T(if (c.hush) "${r.mode.label} is back around ${mid(Hub.now + Gentle.REST - (c.days ?: 0))}." else "$wait That is around ${mid(Hub.now + Gentle.REST - (c.days ?: 0))}.", 14, 400, p.ink2, Modifier.padding(top = 2.dp)) } }
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) { SoftFill("Breathe", Modifier.weight(.8f)) { go(At.Pace(Pace.Breathe)) }; Btn("Pelvic floor", Modifier.weight(1f), "move", tall = false) { go(At.Pace(Pace.Floor)) } } }; return true }
    if (Her.own.news && Gentle.on(c)) { val (t, s) = when { c!!.hush -> "Your plan is gentler for now" to "Easier exercises, longer rests and lighter weights. Your days stayed as they were."
            !c.pregnant -> "Your plan begins gently" to "No jumps, planks or sit-ups until twelve weeks after the birth. Your belly and your pelvic floor get strong first."
            c.week!! < Gentle.FLAT -> "Your plan fits a pregnancy now" to "No jumps, nothing on your belly, no deep twists, lighter weights and longer rests. Your days stayed as they were."
            else -> "Week ${c.week}: your plan moved with you" to "From now on nothing flat on your back, and nothing that needs perfect balance. What did not suit any more was swapped." }
        Card(m, fill = p.accentSoft) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Ico(if (c!!.hush) "leaf" else if (c.pregnant) "baby" else "heart", 22.dp, p.accentText, w = 2.1f); Column(Modifier.weight(1f)) { T(t, 18, 700); T(s + if (c.pregnant && !c.hush) " Ask your doctor before you go on training." else "", 14, 400, p.ink2, Modifier.padding(top = 2.dp)) } }
            Btn("Got it", Modifier.fillMaxWidth().padding(top = 14.dp), tall = false) { buzz.tick(); Her.set(Her.own.copy(news = false)) } }; return true }
    if (Train.again) { Card(m, fill = p.accentSoft) { T("Ready for more again?", 18, 700); T(if (Train.before) "Your plan was made for a gentler time. It can go back to your old goal, with new sessions. Your days stay." else "Your plan was made for a gentler time. All exercises are open to you again, and new sessions can use them. Your days stay.", 14, 400, p.ink2, Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(10.dp)) { SoftFill("Keep it gentle", Modifier.weight(1f)) { buzz.tick(); Train.renew(false) }; Btn("Yes", Modifier.weight(1f), tall = false) { buzz.confirm(); Train.renew(true); Say.it("New sessions made") } } }; return true }
    return false }
@Composable private fun SoftFill(label: String, m: Modifier, f: () -> Unit) = Btn(label, m, fill = pal.card, ink = pal.ink, tall = false, onClick = f)

/** On Home, in place of a workout that waits. */
@Composable
fun RestCard(mode: Mode, m: Modifier) { val p = pal; val c = carry ?: return
    Card(m, PaddingValues(16.dp), onClick = { Nav.go(Tab.Train) }) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Badge("heart", hue.early, 46.dp)
        Column(Modifier.weight(1f)) { T(if (c.hush) "Your plan rests" else "Time to heal", 16, 650, lines = 2); T("${mode.label} is back around ${mid(Hub.now + Gentle.REST - (c.days ?: 0))}", 13, 400, p.ink2, lines = 2) }; Ico("next", 18.dp, p.ink3) } } }

// ── weight and food ──
/** What the scale means in a pregnancy or soon after a birth, where the BMI says nothing. One short line, or null. */
fun scaleLine(kg: Float): String? { val c = carry ?: return null; if (!c.pregnant) return if ((c.days ?: 999) < Gentle.FRESH) "Give it time" else null
    val more = Her.before()?.let { kg - it }?.takeIf { kotlin.math.abs(it) >= .05f }?.let { "${signed(it)} kg since the start" }; return if (c.hush) more ?: "Weighed in" else listOfNotNull("Week ${c.week}", more).joinToString(", ") }
/** The same with more room, in place of the BMI in the sheet for weighing in. */
@Composable
fun ScaleCard(kg: Float, m: Modifier): Boolean { val p = pal; val c = carry ?: return false; val start = Her.before()
    if (!c.pregnant && (c.days ?: 999) >= Gentle.FRESH) return false
    Card(m, PaddingValues(16.dp), p.sunk) { if (c.pregnant && start != null) { val d = kg - start; val r = Grow.gain(cvapps.startrack.data.Bmi.of(start, Hub.profile.cm), c.week!!, c.twins); T("${signed(d)} kg", 18, 700)
            T(if (c.hush) "Since you started. The BMI says nothing for now." else "Since the start. By week ${c.week}, ${f1(r.start)} to ${f1(r.endInclusive)} kg is usual. The BMI says nothing during a pregnancy.", 13, 400, p.ink2, Modifier.padding(top = 2.dp)) }
        else { T(if (c.hush) "Only the number for now" else if (c.pregnant) "Your weight goes up now, and it should" else "Give your body time", 18, 700); T(if (c.hush) "The BMI says nothing at the moment." else if (c.pregnant) "The BMI says nothing during a pregnancy." else "It took nine months to change. Most of the weight goes by itself within half a year, with normal meals and walks.", 13, 400, p.ink2, Modifier.padding(top = 2.dp)) } }
    return true }

/** Under "Goal and calories": why there is more to eat now, and why losing weight waits. */
@Composable
fun FoodNote(m: Modifier) { val p = pal; val c = carry ?: return; if (!c.gentle) return
    val more = if (c.kcal > 0) " ${f0(c.kcal.toFloat())} kcal and ${c.protein} g of protein a day are added" else ""
    val t = when { c.hush -> "Losing weight waits for now." + if (more.isEmpty()) "" else "$more, because you need them."; c.pregnant -> "Losing weight waits until after the pregnancy." + if (more.isEmpty()) " From week 14 on, ${if (c.twins) 600 else 350} kcal a day are added for the baby." else "$more for the ${if (c.twins) "babies" else "baby"}."
        c.feeds -> "Losing weight waits while you breastfeed.$more for the milk."; else -> "Losing weight waits until twelve weeks after the birth." }
    Row(m.fillMaxWidth().clip(R16).background(p.accentSoft).padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico(if (c.hush) "leaf" else if (c.pregnant) "baby" else "heart", 20.dp, p.accentText, w = 2.1f); T(t, 14, 500, m = Modifier.weight(1f)) } }
