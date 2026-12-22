package cvapps.startrack.data

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Immutable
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
import cvapps.startrack.scan.await
import org.json.JSONArray
import org.json.JSONObject

/** What a friend lets you see. No weight, no BMI, no calorie goal: those never leave the person's own account. */
@Immutable
class Mate(val uid: String, val name: String, val hue: Int, val rank: Int, val streak: Int, val days: Int, val monday: Int, val week: List<Int>, val last: Int, val meals: List<String>, val mealsDay: Int, val level: Int = 0) {
    /** Stars per day in the week that starts on [m]. A friend who has not opened the app this week has none yet. */
    fun week(m: Int) = if (monday == m) week else List(7) { 0 }
    fun streak(now: Int) = if (last >= now - 1) streak else 0
    /** "Level 7", or the rank for a friend whose app is older. */
    val badge get() = if (level > 0) "Level $level" else Rank.entries[rank].label
}
class Ask(val uid: String, val name: String, val hue: Int)
class Cheer(val uid: String, val name: String, val kind: Int, val at: Long)

/**
 * Friends. Off until you turn it on; then a small card with your name, level, streak and daily stars is kept in the cloud.
 * Only people on your own friends list can open it, and both sides have to agree first. firestore.rules enforces that, not the app.
 */
object Friends {
    val CHEERS = listOf("Nice work!", "Keep going!", "Drink some water!", "Race you tomorrow!", "So proud of you!")
    var on by mutableStateOf(false); private set
    var code by mutableStateOf<String?>(null); private set
    var mates by mutableStateOf<List<Mate>>(emptyList()); private set
    var asks by mutableStateOf<List<Ask>>(emptyList()); private set
    var cheers by mutableStateOf<List<Cheer>>(emptyList()); private set
    var showMeals by mutableStateOf(false); private set
    /** Something worth a message at the bottom of the screen. */
    var news by mutableStateOf<String?>(null)

    // Everything below is used on the database thread only, where the listeners run too.
    private val ui = Handler(Looper.getMainLooper()); private var me: User? = null; private val regs = ArrayList<ListenerRegistration>(); private val per = HashMap<String, ListenerRegistration>(); private var sent = ""; private val live = LinkedHashMap<String, Mate>()
    /** Friends seen last time, kept on the phone, so somebody who accepted while the app was closed still gets a hello. Null on a phone that never listened. */
    private var known: MutableSet<String>? = null
    /** A listener died (it does not come back by itself). The next wake starts them again. */
    private var broken = false
    /** The rules in the cloud are older than this app: the card goes up without its level. */
    private var oldRules = false
    internal val uid get() = me?.uid
    private val fs get() = Cloud.db(Hub.app); internal fun card(uid: String) = fs.collection("startrack_cards").document(uid)
    internal fun my() = Hub.profile.name.trim().ifEmpty { me?.name?.trim() ?: "" }.ifEmpty { "Star friend" }.take(30)
    private fun hello() = hashMapOf<String, Any>("name" to my(), "hue" to Hub.hue, "at" to FieldValue.serverTimestamp())
    /** On screen as a message, or as a notification while the app is in the background. */
    private fun tell(key: String, title: String, text: String) { if (Hub.front) ui.post { news = text } else Remind.tell(Hub.app, key, title, text, "friends") }

    /** On the database thread. Shows what was known last time at once, then listens. */
    internal fun start(u: User) { me = u; val kept = read(Hub.db.kv("mates")); val meals = Hub.db.kv("meals") == "1"; val was = Hub.db.kv("friends") == "1"; val c = Hub.db.kv("code"); kept.forEach { live[it.uid] = it }; ui.post { mates = kept; showMeals = meals; on = was; code = c }
        if (was) listen(u) else card(u.uid).get(Source.SERVER).addOnSuccessListener(Hub.io) { if (it.exists() && me?.uid == u.uid) { Hub.db.kv("friends", "1"); ui.post { on = true }; listen(u) } } // turned on from another phone
        Comps.start(u) }

