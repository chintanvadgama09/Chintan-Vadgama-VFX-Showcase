package cvapps.expense.pay

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Telephony
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import cvapps.expense.Bell
import cvapps.expense.Hub
import cvapps.expense.MainActivity
import cvapps.expense.Phase
import cvapps.expense.R
import cvapps.expense.ToastMsg
import cvapps.expense.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId

/**
 * Payments that add themselves. Everything happens on this phone: a message is read, turned into an amount and a name, and
 * forgotten again. What is kept is the short list in [log], so nothing is added twice and nothing you removed comes back.
 */
object Pays {
    private lateinit var app: Context
    private val prefs by lazy { app.getSharedPreferences("pays", Context.MODE_PRIVATE) }
    private val file by lazy { AtomicFile(File(app.filesDir, "pays.json")) }
    private val one = Mutex()

    /** This copy of the app is the one that may read messages (the "full" flavour). */
    var built = false; private set
    var on by mutableStateOf(false); private set
    /** Bank alerts in the phone's mail app. */
    var mail by mutableStateOf(true); private set
    var cards by mutableStateOf(false); private set
    /** Say so with a notification each time. */
    var tell by mutableStateOf(true); private set
    var log by mutableStateOf(Log()); private set

    fun init(c: Context) {
        app = c
        built = runCatching { c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.contains(Manifest.permission.RECEIVE_SMS) == true }.getOrDefault(false)
        on = built && prefs.getBoolean("on", false); mail = prefs.getBoolean("mail", true); cards = prefs.getBoolean("cards", false); tell = prefs.getBoolean("tell", true)
        if (built) log = read()
    }
    fun choose(on: Boolean = this.on, mail: Boolean = this.mail, cards: Boolean = this.cards, tell: Boolean = this.tell) {
        this.on = on; this.mail = mail; this.cards = cards; this.tell = tell
        prefs.edit { putBoolean("on", on); putBoolean("mail", mail); putBoolean("cards", cards); putBoolean("tell", tell) }
    }

    fun smsOk(c: Context) = c.checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED && c.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED
    fun noteOk(c: Context) = c.packageName in NotificationManagerCompat.getEnabledListenerPackages(c)
    fun ear(c: Context) = ComponentName(c, NoteEar::class.java)

    // ── the list on disk ──────────────────────────────────────
    private fun read(): Log = runCatching {
        val a = JSONArray(String(file.readFully()))
        Log(List(a.length()) { i ->
            val o = a.getJSONObject(i); val w = o.getJSONArray("w")
            Seen(o.getString("i"), o.getLong("t"), Pay(o.getDouble("a"), o.optString("p"), o.optString("v"), o.optString("r"), Kind.valueOf(o.optString("k", "UPI"))), List(w.length()) { w.getString(it) }.toSet(), State.valueOf(o.getString("s")), o.optString("x"), o.optBoolean("q", true))
        })
    }.getOrDefault(Log())
    private fun keep(l: Log) {
        log = l
        val bytes = JSONArray(l.items.map { JSONObject(mapOf("i" to it.id, "t" to it.at, "a" to it.pay.amount, "p" to it.pay.payee, "v" to it.pay.vpa, "r" to it.pay.ref, "k" to it.pay.kind.name, "w" to JSONArray(it.ways.toList()), "s" to it.state.name, "x" to it.txn, "q" to it.sure)) }).toString().toByteArray()
        runCatching { val out = file.startWrite(); try { out.write(bytes); file.finishWrite(out) } catch (e: Exception) { file.failWrite(out) } }
    }
    private fun mark(s: Seen) = keep(log.with(s))

    // ── hearing about a payment ───────────────────────────────
    private val fresh = LinkedHashMap<String, Long>()
    /** The very same words again: a notification that was only refreshed, or the messages app repeating what the phone already got. */
    private fun repeated(text: String): Boolean = synchronized(fresh) {
        val k = text.filter { it.isLetterOrDigit() }; val now = SystemClock.elapsedRealtime(); val was = fresh.put(k, now)
        if (fresh.size > 60) fresh.remove(fresh.keys.first())
        was != null && now - was < 180_000
    }

