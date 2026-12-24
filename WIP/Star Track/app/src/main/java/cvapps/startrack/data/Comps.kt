package cvapps.startrack.data

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import cvapps.startrack.Remind
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Friendly competitions. A competition is one small document that only the people in it can read. Each phone works out its own totals from its own diary
 * and writes nothing else: no meals, no weight, no calorie goal. firestore.rules checks that everyone invited is the owner's friend.
 */
object Comps {
    var all by mutableStateOf<List<Comp>>(emptyList()); private set
    /** The cloud refused, most likely because its rules are older than this app. */
    var refused by mutableStateOf(false); private set
    /** Competitions put away on this phone. */
    var hidden by mutableStateOf<Set<String>>(emptySet()); private set

    private val ui = Handler(Looper.getMainLooper()); private var me: User? = null; private var reg: ListenerRegistration? = null; private var broken = false
    private val subs = HashMap<String, ListenerRegistration>(); private val heads = LinkedHashMap<String, Comp>(); private val ps = HashMap<String, Map<String, Player>>(); private val sent = HashMap<String, String>(); private var kept = ""
    private val fs get() = Cloud.db(Hub.app); private fun col() = fs.collection("startrack_comps")
    val uid get() = me?.uid
    /** Asked in, not answered yet, and not over. */
    fun invites(): List<Comp> { val u = Sync.user?.uid ?: return emptyList(); return all.filter { it.owner != u && it.player(u) == null && u in it.people && !it.over(Hub.now) && it.id !in hidden } }

    /** On the database thread, once signed in. */
    internal fun start(u: User) { me = u; val c = read(Hub.db.kv("comps")); val h = Hub.db.ids("c.hidden") ?: emptySet(); ui.post { all = c; hidden = h }; listen() }
    internal fun stop() { reg?.remove(); reg = null; subs.values.forEach { it.remove() }; subs.clear(); heads.clear(); ps.clear(); sent.clear(); kept = ""; me = null; listOf("comps", "c.heads", "c.done", "c.joined", "c.hidden").forEach { Hub.db.kv(it, null) }; ui.post { all = emptyList(); hidden = emptySet() } }
    internal fun wake() { if (me != null && (reg == null || broken)) listen(); heads.values.filter { it.id !in subs && Hub.now <= it.end + 14 }.forEach { follow(it.id) } }