    private fun ids(k: String) = Hub.db.kv(k)?.split(',')?.filter { it.isNotEmpty() }?.toMutableSet()
    private fun listen(u: User) { regs.forEach { it.remove() }; regs.clear(); broken = false; val c = card(u.uid); known = ids("known")
        // With metadata changes, a friend added on this phone is seen again once the server has it. Only then can their card be read.
        regs += c.collection("friends").addSnapshotListener(Hub.io, MetadataChanges.INCLUDE) { s, e -> if (e != null) { broken = true; return@addSnapshotListener }
            if (s == null || s.metadata.isFromCache && s.isEmpty) return@addSnapshotListener
            val ids = s.documents.map { it.id }.toSet(); val was = known; val fresh = if (was == null) emptySet() else ids - was
            (per.keys - ids).forEach { per.remove(it)?.remove() }; (live.keys - ids).toList().forEach { live.remove(it) }
            if (!s.metadata.isFromCache || was == null) { known = ids.toMutableSet(); Hub.db.kv("known", ids.joinToString(",")) }
            keep(); s.documents.filter { !it.metadata.hasPendingWrites() && it.id !in per }.forEach { attach(it.id, it.id in fresh) } }
        regs += c.collection("asks").addSnapshotListener(Hub.io) { s, e -> if (e != null) { broken = true; return@addSnapshotListener }; s ?: return@addSnapshotListener
            val l = s.documents.filter { it.getBoolean("no") != true }.map { Ask(it.id, it.getString("name")?.take(30) ?: "Someone", it.getLong("hue")?.toInt() ?: 0) }
            val seen = ids("asked"); if (seen != null) l.filter { it.uid !in seen }.forEach { tell("a${it.uid}", "Friend request", "${it.name} wants to be friends") }
            if (!s.metadata.isFromCache) Hub.db.kv("asked", l.joinToString(",") { it.uid } + ",")
            ui.post { asks = l; tidy() } }
        regs += c.collection("cheers").addSnapshotListener(Hub.io) { s, e -> if (e != null) { broken = true; return@addSnapshotListener }; s ?: return@addSnapshotListener
            val l = s.documents.map { d -> Cheer(d.id, live[d.id]?.name ?: d.getString("name")?.take(30) ?: "A friend", (d.getLong("kind")?.toInt() ?: 0).coerceIn(0, CHEERS.size - 1), d.getTimestamp("at")?.toDate()?.time ?: 0L) }
            val seen = ids("cheered"); if (seen != null) l.filter { "${it.uid}@${it.at}" !in seen }.maxByOrNull { it.at }?.let { tell("c${it.uid}", it.name, "${it.name}: ${CHEERS[it.kind]}") }
            if (!s.metadata.isFromCache) Hub.db.kv("cheered", l.joinToString(",") { "${it.uid}@${it.at}" } + ",")
            ui.post { cheers = l.sortedByDescending { it.at } } }
        if (Hub.db.kv("code") == null) fs.collection("startrack_codes").whereEqualTo("uid", u.uid).get(Source.SERVER).addOnSuccessListener(Hub.io) { q -> q.documents.firstOrNull()?.let { d -> Hub.db.kv("code", d.id); ui.post { code = d.id } } }
        publish() }

    /** Watches a friend's card. A listener that is refused (the friendship is a moment old, or the internet dropped) tries again a little later, while they are still a friend. */
    private fun attach(id: String, hello: Boolean, wait: Long = 1500L) { var greet = hello
        per[id] = card(id).addSnapshotListener(Hub.io) { d, x ->
            if (x != null) { per.remove(id)?.remove(); ui.postDelayed({ Hub.io.execute { if (me != null && id !in per && known?.contains(id) == true) attach(id, greet, (wait * 5 / 2).coerceAtMost(60_000L)) } }, wait); return@addSnapshotListener }
            if (d != null && d.exists()) { live[id] = mate(d); keep(); if (greet) { greet = false; tell("f$id", "New friend", "You and ${live.getValue(id).name} are friends now") } } } }

    private fun mate(d: DocumentSnapshot) = Mate(d.id, d.getString("name")?.take(30) ?: "Friend", d.getLong("hue")?.toInt() ?: 0, (d.getLong("rank")?.toInt() ?: 0).coerceIn(0, Rank.entries.size - 1), d.getLong("streak")?.toInt() ?: 0, d.getLong("days")?.toInt() ?: 0, d.getLong("monday")?.toInt() ?: 0,
        (d.get("week") as? List<*>)?.map { ((it as? Number)?.toInt() ?: 0).coerceIn(0, 3) }?.takeIf { it.size == 7 } ?: List(7) { 0 }, d.getLong("last")?.toInt() ?: 0, (d.get("meals") as? List<*>)?.mapNotNull { (it as? String)?.take(60) }?.take(30) ?: emptyList(), d.getLong("mealsDay")?.toInt() ?: 0,
        (d.getLong("level")?.toInt() ?: 0).coerceIn(0, 99))

