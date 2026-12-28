package cvapps.startrack.cycle

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Sync
import cvapps.startrack.data.soon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Base64

/**
 * The copy of her data in her own account, only if she turns it on. Everything is locked on the phone first, with a password only she knows, see [Vault].
 *
 * It lies next to the diary, in documents whose names begin with "cyc". Older versions of the app do not know them and leave them alone.
 * "cyc" itself holds the salt and a seal to try a password on. In the others every day and every list is a field of its own, so two phones do not overwrite each other. The newer one counts.
 */
object HerSync {
    private const val HEAD = "cyc"; private const val SEAL = "Star Track"
    /** This phone keeps the copy up to date. */
    var on by mutableStateOf(false); private set
    /** The account has a copy that this phone has not opened yet. */
    var there by mutableStateOf(false); private set
    var waiting by mutableIntStateOf(0); private set
    /** Signed in, and the account can be asked. */
    var linked by mutableStateOf(false); private set
    private var col: CollectionReference? = null; @Volatile private var vault: Vault? = null; @Volatile private var read = false; private var salt = ""; private var busy = false; private val ui = Handler(Looper.getMainLooper()); private val db get() = Her.db
    private fun set(o: Boolean, t: Boolean) = ui.post { on = o; there = t }

    // ── following the diary's sync, on the database thread ──
    /** The password was given on this phone before. What changes is noted for the copy, also while signed out of Google by accident. */
    internal val active: Boolean get() { if (!read && HerDb.there(Hub.app)) { vault = Vault.load(db.row("-vault")?.v); salt = db.row("-salt")?.v ?: ""; read = true }; return vault != null }
    internal fun open(c: CollectionReference) { col = c; ui.post { linked = true }; busy = false; if (active) { set(true, false); check(c) }; push() }
    /** Somebody may have emptied the account from another phone. Then nothing here may say that there is a copy. */
    private fun check(c: CollectionReference) { c.document(HEAD).get(Source.SERVER).addOnSuccessListener(Hub.io) { d -> if (col === c && active) { if (d.exists()) take(d) else { off(); set(false, false) } } } }
    /** Nothing waits to go up. Also true without a copy. */
    internal fun clean() = !active || db.todo().isEmpty()
    /** Signed out, or somebody else signs in. The password has to be given again after this. */
    internal fun close() { col = null; ui.post { linked = false }; if (active) off(); set(false, false) }
    private fun off() { vault = null; salt = ""; busy = false; read = true; if (HerDb.there(Hub.app)) { db.drop("-vault"); db.drop("-salt"); db.quiet() } }

    /** A document came down. True when something on this phone changed. */
    internal fun take(d: DocumentSnapshot, first: Boolean = false): Boolean { val mine = active; if (d.id == HEAD) { val s = d.getString("s"); if (d.getBoolean("x") == true || s == null) { if (mine) off(); set(false, false) } else if (!mine) set(false, true) else if (s != salt) { off(); set(false, true) }; return false }
        val v = vault ?: return false; var changed = false; var late = false; val now = System.currentTimeMillis()
        @Suppress("UNCHECKED_CAST") (d.get("m") as? Map<String, Any?>)?.values?.forEach { x -> val r = (x as? String)?.let { v.open(it) }?.let { read(it) } ?: return@forEach; val here = db.row(r.k); val m = Row.merge(here, r, first, now)
            if (m != null) { db.put(m); changed = true; if (m !== r) { db.queue(r.k); late = true } } else if (Row.owed(here, r)) { db.queue(r.k); late = true } }
        if (late) poke(); return changed }
    private fun text(r: Row) = "${r.k}\n${r.at}\n${r.v}"
    private fun read(s: String): Row? { val a = s.indexOf('\n'); val b = s.indexOf('\n', a + 1); if (a < 1 || b < 0) return null; val k = s.take(a); if (k[0] == '-') return null; return Row(k, s.substring(b + 1), s.substring(a + 1, b).toLongOrNull() ?: return null) }

