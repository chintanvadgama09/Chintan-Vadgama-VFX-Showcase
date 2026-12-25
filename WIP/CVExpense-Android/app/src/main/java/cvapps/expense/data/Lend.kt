package cvapps.expense.data

import java.time.LocalDate

// Money between you and other people. It never touches the spending totals: nothing in Stats.kt reads this file.
// Stored as one document per person (users/{uid}/meta/person_<id>), entries in a map so two devices can add at once.

/** [gave]: money went from you to them (you lent, or paid them back). Otherwise it came from them to you. */
class Loan(val id: String, val gave: Boolean, val amount: Double, val date: String, val note: String, val createdAt: Long) {
    val day: Int = runCatching { LocalDate.parse(date).toEpochDay().toInt() }.getOrDefault(0)
    fun toMap(): Map<String, Any> = mapOf("dir" to if (gave) "gave" else "got", "amount" to amount, "date" to date, "note" to note, "createdAt" to createdAt)
    override fun equals(other: Any?) = other is Loan && id == other.id && gave == other.gave && amount == other.amount && date == other.date && note == other.note && createdAt == other.createdAt
    override fun hashCode() = id.hashCode()

    companion object {
        fun from(id: String, m: Map<*, *>?): Loan? {
            val a = (m?.get("amount") as? Number)?.toDouble() ?: return null
            val date = m["date"] as? String ?: return null
            val dir = m["dir"] as? String
            if (id.isEmpty() || !(a > 0) || !isDate(date) || (dir != "gave" && dir != "got")) return null
            return Loan(id, dir == "gave", a, date, m["note"] as? String ?: "", (m["createdAt"] as? Number)?.toLong() ?: 0L)
        }
    }
}

fun isDate(s: String) = Regex("""\d{4}-\d{2}-\d{2}""").matches(s) && runCatching { LocalDate.parse(s) }.isSuccess

class Person(val id: String, val name: String, val phone: String, val due: String, val createdAt: Long, loans: List<Loan>) {
    /** Newest first. */
    val loans: List<Loan> = loans.sortedWith(compareByDescending<Loan> { it.day }.thenByDescending { it.createdAt })
    /** Above zero they owe you, below zero you owe them. */
    val balance: Double = Math.round(loans.sumOf { if (it.gave) it.amount else -it.amount } * 100) / 100.0
    val settled get() = balance == 0.0
    val dueDay: Int? = due.takeIf { isDate(it) }?.let { LocalDate.parse(it).toEpochDay().toInt() }
    val last: Long = loans.maxOfOrNull { it.day * 86400000L + it.createdAt % 86400000L } ?: createdAt
    fun overdue(today: Int) = !settled && dueDay != null && dueDay < today

    fun copy(name: String = this.name, phone: String = this.phone, due: String = this.due, loans: List<Loan> = this.loans) = Person(id, name, phone, due, createdAt, loans)

    fun toMap(withId: Boolean): Map<String, Any> = buildMap {
        if (withId) put("id", id)
        put("kind", "person"); put("name", name); put("phone", phone); put("due", due); put("createdAt", createdAt)
        put("entries", loans.associate { it.id to it.toMap() })
    }

    override fun equals(other: Any?) = other is Person && id == other.id && name == other.name && phone == other.phone && due == other.due && loans == other.loans
    override fun hashCode() = id.hashCode()

    companion object {
        fun from(m: Map<String, Any?>, id: String? = m["id"] as? String): Person? {
            val name = (m["name"] as? String)?.trim().orEmpty()
            if (id.isNullOrEmpty() || name.isEmpty()) return null
            val loans = (m["entries"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> Loan.from(k.toString(), v as? Map<*, *>) }
            return Person(id, name.take(60), m["phone"] as? String ?: "", m["due"] as? String ?: "", (m["createdAt"] as? Number)?.toLong() ?: 0L, loans)
        }
    }
}

/** Everyone, in the order they matter: late first, then whoever something happened with most recently. */
class Lend(all: List<Person>, today: Int) {
    val people: List<Person> = all.sortedWith(compareByDescending<Person> { it.overdue(today) }.thenByDescending { it.last })
    val open = people.filter { !it.settled }
    val done = people.filter { it.settled }
    val get = open.sumOf { it.balance.coerceAtLeast(0.0) }
    val owe = open.sumOf { (-it.balance).coerceAtLeast(0.0) }
    val late = open.filter { it.overdue(today) }
    private val byId = all.associateBy { it.id }
    fun find(id: String?) = byId[id]
    fun named(name: String) = people.firstOrNull { it.name.equals(name.trim(), true) }
}

/** Equal shares to the paisa; whatever does not divide stays with you. */
fun shareOf(total: Double, ways: Int, cur: String): Double {
    if (ways < 1) return 0.0
    val p = if (cur == "JPY") 1.0 else 100.0
    return Math.floor(total / ways * p + 1e-6) / p
}

// ── entries that add themselves every month ───────────────────
class Rule(val id: String, val income: Boolean, val amount: Double, val category: String, val method: String, val note: String, val dom: Int, val next: String) {
    fun toMap() = mapOf("id" to id, "type" to if (income) "income" else "expense", "amount" to amount, "category" to category, "method" to method, "note" to note, "dom" to dom, "next" to next)
    fun at(next: String) = Rule(id, income, amount, category, method, note, dom, next)
    val nextDay get() = LocalDate.parse(next).toEpochDay().toInt()

    companion object {
        fun from(m: Map<*, *>?): Rule? {
            val a = (m?.get("amount") as? Number)?.toDouble() ?: return null
            val id = m["id"] as? String ?: return null
            val next = m["next"] as? String ?: return null
            if (!(a > 0) || !isDate(next)) return null
            return Rule(id, m["type"] == "income", a, m["category"] as? String ?: "other", m["method"] as? String ?: "", m["note"] as? String ?: "", ((m["dom"] as? Number)?.toInt() ?: 1).coerceIn(1, 31), next)
        }
    }
}
/** The same day next month, or the last day of a shorter month. */
fun nextMonth(day: Int, dom: Int): Int { val m = monthOf(day) + 1; return firstDay(m) + minOf(dom, daysIn(m)) - 1 }

/** Everything that has come due. Ids are fixed per month, so two phones adding the same rent make one entry. */
fun dueRules(rules: List<Rule>, today: Int): Pair<List<Txn>, List<Rule>> {
    val out = ArrayList<Txn>()
    val moved = rules.map { r ->
        var d = r.nextDay; var guard = 0
        while (d <= today && guard++ < 24) {
            val on = str(d)
            out += Txn("r_${r.id}_${on.take(7)}", r.income, r.amount, r.category, on, r.method, r.note, System.currentTimeMillis() + out.size)
            d = nextMonth(d, r.dom)
        }
        if (d == r.nextDay) r else r.at(str(d))
    }
    return out to moved
}
