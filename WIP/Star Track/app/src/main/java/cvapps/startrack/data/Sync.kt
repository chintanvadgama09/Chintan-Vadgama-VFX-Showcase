package cvapps.startrack.data

import android.app.Activity
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import cvapps.startrack.cycle.Her
import cvapps.startrack.cycle.HerSync
import cvapps.startrack.scan.await
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Date
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max

/**
 * Live sync. The phone's database is always the one the app reads, so everything works offline.
 *
 * Going up: database triggers list every change in a queue; [push] sends the queue and ticks off what arrived.
 * Coming down: a listener asks only for documents changed since the last one seen, so a quiet day costs next to nothing of Firebase's free quota.
 * In the cloud a day is one document, "d20443", with each entry as its own field. Two phones adding to the same day never overwrite each other.
 */
object Sync {
    enum class State { Off, Linking, Live, Refused, Lapsed }
    var state by mutableStateOf(State.Off); private set
    var user by mutableStateOf<User?>(null); private set
    var online by mutableStateOf(true); private set
    /** Changes not uploaded yet. */
    var waiting by mutableIntStateOf(0); private set
    var last by mutableLongStateOf(0L); private set

    private val ui = Handler(Looper.getMainLooper()); private val db get() = Hub.db
    private var col: CollectionReference? = null; private var reg: ListenerRegistration? = null; private var busy = false; private var watching = false

    /** On the database thread, once the phone's own data is on screen. */
    internal fun start() { val owner = db.kv("owner") ?: return; val u = runCatching { Cloud.user(Hub.app) }.getOrNull(); if (u?.uid == owner) open(u) else ui.post { state = State.Lapsed } }

