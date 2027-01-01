package cvapps.expense.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.util.AtomicFile
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.WriteBatch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

class Raw(val txns: List<Txn>, val settings: Map<String, Any?>, val people: List<Person>, val status: String, val trips: List<Trip> = emptyList())

/** Where entries live. Both stores emit on a background thread and accept calls from the main thread. */
interface Store {
    val cloud: Boolean
    fun start(emit: (Raw) -> Unit)
    fun newId(): String
    fun put(list: List<Txn>)
    fun update(t: Txn)
    fun remove(ids: List<String>)
    fun save(patch: Map<String, Any?>)
    /** Writes the whole person: a new one, an undo or a restored backup. */
    fun putPerson(p: Person)
    /** Changes single fields (name, phone, due) and leaves the entries alone. */
    fun patchPerson(id: String, patch: Map<String, Any>)
    fun dropPerson(id: String)
    fun putLoan(person: String, l: Loan)
    fun dropLoan(person: String, id: String)

    // Trips. Every call takes the trip as it is now, because a shared one lives somewhere else than your own,
    // and for a shared one the line [a] for its activity list: without it the change is refused.
    fun putTrip(t: Trip)
    fun patchTrip(t: Trip, patch: Map<String, Any>, a: Act?)
    fun dropTrip(t: Trip, a: Act?)
    fun putCost(t: Trip, c: Cost, a: Act?)
    fun dropCost(t: Trip, id: String, a: Act?)
    fun putMate(t: Trip, m: Mate, a: Act?)
    fun dropMate(t: Trip, m: Mate, a: Act?)
    /** Waits until everything so far is safely stored on the phone. */
    suspend fun flush()
    fun stop()
}

// ── JSON helpers ──────────────────────────────────────────────
fun JSONObject.toMap(): Map<String, Any?> = keys().asSequence().associateWith { plainValue(get(it)) }
private fun plainValue(v: Any?): Any? = when (v) {
    is JSONObject -> v.toMap()
    is JSONArray -> List(v.length()) { plainValue(v[it]) }
    JSONObject.NULL -> null
    else -> v
}

// ── on this phone only ────────────────────────────────────────
class LocalStore(ctx: Context) : Store {
    override val cloud = false
    private val file = AtomicFile(File(ctx.filesDir, "ledger.json"))
    private val io = Executors.newSingleThreadExecutor()
    private val writeQueued = AtomicBoolean(false)
    @Volatile private var txns: List<Txn> = emptyList()
    @Volatile private var settings: Map<String, Any?> = emptyMap()
    @Volatile private var people: List<Person> = emptyList()
    @Volatile private var trips: List<Trip> = emptyList()
    @Volatile private var emit: ((Raw) -> Unit)? = null

    override fun start(emit: (Raw) -> Unit) {
        this.emit = emit
        io.execute { read()?.let { txns = it.txns; settings = it.settings; people = it.people; trips = it.trips }; push() }
    }

    fun read(): Raw? = runCatching {
        val o = JSONObject(String(file.readFully()))
        fun list(k: String) = o.optJSONArray(k).let { a -> List(a?.length() ?: 0) { a!!.getJSONObject(it).toMap() } }
        Raw(list("txns").mapNotNull { Txn.from(it) }, o.optJSONObject("settings")?.toMap() ?: emptyMap(), list("people").mapNotNull { Person.from(it) }, "local", list("trips").mapNotNull { Trip.from(it, it["id"] as? String, null) })
    }.getOrNull()

    fun erase() = file.delete()

    private fun push() { emit?.invoke(Raw(txns, settings, people, "local", trips)) }

    /** Show the change at once; write to disk after, folding bursts into one write. */
    private fun changed() {
        io.execute(::push)
        if (writeQueued.compareAndSet(false, true)) io.execute {
            writeQueued.set(false)
            val bytes = JSONObject(mapOf("txns" to txns.map { it.toMap(true) }, "settings" to settings, "people" to people.map { it.toMap(true) }, "trips" to trips.map { it.toMap(true) })).toString().toByteArray()
            val out = file.startWrite()
            try { out.write(bytes); file.finishWrite(out) } catch (e: Exception) { file.failWrite(out) }
        }
    }

