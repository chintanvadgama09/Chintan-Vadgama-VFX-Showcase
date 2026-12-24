package cvapps.startrack.data

import org.json.JSONArray
import org.json.JSONObject

/** Several foods saved under one name, to log together. The items are entries without a day. */
class Combo(val id: String, val name: String, val items: List<Entry>) { val kcal get() = items.fold(0f) { s, e -> s + e.n[Nu.KCAL] } }

/**
 * News is told once. [old] is what this phone told already, null when it never listened before; [now] is what is there; [sure] means the cloud itself said so, not a copy that may be old.
 */
class Heard(old: Set<String>?, now: Collection<String>, sure: Boolean) {
    /** Not told yet. On a phone that never listened, everything already there is old news. */
    val fresh: List<String> = if (old == null) emptyList() else now.filter { it !in old }.distinct()
    /** What to remember. Something gone is only forgotten when that is sure, and is told again should it come back. Null: still nothing to go by. */
    val keep: Set<String>? = if (sure) now.toSet() else old?.plus(now)
}

/** How things look in the cloud, and how the phone's copy and the cloud's copy are brought together. No Android in here, so all of it is unit tested. */
object Wire {
    fun entry(e: Entry): String = JSONObject().put("m", e.meal.ordinal).put("f", e.food).put("t", e.name).put("g", e.amount.toDouble()).put("l", if (e.ml) 1 else 0).put("n", e.n.encode()).put("a", e.at).also { o -> e.score?.let { o.put("s", it.toDouble()) } }.toString()
    fun entry(day: Int, gid: String, s: String): Entry? = runCatching { val o = JSONObject(s); Entry(0, day, Meal.entries[o.getInt("m").coerceIn(0, 3)], o.optString("f"), o.getString("t"), o.getDouble("g").toFloat(), o.optInt("l") == 1, Nutri.decode(o.optString("n")), o.optLong("a"), if (o.has("s")) o.getDouble("s").toFloat() else null, gid) }.getOrNull()
    fun move(m: Move): String = JSONObject().put("t", m.name).put("m", m.mins).put("k", m.kcal).also { if (m.x.isNotEmpty()) it.put("x", m.x) }.toString()
    fun move(day: Int, gid: String, s: String): Move? = runCatching { val o = JSONObject(s); Move(0, day, o.getString("t"), o.getInt("m"), o.getInt("k"), gid, o.optString("x")) }.getOrNull()

    class Plan(val write: Map<String, String>, val drop: List<String>)
    /**
     * What to change on the phone so that it matches the cloud's copy of one day.
     * Anything still waiting to be uploaded ([waiting], ids with their letter in front) is newer than the cloud and is left alone.
     * On the [first] meeting nothing is dropped: the phone may hold a diary the cloud has never seen.
     */
    fun merge(here: Map<String, String>, there: Map<String, String>, waiting: Set<String>, letter: String, first: Boolean) =
        Plan(there.filter { (k, v) -> letter + k !in waiting && here[k] != v }, if (first) emptyList() else here.keys.filter { it !in there && letter + it !in waiting })

    // ── saved meals ──
    fun combos(l: List<Combo>): String = JSONArray(l.map { c -> JSONObject().put("id", c.id).put("name", c.name).put("items", JSONArray(c.items.map { entry(it) })) }).toString()
    fun combos(s: String?): List<Combo> = if (s.isNullOrBlank()) emptyList() else runCatching { val a = JSONArray(s); (0 until a.length()).mapNotNull { i -> runCatching { val o = a.getJSONObject(i); val x = o.getJSONArray("items"); Combo(o.getString("id"), o.getString("name"), (0 until x.length()).mapNotNull { entry(0, "", x.getString(it)) }) }.getOrNull()?.takeIf { it.items.isNotEmpty() } } }.getOrDefault(emptyList())

    // ── friend codes ──
    /** No 0 O 1 I L U, so a code can be read out loud. */
    const val LETTERS = "23456789ABCDEFGHJKMNPQRSTVWXYZ"; const val QR = "STARTRACK:"
    fun newCode(): String { val r = java.security.SecureRandom(); return String(CharArray(8) { LETTERS[r.nextInt(LETTERS.length)] }) }
    /** The code inside whatever was typed, pasted or scanned: "k7mq 2xpd", "STARTRACK:K7MQ2XPD", or a whole shared message. Null when there is none. */
    fun code(text: String): String? { val t = text.uppercase(); t.indexOf(QR).let { if (it >= 0) return t.substring(it + QR.length).take(8).takeIf { c -> c.length == 8 && c.all { it in LETTERS } } }
        val plain = t.filter { it.isLetterOrDigit() }; if (plain.length == 8 && plain.all { it in LETTERS }) return plain
        return Regex("(?<![A-Z0-9])([$LETTERS]{4})[- ]([$LETTERS]{4})(?![A-Z0-9])").find(t)?.let { it.groupValues[1] + it.groupValues[2] } }
    fun pretty(c: String) = if (c.length == 8) c.take(4) + "-" + c.drop(4) else c
}
