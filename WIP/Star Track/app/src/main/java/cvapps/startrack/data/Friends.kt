package cvapps.startrack.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import cvapps.startrack.Pulse
import cvapps.startrack.Remind
import cvapps.startrack.scan.await
import kotlinx.coroutines.withTimeoutOrNull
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
/** One per friend: a new one takes the place of the last. [key] tells them apart. */
class Cheer(val uid: String, val name: String, val kind: Int, val at: Long) { val key get() = "$uid@$at" }

/** The cloud did not answer in time. */
class Slow : Exception("no answer")
/** Waits for the cloud, but not for ever. Firestore keeps nothing on the phone, so a write still waiting when the app closes is lost: better to say at once that it did not get through. */
internal suspend fun <T> Task<T>.soon(): T { if (!Sync.online) throw Slow(); var r: T? = null; if (withTimeoutOrNull(15_000) { r = await(); true } != true) throw Slow(); @Suppress("UNCHECKED_CAST") return r as T }
internal fun denied(e: Throwable) = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED

/**
 * Friends. Off until you turn it on; then a small card with your name, level, streak and daily stars is kept in the cloud.
 * Only people on your own friends list can open it, and both sides have to agree first. firestore.rules enforces that, not the app.
 *
 * Every request, hello and cheer is told once. What was told is noted on the phone (see [Heard]), whether the app was open, asleep or closed when it came.
 */
object Friends {
    val CHEERS = listOf("Nice work!", "Keep going!", "Drink some water!", "Race you tomorrow!", "So proud of you!")
    var on by mutableStateOf(false); private set
    var code by mutableStateOf<String?>(null); private set
    var mates by mutableStateOf<List<Mate>>(emptyList()); private set
    var asks by mutableStateOf<List<Ask>>(emptyList()); private set
    var cheers by mutableStateOf<List<Cheer>>(emptyList()); private set
    /** Cheers nobody has looked at yet. */
    var unread by mutableIntStateOf(0); private set
    /** How many people were asked and have not answered yet. */
    var open by mutableIntStateOf(0); private set
    var showMeals by mutableStateOf(false); private set
    /** A code scanned while friends were still off. It is used as soon as they are on. */
    var later: String? = null

    /** Something worth a message at the bottom of the screen. They wait in line, so two at once are both read. */
    class News(val text: String, val comps: Boolean)
    val news = mutableStateListOf<News>()
    internal fun say(text: String, comps: Boolean = false) { ui.post { if (news.none { it.text == text }) news += News(text, comps) } }

    // Everything below is used on the database thread only, where the listeners run too.
    private val ui = Handler(Looper.getMainLooper()); private var me: User? = null; private val regs = ArrayList<ListenerRegistration>(); private val per = HashMap<String, ListenerRegistration>(); private var sent = ""; private val live = LinkedHashMap<String, Mate>()
    /** Who is on the list, and who of them the cloud itself has confirmed since the app started. */
    private var ids: Set<String> = emptySet(); private var firm: Set<String> = emptySet()
    /** Everybody with a request on file, and those that were refused. */
    private var asking: Set<String> = emptySet(); @Volatile private var refused: Set<String> = emptySet(); private val healing = HashSet<String>()
    /** Friends who had their hello, kept on the phone: somebody who accepts while the app is closed still gets one, and nobody gets two. Null on a phone that never listened. [made] are those accepted here. */
    private var greeted: MutableSet<String>? = null; private val made = HashSet<String>()
    /** A listener died, and the next try waits this long. */
    private var broken = false; private var pause = 30_000L
    /** The rules in the cloud are older than this app: the card goes up without its level. */
    private var oldRules = false
    private var checked = false; private var seeking = false; private var kept = ""
    /** The cloud knows the code shown here. */
    @Volatile private var sure = false
    internal val uid get() = me?.uid
    private val fs get() = Cloud.db(Hub.app); private val codes get() = fs.collection("startrack_codes"); internal fun card(uid: String) = fs.collection("startrack_cards").document(uid)
    internal fun my() = Hub.profile.name.trim().ifEmpty { me?.name?.trim() ?: "" }.ifEmpty { "Star friend" }.take(30)
    private fun hello() = hashMapOf<String, Any>("name" to my(), "hue" to Hub.hue, "at" to FieldValue.serverTimestamp())
    private val stamp get() = mapOf("at" to FieldValue.serverTimestamp())
    /** On screen as a message, or as a notification while the app is in the background. */
    private fun tell(ctx: Context, key: String, title: String, text: String) { if (Hub.front) say(text) else Remind.tell(ctx, key, title, text, "friends") }

