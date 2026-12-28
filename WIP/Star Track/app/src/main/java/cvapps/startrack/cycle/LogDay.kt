package cvapps.startrack.cycle

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.ui.*
import kotlinx.coroutines.delay

internal val ENERGY = listOf("", "Little energy", "Some energy", "Full of energy")
internal val SLEEP = listOf("", "Slept badly", "Slept okay", "Slept well")

/** A sign with its strength. Every tap is one step: mild, medium, strong, and gone again. */
@Composable
internal fun SignChip(code: String, v: Int, m: Modifier = Modifier, onLong: (() -> Unit)? = null, onSet: (Int) -> Unit) { val p = pal; val t = hue.late; val buzz = rememberBuzz(); val k by animateFloatAsState(v.toFloat(), snappy(), label = "sign"); val bg by animateColorAsState(if (v == 0) p.sunk else if (v == 3) t.c else t.soft, tween(160), label = "signBg"); val ink = if (v == 0) p.ink else if (v == 3) t.ink else t.text
    Row(m.tap(if (v == 3) "Take away" else STRENGTH[v + 1], onLong = onLong) { buzz.tick(); onSet((v + 1) % 4) }.semantics { stateDescription = if (v == 0) "Not noted" else STRENGTH[v] }.clip(CircleShape).background(bg).height(42.dp).padding(start = 15.dp, end = if (v == 0) 15.dp else 11.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(Sign.label(code), 14, 600, ink, lines = 1)
        // Three bars that fill up like the signal of a phone.
        if (v > 0) Spacer(Modifier.size(17.dp, 14.dp).drawBehind { val w = 4.dp.toPx(); val gap = 2.5f.dp.toPx(); for (i in 0..2) { val h = size.height * (.45f + .275f * i); drawRoundRect(ink, Offset(i * (w + gap), size.height - h), Size(w, h), CornerRadius(w / 2), alpha = if (k > i + .5f) 1f else .28f) } }) } }

/** Two or three choices in a row, of which none has to be picked. A second tap takes it back. */
@Composable
internal fun Few(options: List<String>, at: Int, tone: Tone, m: Modifier = Modifier, onSet: (Int) -> Unit) { val p = pal; val buzz = rememberBuzz()
    Row(m.fillMaxWidth(), Arrangement.spacedBy(8.dp)) { options.forEachIndexed { i, o -> val on = at == i + 1; Box(Modifier.weight(1f).tap(o) { buzz.tick(); onSet(if (on) 0 else i + 1) }.semantics { selected = on }.clip(R16).background(if (on) tone.c else p.sunk).height(46.dp).padding(horizontal = 6.dp), Alignment.Center) { Fit(o, 14, 600, if (on) tone.ink else p.ink, align = TextAlign.Center) } } } }

/** Text over several lines, saved while it is written. */
@Composable
internal fun Lines(v: String, hint: String, m: Modifier = Modifier, min: Dp = 110.dp, fill: Color = pal.sunk, onV: (String) -> Unit) { val p = pal
    BasicTextField(v, { onV(it.take(DayLog.NOTE)) }, m.fillMaxWidth().clip(R16).background(fill).padding(16.dp).defaultMinSize(minHeight = min), textStyle = style(16, 450, p.ink, lh = 1.45f), cursorBrush = SolidColor(p.accentText), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)) { inner -> Box { if (v.isEmpty()) T(hint, 16, 400, p.ink3, lh = 1.45f); inner() } } }
/** The journal of one day while it is being written. It is saved a moment after the last letter, and when the page goes away. */
internal class Draft(private val d: Int, was: String) { var text by mutableStateOf(was); fun save() { val l = Her.day(d); if (l.note != text) Her.put(d, l.copy(note = text)) } }
@Composable internal fun rememberDraft(d: Int): Draft { val x = remember(d) { Draft(d, Her.day(d).note) }; LaunchedEffect(x, x.text) { delay(450); x.save() }; DisposableEffect(x) { onDispose { x.save() } }; return x }