    fun hear(text: String, via: Via, way: String, at: Long, title: String = "", done: () -> Unit = {}) {
        val p = if (on) Reader.read(text, via, title) else null
        if (p == null || !p.back && (p.kind == Kind.OTHER || p.kind == Kind.CARD && !cards) || repeated(text)) { done(); return }
        Hub.scope.launch(Dispatchers.Default) {
            try { one.withLock {
                val (l, take) = log.take(p, way, at, "p" + at.toString(36) + (100..999).random()); if (l !== log) keep(l)
                when (take) {
                    is Take.New -> add(take.seen, true)
                    is Take.Same -> better(take.seen, take.before)
                    is Take.Back -> take.seen?.let { back(it) }
                }
            } } finally { done() }
        }
    }

    /** Payments noticed while the entries couldn't be reached: added as soon as the app has them. */
    fun catchUp() { if (log.items.any { it.state == State.New }) Hub.scope.launch(Dispatchers.Default) { one.withLock { for (s in log.items.filter { it.state == State.New }) add(s, false) } } }

    private fun titleOf(p: Pay, s: Settings) = s.payees[p.key]?.name?.ifEmpty { null } ?: p.payee.ifEmpty { t("pay.unnamed") }
    /** Your own choice first, then what this shop was last time, then an idea from the name. */
    private fun catOf(p: Pay, sn: Snap): String? {
        val name = titleOf(p, sn.s)
        return sn.s.payees[p.key]?.cat?.ifEmpty { null } ?: sn.own.firstOrNull { !it.income && p.payee.isNotEmpty() && it.note.equals(name, true) && it.category != "other" }?.category ?: Guess.cat(p.payee) ?: Guess.cat(p.vpa.substringBefore('@'))
    }
    private fun dayOf(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    fun idOf(s: Seen) = if (s.pay.ref.isNotEmpty()) "u" + s.pay.ref else s.id
    fun entry(s: Seen, sn: Snap): Pair<Txn, Boolean> {
        val c = catOf(s.pay, sn)
        return Txn(idOf(s), false, s.pay.amount, c ?: "other", dayOf(s.at), if (s.pay.kind == Kind.CARD) "card" else "upi", titleOf(s.pay, sn.s).take(80), s.at, true) to (c != null)
    }
    /** You typed this one in yourself around the same time. */
    private fun typed(s: Seen, sn: Snap) = (sn.own.asSequence().filter { !it.auto && !it.income }.map { Triple(it.amount, it.date, it.createdAt) } + sn.trips.asSequence().flatMap { t -> t.items.asSequence().filter { !it.pay || it.by == t.me }.map { Triple(it.amount, it.date, it.at) } })
        .any { (a, d, c) -> Log.cents(a) == Log.cents(s.pay.amount) && d == dayOf(s.at) && kotlin.math.abs(c - s.at) < 20 * 60_000 }
    /** Money moved between your own accounts. */
    private fun self(p: Pay, sn: Snap): Boolean {
        fun words(x: String) = x.lowercase().split(' ').filter { it.length > 1 }.toSet()
        val me = words(sn.user?.name ?: return false); return me.size > 1 && words(p.payee).containsAll(me)
    }

    private suspend fun add(s: Seen, live: Boolean) {
        val sn = Hub.wake()
        if (sn == null) { if (Hub.phase == Phase.Auth) mark(s.copy(state = State.Skipped)); return } // no entries to add it to; or it stays New and catchUp() has another go when the app is opened
        if (sn.s.payees[s.pay.key]?.skip == true || self(s.pay, sn)) { mark(s.copy(state = State.Skipped)); return }
        if (sn.own.any { it.id == idOf(s) }) { mark(s.copy(state = State.Added, txn = idOf(s))); return }
        if (typed(s, sn)) { mark(s.copy(state = State.Known)); return }
        val (x, sure) = entry(s, sn)
        withContext(Dispatchers.Main) { Hub.add(x) }
        mark(s.copy(state = State.Added, txn = x.id, sure = sure)); Hub.flush()
        if (live) announce(s, x, sn, sure)
    }
    private suspend fun better(s: Seen, before: Seen) {
        if (s.state != State.Added || before.pay.payee.isNotEmpty() || s.pay.payee.isEmpty()) return
        val sn = Hub.wake() ?: return; val x = sn.own.firstOrNull { it.id == s.txn } ?: return
        if (x.note != titleOf(before.pay, sn.s)) return // you have named it already
        val c = catOf(s.pay, sn); val n = x.copy(note = titleOf(s.pay, sn.s).take(80), category = if (x.category == "other" && c != null) c else x.category)
        withContext(Dispatchers.Main) { Hub.fix(n) }
        mark(s.copy(sure = s.sure || c != null)); Hub.flush(); announce(s, n, sn, s.sure || c != null)
    }
    private suspend fun back(s: Seen) {
        if (s.state != State.Added) return
        val sn = Hub.wake() ?: return; val x = sn.own.firstOrNull { it.id == s.txn }
        if (x != null) withContext(Dispatchers.Main) { Hub.remove(x) }
        mark(s.copy(state = State.Gone)); Hub.flush()
        val say = t("pay.back", "v" to money(s.pay.amount, sn.cur), "n" to titleOf(s.pay, sn.s))
        if (Hub.visible) Hub.say(ToastMsg(say, ms = 7000)) else post(s, base(s, say, t("pay.back_b")).build())
    }

    // ── what you can do with one ──────────────────────────────
    fun seenFor(txn: String) = log.items.firstOrNull { it.txn == txn }
    /** Entries that still need a category, newest first. */
    fun open(sn: Snap): List<Txn> { val ids = log.items.asSequence().filter { it.state == State.Added && !it.sure }.map { it.txn }.toHashSet(); return if (ids.isEmpty()) emptyList() else sn.own.filter { it.id in ids && it.category == "other" } }
    fun settled(txn: String) { seenFor(txn)?.let { if (!it.sure) mark(it.copy(sure = true)) } }
    fun gone(txn: String) { seenFor(txn)?.let { mark(it.copy(state = State.Gone)) } }
    fun undone(txn: String) { seenFor(txn)?.let { mark(it.copy(state = State.Added)) } }

    suspend fun undo(id: String) = one.withLock {
        val s = log.find(id) ?: return@withLock; val sn = Hub.wake() ?: return@withLock
        sn.own.firstOrNull { it.id == s.txn }?.let { withContext(Dispatchers.Main) { Hub.remove(it) } }
        mark(s.copy(state = State.Gone)); Hub.flush()
    }
    suspend fun toTrip(id: String, trip: String) = one.withLock {
        val s = log.find(id) ?: return@withLock; val sn = Hub.wake() ?: return@withLock
        val x = sn.own.firstOrNull { it.id == s.txn } ?: return@withLock; val t = sn.trip(trip) ?: return@withLock
        withContext(Dispatchers.Main) { Hub.moveToTrip(x, t, quiet = true) }; Hub.flush()
    }

    // ── payments from before: old bank messages ───────────────
    class Old(val seen: Seen, val entry: Txn, val sure: Boolean, /** An entry with the same amount is already there that day. */ val maybe: Boolean)
    suspend fun past(c: Context, from: Long): List<Old> = withContext(Dispatchers.IO) {
        val sn = Hub.snap ?: return@withContext emptyList()
        val have = sn.own.groupBy { it.date }; val ids = sn.own.mapTo(HashSet()) { it.id }; val out = ArrayList<Old>(); val undone = HashSet<String>()
        runCatching {
            c.contentResolver.query(Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE), "${Telephony.Sms.DATE} >= ?", arrayOf("$from"), "${Telephony.Sms.DATE} DESC")?.use { q ->
                val refs = HashSet<String>()
                while (q.moveToNext()) {
                    if (!header(q.getString(0) ?: continue)) continue
                    val at = q.getLong(2); val p = Reader.read(q.getString(1) ?: continue, Via.SMS) ?: continue
                    if (p.back) { if (p.ref.isNotEmpty()) undone += p.ref; continue }
                    if (p.kind == Kind.OTHER || p.kind == Kind.CARD && !cards) continue
                    if (p.ref.isNotEmpty() && !refs.add(p.ref) || sn.s.payees[p.key]?.skip == true || self(p, sn)) continue
                    val s = Seen("p" + at.toString(36) + Log.cents(p.amount).toString(36), at, p, setOf("sms"))
                    if (idOf(s) in ids || (log.take(p, "sms", at, "x").second is Take.Same) || log.items.any { it.ways == setOf("sms") && it.at == at && it.pay.amount == p.amount }) continue
                    val (x, sure) = entry(s, sn)
                    out += Old(s, x, sure, have[x.date].orEmpty().any { !it.income && Log.cents(it.amount) == Log.cents(x.amount) })
                }
            }
        }
        out.filter { it.seen.pay.ref !in undone }
    }
    /** Puts them in the list. The ones you left out are remembered too, so they aren't offered again. */
    fun addPast(pick: List<Old>, rest: List<Old>): List<Txn> {
        keep(Log((log.items + pick.map { it.seen.copy(state = State.Added, txn = it.entry.id, sure = it.sure) } + rest.map { it.seen.copy(state = State.Skipped) }).sortedByDescending { it.at }))
        return pick.map { it.entry }
    }
    fun dropPast(pick: List<Old>) { val ids = pick.mapTo(HashSet()) { it.seen.id }; keep(Log(log.items.filter { it.id !in ids })) }