    override fun newId() = System.currentTimeMillis().toString(36) + (0..5).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")
    override fun put(list: List<Txn>) { val ids = list.mapTo(HashSet()) { it.id }; txns = list + txns.filter { it.id !in ids }; changed() }
    override fun update(t: Txn) { txns = txns.map { if (it.id == t.id) t else it }; changed() }
    override fun remove(ids: List<String>) { val s = ids.toHashSet(); txns = txns.filter { it.id !in s }; changed() }
    override fun save(patch: Map<String, Any?>) { settings = settings + patch; changed() }
    private fun edit(id: String, f: (Person) -> Person) { people = people.map { if (it.id == id) f(it) else it }; changed() }
    override fun putPerson(p: Person) { people = people.filter { it.id != p.id } + p; changed() }
    override fun patchPerson(id: String, patch: Map<String, Any>) = edit(id) { it.copy(patch["name"] as? String ?: it.name, patch["phone"] as? String ?: it.phone, patch["due"] as? String ?: it.due) }
    override fun dropPerson(id: String) { people = people.filter { it.id != id }; changed() }
    override fun putLoan(person: String, l: Loan) = edit(person) { p -> p.copy(loans = p.loans.filter { it.id != l.id } + l) }
    override fun dropLoan(person: String, id: String) = edit(person) { p -> p.copy(loans = p.loans.filter { it.id != id }) }
    private fun trip(t: Trip, f: (Trip) -> Trip) { trips = trips.map { if (it.id == t.id) f(it) else it }; changed() }
    override fun putTrip(t: Trip) { trips = trips.filter { it.id != t.id } + t; changed() }
    override fun patchTrip(t: Trip, patch: Map<String, Any>, a: Act?) = trip(t) { it.copy(name = patch["name"] as? String ?: it.name, look = patch["look"] as? Int ?: it.look, done = patch["done"] as? Boolean ?: it.done, budget = patch["budget"] as? Double ?: it.budget) }
    override fun dropTrip(t: Trip, a: Act?) { trips = trips.filter { it.id != t.id }; changed() }
    override fun putCost(t: Trip, c: Cost, a: Act?) = trip(t) { x -> x.copy(items = x.items.filter { it.id != c.id } + c) }
    override fun dropCost(t: Trip, id: String, a: Act?) = trip(t) { x -> x.copy(items = x.items.filter { it.id != id }) }
    override fun putMate(t: Trip, m: Mate, a: Act?) = trip(t) { x -> x.copy(people = x.people.filter { it.id != m.id } + m) }
    override fun dropMate(t: Trip, m: Mate, a: Act?) = trip(t) { x -> x.copy(people = x.people.filter { it.id != m.id }) }
    override suspend fun flush() = suspendCancellableCoroutine { c -> io.execute { c.resume(Unit) } }
    override fun stop() { emit = null; io.shutdown() }
}

// ── the same Firestore documents the web app reads and writes ─
class CloudStore(ctx: Context, private val db: FirebaseFirestore, private val uid: String, private val onError: (String) -> Unit) : Store {
    override val cloud = true
    private val col = db.collection("users").document(uid).collection("transactions")
    private val meta = db.collection("users").document(uid).collection("meta")
    private val sref = meta.document("settings")
    private fun pref(id: String) = meta.document("person_$id")
    private val shared = db.collection("trips")
    private val codes = db.collection("trip_codes")
    private fun tref(t: Trip) = if (t.shared) shared.document(t.id) else meta.document("trip_${t.id}")
    private val io = Executors.newSingleThreadExecutor()
    private val net = ctx.getSystemService(ConnectivityManager::class.java)
    private val regs = ArrayList<ListenerRegistration>()
    @Volatile private var emit: ((Raw) -> Unit)? = null
    private var txns: List<Txn>? = null
    private var settings: Map<String, Any?>? = null
    private var people: List<Person>? = null
    private var trips: List<Trip> = emptyList()
    private var joined: List<Trip> = emptyList()
    @Volatile private var hearing: ListenerRegistration? = null
    private var pending = false
    private var pendingP = false
    private var pendingT = false
    private var failed = false
    private var online = net.activeNetwork != null