@Composable
internal fun DayPage(d0: Int) { val p = pal; val h = hue; val now = Hub.now; var d by remember { mutableIntStateOf(d0.coerceAtMost(now)) }; val l = Her.day(d); val buzz = rememberBuzz(); val close = LocalClose.current; val s = Her.story; val setup = Her.setup; val adult = !Her.teen; val way = setup.way; val bump = way == Way.Bump
    var begun by remember(d) { mutableStateOf<(() -> Unit)?>(null) }; var all by remember { mutableStateOf(false) }; val draft = rememberDraft(d); fun put(x: DayLog) = Her.put(d, x)
    Leaf(dayName(d), { IcoBtn("back", "The day before", size = 40.dp) { buzz.tick(); d-- }; IcoBtn("next", "The day after", size = 40.dp, ink = if (d < now) p.ink else p.line) { if (d < now) { buzz.tick(); d++ } } }, foot = { Btn("Done", Modifier.fillMaxWidth(), "check") { draft.save(); buzz.confirm(); close() } }) {
        item("where") { val k = s.dayOf(d); val b = Her.bump; T(if (b != null) "Week ${b.week(d)} + ${b.age(d) % 7}. Everything is saved as you tap." else (if (k != null) "Day $k${s.phase(d)?.let { ", " + it.label.lowercase() } ?: ""}. " else "") + "Everything is saved as you tap.", 14, 400, p.ink2, Modifier.padding(horizontal = 6.dp)) }

        item("bleed") { Card(Modifier.fillMaxWidth().animateContentSize(snappy())) { Cap("drop", if (bump) "Any bleeding?" else "Bleeding", h.period)
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.SpaceBetween) { Bleed.entries.forEach { b -> val on = l.bleed == b
                Column(Modifier.weight(1f).tap(b.label, deep = true) { buzz.tick(); if (on) { begun?.invoke(); begun = null; Her.bleed(d, null) } else Her.bleed(d, b)?.let { begun = it } }.semantics { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.size(58.dp).background(if (on) h.period.c else p.sunk, CircleShape), Alignment.Center) { Drop(b, 30.dp, if (on) h.period.ink else h.period.text) }; Fit(b.label, 13, if (on) 700 else 500, if (on) p.ink else p.ink2, Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp)) } } }
            l.bleed?.let { T(it.sub + ".", 13, 400, p.ink2, Modifier.padding(top = 10.dp)) }
            if (bump && l.bleed != null) T("Tell your doctor or hospital about it today, even if it is little.", 14, 600, p.warnText, Modifier.padding(top = 6.dp))
            if (begun != null) Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(R16).background(h.period.soft).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T("A period begins here in your calendar.", 14, 550, h.period.text, Modifier.weight(1f)); SoftFill("It is not one") { begun?.invoke(); begun = null } } } }

        item("mood") { Card(Modifier.fillMaxWidth()) { Cap("mood", "Mood"); Faces(l.mood, Modifier.padding(top = 12.dp)) { v -> buzz.tick(); put(l.copy(mood = if (l.mood == v) 0 else v)) }
            for (good in listOf(true, false)) FlowRow(Modifier.padding(top = if (good) 16.dp else 8.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { Feel.entries.filter { it.good == good }.forEach { f -> val on = f in l.feels; Chip(f.label, on, fill = p.sunk) { buzz.tick(); put(l.copy(feels = if (on) l.feels - f else l.feels + f)) } } } } }

        item("signs") { val first = remember(d, way, setup.own) { (Her.day(d).signs.keys + setup.own + Sign.first(way).map { it.code } + Her.patterns.traces.take(8).map { it.code }).distinct().filter { c -> adult || Sign.of(c)?.adult != true } }
            Card(Modifier.fillMaxWidth().animateContentSize(snappy())) { Cap("pattern", "What do you notice?", h.late) { More(if (all) "Fewer" else "All") { all = !all } }; T("Tap once for mild, again for medium and strong.", 13, 400, p.ink2, Modifier.padding(top = 2.dp))
                @Composable fun chips(l2: List<String>) = FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { l2.forEach { c -> SignChip(c, l.signs[c] ?: 0, onLong = if (c in setup.own) ({ Say.it("Remove \u201c${Sign.label(c)}\u201d from your list?", "Remove") { Her.set(Her.setup.copy(own = Her.setup.own - c)) } }) else null) { put(Her.day(d).with(c, it)) } } }
                if (!all) chips(first) else { About.entries.forEach { a -> T(a.label, 13, 650, p.ink2, Modifier.padding(top = 18.dp)); chips(Sign.entries.filter { it.about == a && (adult || !it.adult) }.map { it.code }) }
                    if (setup.own.isNotEmpty()) { T("Your own", 13, 650, p.ink2, Modifier.padding(top = 18.dp)); chips(setup.own) } }
                Own(Modifier.padding(top = 14.dp)) { name -> val c = Sign.own(name); val known = Sign.entries.firstOrNull { it.label.equals(name.trim(), true) }; if (known != null) put(Her.day(d).with(known.code, 1)) else { if (c !in setup.own) Her.set(Her.setup.copy(own = (Her.setup.own + c).take(20))); put(Her.day(d).with(c, 1)) } } } }

        item("rest") { Card(Modifier.fillMaxWidth()) { Cap("bolt", "Energy"); Few(listOf("Little", "Some", "A lot"), l.energy, h.early, Modifier.padding(top = 10.dp)) { put(l.copy(energy = it)) }; Cap("bed", "Sleep last night", m = Modifier.padding(top = 18.dp)); Few(listOf("Bad", "Okay", "Good"), l.sleep, h.early, Modifier.padding(top = 10.dp)) { put(l.copy(sleep = it)) } } }

        if (Her.tablets.any { it.due(d) }) item("tablets") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp)) { Cap("pill", "Tablets") { More("Change") { go(At.Tablets()) } }; Her.tablets.filter { it.due(d) }.forEach { TabletRow(it, d) } } }

        if (adult && !bump) item("fertile") { FertileSigns(d, l, setup) }

        item("note") { Card(Modifier.fillMaxWidth()) { Cap("note", "Journal", h.early); Lines(draft.text, if (bump) "What moved today, questions for the doctor, a letter to the baby\u2026" else "How was the day? What helped, what did not?", Modifier.padding(top = 12.dp)) { draft.text = it }
            T("Only on this phone" + (if (HerSync.on) ", and locked in your own account" else "") + ".", 12, 400, p.ink3, Modifier.padding(top = 8.dp, start = 4.dp)) } }
    }
}