    /** On the database thread. Shows what was known last time at once, then listens. */
    internal fun start(u: User) { me = u; val db = Hub.db; val l = read(db.kv("mates")); val meals = db.kv("meals") == "1"; val was = db.kv("friends") == "1"; val c = db.kv("code"); val o = db.ids("sent")?.size ?: 0; live.clear(); l.forEach { live[it.uid] = it }; ui.post { mates = l; showMeals = meals; on = was; code = c; open = o }
        checked = was; if (was) { pulse(true); listen(u) } else look(u); Comps.start(u) }
    /** Friends may have been turned on from another phone. */
    private fun look(u: User) = card(u.uid).get(Source.SERVER).addOnSuccessListener(Hub.io) { checked = true; if (it.exists() && me?.uid == u.uid && Hub.db.kv("friends") != "1") turnedOn(u) }
    private fun turnedOn(u: User) { Hub.db.kv("friends", "1"); pulse(true); ui.post { on = true }; listen(u) }
    private fun pulse(on: Boolean) { Hub.flag("friends.on", on); Pulse.plan(Hub.app) }

    private fun listen(u: User) { regs.forEach { it.remove() }; regs.clear(); broken = false; val c = card(u.uid); val ctx = Hub.app; val db = Hub.db; greeted = db.ids("known")?.toMutableSet()
        // With metadata changes, the cloud is also heard when it only confirms what the phone knew already. Only then can the card of a friend added here be read.
        fun hear(k: String, f: (QuerySnapshot) -> Unit) { regs += c.collection(k).addSnapshotListener(Hub.io, MetadataChanges.INCLUDE) { s, e -> if (e != null) lost() else if (s != null) { f(s); if (!s.metadata.isFromCache) { pause = 30_000L; arrived(k) } } } }
        hear("friends") { s -> val sure = !s.metadata.isFromCache; if (!sure && s.isEmpty) return@hear
            ids = s.documents.map { it.id }.toSet(); if (sure) firm = s.documents.filter { !it.metadata.hasPendingWrites() }.map { it.id }.toSet()
            (per.keys - ids).forEach { per.remove(it)?.remove() }; (live.keys - ids).forEach { live.remove(it) }
            // On a phone that never listened all of them are old friends. Somebody who left and comes back gets a new hello.
            val g = greeted; if (g == null) { greeted = ids.toMutableSet(); db.ids("known", ids) } else if (sure && g.retainAll(ids + made)) db.ids("known", g)
            keep(); answered(); s.documents.filter { !it.metadata.hasPendingWrites() && it.id !in per }.forEach { attach(it.id) }; heal() }
        hear("asks") { s -> val l = hearAsks(ctx, db, s); asking = s.documents.map { it.id }.toSet(); refused = asking - l.map { it.uid }.toSet(); val f = firm; ui.post { asks = l.filter { it.uid !in f } }; heal() }
        hear("cheers") { s -> val all = hearCheers(ctx, db, s); val gone = db.ids("cleared") ?: emptySet(); val old = System.currentTimeMillis() - 14 * 86_400_000L
            // Those put away here although the cloud never heard of it go now, and so do old ones.
            val (out, l) = all.partition { it.key in gone || it.at in 1 until old }; out.forEach { c.collection("cheers").document(it.uid).delete() }; if (!s.metadata.isFromCache) db.ids("cleared", gone.filter { k -> all.any { it.key == k } })
            val seen = db.ids("read") ?: emptySet(); ui.post { cheers = l.sortedByDescending { it.at }; unread = l.count { it.key !in seen } } }
        findCode(u); publish() }

