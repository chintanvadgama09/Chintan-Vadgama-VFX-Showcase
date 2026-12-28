package cvapps.startrack.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import cvapps.startrack.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

// What the pages of the Cycle section share: its colours, its faces and drops, and the frame every page stands in.

/** A colour and what goes with it: [c] for marks, [ink] for words on it, [soft] for a wash behind, [text] for the rare word in it. */
@Immutable class Tone(val c: Color, val ink: Color, val soft: Color, val text: Color)

/** One colour for each part of a cycle. They were checked to stay apart for colour-blind eyes, and every word on them for contrast, in both themes. Shape always says the same thing as the colour. */
@Immutable class Hues(val period: Tone, val early: Tone, val egg: Tone, val late: Tone, private val moods: List<Color>) {
    fun of(p: Phase?): Tone = when (p) { Phase.Menstrual -> period; Phase.Follicular -> early; Phase.Ovulation -> egg; else -> late }
    fun mood(i: Int) = moods[(i - 1).coerceIn(0, 4)]
    fun way(w: Way): Tone = when (w) { Way.Track -> period; Way.Baby -> egg; Way.Bump -> period; Way.After -> early; Way.Change -> late }
}
private val COAL = Color(0xFF1A0A10)
private val NIGHT = Hues(Tone(Color(0xFFEE4B7E), COAL, Color(0xFF3B1A27), Color(0xFFFF8DB0)), Tone(Color(0xFF1FA3B5), COAL, Color(0xFF0F2D33), Color(0xFF5CCFDF)), Tone(Color(0xFFCF8E10), COAL, Color(0xFF372810), Color(0xFFF2B84A)), Tone(Color(0xFF9A76F2), COAL, Color(0xFF2A2142), Color(0xFFBFA5FF)),
    listOf(Color(0xFF9A76F2), Color(0xFF7A68AE), Color(0xFF7C8175), Color(0xFFB58B35), Color(0xFFEFA81F)))
private val DAY = Hues(Tone(Color(0xFFD6295F), Color.White, Color(0xFFFBE3EA), Color(0xFFB31D4B)), Tone(Color(0xFF1595A6), COAL, Color(0xFFD9F0F2), Color(0xFF0A6573)), Tone(Color(0xFFBC7A05), COAL, Color(0xFFF9EBD0), Color(0xFF845400)), Tone(Color(0xFF7A4BE0), Color.White, Color(0xFFE9E1FB), Color(0xFF6233C4)),
    listOf(Color(0xFF7A4BE0), Color(0xFFB8A0EE), Color(0xFFB9BEB0), Color(0xFFEFC777), Color(0xFFE09A10)))
val hue: Hues @Composable get() = if (pal.dark) NIGHT else DAY
/** Dark or light, whichever can be read on it. */
internal fun Color.over() = if (.2126f * red * red + .7152f * green * green + .0722f * blue * blue > .24f) COAL else Color.White

// ── words for days ──
private fun f(s: String) = DateTimeFormatter.ofPattern(s, Locale.ENGLISH)
private val LONG = f("EEEE, d MMMM"); private val MID = f("EEE d MMM"); private val DAYM = f("d MMMM"); private val YEAR = f("d MMM yyyy"); internal val MONTH = f("MMMM yyyy"); internal val MON = f("MMM")
/** "Monday, 28 December". */
internal fun long(d: Int): String = d.date().format(LONG)
/** "Mon 28 Dec", with the year when it is not this one. */
internal fun mid(d: Int): String = d.date().let { if (it.year == Hub.now.date().year) it.format(MID) else it.format(YEAR) }
internal fun dayMonth(d: Int): String = d.date().format(DAYM)
internal fun withYear(d: Int): String = d.date().format(YEAR)
/** "today", "in 3 days", "2 days ago". */
internal fun away(n: Int) = when { n == 0 -> "today"; n == 1 -> "tomorrow"; n == -1 -> "yesterday"; n > 0 -> "in $n days"; else -> "${-n} days ago" }
internal fun days(n: Int) = if (n == 1) "1 day" else "$n days"
/** "3 to 7 January", or "30 January to 3 February". */
internal fun span(a: Int, b: Int): String = if (a == b) dayMonth(a) else if (a.date().month == b.date().month) "${a.date().dayOfMonth} to ${dayMonth(b)}" else "${dayMonth(a)} to ${dayMonth(b)}"
internal fun String.cap() = replaceFirstChar { it.uppercase() }