    private fun open(u: User) {
        col = Cloud.db(Hub.app).collection("startrack").document(u.uid).collection("d"); ui.post { user = u; state = State.Live }; Hub.flag("cloud", true); cvapps.startrack.Pulse.plan(Hub.app)
        if (!watching) { watching = true; runCatching { Hub.app.getSystemService(ConnectivityManager::class.java).run { val up = activeNetwork != null; ui.post { online = up }; registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() { override fun onAvailable(n: Network) { ui.post { online = true }; wake() }; override fun onLost(n: Network) { ui.post { online = false } } }) } } }
        listen(); push(); col?.let { c -> runCatching { HerSync.open(c) } }; Friends.start(u)
    }

    // ── coming down ──
    private fun listen() { val c = col ?: return; reg?.remove(); val from = db.kv("cursor")?.toLongOrNull() ?: 0L
        // One minute of overlap: two phones writing at the same moment may be stamped out of order.
        reg = c.whereGreaterThan("t", Timestamp(Date(max(0L, from - 60_000)))).addSnapshotListener(Hub.io) { s, e ->
            if (e != null) { reg = null; if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) ui.post { state = State.Refused }; return@addSnapshotListener }
            // Our own changes come back twice, first as a guess and then confirmed. Only the confirmed ones are complete.
            val docs = s?.documentChanges?.filter { it.type != DocumentChange.Type.REMOVED && !it.document.metadata.hasPendingWrites() }?.map { it.document } ?: return@addSnapshotListener
            if (docs.isNotEmpty() && take(docs, false)) Hub.reload()
            if (!s.metadata.isFromCache) ui.post { state = State.Live; last = System.currentTimeMillis() } } }

    @Suppress("UNCHECKED_CAST") private fun DocumentSnapshot.strings(k: String) = (get(k) as? Map<String, Any?>)?.mapNotNull { (a, b) -> (b as? String)?.let { a to it } }?.toMap() ?: emptyMap()
    private fun day(id: String) = if (id.startsWith("d")) id.drop(1).toIntOrNull() else null

    /** Writes downloaded documents to the phone. True when something on screen has to change. */
    private fun take(docs: List<DocumentSnapshot>, first: Boolean): Boolean { val wait = db.todo().mapTo(HashSet()) { it.k }; var changed = false; var hers = false; var cursor = db.kv("cursor")?.toLongOrNull() ?: 0L; var me: DocumentSnapshot? = null
        db.quietly { for (d in docs) { d.getTimestamp("t")?.let { cursor = max(cursor, it.toDate().time) }; val day = day(d.id)
                if (d.id == "me") { if ("me" !in wait) me = d }
                else if (d.id.startsWith("cyc")) runCatching { if (HerSync.take(d, first)) hers = true } // the Cycle section, locked: see HerSync
                else if (day != null) {
                    val e = db.log(day).associateBy { it.gid }; val pe = Wire.merge(e.mapValues { Wire.entry(it.value) }, d.strings("e"), wait, "e", first)
                    pe.write.forEach { (g, s) -> Wire.entry(day, g, s)?.let { db.put(it.with(id = e[g]?.id ?: 0)); changed = true } }; pe.drop.forEach { db.dropEntry(e.getValue(it).id); changed = true }
                    val m = db.moves(day).associateBy { it.gid }; val pm = Wire.merge(m.mapValues { Wire.move(it.value) }, d.strings("a"), wait, "a", first)
                    pm.write.forEach { (g, s) -> Wire.move(day, g, s)?.let { x -> m[g]?.let { db.dropMove(it.id) }; db.put(x); changed = true } }; pm.drop.forEach { db.dropMove(m.getValue(it).id); changed = true }
                    val kg = d.getDouble("w")?.toFloat(); val kgHere = db.weightOn(day); if ("w$day" !in wait && kg != kgHere && (kg != null || !first)) { db.weight(day, kg); changed = true }
                    val ml = d.getLong("h")?.toInt(); val mlHere = db.waterOn(day); if ("h$day" !in wait && ml != mlHere && (if (first) (ml ?: 0) > (mlHere ?: 0) else ml != null)) { db.water(day, ml!!); changed = true }
                    val pg = Wire.merge(db.goals(day).associate { it.second to Nutri.trim(it.third) }, d.strings("g"), wait, "g${day}_", first)
                    pg.write.forEach { (h, s) -> s.toFloatOrNull()?.let { db.goal(day, h, it); changed = true } }; pg.drop.forEach { db.goal(day, it, null); changed = true }
                } else if (d.id.startsWith("f") && d.id !in wait) { val id = d.id.drop(1)
                    if (d.getBoolean("x") == true) { if (!first) { db.dropFood(id); changed = true } } else d.getString("j")?.let { Port.food(it) }?.let { db.put(it); changed = true } } }
            db.kv("cursor", cursor.toString()) }
        if (hers) runCatching { Her.reload() }
        me?.let { d -> val p = d.getString("p"); val s = d.getString("s"); val c = d.getString("c"); val a = d.getLong("k")?.toInt(); val h = d.getString("h"); val w = d.getString("w"); val b = d.getString("b"); val f = d.getString("f"); ui.post { Hub.takeMe(p, s, c, a, h, w, b, f, first) } }
        return changed }

    // ── going up ──
    private val soon = Runnable { Hub.io.execute { runCatching { push() } } }
    /** Something changed on the phone. Waits a moment, so a burst of taps goes up as one write. */
    internal fun poke() { if (col == null) return; ui.removeCallbacks(soon); ui.postDelayed(soon, 700) }
    /** The app came to the front or the internet is back. */
    fun wake() { if (col != null) Hub.io.execute { if (reg == null) listen(); push(); runCatching { HerSync.wake() }; Friends.wake() } }

    private fun push() { val c = col ?: return; val l = db.todo(); ui.post { waiting = l.size }; if (l.isEmpty() || busy) return
        val docs = LinkedHashMap<String, HashMap<String, Any>>(); val sent = ArrayList<Todo>(); val logs = HashMap<Int, Map<String, Entry>>(); val moves = HashMap<Int, Map<String, Move>>(); val goals = HashMap<Int, Map<String, Float>>()
        for (t in l) { val id = if (t.k == "me" || t.k[0] == 'f') t.k else "d${t.day}"; if (id !in docs && docs.size >= 200) continue; sent += t
            val o = docs.getOrPut(id) { hashMapOf("t" to FieldValue.serverTimestamp()) }; val x = t.k.drop(1); val gone = FieldValue.delete()
            @Suppress("UNCHECKED_CAST") fun field(k: String) = o.getOrPut(k) { HashMap<String, Any>() } as HashMap<String, Any>
            if (t.k == "me") o.putAll(Hub.giveMe()) else when (t.k[0]) {
                'e' -> field("e")[x] = logs.getOrPut(t.day) { db.log(t.day).associateBy { it.gid } }[x]?.let { Wire.entry(it) } ?: gone
                'a' -> field("a")[x] = moves.getOrPut(t.day) { db.moves(t.day).associateBy { it.gid } }[x]?.let { Wire.move(it) } ?: gone
                'w' -> o["w"] = db.weightOn(t.day)?.let { Nutri.trim(it).toDouble() } ?: gone
                'h' -> o["h"] = db.waterOn(t.day) ?: gone
                'g' -> { val h = t.k.substringAfter('_'); field("g")[h] = goals.getOrPut(t.day) { db.goals(t.day).associate { it.second to it.third } }[h]?.let { Nutri.trim(it) } ?: gone }
                'f' -> { val f = db.food(x); o["j"] = f?.let { Port.food(it).toString() } ?: gone; o["x"] = if (f == null) true else gone } } }
        busy = true; val b = c.firestore.batch(); docs.forEach { (id, o) -> b.set(c.document(id), o, SetOptions.merge()) }
        // Offline this simply waits. If the app is closed meanwhile, the queue is still there next time.
        b.commit().addOnCompleteListener(Hub.io) { r -> busy = false
            if (r.isSuccessful) { db.done(sent); ui.post { last = System.currentTimeMillis(); if (state == State.Refused) state = State.Live }; push() }
            else if ((r.exception as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) ui.post { state = State.Refused } } }

    // ── signing in and out ──
    /** True when the diary on this phone was last synced with somebody else's account. Then the person has to choose what happens to it. */
    suspend fun mixed(u: User): Boolean { val hers = Her.used; return onDb { val was = db.kv("was"); was != null && was != u.uid && (hers || db.log().isNotEmpty() || db.weight().isNotEmpty()) } }

    suspend fun signIn(a: Activity): User { onDb { Cloud.user(Hub.app) }; return Cloud.signIn(a) }

    /** Joins this phone to the account: brings down what the cloud has, then uploads what only the phone has. With [fresh] the phone's own diary is dropped first. */
    suspend fun link(u: User, fresh: Boolean = false) { state = State.Linking
        try {
            val c = onDb { Cloud.db(Hub.app) }.collection("startrack").document(u.uid).collection("d"); val got = c.get(Source.SERVER).await().documents
            onDb { if (fresh || db.kv("was").let { it != null && it != u.uid }) HerSync.close(); if (fresh) Her.wipe()
                db.batch { db.kv("sync", null); db.kv("cursor", null); if (fresh) db.wipe(); take(got, true)
                    val there = got.associateBy { it.id }; val days = HashMap<Int, Pair<Set<String>, Set<String>>>(); fun ids(d: Int) = days.getOrPut(d) { there["d$d"].let { x -> (x?.strings("e")?.keys ?: emptySet()) to (x?.strings("a")?.keys ?: emptySet()) } }
                    db.log().forEach { if (it.gid !in ids(it.day).first) db.queue("e" + it.gid, it.day) }; db.moves().forEach { if (it.gid !in ids(it.day).second) db.queue("a" + it.gid, it.day) }
                    db.weight().forEach { (d, _) -> if (there["d$d"]?.get("w") == null) db.queue("w$d", d) }; db.water().forEach { (d, v) -> if ((there["d$d"]?.getLong("h") ?: 0L) < v) db.queue("h$d", d) }
                    db.goals().forEach { (d, h, _) -> if (there["d$d"]?.strings("g")?.containsKey(h) != true) db.queue("g${d}_$h", d) }
                    db.foods().forEach { if ("f" + it.id !in there) db.queue("f" + it.id) }; if ("me" !in there && Hub.profile.setUp || "me" in there && (there["me"]?.getString("h") == null && Hub.habits.isNotEmpty() || there["me"]?.getString("w") == null && Train.plan != null)) db.queue("me")
                    db.kv("owner", u.uid); db.kv("was", u.uid); db.kv("sync", "1") }
                Hub.reload(true); open(u) }
        } catch (e: Throwable) { state = State.Off; throw e } }

    /** Waits for the last changes to go up, but not for long. False when some could not be uploaded. */
    suspend fun flush(): Boolean { wake(); repeat(20) { if (onDb { db.todo().isEmpty() && HerSync.clean() }) return true; kotlinx.coroutines.delay(250) }; return false }

    suspend fun signOut(keep: Boolean) { onDb { reg?.remove(); reg = null; col = null; busy = false; Friends.stop(); runCatching { HerSync.close() }; db.batch { db.kv("sync", null); db.kv("owner", null); db.kv("cursor", null); db.done(db.todo()); if (!keep) { db.wipe(); db.kv("was", null) } }; Hub.reload() }
        user = null; state = State.Off; waiting = 0; Hub.flag("cloud", false); cvapps.startrack.Pulse.plan(Hub.app); Cloud.signOut(Hub.app); if (!keep) { Her.wipe(); Hub.forget() } }

    /** Removes everything Star Track keeps in the cloud for this account. The phone keeps its copy. */
    suspend fun deleteCloud() { val c = col ?: return; Friends.leave(); onDb { reg?.remove(); reg = null; db.kv("sync", null) }
        // When it stops half way, syncing goes on as before.
        try { c.get(Source.SERVER).await().documents.chunked(400).forEach { l -> val b = c.firestore.batch(); l.forEach { b.delete(it.reference) }; b.commit().await() } } catch (e: Throwable) { onDb { db.kv("sync", "1"); listen() }; throw e }
        signOut(true) }

    internal suspend fun <T> onDb(f: () -> T): T = suspendCancellableCoroutine { k -> Hub.io.execute { val r = runCatching(f); r.onSuccess { k.resume(it) }.onFailure { k.resumeWithException(it) } } }
}