    // ── going up ──
    private val soon = Runnable { Hub.io.execute { runCatching { push() } } }
    internal fun poke() { ui.removeCallbacks(soon); ui.postDelayed(soon, 900) }
    internal fun wake() = push()
    /** Ten days share a document, the lists have their own. */
    private fun doc(v: Vault, k: String) = HEAD + v.name(Row(k, "", 0).day?.let { "days ${it / 10}" } ?: "lists")
    private fun push() { val c = col ?: return; if (!active) return; val v = vault ?: return; val l = db.todo(); ui.post { waiting = l.size }; if (l.isEmpty() || busy) return
        val sent = l.take(200); val docs = HashMap<String, HashMap<String, Any>>(); for ((k, _) in sent) db.row(k)?.let { docs.getOrPut(doc(v, k)) { HashMap() }[v.name(k)] = v.lock(text(it)) }
        busy = true; val b = c.firestore.batch(); docs.forEach { (id, m) -> b.set(c.document(id), hashMapOf("t" to FieldValue.serverTimestamp(), "m" to m), SetOptions.merge()) }
        // Offline this waits by itself. If the app is closed meanwhile, the queue is still there.
        b.commit().addOnCompleteListener(Hub.io) { r -> busy = false; if (r.isSuccessful && vault === v) { db.done(sent); push() } } }

    // ── turning it on and off ──
    /** Asks the account whether there is a copy already. */
    suspend fun look(): Boolean { val c = col ?: return false; val d = c.document(HEAD).get(Source.SERVER).soon(); val t = d.getString("s") != null && d.getBoolean("x") != true; if (!on) there = t; return t }
    private var asked: CollectionReference? = null
    /** The same, once, when she opens the section: the sync only hears about what is new, and the copy may be older than this phone. */
    suspend fun ask() { val c = col ?: return; if (on || there || asked === c) return; runCatching { look(); asked = c } }
    private suspend fun start(v: Vault, s: String) { Sync.onDb { vault = v; salt = s; read = true; db.batch { db.put(Row("-vault", v.save(), 0)); db.put(Row("-salt", s, 0)) } }; on = true; there = false; if (Her.own.alone) Her.set(Her.own.copy(alone = false)) }

    /** Makes a new copy with a new [password], in place of any there was. */
    suspend fun create(password: String) { val c = checkNotNull(col); val salt = Vault.salt(); val v = withContext(Dispatchers.Default) { Vault.of(password, salt) }; val s = Base64.getEncoder().encodeToString(salt)
        clear(c); c.document(HEAD).set(hashMapOf("t" to FieldValue.serverTimestamp(), "s" to s, "v" to v.lock(SEAL))).soon()
        start(v, s); Sync.onDb { db.batch { db.all().forEach { if (!it.local) db.queue(it.k) } }; push() } }

    /** Opens the copy that is there and puts it together with what is on this phone. False when the password is wrong. */
    suspend fun join(password: String): Boolean { val c = checkNotNull(col); val h = c.document(HEAD).get(Source.SERVER).soon(); val s = h.getString("s") ?: return false; val v = withContext(Dispatchers.Default) { Vault.of(password, Base64.getDecoder().decode(s)) }
        if (h.getString("v")?.let { v.open(it) } != SEAL) return false; val all = mine(c)
        start(v, s); Sync.onDb { val cloud = HashSet<String>(); db.batch { all.forEach { d -> if (d.id != HEAD) { take(d, true); @Suppress("UNCHECKED_CAST") (d.get("m") as? Map<String, Any?>)?.keys?.let { cloud += it } } }; db.all().forEach { if (!it.local && v.name(it.k) !in cloud) db.queue(it.k) } }; Her.reload(); push() }
        return true }
    private suspend fun mine(c: CollectionReference) = c.whereGreaterThanOrEqualTo(FieldPath.documentId(), HEAD).whereLessThan(FieldPath.documentId(), "cyd").get(Source.SERVER).soon().documents
    private suspend fun clear(c: CollectionReference) = mine(c).filter { it.id != HEAD }.chunked(400).forEach { l -> val b = c.firestore.batch(); l.forEach { b.delete(it.reference) }; b.commit().soon() }

    /** This phone goes on alone. The copy stays where it is. */
    suspend fun leave() { Sync.onDb { off() }; on = false; there = true; Her.set(Her.own.copy(alone = true)) }
    /** Deletes the copy in the account. Other phones see the mark that stays and go on alone, with all they have. */
    suspend fun delete() { val c = checkNotNull(col); clear(c); c.document(HEAD).set(hashMapOf("t" to FieldValue.serverTimestamp(), "x" to true)).soon(); Sync.onDb { off() }; on = false; there = false }
}