// ── the library, read once from the app ──
object Shelf {
    var book by mutableStateOf(Book.EMPTY); private set
    var ask by mutableStateOf<Ask?>(null); private set
    suspend fun load() { if (ask != null) return
        val (b, a) = withContext(Dispatchers.Default) { val b = Hub.app.assets.open("health.txt").bufferedReader().useLines { Book.read(it) }; b to Ask(b) }
        book = b; ask = a }
}
/** The library as soon as it is there. */
@Composable internal fun rememberBook(): Book { LaunchedEffect(Unit) { Shelf.load() }; return Shelf.book }

// ── faces and drops ──
/** The five faces of the daily check-in, from a deep frown to a wide smile. */
internal fun DrawScope.face(v: Int, fill: Color, line: Color, c: Offset = center, r: Float = size.minDimension / 2) { drawCircle(fill, r, c); val st = Stroke(r * .14f, cap = StrokeCap.Round)
    for (k in intArrayOf(-1, 1)) { val e = Offset(c.x + k * r * .35f, c.y - r * .16f)
        if (v == 5) drawArc(line, 200f, 140f, false, Offset(e.x - r * .15f, e.y - r * .1f), Size(r * .3f, r * .3f), style = st) else drawCircle(line, r * .1f, e)
        if (v == 1) drawLine(line, Offset(e.x - k * r * .13f, e.y - r * .3f), Offset(e.x + k * r * .16f, e.y - r * .18f), r * .1f, StrokeCap.Round) }
    val y = c.y + r * floatArrayOf(.52f, .44f, .36f, .28f, .2f)[v - 1]; val bend = r * floatArrayOf(-.5f, -.26f, 0f, .32f, .7f)[v - 1]; val w = r * if (v == 5) .44f else .36f
    drawPath(Path().apply { moveTo(c.x - w, y); quadraticTo(c.x, y + bend, c.x + w, y) }, line, style = st) }
@Composable internal fun Face(v: Int, size: Dp, on: Boolean = true, m: Modifier = Modifier) { val p = pal; val fill = if (on) hue.mood(v) else p.sunk; val line = if (on) fill.over() else p.ink2
    Spacer(m.size(size).semantics { contentDescription = "Mood: ${MOODS[v]}" }.drawBehind { face(v, fill, line) }) }
/** A drop that is filled as far as it bleeds. */
@Composable internal fun Drop(b: Bleed, size: Dp, c: Color, m: Modifier = Modifier) = Spacer(m.size(size).drawBehind { val s = this.size.width; val part = floatArrayOf(.16f, .42f, .7f, 1f)[b.ordinal]
    clipRect(top = s * (20.2f - 16.4f * part) / 24f) { icon("drop", c, s, Offset.Zero, fill = true) }; icon("drop", c, s, Offset.Zero, 2f) })

// ── the frame ──
internal fun go(at: At, from: Rect? = null) = Nav.open(Page.Her(at), from)
/** A whole page: a way back, a title, and everything below it in one list. What is in [foot] stays at the bottom, above the keyboard. */
@Composable
internal fun Leaf(title: String, right: @Composable RowScope.() -> Unit = {}, state: LazyListState = rememberLazyListState(), gap: Dp = 12.dp, foot: (@Composable ColumnScope.() -> Unit)? = null, body: LazyListScope.() -> Unit) =
    Column(Modifier.fillMaxSize().background(pal.bg).statusBarsPadding().imeNav()) { Top(title, right)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state, PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(gap), content = body)
        if (foot != null) Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), content = foot) }

