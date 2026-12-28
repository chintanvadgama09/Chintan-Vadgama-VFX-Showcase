package cvapps.startrack.cycle

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cvapps.startrack.ui.*

// The health library: chapters to leaf through, a search, and a page for every subject.

/** Every chapter has the colour of what it is about. */
internal fun Hues.chapter(id: String): Tone = when (id) { "cycle", "bump" -> period; "signs", "change" -> late; "conditions", "fertility" -> egg; else -> early }
internal fun visit(ctx: Context, url: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { Say.it("No browser found to open the page") } }

/** The subjects that fit best today: what was noted lately, and where somebody is in the cycle, a pregnancy or life. */
internal fun fitting(b: Book, me: Me): List<Topic> { val s = me.s; val now = me.now; val way = s.setup.way; val ids = ArrayList<String>()
    if (me.p.flags.isNotEmpty()) me.p.flags.take(2).forEach { ids += it.topic }
    (0..2).flatMap { s.logs[now - it]?.signs?.entries ?: emptySet() }.sortedByDescending { it.value }.mapNotNull { Sign.of(it.key) }.distinct().take(2).forEach { ids += Patterns.topic(it) }
    ids += when { me.pregnant -> when (me.bump!!.third(now)) { 1 -> listOf("eatbump", "avoidbump", "sickness", "checks", "bumpdanger"); 2 -> listOf("movebump", "eatbump", "gdm", "movements", "backbump"); else -> listOf("movements", "labour", "sleepbump", "birthplan", "preeclampsia") }
        way == Way.After -> if ((me.since ?: 0) < 42) listOf("afterbirth", "blues", "feeding", "babyvax", "afterdanger") else listOf("pelvic", "feeding", "backperiod", "babyvax", "contraception")
        way == Way.Change -> listOf("change", "flushes", "treat", "bones", "sleep"); way == Way.Baby -> listOf("fertile", "conceive", "prepare", "his") + (if (s.setup.since > 0 && now - s.setup.since > (if (me.age >= 35) 180 else 365)) listOf("notyet") else emptyList())
        s.late > 0 -> listOf("late", "stress", "test"); else -> when (s.phase) { Phase.Menstrual -> listOf("menstrual", "cramps", "iron", "training"); Phase.Follicular -> listOf("follicular", "training", "food"); Phase.Ovulation -> listOf("ovulation", "ovpain", "discharge"); Phase.Luteal -> listOf("luteal", "pms", "cravings", "sleep"); null -> listOf("normal", "first", "hygiene") } }
    if (!me.adult) ids += listOf("young", "normal", "myths")
    return ids.distinct().mapNotNull { b[it] }.filter { me.adult || !it.adult }.take(5) }

