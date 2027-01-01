package cvapps.expense.data

import java.time.LocalDate

// A trip: people, what each of them paid, and who has to pay whom at the end.
// One document per trip, entries in a map so several phones can add at once. A trip of your own lives in
// users/{uid}/meta/trip_<id>; from the first invitation on it lives in trips/<id>, where everybody in it can see it.
// The web app (js/trip.js) reads and writes the same documents.

/** [uid] is set once this person has joined with their own account. [upi]: where money for them goes, if they told. */
class Mate(val id: String, val name: String, val uid: String = "", val at: Long = 0, val upi: String = "") {
    fun toMap(): Map<String, Any> = buildMap { put("name", name); put("at", at); if (uid.isNotEmpty()) put("uid", uid); if (upi.isNotEmpty()) put("upi", upi) }
    fun copy(name: String = this.name, uid: String = this.uid, upi: String = this.upi) = Mate(id, name, uid, at, upi)
}
/** Somebody who has the code and waits to be let in. */
class Ask(val uid: String, val name: String, val at: Long)

/**
 * One line of the activity list. Firestore only accepts a change to a shared trip together with such a line, written by
 * whoever makes the change. [k]: what happened. [id]: the expense, person or account it is about. [n], [v]: a name and an amount to show.
 */
class Act(val id: String, val uid: String, val who: String, val at: Long, val k: String, val on: String, val n: String, val v: Double) {
    fun toMap(): Map<String, Any> = buildMap { put("u", uid); put("a", who.take(40)); put("at", at); put("k", k); put("id", on.take(128)); if (n.isNotEmpty()) put("n", n.take(80)); if (v != 0.0) put("v", v) }
    companion object {
        const val FULL = 100; const val KEEP = 70
        fun from(id: String, m: Map<*, *>?): Act? = if (m == null) null else Act(id, m["u"] as? String ?: "", m["a"] as? String ?: "", (m["at"] as? Number)?.toLong() ?: 0L, m["k"] as? String ?: return null, m["id"] as? String ?: "", m["n"] as? String ?: "", (m["v"] as? Number)?.toDouble() ?: 0.0)
    }
}

/** name@bank, as every UPI app shows it. */
fun readUpi(s: String): String? = s.trim().takeIf { Regex("[A-Za-z0-9._-]{2,64}@[A-Za-z][A-Za-z0-9]{1,30}").matches(it) }

/** Something somebody paid for ([split]: who carries how much of it), or money handed from [by] to [to] to settle up. [own]: the account that added it. */
class Cost(val id: String, val pay: Boolean, val amount: Double, val note: String, val category: String, val date: String, val by: String, val to: String, val split: Map<String, Double>, val even: Boolean, val at: Long, val own: String = "") {
    val day: Int = runCatching { LocalDate.parse(date).toEpochDay().toInt() }.getOrDefault(0)
    fun toMap(): Map<String, Any> = buildMap {
        put("kind", if (pay) "pay" else "spend"); put("amount", amount); put("note", note); put("date", date); put("by", by); put("createdAt", at)
        if (pay) put("to", to) else { put("category", category); put("split", split); put("mode", if (even) "even" else "exact") }
        if (own.isNotEmpty()) put("u", own)
    }
    fun ownedBy(uid: String) = Cost(id, pay, amount, note, category, date, by, to, split, even, at, uid)
    companion object {
        fun from(id: String, m: Map<*, *>?): Cost? {
            val a = (m?.get("amount") as? Number)?.toDouble() ?: return null
            val date = m["date"] as? String ?: return null; val by = m["by"] as? String ?: return null; val to = m["to"] as? String ?: ""
            val pay = m["kind"] == "pay"
            if (id.isEmpty() || !(a > 0) || a >= 1e12 || !isDate(date) || by.isEmpty() || (pay && (to.isEmpty() || to == by))) return null
            val split = (m["split"] as? Map<*, *>).orEmpty().entries.mapNotNull { (k, v) -> (v as? Number)?.toDouble()?.takeIf { it > 0 }?.let { k.toString() to it } }.toMap(LinkedHashMap())
            if (!pay) { // the parts must add up to the whole, or the balances would not: whatever is off belongs to whoever paid
                val off = paise(a) - split.values.sumOf(::paise)
                if (off != 0L) { val mine = paise(split[by] ?: 0.0) + off; if (mine < 0) return null; if (mine == 0L) split.remove(by) else split[by] = mine / 100.0 }
            }
            return Cost(id, pay, a, (m["note"] as? String ?: "").take(80), m["category"] as? String ?: "other", date, by, to, split, m["mode"] != "exact", (m["createdAt"] as? Number)?.toLong() ?: 0L, m["u"] as? String ?: "")
        }
    }
}

