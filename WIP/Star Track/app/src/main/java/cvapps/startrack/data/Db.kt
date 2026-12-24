package cvapps.startrack.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

enum class Meal(val label: String, val icon: String, val share: Float) { Breakfast("Breakfast", "sunrise", .25f), Lunch("Lunch", "sun", .35f), Snacks("Snacks", "cookie", .1f), Dinner("Dinner", "moon", .3f);
    companion object { fun now(h: Int = java.time.LocalTime.now().hour) = when (h) { in 4..10 -> Breakfast; in 11..15 -> Lunch; in 16..18 -> Snacks; else -> Dinner } } }

/** One thing eaten. Its nutrients are stored with it, so editing a food later does not rewrite history. */
class Entry(val id: Long, val day: Int, val meal: Meal, val food: String, val name: String, val amount: Float, val ml: Boolean, val n: Nutri, val at: Long, val score: Float?, /** The same on every phone. */ val gid: String = "") {
    fun with(id: Long = this.id, day: Int = this.day, meal: Meal = this.meal, amount: Float = this.amount, n: Nutri = this.n, gid: String = this.gid) = Entry(id, day, meal, food, name, amount, ml, n, at, score, gid)
}
/** An activity. [x] is the workout behind it, as text, when it was one: see Workout. */
class Move(val id: Long, val day: Int, val name: String, val mins: Int, val kcal: Int, val gid: String = "", val x: String = "")
/** One change that still has to be uploaded. [k] is a letter for the kind and then the id; [n] tells a newer change to the same thing from an older one. */
class Todo(val k: String, val day: Int, val n: Long)