/** A sheet that can be scrolled when the screen is too low for it: on a small phone, with large text, or lying on its side. It ends above the keyboard, so the field that is typed in stays in sight. */
@Composable internal fun Tall(title: String, sub: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.imeNav().verticalScroll(rememberScrollState())) { Sheet(title, sub, content) }
/** Text inside a drawing. It follows the text size of the phone only as far as the drawing has room. */
@Composable internal fun Tame(content: @Composable () -> Unit) { val d = LocalDensity.current; if (d.fontScale <= 1.3f) content() else CompositionLocalProvider(LocalDensity provides Density(d.density, 1.3f), content = content) }
/** The line at the top of a card. */
@Composable internal fun Cap(icon: String, title: String, tone: Tone? = null, m: Modifier = Modifier, right: @Composable RowScope.() -> Unit = {}) = Row(m.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ico(icon, 19.dp, tone?.text ?: pal.ink2, w = 2.1f); T(title, 16, 650, m = Modifier.weight(1f), lines = 2); right() }
/** Small print. */
@Composable internal fun Fine(s: String, m: Modifier = Modifier) = T(s, 13, 400, pal.ink2, m.padding(horizontal = 6.dp))
/** An icon in a round field of its colour. */
@Composable internal fun Badge(icon: String, tone: Tone?, size: Dp = 42.dp, m: Modifier = Modifier) = Box(m.size(size).background(tone?.soft ?: pal.sunk, CircleShape), Alignment.Center) { Ico(icon, size * .5f, tone?.text ?: pal.ink2, w = 2f) }
/** A line that leads somewhere. What stands below its title is always there in full, only the [brief] first words of a page of the library end after two lines. */
@Composable internal fun Lead(icon: String, title: String, sub: String = "", tone: Tone? = null, m: Modifier = Modifier, end: String = "next", brief: Boolean = false, onClick: () -> Unit) = Row(m.fillMaxWidth().tap(title, onClick = onClick).padding(vertical = 11.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Badge(icon, tone)
    Column(Modifier.weight(1f)) { T(title, 15, 600, lines = 2); if (sub.isNotEmpty()) T(sub, 13, 400, pal.ink2, lines = if (brief) 2 else Int.MAX_VALUE) }; if (end.isNotEmpty()) Ico(end, 16.dp, pal.ink3) }
/** A choice in a list, the picked one dark. */
@Composable internal fun Pick(title: String, sub: String, on: Boolean, icon: String? = null, m: Modifier = Modifier, fill: Color = pal.sunk, onClick: () -> Unit) { val p = pal; val buzz = rememberBuzz()
    Row(m.fillMaxWidth().tap(title) { buzz.tick(); onClick() }.clip(R16).background(if (on) p.ink else fill).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { if (icon != null) Ico(icon, 22.dp, if (on) p.bg else p.ink2)
        Column(Modifier.weight(1f)) { T(title, 15, 650, if (on) p.bg else p.ink); if (sub.isNotEmpty()) T(sub, 13, 400, if (on) p.bg.copy(alpha = .72f) else p.ink2) }; if (on) Ico("check", 20.dp, p.bg, w = 2.4f) } }
/** A small dot that says which colour means what. */
@Composable internal fun Key(label: String, m: Modifier = Modifier, draw: DrawScope.() -> Unit) = Row(m, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Spacer(Modifier.size(13.dp).drawBehind(draw)); Fit(label, 12, 500, pal.ink2) }

/** Something to tell a doctor about. The urgent ones stand out and bring the numbers to call along. */
@Composable
internal fun FlagCard(f: Flag, m: Modifier = Modifier) { val p = pal; val urgent = f.level >= 3
    Card(m, PaddingValues(16.dp), if (urgent) p.warn.copy(alpha = .16f) else p.card) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Ico(if (urgent) "warn" else "info", 22.dp, if (urgent) p.warnText else p.ink2, Modifier.padding(top = 1.dp), 2.1f)
        Column(Modifier.weight(1f)) { if (f.level > 1) T(if (urgent) "Today" else "Worth an appointment", 12, 650, if (urgent) p.warnText else p.ink2, Modifier.padding(bottom = 2.dp)); T(f.title, 15, 650); T(f.text, 14, 400, p.ink2, Modifier.padding(top = 3.dp))
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { SoftFill("Read more", p) { open(f.topic) }; if (urgent) Call("Ambulance", if (Her.setup.way == Way.Bump || Her.setup.way == Way.After) "102" else "108") } } } } }
@Composable internal fun SoftFill(label: String, p: Pal = pal, m: Modifier = Modifier, onClick: () -> Unit) = Btn(label, m, fill = if (p.dark) p.ink.copy(alpha = .12f) else p.ink.copy(alpha = .08f), ink = p.ink, tall = false, onClick = onClick)
/** Opens the phone's dialler with a number in it. It never calls by itself. */
@Composable internal fun Call(name: String, number: String, m: Modifier = Modifier) { val ctx = androidx.compose.ui.platform.LocalContext.current; Btn("$name $number", m, "phone", tall = false, fill = pal.warn, ink = pal.warn.over()) { dial(ctx, number) } }
internal fun dial(ctx: android.content.Context, number: String) { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:$number"))) }.onFailure { Say.it("Call $number") } }
/** Opens a page of the library. Somebody under eighteen gets the page that is meant for them instead. */
internal fun open(topic: String) { val t = Shelf.book[topic]; go(At.Topic(if (t != null && t.adult && Her.teen) "young" else topic)) }

/** A point on a circle, the angle in degrees from three o'clock. */
internal fun round(c: Offset, r: Float, deg: Float): Offset { val a = Math.toRadians(deg.toDouble()); return Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat()) }
/** Names something that shows no words of its own, for people who cannot see it. */
internal fun Modifier.semanticsLabel(s: String) = semantics { contentDescription = s }

