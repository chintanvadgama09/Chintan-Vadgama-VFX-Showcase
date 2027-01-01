package cvapps.expense.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import java.time.LocalDate

// ── language ──────────────────────────────────────────────────
val LANGS = listOf("en" to "English", "hi" to "हिन्दी", "gu" to "ગુજરાતી")

object Lang {
    /** Snapshot state: everything that calls t() re-renders when the language changes. */
    var idx by mutableIntStateOf(0)
    val code get() = LANGS[idx].first
    fun set(code: String?) { idx = LANGS.indexOfFirst { it.first == code }.coerceAtLeast(0) }
    internal val loc get() = LOCS[idx]
}

fun t(key: String, vararg vars: Pair<String, Any?>): String {
    val e = DICT[key] ?: return key
    var s = e.getOrNull(Lang.idx) ?: e[0]
    for ((k, v) in vars) s = s.replace("{$k}", v.toString())
    return s
}

// ── entries ───────────────────────────────────────────────────
/** Dates are stored as "YYYY-MM-DD", exactly like the web app; the ints are for fast maths. */
class Txn(
    val id: String, val income: Boolean, val amount: Double, val category: String,
    val date: String, val method: String, val note: String, val createdAt: Long,
    /** Added by itself from a payment message. */
    val auto: Boolean = false,
    /** Your share of something in this trip. Worked out from the trip every time, never stored as an entry of its own. */
    val trip: String = "",
) {
    /** Days since 1970. */
    val day: Int = runCatching { LocalDate.parse(date).toEpochDay().toInt() }.getOrDefault(0)
    val dom: Int = date.substring(8, 10).toIntOrNull() ?: 1
    /** Months since year 0. */
    val mi: Int = (date.substring(0, 4).toIntOrNull() ?: 1970) * 12 + (date.substring(5, 7).toIntOrNull() ?: 1) - 1

    fun copy(id: String = this.id, income: Boolean = this.income, amount: Double = this.amount, category: String = this.category, date: String = this.date, method: String = this.method, note: String = this.note, createdAt: Long = this.createdAt, auto: Boolean = this.auto) =
        Txn(id, income, amount, category, date, method, note, createdAt, auto, trip)
    /** The entry inside the trip this stands for. */
    val cost get() = id.substringAfterLast(':')

    fun toMap(withId: Boolean): Map<String, Any> = buildMap {
        if (withId) put("id", id)
        put("type", if (income) "income" else "expense")
        put("amount", amount); put("category", category); put("date", date)
        put("method", method); put("note", note); put("createdAt", createdAt); if (auto) put("auto", true)
    }

    override fun equals(other: Any?) = other is Txn && id == other.id && income == other.income && amount == other.amount &&
        category == other.category && date == other.date && method == other.method && note == other.note && createdAt == other.createdAt && auto == other.auto && trip == other.trip
    override fun hashCode() = id.hashCode()

    companion object {
        private val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
        fun from(m: Map<String, Any?>, id: String? = m["id"] as? String): Txn? {
            val amount = (m["amount"] as? Number)?.toDouble() ?: (m["amount"] as? String)?.toDoubleOrNull() ?: return null
            val date = m["date"] as? String ?: return null
            val type = m["type"] as? String
            if (id.isNullOrEmpty() || !DATE.matches(date) || !(amount > 0) || (type != "expense" && type != "income")) return null
            return Txn(id, type == "income", amount, m["category"] as? String ?: "other", date, m["method"] as? String ?: "",
                m["note"] as? String ?: "", (m["createdAt"] as? Number)?.toLong() ?: 0L, m["auto"] == true)
        }
    }
}

/** Your share of every expense in this trip, as entries for the lists, totals and charts. Only when both count in the same currency. */
fun Trip.shares(cur: String): List<Txn> = if (this.cur != cur || me.isEmpty()) emptyList() else items.mapNotNull { x ->
    val v = if (x.pay) 0.0 else x.split[me] ?: 0.0
    if (v <= 0) null else Txn("trip:$id:${x.id}", false, v, x.category, x.date, "", x.note, x.at, trip = id)
}

val BY_DATE: Comparator<Txn> = compareByDescending<Txn> { it.day }.thenByDescending { it.createdAt }

// ── categories ────────────────────────────────────────────────
/** Used only to tint category icons; charts stay neutral + accent. */
val PALETTE = listOf(0xFFF0874F, 0xFFC9B79C, 0xFF6FBF73, 0xFFE07A5F, 0xFFA48BE8, 0xFF3FB8AF, 0xFFD9A93A, 0xFF6B9FE8, 0xFFE2739B, 0xFF9A9AA3).map { Color(it) }

class Cat(val id: String, private val fixedName: String?, val icon: String, val color: Color, val income: Boolean) {
    val name get() = fixedName ?: t("cat.$id")
    fun toMap() = mapOf("id" to id, "name" to name, "icon" to icon, "color" to hex(color), "type" to if (income) "income" else "expense")
}

fun hex(c: Color) = "#%02x%02x%02x".format((c.red * 255 + .5f).toInt(), (c.green * 255 + .5f).toInt(), (c.blue * 255 + .5f).toInt())
fun parseHex(s: String?): Color? = if (s != null && Regex("#[0-9a-fA-F]{6}").matches(s)) Color(0xFF000000 or s.substring(1).toLong(16)) else null