    /** Tells of the requests in [s] nobody was told about yet, and gives all that wait for an answer. */
    private fun hearAsks(ctx: Context, db: Db, s: QuerySnapshot): List<Ask> { val l = s.documents.filter { it.getBoolean("no") != true }.map { Ask(it.id, it.getString("name")?.take(30) ?: "Someone", it.getLong("hue")?.toInt() ?: 0) }
        val h = Heard(db.ids("asked"), l.map { it.uid }, !s.metadata.isFromCache); h.keep?.let { db.ids("asked", it) }
        l.filter { it.uid in h.fresh && it.uid !in ids }.forEach { tell(ctx, "a${it.uid}", "Friend request", "${it.name} wants to be friends") }; return l }
    private fun hearCheers(ctx: Context, db: Db, s: QuerySnapshot): List<Cheer> { val gone = db.ids("cleared") ?: emptySet()
        val l = s.documents.map { d -> Cheer(d.id, live[d.id]?.name ?: d.getString("name")?.take(30) ?: "A friend", (d.getLong("kind")?.toInt() ?: 0).coerceIn(0, CHEERS.size - 1), d.getTimestamp("at")?.toDate()?.time ?: 0L) }
        val h = Heard(db.ids("cheered"), l.map { it.key }, !s.metadata.isFromCache); h.keep?.let { db.ids("cheered", it) }
        l.filter { it.key in h.fresh && it.key !in gone }.sortedBy { it.at }.forEach { tell(ctx, "c${it.uid}", it.name, "${it.name}: ${CHEERS[it.kind]}") }; return l }

    /** A listener died, and none of them comes back by itself. All start again after a pause that grows, or when the app comes to the front. */
    private fun lost() { if (broken) return; broken = true; val w = pause; pause = (pause * 2).coerceAtMost(900_000L); ui.postDelayed({ Hub.io.execute { val u = me; if (broken && u != null) listen(u) } }, w) }

    /** Watches a friend's card. When it is refused (the friendship is a moment old, or the internet dropped) it tries again a little later, while they are still a friend. */
    private fun attach(id: String, wait: Long = 1500L) {
        per[id] = card(id).addSnapshotListener(Hub.io) { d, x ->
            if (x != null) { per.remove(id)?.remove(); ui.postDelayed({ Hub.io.execute { if (me != null && id !in per && id in ids) attach(id, (wait * 5 / 2).coerceAtMost(60_000L)) } }, wait); return@addSnapshotListener }
            if (d != null && d.exists()) { live[id] = mate(d); keep(); greet(id) } } }
    /** Says hello, once. A friend whose card cannot be read yet keeps waiting for it, even past closing the app. */
    private fun greet(id: String) { val g = greeted ?: return; if (!g.add(id)) return; Hub.db.ids("known", g); tell(Hub.app, "f$id", "New friend", "You and ${live.getValue(id).name} are friends now") }

    private fun mate(d: DocumentSnapshot) = Mate(d.id, d.getString("name")?.take(30) ?: "Friend", d.getLong("hue")?.toInt() ?: 0, (d.getLong("rank")?.toInt() ?: 0).coerceIn(0, Rank.entries.size - 1), d.getLong("streak")?.toInt() ?: 0, d.getLong("days")?.toInt() ?: 0, d.getLong("monday")?.toInt() ?: 0,
        (d.get("week") as? List<*>)?.map { ((it as? Number)?.toInt() ?: 0).coerceIn(0, 3) }?.takeIf { it.size == 7 } ?: List(7) { 0 }, d.getLong("last")?.toInt() ?: 0, (d.get("meals") as? List<*>)?.mapNotNull { (it as? String)?.take(60) }?.take(30) ?: emptyList(), d.getLong("mealsDay")?.toInt() ?: 0,
        (d.getLong("level")?.toInt() ?: 0).coerceIn(0, 99))

