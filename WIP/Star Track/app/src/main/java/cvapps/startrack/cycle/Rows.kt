package cvapps.startrack.cycle

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.Immutable
import cvapps.startrack.data.Mode
import org.json.JSONArray
import org.json.JSONObject

/** One thing kept: a day ("d20443"), or a list such as "periods", as text and when it was last changed. An empty text means that it was removed. A name with a minus in front never leaves this phone. */
class Row(val k: String, val v: String, val at: Long) {
    val day: Int? get() = if (k.length > 1 && k[0] == 'd' && k[1].isDigit()) k.drop(1).toIntOrNull() else null
    val local get() = k[0] == '-'
    /** Newer than [o]. Two changes in the same millisecond need an order too, and the same one on every phone. */
    fun after(o: Row) = at > o.at || at == o.at && v > o.v
    companion object {
        /** What another phone or a file says about something that is here already. Null when nothing has to change. The newer one counts. The [first] time two phones meet, lists of both are put together. */
        fun merge(here: Row?, there: Row, first: Boolean, now: Long): Row? { if (here == null || here.v.isEmpty() && here.at <= there.at) return if (there.v.isEmpty() && here == null) null else there
            if (first && here.v.isNotEmpty() && there.v.isNotEmpty() && here.v != there.v) both(here, there)?.let { v -> return if (v == there.v) there else Row(here.k, v, maxOf(now, here.at, there.at) + 1) }
            return if (there.v != here.v && there.after(here)) there else null }
        /** The account has something older than what is [here], because a phone that was offline wrote over it. Then this has to go up once more, or the two phones would never agree. */
        fun owed(here: Row?, there: Row) = here != null && here.v != there.v && !there.after(here)
        private fun both(a: Row, b: Row): String? { val (new, old) = if (a.at >= b.at) a to b else b to a
            fun <T> join(read: (String) -> List<T>, id: (T) -> Any): List<T> { val n = read(new.v); val ids = n.map(id).toSet(); return n + read(old.v).filter { id(it) !in ids } }
            return when (a.k) { "periods" -> Period.write(Period.clean(Period.read(new.v) + Period.read(old.v))); "visits" -> Visit.write(join(Visit::read) { it.id }); "records" -> Record.write(join(Record::read) { it.id }.sortedByDescending { it.day }); "kicks" -> Kicks.write(join(Kicks::read) { it.at }.sortedBy { it.at }); "waves" -> Wave.write(join(Wave::read) { it.at }.sortedBy { it.at }); "tablets" -> Tablet.write(join(Tablet::read) { it.id })
                "bumps" -> Bump.write(join(Bump::list) { (it.due + 60) / 120 }.sortedBy { it.due }); "bag", "checks" -> write((read(new.v) + read(old.v)).toSortedSet())
                else -> null } }
        fun write(l: Collection<String>): String = if (l.isEmpty()) "" else JSONArray(l).toString()
        fun read(s: String?): Set<String> = runCatching { val a = JSONArray(s ?: "[]"); (0 until a.length()).map { a.getString(it) }.toSet() }.getOrDefault(emptySet())

        /** All of it as one readable object for the backup file, days by their date. */
        fun file(l: List<Row>): JSONObject? { val o = JSONObject(); val days = JSONObject()
            for (r in l.sortedBy { it.k }) { if (r.local || r.v.isEmpty()) continue; val v: Any = runCatching { if (r.v[0] == '[') JSONArray(r.v) else JSONObject(r.v) }.getOrNull() ?: continue; val d = r.day; if (d != null) days.put(java.time.LocalDate.ofEpochDay(d.toLong()).toString(), v) else o.put(r.k, v) }
            if (days.length() > 0) o.put("days", days); return if (o.length() == 0) null else o }
        /** And back. Only names that are known get in, and every text is read and written once, so nothing broken does. */
        fun file(o: JSONObject, at: Long): List<Row> = buildList {
            o.optJSONObject("days")?.let { j -> j.keys().forEach { k -> runCatching { val d = java.time.LocalDate.parse(k).toEpochDay().toInt(); val v = DayLog.read(j.getJSONObject(k).toString()).write(); if (v.isNotEmpty()) add(Row("d$d", v, at)) } } }
            for ((k, tidy) in LISTS) o.opt(k)?.let { x -> val v = tidy(x.toString()); if (v.isNotEmpty() && v != "[]") add(Row(k, v, at)) } }
        /** Every list there is, and how to clean up what comes from a file. */
        val LISTS: Map<String, (String) -> String> = mapOf("setup" to { s -> Setup.read(s).write() }, "periods" to { s -> Period.write(Period.read(s)) }, "bumps" to { s -> Bump.write(Bump.list(s)) }, "visits" to { s -> Visit.write(Visit.read(s)) }, "records" to { s -> Record.write(Record.read(s)) }, "kicks" to { s -> Kicks.write(Kicks.read(s)) }, "waves" to { s -> Wave.write(Wave.read(s)) },
            "bag" to { s -> write(read(s)) }, "checks" to { s -> write(read(s)) }, "tablets" to { s -> Tablet.write(Tablet.read(s)) })
    }
}

