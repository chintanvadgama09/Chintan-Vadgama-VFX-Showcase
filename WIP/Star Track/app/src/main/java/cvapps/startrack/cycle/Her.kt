package cvapps.startrack.cycle

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cvapps.startrack.Remind
import cvapps.startrack.data.Bmi
import cvapps.startrack.data.Db
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Train
import cvapps.startrack.ui.Nav
import cvapps.startrack.ui.Page
import cvapps.startrack.ui.Tab
import org.json.JSONObject
import java.time.LocalDate

/** The Cycle section's state, in one place. Reads are plain Compose state; writes go to its own database on the app's one background thread. Friends, the widget and Android's cloud backup never see any of it. */
object Her {
    private val ui = Handler(Looper.getMainLooper()); internal val db get() = HerDb.open(Hub.app)
    /** How many changes were made on screen, and how many of them are in the database. A reload that read before all were in would put back something old. */
    @Volatile private var edits = 0; @Volatile private var kept = 0; @Volatile private var asked = false

    var ready by mutableStateOf(false); private set
    var setup by mutableStateOf(Setup()); private set
    var periods by mutableStateOf<List<Period>>(emptyList()); private set
    var logs by mutableStateOf<Map<Int, DayLog>>(emptyMap()); private set
    var bumps by mutableStateOf<List<Bump>>(emptyList()); private set
    var visits by mutableStateOf<List<Visit>>(emptyList()); private set
    var records by mutableStateOf<List<Record>>(emptyList()); private set
    var kicks by mutableStateOf<List<Kicks>>(emptyList()); private set
    var waves by mutableStateOf<List<Wave>>(emptyList()); private set
    /** What is packed, and which check-ups are done. */
    var bag by mutableStateOf<Set<String>>(emptySet()); private set
    var checks by mutableStateOf<Set<String>>(emptySet()); private set
    var tablets by mutableStateOf<List<Tablet>>(emptyList()); private set
    var own by mutableStateOf(Own()); private set
    /** The workout plans as they were before a pregnancy changed them. */
    var plans: String? = null; private set

    // ── what follows from it ──
    val story: Story by derivedStateOf { Story(periods, logs, setup, Hub.now, Bump.gaps(bumps, Hub.now)) }
    /** The section is for women, and in use once the first questions are answered. */
    val shown get() = !Hub.profile.male
    val used get() = shown && setup.done
    /** Only the year of birth is known, so somebody counts as seventeen until the year is over. */
    val age get() = LocalDate.now().year - Hub.profile.born
    val teen get() = age < 18
    /** The pregnancy that goes on. */
    val bump: Bump? get() = if (setup.way == Way.Bump) bumps.lastOrNull { it.going } else null
    /** The last birth, as long as the section is about the time after it. */
    val birth: Bump? get() = if (setup.way == Way.After) bumps.lastOrNull { it.end == End.Born } else null
    /** Days since that birth. */
    val since: Int? get() = birth?.let { Hub.now - it.over }?.takeIf { it in 0..730 }
    /** Something waits for an answer: a period nobody closed, or a sign that belongs in front of a doctor today. */
    val dot get() = story.ask && setup.way != Way.Bump || patterns.flags.any { it.level >= 3 }
    val patterns: Patterns by derivedStateOf { Patterns(story, age, bump, since) }
    val me: Me by derivedStateOf { Me(story, patterns, age, Hub.profile.name, bump, since, before()?.let { Bmi.of(it, Hub.profile.cm) }) }
    /** Weight before the pregnancy, null when it is not known. Without a pregnancy it is the weight of today. */
    fun before(): Float? = bump.let { if (it == null) Hub.kg() else it.weight(Hub.weights) }
    /** What a pregnancy or a birth means for food and training. Null when there is nothing to look out for. */
    val carry: Carry? get() = if (!shown) null else bump?.let { Carry(it.week(Hub.now).coerceIn(0, 44), twins = it.twins, hush = own.lock) } ?: since?.takeIf { it < 400 || setup.feeds }?.let { Carry(null, it, birth!!.cut, setup.feeds, hush = own.lock) }

