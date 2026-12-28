package cvapps.startrack

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import cvapps.startrack.cycle.*
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Profile
import cvapps.startrack.ui.Nav
import cvapps.startrack.ui.Page
import cvapps.startrack.ui.Tab
import kotlin.random.Random

/** Made-up cycles for the test phone: "her:track", "her:late", "her:on", "her:baby", "her:bump.24", "her:after.40", "her:change", "her:teen", "her:long", "her:short", "her:new". Only in test builds. */
internal fun herCase(a: String) { val now = Hub.now; val what = a.substringBefore('.'); val n = a.substringAfter('.', "").toIntOrNull(); val r = Random(7)
    Hub.note("tour", null); Hub.save(Profile("Asha", male = false, born = if (what == "teen") 2011 else if (what == "change") 1979 else 1996, setUp = true, cm = 160f, periodDays = true)); if (what == "new") { Her.set(Setup()); Her.periods(emptyList()); Nav.go(Tab.Cycle); return }
    // Seven cycles of about 28 days. The last one began [ago] days ago.
    val ago = n ?: when (what) { "on" -> 1; "late" -> 34; "soon" -> 27; "change" -> 100; "ask" -> 9; "long" -> 48; else -> 11 }; val lens = if (what == "change") listOf(24, 41, 33, 58, 29, 47) else if (what == "long") listOf(61, 74, 58, 83, 66, 71) else if (what == "short") listOf(21, 20, 22, 21, 20, 21) else listOf(28, 27, 29, 28, 30, 27); val usual = if (what == "long") 68 else if (what == "short") 21 else 28; val starts = ArrayList<Int>(); var x = now - ago; starts += x; for (l in lens.reversed()) { x -= l; starts += x }; starts.reverse()
    Her.bumps(emptyList()); Her.set(if (what == "long") Setup(Way.Track, 60, 5, true, known = setOf(Known.Pmos), done = true) else Setup(Way.Track, 28, 5, done = true)); for (d in now - 600..now) if (Her.logs[d] != null) Her.put(d, DayLog.NONE)
    Her.periods(starts.mapIndexed { i, s -> if (i == starts.lastIndex && now - s < 5 || what == "ask" && i == starts.lastIndex) Period(s) else Period(s, s + 4 + (if (i % 3 == 0) 1 else 0)) })
    for (d in starts.first()..now) { val s = starts.last { it <= d }; val k = d - s; val left = (starts.firstOrNull { it > d } ?: (starts.last() + usual)) - d; if (r.nextInt(10) < 2 && k > 5) continue; var l = DayLog()
        if (k < 5) { l = l.copy(bleed = listOf(Bleed.Medium, Bleed.Heavy, Bleed.Medium, Bleed.Light, Bleed.Spot)[k], mood = listOf(2, 2, 3, 3, 4)[k], energy = if (k < 2) 1 else 2); if (k < 3) l = l.with("cr", 3 - k); if (k == 1) l = l.with("ba", 2).with("ti", 2) }
        else if (left in 1..5) { l = l.copy(mood = if (left < 3) 2 else 3, energy = 1, sleep = 1, feels = if (left < 4) setOf(Feel.Irritable) else emptySet()).with("bl", 2); if (left < 4) l = l.with("he", if (left == 2) 2 else 1); if (left == 4) l = l.with("br", 1); if (left == 3) l = l.with("ac", 1).with("cv", 2) }
        else l = l.copy(mood = if (left in 12..17) 5 else 4, energy = if (k in 8..15) 3 else 2, sleep = 3, feels = if (r.nextInt(3) == 0) setOf(Feel.Calm, Feel.Focused) else emptySet())
        if (d == now - 3) l = l.copy(note = "Walked by the lake after work and slept well. Tea with ginger helped more than I thought.\n\nAsk the doctor about the headaches before my period.")
        if (d % 31 == 0) l = l.copy(note = "A long day at work. Went to bed early."); Her.put(d, l) }
    if (Her.visits.isEmpty()) Her.put(Visit("v1", now + 6, 11 * 60 + 30, "Dr. Mehta, yearly check-up", "Bring the last blood test"))
    if (Her.records.isEmpty()) { listOf(400 to 10.4f, 280 to 10.9f, 160 to 11.6f, 30 to 12.3f).forEachIndexed { i, (d, v) -> Her.put(Record("h$i", now - d, Kind.Hb, v)) }; Her.put(Record("p1", now - 30, Kind.Pressure, 116f, 74f)); Her.put(Record("s1", now - 200, Kind.Scan, title = "Ultrasound of the abdomen", note = "Everything normal.")) }
    if (Her.tablets.isEmpty()) Her.put(Tablet("t1", "Iron tablet", 21 * 60, true))
    if (what == "long") { Her.set(Her.setup.copy(signs = true)); for (d in starts.last() + 20..now) Her.put(d, Her.day(d).copy(lh = if (d % 3 == 0) 1 else 0, mucus = if (d % 9 < 3) Mucus.Watery else Mucus.Creamy)) }
    when (what) { "baby" -> { Her.set(Her.setup.copy(way = Way.Baby, since = now - 95, signs = true)); val s = Her.story.start!!; for (d in s + 5..now) Her.put(d, Her.day(d).copy(temp = 36.3f + (if (d - s > 13) .35f else 0f) + (d % 4) * .04f, mucus = if (d - s in 10..13) Mucus.Egg else if (d - s > 13) Mucus.Sticky else Mucus.Creamy)) }
        "bump" -> { val w = n ?: 20; Her.expect(Bump(now + 280 - w * 7 - 3, From.Scan, kg = 56f)); for (d in now - 40..now) Her.put(d, if (d % 3 == 0) DayLog(mood = 4, energy = 2, sleep = 2).with("ti", 2).with(if (w < 14) "na" else "ba", 1) else DayLog.NONE); Her.kicks(if (w > 24) (6 downTo 1).map { i -> Kicks(System.currentTimeMillis() - i * 86_400_000L, 10, 1100 + i * 170 - (i % 2) * 300) } else emptyList()) }
        "after" -> { Her.expect(Bump(now - (n ?: 40), kg = 56f)); Her.born(now - (n ?: 40), true, true, "Mira"); for (d in now - 10..now) Her.put(d, DayLog(mood = 2 + d % 3, energy = 1, sleep = 1).with("ti", 2)) }
        "change" -> { Her.set(Her.setup.copy(way = Way.Change)); for (d in now - 40..now) Her.put(d, if (d % 2 == 0) DayLog(mood = 3, sleep = 1 + d % 3).with("ht", 1 + d % 3).with("ns", 2) else DayLog(mood = 4, sleep = 2).with("jo", 1)) } }
    Nav.go(Tab.Cycle) }