    /** Keeps the last known cards on the phone, so the page is not empty without internet. */
    private fun keep() { val l = live.values.toList(); Hub.db.kv("mates", JSONArray(l.map { JSONObject().put("u", it.uid).put("n", it.name).put("h", it.hue).put("r", it.rank).put("s", it.streak).put("d", it.days).put("m", it.monday).put("w", JSONArray(it.week)).put("l", it.last).put("v", it.level) }).toString()); ui.post { mates = l; tidy() } }
    /** Two people who asked each other: once one of them accepts, the other request has nothing left to ask. */
    private fun tidy() { val u = me ?: return; val done = asks.filter { a -> mates.any { it.uid == a.uid } }; if (done.isEmpty()) return; asks = asks - done.toSet(); done.forEach { card(u.uid).collection("asks").document(it.uid).delete() } }
    private fun read(s: String?): List<Mate> = if (s == null) emptyList() else runCatching { val a = JSONArray(s); (0 until a.length()).map { val o = a.getJSONObject(it); val w = o.getJSONArray("w"); Mate(o.getString("u"), o.getString("n"), o.getInt("h"), o.getInt("r"), o.getInt("s"), o.getInt("d"), o.getInt("m"), (0 until w.length()).map { i -> w.getInt(i) }, o.getInt("l"), emptyList(), 0, o.optInt("v")) } }.getOrDefault(emptyList())