    // ── reading ──
    /** On the database thread. Null for men, who have no such file. */
    internal fun read(): All? = if (Hub.profile.male && !HerDb.there(Hub.app)) null else { asked = true; All(db.all()) }
    internal fun show(a: All) { setup = a.setup; periods = a.periods; logs = a.logs; bumps = a.bumps; visits = a.visits; records = a.records; kicks = a.kicks; waves = a.waves; bag = a.bag; checks = a.checks; tablets = a.tablets; own = a.own; plans = a.plans; ready = true }
    /** The profile says that this is a woman's phone: read what there is, once. */
    internal fun wake() { if (!asked) { asked = true; Hub.io.execute { runCatching { reload() } } } }
    /** On the database thread, after something changed underneath the screen. */
    internal fun reload() { val seen = kept; val a = All(if (HerDb.there(Hub.app)) db.all() else emptyList()); ui.post { if (seen != edits) Hub.io.execute { runCatching { reload() } } else { show(a); Hub.again(); Remind.plan(Hub.app) } } }

    // ── writing ──
    private fun save(k: String, v: String, plan: Boolean = false) { edits++; val now = System.currentTimeMillis()
        // Never older than what is there, even if the other phone's clock runs ahead.
        Hub.io.execute { runCatching { val r = Row(k, v, maxOf(now, (db.row(k)?.at ?: 0) + 1)); db.put(r); if (!r.local && HerSync.active) { db.queue(k); HerSync.poke() } }; kept++; if (plan) runCatching { Remind.plan(Hub.app) } } }
    fun id() = Db.gid()

    fun put(d: Int, l: DayLog) { if (l == (logs[d] ?: DayLog.NONE)) return; logs = if (l.empty) logs - d else logs + (d to l); save("d$d", l.write()) }
    fun day(d: Int) = logs[d] ?: DayLog.NONE
    fun set(s: Setup) { setup = s; save("setup", s.write(), true); Hub.again() }
    /** Gives back what undoes it. */
    fun periods(l: List<Period>): () -> Unit { val was = periods; periods = Period.clean(l); save("periods", Period.write(periods), true); return { periods = was; save("periods", Period.write(was), true) } }
    fun bumps(l: List<Bump>) { bumps = l; save("bumps", Bump.write(l), true); Hub.again() }
    fun put(v: Visit) { visits = (visits.filter { it.id != v.id } + v).sortedBy { it.day * 1440L + it.min }; save("visits", Visit.write(visits), true) }
    fun drop(v: Visit): () -> Unit { visits = visits.filter { it.id != v.id }; save("visits", Visit.write(visits), true); return { put(v) } }
    fun put(r: Record) { records = (records.filter { it.id != r.id } + r).sortedByDescending { it.day }; save("records", Record.write(records)) }
    fun drop(r: Record): () -> Unit { records = records.filter { it.id != r.id }; save("records", Record.write(records)); return { put(r) } }
    /** One that goes on has no seconds yet. */
    fun kicks(l: List<Kicks>): () -> Unit { val was = kicks; kicks = l; save("kicks", Kicks.write(l)); return { kicks(was) } }
    fun waves(l: List<Wave>): () -> Unit { val was = waves; waves = l; save("waves", Wave.write(l)); return { waves(was) } }
    fun bag(l: Set<String>) { bag = l; save("bag", Row.write(l)) }
    fun pack(id: String) = bag(if (id in bag) bag - id else bag + id)
    fun check(id: String) { checks = if (id in checks) checks - id else checks + id; save("checks", Row.write(checks)) }
    fun put(t: Tablet) { tablets = if (tablets.any { it.id == t.id }) tablets.map { if (it.id == t.id) t else it } else tablets + t; save("tablets", Tablet.write(tablets), true) }
    fun drop(t: Tablet): () -> Unit { val was = tablets; tablets = tablets.filter { it.id != t.id }; save("tablets", Tablet.write(tablets), true); return { tablets = was; save("tablets", Tablet.write(was), true) } }
    fun set(o: Own) { own = o; save("-own", o.write(), true) }
    /** What a reminder was tapped for: "cycle", or a page after a colon. */
    fun open(what: String) { if (Hub.profile.male) return; Nav.stack.clear(); if (Nav.tab != Tab.Cycle) Nav.go(Tab.Cycle); val at = when (what.substringAfter(':', "")) { "log" -> At.Day(Hub.now); "breast" -> At.Topic("breastcheck"); "week" -> At.Weeks(); "visits" -> At.Visits(); "tablets" -> At.Tablets(); else -> null }; if (at != null && used) Nav.open(Page.Her(at)) }
    /** Takes an old report off the phone. */
    fun tidy(ctx: Context) = Paper.tidy(ctx)
    internal fun plans(s: String?) { plans = s; save("-plans", s ?: "") }

