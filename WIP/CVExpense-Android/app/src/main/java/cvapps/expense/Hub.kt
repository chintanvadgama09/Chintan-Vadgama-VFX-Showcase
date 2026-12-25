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
import cvapps.expense.data.*
import cvapps.expense.ui.Fonts
import cvapps.expense.ui.Nav
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Hub.init(this)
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
    /** A shortcut tapped before the ledger was ready ("expense", "income", "lend", "ledger", "lending"). */
    var pendingShortcut by mutableStateOf<String?>(null)

    // ── appearance (this phone), accent also synced to the account ──
    var theme by mutableStateOf("dark"); private set
    var accent by mutableStateOf(DEFAULT_ACCENT); private set
    var scale by mutableFloatStateOf(1.1f); private set
    var compact by mutableStateOf(false); private set
    var haptics by mutableStateOf(true); private set
    var range by mutableStateOf("30D"); private set
    /** Ask for the phone's fingerprint or PIN when the app opens. */
    var lock by mutableStateOf(false); private set
    var locked by mutableStateOf(false); private set
    var bellHour by mutableIntStateOf(-1); private set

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
        range = prefs.getString("range", "30D")!!
        lock = prefs.getBoolean("lock", false); locked = lock
        bellHour = Bell.hour(app)
    }

    private var booted = false
    /** Called when the screen opens, so a reminder or the widget waking the process never starts the database. */
    fun boot() {
        if (booted) return
        booted = true
        Fonts.load(ctx)
        if (prefs.getString("mode", null) == "local") { begin(LocalStore(ctx), null); return }
        scope.launch {
            val u = withContext(Dispatchers.IO) { runCatching { Cloud.user(ctx) }.getOrNull() }
            if (u != null) begin(CloudStore(ctx, Cloud.db(ctx), u.uid, ::cloudError), u) else phase = Phase.Auth
        }
    }

    private fun begin(s: Store, u: User?) {
        end()
        store = s; user = u
        s.start { raw -> build(s, raw) }
    }
    private fun end() { store?.stop(); store = null; lastRaw = null; offeredImport = false; ranRules.clear() }

    /** Runs on the store's background thread: sort, total and rate everything before the UI sees it. */
    private fun build(s: Store, raw: Raw) {
        lastRaw = raw
        val st = Settings.from(raw.settings)
        val sorted = raw.txns.sortedWith(BY_DATE)
        val agg = compute(sorted, st)
        val sn = Snap(sorted, st, raw.status, s.cloud, user, agg, Lend(raw.people, agg.t))
        scope.launch(Dispatchers.Main) {
            if (store !== s) return@launch
            st.lang?.let { if (it != Lang.code && LANGS.any { l -> l.first == it }) applyLang(it) }
            parseHex(st.accent)?.let { if (it != accent) applyAccent(LEGACY[st.accent!!.lowercase()] ?: it) }
            snap = sn
            if (phase != Phase.App) phase = Phase.App
            if (s.cloud && !offeredImport) offerImport()
            runRules(sn)
        }
        if (store === s) runCatching { Bell.sync(ctx, sn); Widget.sync(ctx, sn, accent.toArgb(), lock) }
    }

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
    fun resumed() {
        val s = store ?: return
        val r = lastRaw ?: return
        if (snap?.a?.t != today()) scope.launch(Dispatchers.Default) { build(s, r) }
    }

    // ── app lock ──────────────────────────────────────────────
    private var leftAt = 0L
    fun left() { leftAt = SystemClock.elapsedRealtime() }
    /** Coming back within a minute (picking a contact, sharing a reminder) does not ask again. */
    fun back() { if (lock && leftAt > 0 && SystemClock.elapsedRealtime() - leftAt > 60_000) locked = true }
    fun unlock() { locked = false }
    fun chooseLock(v: Boolean) { lock = v; prefs.edit { putBoolean("lock", v) }; snap?.let { Widget.sync(ctx, it, accent.toArgb(), v) } }
    fun chooseBell(h: Int) { bellHour = h; Bell.setHour(ctx, h) }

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
        Bell.clear(ctx); Widget.clear(ctx)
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
            val n = raw.txns.size + raw.people.sumOf { it.loans.size }
            if (n > 0) toast = ToastMsg(t("toast.found", "n" to n), t("toast.move"), ms = 12000) {
                val s = store ?: return@ToastMsg
                snap?.let { sn -> fillFrom(raw.settings, sn).let { if (it.isNotEmpty()) s.save(it) } }
                s.put(raw.txns); raw.people.forEach(s::putPerson); local.erase(); toast = ToastMsg(t("toast.moved", "n" to n))
            }
        }
    }

    // ── entries ───────────────────────────────────────────────
    fun newId() = store?.newId() ?: System.nanoTime().toString(36)
    fun add(x: Txn) { store?.put(listOf(x)) }
    fun addNew(x: Txn) { add(x); savedPulse++ }
    fun update(x: Txn) { store?.update(x) }
    fun remove(x: Txn) { store?.remove(listOf(x.id)) }
    fun removeWithUndo(x: Txn) {
        remove(x)
        toast = ToastMsg(t("l.deleted", "v" to money(x.amount, snap?.cur ?: "INR")), t("c.undo")) { add(x) }
    }
    fun repeatToday(x: Txn) {
        val n = x.copy(id = newId(), date = str(today()), createdAt = System.currentTimeMillis())
        addNew(n)
        toast = ToastMsg("${t("x.repeated")} · ${money(x.amount, snap?.cur ?: "INR")}", t("c.undo")) { remove(n) }
    }
    fun wipe() {
        val n = snap?.txns.orEmpty()
        store?.remove(n.map { it.id }); toast = ToastMsg(t("s.deleted", "n" to n.size))
    }
    fun loadSample() {
        val sn = snap ?: return
        val (list, budget) = sampleData(sn.cur)
        store?.put(list)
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
    fun removePerson(p: Person) { store?.dropPerson(p.id); toast = ToastMsg(t("s.removed", "n" to p.name), t("c.undo"), ms = 8000) { store?.putPerson(p) } }
    fun editPerson(p: Person, name: String, phone: String) { store?.patchPerson(p.id, mapOf("name" to name.trim().take(60), "phone" to phone)) }
    fun setDue(p: Person, due: String) { store?.patchPerson(p.id, mapOf("due" to due)) }

    // ── settings ──────────────────────────────────────────────
    fun save(vararg patch: Pair<String, Any?>) { store?.save(mapOf(*patch)) }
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
        "settings" to sn.s.raw, "txns" to sn.txns.map { it.toMap(true) }, "people" to sn.lend.people.map { it.toMap(true) })).toString(1)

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
            if (s.monthlyBudget <= 0 && old.monthlyBudget > 0) put("monthlyBudget", old.monthlyBudget)
            if (s.maxLimit <= 0 && old.maxLimit > 0) put("maxLimit", old.maxLimit)
            if (sn.txns.isEmpty() && sn.lend.people.isEmpty() && from["currency"] != null) put("currency", old.currency)
        }
    }

    fun import(uri: Uri) {
        val sn = snap ?: return
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val o = JSONObject(ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }.removePrefix("\uFEFF")).toMap()
                    val have = sn.txns.mapTo(HashSet()) { it.id }
                    val list = (o["txns"] as List<*>).mapNotNull { e -> @Suppress("UNCHECKED_CAST") Txn.from((e as? Map<String, Any?>) ?: return@mapNotNull null) }.filter { it.id !in have }
                        .map { Txn(it.id, it.income, it.amount, it.category.take(63), it.date, it.method, it.note.take(80), if (it.createdAt > 0) it.createdAt else System.currentTimeMillis()) }
                    @Suppress("UNCHECKED_CAST") val fill = fillFrom((o["settings"] as? Map<String, Any?>).orEmpty(), sn)
                    // people you still have keep their own details and only gain the entries they are missing
                    val people = (o["people"] as? List<*>).orEmpty().mapNotNull { e -> @Suppress("UNCHECKED_CAST") (e as? Map<String, Any?>)?.let { Person.from(it) } }.mapNotNull { p ->
                        val now = sn.lend.find(p.id) ?: return@mapNotNull p
                        val known = now.loans.mapTo(HashSet()) { it.id }; val miss = p.loans.filter { it.id !in known }
                        if (miss.isEmpty()) null else now.copy(loans = now.loans + miss)
                    }
                    Triple(list, fill, people)
                }.getOrNull()
            }
            if (res == null) { toast = ToastMsg(t("s.bad"), error = true); return@launch }
            val (list, fill, people) = res
            if (fill.isNotEmpty()) store?.save(fill)
            if (list.isNotEmpty()) store?.put(list)
            people.forEach { store?.putPerson(it) }
            val n = list.size + people.sumOf { p -> p.loans.size - (sn.lend.find(p.id)?.loans?.size ?: 0) }
            toast = ToastMsg(if (n == 0) t("s.nothing") else t("s.imported", "n" to n))
        }
    }
}