@Composable
internal fun LibraryPage() { val p = pal; val h = hue; val book = rememberBook(); val adult = !Her.teen; val me = Her.me; var q by remember { mutableStateOf("") }; val way = Her.setup.way
    val start = when (way) { Way.Track -> "cycle"; Way.Baby -> "fertility"; Way.Bump -> "bump"; Way.After -> "after"; Way.Change -> "change" }; val chapters = remember(book, adult, way) { book.chapters.filter { book.of(it.id, adult).isNotEmpty() }.sortedByDescending { it.id == start } }; var open by remember { mutableStateOf(emptySet<String>()) }
    val hits = remember(q, Shelf.ask) { if (q.isBlank()) emptyList() else Shelf.ask?.search(q, adult) ?: emptyList() }; val fits = remember(book, me.now, way) { fitting(book, me) }
    Leaf("Library", { IcoBtn("sparkle", "Ask the assistant") { go(At.Chat()) } }) {
        item("find") { Field(q, { q = it }, if (book.topics.isEmpty()) "Search" else "Search ${book.topics.count { adult || !it.adult }} subjects", Modifier.fillMaxWidth(), icon = "search", fill = p.card, action = androidx.compose.ui.text.input.ImeAction.Search) }
        if (q.isNotBlank()) { item("hits") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 5.dp)) { hits.take(12).forEach { t -> Lead(book.chapters.first { it.id == t.chapter }.icon, t.title, t.short, h.chapter(t.chapter), brief = true) { open(t.id) } }; Lead("sparkle", "Ask the assistant", "\u201c${q.trim()}\u201d", h.late) { go(At.Chat(q)) } } }; return@Leaf }
        if (fits.isNotEmpty()) item("now") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 5.dp)) { Cap("star", "For you now", h.period); fits.forEach { t -> Lead(book.chapters.first { it.id == t.chapter }.icon, t.title, t.short, h.chapter(t.chapter), brief = true) { open(t.id) } } } }
        chapters.forEach { c -> val l = book.of(c.id, adult); val on = c.id in open; val tone = h.chapter(c.id)
            item(c.id) { Card(Modifier.fillMaxWidth().animateItem(), PaddingValues(horizontal = 16.dp, vertical = 5.dp)) { Row(Modifier.fillMaxWidth().tap(if (on) "Close ${c.title}" else c.title) { open = if (on) open - c.id else open + c.id }.padding(vertical = 11.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Badge(c.icon, tone); Column(Modifier.weight(1f)) { T(c.title, 16, 650, lines = 2); T(if (on) "${l.size} subjects" else c.sub, 13, 400, p.ink2, lines = 2) }; val turn by androidx.compose.animation.core.animateFloatAsState(if (on) 180f else 0f, snappy()); Ico("down", 18.dp, p.ink3, Modifier.graphicsLayer { rotationZ = turn }) }
                if (on) l.forEach { t -> Row(Modifier.fillMaxWidth().tap(t.title) { open(t.id) }.padding(start = 56.dp, top = 11.dp, bottom = 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(t.title, 15, 500, m = Modifier.weight(1f)); Ico("next", 14.dp, p.ink3) } } } } }
        item("fine") { Fine("Written for this app after the pages of the NHS, the WHO, India\u2019s health ministry and the ICMR. Every page names where it comes from. It informs, it does not replace a doctor.") } } }

/** A page of the section, or a thing to do, that goes with a subject. */
private class Deed(val icon: String, val label: String, val go: () -> Unit)
private fun deed(id: String): Deed? { val way = Her.setup.way; val bump = Her.bump != null; val adult = !Her.teen
    return when (id) { "movements" -> if (bump) Deed("clock", "Count the movements") { go(At.Kicks()) } else null; "labour", "birth" -> if (bump) Deed("clock", "Time the contractions") { go(At.Waves()) } else null; "birthplan" -> if (bump) Deed("bag", "Pack the bag") { go(At.Bag()) } else null; "weightbump" -> if (bump) Deed("scale", "Your weight in this pregnancy") { go(At.Weight()) } else null
        "checks", "gdm" -> if (bump) Deed("check", "Your check-ups") { go(At.Checks()) } else null; "breastcheck" -> if (adult && !bump) Deed("bell", "Remind me every month") { go(At.Ringer(Ring.Breast)) } else null; "irontabs", "pill", "iron", "anaemia" -> Deed("pill", "Put it on my tablet list") { go(At.Tablets()) }; "doctor" -> Deed("up2", "Make the report for my doctor") { go(At.Report()) }; "privacy" -> Deed("lock", "Privacy and reminders") { go(At.More()) }
        "cramps", "training" -> if (way == Way.Track || way == Way.Baby || way == Way.Change) Deed("play", "Start the yoga for cramps") { go(At.Class(Lesson.Cramps)) } else null; "movebump", "backbump" -> if (bump) Deed("play", "Yoga in pregnancy") { go(At.Class(Lesson.Bump)) } else null; "afterbirth" -> if (way == Way.After) Deed("play", "First yoga after the birth") { go(At.Class(Lesson.After)) } else null; "joints", "bones" -> if (way == Way.Change) Deed("play", "Yoga for these years") { go(At.Class(Lesson.Change)) } else null
        "ovsigns", "temperature", "mucus", "lhtest", "fertile", "conceive" -> if (adult && way != Way.Bump && way != Way.After) Deed("egg", "Your fertile days") { go(At.Fertile()) } else null; "pelvic" -> Deed("move", "Do it now, guided") { go(At.Pace(Pace.Floor)) }; "stress", "sleep", "flushes", "pms" -> Deed("calm", "Breathe with me") { go(At.Pace(Pace.Breathe)) }
        "change", "menopause", "changeperiods" -> if (adult) Deed("sun", "Where you seem to be") { go(At.Change()) } else null; "babyvax" -> if (Her.birth != null) Deed("shield", "Your baby\u2019s dates") { go(At.After()) } else null; "normal", "irregular", "between" -> if (way != Way.Bump) Deed("clock", "Your own cycles") { go(At.Past()) } else null
        "mood", "lowmood", "pmdd" -> Deed("mood", "Your moods") { go(At.Signs(true)) }; "menstrual", "follicular", "ovulation", "luteal", "hormones" -> Deed("cycle", "The phases, in pictures") { go(At.Phases()) }; "predict" -> Deed("info", "How it is worked out") { go(At.About()) }; else -> null } }