    /** Keeps the last known cards on the phone, so the page is not empty without internet. */
    private fun keep() { val l = live.values.toList(); val s = JSONArray(l.map { JSONObject().put("u", it.uid).put("n", it.name).put("h", it.hue).put("r", it.rank).put("s", it.streak).put("d", it.days).put("m", it.monday).put("w", JSONArray(it.week)).put("l", it.last).put("v", it.level) }).toString(); if (s != kept) { kept = s; Hub.db.kv("mates", s) }; ui.post { mates = l } }
    private fun read(s: String?): List<Mate> = if (s == null) emptyList() else runCatching { val a = JSONArray(s); (0 until a.length()).map { val o = a.getJSONObject(it); val w = o.getJSONArray("w"); Mate(o.getString("u"), o.getString("n"), o.getInt("h"), o.getInt("r"), o.getInt("s"), o.getInt("d"), o.getInt("m"), (0 until w.length()).map { i -> w.getInt(i) }, o.getInt("l"), emptyList(), 0, o.optInt("v")) } }.getOrDefault(emptyList())

    /** A request sent from here is answered once that person turns up among the friends. */
    private fun answered() { val was = Hub.db.ids("sent") ?: return; val l = was - ids; if (l.size != was.size) Hub.db.ids("sent", l); ui.post { open = l.size } }
    private fun waitFor(uid: String) = Hub.io.execute { val l = (Hub.db.ids("sent") ?: emptySet()) + uid; Hub.db.ids("sent", l); ui.post { open = l.size } }
    /** A request from somebody the cloud says is a friend already: two people who asked each other, or a friendship only one side knows of. Their half is written once more, and then the request has nothing left to ask. */
    private fun heal() { val u = me ?: return; (asking intersect firm).filter { healing.add(it) }.forEach { id -> card(id).collection("friends").document(u.uid).set(stamp).addOnCompleteListener(Hub.io) { card(u.uid).collection("asks").document(id).delete().addOnCompleteListener(Hub.io) { healing -= id } } } }

    // ── my own card ──
    private val soon = Runnable { publish() }
    internal fun poke() { if (on) { ui.removeCallbacks(soon); ui.postDelayed(soon, 2500) } }
    /** The app came to the front or the internet is back: listeners that died start again, friends whose card could not be read are tried again. */
    internal fun wake() { val u = me ?: return; if (Hub.db.kv("friends") != "1") { if (!checked) look(u) }
        else if (regs.isEmpty() || broken) listen(u) else { ids.filter { it !in per }.forEach { attach(it) }; findCode(u); publish() }; Comps.wake() }
    private fun publish(): Boolean = ui.post { val u = me; if (u == null || !on || !sure) return@post; val now = Hub.now; val m = now - (now.date().dayOfWeek.value - 1); val g = Hub.game()
        val o = hashMapOf<String, Any>("name" to my(), "hue" to Hub.hue, "rank" to Hub.rank().ordinal, "streak" to g.streak, "days" to Hub.daysLogged(), "monday" to m, "week" to (0..6).map { if (m + it > now) 0 else Hub.earned(m + it).count }, "last" to maxOf(0, g.alive), "mealsDay" to now,
            "meals" to if (showMeals) Hub.entries(now).take(30).map { "${it.name.take(44)}, ${Math.round(it.n[Nu.KCAL])} kcal" } else emptyList<String>())
        if (!oldRules) o["level"] = g.level
        val s = o.toString(); if (s == sent) return@post; sent = s
        card(u.uid).set(o).addOnFailureListener { e -> sent = ""; if (!oldRules && denied(e)) { oldRules = true; publish() } } }