private fun mk(income: Boolean, vararg v: Triple<String, String, Int>) = v.map { (id, icon, c) -> Cat(id, null, icon, PALETTE[c], income) }
private val EXPENSE = mk(false,
    Triple("food", "food", 0), Triple("groceries", "cart", 2), Triple("transport", "car", 5), Triple("fuel", "fuel", 6),
    Triple("shopping", "bag", 3), Triple("bills", "receipt", 7), Triple("home", "home", 1), Triple("health", "pulse", 8),
    Triple("fun", "play", 4), Triple("travel", "plane", 0), Triple("education", "book", 6), Triple("subs", "repeat", 4),
    Triple("gifts", "gift", 8), Triple("care", "spark", 2), Triple("other", "dots", 9))
private val INCOME = mk(true,
    Triple("salary", "briefcase", 0), Triple("freelance", "laptop", 5), Triple("invest", "trend", 2), Triple("refund", "refund", 1),
    Triple("gift_in", "gift", 8), Triple("other_in", "dots", 9))
private val BUILTIN = (EXPENSE + INCOME).associateBy { it.id }

val METHODS = listOf("upi", "card", "cash", "bank")
fun methodName(id: String) = if (id in METHODS) t("m.$id") else ""

// ── settings ──────────────────────────────────────────────────
class Settings(
    val currency: String, val monthlyBudget: Double, val maxLimit: Double,
    val catBudgets: Map<String, Double>, val customCats: List<Cat>, val lang: String?, val accent: String?, val rules: List<Rule>,
    /** What you decided about a payee once: how to call it, where it belongs, or that it should be left out. */
    val payees: Map<String, Payee>,
    /** The budget each earlier month had, by "2026-12". 0: that month is left out of the total balance. */
    val budgets: Map<String, Double>, val goal: Goal?,
    /** Where friends send you money, and the trips you have asked to join. */
    val upi: String, val waits: List<Wait>,
    /** Untouched copy of what is stored, so a backup keeps fields this app doesn't know. */
    val raw: Map<String, Any?>,
) {
    private val custom = customCats.associateBy { it.id }
    fun cat(id: String): Cat = BUILTIN[id] ?: custom[id] ?: Cat(id, t("cat.uncat"), "dots", PALETTE[9], false)
    fun cats(income: Boolean): List<Cat> {
        val base = if (income) INCOME else EXPENSE
        return base.dropLast(1) + customCats.filter { it.income == income } + base.last()
    }

    companion object {
        fun from(m: Map<String, Any?>): Settings {
            fun n(v: Any?) = (v as? Number)?.toDouble() ?: 0.0
            return Settings(
                currency = (m["currency"] as? String)?.takeIf { c -> CURRENCIES.any { it.code == c } } ?: guessCurrency(),
                monthlyBudget = n(m["monthlyBudget"]), maxLimit = n(m["maxLimit"]),
                catBudgets = (m["catBudgets"] as? Map<*, *>).orEmpty().entries.associate { it.key.toString() to n(it.value) },
                customCats = (m["customCats"] as? List<*>).orEmpty().mapNotNull { e -> catFrom(e as? Map<*, *>) },
                lang = m["lang"] as? String, accent = m["accent"] as? String,
                rules = (m["recurring"] as? List<*>).orEmpty().mapNotNull { Rule.from(it as? Map<*, *>) },
                payees = (m["payees"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> (v as? Map<*, *>)?.let { k.toString() to Payee(it["cat"] as? String ?: "", it["name"] as? String ?: "", it["skip"] == true) } }.toMap(),
                budgets = (m["budgets"] as? Map<*, *>).orEmpty().entries.associate { it.key.toString() to n(it.value) },
                goal = (m["goal"] as? Map<*, *>)?.let { Goal(it["name"] as? String ?: "", n(it["amount"])) }?.takeIf { it.amount > 0 },
                upi = readUpi(m["upi"] as? String ?: "") ?: "", waits = (m["asks"] as? List<*>).orEmpty().mapNotNull { Wait.from(it as? Map<*, *>) }, raw = m,
            )
        }
        fun catFrom(c: Map<*, *>?): Cat? {
            val id = c?.get("id") as? String ?: return null
            return Cat(id, c["name"] as? String ?: "", c["icon"] as? String ?: "dots", parseHex(c["color"] as? String) ?: PALETTE[9], c["type"] == "income")
        }
    }
}

class Payee(val cat: String, val name: String, val skip: Boolean = false) { fun toMap(): Map<String, Any> = mapOf("cat" to cat, "name" to name, "skip" to skip) }

/** You asked to join this trip and an admin hasn't answered yet. */
class Wait(val trip: String, val name: String, val code: String, val at: Long) {
    fun toMap(): Map<String, Any> = mapOf("trip" to trip, "name" to name, "code" to code, "at" to at)
    fun old(now: Long) = now - at > 14 * 86400000L
    companion object { fun from(m: Map<*, *>?): Wait? = Wait(m?.get("trip") as? String ?: return null, m["name"] as? String ?: "", m["code"] as? String ?: "", (m["at"] as? Number)?.toLong() ?: 0L) }
}

/** Something to save for. */
class Goal(val name: String, val amount: Double)

class User(val uid: String, val name: String?, val email: String?, val photo: String?)

/** One immutable picture of everything on screen. Built off the main thread. */
class Snap(
    /** Everything that counts as yours: your own entries and your share of what happened on trips. */
    val txns: List<Txn>, val s: Settings, val status: String, val cloud: Boolean, val user: User?, val a: Agg, val lend: Lend,
    /** Only what is stored as an entry. */
    val own: List<Txn> = txns, val trips: List<Trip> = emptyList(),
) {
    val cur get() = s.currency
    fun trip(id: String?) = trips.firstOrNull { it.id == id }
    /** Trips a new expense could belong to, the most recent first. */
    val live: List<Trip> by lazy { val now = System.currentTimeMillis(); trips.filter { it.live(now) && !it.unclaimed } }
}