    private fun listen() { val u = me ?: return; reg?.remove(); broken = false
        reg = col().whereArrayContains("people", u.uid).addSnapshotListener(Hub.io, MetadataChanges.INCLUDE) { s, e ->
            if (e != null) { reg = null; broken = true; if ((e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) ui.post { refused = true } else ui.postDelayed({ Hub.io.execute { if (broken) wake() } }, 60_000); return@addSnapshotListener }
            if (s == null || s.metadata.isFromCache && s.isEmpty) return@addSnapshotListener
            ui.post { refused = false }
            heads.clear(); s.documents.mapNotNull { head(it) }.forEach { heads[it.id] = it }
            (subs.keys - heads.keys).forEach { subs.remove(it)?.remove() }; ps.keys.retainAll(heads.keys)
            heads.values.filter { it.id !in subs && Hub.now <= it.end + 14 }.forEach { follow(it.id) }
            val h = Heard(Hub.db.ids("c.heads"), heads.keys, !s.metadata.isFromCache); h.keep?.let { Hub.db.ids("c.heads", it) }
            h.fresh.mapNotNull { heads[it] }.filter { it.owner != u.uid && !it.over(Hub.now) }.forEach { tell("i${it.id}", "Competition invite", "${it.names(it.owner)} invited you to \u201c${it.name}\u201d") }
            show() } }

    /** Everyone's totals in one competition. Tries again a little later when refused, as long as the competition is still on the list. */
    private fun follow(id: String, wait: Long = 2000L) {
        subs[id] = col().document(id).collection("p").addSnapshotListener(Hub.io) { s, e ->
            if (e != null) { subs.remove(id)?.remove(); ui.postDelayed({ Hub.io.execute { if (me != null && id in heads && id !in subs) follow(id, (wait * 5 / 2).coerceAtMost(60_000L)) } }, wait); return@addSnapshotListener }
            s ?: return@addSnapshotListener; ps[id] = s.documents.associate { it.id to player(it) }
            val c = heads[id]; val u = me
            if (c != null && u != null && !s.metadata.isFromCache) { val seen = Hub.db.ids("c.joined"); val keys = s.documents.map { "$id/${it.id}" }
                if (seen != null && (c.owner == u.uid || u.uid in s.documents.map { it.id })) s.documents.filter { it.id != u.uid && "$id/${it.id}" !in seen }.forEach { tell("j$id${it.id}", c.name, "${it.getString("name") ?: "A friend"} joined \u201c${c.name}\u201d") }
                Hub.db.ids("c.joined", (seen ?: emptySet()) + keys) }
            show() } }

    private fun tell(key: String, title: String, text: String) { if (Hub.front) Friends.say(text, true) else Remind.tell(Hub.app, key, title, text, "goals") }
    private fun Comp.names(u: String) = nameOf[u] ?: "A friend"

    /** On the database thread: the list on screen, the copy kept on the phone, and news of finished competitions. */
    private fun show() { val u = me ?: return; val now = Hub.now
        val l = heads.values.map { h -> Comp(h.id, h.owner, h.name, h.start, h.end, h.mode, h.metrics, h.people, (ps[h.id] ?: emptyMap()).values.filter { it.uid in h.people }.sortedBy { it.name }, h.nameOf) }
        write(l).let { if (it != kept) { kept = it; Hub.db.kv("comps", it) } }; ui.post { all = l }
        val done = Hub.db.ids("c.done"); val over = l.filter { it.settled(now) && it.player(u.uid) != null && ps.containsKey(it.id) }; val new = over.filter { done == null || it.id !in done }
        if (done == null || new.isNotEmpty()) Hub.db.ids("c.done", (done ?: emptySet()) + new.map { it.id })
        if (done != null) new.forEach { c -> val t = Score.table(c); val first = t.firstOrNull(); val mine = c.player(u.uid)!!
            // In the open app a win is celebrated, so it needs no message as well.
            if (c.players.size > 1 && Score.place(c, mine) == 1) { ui.post { Hub.won(c.id) }; if (!Hub.front) tell("w${c.id}", "You won!", "You won \u201c${c.name}\u201d. Well played.") }
            else tell("w${c.id}", c.name, if (first != null && c.players.size > 1) "\u201c${c.name}\u201d is over. ${first.name} won." else "\u201c${c.name}\u201d is over.") }
        poke() }

    private fun head(d: DocumentSnapshot): Comp? = runCatching {
        val m = (d.get("metrics") as List<*>).mapNotNull { (it as? String)?.let(Metric::decode) }.take(3); if (m.isEmpty()) return null
        @Suppress("UNCHECKED_CAST") val names = (d.get("names") as? Map<String, Any?>)?.mapNotNull { (k, v) -> (v as? String)?.let { k to it.take(30) } }?.toMap() ?: emptyMap()
        Comp(d.id, d.getString("owner")!!, d.getString("name")!!.take(40), d.getLong("start")!!.toInt(), d.getLong("end")!!.toInt(), (d.getLong("mode") ?: 0).toInt().coerceIn(0, 2), m, (d.get("people") as List<*>).mapNotNull { it as? String }, emptyList(), names)
    }.getOrNull()
    private fun nums(d: DocumentSnapshot, k: String) = (d.get(k) as? List<*>)?.map { (it as? Number)?.toFloat()?.takeIf { x -> x.isFinite() } ?: 0f }?.take(3) ?: emptyList()
    private fun player(d: DocumentSnapshot) = Player(d.id, d.getString("name")?.take(30) ?: "Friend", d.getLong("hue")?.toInt() ?: 0, nums(d, "v"), nums(d, "goal"), nums(d, "hit").map { it.toInt() }, nums(d, "today"), d.getLong("day")?.toInt() ?: 0)

    // ── my own totals ──
    private val soon = Runnable { Hub.io.execute { runCatching { publish() } } }
    /** Something in the diary changed. A burst of changes goes up as one write. */
    internal fun poke() { if (me != null) { ui.removeCallbacks(soon); ui.postDelayed(soon, 3000) } }
    private fun publish() { val u = me ?: return; val now = Hub.now
        for (c in all) { val p = c.player(u.uid) ?: continue; if (now < c.start || c.settled(now)) continue // after that, late totals would change a result people have read
            val o = totals(c, p.goal); val k = o.toString(); if (sent[c.id] == k) continue; sent[c.id] = k
            col().document(c.id).collection("p").document(u.uid).set(o + ("at" to FieldValue.serverTimestamp())).addOnFailureListener(Hub.io) { sent.remove(c.id) } } }
    private fun totals(c: Comp, goal: List<Float>): Map<String, Any> { val (v, hit, today) = Score.tally(c, Hub.now, goal) { i, d -> Hub.measure(c.metrics[i], d) }
        return mapOf("name" to Friends.my(), "hue" to Hub.hue, "v" to v.map { it.toDouble() }, "goal" to goal.map { it.toDouble() }, "hit" to hit, "today" to today.map { it.toDouble() }, "day" to Hub.now) }

    // ── what the buttons do ──
    /** Makes a competition and asks the friends in [with]. Returns null when it worked, or what went wrong. */
    suspend fun create(name: String, start: Int, end: Int, mode: Int, metrics: List<Metric>, with: List<Mate>, goal: List<Float>): String? { val u = me ?: return "Sign in first"
        return try { val ref = col().document(); val people = listOf(u.uid) + with.map { it.uid }; val names = mapOf(u.uid to Friends.my()) + with.associate { it.uid to it.name }
            val c = Comp(ref.id, u.uid, name, start, end, mode, metrics, people, emptyList(), names); habitsFor(c, goal)
            val b = fs.batch(); b.set(ref, mapOf("owner" to u.uid, "name" to name.trim().take(40), "start" to start, "end" to end, "mode" to mode, "metrics" to metrics.map { it.encode() }, "people" to people, "names" to names, "at" to FieldValue.serverTimestamp()))
            b.set(ref.collection("p").document(u.uid), totals(c, goal) + ("at" to FieldValue.serverTimestamp())); b.commit().soon(); null
        } catch (e: Exception) { why(e) } }
    suspend fun accept(c: Comp, goal: List<Float>): String? { val u = me ?: return "Sign in first"
        return try { habitsFor(c, goal); col().document(c.id).collection("p").document(u.uid).set(totals(c, goal) + ("at" to FieldValue.serverTimestamp())).soon(); null } catch (e: Exception) { why(e) } }
    /** Says no, or leaves. Your totals go with you. */
    suspend fun leave(c: Comp): String? { val u = me ?: return "Sign in first"
        return try { val b = fs.batch(); if (c.player(u.uid) != null) b.delete(col().document(c.id).collection("p").document(u.uid)); b.update(col().document(c.id), mapOf("people" to FieldValue.arrayRemove(u.uid), "at" to FieldValue.serverTimestamp())); b.commit().soon(); null } catch (e: Exception) { why(e) } }
    /** The owner can stop it early, or give it more time. */
    suspend fun ends(c: Comp, end: Int): String? = try { col().document(c.id).update(mapOf("end" to end, "at" to FieldValue.serverTimestamp())).soon(); null } catch (e: Exception) { why(e) }
    /** The owner removes it for everyone. */
    suspend fun delete(c: Comp): String? = try { val r = col().document(c.id); val p = r.collection("p").get(Source.SERVER).soon().documents
        val b = fs.batch(); p.forEach { b.delete(it.reference) }; b.delete(r); b.commit().soon(); null } catch (e: Exception) { why(e) }
    fun hide(c: Comp, on: Boolean = true) { hidden = if (on) hidden + c.id else hidden - c.id; val h = hidden; Hub.io.execute { Hub.db.ids("c.hidden", h) } }
    private fun why(e: Exception) = if ((e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) "The cloud said no. Its rules may need the Star Track 1.2 update." else Cloud.trouble(e).text.ifEmpty { "That did not work. Try again." }

    /** A competition about one of your own goals, like Gym or Push-ups, puts it on your plan if it is not there yet. */
    private fun habitsFor(c: Comp, goal: List<Float>) = ui.post { c.metrics.forEachIndexed { i, m ->
        if (m.g == Gauge.Own && Hub.habits.none { it.name.equals(m.name.trim(), true) }) { val t = (goal.getOrNull(i)?.takeIf { it > 0 } ?: m.target) / c.days
            Hub.put(Habit("", m.name.trim().take(40), "trophy", m.unit.trim(), if (m.unit.isBlank()) 1f else maxOf(1f, Math.round(t * 10) / 10f))) }
        if (m.g == Gauge.Steps && Hub.habits.none { it.steps }) Hub.put(Habit.IDEAS.first()) } }

    // ── kept on the phone, for when there is no internet ──
    private fun write(l: List<Comp>) = JSONArray(l.map { c -> JSONObject().put("id", c.id).put("o", c.owner).put("n", c.name).put("s", c.start).put("e", c.end).put("m", c.mode).put("x", JSONArray(c.metrics.map { it.encode() })).put("p", JSONArray(c.people)).put("nm", JSONObject(c.nameOf))
        .put("pl", JSONArray(c.players.map { p -> JSONObject().put("u", p.uid).put("n", p.name).put("h", p.hue).put("v", JSONArray(p.v.map { it.toDouble() })).put("g", JSONArray(p.goal.map { it.toDouble() })).put("t", JSONArray(p.hit)).put("d", p.day) })) }).toString()
    private fun read(s: String?): List<Comp> = if (s == null) emptyList() else runCatching { val a = JSONArray(s); (0 until a.length()).mapNotNull { i -> runCatching { val o = a.getJSONObject(i); fun fl(x: JSONArray) = (0 until x.length()).map { x.getDouble(it).toFloat() }
        val nm = o.getJSONObject("nm"); val pl = o.getJSONArray("pl")
        Comp(o.getString("id"), o.getString("o"), o.getString("n"), o.getInt("s"), o.getInt("e"), o.getInt("m"), o.getJSONArray("x").let { x -> (0 until x.length()).mapNotNull { Metric.decode(x.getString(it)) } }, o.getJSONArray("p").let { x -> (0 until x.length()).map { x.getString(it) } },
            (0 until pl.length()).map { j -> val p = pl.getJSONObject(j); Player(p.getString("u"), p.getString("n"), p.getInt("h"), fl(p.getJSONArray("v")), fl(p.getJSONArray("g")), fl(p.getJSONArray("t")).map { it.toInt() }, emptyList(), p.getInt("d")) }, nm.keys().asSequence().associateWith { nm.getString(it) }) }.getOrNull() } }.getOrDefault(emptyList())
}

/** What one day adds to a competition's total. */
fun Hub.measure(m: Metric, d: Int): Float { val e = entries(d); val enough = e.size >= 3
    return when (m.g) {
        Gauge.Steps -> steps(d).toFloat(); Gauge.Water -> (water[d] ?: 0) / 1000f; Gauge.Minutes -> (moves[d]?.sumOf { it.mins } ?: 0).toFloat(); Gauge.Burned -> burned(d).toFloat(); Gauge.Stars -> earned(d).count.toFloat()
        Gauge.Logged -> if (enough) 1f else 0f
        Gauge.OnTarget -> { val k = total(d)[Nu.KCAL]; val g = goal(d); if (enough && abs(k - g) <= g * .1f) 1f else 0f }
        Gauge.Protein -> if (total(d)[Nu.PROTEIN] >= plan.protein) 1f else 0f
        Gauge.Sugar -> if (enough && total(d)[Nu.ADDED] <= Nu.ADDED.day) 1f else 0f
        Gauge.Salt -> if (enough && total(d)[Nu.SODIUM] <= Nu.SODIUM.day) 1f else 0f
        Gauge.Plan -> planDone(d).toFloat()
        Gauge.Own -> habits.firstOrNull { it.name.equals(m.name.trim(), true) }?.let { h -> val v = value(d, h); if (h.check) (if (v >= 1f) 1f else 0f) else v } ?: 0f
    } }