    /** The code is kept in the cloud, and compared once after every start: another phone may have made a new one. A cloud without any means that friends were turned off on another phone, so they go off here too. Until that is known the card stays down, or this phone would turn them on again. */
    private fun findCode(u: User) { if (seeking || sure) return; seeking = true; val old = Hub.db.kv("code")
        fun have(c: String) { sure = true; if (c != old) { Hub.db.kv("code", c); ui.post { code = c } }; publish() }
        codes.whereEqualTo("uid", u.uid).get(Source.SERVER).addOnCompleteListener(Hub.io) { t -> seeking = false; if (!t.isSuccessful || me?.uid != u.uid || Hub.db.kv("friends") != "1") return@addOnCompleteListener; val l = t.result.documents.map { it.id }
            if (old != null && old in l) have(old) else if (l.isNotEmpty()) have(l.first()) else if (old != null) off(u) else { val n = Wire.newCode(); codes.document(n).set(mapOf("uid" to u.uid)).addOnSuccessListener(Hub.io) { if (me?.uid == u.uid) have(n) } } } }
    private fun off(u: User) { stop(); me = u; checked = true; Comps.start(u) }

    /** Turns friends on: writes the card and reserves a code. On a second phone all of that is there already. */
    suspend fun join() { val u = me ?: return; val there = card(u.uid).get(Source.SERVER).soon().exists(); var c = code ?: codes.whereEqualTo("uid", u.uid).get(Source.SERVER).soon().documents.firstOrNull()?.id; var tries = 0
        while (c == null) { val n = Wire.newCode(); try { codes.document(n).set(mapOf("uid" to u.uid)).soon(); c = n } catch (e: FirebaseFirestoreException) { if (++tries > 3 || !denied(e)) throw e } }
        sent = ""; on = true; code = c; Sync.onDb { Hub.db.kv("code", c); if (!there) listOf("known", "asked", "cheered").forEach { if (Hub.db.kv(it) == null) Hub.db.ids(it, emptySet()) }; turnedOn(u) } }
    /** A new code. The old one stops working, friends stay. */
    suspend fun newCode() { val u = me ?: return; val old = code; val c = Wire.newCode(); codes.document(c).set(mapOf("uid" to u.uid)).soon(); Sync.onDb { Hub.db.kv("code", c) }; code = c; old?.let { codes.document(it).delete().soon() } }
    fun meals(show: Boolean) { showMeals = show; Hub.io.execute { Hub.db.kv("meals", if (show) "1" else "0") }; publish() }

    // ── other people. Each of these says in a sentence how it went ──
    private fun why(e: Exception) = if (denied(e)) "The cloud said no. Try again in a moment." else Cloud.trouble(e).text.ifEmpty { "That did not work. Try again." }
    /** Asks the owner of a code. */
    suspend fun add(text: String): String { val u = me ?: return "Sign in first"; val c = Wire.code(text) ?: return "A friend code has 8 letters and numbers, like K7MQ-2XPD"; if (c == code) return "That is your own code"
        return try { val uid = codes.document(c).get(Source.SERVER).soon().getString("uid"); val waiting = asks.firstOrNull { it.uid == uid }
            when { uid == null -> "Nobody has that code. Check it and try again."; uid == u.uid -> "That is your own code"; mates.any { it.uid == uid } -> "You are already friends"; waiting != null -> accept(waiting)
                // Refused once, and wanted after all.
                uid in refused -> { val d = card(u.uid).collection("asks").document(uid); d.update("no", FieldValue.delete()).soon(); accept(Ask(uid, d.get(Source.SERVER).soon().getString("name")?.take(30) ?: "your friend", 0)) }
                else -> try { card(uid).collection("asks").document(u.uid).set(hello()).soon(); waitFor(uid); "Asked. You will see each other once they accept." } catch (e: FirebaseFirestoreException) { if (denied(e)) { waitFor(uid); "You have already asked. They still have to accept." } else throw e } }
        } catch (e: Exception) { why(e) } }

