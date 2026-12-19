package cvapps.expense

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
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
    /** A shortcut tapped before the ledger was ready ("expense", "income", "ledger"). */
    var pendingShortcut by mutableStateOf<String?>(null)

    // ── appearance (this phone), accent also synced to the account ──
    var theme by mutableStateOf("dark"); private set
    var accent by mutableStateOf(DEFAULT_ACCENT); private set
    var scale by mutableFloatStateOf(1.1f); private set
    var compact by mutableStateOf(false); private set
    var haptics by mutableStateOf(true); private set
    var range by mutableStateOf("30D"); private set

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
        Fonts.load(app)
        boot()
    }

    private fun boot() {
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
    private fun end() { store?.stop(); store = null; lastRaw = null; offeredImport = false }

    /** Runs on the store's background thread: sort, total and rate everything before the UI sees it. */
    private fun build(s: Store, raw: Raw) {
        lastRaw = raw
        val st = Settings.from(raw.settings)
        val sorted = raw.txns.sortedWith(BY_DATE)
        val sn = Snap(sorted, st, raw.status, s.cloud, user, compute(sorted, st))
        scope.launch(Dispatchers.Main) {
            if (store !== s) return@launch
            st.lang?.let { if (it != Lang.code && LANGS.any { l -> l.first == it }) applyLang(it) }
            parseHex(st.accent)?.let { if (it != accent) applyAccent(LEGACY[st.accent!!.lowercase()] ?: it) }
            snap = sn
            if (phase != Phase.App) phase = Phase.App
            if (s.cloud && !offeredImport) offerImport()
        }
    }

    /** "Today" moved on while the app was in the background. */
    fun resumed() {
        val s = store ?: return
        val r = lastRaw ?: return
        if (snap?.a?.t != today()) scope.launch(Dispatchers.Default) { build(s, r) }
    }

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
        Nav.reset()
        phase = Phase.Auth
        scope.launch { if (cloud) withContext(Dispatchers.IO) { Cloud.signOut(ctx) }; snap = null; user = null }
    }

    private fun cloudError(msg: String) { scope.launch(Dispatchers.Main) { toast = ToastMsg(msg, error = true, ms = 7000) } }

    private fun offerImport() {
        offeredImport = true
        scope.launch {
            val local = LocalStore(ctx)
            val list = withContext(Dispatchers.IO) { local.read()?.first }.orEmpty()
            if (list.isNotEmpty()) toast = ToastMsg(t("toast.found", "n" to list.size), t("toast.move"), ms = 12000) {
                store?.put(list); local.erase(); toast = ToastMsg(t("toast.moved", "n" to list.size))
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
        "settings" to sn.s.raw, "txns" to sn.txns.map { it.toMap(true) })).toString(1)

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

    fun import(uri: Uri) {
        val sn = snap ?: return
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val o = JSONObject(ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }.removePrefix("\uFEFF")).toMap()
                    val have = sn.txns.mapTo(HashSet()) { it.id }
                    val list = (o["txns"] as List<*>).mapNotNull { e -> @Suppress("UNCHECKED_CAST") Txn.from((e as? Map<String, Any?>) ?: return@mapNotNull null) }.filter { it.id !in have }
                        .map { Txn(it.id, it.income, it.amount, it.category.take(63), it.date, it.method, it.note.take(80), if (it.createdAt > 0) it.createdAt else System.currentTimeMillis()) }
                    val ids = sn.s.customCats.mapTo(HashSet()) { it.id }
                    val cats = ((o["settings"] as? Map<*, *>)?.get("customCats") as? List<*>).orEmpty().mapNotNull { Settings.catFrom(it as? Map<*, *>) }.filter { it.id !in ids }
                    list to cats
                }.getOrNull()
            }
            if (res == null) { toast = ToastMsg(t("s.bad"), error = true); return@launch }
            val (list, cats) = res
            if (cats.isNotEmpty()) setCustomCats(sn.s.customCats + cats)
            if (list.isNotEmpty()) store?.put(list)
            toast = ToastMsg(if (list.isEmpty()) t("s.nothing") else t("s.imported", "n" to list.size))
        }
    }
}
