package cvapps.startrack.cycle

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import cvapps.startrack.R
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import cvapps.startrack.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

// The report for a doctor: one or two A4 pages. What is on screen and what is in the file are drawn by the same commands.

/** What should be in it. */
@Immutable internal data class Want(val months: Int = 6, val signs: Boolean = true, val records: Boolean = true, val before: Boolean = false, val notes: Boolean = false, val ask: String = "")

/** A4 pages in points, filled from top to bottom. */
internal class Paper(ctx: Context) {
    companion object { const val W = 595; const val H = 842; private const val M = 42f; private const val END = H - 52f; private const val FILE = "star-track-report.pdf"
        const val INK = 0xFF1A1C17.toInt(); const val GREY = 0xFF5A6055.toInt(); const val LINE = 0xFFDADDD2.toInt(); const val SOFT = 0xFFF2F4EE.toInt(); const val RED = 0xFFD6295F.toInt(); const val ROSE = 0xFFF4C3D2.toInt(); const val EGG = 0xFFBC7A05.toInt(); const val WARN = 0xFFB3361A.toInt()
        private fun file(ctx: Context) = File(File(ctx.cacheDir, "share").apply { mkdirs() }, FILE)
        /** One that was made a while ago is taken off the phone when the app starts. The app it was handed to has its own copy by then. */
        fun tidy(ctx: Context) { runCatching { val f = File(File(ctx.cacheDir, "share"), FILE); if (f.exists() && System.currentTimeMillis() - f.lastModified() > 3_600_000) f.delete() } }
        /** Nothing of it stays behind on the phone once it was handed over. */
        fun clear() { runCatching { File(File(Hub.app.cacheDir, "share"), FILE).delete() } } }
    private val fig: Typeface? = runCatching { ctx.resources.getFont(R.font.figtree) }.getOrNull()
    val pages = ArrayList<ArrayList<(Canvas) -> Unit>>().also { it += ArrayList<(Canvas) -> Unit>() }; var y = M; private set
    private fun add(f: (Canvas) -> Unit) { pages.last() += f }
    private fun next() { pages += ArrayList<(Canvas) -> Unit>(); y = M }
    fun need(h: Float) { if (y + h > END) next() }
    fun gap(h: Float) { y += h }
    private fun pen(size: Float, w: Int, c: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = size; color = c; if (fig != null) { typeface = fig; fontVariationSettings = "'wght' $w" } else if (w > 550) typeface = Typeface.DEFAULT_BOLD }
    private fun lines(s: String, p: TextPaint, w: Float): List<String> { val l = StaticLayout.Builder.obtain(s, 0, s.length, p, w.toInt().coerceAtLeast(10)).build(); return (0 until l.lineCount).map { s.substring(l.getLineStart(it), l.getLineEnd(it)).trimEnd() } }

    /** Words from the left edge on, over as many lines and pages as they need. */
    fun text(s: String, size: Float = 10f, w: Int = 400, c: Int = INK, x: Float = M, width: Float = W - M - x, dot: Int? = null) { val p = pen(size, w, c); val h = size * 1.42f
        lines(s, p, width).forEachIndexed { i, l -> need(h); val at = y; if (i == 0 && dot != null) add { it.drawCircle(x - 8f, at + h * .52f, 1.9f, fill(dot)) }; add { it.drawText(l, x, at + size * 1.05f, p) }; y += h } }
    private fun right(s: String, x: Float, at: Float, p: TextPaint) = add { it.drawText(s, x - p.measureText(s), at, p) }
    private fun fill(c: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }
    fun line(c: Int = LINE) { val at = y; add { it.drawRect(M, at, W - M, at + .8f, fill(c)) }; y += .8f }
    fun head(title: String, more: Float = 40f) { y += 16f; need(24f + more); text(title, 12.5f, 700); y += 3f; line(); y += 6f }
    fun top(title: String, right: String, sub: String) { val at = y + 20f; right(right, W - M, at, pen(10f, 500, GREY)); text(title, 21f, 750, width = 360f); text(sub, 10f, 450, GREY); y += 8f; line(INK) }

    /** What counts at a glance, three in a row. */
    fun facts(l: List<Pair<String, String>>) { val col = (W - 2 * M) / 3; val small = pen(8.5f, 500, GREY); val big = pen(11f, 650, INK)
        l.chunked(3).forEach { r -> val texts = r.map { lines(it.second, big, col - 14f) }; val h = 13f + texts.maxOf { it.size } * 14.5f + 8f; need(h); val at = y; r.forEachIndexed { i, (k, _) -> val x = M + i * col; add { c -> c.drawText(k, x, at + 9f, small) }; texts[i].forEachIndexed { j, t -> add { c -> c.drawText(t, x, at + 23f + j * 14.5f, big) } } }; y += h } }