    /** Banks write from a name ("VM-HDFCBK", "JD-SBIUPI-S") or a short number; people write from a phone number. */
    fun header(from: String): Boolean { val s = from.trim(); return Regex("[A-Za-z]{2}[- ]?[A-Za-z0-9]{3,9}(?:[- ][A-Za-z])?").matches(s) || Regex("\\d{4,8}").matches(s) }

    // ── telling you ───────────────────────────────────────────
    private fun announce(s: Seen, x: Txn, sn: Snap, sure: Boolean) {
        val what = "${money(x.amount, sn.cur)} · ${x.note}"; val where = if (sure) t("pay.in", "c" to sn.s.cat(x.category).name) else t("pay.what")
        if (Hub.visible) { Hub.say(ToastMsg("$what\n$where", t("c.undo"), ms = 6000) { Hub.scope.launch { undo(s.id) } }); return }
        if (!tell) return
        val b = base(s, what, where).addAction(0, t("c.undo"), tap(s, "UNDO"))
        sn.live.firstOrNull { it.cur == sn.cur }?.let { b.addAction(0, t("pay.to_trip", "n" to it.name), tap(s, "TRIP", it.id)) }
        post(s, b.build())
    }
    private fun tap(s: Seen, what: String, trip: String = "") = PendingIntent.getBroadcast(app, (s.id + what).hashCode(), Intent(app, PayTap::class.java).setAction(what).putExtra("id", s.id).putExtra("trip", trip), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun base(s: Seen, title: String, text: String) = NotificationCompat.Builder(app, "pays").setSmallIcon(R.drawable.ic_note).setColor(0xFFFF6A2B.toInt()).setContentTitle(title).setContentText(text).setAutoCancel(true)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_STATUS)
        .setContentIntent(PendingIntent.getActivity(app, s.id.hashCode(), Intent(app, MainActivity::class.java).setAction("cvapps.expense.PAY").putExtra("txn", idOf(s)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    @SuppressLint("MissingPermission")
    private fun post(s: Seen, n: Notification) {
        if (!Bell.allowed(app)) return
        val nm = app.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("pays", t("pay.channel"), NotificationManager.IMPORTANCE_LOW))
        nm.notify(s.id.hashCode(), n)
    }
    fun hush(id: String) = app.getSystemService(NotificationManager::class.java).cancel(id.hashCode())
}
