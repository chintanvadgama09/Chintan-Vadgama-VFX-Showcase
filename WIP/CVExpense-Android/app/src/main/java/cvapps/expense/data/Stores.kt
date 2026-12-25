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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class Raw(val txns: List<Txn>, val settings: Map<String, Any?>, val people: List<Person>, val status: String)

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
    @Volatile private var emit: ((Raw) -> Unit)? = null

    override fun start(emit: (Raw) -> Unit) {
        this.emit = emit
        io.execute { read()?.let { txns = it.txns; settings = it.settings; people = it.people }; push() }
    }

    fun read(): Raw? = runCatching {
        val o = JSONObject(String(file.readFully()))
        fun list(k: String) = o.optJSONArray(k).let { a -> List(a?.length() ?: 0) { a!!.getJSONObject(it).toMap() } }
        Raw(list("txns").mapNotNull { Txn.from(it) }, o.optJSONObject("settings")?.toMap() ?: emptyMap(), list("people").mapNotNull { Person.from(it) }, "local")
    }.getOrNull()

    fun erase() = file.delete()

    private fun push() { emit?.invoke(Raw(txns, settings, people, "local")) }

    /** Show the change at once; write to disk after, folding bursts into one write. */
    private fun changed() {
        io.execute(::push)
        if (writeQueued.compareAndSet(false, true)) io.execute {
            writeQueued.set(false)
            val bytes = JSONObject(mapOf("txns" to txns.map { it.toMap(true) }, "settings" to settings, "people" to people.map { it.toMap(true) })).toString().toByteArray()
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
    override fun stop() { emit = null; io.shutdown() }
}

// ── the same Firestore documents the web app reads and writes ─
class CloudStore(ctx: Context, private val db: FirebaseFirestore, uid: String, private val onError: (String) -> Unit) : Store {
    override val cloud = true
    private val col = db.collection("users").document(uid).collection("transactions")
    private val meta = db.collection("users").document(uid).collection("meta")
    private val sref = meta.document("settings")
    private fun pref(id: String) = meta.document("person_$id")
    private val io = Executors.newSingleThreadExecutor()
    private val net = ctx.getSystemService(ConnectivityManager::class.java)
    private val regs = ArrayList<ListenerRegistration>()
    @Volatile private var emit: ((Raw) -> Unit)? = null
    private var txns: List<Txn>? = null
    private var settings: Map<String, Any?>? = null
    private var people: List<Person>? = null
    private var pending = false
    private var pendingP = false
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
        emit?.invoke(Raw(x, s, p, if (failed) "error" else if (!online) "offline" else if (pending || pendingP) "pending" else "synced"))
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
        regs += meta.whereEqualTo("kind", "person").addSnapshotListener(io, MetadataChanges.INCLUDE) { q, e ->
            if (e != null) { if (people == null) people = emptyList(); fail(e) } // lending has a problem; the rest of the app keeps working
            if (q != null) {
                if (people == null || q.documentChanges.isNotEmpty()) people = q.documents.mapNotNull { d -> Person.from(d.data ?: emptyMap(), d.id.removePrefix("person_")) }
                pendingP = q.metadata.hasPendingWrites()
            }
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
    override fun stop() { emit = null; regs.forEach { it.remove() }; runCatching { net.unregisterNetworkCallback(netCb) }; io.shutdown() }
}