    /** A table. [widths] are parts of the whole width, numbers stand at the right edge of their column when [ends] says so. */
    fun table(names: List<String>, rows: List<List<String>>, widths: List<Float>, ends: Set<Int> = emptySet()) { val total = widths.sum(); val full = W - 2 * M; val xs = widths.runningFold(M) { a, w -> a + full * w / total }; val h = pen(8.5f, 550, GREY); val b = pen(9.8f, 450, INK); val first = pen(9.8f, 600, INK)
        fun row(cells: List<List<String>>, ps: (Int) -> TextPaint, lh: Float) { val hh = cells.maxOf { it.size } * lh + 5f; need(hh); val at = y; cells.forEachIndexed { i, l -> val p = ps(i); l.forEachIndexed { j, t -> val base = at + lh * .78f + j * lh; if (i in ends) right(t, xs[i + 1] - 10f, base, p) else add { c -> c.drawText(t, xs[i], base, p) } } }; y += hh }
        need(44f); row(names.map { listOf(it) }, { h }, 11f); rows.forEach { r -> row(r.mapIndexed { i, s -> lines(s, if (i == 0) first else b, xs[i + 1] - xs[i] - 10f) }, { if (it == 0) first else b }, 13.4f); val at = y - 2f; add { it.drawRect(M, at, W - M, at + .5f, fill(LINE)) }; y += 2f } }

    /** Every cycle as a bar, the days of bleeding dark, ovulation as a ring. */
    fun cycles(l: List<Cycle>, open: Pair<Int, Int>?, bleed: Int) { val n = l.size + (if (open != null) 1 else 0); if (n == 0) return; val longest = maxOf(35, l.filter { !it.odd }.maxOfOrNull { it.length } ?: 0, open?.second ?: 0).coerceAtMost(120); val left = M + 92f; val unit = (W - M - left - 62f) / longest; val small = pen(9f, 500, GREY); val num = pen(9.5f, 650, INK); need(minOf(n, 6) * 15f + 26f)
        fun bar(from: Int, days: Int, red: Int, ov: Int?, words: String, soft: Boolean) { need(15f); val at = y; val shown = days.coerceAtMost(longest); add { c -> c.drawText(withYear(from), M, at + 9.5f, small); c.drawRoundRect(RectF(left, at + 2f, left + shown * unit, at + 10.5f), 4f, 4f, fill(if (soft) SOFT else ROSE)); c.drawRoundRect(RectF(left, at + 2f, left + red.coerceAtMost(shown) * unit, at + 10.5f), 4f, 4f, fill(RED))
            if (ov != null && ov in 0 until shown) { val x = left + (ov + .5f) * unit; c.drawCircle(x, at + 6.25f, 3.4f, fill(0xFFFFFFFF.toInt())); c.drawCircle(x, at + 6.25f, 2.3f, fill(EGG)) }; c.drawText(words, left + shown * unit + 7f, at + 9.8f, num) }; y += 15f }
        open?.let { (from, days) -> bar(from, days, bleed, null, "day $days, goes on", true) }; l.reversed().forEach { bar(it.start, it.length, it.bleed, it.ov?.day?.let { d -> d - it.start }, "${it.length} days" + (if (it.odd) " *" else ""), false) }
        y += 5f; val at = y; add { c -> c.drawCircle(left + 4f, at + 5f, 3.2f, fill(RED)); c.drawText("bleeding", left + 12f, at + 8.4f, small); var x = left + 72f; if (l.any { it.ov != null }) { c.drawCircle(x, at + 5f, 2.6f, fill(EGG)); val s = "ovulation, by a test, the temperature or the fluid"; c.drawText(s, x + 8f, at + 8.4f, small); x += 26f + small.measureText(s) }; if (l.any { it.odd }) c.drawText("* left out of the average", x, at + 8.4f, small) }; y += 14f }