    private val netCb = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = flip(true)
        override fun onLost(network: Network) = flip(net.activeNetwork != null)
        private fun flip(v: Boolean) { runCatching { io.execute { if (online != v) { online = v; push() } } } }
    }

    private fun push() {
        val x = txns ?: return
        val s = settings ?: return
        val p = people ?: return
        val ids = joined.mapTo(HashSet()) { it.id }
        emit?.invoke(Raw(x, s, p, if (failed) "error" else if (!online) "offline" else if (pending || pendingP || pendingT) "pending" else "synced", joined + trips.filter { it.id !in ids }))
    }
    private fun fail(e: Exception?) {
        if (e == null) return
        val denied = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        onError(if (denied) t("err.denied") else t("err.sync", "e" to (e.message ?: e.javaClass.simpleName)))
    }

    override fun start(emit: (Raw) -> Unit) {
        this.emit = emit
        runCatching { net.registerDefaultNetworkCallback(netCb) }
        regs += col.addSnapshotListener(io, MetadataChanges.INCLUDE) { q, e ->
            if (e != null) { failed = true; if (txns == null) txns = emptyList(); fail(e) }
            if (q != null) {
                // metadata-only changes (an upload finished) keep the parsed list
                if (txns == null || q.documentChanges.isNotEmpty()) txns = q.documents.mapNotNull { d -> Txn.from(d.data ?: emptyMap(), d.id) }
                pending = q.metadata.hasPendingWrites(); failed = false
            }
            push()
        }
        regs += sref.addSnapshotListener(io) { d, e ->
            if (e != null) { failed = true; if (settings == null) settings = emptyMap(); fail(e) }
            if (d != null) settings = d.data ?: emptyMap()
            push()
        }
        regs += meta.whereIn("kind", listOf("person", "trip")).addSnapshotListener(io, MetadataChanges.INCLUDE) { q, e ->
            if (e != null) { if (people == null) people = emptyList(); fail(e) } // lending has a problem; the rest of the app keeps working
            if (q != null) {
                if (people == null || q.documentChanges.isNotEmpty()) {
                    people = q.documents.mapNotNull { d -> if (d.id.startsWith("person_")) Person.from(d.data ?: emptyMap(), d.id.removePrefix("person_")) else null }
                    trips = q.documents.mapNotNull { d -> if (d.id.startsWith("trip_")) Trip.from(d.data ?: emptyMap(), d.id.removePrefix("trip_"), null) else null }
                }
                pendingP = q.metadata.hasPendingWrites()
            }
            push()
        }
        hear()
    }

    /**
     * Trips other people are in too. This part needs its own rules in Firebase; until they are published it stays quiet and
     * empty, and everything else works. It never holds up the rest of the app, so nothing waits for its first answer.
     */
    private fun hear() {
        if (hearing != null || emit == null) return
        hearing = shared.whereArrayContains("uids", uid).addSnapshotListener(io, MetadataChanges.INCLUDE) { q, e ->
            if (e != null) { hearing = null; joined = emptyList(); pendingT = false }
            if (q != null) { if (q.documentChanges.isNotEmpty() || q.isEmpty) joined = q.documents.mapNotNull { d -> Trip.from(d.data ?: emptyMap(), d.id, uid) }; pendingT = q.metadata.hasPendingWrites() }
            push()
        }
    }

    // Writes land in the local cache at once and upload when there is a connection.
    override fun newId() = col.document().id
    override fun put(list: List<Txn>) {
        for (part in list.chunked(400)) {
            val b = db.batch()
            part.forEach { b.set(col.document(it.id), it.toMap(false)) }
            b.commit().addOnFailureListener(::fail)
        }
    }
    override fun update(t: Txn) {
        val patch = HashMap<String, Any>(t.toMap(false)).apply { remove("createdAt"); put("updatedAt", System.currentTimeMillis()) }
        col.document(t.id).update(patch).addOnFailureListener(::fail)
    }
    override fun remove(ids: List<String>) {
        for (part in ids.chunked(400)) {
            val b = db.batch()
            part.forEach { b.delete(col.document(it)) }
            b.commit().addOnFailureListener(::fail)
        }
    }
    override fun save(patch: Map<String, Any?>) { sref.set(patch, SetOptions.merge()).addOnFailureListener(::fail) }

    // Single fields are written, never the whole person, so an entry added on another device at the same time survives.
    /** The person was deleted on another device in the meantime: nothing left to change, and nothing to report. */
    private fun failP(e: Exception) { if ((e as? FirebaseFirestoreException)?.code != FirebaseFirestoreException.Code.NOT_FOUND) fail(e) }
    override fun putPerson(p: Person) { pref(p.id).set(p.toMap(false)).addOnFailureListener(::fail) }
    override fun patchPerson(id: String, patch: Map<String, Any>) { pref(id).update(patch).addOnFailureListener(::failP) }
    override fun dropPerson(id: String) { pref(id).delete().addOnFailureListener(::fail) }
    override fun putLoan(person: String, l: Loan) { pref(person).update(FieldPath.of("entries", l.id), l.toMap()).addOnFailureListener(::failP) }
    override fun dropLoan(person: String, id: String) { pref(person).update(FieldPath.of("entries", id), FieldValue.delete()).addOnFailureListener(::failP) }

    override fun putTrip(t: Trip) { tref(t).set(t.toMap(false)).addOnFailureListener(::failP) }

    /** An admin changed the trip in the meantime, or you are no longer in it. Firestore has already put back what was there. */
    private fun failT(e: Exception) { if ((e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) onError(t("tr.denied")) else failP(e) }
    private fun at(vararg p: String) = FieldPath.of(*p)
    /** Changes single fields of a trip, in a shared one together with its activity line. A full list loses its oldest lines. */
    private fun change(t: Trip, a: Act?, f: List<Pair<FieldPath, Any>>, more: WriteBatch.() -> Unit = {}) {
        val all = f + if (!t.shared || a == null) emptyList() else listOf(at("log", a.id) to a.toMap(), at("last") to a.id) +
            if (t.log.size >= Act.FULL) t.log.drop(Act.KEEP).takeLast(40).map { at("log", it.id) to FieldValue.delete() } else emptyList()
        val rest = all.drop(1).flatMap { listOf(it.first, it.second) }.toTypedArray()
        db.batch().apply { update(tref(t), all[0].first, all[0].second, *rest); more() }.commit().addOnFailureListener { if (t.shared) failT(it) else failP(it) }
    }
    /** A new invitation code; the old one stops working. */
    private fun WriteBatch.swapCode(t: Trip, code: String) { if (t.code.isNotEmpty()) delete(codes.document(t.code)); set(codes.document(code), invitation(t.id, t.name, t.mate(t.me)?.name)) }
    private fun invitation(id: String, name: String, by: String?) = mapOf("trip" to id, "name" to name.take(60), "by" to by.orEmpty().take(40))

    override fun patchTrip(t: Trip, patch: Map<String, Any>, a: Act?) = change(t, a, patch.map { (k, v) -> at(k) to v })
    override fun dropTrip(t: Trip, a: Act?) {
        if (!t.shared) { tref(t).delete().addOnFailureListener(::fail); return }
        // whoever started it can end it for everybody; anybody else only takes themselves out
        if (t.owner == uid) db.batch().apply { delete(tref(t)); if (t.code.isNotEmpty()) delete(codes.document(t.code)) }.commit().addOnFailureListener(::failT)
        else change(t, a, buildList {
            add(at("uids") to FieldValue.arrayRemove(uid)); if (uid in t.admins) add(at("admins") to FieldValue.arrayRemove(uid))
            if (t.me.isNotEmpty()) { add(at("people", t.me, "uid") to FieldValue.delete()); add(at("people", t.me, "upi") to FieldValue.delete()) }
        })
    }
    override fun putCost(t: Trip, c: Cost, a: Act?) = change(t, a, listOf(at("items", c.id) to c.toMap()))
    override fun dropCost(t: Trip, id: String, a: Act?) = change(t, a, listOf(at("items", id) to FieldValue.delete()))
    override fun putMate(t: Trip, m: Mate, a: Act?) = change(t, a, listOf(at("people", m.id) to m.toMap()))
    override fun dropMate(t: Trip, m: Mate, a: Act?) {
        if (!t.shared || m.uid.isEmpty()) { change(t, a, listOf(at("people", m.id) to FieldValue.delete())); return }
        // whoever is part of an expense stays in the list, otherwise the sums would no longer work out
        putOut(t, m.uid, listOf(at("people", m.id) to if (t.involved(m.id)) Mate(m.id, m.name, "", m.at).toMap() else FieldValue.delete()), a)
    }
    /** Takes an account out. They know the old invitation, so it stops working too. */
    private fun putOut(t: Trip, who: String, f: List<Pair<FieldPath, Any>>, a: Act?) {
        val code = Trip.newCode()
        change(t, a, f + listOf(at("uids") to FieldValue.arrayRemove(who), at("code") to code) + if (who in t.admins) listOf(at("admins") to FieldValue.arrayRemove(who)) else emptyList()) { swapCode(t, code) }
    }

    // ── what admins do ────────────────────────────────────────
    /** Somebody who joined but never said who they are. */
    fun dropAccount(t: Trip, who: String, a: Act?) = putOut(t, who, emptyList(), a)
    fun answer(t: Trip, who: String, yes: Boolean, a: Act?) = change(t, a, listOf(at("asks", who) to FieldValue.delete()) + if (yes) listOf(at("uids") to FieldValue.arrayUnion(who)) else emptyList())
    fun renewCode(t: Trip, a: Act?) { val code = Trip.newCode(); change(t, a, listOf(at("code") to code)) { swapCode(t, code) } }
    fun setAdmin(t: Trip, who: String, on: Boolean, a: Act?) = change(t, a, listOf(at("admins") to if (on) FieldValue.arrayUnion(who) else FieldValue.arrayRemove(who)))
    /** You stay an admin. */
    fun handOver(t: Trip, who: String, a: Act?) = change(t, a, listOf(at("owner") to who, at("admins") to (t.admins - who + uid).distinct()))

    // ── inviting and joining: these need a connection, so the caller waits and is told how it went ──
    /** Moves a trip of your own to where others can see it, in one step: either all of it happens or none. */
    suspend fun share(t: Trip, myName: String, upi: String, a: Act) {
        val code = Trip.newCode()
        val s = t.copy(shared = true, owner = uid, code = code, uids = listOf(uid), items = t.items.map { it.ownedBy(uid) },
            people = t.people.map { if (it.id == t.me) Mate(it.id, myName, uid, it.at, upi.ifEmpty { it.upi }) else it })
        db.batch().apply { set(shared.document(t.id), s.toMap(false) + mapOf("log" to mapOf(a.id to a.toMap()), "last" to a.id)); set(codes.document(code), invitation(t.id, t.name, myName)); delete(meta.document("trip_${t.id}")) }.commit().await()
        runCatching { io.execute(::hear) }
    }

    class Joined(val trip: String, val name: String, val asked: Boolean)
    class Paused : Exception()
    private suspend fun <T> orDenied(f: suspend () -> T): T? = try { f() } catch (e: FirebaseFirestoreException) { if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) null else throw e }
    /** In you go, or in line if the admins want to be asked first. Nobody outside can look at the trip to find out which, so it is simply tried. */
    suspend fun join(code: String, myName: String): Joined {
        val c = codes.document(code).get(Source.SERVER).await(); val id = c.getString("trip") ?: throw NoSuchElementException(code); val name = c.getString("name") ?: ""
        val ref = shared.document(id)
        suspend fun enter(k: String, f: FieldPath, v: Any) = orDenied {
            val a = Act(newId(), uid, myName, System.currentTimeMillis(), k, uid, myName, 0.0)
            ref.update(f, v, at("via"), code, at("log", a.id), a.toMap(), at("last"), a.id).await(); true
        } == true
        val inside = joined.any { it.id == id } || orDenied { ref.get(Source.SERVER).await().exists() } == true
        val asked = !inside && !enter("join", at("uids"), FieldValue.arrayUnion(uid))
        if (asked && !enter("ask", at("asks", uid), mapOf("name" to myName.take(40), "at" to System.currentTimeMillis()))) throw Paused()
        runCatching { io.execute(::hear) }
        return Joined(id, name, asked)
    }
    /** Changed your mind before anybody answered. If somebody has, there is nothing left to take back. */
    fun unask(trip: String, myName: String) {
        val a = Act(newId(), uid, myName, System.currentTimeMillis(), "unask", uid, myName, 0.0)
        shared.document(trip).update(at("asks", uid), FieldValue.delete(), at("log", a.id), a.toMap(), at("last"), a.id)
    }
    override suspend fun flush() { withTimeoutOrNull(6000) { db.waitForPendingWrites().await() } }
    override fun stop() { emit = null; hearing?.remove(); hearing = null; regs.forEach { it.remove() }; runCatching { net.unregisterNetworkCallback(netCb) }; io.shutdown() }
}