    // ── periods ──
    /** Bleeding counts as a period: not in a pregnancy, and not in the first six weeks after a birth. */
    fun counts(d: Int) = setup.way != Way.Bump && birth.let { it == null || d - it.over > 42 }
    fun begin(d: Int) = periods(Period.begin(periods, d))
    fun finish(d: Int) = periods(Period.finish(periods, d))
    /** Writes down how much it bleeds. When that begins a period, what comes back takes it out again. */
    fun bleed(d: Int, b: Bleed?): (() -> Unit)? { put(d, day(d).copy(bleed = b)); if (b == null || b == Bleed.Spot || !counts(d)) return null; val l = Period.flow(periods, d, Hub.now); if (l == periods) return null; val new = l.size > periods.size; val undo = periods(l); return if (new) undo else null }

    // ── the big changes ──
    fun way(w: Way) { if (w == setup.way) return; set(setup.copy(way = w, since = if (w == Way.Baby && setup.since == 0) Hub.now else setup.since)) }
    /** A pregnancy begins, or its date is put right. */
    fun expect(b: Bump) { val new = bumps.none { it.going }; bumps(bumps.filter { !it.going } + b); if (new) { checks = emptySet(); save("checks", ""); bag(emptySet()) }; set(setup.copy(way = Way.Bump, done = true)) }
    /** The baby is there. */
    fun born(d: Int, cut: Boolean, feeds: Boolean, name: String) { val old = bumps.lastOrNull { it.end == End.Born && kotlin.math.abs(it.over - d) < 200 }; val b = bump ?: old ?: Bump(d); bumps(bumps.filter { !it.going && it != old } + b.copy(over = d, end = End.Born, cut = cut, name = name.trim())); set(setup.copy(way = Way.After, feeds = feeds, guard = Guard.None, since = 0, done = true)) }
    /** It ended without one. Nothing about it is shown again. */
    fun lost(d: Int) { val b = bump ?: return; bumps(bumps.filter { !it.going } + b.copy(over = d, end = End.Lost)); set(setup.copy(way = Way.Track, since = 0)) }
    /** Set up by mistake: as if it had never been written down. */
    fun mistake() { bumps(bumps.filter { !it.going }); set(setup.copy(way = Way.Track)); Train.back() }

    // ── in and out ──
    /** On the database thread: everything for the backup file. */
    internal fun file(): JSONObject? = if (HerDb.there(Hub.app)) Row.file(db.all()) else null
    /** On the database thread: adds what a file has. What is here already stays, lists are put together. */
    internal fun take(o: JSONObject): Int { var n = 0; val now = System.currentTimeMillis(); asked = true; db.batch { for (r in Row.file(o, 1L)) { val old = db.row(r.k); val here = old?.takeIf { it.v.isNotEmpty() }; if (here != null && r.day != null) continue // a day written down here stays as it is
                val m = Row.merge(here, r, true, now) ?: continue; if (m.v == here?.v) continue; db.put(Row(r.k, m.v, maxOf(now, (old?.at ?: 0) + 1))); if (HerSync.active) db.queue(r.k); if (r.day != null) n++ } }
        reload(); if (HerSync.active) HerSync.poke(); return n }
    /** Everything of the section, gone from this phone. The file itself is deleted. */
    internal fun wipe() { ui.post { edits++; Hub.io.execute { runCatching { HerDb.destroy(Hub.app) }; kept++; runCatching { Remind.plan(Hub.app) } }; show(All(emptyList())); asked = !Hub.profile.male; Hub.again() } }
}

/** A pregnancy, or the time after a birth, as food and training need to know it. [week] is null once the baby is there, [days] is null before. */
class Carry(val week: Int?, val days: Int? = null, val cut: Boolean = false, val feeds: Boolean = false, val twins: Boolean = false, /** The section is locked: other pages then only say that something is different, not what. */ val hush: Boolean = false) {
    val pregnant get() = week != null
    /** Extra food a day. After a birth only for somebody who breastfeeds. With twins about 300 for each of them (ACOG). */
    val kcal: Int get() = if (week != null) (if (twins && week >= 14) 600 else Grow.kcal(week)) else if (feeds) Grow.nursing((days ?: 0) / 30) else 0
    /** Extra protein (ICMR-NIN 2020): while breastfeeding 16.9 g in the first six months, then 13.2 g. */
    val protein: Int get() = if (week != null) Grow.protein(week) else if (!feeds) 0 else (days ?: 0).let { if (it < 183) 17 else if (it < 390) 13 else 0 }
    /** Neither eating less nor going without food for hours is for now. */
    val gentle get() = pregnant || feeds || (days ?: 999) < 84
}