    fun done(who: String) = apply { val p = pen(8f, 450, GREY); pages.forEachIndexed { i, l -> l += { c -> c.drawText("Written with Star Track from ${who.ifBlank { "the person" }.let { if (it == "the person") "the person\u2019s" else "$it\u2019s" }} own notes. No medical finding.", M, H - 28f, p); val s = "${i + 1} / ${pages.size}"; c.drawText(s, W - M - p.measureText(s), H - 28f, p) } } }
    fun draw(c: Canvas, i: Int) = pages[i].forEach { it(c) }
    private fun write(to: OutputStream) { val d = PdfDocument(); for (i in pages.indices) { val pg = d.startPage(PdfDocument.PageInfo.Builder(W, H, i + 1).create()); draw(pg.canvas, i); d.finishPage(pg) }; d.writeTo(to); d.close() }
    /** Hands the file to an app she picks. */
    suspend fun share(ctx: Context) { val f = withContext(Dispatchers.IO) { file(ctx).also { x -> x.outputStream().use { write(it) } } }; val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", f)
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", uri) }, null)) }
    suspend fun save(ctx: Context, uri: android.net.Uri) = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { write(it) } }.isSuccess }
}

/** Puts the report together from what is in the section now. */
internal fun report(ctx: Context, w: Want): Paper { val now = Hub.now; val from = now.date().minusMonths(w.months.toLong()).toEpochDay().toInt(); val setup = Her.setup; val way = setup.way; val adult = !Her.teen; val bump = Her.bump; val birth = Her.birth; val name = Hub.profile.name.trim(); val pp = Paper(ctx); val year = Hub.profile.born
    val logs = Her.logs.filterKeys { it in from..now }; val s = Story(Her.periods.filter { it.start >= from - 45 }, logs, setup, now, Bump.gaps(Her.bumps, now)); val all = Her.story; val pat = Patterns(s, Her.age, bump, Her.since); val seen: (String) -> Boolean = { adult || Sign.of(it)?.adult != true }; val flags = Her.patterns.flags; val kg = Hub.weights.lastOrNull()
    pp.top(when { bump != null -> "Pregnancy report"; birth != null -> "After the birth"; way == Way.Change -> "Cycle and pre-menopause report"; else -> "Cycle report" }, withYear(now), listOfNotNull(name.ifBlank { null }, "born $year", "${withYear(from)} to ${withYear(now)}").joinToString(", ")); pp.gap(12f)
    val facts = ArrayList<Pair<String, String>>(); val last = all.last; val cyc = s.cycles.filter { it.start >= from - 45 }
    if (bump != null) { facts += "Today" to bump.say(now); facts += "Due date" to "${withYear(bump.due)} (${bump.from.label.replaceFirstChar { it.lowercase() }})"; if (bump.twins) facts += "Pregnant with" to "Twins"; val before = Her.before(); if (kg != null && kg.first >= bump.began + 14) facts += "Weight" to (if (before == null) "${f1(kg.second)} kg" else "${f1(before)} to ${f1(kg.second)} kg (${signed(kg.second - before)})"); Her.periods.lastOrNull { it.start < bump.began + 14 }?.let { facts += "Last period" to withYear(it.start) } }
    else { if (birth != null) { facts += "Birth" to "${withYear(birth.over)}, ${if (birth.cut) "C-section" else "normal birth"}"; facts += "Breastfeeding" to (if (setup.feeds) "Yes" else "No") }
        if (last != null) facts += "Last period" to "${withYear(last.start)}, " + (if (all.on != null) "goes on" else days(all.endOf(last) - last.start + 1)); if (way == Way.Change && all.quiet > 0) facts += "Without a period" to "${all.quiet} ${if (all.quiet == 1) "month" else "months"}"
        s.average?.let { a -> facts += "Cycle length" to "$a days" + (if ((s.shortest ?: a) != (s.longest ?: a)) " (${s.shortest} to ${s.longest})" else "") }; if (s.good.isNotEmpty()) facts += "Bleeding" to "${s.bleed} days on average"; s.vary?.let { facts += "Rhythm" to "${s.rhythm}, differs by ${days(it)}" }
        val inside = { d: Int -> s.periods.any { p -> d in p.start..s.endOf(p) } }; val heavy = s.periods.filter { it.start >= from }.map { p -> (p.start..s.endOf(p)).count { logs[it]?.bleed == Bleed.Heavy } }; if (heavy.isNotEmpty() && logs.values.any { it.bleed != null }) facts += "Heavy days" to (if (heavy.max() == 0) "None noted" else if (heavy.min() == heavy.max()) "${heavy.max()} in each period" else "${heavy.min()} to ${heavy.max()} in a period")
        val strong = logs.values.count { (it.signs["cr"] ?: 0) >= 3 }; if (strong > 0) facts += "Strong cramps" to "on ${days(strong)}"; val between = logs.count { (d, l) -> l.bleed != null && !inside(d) }; if (between > 0) facts += "Bleeding in between" to "on ${days(between)}"
        if (adult) facts += "Birth control" to (if (way == Way.Baby) "None, trying for a baby" + (if (setup.since > 0) " since ${setup.since.date().format(MONTH)}" else "") else setup.guard.label) }
    if (kg != null && now - kg.first < 200 && bump == null) facts += "Weight and height" to "${f1(kg.second)} kg, ${f0(Hub.profile.cm.toFloat())} cm"; if (setup.known.isNotEmpty() && adult) facts += "Known" to setup.known.joinToString(", ") { it.label.substringBefore(" (") }
    pp.facts(facts)
    if (w.ask.isNotBlank()) { pp.head("My questions"); w.ask.lines().filter { it.isNotBlank() }.forEach { pp.text(it.trim(), 11f, 500, x = 54f, dot = Paper.RED); pp.gap(2f) } }
    if (flags.isNotEmpty()) { pp.head("Worth talking about"); flags.forEach { f -> pp.need(30f); pp.text(f.title, 10.5f, 650, if (f.level >= 3) Paper.WARN else Paper.INK, x = 54f, dot = if (f.level >= 2) Paper.WARN else Paper.GREY); pp.text(f.text, 9.8f, 400, Paper.GREY, x = 54f); pp.gap(4f) } }
    if (bump == null && (cyc.isNotEmpty() || s.start != null && s.day != null)) { pp.head("Cycles", 60f); pp.cycles(cyc.takeLast(14), s.start?.let { a -> if (birth == null || a > birth.over) a to (now - a + 1) else null }, all.on?.let { now - it.start + 1 } ?: last?.let { all.endOf(it) - it.start + 1 } ?: 0) }
    if (w.signs) { val l = if (bump != null || birth != null || pat.traces.isEmpty()) logs.values.flatMap { it.signs.entries }.groupBy({ it.key }, { it.value }).filter { seen(it.key) }.map { (c, v) -> Triple(c, v.size, v.average()) }.sortedByDescending { it.second }.take(12).map { (c, n, a) -> listOf(Sign.label(c), days(n), STRENGTH[Math.round(a).toInt().coerceIn(1, 3)].lowercase(), "") } else pat.traces.filter { seen(it.code) }.take(12).map { t -> val v = logs.values.mapNotNull { it.signs[t.code] }; listOf(t.label, days(t.days), if (v.isEmpty()) "" else STRENGTH[Math.round(v.average()).toInt().coerceIn(1, 3)].lowercase(), "${t.with} of ${t.of} cycles" + (t.time?.let { ", mostly ${it.replace("your ", "the ")}" } ?: "")) }
        if (l.isNotEmpty()) { pp.head("Symptoms", 60f); if (l.any { it[3].isNotEmpty() }) pp.table(listOf("What", "Noted on", "Usually", "When"), l, listOf(2.4f, 1.2f, 1.1f, 4.3f)) else pp.table(listOf("What", "Noted on", "Usually"), l.map { it.take(3) }, listOf(3f, 1.5f, 3f)) }
        val moods = logs.entries.filter { it.value.mood > 0 }; if (moods.size >= 5) { val low = moods.filter { it.value.mood <= 2 }; pp.head("Mood"); val late = low.count { s.phase(it.key) == Phase.Luteal }; pp.text("${f1(moods.map { it.value.mood }.average().toFloat())} of 5 on average, noted on ${days(moods.size)}. " + (if (low.isEmpty()) "No day was low." else "Low or awful on ${days(low.size)}" + (if (low.size >= 4 && late * 10 >= low.size * 7) ", mostly in the two weeks before the period." else ".")), 10f) } }
    if (w.records) { val r = Her.records; val nums = Kind.entries.filter { it.number }.mapNotNull { k -> r.filter { it.kind == k }.sortedByDescending { it.day }.take(4).takeIf { it.isNotEmpty() } }
        if (nums.isNotEmpty()) { pp.head("Values", 60f); pp.table(listOf("What", "Latest", "Before"), nums.map { l -> listOf(l[0].kind.label, "${l[0].said} (${withYear(l[0].day)})", l.drop(1).joinToString(", ") { "${it.said.substringBefore(' ')} (${withYear(it.day)})" }) }, listOf(2.2f, 2.7f, 4.4f)) }
        val meds = Her.tablets.map { t -> t.name + (if (t.run == 1) ", once a week" else if (t.run > 1 && t.rest > 0) ", ${t.run} days on, ${t.rest} off" else ", every day") } + r.filter { it.kind == Kind.Medicine }.map { it.title + (if (it.note.isBlank()) "" else ": ${it.note.replace('\n', ' ')}") }; if (meds.isNotEmpty()) { pp.head("Medicines"); meds.forEach { pp.text(it, 10f, x = 54f, dot = Paper.GREY) } }
        val rest = r.filter { !it.kind.number && it.kind != Kind.Medicine }.sortedByDescending { it.day }; if (rest.isNotEmpty()) { pp.head("Findings, vaccines and operations"); rest.forEach { x -> pp.text("${withYear(x.day)}  ${x.kind.label}: ${x.title}" + (if (x.note.isBlank()) "" else ". ${x.note.replace('\n', ' ')}"), 10f, x = 54f, dot = Paper.GREY); pp.gap(1.5f) } } }
    val old = Her.bumps.filter { !it.going && it.over > 0 && it != birth }; if (w.before && old.isNotEmpty()) { pp.head("Earlier pregnancies"); old.sortedByDescending { it.over }.forEach { b -> pp.text("${withYear(b.over)}: " + (if (b.end == End.Born) "birth after ${b.say(b.over)}" + (if (b.cut) ", C-section" else "") else "ended after ${b.say(b.over)}"), 10f, x = 54f, dot = Paper.GREY) } }
    if (w.notes) { val n = logs.entries.filter { it.value.note.isNotBlank() }.sortedByDescending { it.key }; if (n.isNotEmpty()) { pp.head("Notes"); n.forEach { (d, l) -> pp.need(28f); pp.text(withYear(d), 9f, 600, Paper.GREY); pp.text(l.note.trim(), 10f); pp.gap(5f) } } }
    return pp.done(name) }