/** Opens one of the section's pages by its name: "at:month", "at:topic.cramps". */
internal fun herPage(a: String) { val x = a.substringAfter('.', ""); val n = Hub.now
    val at: At = when (a.substringBefore('.')) { "start" -> At.Start(Way.entries.firstOrNull { it.name == x }); "month" -> At.Month(); "tick" -> At.Month(tick = true); "day" -> At.Day(n - (x.toIntOrNull() ?: 0)); "past" -> At.Past(); "edit" -> At.Edit(Her.periods.last()); "signs" -> At.Signs(); "moods" -> At.Signs(true); "sign" -> At.Sign(x); "phases" -> At.Phases(Phase.entries.firstOrNull { it.name == x }); "fertile" -> At.Fertile(); "weeks" -> At.Weeks(x.toIntOrNull()); "checks" -> At.Checks(); "visits" -> At.Visits(); "visit" -> At.OneVisit(Her.visits.firstOrNull()); "kicks" -> At.Kicks(); "waves" -> At.Waves(); "bag" -> At.Bag(); "weight" -> At.Weight(); "born" -> At.Born(); "ended" -> At.Ended(); "after" -> At.After(); "change" -> At.Change(); "pace" -> At.Pace(Pace.entries.first { it.name == x }); "ring" -> At.Ringer(Ring.entries.first { it.name == x })
        "class" -> At.Class(Lesson.entries.first { it.name == x }); "journal" -> At.Journal(); "records" -> At.Journal(true); "record" -> At.OneRecord(null, Kind.entries.firstOrNull { it.name == x }); "tablets" -> At.Tablets(); "tablet" -> At.OneTablet(null); "library" -> At.Library(); "topic" -> At.Topic(x); "chat" -> At.Chat(x.replace('_', ' ').ifEmpty { null }); "report" -> At.Report(); "more" -> At.More(); "about" -> At.About(); "cloud" -> At.Cloud(); "erase" -> At.Erase(); else -> return }
    Nav.open(Page.Her(at)) }

/** All the drawings of the baby at once. */
@androidx.compose.runtime.Composable internal fun Babies(l: List<Int>, columns: Int, twins: Boolean) = androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 40.dp)) { l.chunked(columns).forEach { r -> androidx.compose.foundation.layout.Row { r.forEach { w -> androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.weight(1f).padding(3.dp)) { Womb(w, androidx.compose.ui.Modifier.fillMaxWidth(), twins); cvapps.startrack.ui.T("$w", 12) } } } } }
