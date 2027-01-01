package cvapps.expense

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestoreException
import cvapps.expense.data.*
import cvapps.expense.pay.Pay
import cvapps.expense.pay.Pays
import cvapps.expense.ui.Fonts
import cvapps.expense.ui.Nav
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Hub.init(this)
        Pays.init(this)
    }
}

enum class Phase { Boot, Auth, App }

class ToastMsg(val text: String, val action: String? = null, val error: Boolean = false, val ms: Int = 4200, val onAction: () -> Unit = {})

/** App-wide state and actions. The UI only reads snapshot state from here and calls these functions. */
object Hub {
    val DEFAULT_ACCENT = Color(0xFFFF6A2B)
    val ACCENTS = listOf("#ff6a2b" to "Ember", "#f2b02e" to "Amber", "#4cc38a" to "Mint", "#22b8ae" to "Teal", "#4a9eff" to "Sky", "#8b7dff" to "Iris", "#f2618e" to "Rose")
    /** Presets from the first version of the web app, mapped to today's equivalents. */
    private val LEGACY = mapOf("#2a7f7a" to "#22b8ae", "#5a6e96" to "#4a9eff", "#5f7d58" to "#4cc38a", "#9a5f45" to "#ff6a2b", "#75587f" to "#8b7dff", "#8f7535" to "#f2b02e", "#94566a" to "#f2618e")
        .mapValues { parseHex(it.value)!! }