/** Two wheels for a time of day, in steps of five minutes. */
@Composable internal fun TimePick(at: Int, m: Modifier = Modifier, onSet: (Int) -> Unit) { val now by rememberUpdatedState(at); Row(m.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) { Wheel(24, at / 60, { val x = (it + 11) % 12 + 1; "$x ${if (it < 12) "am" else "pm"}" }, Modifier.width(140.dp)) { onSet(it * 60 + now % 60) }; Wheel(12, at % 60 / 5, { "%02d".format(it * 5) }, Modifier.width(100.dp)) { onSet(now / 60 * 60 + it * 5) } } }

/** A line of a list to tick off. What it is about opens from the end of the line, when there is more to say. */
@Composable
internal fun Tick(title: String, sub: String, on: Boolean, m: Modifier = Modifier, tone: Tone = hue.early, topic: String? = null, onClick: () -> Unit) { val p = pal; val buzz = rememberBuzz()
    Row(m.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f).tap(if (on) "$title: done" else title, role = androidx.compose.ui.semantics.Role.Checkbox) { if (on) buzz.tick() else buzz.confirm(); onClick() }.semantics { selected = on }.padding(vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(if (on) tone.c else p.sunk, CircleShape), Alignment.Center) { if (on) Ico("check", 16.dp, tone.ink, w = 2.6f) }
        Column(Modifier.weight(1f)) { T(title, 15, 600, if (on) p.ink2 else p.ink); if (sub.isNotEmpty()) T(sub, 13, 400, p.ink2) } }
        if (topic != null) IcoBtn("info", "More about it", fill = androidx.compose.ui.graphics.Color.Transparent, ink = p.ink3) { open(topic) } } }