/** A reminder and the time of day it comes. */
enum class Ring(val code: String, val label: String, val sub: String, val at: Int) {
    Soon("soon", "Period coming up", "Two days before it is likely to start", 9 * 60), Egg("egg", "Fertile days begin", "On the first of them", 9 * 60), Daily("day", "Daily check-in", "Only when nothing is written down yet", 21 * 60),
    Breast("breast", "Monthly breast check", "A week after your period starts", 10 * 60), Week("week", "A new week of your pregnancy", "Once a week, with what is new", 9 * 60), Visit("visit", "Appointments", "The evening before", 18 * 60)
}

/** How this phone treats the section. It is never synced and in no file: every phone decides for itself. */
@Immutable data class Own(/** Ask for the fingerprint or PIN before showing anything. */ val lock: Boolean = false, /** One line on the Home tab. */ val home: Boolean = false, /** Reminders may say what they are about. */ val plain: Boolean = false, val rings: Map<Ring, Pair<Boolean, Int>> = emptyMap(), /** Seconds to hold in the pelvic floor exercise. */ val hold: Int = 2,
    /** The part of a pregnancy the workout plans were last made to fit ([Gentle.mark]), and whether that still has to be told. */ val plan: String = "", val news: Boolean = false,
    /** She stopped the locked copy on this phone herself, so nothing asks her to open it. */ val alone: Boolean = false,
    /** Plans she made new herself after a pregnancy, while others still wait to be asked about. */ val free: Set<Mode> = emptySet()) {
    fun on(r: Ring) = rings[r]?.first == true
    fun at(r: Ring) = rings[r]?.second ?: r.at
    fun with(r: Ring, on: Boolean, at: Int = at(r)) = copy(rings = rings + (r to (on to at)))
    fun write(): String = JSONObject().put("lock", lock).put("home", home).put("plain", plain).put("hold", hold).put("plan", plan).put("news", news).put("alone", alone).put("free", JSONArray(free.map { it.name })).put("rings", JSONObject().also { o -> rings.forEach { (r, v) -> o.put(r.code, JSONArray(listOf(if (v.first) 1 else 0, v.second))) } }).toString()
    companion object { fun read(s: String?): Own = runCatching { val o = JSONObject(s!!); val j = o.optJSONObject("rings"); Own(o.optBoolean("lock"), o.optBoolean("home"), o.optBoolean("plain"), Ring.entries.mapNotNull { r -> j?.optJSONArray(r.code)?.let { a -> r to ((a.getInt(0) == 1) to a.getInt(1).coerceIn(0, 1439)) } }.toMap(), o.optInt("hold", 2), o.optString("plan"), o.optBoolean("news"), o.optBoolean("alone"), Mode.entries.filter { m -> o.optJSONArray("free")?.let { a -> (0 until a.length()).any { a.optString(it) == m.name } } == true }.toSet()) }.getOrDefault(Own()) }
}