/** Numbers that a text mentions, so that they can be called from it. */
internal fun numbers(t: Topic): List<Pair<String, String>> { val all = (t.text + t.points + t.doctor).joinToString(" "); return listOf("Emergency" to "112", "Ambulance" to "108", "Pregnancy ambulance" to "102", "Health advice" to "104", "Tele-MANAS" to "14416", "Women" to "181", "Childline" to "1098").filter { (_, n) -> Regex("(?<![\\d.,])$n(?![\\d,]|\\.\\d| ?(?:g|kg|mg|kcal|ml|days|cm|%))").containsMatchIn(all) } }

@Composable
internal fun TopicPage(id: String) { val p = pal; val h = hue; val book = rememberBook(); val t = book[id]; val ctx = LocalContext.current; val adult = !Her.teen
    if (t == null) { Leaf("Library") { if (book.topics.isNotEmpty()) item("none") { Card(Modifier.fillMaxWidth()) { Empty("book", "This page is not there", "It may have moved.", action = "To the library") { go(At.Library()) } } } }; return }
    val c = book.chapters.first { it.id == t.chapter }; val tone = h.chapter(c.id); val calls = remember(t) { numbers(t) }; val deed = remember(t) { deed(t.id) }
    Leaf(c.title, foot = { SoftBtn("Ask about this", Modifier.fillMaxWidth(), "sparkle", tall = true) { go(At.Chat(about = t)) } }) {
        item("title") { T(t.title, 28, 750, m = Modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp), lh = 1.18f) }
        item("short") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp), tone.soft) { T(t.short, 17, 550, lh = 1.45f) } }
        if (t.text.size > 1 || t.points.isNotEmpty()) item("text") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp)) { t.text.drop(1).forEachIndexed { i, x -> T(x, 16, 400, m = Modifier.padding(top = if (i == 0) 0.dp else 12.dp), lh = 1.5f) }; Column(Modifier.offset(y = if (t.text.size > 1) 0.dp else (-10).dp)) { t.points.forEach { Point(it, tone) } } } }
        if (t.helps.isNotEmpty()) item("helps") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp)) { Cap("leaf", "What helps", h.early); t.helps.forEach { Point(it, h.early, "check") } } }
        if (t.doctor.isNotEmpty()) item("doctor") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp), p.warn.copy(alpha = .13f)) { Cap("heart", "See a doctor when"); t.doctor.forEach { Point(it, null) } } }
        if (calls.isNotEmpty()) item("calls") { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { calls.forEach { (n, x) -> Call(n, x) } } }
        if (deed != null) item("deed") { Btn(deed.label, Modifier.fillMaxWidth(), deed.icon, tone.c, tone.ink, onClick = deed.go) }
        val near = t.near.mapNotNull { book[it] }.filter { adult || !it.adult }; if (near.isNotEmpty()) item("near") { Card(Modifier.fillMaxWidth(), PaddingValues(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 5.dp)) { T("Goes with it", 16, 650, m = Modifier.padding(start = 2.dp)); near.forEach { x -> Lead(book.chapters.first { it.id == x.chapter }.icon, x.title, x.short, h.chapter(x.chapter), brief = true) { open(x.id) } } } }
        item("from") { Column(Modifier.padding(horizontal = 6.dp)) { T("Where it comes from", 13, 650, p.ink2); t.from.mapNotNull { book.sources[it] }.forEach { s -> SourceLine(s, ctx) }; T("General information, in our own words. It cannot know your whole story, so it is no diagnosis and no treatment.", 13, 400, p.ink2, Modifier.padding(top = 6.dp)) } } } }