    lateinit var ctx: Context private set
    private val prefs by lazy { ctx.getSharedPreferences("cvx", Context.MODE_PRIVATE) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var phase by mutableStateOf(Phase.Boot)
    var snap by mutableStateOf<Snap?>(null); private set
    var toast by mutableStateOf<ToastMsg?>(null)
    var signingIn by mutableStateOf(false); private set
    /** Goes up after each new entry is saved; the add button answers with a tick. */
    var savedPulse by mutableIntStateOf(0); private set
    /** Goes up when someone is fully paid off; the screen answers with confetti. */
    var party by mutableIntStateOf(0); private set
    /** A shortcut tapped before the ledger was ready ("expense", "income", "lend", "ledger", "lending", "pay:<entry>", "join:<code>", "trip:<id>"). */
    var pendingShortcut by mutableStateOf<String?>(null)
    /** Waiting for an invitation to be made or accepted. */
    var linking by mutableStateOf(false); private set
    /** The app is on screen right now. */
    var visible = false; private set

    // ── appearance (this phone), accent also synced to the account ──
    var theme by mutableStateOf("dark"); private set
    var accent by mutableStateOf(DEFAULT_ACCENT); private set
    var scale by mutableFloatStateOf(1.1f); private set
    var compact by mutableStateOf(false); private set
    var haptics by mutableStateOf(true); private set
    /** Home and the widget show the total balance first, with this month below it. */
    var total by mutableStateOf(false); private set
    var range by mutableStateOf("30D"); private set
    /** Ask for the phone's fingerprint or PIN when the app opens. */
    var lock by mutableStateOf(false); private set
    var locked by mutableStateOf(false); private set
    var bellHour by mutableIntStateOf(-1); private set
    /** Tell you now and then what friends did on your trips. */
    var alerts by mutableStateOf(true); private set

    private var store: Store? = null
    private var user: User? = null
    private var lastRaw: Raw? = null
    private var offeredImport = false

    fun init(app: Context) {
        ctx = app
        Lang.set(prefs.getString("lang", "en"))
        theme = prefs.getString("theme", "dark")!!
        accent = parseHex(prefs.getString("accent", null)) ?: DEFAULT_ACCENT
        scale = prefs.getFloat("fs", 1.1f)
        compact = prefs.getBoolean("compact", false)
        haptics = prefs.getBoolean("haptics", true)
        total = prefs.getBoolean("total", false)
        range = prefs.getString("range", "30D")!!
        lock = prefs.getBoolean("lock", false); locked = lock
        bellHour = Bell.hour(app); alerts = prefs.getBoolean("alerts", true)
    }

    private var booted = false
    /** Called when the screen opens, so a reminder or the widget waking the process never starts the database. */
    fun boot() {
        if (booted) return
        booted = true
        Fonts.load(ctx)
        scope.launch { open() }
    }

    private val opening = Mutex()
    private suspend fun open() = opening.withLock {
        if (store != null) return@withLock
        if (prefs.getString("mode", null) == "local") { begin(LocalStore(ctx), null); return@withLock }
        val u = withContext(Dispatchers.IO) { runCatching { Cloud.user(ctx) }.getOrNull() }
        if (store == null) { if (u != null) begin(CloudStore(ctx, Cloud.db(ctx), u.uid, ::cloudError), u) else phase = Phase.Auth }
    }
    private val ready = MutableStateFlow<Snap?>(null)
    /** The entries, also when a payment arrives while the app is closed. There is only ever one store, whoever asked first. */
    suspend fun wake(): Snap? = withContext(Dispatchers.Main) {
        if (store == null) open()
        if (store == null) null else withTimeoutOrNull(8000) { ready.filterNotNull().first() }
    }
    suspend fun flush() { runCatching { store?.flush() } }
    fun say(m: ToastMsg) { toast = m }

    private fun begin(s: Store, u: User?) {
        end()
        store = s; user = u
        s.start { raw -> build(s, raw) }
    }
    private fun end() { store?.stop(); store = null; ready.value = null; lastRaw = null; offeredImport = false; ranRules.clear(); kept.clear(); answered.clear() }

    /** Runs on the store's background thread: sort, total and rate everything before the UI sees it. */
    private fun build(s: Store, raw: Raw) {
        lastRaw = raw
        val st = Settings.from(raw.settings)
        val own = raw.txns.sortedWith(BY_DATE)
        val shares = raw.trips.flatMap { it.shares(st.currency) }
        val all = if (shares.isEmpty()) own else (own + shares).sortedWith(BY_DATE)
        val agg = compute(all, st)
        val sn = Snap(all, st, raw.status, s.cloud, user, agg, Lend(raw.people, agg.t), own, raw.trips.sortedWith(compareBy<Trip> { it.done }.thenByDescending { maxOf(it.last, it.createdAt) }))
        scope.launch(Dispatchers.Main) {
            if (store !== s) return@launch
            st.lang?.let { if (it != Lang.code && LANGS.any { l -> l.first == it }) applyLang(it) }
            parseHex(st.accent)?.let { if (it != accent) applyAccent(LEGACY[st.accent!!.lowercase()] ?: it) }
            snap = sn; ready.value = sn
            if (phase != Phase.App) { phase = Phase.App; Pays.catchUp() }
            if (s.cloud && !offeredImport) offerImport()
            runRules(sn); keepBudgets(sn); checkWaits(sn)
        }
        if (store === s) runCatching { Bell.sync(ctx, sn); Alerts.sync(ctx, sn); Widget.sync(ctx, sn, accent.toArgb(), lock, total) }
    }

    /** Writes down the budget of every finished month, once. Waits while offline: another phone may know better. */
    private val kept = HashSet<String>()
    private fun keepBudgets(sn: Snap) {
        if (sn.status != "synced" && sn.status != "local") return
        val new = unkept(sn.a, sn.s).filter { kept.add(it.key) }
        if (new.isNotEmpty()) save("budgets" to sn.s.budgets + new)
    }
    fun setMonthBudget(m: Int, v: Double) = save("budgets" to snap?.s?.budgets.orEmpty() + (monthKey(m) to v))
    fun setGoal(name: String, amount: Double) = save("goal" to mapOf("name" to name.trim().take(40), "amount" to amount))

    // ── entries that add themselves every month ───────────────
    private val ranRules = HashSet<String>()
    private fun runRules(sn: Snap) {
        val (add, rules) = dueRules(sn.s.rules, sn.a.t)
        val new = add.filter { ranRules.add(it.id) }
        if (new.isEmpty()) return
        store?.put(new); save("recurring" to rules.map { it.toMap() })
        val x = new.first(); val name = x.note.ifEmpty { sn.s.cat(x.category).name }
        toast = ToastMsg(if (new.size == 1) t("rep.added", "n" to name, "v" to money(x.amount, sn.cur)) else t("rep.added_n", "n" to new.size), ms = 6000)
    }
    /** Repeats [x] on the same day of every following month. */
    fun repeatMonthly(x: Txn): Rule? {
        val dom = x.dom; val sn = snap ?: return null
        var next = nextMonth(x.day, dom); while (next <= today()) next = nextMonth(next, dom)
        val r = Rule(newId(), x.income, x.amount, x.category, x.method, x.note, dom, str(next))
        setRules(sn.s.rules + r); return r
    }
    fun setRules(list: List<Rule>) = save("recurring" to list.map { it.toMap() })

    /** "Today" moved on while the app was in the background. */
    /** Goes up each time the app comes to the front, for screens that show what the phone allows. */
    var resumes by mutableIntStateOf(0); private set
    fun seen() { resumes++ }
    fun resumed() {
        resumes++
        val s = store ?: return
        val r = lastRaw ?: return
        if (snap?.a?.t != today()) scope.launch(Dispatchers.Default) { build(s, r) }
    }

    // ── app lock ──────────────────────────────────────────────
    private var leftAt = 0L
    fun left() { visible = false; leftAt = SystemClock.elapsedRealtime() }
    /** Coming back within a minute (picking a contact, sharing a reminder) does not ask again. */
    fun back() { visible = true; if (lock && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 60_000) locked = true }
    fun unlock() { locked = false }
    fun chooseLock(v: Boolean) { lock = v; prefs.edit { putBoolean("lock", v) }; snap?.let { Widget.sync(ctx, it, accent.toArgb(), v, total) } }
    fun chooseTotal(v: Boolean) { total = v; prefs.edit { putBoolean("total", v) }; snap?.let { Widget.sync(ctx, it, accent.toArgb(), lock, v) } }
    fun chooseBell(h: Int) { bellHour = h; Bell.setHour(ctx, h) }
    fun chooseAlerts(v: Boolean) { alerts = v; prefs.edit { putBoolean("alerts", v) }; snap?.let { Alerts.sync(ctx, it) } }

    // ── account ───────────────────────────────────────────────
    fun tryLocal() { prefs.edit { putString("mode", "local") }; begin(LocalStore(ctx), null) }

    fun signIn(activity: Activity) {
        if (signingIn) return
        signingIn = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { Cloud.init(ctx) }
                Cloud.signIn(activity)
                val u = Cloud.user(ctx) ?: return@launch
                prefs.edit { remove("mode") }
                begin(CloudStore(ctx, Cloud.db(ctx), u.uid, ::cloudError), u)
            } catch (e: Throwable) {
                // Google reports its own refusals as a "cancellation" too, so only the wording tells them from a person backing out.
                val msg = e.message.orEmpty()
                val setup = listOf("28444", "developer console", "reauth").any { msg.contains(it, true) }
                when {
                    setup -> toast = ToastMsg(t("auth.setup"), t("auth.copy"), error = true, ms = 12000) { copyFingerprint() }
                    e is GetCredentialCancellationException && (msg.isBlank() || msg.contains("cancel", true)) -> {}
                    e is NoCredentialException -> toast = ToastMsg(t("auth.no_acc"), error = true)
                    e is FirebaseNetworkException -> toast = ToastMsg(t("auth.network"), error = true)
                    else -> toast = ToastMsg(t("auth.failed", "code" to " (${e.message?.take(90) ?: e.javaClass.simpleName})"), error = true, ms = 7000)
                }
            } finally { signingIn = false }
        }
    }

    private fun copyFingerprint() {
        val sha = Cloud.fingerprint(ctx) ?: return
        ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("SHA-1", sha))
        if (Build.VERSION.SDK_INT < 33) toast = ToastMsg(t("auth.copied")) // newer phones show their own confirmation
    }

    fun signOut() {
        val cloud = store?.cloud == true
        end(); prefs.edit { remove("mode") }
        Bell.clear(ctx); Alerts.clear(ctx); Widget.clear(ctx)
        Nav.reset()
        phase = Phase.Auth
        scope.launch { if (cloud) withContext(Dispatchers.IO) { Cloud.signOut(ctx) }; snap = null; user = null }
    }

    private fun cloudError(msg: String) { scope.launch(Dispatchers.Main) { toast = ToastMsg(msg, error = true, ms = 7000) } }

    private fun offerImport() {
        offeredImport = true
        scope.launch {
            val local = LocalStore(ctx)
            val raw = withContext(Dispatchers.IO) { local.read() } ?: return@launch
            val n = raw.txns.size + raw.people.sumOf { it.loans.size } + raw.trips.sumOf { it.items.size.coerceAtLeast(1) }
            if (n > 0) toast = ToastMsg(t("toast.found", "n" to n), t("toast.move"), ms = 12000) {
                val s = store ?: return@ToastMsg
                snap?.let { sn -> fillFrom(raw.settings, sn).let { if (it.isNotEmpty()) s.save(it) } }
                s.put(raw.txns); raw.people.forEach(s::putPerson); raw.trips.forEach(s::putTrip); local.erase(); toast = ToastMsg(t("toast.moved", "n" to n))
            }
        }
    }

    // ── entries ───────────────────────────────────────────────
    fun newId() = store?.newId() ?: System.nanoTime().toString(36)
    fun add(x: Txn) { store?.put(listOf(x)) }
    fun addMany(list: List<Txn>, undone: () -> Unit) {
        store?.put(list); savedPulse++
        toast = ToastMsg(t("pay.added_n", "n" to list.size), t("c.undo"), ms = 9000) { store?.remove(list.map { it.id }); undone() }
    }
    fun addNew(x: Txn) { add(x); savedPulse++ }
    fun update(x: Txn) { store?.update(x); snap?.own?.firstOrNull { it.id == x.id }?.let { if (it.auto) learn(it, x) } }
    /** A change the app makes by itself: nothing to learn from it. */
    fun fix(x: Txn) { store?.update(x) }
    fun remove(x: Txn) { store?.remove(listOf(x.id)) }
    fun removeWithUndo(x: Txn) {
        if (x.trip.isNotEmpty()) { val tr = snap?.trip(x.trip) ?: return; removeCost(tr, tr.item(x.cost) ?: return); return }
        remove(x); if (x.auto) Pays.gone(x.id)
        toast = ToastMsg(t("l.deleted", "v" to money(x.amount, snap?.cur ?: "INR")), t("c.undo")) { add(x); if (x.auto) Pays.undone(x.id) }
    }
    /** You put an automatic entry somewhere else: the next payment to the same shop goes there by itself. */
    private fun learn(old: Txn, new: Txn) {
        val sn = snap ?: return; val pay = Pays.seenFor(old.id)?.pay
        Pays.settled(old.id)
        val key = pay?.key ?: Pay.key(old.note); val was = sn.s.payees[key]
        if (key.length < 3 || old.category == new.category && old.note == new.note) return
        // a shop that came without a name keeps the one you gave it; elsewhere a note may just be about this one time
        val name = if (pay != null && pay.payee.isEmpty() && new.note != old.note) new.note else was?.name.orEmpty()
        val cat = if (old.category != new.category) new.category else was?.cat.orEmpty()
        if (cat.isEmpty() && name.isEmpty()) return
        setPayee(key, Payee(cat, name))
        if (cat.isNotEmpty() && was?.cat != cat) toast = ToastMsg(t("pay.learned", "n" to new.note.ifEmpty { old.note }, "c" to sn.s.cat(cat).name), ms = 5000)
    }
    fun setPayee(key: String, p: Payee) = save("payees" to ((snap?.s?.payees.orEmpty() + (key to p)).mapValues { it.value.toMap() }))
    fun repeatToday(x: Txn) {
        if (x.trip.isNotEmpty()) {
            val tr = snap?.trip(x.trip) ?: return; val c = tr.item(x.cost) ?: return
            if (tr.done) { toast = ToastMsg(t("tr.done_lock"), error = true); return }
            addCost(tr, Cost(newId(), false, c.amount, c.note, c.category, str(today()), c.by, "", c.split, c.even, System.currentTimeMillis()), true); return
        }
        val n = x.copy(id = newId(), date = str(today()), createdAt = System.currentTimeMillis())
        addNew(n)
        toast = ToastMsg("${t("x.repeated")} · ${money(x.amount, snap?.cur ?: "INR")}", t("c.undo")) { remove(n) }
    }
    fun wipe() {
        val n = snap?.own.orEmpty()
        store?.remove(n.map { it.id }); toast = ToastMsg(t("s.deleted", "n" to n.size))
    }
    fun loadSample() {
        val sn = snap ?: return
        val (list, budget) = sampleData(sn.cur)
        store?.put(list); store?.putTrip(sampleTrip(sn.cur, newId()))
        if (sn.s.monthlyBudget == 0.0) save("monthlyBudget" to budget)
        toast = ToastMsg(t("toast.sample", "n" to list.size))
    }

    // ── lending ───────────────────────────────────────────────
    private fun person(id: String) = snap?.lend?.find(id)
    /** Finds the person by name or makes a new one. The caller writes the result. */
    fun personFor(name: String, phone: String): Pair<Person, Boolean> {
        val old = snap?.lend?.named(name)
        return if (old != null) old to false else Person(newId(), name.trim().take(60), phone, "", System.currentTimeMillis(), emptyList()) to true
    }
    /** Saves an entry for [p] (which may not be stored yet). Paying someone off clears the due date. */
    fun addLoan(p: Person, isNew: Boolean, l: Loan, due: String? = null, quiet: Boolean = false): () -> Unit {
        val s = store ?: return {}
        val after = p.copy(loans = p.loans.filter { it.id != l.id } + l, due = due ?: p.due)
        if (isNew) s.putPerson(after) else {
            s.putLoan(p.id, l)
            val d = if (after.settled) "" else after.due
            if (d != p.due) s.patchPerson(p.id, mapOf("due" to d))
        }
        savedPulse++
        val edited = p.loans.any { it.id == l.id }; val cleared = after.settled && !p.settled
        if (cleared) party++
        val undo = {
            when { isNew -> s.dropPerson(p.id); edited -> s.putPerson(p); else -> { s.dropLoan(p.id, l.id); if (p.due != after.due || cleared) s.patchPerson(p.id, mapOf("due" to p.due)) } }
        }
        if (!quiet) toast = ToastMsg(if (cleared) t("ln.all_clear", "n" to p.name) else "${t(if (l.gave) "ln.gave" else "ln.got")} · ${p.name} · ${money(l.amount, snap?.cur ?: "INR")}", t("c.undo"), onAction = undo)
        return undo
    }
    /** You paid [total]; everyone in [who] owes you [each]. Your own part becomes a normal expense when [mineCat] is set. */
    fun split(total: Double, each: Double, who: List<Pair<String, String>>, note: String, mineCat: String?) {
        val now = System.currentTimeMillis(); val day = str(today()); val cur = snap?.cur ?: "INR"
        val undo = who.map { (n, ph) -> val (p, new) = personFor(n, ph); addLoan(p, new, Loan(newId(), true, each, day, note, now), quiet = true) }
        val mine = Math.round((total - each * who.size) * 100) / 100.0
        val x = if (mineCat != null && mine > 0) Txn(newId(), false, mine, mineCat, day, recall("method", "upi"), note, now) else null
        if (x != null) add(x)
        toast = ToastMsg(t("ln.split_done", "v" to money(total, cur), "e" to money(each, cur)), t("c.undo"), ms = 7000) { undo.forEach { it() }; if (x != null) remove(x) }
    }
    fun removeLoan(p: Person, l: Loan) {
        store?.dropLoan(p.id, l.id)
        toast = ToastMsg(t("l.deleted", "v" to money(l.amount, snap?.cur ?: "INR")), t("c.undo")) { store?.putLoan(p.id, l) }
    }
    fun cheer() { party++ }
    fun removePerson(p: Person) { store?.dropPerson(p.id); toast = ToastMsg(t("s.removed", "n" to p.name), t("c.undo"), ms = 8000) { store?.putPerson(p) } }
    fun editPerson(p: Person, name: String, phone: String) { store?.patchPerson(p.id, mapOf("name" to name.trim().take(60), "phone" to phone)) }
    fun setDue(p: Person, due: String) { store?.patchPerson(p.id, mapOf("due" to due)) }

    // ── trips ─────────────────────────────────────────────────
    private val myName get() = user?.name?.trim()?.substringBefore(' ')?.take(40)?.ifEmpty { null } ?: t("ln.me")
    val uid get() = user?.uid

    fun newTrip(name: String, look: Int, people: List<String>): Trip {
        val now = System.currentTimeMillis()
        val all = listOf(myName) + people
        val mates = all.mapIndexed { i, n -> Mate(newId(), n.trim().take(40), "", now + i) }
        val tr = Trip(newId(), name.trim().take(60), look, snap?.cur ?: "INR", false, "", "", emptyList(), mates, emptyList(), mates[0].id, false, now)
        store?.putTrip(tr); savedPulse++
        return tr
    }
    /** The newest version of a trip: an undo may come long after the screen it was offered on. */
    private fun cur(tr: Trip) = snap?.trip(tr.id) ?: tr
    /** The line for the activity list. Your own trips don't keep one. */
    private fun Trip.act(k: String, on: String = "", n: String = "", v: Double = 0.0): Act? =
        if (!shared) null else Act(newId(), user?.uid.orEmpty(), mate(me)?.name?.takeIf { !isMe(it) } ?: myName, System.currentTimeMillis(), k, on, n, v)
    private fun cloud(go: (CloudStore) -> Unit) { (store as? CloudStore)?.let(go) }
    private fun Trip.bossy(): Boolean { if (!boss) toast = ToastMsg(t("tr.only_admin"), error = true); return boss }

    fun editTrip(x: Trip, name: String, look: Int) {
        val tr = cur(x); if (!tr.bossy()) return; val n = name.trim().take(60)
        store?.patchTrip(tr, mapOf("name" to n, "look" to look), tr.act("name", n = n))
    }
    fun setTripBudget(x: Trip, v: Double) { val tr = cur(x); if (tr.bossy()) store?.patchTrip(tr, mapOf("budget" to v), tr.act("budget", v = v)) }
    fun closeTrip(x: Trip, done: Boolean) {
        fun go(d: Boolean) { val tr = cur(x); store?.patchTrip(tr, mapOf("done" to d), tr.act(if (d) "done" else "open")) }
        if (!cur(x).bossy()) return
        go(done); if (done && x.settled) party++
        toast = ToastMsg(t(if (done) "tr.closed" else "tr.reopened", "n" to x.name), t("c.undo")) { go(!done) }
    }
    /** Your own trip can come back; one that others are in is really gone (or left), so that is asked twice beforehand. */
    fun removeTrip(x: Trip) {
        val tr = cur(x); store?.dropTrip(tr, tr.act("leave", tr.me.ifEmpty { tr.my }))
        toast = if (tr.shared) ToastMsg(t(if (tr.owner == uid) "s.removed" else "tr.left", "n" to tr.name)) else ToastMsg(t("s.removed", "n" to tr.name), t("c.undo"), ms = 8000) { store?.putTrip(tr) }
    }

    fun addMate(x: Trip, name: String) { val tr = cur(x); if (!tr.bossy()) return; val m = Mate(newId(), name.trim().take(40), "", System.currentTimeMillis()); store?.putMate(tr, m, tr.act("p_add", m.id, m.name)) }
    /** Your own name and UPI ID, or as an admin those of somebody without an account. */
    fun editMate(x: Trip, m: Mate, name: String, upi: String) {
        val tr = cur(x); val now = tr.mate(m.id) ?: return; val n = name.trim().take(40).ifEmpty { now.name }; val mine = now.id == tr.me
        if (!mine && !tr.bossy()) return
        val pay = if (mine || now.uid.isEmpty()) upi else now.upi
        if (n != now.name || pay != now.upi) store?.putMate(tr, now.copy(name = n, upi = pay), tr.act(if (n != now.name) "p_name" else "upi", now.id, n))
        if (mine && pay != snap?.s?.upi) setUpi(pay, tr.id)
    }
    /** Kept in your settings for the next trip, and passed on to the ones you are in. */
    private fun setUpi(upi: String, except: String) {
        save("upi" to upi)
        for (tr in snap?.trips.orEmpty()) { val m = tr.mate(tr.me) ?: continue; if (tr.shared && !tr.done && tr.id != except && m.upi != upi) store?.putMate(tr, m.copy(upi = upi), tr.act("upi", m.id, m.name)) }
    }
    fun removeMate(x: Trip, m: Mate) {
        val tr = cur(x); if (!tr.canRemove(m)) { toast = ToastMsg(t("tr.only_admin"), error = true); return }
        store?.dropMate(tr, m, tr.act("out", m.id, m.name))
        toast = if (tr.shared && m.uid.isNotEmpty()) ToastMsg(t("s.removed", "n" to m.name)) else ToastMsg(t("s.removed", "n" to m.name), t("c.undo")) { val now = cur(tr); store?.putMate(now, m, now.act("p_add", m.id, m.name)) }
    }
    /** After joining: this is me. [m] null: I wasn't in the list yet. */
    fun claim(x: Trip, m: Mate?) {
        val u = uid ?: return; val tr = cur(x); val upi = snap?.s?.upi.orEmpty()
        val me = m?.copy(uid = u, upi = upi.ifEmpty { m.upi }) ?: Mate(newId(), myName, u, System.currentTimeMillis(), upi)
        store?.putMate(tr, me, tr.act("claim", me.id, me.name))
    }

    // ── what admins do ────────────────────────────────────────
    fun answer(x: Trip, a: Ask, yes: Boolean) { val tr = cur(x); if (!tr.bossy()) return; cloud { it.answer(tr, a.uid, yes, tr.act(if (yes) "in" else "no", a.uid, a.name)) }; if (yes) toast = ToastMsg(t("tr.is_in", "n" to a.name)) }
    fun removeAccount(x: Trip, who: String, name: String) { val tr = cur(x); if (!tr.bossy()) return; cloud { it.dropAccount(tr, who, tr.act("out", who, name)) }; toast = ToastMsg(t("s.removed", "n" to name)) }
    fun askFirst(x: Trip, on: Boolean) { val tr = cur(x); if (tr.bossy()) store?.patchTrip(tr, mapOf("ask" to on), tr.act(if (on) "ask1" else "ask0")) }
    fun pauseJoining(x: Trip, on: Boolean) { val tr = cur(x); if (tr.bossy()) store?.patchTrip(tr, mapOf("paused" to on), tr.act(if (on) "pause1" else "pause0")) }
    fun renewCode(x: Trip) { val tr = cur(x); if (!tr.bossy()) return; cloud { it.renewCode(tr, tr.act("code")) }; toast = ToastMsg(t("tr.code_new")) }
    fun setAdmin(x: Trip, m: Mate, on: Boolean) { val tr = cur(x); if (tr.mineToEnd) cloud { it.setAdmin(tr, m.uid, on, tr.act(if (on) "admin" else "unadmin", m.id, m.name)) } }
    fun handOver(x: Trip, m: Mate) { val tr = cur(x); if (!tr.mineToEnd) return; cloud { it.handOver(tr, m.uid, tr.act("owner", m.id, m.name)) }; toast = ToastMsg(t("tr.handed", "n" to m.name)) }

    // ── expenses on a trip ────────────────────────────────────
    private fun Trip.label(c: Cost) = if (c.pay) "${mate(c.by)?.name ?: "?"} → ${mate(c.to)?.name ?: "?"}" else c.note.ifEmpty { snap?.s?.cat(c.category)?.name ?: "" }
    /** Writes [c] with the right account on it: who added it never changes, and only an admin can put back something of somebody else. */
    private fun putCost(x: Trip, c: Cost) {
        val tr = cur(x); val old = tr.item(c.id); val u = uid.orEmpty()
        val own = if (!tr.shared) c.own else if (old != null) old.own else if (tr.boss) tr.adder(c).ifEmpty { u } else u
        store?.putCost(tr, c.ownedBy(own), tr.act(if (old != null) "edit" else if (c.pay) "pay" else "add", c.id, tr.label(c), c.amount))
    }
    private fun dropCost(x: Trip, c: Cost) { val tr = cur(x); store?.dropCost(tr, c.id, tr.act(if (c.pay) "unpay" else "del", c.id, tr.label(c), c.amount)) }
    /** Says why not, if not. */
    private fun Trip.free(c: Cost, old: Cost?): Boolean {
        val ok = if (old != null) canChange(old) else !done || c.pay
        if (!ok) toast = ToastMsg(t(if (done) "tr.done_lock" else "tr.not_own"), error = true, ms = 6000)
        return ok
    }
    /** Asked before a row is swiped away. */
    fun mayRemove(x: Txn): Boolean { if (x.trip.isEmpty()) return true; val tr = snap?.trip(x.trip) ?: return false; val c = tr.item(x.cost) ?: return false; return tr.free(c, c) }

    fun addCost(x: Trip, c: Cost, isNew: Boolean, quiet: Boolean = false) {
        val tr = cur(x); val old = tr.item(c.id); if (!tr.free(c, old)) return
        putCost(tr, c); if (isNew) savedPulse++
        val after = tr.copy(items = tr.items.filter { it.id != c.id } + c)
        if (c.pay && after.settled && !tr.settled) party++
        if (quiet) return
        val v = cash(c.amount, tr.cur)
        val what = if (!c.pay) "${tr.name} · $v" else if (c.by == tr.me) t("tr.paid_to", "v" to v, "n" to (tr.mate(c.to)?.name ?: "?")) else t("tr.paid_by", "v" to v, "n" to (tr.mate(c.by)?.name ?: "?"), "m" to (if (c.to == tr.me) t("tr.you_obj") else tr.mate(c.to)?.name ?: "?"))
        toast = ToastMsg(what, t("c.undo")) { if (old != null) putCost(tr, old) else dropCost(tr, c) }
    }
    fun removeCost(x: Trip, c: Cost) {
        val tr = cur(x); if (!tr.free(c, tr.item(c.id) ?: c)) return
        dropCost(tr, c)
        toast = ToastMsg(t("l.deleted", "v" to cash(c.amount, tr.cur)), t("c.undo")) { putCost(tr, c) }
    }
    /** An entry of yours was for the whole group: from now on it is in the trip, paid by you, and only your share counts. */
    fun moveToTrip(x: Txn, to: Trip, quiet: Boolean = false) {
        val tr = cur(to); if (store == null || tr.me.isEmpty() || tr.done) return
        val c = Cost(newId(), false, x.amount, x.note, x.category, x.date, tr.me, "", evenSplit(x.amount, tr.people.map { it.id }, tr.cur), true, x.createdAt)
        putCost(tr, c); remove(x)
        if (!quiet) toast = ToastMsg(t("tr.moved", "n" to tr.name, "v" to cash(c.split[tr.me] ?: 0.0, tr.cur)), t("c.undo"), ms = 6000) { dropCost(tr, c); add(x) }
    }

    // ── inviting and joining ──────────────────────────────────
    private fun link(go: suspend (CloudStore) -> Unit) {
        val s = store as? CloudStore ?: run { toast = ToastMsg(t("tr.need_acc"), error = true, ms = 6000); return }
        if (linking) return
        linking = true
        scope.launch {
            try { if (withTimeoutOrNull(20_000) { go(s); true } == null) toast = ToastMsg(t("auth.network"), error = true) }
            catch (e: NoSuchElementException) { toast = ToastMsg(t("tr.no_code"), error = true, ms = 6000) }
            catch (e: CloudStore.Paused) { toast = ToastMsg(t("tr.paused_msg"), error = true, ms = 7000) }
            catch (e: FirebaseFirestoreException) {
                toast = ToastMsg(when (e.code) {
                    FirebaseFirestoreException.Code.PERMISSION_DENIED -> t("tr.no_rules")
                    FirebaseFirestoreException.Code.UNAVAILABLE -> t("auth.network")
                    else -> t("err.sync", "e" to e.code.name)
                }, error = true, ms = 8000)
            } finally { linking = false }
        }
    }
    /** From here on friends can join. Needs a connection, because the trip moves to a place everybody in it can reach. */
    fun invite(tr: Trip, done: () -> Unit) = link { s ->
        val me = tr.mate(tr.me)?.name?.takeIf { n -> !isMe(n) } ?: myName
        s.share(tr, me, snap?.s?.upi.orEmpty(), Act(newId(), uid.orEmpty(), me, System.currentTimeMillis(), "start", "", tr.name, 0.0)); done()
    }
    /** [done] gets the trip's id, or null when an admin has to let you in first. */
    fun join(code: String, done: (String?) -> Unit) = link { s ->
        val j = s.join(code, myName)
        if (j.asked) { save("asks" to (snap?.s?.waits.orEmpty().filter { it.trip != j.trip } + Wait(j.trip, j.name, code, System.currentTimeMillis())).map { it.toMap() }); answered.remove(j.trip) }
        done(if (j.asked) null else j.trip)
    }
    fun cancelWait(w: Wait) { cloud { it.unask(w.trip, myName) }; save("asks" to snap?.s?.waits.orEmpty().filter { it.trip != w.trip }.map { it.toMap() }) }
    private val answered = HashSet<String>()
    /** Somebody let you in, or nobody answered for two weeks: the request has done its job. */
    private fun checkWaits(sn: Snap) {
        val now = System.currentTimeMillis(); val over = sn.s.waits.filter { (sn.trip(it.trip) != null || it.old(now)) && answered.add(it.trip) }
        if (over.isEmpty()) return
        save("asks" to sn.s.waits.filter { w -> over.none { it.trip == w.trip } }.map { it.toMap() })
        over.firstNotNullOfOrNull { sn.trip(it.trip) }?.let { tr -> if (visible) toast = ToastMsg(t("tr.you_in", "n" to tr.name), t("tr.open"), ms = 9000) { pendingShortcut = "trip:${tr.id}" } }
    }
    // ── settings ──────────────────────────────────────────────
    fun save(vararg patch: Pair<String, Any?>) {
        val p = mapOf(*patch); val sn = snap
        // a new budget is for this month on; finished months keep the one they had
        val old = if (sn != null && "monthlyBudget" in p) unkept(sn.a, sn.s) else emptyMap()
        store?.save(if (old.isEmpty()) p else p + ("budgets" to sn!!.s.budgets + old))
    }
    fun setBudget(cat: String, v: Double) { save("catBudgets" to (snap?.s?.catBudgets.orEmpty() + (cat to v))) }
    fun setCustomCats(list: List<Cat>) { save("customCats" to list.map { it.toMap() }) }

    private fun applyLang(code: String) { Lang.set(code); prefs.edit { putString("lang", code) } }
    fun chooseLang(code: String) { applyLang(code); save("lang" to code) }
    private fun applyAccent(c: Color) { accent = c; prefs.edit { putString("accent", hex(c)) } }
    fun chooseAccent(c: Color) { applyAccent(c); save("accent" to hex(c)) }
    fun chooseTheme(v: String) { theme = v; prefs.edit { putString("theme", v) } }
    fun chooseScale(v: Float) { scale = v; prefs.edit { putFloat("fs", v) } }
    fun chooseCompact(v: Boolean) { compact = v; prefs.edit { putBoolean("compact", v) } }
    fun chooseHaptics(v: Boolean) { haptics = v; prefs.edit { putBoolean("haptics", v) } }
    fun chooseRange(v: String) { range = v; prefs.edit { putString("range", v) } }

    /** Small per-phone memories, e.g. the last payment method used. */
    fun recall(k: String, d: String) = prefs.getString("m:$k", d)!!
    fun remember(k: String, v: String) = prefs.edit { putString("m:$k", v) }

    // ── files ─────────────────────────────────────────────────
    private fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    fun csv(sn: Snap): String = (listOf("date,type,category,amount,method,note") + sn.txns.map {
        listOf(it.date, if (it.income) "income" else "expense", q(sn.s.cat(it.category).name), trimNum(it.amount), methodName(it.method), q(it.note)).joinToString(",")
    }).joinToString("\n")
    fun json(sn: Snap): String = JSONObject(mapOf("app" to "cv-expense", "v" to 1, "exportedAt" to java.time.Instant.now().toString(),
        "settings" to sn.s.raw, "txns" to sn.own.map { it.toMap(true) }, "people" to sn.lend.people.map { it.toMap(true) }, "trips" to sn.trips.map { it.toMap(true) })).toString(1)

    fun export(uri: Uri, asCsv: Boolean) {
        val sn = snap ?: return
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                // the BOM makes Excel read ₹, Hindi and Gujarati correctly
                runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write((if (asCsv) "\uFEFF" + csv(sn) else json(sn)).toByteArray()) } }.isSuccess
            }
            toast = if (ok) ToastMsg(t("x.saved_file")) else ToastMsg(t("err.sync", "e" to "file"), error = true)
        }
    }

    /** Budgets, limits, repeats and categories from a backup or from this phone. Only fills what is still empty: nothing you have set is replaced. */
    private fun fillFrom(from: Map<String, Any?>, sn: Snap): Map<String, Any?> {
        val old = Settings.from(from); val s = sn.s
        return buildMap {
            val cats = old.customCats.filter { c -> s.customCats.none { it.id == c.id } }; if (cats.isNotEmpty()) put("customCats", (s.customCats + cats).map { it.toMap() })
            val rules = old.rules.filter { r -> s.rules.none { it.id == r.id } }; if (rules.isNotEmpty()) put("recurring", (s.rules + rules).map { it.toMap() })
            val limits = old.catBudgets.filter { (k, v) -> v > 0 && (s.catBudgets[k] ?: 0.0) <= 0 }; if (limits.isNotEmpty()) put("catBudgets", s.catBudgets + limits)
            val known = old.payees.filter { (k, _) -> k !in s.payees }; if (known.isNotEmpty()) put("payees", (s.payees + known).mapValues { it.value.toMap() })
            val months = old.budgets.filter { (k, _) -> k !in s.budgets }; if (months.isNotEmpty()) put("budgets", s.budgets + months)
            if (s.upi.isEmpty() && old.upi.isNotEmpty()) put("upi", old.upi)
            if (s.goal == null && old.goal != null) put("goal", mapOf("name" to old.goal.name, "amount" to old.goal.amount))
            if (s.monthlyBudget <= 0 && old.monthlyBudget > 0) put("monthlyBudget", old.monthlyBudget)
            if (s.maxLimit <= 0 && old.maxLimit > 0) put("maxLimit", old.maxLimit)
            if (sn.txns.isEmpty() && sn.lend.people.isEmpty() && from["currency"] != null) put("currency", old.currency)
        }
    }

    private data class Found(val txns: List<Txn>, val fill: Map<String, Any?>, val people: List<Person>, val trips: List<Trip>, val costs: List<Pair<Trip, Cost>>)
    fun import(uri: Uri) {
        val sn = snap ?: return
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val o = JSONObject(ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }.removePrefix("\uFEFF")).toMap()
                    val have = sn.own.mapTo(HashSet()) { it.id }
                    val list = (o["txns"] as List<*>).mapNotNull { e -> @Suppress("UNCHECKED_CAST") Txn.from((e as? Map<String, Any?>) ?: return@mapNotNull null) }.filter { it.id !in have }
                        .map { Txn(it.id, it.income, it.amount, it.category.take(63), it.date, it.method, it.note.take(80), if (it.createdAt > 0) it.createdAt else System.currentTimeMillis(), it.auto) }
                    @Suppress("UNCHECKED_CAST") val fill = fillFrom((o["settings"] as? Map<String, Any?>).orEmpty(), sn)
                    // people you still have keep their own details and only gain the entries they are missing
                    val people = (o["people"] as? List<*>).orEmpty().mapNotNull { e -> @Suppress("UNCHECKED_CAST") (e as? Map<String, Any?>)?.let { Person.from(it) } }.mapNotNull { p ->
                        val now = sn.lend.find(p.id) ?: return@mapNotNull p
                        val known = now.loans.mapTo(HashSet()) { it.id }; val miss = p.loans.filter { it.id !in known }
                        if (miss.isEmpty()) null else now.copy(loans = now.loans + miss)
                    }
                    // a trip that is still there only gains what it is missing; one that is gone comes back as your own
                    val trips = (o["trips"] as? List<*>).orEmpty().mapNotNull { e -> @Suppress("UNCHECKED_CAST") (e as? Map<String, Any?>)?.let { Trip.from(it, it["id"] as? String, null) } }
                    Found(list, fill, people, trips.filter { sn.trip(it.id) == null }.map { x -> x.copy(people = x.people.map { Mate(it.id, it.name, "", it.at) }) },
                        trips.flatMap { x -> sn.trip(x.id)?.takeIf { !it.done }?.let { now -> x.items.filter { now.item(it.id) == null && now.mate(it.by) != null }.map { now to it } }.orEmpty() })
                }.getOrNull()
            }
            if (res == null) { toast = ToastMsg(t("s.bad"), error = true); return@launch }
            val (list, fill, people, trips, costs) = res
            if (fill.isNotEmpty()) store?.save(fill)
            if (list.isNotEmpty()) store?.put(list)
            people.forEach { store?.putPerson(it) }; trips.forEach { store?.putTrip(it) }; costs.forEach { (tr, c) -> putCost(tr, c) }
            val n = list.size + costs.size + trips.sumOf { it.items.size.coerceAtLeast(1) } + people.sumOf { p -> p.loans.size - (sn.lend.find(p.id)?.loans?.size ?: 0) }
            toast = ToastMsg(if (n == 0) t("s.nothing") else t("s.imported", "n" to n))
        }
    }
}