    /** Both friends lists in one write. The new friend is on screen at once, with what the request said; their card fills in a moment later. */
    suspend fun accept(a: Ask): String { val u = me ?: return "Sign in first"; val mine = card(u.uid); val ask = mine.collection("asks").document(a.uid); val here = mine.collection("friends").document(a.uid); val there = card(a.uid).collection("friends").document(u.uid)
        fun hello(had: Boolean) { if (had) made += a.uid else made -= a.uid; greeted?.let { if (if (had) it.add(a.uid) else it.remove(a.uid)) Hub.db.ids("known", it) } }
        Sync.onDb { hello(true) }
        try { try { val b = fs.batch(); b.set(here, stamp); b.set(there, stamp); b.delete(ask); b.commit().soon() }
            catch (e: FirebaseFirestoreException) { if (!denied(e)) throw e
                // Half of it may be there already, when both asked and both accept. The rules allow no writing over it, so only the missing half is written.
                val had = here.get(Source.SERVER).soon().exists(); val d = ask.get(Source.SERVER).soon(); if (!had && (!d.exists() || d.getBoolean("no") == true)) { Sync.onDb { hello(false) }; asks = asks.filter { it.uid != a.uid }; return "That request is not there any more" }
                for (x in listOfNotNull(there, here.takeIf { !had })) try { x.set(stamp).soon() } catch (e: FirebaseFirestoreException) { if (!denied(e)) throw e }
                ask.delete().soon() }
        } catch (e: Exception) { Sync.onDb { hello(false) }; return why(e) }
        asks = asks.filter { it.uid != a.uid }; Sync.onDb { if (a.uid !in live) { live[a.uid] = Mate(a.uid, a.name, a.hue, 0, 0, 0, 0, List(7) { 0 }, 0, emptyList(), 0); keep() }; if (a.uid !in per) attach(a.uid) }
        return "You and ${a.name} are friends now" }
    /** The request stays on file as refused, so the same person cannot ask again and again. They are not told. Null when it worked. */
    suspend fun decline(a: Ask): String? { val u = me ?: return null; asks = asks.filter { it.uid != a.uid }
        return try { card(u.uid).collection("asks").document(a.uid).update("no", true).soon(); null } catch (e: Exception) { if ((e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.NOT_FOUND) null else { if (asks.none { it.uid == a.uid }) asks = listOf(a) + asks; why(e) } } }
    suspend fun remove(m: Mate): String { val u = me ?: return "Sign in first"
        return try { val b = fs.batch(); b.delete(card(u.uid).collection("friends").document(m.uid)); b.delete(card(m.uid).collection("friends").document(u.uid)); b.delete(card(u.uid).collection("cheers").document(m.uid)); b.commit().soon()
            Sync.onDb { made -= m.uid; ids = ids - m.uid; firm = firm - m.uid; per.remove(m.uid)?.remove(); live.remove(m.uid); keep() }; "${m.name} removed" } catch (e: Exception) { why(e) } }
    suspend fun cheer(m: Mate, kind: Int): String { val u = me ?: return "Sign in first"
        return try { card(m.uid).collection("cheers").document(u.uid).set(hashMapOf("name" to my(), "kind" to kind, "at" to FieldValue.serverTimestamp())).soon(); "Sent to ${m.name}" } catch (e: Exception) { if (denied(e)) "${m.name} is not on your friends list any more" else why(e) } }
    /** Puts a cheer away. That is noted here first, so it stays away even when the cloud hears of it later. */
    fun clear(c: Cheer) { val u = me ?: return; cheers = cheers.filter { it.key != c.key }; Hub.io.execute { Hub.db.ids("cleared", (Hub.db.ids("cleared") ?: emptySet()) + c.key) }; card(u.uid).collection("cheers").document(c.uid).delete() }
    /** The cheers were on screen. */
    fun read() { if (unread == 0) return; unread = 0; val l = cheers.map { it.key }; Hub.io.execute { Hub.db.ids("read", l) } }

    // ── in the background ──
    private var due: MutableSet<String>? = null; private var then: (() -> Unit)? = null
    private fun arrived(k: String) { val l = due ?: return; l -= k; if (l.isEmpty()) { due = null; then?.invoke(); then = null } }
    /** While the app is only asleep. Its connection may have died without noticing, so it is made anew. [done] runs once everything is up to date. */
    internal fun refresh(done: () -> Unit) = Hub.io.execute { val u = me; if (u == null || Hub.db.kv("friends") != "1") done() else { if (regs.isEmpty() || broken) listen(u); due = hashSetOf("friends", "asks", "cheers"); then = done; fs.disableNetwork().addOnCompleteListener { fs.enableNetwork() } } }
    /** On the database thread, while the app is closed: requests and cheers, and the friends list only as long as somebody still has to answer. A few tiny documents, and nothing else of the app starts. */
    internal fun peek(ctx: Context, done: () -> Unit) { val db = Db.open(ctx); val u = runCatching { Cloud.user(ctx) }.getOrNull(); if (u == null || db.kv("owner") != u.uid || db.kv("friends") != "1") { done(); return }
        val all = Cloud.db(ctx).collection("startrack_cards"); val open = !db.ids("sent").isNullOrEmpty(); var left = if (open) 3 else 2; fun one() { if (--left == 0) done() }
        fun look(k: String, f: (QuerySnapshot) -> Unit) { all.document(u.uid).collection(k).get(Source.SERVER).addOnCompleteListener(Hub.io) { t -> if (t.isSuccessful) runCatching { f(t.result) }; one() } }
        look("asks") { hearAsks(ctx, db, it) }; look("cheers") { hearCheers(ctx, db, it) }
        if (open) look("friends") { s -> val known = db.ids("known"); if (known != null) s.documents.map { it.id }.filter { it !in known }.forEach { id -> left++
            all.document(id).get(Source.SERVER).addOnCompleteListener(Hub.io) { t -> val n = if (t.isSuccessful) t.result.getString("name")?.take(30) else null
                if (n != null) { db.ids("known", (db.ids("known") ?: emptySet()) + id); db.ids("sent", (db.ids("sent") ?: emptySet()) - id); tell(ctx, "f$id", "New friend", "You and $n are friends now") }; one() } } } }

    internal fun stop() { regs.forEach { it.remove() }; regs.clear(); per.values.forEach { it.remove() }; per.clear(); live.clear(); ids = emptySet(); firm = emptySet(); asking = emptySet(); refused = emptySet(); greeted = null; made.clear(); kept = ""; me = null; sent = ""; sure = false; seeking = false; Comps.stop(); pulse(false)
        listOf("mates", "friends", "code", "meals", "known", "asked", "cheered", "cleared", "read", "sent").forEach { Hub.db.kv(it, null) }; ui.post { on = false; code = null; mates = emptyList(); asks = emptyList(); cheers = emptyList(); unread = 0; open = 0; showMeals = false; news.clear() } }
    /** Turns friends off and removes every trace: the card, the code, and yourself from everybody's list. When that fails they simply stay on. */
    suspend fun leave() { val u = me ?: return; if (!on) return; val c = card(u.uid); val b = fs.batch(); on = false
        try { c.collection("friends").get(Source.SERVER).soon().documents.forEach { b.delete(it.reference); b.delete(card(it.id).collection("friends").document(u.uid)) }
            for (k in listOf("asks", "cheers")) c.collection(k).get(Source.SERVER).soon().documents.forEach { b.delete(it.reference) }
            codes.whereEqualTo("uid", u.uid).get(Source.SERVER).soon().documents.forEach { b.delete(it.reference) }
            b.delete(c); b.commit().soon() } catch (e: Exception) { on = true; throw e }
        Sync.onDb { off(u) } }
}