@Composable private fun SourceLine(s: Source, ctx: Context) = Row(Modifier.fillMaxWidth().tap("Open ${s.name} in the browser") { visit(ctx, s.url) }.padding(vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(s.name, 14, 550, pal.accentText, Modifier.weight(1f)); Ico("next", 13.dp, pal.ink3) }

@Composable
internal fun AboutPage() { val p = pal; val h = hue; val book = rememberBook(); val ctx = LocalContext.current; var all by remember { mutableStateOf(false) }; val s = Her.story
    Leaf("About this section") {
        item("what") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp), h.period.soft) { Cap("info", "What it is, and what it is not", h.period); T("A diary and a library. It counts, it remembers, and it explains. It is no medical device: it finds no illness and rules none out, and its forecast is no way to prevent a pregnancy.", 16, 500, m = Modifier.padding(top = 8.dp), lh = 1.45f) } }
        item("how") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp)) { Cap("cycle", "How the forecast is worked out", h.early)
            listOf("Your last twelve cycles count, the newer ones more. Outliers and gaps are left out." + (if (s.good.isNotEmpty()) " Right now these are ${s.good.size.coerceAtMost(12)}." else ""), "Ovulation is placed about two weeks before the next period, not in the middle. A positive ovulation test, a rise in temperature or your fluid put it right.", "Your fertile days are the five days before ovulation and the day itself, plus a margin that gets wider when your cycles differ.", "With the pill, an injection or a hormonal coil no egg is predicted. In a pregnancy and after a birth the forecast rests.", "The baby\u2019s date is 280 days after your last period, corrected by the length of your cycle, or what a scan or your doctor said.").forEach { Point(it, h.early) } } }
        item("who") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp)) { Cap("sparkle", "Who answers", h.late); T("The assistant is a program on your phone. It finds the right page of the library for your question, and looks into your calendar for the rest. It makes nothing up, and it says so when it does not know. Nothing you type leaves the phone, and no question is kept. If you use the microphone, your phone\u2019s own voice input turns it into text first. On many phones that is Google\u2019s, and it may go over the internet.", 15, 400, m = Modifier.padding(top = 6.dp), lh = 1.45f) } }
        item("where") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp)) { Cap("lock", "Where your data is", h.early); T("On this phone, in a file of its own, apart from your food diary. It is in no cloud backup of Android, your friends never see it, and nobody who made this app does either. Only you can take it elsewhere: with a backup file, or with a copy in your own Google account that is locked with your password.", 15, 400, m = Modifier.padding(top = 6.dp), lh = 1.45f); Spacer(Modifier.height(6.dp)); More("Privacy and reminders") { go(At.More()) } } }
        if (book.topics.isNotEmpty()) item("src") { val l = book.sources.values.toList(); Card(Modifier.fillMaxWidth(), PaddingValues(18.dp)) { Cap("book", "Sources", h.egg); T("The ${book.topics.size} subjects were written for this app after these pages, last checked in December 2026.", 14, 400, p.ink2, Modifier.padding(top = 4.dp, bottom = 6.dp)); (if (all) l else l.filter { it.id.startsWith("who") || it.id in setOf("icmr", "nin", "figo", "pib-vax") }.take(8)).forEach { SourceLine(it, ctx) }; More(if (all) "Fewer" else "All ${l.size}") { all = !all } } } } }