@Composable
private fun Own(m: Modifier, onAdd: (String) -> Unit) { var on by remember { mutableStateOf(false) }; var t by remember { mutableStateOf("") }; fun add() { if (t.trim().length >= 2) onAdd(t); t = ""; on = false }
    if (!on) Row(m.tap("Add your own") { on = true }.padding(vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ico("plus", 16.dp, pal.accentText, w = 2.4f); T("Add your own", 14, 600, pal.accentText) }
    else { val fr = remember { androidx.compose.ui.focus.FocusRequester() }; LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }; Row(m, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Field(t, { t = it.take(28) }, "For example Leg pain", Modifier.weight(1f), focus = fr, onDone = { add() }); IcoBtn("check", "Add", size = 52.dp, fill = hue.late.c, ink = hue.late.ink) { add() } } } }

/** Temperature, fluid and tests: what shows that an egg is on its way, or has been. */
@Composable
private fun FertileSigns(d: Int, l: DayLog, setup: Setup) { val p = pal; val h = hue; val buzz = rememberBuzz(); val on = setup.signs || setup.way == Way.Baby; var temp by remember(d) { mutableStateOf(if (l.temp > 0) "%.2f".format(java.util.Locale.ENGLISH, l.temp).trimEnd('0').trimEnd('.') else "") }
    fun put(x: DayLog) = Her.put(d, x)
    Card(Modifier.fillMaxWidth().animateContentSize(snappy())) { Cap("egg", "Fertility signs", h.egg) { if (setup.way != Way.Baby) Switch(on) { Her.set(Her.setup.copy(signs = it)) } else More("How it works") { open("ovsigns") } }
        if (!on) T("Temperature, fluid and tests. With them the day of the egg is seen, not only counted.", 13, 400, p.ink2, Modifier.padding(top = 2.dp, end = 60.dp))
        else { T("Temperature right after waking", 14, 600, m = Modifier.padding(top = 14.dp, bottom = 8.dp)); val bad = temp.isNotEmpty() && temp.toFloatOrNull()?.let { it in 34f..42f } != true
            Field(temp, { temp = it; val v = it.toFloatOrNull(); if (it.isEmpty()) put(Her.day(d).copy(temp = 0f)) else if (v != null && v in 34f..42f) put(Her.day(d).copy(temp = v)) }, "For example 36.45", Modifier.fillMaxWidth(), number = true, icon = "thermo", unit = "\u00b0C"); if (bad && temp.length >= 2) T("Between 34 and 42 degrees Celsius.", 13, 500, p.warnText, Modifier.padding(top = 6.dp, start = 4.dp))
            T("Fluid", 14, 600, m = Modifier.padding(top = 16.dp, bottom = 8.dp)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Mucus.entries.forEach { x -> val me = l.mucus == x; Chip(x.label, me, fill = p.sunk) { buzz.tick(); put(l.copy(mucus = if (me) null else x)) } } }; l.mucus?.let { T(it.sub + (if (it == Mucus.Egg) ". The most fertile kind." else "."), 13, 400, p.ink2, Modifier.padding(top = 8.dp, start = 4.dp)) }
            T("Ovulation test", 14, 600, m = Modifier.padding(top = 16.dp, bottom = 8.dp)); Few(listOf("Negative", "Positive"), l.lh, h.egg) { put(l.copy(lh = it)) }
            T("Sex", 14, 600, m = Modifier.padding(top = 16.dp, bottom = 8.dp)); Few(listOf("Protected", "Unprotected"), l.sex, h.egg) { put(l.copy(sex = it)) } }
        T("Pregnancy test", 14, 600, m = Modifier.padding(top = 16.dp, bottom = 8.dp)); Few(listOf("Negative", "Positive"), l.test, h.egg) { put(l.copy(test = it)) }
        if (l.test == 2) Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(R16).background(h.egg.soft).padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T("Would you like to follow the pregnancy here?", 14, 550, h.egg.text, Modifier.weight(1f)); SoftFill("Yes") { go(At.Start(Way.Bump)) } } } }