@Composable
internal fun ReportPage() { val p = pal; val h = hue; val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val buzz = rememberBuzz(); var want by remember { mutableStateOf(Want(ask = Her.visits.firstOrNull { !it.done && it.day >= Hub.now }?.note ?: "")) }; val logs = Her.logs; val old = Her.bumps.any { !it.going && it != Her.birth }; val stamp = listOf(logs, Her.periods, Her.records, Her.tablets, Her.setup)
    val paper by produceState<Paper?>(null, want, stamp) { if (value != null) kotlinx.coroutines.delay(300); value = withContext(Dispatchers.Default) { runCatching { report(ctx, want) }.getOrNull() } ?: value }
    val put = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { u -> val x = paper; if (u != null && x != null) scope.launch { Say.it(if (x.save(ctx, u)) "Saved" else "Could not save there") } }
    LaunchedEffect(Unit) { Paper.clear() }
    Leaf("For your doctor", foot = { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SoftBtn("Save", Modifier.weight(1f), "down2", tall = true) { runCatching { put.launch("star-track-report-${Hub.now.date()}.pdf") }.onFailure { Say.it("No app found to save files") } }; Btn("Share", Modifier.weight(1.4f), "up2", h.period.c, h.period.ink, enabled = paper != null) { buzz.key(); scope.launch { runCatching { paper!!.share(ctx) }.onFailure { Say.it("That did not work. Try Save instead") } } } } }) {
        item("ask") { Card(Modifier.fillMaxWidth()) { Cap("edit", "My questions", h.period); Lines(want.ask, "One in each line. They stand at the top, so none gets forgotten.", Modifier.padding(top = 12.dp), 64.dp) { want = want.copy(ask = it) } } }
        item("what") { Card(Modifier.fillMaxWidth()) { Seg(listOf("3 months", "6 months", "A year"), listOf(3, 6, 12).indexOf(want.months), Modifier.fillMaxWidth()) { want = want.copy(months = listOf(3, 6, 12)[it]) }; Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(14.dp)) {
            Toggle("Symptoms and mood", "", want.signs) { want = want.copy(signs = it) }; Toggle("Values, medicines and findings", "", want.records) { want = want.copy(records = it) }; if (old) Toggle("Earlier pregnancies", "Important when you are pregnant or want to be", want.before) { want = want.copy(before = it) }; Toggle("Journal", "Everything you wrote, word for word", want.notes) { want = want.copy(notes = it) } } } }
        paper?.let { x -> x.pages.indices.forEach { i -> item("p$i") { Canvas(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color.White).aspectRatio(Paper.W / Paper.H.toFloat()).semanticsLabel("Page ${i + 1} of the report")) { drawIntoCanvas { c -> val n = c.nativeCanvas; val k = size.width / Paper.W; n.save(); n.scale(k, k); if (i < x.pages.size) x.draw(n, i); n.restore() } } } } }
        item("fine") { Fine("The file is made on your phone. Nobody gets it unless you send it.") } } }