class Db private constructor(ctx: Context) : SQLiteOpenHelper(ctx, "startrack.db", null, 4) {
    override fun onConfigure(db: SQLiteDatabase) { db.enableWriteAheadLogging() }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE foods(id TEXT PRIMARY KEY, name TEXT, brand TEXT, cat TEXT, ml INTEGER, serving TEXT, grams REAL, flags TEXT, n TEXT, barcode TEXT, ingredients TEXT, made INTEGER)")
        db.execSQL("CREATE TABLE log(id INTEGER PRIMARY KEY AUTOINCREMENT, day INTEGER, meal INTEGER, food TEXT, name TEXT, amount REAL, ml INTEGER, n TEXT, at INTEGER, score REAL, gid TEXT)")
        db.execSQL("CREATE INDEX log_day ON log(day)")
        db.execSQL("CREATE TABLE weight(day INTEGER PRIMARY KEY, kg REAL)")
        db.execSQL("CREATE TABLE water(day INTEGER PRIMARY KEY, ml INTEGER)")
        db.execSQL("CREATE TABLE move(id INTEGER PRIMARY KEY AUTOINCREMENT, day INTEGER, name TEXT, mins INTEGER, kcal INTEGER, gid TEXT, x TEXT)")
        db.execSQL(GOAL)
        queue(db)
    }
    override fun onUpgrade(db: SQLiteDatabase, from: Int, to: Int) {
        if (from < 3) db.execSQL(GOAL)
        if (from < 2) {
            // Made from the row itself, so two phones restored from the same backup end up with the same ids.
            db.execSQL("ALTER TABLE log ADD COLUMN gid TEXT"); db.execSQL("UPDATE log SET gid = 'a' || at || '_' || id")
            db.execSQL("ALTER TABLE move ADD COLUMN gid TEXT"); db.execSQL("UPDATE move SET gid = 'b' || day || '_' || id")
            queue(db)
        } else if (from < 3) triggers(db, TABLES.filter { it.first == "goal" })
        if (from < 4) db.execSQL("ALTER TABLE move ADD COLUMN x TEXT")
    }
    /** Triggers note every change, whichever part of the app made it, so nothing can miss the upload. They are silent until you sign in, and while downloaded changes are written. */
    private fun queue(db: SQLiteDatabase) {
        db.execSQL("CREATE UNIQUE INDEX log_gid ON log(gid)"); db.execSQL("CREATE UNIQUE INDEX move_gid ON move(gid)")
        db.execSQL("CREATE TABLE kv(k TEXT PRIMARY KEY, v TEXT)"); db.execSQL("CREATE TABLE todo(k TEXT PRIMARY KEY, day INTEGER, n INTEGER)")
        triggers(db, TABLES)
    }
    private fun triggers(db: SQLiteDatabase, l: List<Triple<String, String, String>>) {
        for ((t, id, day) in l) for (on in listOf("INSERT", "UPDATE", "DELETE")) { val r = if (on == "DELETE") "OLD" else "NEW"
            db.execSQL("CREATE TRIGGER q_${t}_$on AFTER $on ON $t WHEN (SELECT v FROM kv WHERE k = 'sync') = '1' BEGIN INSERT OR REPLACE INTO todo(k, day, n) VALUES(${id.replace("X.", "$r.")}, ${day.replace("X.", "$r.")}, (SELECT IFNULL(MAX(n), 0) + 1 FROM todo)); END") }
    }
    private val GOAL = "CREATE TABLE goal(day INTEGER, hid TEXT, v REAL, PRIMARY KEY(day, hid))"
    private val TABLES = listOf(Triple("log", "'e' || X.gid", "X.day"), Triple("move", "'a' || X.gid", "X.day"), Triple("weight", "'w' || X.day", "X.day"), Triple("water", "'h' || X.day", "X.day"), Triple("foods", "'f' || X.id", "0"), Triple("goal", "'g' || X.day || '_' || X.hid", "X.day"))

    private fun <T> all(sql: String, f: (Cursor) -> T): List<T> = readableDatabase.rawQuery(sql, null).use { c -> val o = ArrayList<T>(c.count); while (c.moveToNext()) o += f(c); o }
    fun foods() = all("SELECT * FROM foods ORDER BY made DESC") { c -> Food(c.getString(0), c.getString(1), "", c.getString(3), c.getInt(4) == 1, c.getString(5), c.getFloat(6), c.getString(7) ?: "", Nutri.decode(c.getString(8)), c.getString(2) ?: "", c.getString(9), c.getString(10), c.getLong(11)) }
    fun log(day: Int? = null) = all("SELECT * FROM log ${if (day != null) "WHERE day = $day " else ""}ORDER BY day, at") { c -> Entry(c.getLong(0), c.getInt(1), Meal.entries[c.getInt(2).coerceIn(0, 3)], c.getString(3) ?: "", c.getString(4), c.getFloat(5), c.getInt(6) == 1, Nutri.decode(c.getString(7)), c.getLong(8), if (c.isNull(9)) null else c.getFloat(9), c.getString(10) ?: "") }
    fun weight() = all("SELECT day, kg FROM weight ORDER BY day") { it.getInt(0) to it.getFloat(1) }
    fun water() = all("SELECT day, ml FROM water") { it.getInt(0) to it.getInt(1) }
    fun weightOn(day: Int) = all("SELECT kg FROM weight WHERE day = $day") { it.getFloat(0) }.firstOrNull()
    fun waterOn(day: Int) = all("SELECT ml FROM water WHERE day = $day") { it.getInt(0) }.firstOrNull()
    fun food(id: String) = foods().firstOrNull { it.id == id }
    fun moves(day: Int? = null) = all("SELECT * FROM move ${if (day != null) "WHERE day = $day " else ""}ORDER BY id") { Move(it.getLong(0), it.getInt(1), it.getString(2), it.getInt(3), it.getInt(4), it.getString(5) ?: "", it.getString(6) ?: "") }
    /** Days with something in the food log. */
    fun days(): Set<Int> = all("SELECT DISTINCT day FROM log") { it.getInt(0) }.toSet()
    /** How far each goal of the plan got, per day. */
    fun goals(day: Int? = null) = all("SELECT day, hid, v FROM goal ${if (day != null) "WHERE day = $day" else ""}") { Triple(it.getInt(0), it.getString(1), it.getFloat(2)) }
    fun goalOn(day: Int, hid: String) = readableDatabase.rawQuery("SELECT v FROM goal WHERE day = $day AND hid = ?", arrayOf(hid)).use { if (it.moveToFirst()) it.getFloat(0) else null }
    fun goal(day: Int, hid: String, v: Float?) { if (v == null || v <= 0f) writableDatabase.delete("goal", "day=$day AND hid=?", arrayOf(hid)) else writableDatabase.insertWithOnConflict("goal", null, ContentValues().apply { put("day", day); put("hid", hid); put("v", v) }, SQLiteDatabase.CONFLICT_REPLACE) }

    // ── small notes, and the upload queue ──
    fun kv(k: String): String? = readableDatabase.rawQuery("SELECT v FROM kv WHERE k = ?", arrayOf(k)).use { if (it.moveToFirst()) it.getString(0) else null }
    fun kv(k: String, v: String?) { if (v == null) writableDatabase.delete("kv", "k=?", arrayOf(k)) else writableDatabase.insertWithOnConflict("kv", null, ContentValues().apply { put("k", k); put("v", v) }, SQLiteDatabase.CONFLICT_REPLACE) }
    /** A small set of ids. Null when it was never written. */
    fun ids(k: String): Set<String>? = kv(k)?.split(',')?.filter { it.isNotEmpty() }?.toSet()
    fun ids(k: String, v: Collection<String>) = kv(k, v.joinToString(",") + ",")
    fun todo() = all("SELECT k, day, n FROM todo ORDER BY n") { Todo(it.getString(0), it.getInt(1), it.getLong(2)) }
    fun queue(k: String, day: Int = 0) = writableDatabase.execSQL("INSERT OR REPLACE INTO todo(k, day, n) VALUES(?, ?, (SELECT IFNULL(MAX(n), 0) + 1 FROM todo))", arrayOf<Any>(k, day))
    /** Ticks off what was uploaded. Something changed again in the meantime has a newer number and stays. */
    fun done(l: List<Todo>) = batch { l.forEach { writableDatabase.delete("todo", "k=? AND n=${it.n}", arrayOf(it.k)) } }
    /** Runs [f] without noting its changes for upload: they came from there. */
    fun <T> quietly(f: () -> T): T { val was = kv("sync"); var r: T? = null; batch { kv("sync", null); r = f(); kv("sync", was) }; @Suppress("UNCHECKED_CAST") return r as T }
    fun wipe() = quietly { listOf("log", "move", "weight", "water", "foods", "goal", "todo").forEach { writableDatabase.delete(it, null, null) } }


    fun put(f: Food) = writableDatabase.insertWithOnConflict("foods", null, ContentValues().apply { put("id", f.id); put("name", f.name); put("brand", f.brand); put("cat", f.cat); put("ml", if (f.ml) 1 else 0); put("serving", f.serving); put("grams", f.grams); put("flags", f.flags); put("n", f.n.encode()); put("barcode", f.barcode); put("ingredients", f.ingredients); put("made", f.made) }, SQLiteDatabase.CONFLICT_REPLACE)
    fun dropFood(id: String) = writableDatabase.delete("foods", "id=?", arrayOf(id))
    fun put(e: Entry): Long = writableDatabase.insertWithOnConflict("log", null, ContentValues().apply { if (e.id > 0) put("id", e.id); put("day", e.day); put("meal", e.meal.ordinal); put("food", e.food); put("name", e.name); put("amount", e.amount); put("ml", if (e.ml) 1 else 0); put("n", e.n.encode()); put("at", e.at); put("score", e.score); put("gid", e.gid.ifEmpty { gid() }) }, SQLiteDatabase.CONFLICT_REPLACE)
    fun dropEntry(id: Long) = writableDatabase.delete("log", "id=$id", null)
    fun weight(day: Int, kg: Float?) { if (kg == null) writableDatabase.delete("weight", "day=$day", null) else writableDatabase.insertWithOnConflict("weight", null, ContentValues().apply { put("day", day); put("kg", kg) }, SQLiteDatabase.CONFLICT_REPLACE) }
    fun water(day: Int, ml: Int) { writableDatabase.insertWithOnConflict("water", null, ContentValues().apply { put("day", day); put("ml", ml) }, SQLiteDatabase.CONFLICT_REPLACE) }
    fun put(m: Move): Long = writableDatabase.insertWithOnConflict("move", null, ContentValues().apply { if (m.id > 0) put("id", m.id); put("day", m.day); put("name", m.name); put("mins", m.mins); put("kcal", m.kcal); put("gid", m.gid.ifEmpty { gid() }); put("x", m.x) }, SQLiteDatabase.CONFLICT_REPLACE)
    fun dropMove(id: Long) = writableDatabase.delete("move", "id=$id", null)
    companion object {
        @Volatile private var one: Db? = null
        /** The one database of this process, shared by the app, the reminders and the widget. It is never closed. */
        @Synchronized fun open(ctx: Context) = one ?: Db(ctx.applicationContext).also { one = it }
        fun gid() = java.lang.Long.toString(System.currentTimeMillis(), 36) + java.util.UUID.randomUUID().toString().take(8)
    }
    fun batch(f: () -> Unit) { val d = writableDatabase; d.beginTransaction(); try { f(); d.setTransactionSuccessful() } finally { d.endTransaction() } }
}