/** One tablet with its tick for a day. */
@Composable
internal fun TabletRow(t: Tablet, d: Int) { val p = pal; val h = hue; val buzz = rememberBuzz(); val l = Her.day(d); val on = t.id in l.took
    Row(Modifier.fillMaxWidth().tap(if (on) "Not taken" else "Taken") { if (on) buzz.tick() else buzz.confirm(); Her.put(d, l.copy(took = if (on) l.took - t.id else l.took + t.id)) }.semantics { selected = on }.padding(vertical = 9.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(30.dp).background(if (on) h.early.c else p.sunk, CircleShape), Alignment.Center) { if (on) Ico("check", 17.dp, h.early.ink, w = 2.6f) }
        Column(Modifier.weight(1f)) { T(t.name, 15, 600, if (on) p.ink2 else p.ink, lines = 2); T((if (t.on) clock(t.min) else "Without a reminder") + pack(t, d), 13, 400, p.ink2, lines = 2) } } }
/** Where in its pack a tablet with a break is. */
internal fun pack(t: Tablet, d: Int): String = if (t.run <= 0 || t.rest <= 0 || t.from <= 0) "" else if (t.run == 1) ", once a week" else Math.floorMod(d - t.from, t.run + t.rest).let { k -> if (k < t.run) ", ${k + 1} of ${t.run}" else ", break day ${k - t.run + 1} of ${t.rest}" }