/** One payment that would settle something. */
class Move(val from: String, val to: String, val amount: Double)

/** The stand-in name of somebody without an account, in any of the three languages. */
fun isMe(n: String) = n == "Me" || n == "मैं" || n == "હું"
fun paise(v: Double): Long = Math.round(v * 100)

class Trip(
    val id: String, val name: String, val look: Int, val cur: String, val shared: Boolean, val owner: String, val code: String, val uids: List<String>,
    people: List<Mate>, items: List<Cost>, val me: String, val done: Boolean, val createdAt: Long,
    /** Your account, when the trip is shared. */
    val my: String = "", val admins: List<String> = emptyList(), val asks: List<Ask> = emptyList(), val ask: Boolean = false, val paused: Boolean = false, val budget: Double = 0.0, log: List<Act> = emptyList(),
) {
    /** Newest first. */
    val log: List<Act> = log.sortedByDescending { it.at }
    val mineToEnd get() = !shared || owner == my
    /** May change everything about the trip: whoever started it, and the admins they chose. */
    val boss get() = mineToEnd || my in admins
    fun isBoss(uid: String) = uid.isNotEmpty() && (uid == owner || uid in admins)
    /** The account that added [c]. Older entries don't say, so there it is whoever paid. */
    fun adder(c: Cost) = c.own.ifEmpty { mate(c.by)?.uid.orEmpty() }
    /** Your own, or anything if you are an admin. In a finished trip only payments still move. */
    fun canChange(c: Cost) = (!done || c.pay) && (boss || adder(c) == my)
    fun canRemove(m: Mate) = m.id != me && boss && (if (m.uid.isEmpty()) !involved(m.id) else shared && m.uid != owner && (mineToEnd || m.uid !in admins))
    fun whoIs(uid: String): Mate? = people.firstOrNull { it.uid == uid && uid.isNotEmpty() }
    /** In the trip, but hasn't said yet who they are. */
    val nameless: List<String> get() = uids.filter { u -> u != my && whoIs(u) == null }
    fun nameless(uid: String) = log.firstOrNull { it.uid == uid && it.who.isNotEmpty() }?.who ?: log.firstOrNull { it.k == "in" && it.on == uid }?.n
    /** You first, then in the order they were added. */
    val people: List<Mate> = people.sortedWith(compareBy<Mate> { it.id != me }.thenBy { it.at })
    /** Newest first. */
    val items: List<Cost> = items.sortedWith(compareByDescending<Cost> { it.day }.thenByDescending { it.at })
    private val byId = people.associateBy { it.id }
    fun mate(id: String): Mate? = byId[id]
    fun item(id: String): Cost? = items.firstOrNull { it.id == id }

    val total: Double = items.sumOf { if (it.pay) 0L else paise(it.amount) } / 100.0
    /** Your own part of everything, which is what counts as your spending. */
    val mine: Double = items.sumOf { if (it.pay) 0L else paise(it.split[me] ?: 0.0) } / 100.0
    /** Above zero: this person gets money back. Everybody together always comes to zero. */
    val balance: Map<String, Long> = HashMap<String, Long>().apply {
        for (p in people) put(p.id, 0)
        fun add(k: String, v: Long) { put(k, (get(k) ?: 0L) + v) }
        for (x in items) { add(x.by, paise(x.amount)); if (x.pay) add(x.to, -paise(x.amount)) else for ((k, v) in x.split) add(k, -paise(v)) }
    }
    val myBalance: Double get() = (balance[me] ?: 0L) / 100.0
    /** The fewest payments that settle everything, biggest first. */
    val moves: List<Move> by lazy {
        val get = balance.entries.filter { it.value > 0 }.map { it.key to longArrayOf(it.value) }.sortedWith(compareByDescending<Pair<String, LongArray>> { it.second[0] }.thenBy { it.first }).toMutableList()
        val owe = balance.entries.filter { it.value < 0 }.map { it.key to longArrayOf(-it.value) }.sortedWith(compareByDescending<Pair<String, LongArray>> { it.second[0] }.thenBy { it.first }).toMutableList()
        val out = ArrayList<Move>()
        // two people who cancel each other out exactly are done with one payment
        for (o in owe.toList()) get.firstOrNull { it.second[0] == o.second[0] }?.let { g -> out += Move(o.first, g.first, o.second[0] / 100.0); get.remove(g); owe.remove(o) }
        while (get.isNotEmpty() && owe.isNotEmpty()) {
            val g = get.maxBy { it.second[0] }; val o = owe.maxBy { it.second[0] }; val v = minOf(g.second[0], o.second[0])
            out += Move(o.first, g.first, v / 100.0); g.second[0] -= v; o.second[0] -= v
            if (g.second[0] == 0L) get.remove(g); if (o.second[0] == 0L) owe.remove(o)
        }
        out.sortedWith(compareByDescending<Move> { it.from == me || it.to == me }.thenByDescending { it.amount })
    }
    val settled get() = moves.isEmpty()
    val last: Long = items.maxOfOrNull { it.at } ?: createdAt
    val firstDay: Int? = items.filter { !it.pay }.minOfOrNull { it.day }
    val lastDay: Int? = items.filter { !it.pay }.maxOfOrNull { it.day }
    /** Still going on: this is where a new expense most likely belongs. */
    fun live(now: Long) = !done && now - maxOf(last, createdAt) < 21 * 86400000L
    /** Joined with the invitation, but hasn't said yet which of the people they are. */
    val unclaimed get() = shared && me.isEmpty()
    /** Somebody who paid for or shares in something can't be taken out any more. */
    fun involved(id: String) = items.any { it.by == id || it.to == id || id in it.split }

    fun copy(name: String = this.name, look: Int = this.look, shared: Boolean = this.shared, owner: String = this.owner, code: String = this.code, uids: List<String> = this.uids, people: List<Mate> = this.people, items: List<Cost> = this.items, me: String = this.me, done: Boolean = this.done, budget: Double = this.budget) =
        Trip(id, name, look, cur, shared, owner, code, uids, people, items, me, done, createdAt, my, admins, asks, ask, paused, budget, log)

    fun toMap(withId: Boolean): Map<String, Any> = buildMap {
        if (withId) put("id", id)
        put("kind", "trip"); put("name", name); put("look", look); put("cur", cur); put("done", done); put("createdAt", createdAt)
        put("people", people.associate { it.id to it.toMap() }); put("items", items.associate { it.id to it.toMap() })
        if (budget > 0) put("budget", budget)
        if (shared && !withId) { put("owner", owner); put("code", code); put("uids", uids) } else put("me", me)
    }

    companion object {
        /** [uid]: your account when the trip is shared, so it knows which of the people is you. */
        fun from(m: Map<String, Any?>, id: String?, uid: String?): Trip? {
            val name = (m["name"] as? String)?.trim().orEmpty()
            if (id.isNullOrEmpty() || name.isEmpty()) return null
            val people = (m["people"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (v as? Map<*, *>)?.let { p -> Mate(k.toString(), (p["name"] as? String ?: "").trim().take(40), p["uid"] as? String ?: "", (p["at"] as? Number)?.toLong() ?: 0L, p["upi"] as? String ?: "") } }
            val items = (m["items"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> Cost.from(k.toString(), v as? Map<*, *>) }
            val me = if (uid != null) people.firstOrNull { it.uid == uid }?.id ?: "" else m["me"] as? String ?: ""
            return Trip(id, name.take(60), ((m["look"] as? Number)?.toInt() ?: 0).coerceIn(0, 5), (m["cur"] as? String)?.takeIf { it.length == 3 } ?: "INR", uid != null, m["owner"] as? String ?: "", m["code"] as? String ?: "",
                (m["uids"] as? List<*>).orEmpty().mapNotNull { it as? String }, people, items, me, m["done"] == true, (m["createdAt"] as? Number)?.toLong() ?: 0L,
                uid.orEmpty(), (m["admins"] as? List<*>).orEmpty().mapNotNull { it as? String },
                (m["asks"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> (v as? Map<*, *>)?.let { Ask(k.toString(), (it["name"] as? String ?: "").take(40), (it["at"] as? Number)?.toLong() ?: 0L) } }.sortedBy { it.at },
                m["ask"] == true, m["paused"] == true, ((m["budget"] as? Number)?.toDouble() ?: 0.0).coerceAtLeast(0.0),
                (m["log"] as? Map<*, *>).orEmpty().mapNotNull { (k, v) -> Act.from(k.toString(), v as? Map<*, *>) })
        }
        private const val ABC = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
        const val CODE = 10
        /** Nothing that looks like something else, and far too many to guess. */
        fun newCode(): String { val r = java.security.SecureRandom(); return String(CharArray(CODE) { ABC[r.nextInt(ABC.length)] }) }
        /** A code or a whole invitation link, however it was typed or pasted. */
        fun readCode(s: String): String? = Regex("[?&#]trip=([0-9A-Za-z-]+)").find(s)?.groupValues?.get(1).let { it ?: s }.uppercase().filter { it.isLetterOrDigit() }.takeIf { it.length == CODE && it.all { c -> c in ABC } }
        fun showCode(c: String) = if (c.length == CODE) c.take(5) + "-" + c.drop(5) else c
    }
}

/** One line of the activity list in words, also for notifications. */
fun Trip.tell(a: Act): String {
    val who = if (a.uid.isNotEmpty() && a.uid == my) t("tr.you") else whoIs(a.uid)?.name?.takeIf { !isMe(it) } ?: a.who.ifEmpty { "?" }
    val k = when (a.k) {
        "budget" -> if (a.v > 0) "budget" else "budget0"
        "add", "edit", "del", "pay", "unpay", "join", "ask", "unask", "in", "no", "leave", "out", "claim", "name", "done", "open", "code", "admin", "unadmin", "owner", "p_add", "p_name", "upi", "ask1", "ask0", "pause1", "pause0", "start" -> a.k
        else -> "other"
    }
    return t("log.$k", "a" to who, "v" to cash(a.v, cur), "n" to a.n.ifEmpty { "?" })
}

/** Equal parts to the paisa. What doesn't divide goes one paisa each to the first few, so the parts always add up. */
fun evenSplit(amount: Double, ids: List<String>, cur: String): Map<String, Double> {
    if (ids.isEmpty()) return emptyMap()
    val unit = if (cur == "JPY") 100L else 1L; val all = paise(amount) / unit; val each = all / ids.size; val rest = (all - each * ids.size).toInt()
    return ids.withIndex().associate { (i, id) -> id to (each + if (i < rest) 1 else 0) * unit / 100.0 }.filterValues { it > 0 }
}