/** Everything that is kept, read at once. */
class All(rows: List<Row>) {
    private val m = rows.filter { it.day == null }.associate { it.k to it.v }
    val logs: Map<Int, DayLog> = rows.mapNotNull { r -> r.day?.let { d -> DayLog.read(r.v).takeIf { !it.empty }?.let { d to it } } }.toMap()
    val setup = Setup.read(m["setup"]); val periods = Period.read(m["periods"]); val bumps = Bump.list(m["bumps"]); val visits = Visit.read(m["visits"]); val records = Record.read(m["records"]); val kicks = Kicks.read(m["kicks"]); val waves = Wave.read(m["waves"])
    val bag = Row.read(m["bag"]); val checks = Row.read(m["checks"]); val tablets = Tablet.read(m["tablets"]); val own = Own.read(m["-own"]); /** The workout plans from before a pregnancy. */ val plans = m["-plans"]?.ifEmpty { null }
    fun story(now: Int) = Story(periods, logs, setup, now, Bump.gaps(bumps, now))
}

/** Her own database, apart from the diary: a small file that Android's cloud backup leaves alone (res/xml/backup.xml) and that can be deleted by itself. */
internal class HerDb private constructor(ctx: Context) : SQLiteOpenHelper(ctx, FILE, null, 1) {
    override fun onConfigure(db: SQLiteDatabase) { db.enableWriteAheadLogging() }
    override fun onCreate(db: SQLiteDatabase) { db.execSQL("CREATE TABLE row(k TEXT PRIMARY KEY, v TEXT NOT NULL, at INTEGER NOT NULL)"); db.execSQL("CREATE TABLE todo(k TEXT PRIMARY KEY, n INTEGER NOT NULL)") }
    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) {}
    fun all(): List<Row> = readableDatabase.rawQuery("SELECT k, v, at FROM row", null).use { c -> val o = ArrayList<Row>(c.count); while (c.moveToNext()) o += Row(c.getString(0), c.getString(1), c.getLong(2)); o }
    fun row(k: String): Row? = readableDatabase.rawQuery("SELECT v, at FROM row WHERE k = ?", arrayOf(k)).use { if (it.moveToFirst()) Row(k, it.getString(0), it.getLong(1)) else null }
    fun put(r: Row) { writableDatabase.insertWithOnConflict("row", null, ContentValues().apply { put("k", r.k); put("v", r.v); put("at", r.at) }, SQLiteDatabase.CONFLICT_REPLACE) }
    fun drop(k: String) { writableDatabase.delete("row", "k=?", arrayOf(k)) }
    // ── what still has to go up ──
    fun queue(k: String) = writableDatabase.execSQL("INSERT OR REPLACE INTO todo(k, n) VALUES(?, (SELECT IFNULL(MAX(n), 0) + 1 FROM todo))", arrayOf<Any>(k))
    fun todo(): List<Pair<String, Long>> = readableDatabase.rawQuery("SELECT k, n FROM todo ORDER BY n", null).use { c -> val o = ArrayList<Pair<String, Long>>(); while (c.moveToNext()) o += c.getString(0) to c.getLong(1); o }
    /** Ticks off what arrived. What changed again meanwhile has a newer number and stays. */
    fun done(l: List<Pair<String, Long>>) = batch { l.forEach { (k, n) -> writableDatabase.delete("todo", "k=? AND n=$n", arrayOf(k)) } }
    fun quiet() { writableDatabase.delete("todo", null, null) }
    fun batch(f: () -> Unit) { val d = writableDatabase; d.beginTransaction(); try { f(); d.setTransactionSuccessful() } finally { d.endTransaction() } }
    companion object {
        const val FILE = "cycle.db"
        @Volatile private var one: HerDb? = null
        @Synchronized fun open(ctx: Context) = one ?: HerDb(ctx.applicationContext).also { one = it }
        fun there(ctx: Context) = ctx.getDatabasePath(FILE).exists()
        /** Deletes the file itself, so that nothing of it is left behind in free pages. */
        @Synchronized fun destroy(ctx: Context) { runCatching { one?.close() }; one = null; ctx.applicationContext.deleteDatabase(FILE) }
    }
}