    // ── my own card ──
    private val soon = Runnable { publish() }
    internal fun poke() { if (on) { ui.removeCallbacks(soon); ui.postDelayed(soon, 2500) } }
    /** The app came to the front or the internet is back: listeners that died start again, friends whose card could not be read are tried again. */
    internal fun wake() { val u = me ?: return; if (Hub.db.kv("friends") != "1") return
        if (regs.isEmpty() || broken) listen(u) else { known?.filter { it !in per }?.forEach { attach(it, false) }; publish() }; Comps.wake() }
    private fun publish(): Boolean = ui.post { val u = me; if (u == null || !on) return@post; val now = Hub.now; val m = now - (now.date().dayOfWeek.value - 1); val g = Hub.game()
        val o = hashMapOf<String, Any>("name" to my(), "hue" to Hub.hue, "rank" to Hub.rank().ordinal, "streak" to g.streak, "days" to Hub.daysLogged(), "monday" to m, "week" to (0..6).map { if (m + it > now) 0 else Hub.earned(m + it).count }, "last" to maxOf(0, g.alive), "mealsDay" to now,
            "meals" to if (showMeals) Hub.entries(now).take(30).map { "${it.name.take(44)}, ${Math.round(it.n[Nu.KCAL])} kcal" } else emptyList<String>())
        if (!oldRules) o["level"] = g.level
        val s = o.toString(); if (s == sent) return@post; sent = s
        card(u.uid).set(o).addOnFailureListener { e -> sent = ""; if (!oldRules && (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) { oldRules = true; publish() } } }

    /** Turns friends on: writes the card and reserves a code. */
    suspend fun join() { val u = me ?: return; if (code == null) { var c = Wire.newCode(); for (i in 0..3) { try { fs.collection("startrack_codes").document(c).set(mapOf("uid" to u.uid)).await(); break } catch (e: FirebaseFirestoreException) { if (i == 3 || e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e; c = Wire.newCode() } }; Sync.onDb { Hub.db.kv("code", c) }; code = c }
        Sync.onDb { Hub.db.kv("friends", "1"); if (Hub.db.kv("known") == null) { Hub.db.kv("known", ""); Hub.db.kv("asked", ""); Hub.db.kv("cheered", "") } }; on = true; sent = ""; Sync.onDb { listen(u) } }
    /** A new code. The old one stops working, friends stay. */
    suspend fun newCode() { val u = me ?: return; val old = code; val c = Wire.newCode(); fs.collection("startrack_codes").document(c).set(mapOf("uid" to u.uid)).await(); old?.let { fs.collection("startrack_codes").document(it).delete().await() }; Sync.onDb { Hub.db.kv("code", c) }; code = c }
    fun meals(show: Boolean) { showMeals = show; Hub.io.execute { Hub.db.kv("meals", if (show) "1" else "0") }; publish() }

    // ── other people ──
    /** Asks the owner of a code. Returns a sentence about how it went. */
    suspend fun add(text: String): String { val u = me ?: return "Sign in first"; val c = Wire.code(text) ?: return "A friend code has 8 letters and numbers, like K7MQ-2XPD"; if (c == code) return "That is your own code"
        return try { val uid = fs.collection("startrack_codes").document(c).get(Source.SERVER).await().getString("uid"); val waiting = asks.firstOrNull { it.uid == uid }
            when { uid == null -> "Nobody has that code. Check it and try again."; uid == u.uid -> "That is your own code"; mates.any { it.uid == uid } -> "You are already friends"; waiting != null -> { accept(waiting); "${waiting.name} had already asked you" }
                else -> try { card(uid).collection("asks").document(u.uid).set(hello()).await(); "Asked. You will see each other once they accept." } catch (e: FirebaseFirestoreException) { if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) "You have already asked. They still have to accept." else throw e } }
        } catch (e: Exception) { Cloud.trouble(e).text.ifEmpty { "That did not work. Try again." } } }
    /** Both friends lists in one write. The new friend is on screen at once, with what the request said; their card fills in a moment later. */
    suspend fun accept(a: Ask) { val u = me ?: return; val b = fs.batch(); val at = mapOf("at" to FieldValue.serverTimestamp())
        Sync.onDb { known = (known ?: mutableSetOf()).also { it += a.uid } }
        b.set(card(u.uid).collection("friends").document(a.uid), at); b.set(card(a.uid).collection("friends").document(u.uid), at); b.delete(card(u.uid).collection("asks").document(a.uid))
        try { b.commit().await() } catch (e: Exception) { Sync.onDb { known?.remove(a.uid) }; throw e }
        asks = asks.filter { it.uid != a.uid }; news = "You and ${a.name} are friends now"
        Sync.onDb { known?.let { Hub.db.kv("known", it.joinToString(",")) }; if (a.uid !in live) { live[a.uid] = Mate(a.uid, a.name, a.hue, 0, 0, 0, 0, List(7) { 0 }, 0, emptyList(), 0); keep() }; if (a.uid !in per) attach(a.uid, false) } }
    /** The request stays on file as refused, so the same person cannot ask again and again. They are not told. */
    fun decline(a: Ask) { val u = me ?: return; asks = asks.filter { it.uid != a.uid }; card(u.uid).collection("asks").document(a.uid).update("no", true) }
    fun remove(m: Mate) { val u = me ?: return; val b = fs.batch(); b.delete(card(u.uid).collection("friends").document(m.uid)); b.delete(card(m.uid).collection("friends").document(u.uid)); b.delete(card(u.uid).collection("cheers").document(m.uid)); b.commit(); mates = mates.filter { it.uid != m.uid }
        Hub.io.execute { known?.remove(m.uid); per.remove(m.uid)?.remove(); live.remove(m.uid); keep() } }
    fun cheer(m: Mate, kind: Int) { val u = me ?: return; card(m.uid).collection("cheers").document(u.uid).set(hashMapOf("name" to my(), "kind" to kind, "at" to FieldValue.serverTimestamp())).addOnFailureListener { news = "That cheer did not get through" } }
    fun seen(c: Cheer) { val u = me ?: return; cheers = cheers.filter { it.uid != c.uid }; card(u.uid).collection("cheers").document(c.uid).delete() }

    internal fun stop() { regs.forEach { it.remove() }; regs.clear(); per.values.forEach { it.remove() }; per.clear(); live.clear(); known = null; me = null; sent = ""; Comps.stop(); listOf("mates", "friends", "code", "meals", "known", "asked", "cheered").forEach { Hub.db.kv(it, null) }; ui.post { on = false; code = null; mates = emptyList(); asks = emptyList(); cheers = emptyList(); showMeals = false } }
    /** Turns friends off and removes every trace: the card, the code, and yourself from everybody's list. */
    suspend fun leave() { val u = me ?: return; if (!on) return; val c = card(u.uid); val b = fs.batch(); on = false
        c.collection("friends").get(Source.SERVER).await().documents.forEach { b.delete(it.reference); b.delete(card(it.id).collection("friends").document(u.uid)) }
        for (k in listOf("asks", "cheers")) c.collection(k).get(Source.SERVER).await().documents.forEach { b.delete(it.reference) }
        fs.collection("startrack_codes").whereEqualTo("uid", u.uid).get(Source.SERVER).await().documents.forEach { b.delete(it.reference) }
        b.delete(c); b.commit().await(); Sync.onDb { stop(); me = u } }
}
