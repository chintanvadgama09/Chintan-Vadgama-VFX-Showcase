package cvapps.startrack.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cvapps.startrack.cycle.Her
import cvapps.startrack.cycle.HerSync
import cvapps.startrack.Remind
import cvapps.startrack.Widget
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

fun today() = LocalDate.now().toEpochDay().toInt()
fun Int.date(): LocalDate = LocalDate.ofEpochDay(toLong())

enum class Goal(val label: String, val sub: String) { Lose("Lose weight", "About 0.5 kg a week"), Keep("Stay where I am", "Eat well, hold steady"), Gain("Gain weight", "About 0.25 kg a week") }
enum class Active(val label: String, val sub: String, val k: Float) { Low("Mostly sitting", "Desk work, little walking", 1.2f), Light("Lightly active", "Walks or light exercise 1-3 days", 1.375f), Mid("Active", "Exercise 3-5 days a week", 1.55f), High("Very active", "Hard training or physical work", 1.725f) }

/** What you eat. Used for tips, search and warnings. */
enum class Diet(val label: String) { Veg("Veg"), Egg("Veg + egg"), All("Everything") }

@Immutable
data class Profile(val name: String = "", val male: Boolean = true, val born: Int = 1998, val cm: Float = 170f, val goal: Goal = Goal.Keep, val active: Active = Active.Light, val target: Float = 0f, val kcal: Int = 0, val avoid: Set<String> = emptySet(), val diet: Diet = Diet.All, val setUp: Boolean = false,
                   /** Calories burned can be eaten on top of the goal. Off, the goal stays the same whatever you burn. */
                   val eatBurned: Boolean = false,
                   /** What to look out for and what to work on when training. Like the rest of the profile it syncs to the person's own account only; friends never get to see it. */
                   val cares: Map<Care, Hurt> = emptyMap(), val focus: Set<Focus> = emptySet(),
                   /** Offers a softer session on period days. Only whether it is offered is kept, never when it was used for that. */
                   val periodDays: Boolean = false,
                   /** The answers that sharpen the workout plans. */
                   val told: Told = Told(),
                   /** The fasts kept every time they come round. */
                   val vrats: Set<Vrat> = emptySet()) {
    /** For active people the goal already has their training in it, so burning more never raises it twice. */
    val counted get() = active == Active.Mid || active == Active.High
    val addsBurned get() = eatBurned && !counted
    /** The allergens picked by hand, plus what the diet rules out. */
    val warnAbout: Set<String> get() = avoid + when (diet) { Diet.Veg -> setOf("egg", "fish", "meat", "gelatin"); Diet.Egg -> setOf("fish", "meat", "gelatin"); Diet.All -> emptySet() }
}

/** What to aim for in a day, worked out from the profile (Mifflin-St Jeor) unless a calorie goal was typed in. */
@Immutable
class Plan(val kcal: Float, val protein: Float, val carb: Float, val fat: Float, val water: Int, val bmr: Float, val tdee: Float) {
    fun of(n: Nu): Float = when (n) { Nu.KCAL -> kcal; Nu.PROTEIN -> protein; Nu.CARB -> carb; Nu.FAT -> fat; else -> n.day }
}

enum class Rank(val label: String, val days: Int) { Cadet("Cadet", 0), Ensign("Ensign", 3), Lieutenant("Lieutenant", 10), Commander("Commander", 25), Captain("Captain", 50), Commodore("Commodore", 90), Admiral("Admiral", 150) }

/** BMI with the cut-offs used for Asian Indians, which are lower than the international ones. */
object Bmi {
    fun of(kg: Float, cm: Float) = if (cm > 0) kg / (cm / 100) / (cm / 100) else 0f
    fun word(b: Float) = when { b < 18.5f -> "Underweight"; b < 23 -> "Healthy"; b < 25 -> "Overweight"; else -> "Obese range" }
    fun level(b: Float) = when { b < 18.5f -> -1; b < 23 -> 1; b < 25 -> -1; else -> -2 }
    fun range(cm: Float) = 18.5f * (cm / 100) * (cm / 100) to 22.9f * (cm / 100) * (cm / 100)
}

/** Up to three stars a day: for logging, for water, and for staying under the salt, added sugar and saturated fat limits. Never for eating less. */
class Earned(val log: Boolean, val water: Boolean, val limits: Boolean) { val count = (if (log) 1 else 0) + (if (water) 1 else 0) + (if (limits) 1 else 0) }

/** All app state, in one place. Reads are plain Compose state; writes go to the database on one background thread. */
object Hub {
    internal lateinit var app: Context; internal lateinit var db: Db; private lateinit var sp: SharedPreferences
    internal val io = Executors.newSingleThreadExecutor(); private val ui = Handler(Looper.getMainLooper())
    /** Goes up with every change made on screen, so a reload never puts back something you just removed. */
    @Volatile private var edits = 0

    var ready by mutableStateOf(false); private set
    var catalog by mutableIntStateOf(0); private set
    var profile by mutableStateOf(Profile()); private set
    var plan by mutableStateOf(Plan(2000f, 60f, 270f, 60f, 2500, 1500f, 2000f)); private set
    var log by mutableStateOf<Map<Int, List<Entry>>>(emptyMap()); private set
    var weights by mutableStateOf<List<Pair<Int, Float>>>(emptyList()); private set
    var water by mutableStateOf<Map<Int, Int>>(emptyMap()); private set
    var moves by mutableStateOf<Map<Int, List<Move>>>(emptyMap()); private set
    var mine by mutableStateOf<List<Food>>(emptyList()); private set
    var stars by mutableStateOf<Set<String>>(emptySet()); private set
    /** Meals saved to log again in one tap. */
    var combos by mutableStateOf<List<Combo>>(emptyList()); private set
    /** The plan: things to do each day, besides eating well. */
    var habits by mutableStateOf<List<Habit>>(emptyList()); private set
    /** How far each goal of the plan got, per day. */
    var goals by mutableStateOf<Map<Int, Map<String, Float>>>(emptyMap()); private set
    /** The phone counts steps by itself. */
    var autoSteps by mutableStateOf(false); private set
    /** Today, as something the screens can watch. The app can stay open past midnight. */
    var now by mutableIntStateOf(today()); private set
    /** The day every screen is showing. */
    var day by mutableIntStateOf(today())
    /** Call when the app comes to the front and at midnight. "Today" moves on with the clock; a past day you were looking at stays. */
    fun tick() { val t = today(); if (t != now) { if (day == now) day = t; now = t; if (::app.isInitialized) { Friends.poke(); if (Her.carry != null) again() } }; if (::app.isInitialized && accent == Tint.WALL) readWall() }

    /** 0 follow the phone, 1 light, 2 dark */
    var theme by mutableIntStateOf(0); private set
    /** 0 is lime; see Tint for the rest. */
    var accent by mutableIntStateOf(0); private set
    /** The accent with the wallpaper already looked up. Also the colour friends see you in. */
    val hue get() = if (accent == Tint.WALL) Tint.OWN + wall else accent
    var wall by mutableIntStateOf(122); private set
    private fun readWall() { if (android.os.Build.VERSION.SDK_INT >= 31) runCatching { wall = Tint.hueOf(app.getColor(android.R.color.system_accent1_500)) } }
    var haptics by mutableStateOf(true); private set
    class Alarm(val on: Boolean, val at: Int)
    var weighIn by mutableStateOf(Alarm(false, 7 * 60 + 30)); private set
    var logUp by mutableStateOf(Alarm(false, 20 * 60 + 30)); private set
    var drink by mutableStateOf(Alarm(false, 120)); private set
    var trainUp by mutableStateOf(Alarm(false, 18 * 60)); private set
    /** The evening before a vrat. */
    var vratUp by mutableStateOf(Alarm(false, 19 * 60)); private set
    /** "Your week is ready", on Mondays. */
    var weekUp by mutableStateOf(Alarm(false, 9 * 60)); private set
    /** Unix time of the last backup to a file or the cloud. */
    var saved by mutableStateOf(0L); private set
    /** The app is on screen. News then shows inside it instead of as a notification. */
    @Volatile var front = false
    /** A small setting the background parts read without the rest of the app. */
    internal fun flag(k: String, on: Boolean) = sp.edit().putBoolean(k, on).apply()

    /** The app runs already, on screen or not. */
    val awake get() = ::app.isInitialized
    @Synchronized fun start(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext; db = Db.open(app); java.util.Locale.setDefault(java.util.Locale.ENGLISH) // numbers would otherwise come out in Devanagari digits on phones set to Marathi or Nepali
        sp = app.getSharedPreferences("startrack", Context.MODE_PRIVATE)
        readPrefs(); readWall()
        // What the pages read has to be there before the first of them is drawn. If the thread below made one of these in that very moment, the drawing would not know it yet, and reading it would end the app.
        listOf(Sync, Friends, Comps, Her, HerSync)
        io.execute {
            val a = readAll(); val her = runCatching { Her.read() }.getOrNull(); ui.post { her?.let { runCatching { Her.show(it) } }; show(a); runCatching { Train.suit() }; ready = true; later.forEach { it() }; later.clear() }
            Catalog.load(app); ui.post { catalog = Catalog.foods.size }
            runCatching { Sync.start() }
        }
    }
    private val later = ArrayList<() -> Unit>()
    /** Runs [f] once the diary is loaded. For the widget's buttons, which can wake the app from nothing. */
    fun whenReady(f: () -> Unit) { if (ready) f() else later += f }
    private class All(val log: List<Entry>, val weights: List<Pair<Int, Float>>, val water: Map<Int, Int>, val moves: List<Move>, val foods: List<Food>, val goals: List<Triple<Int, String, Float>>)
    private fun readAll() = All(db.log(), db.weight(), db.water().toMap(), db.moves(), db.foods(), db.goals())
    private fun show(a: All) { log = a.log.groupBy { it.day }; weights = a.weights; water = a.water; moves = a.moves.groupBy { it.day }; mine = a.foods; goals = a.goals.groupBy { it.first }.mapValues { (_, l) -> l.associate { it.second to it.third } }; replan(); Friends.poke(); Comps.poke(); Widget.refresh(app) }
    /** On the database thread, after the database changed underneath the screen. [quiet]: a whole diary came in at once, and its old achievements are nothing new. */
    internal fun reload(quiet: Boolean = false) { val seen = edits; val a = readAll(); ui.post { if (seen != edits) io.execute { reload(quiet) } else { show(a); if (quiet) hush() } } }
    private fun readAlarm(k: String, d: Alarm) = Alarm(sp.getBoolean("$k.on", d.on), sp.getInt("$k.at", d.at))
    private fun readPrefs() {
        theme = sp.getInt("theme", 0); haptics = sp.getBoolean("haptics", true); saved = sp.getLong("saved", 0); stars = sp.getStringSet("stars", emptySet())!!.toSet(); accent = sp.getInt("accent", 0); combos = Wire.combos(sp.getString("combos", null))
        habits = Habit.read(sp.getString("habits", null)); autoSteps = sp.getBoolean("steps.auto", false); wins = sp.getStringSet("wins", emptySet())!!.toSet(); Train.load(sp.getString("gym", null), sp.getString("gym.live", null))
        weighIn = readAlarm("weigh", Alarm(false, 450)); logUp = readAlarm("log", Alarm(false, 1230)); drink = readAlarm("drink", Alarm(false, 120)); trainUp = readAlarm("gym", Alarm(false, 1080)); vratUp = readAlarm("vrat", Alarm(false, 1140)); weekUp = readAlarm("week", Alarm(false, 540)); fast = Fast.read(sp.getString("fast", null)); fastHours = sp.getInt("fast.h", 16)
        profile = Profile(sp.getString("name", "")!!, sp.getBoolean("male", true), sp.getInt("born", 1998), sp.getFloat("cm", 170f), Goal.entries[sp.getInt("goal", 1).coerceIn(0, 2)], Active.entries[sp.getInt("active", 1).coerceIn(0, 3)], sp.getFloat("target", 0f), sp.getInt("kcal", 0), sp.getStringSet("avoid", emptySet())!!.toSet(), Diet.entries[sp.getInt("diet", 2).coerceIn(0, 2)], sp.getBoolean("setup", false), sp.getBoolean("eatburned", false), Care.read(sp.getString("cares", "")!!), Focus.read(sp.getString("focus", "")!!), sp.getBoolean("perioddays", false), Told.read(sp.getString("told", "")!!), Vrat.read(sp.getString("vrats", null)))
    }
    /** Every change goes through here: written on the database thread, then uploaded, shown to friends and drawn on the widget. */
    private fun work(f: () -> Unit) { edits++; io.execute { runCatching(f); Sync.poke(); Friends.poke(); Comps.poke(); Widget.refresh(app) } }

    // ── what is the same on all your phones, besides the diary ──
    internal fun touchMe() = work { if (db.kv("sync") == "1") db.queue("me") }
    internal fun giveMe(): Map<String, Any> = mapOf("p" to Port.profile(profile).toString(), "s" to JSONArray(stars.toList()).toString(), "c" to Wire.combos(combos), "k" to accent, "h" to Habit.write(habits), "w" to (Train.write() ?: ""), "b" to party(), "f" to (fast?.write() ?: ""))
    /** Settings from another phone. One with an older version of the app knows nothing of the newer answers, so those stay as they are here. The first time, starred foods, saved meals and plans from both sides are kept. */
    internal fun takeMe(p: String?, s: String?, c: String?, a: Int?, h: String?, w: String?, b: String?, f: String?, first: Boolean) {
        // The workout plan: the cloud's, unless only this phone has one. An older version of the app sends none at all.
        val mine = first && Train.plan != null && w.isNullOrEmpty(); if (w != null && !mine) { Train.load(w, note("gym.live")); note("gym", w.ifEmpty { null }) }
        val fasting = first && fast != null && f.isNullOrEmpty(); if (f != null && !fasting) { fast = Fast.read(f); note("fast", f.ifEmpty { null }) }
        val st = runCatching { Port.strings(JSONArray(s)) }.getOrDefault(stars); val co = if (c == null) combos else Wire.combos(c); val hb = if (h == null) habits else Habit.read(h)
        val more = party(b) or mine or fasting || first && (stars.any { it !in st } || combos.any { x -> co.none { it.id == x.id } } || habits.any { x -> hb.none { it.id == x.id } })
        stars = if (first) st + stars else st; combos = if (first) co + combos.filter { x -> co.none { it.id == x.id } } else co; habits = if (first) hb + habits.filter { x -> hb.none { it.id == x.id } } else hb; if (a != null) accent = a
        sp.edit().putStringSet("stars", stars).putString("combos", Wire.combos(combos)).putString("habits", Habit.write(habits)).putInt("accent", accent).apply()
        runCatching { val j = JSONObject(p!!); Port.profile(j)?.let { x -> if (j.has("told")) x else x.copy(told = profile.told, vrats = profile.vrats, cares = x.cares.mapValues { (c, h) -> profile.cares[c] ?: h }) } }.getOrNull()?.let { keep(it.copy(setUp = true)) }; if (more) touchMe(); Friends.poke(); Remind.plan(app); Widget.refresh(app) }
    /** After signing out with "remove from this phone". */
    internal fun forget() { stars = emptySet(); combos = emptyList(); habits = emptyList(); Train.load(null, null); wins = emptySet(); fast = null; sp.edit().apply { listOf("stars", "combos", "habits", "said", "fast", "fast.h", "health", "health.first", "health.kg", "gym", "gym.live", "wins", "seen.badges", "seen.wins", "seen.level", "seen.quests", "seen.plan").forEach { remove(it) } }.apply(); keep(Profile()); Remind.plan(app) }

    internal fun note(k: String): String? = sp.getString(k, null)
    internal fun note(k: String, v: String?) = sp.edit().run { if (v == null) remove(k) else putString(k, v) }.apply()
    internal fun keepPlan(s: String?) { note("gym", s); touchMe(); Remind.plan(app) }

    // ── profile and plan ──
    fun save(p: Profile) { keep(p); touchMe() }
    private fun keep(p: Profile) { profile = p; replan(); sp.edit().putInt("diet", p.diet.ordinal).putString("name", p.name).putBoolean("male", p.male).putInt("born", p.born).putFloat("cm", p.cm).putInt("goal", p.goal.ordinal).putInt("active", p.active.ordinal).putFloat("target", p.target).putInt("kcal", p.kcal).putStringSet("avoid", p.avoid).putBoolean("setup", p.setUp).putBoolean("eatburned", p.eatBurned).putString("cares", Care.write(p.cares)).putString("focus", Focus.write(p.focus)).putBoolean("perioddays", p.periodDays).putString("told", p.told.write()).putString("vrats", Vrat.write(p.vrats)).apply(); if (!p.male && ready) Her.wake() }
    fun kg(on: Int = Int.MAX_VALUE): Float? = weights.lastOrNull { it.first <= on }?.second ?: weights.firstOrNull()?.second
    fun planFor(p: Profile, now: Float): Plan {
        val kg = if (!p.male && Her.carry?.pregnant == true) Her.before() ?: now else now // a pregnancy is counted from the weight before it
        val age = (LocalDate.now().year - p.born).coerceIn(14, 100); val bmr = 10 * kg + 6.25f * p.cm - 5 * age + if (p.male) 5 else -161
        // In a pregnancy and while breastfeeding nothing is taken off, and what the baby needs comes on top. A number typed in counts only if it is enough for that.
        val her = if (p.male) null else Her.carry; val goal = if (her?.gentle == true && p.goal == Goal.Lose) Goal.Keep else p.goal
        val tdee = bmr * p.active.k; val auto = max(if (p.male) 1500f else 1200f, tdee + when (goal) { Goal.Lose -> -500f; Goal.Keep -> 0f; Goal.Gain -> 280f }) + (her?.kcal ?: 0); val sum = (auto / 10).roundToInt() * 10f
        val k = if (p.kcal > 0) (if (her?.gentle == true) max(p.kcal.toFloat(), sum) else p.kcal.toFloat()) else sum
        val ideal = min(kg, 24.9f * (p.cm / 100) * (p.cm / 100)); val pro = (ideal * (if (goal == Goal.Keep) 1f else 1.4f)).roundToInt().toFloat() + (her?.protein ?: 0); val fat = (k * .27f / 9).roundToInt().toFloat()
        return Plan(k, pro, max(0f, ((k - pro * 4 - fat * 9) / 4).roundToInt().toFloat()), fat, ((kg * 35 / 250).roundToInt() * 250).coerceIn(1500, 4000), bmr, tdee)
    }
    /** Something the goals depend on changed outside of the profile: a pregnancy, or the weeks of one. */
    internal fun again() { replan(); if (::app.isInitialized) { Train.suit(); Widget.refresh(app) } }
    private fun replan() { plan = planFor(profile, kg() ?: (22f * (profile.cm / 100) * (profile.cm / 100))); sp.edit().putFloat("w.kcal", plan.kcal).putInt("w.water", plan.water).putFloat("w.protein", plan.protein).putBoolean("w.counted", !addsBurned).apply() }

    // ── food log ──
    fun entries(d: Int) = log[d] ?: emptyList()
    fun total(d: Int): Nutri = entries(d).fold(Nutri.EMPTY) { a, e -> a + e.n }
    fun burned(d: Int) = moves[d]?.sumOf { it.kcal } ?: 0
    /** Whether burning calories raises the day's goal: only when the profile asks for it. */
    val addsBurned get() = profile.addsBurned
    fun goal(d: Int) = plan.kcal + if (addsBurned) burned(d) else 0
    fun progress(d: Int): Float = goal(d).let { if (it > 0) total(d)[Nu.KCAL] / it else 0f }

    fun earned(d: Int): Earned { val e = entries(d); val n = total(d); val enough = e.size >= 3; return Earned(enough, (water[d] ?: 0) >= plan.water, enough && listOf(Nu.SODIUM, Nu.ADDED, Nu.SAT).all { n[it] <= it.day }) }
    /** Stars earned in the week that [d] is in. */
    fun week(d: Int = now): List<Int> { val m = d - (d.date().dayOfWeek.value - 1); return (0..6).map { if (m + it > now) 0 else earned(m + it).count } }

    fun add(f: Food, amount: Float, meal: Meal, d: Int = day) = put(f.entry(amount, meal, d))
    /** Logs several things at once. What it gives back takes them out again. */
    fun put(l: List<Entry>): () -> Unit { val at = System.currentTimeMillis(); val g = l.mapIndexed { i, e -> Entry(0, e.day, e.meal, e.food, e.name, e.amount, e.ml, e.n, at + i, e.score, Db.gid()) }; g.forEach { put(it) }
        return { g.forEach { x -> entries(x.day).firstOrNull { it.gid == x.gid }?.let { remove(it) } } } }
    /** Everything the ideas for a meal are made from. */
    fun plate(d: Int = day): Plate { val often = HashMap<String, Int>(); for (x in d - 60 until d) entries(x).forEach { often.merge(it.food, 1, Int::plus) }
        val own = combos.map { "One of your saved meals" to it.items } + (d - 2 downTo d - 45).flatMap { x -> entries(x).groupBy { it.meal }.values.filter { it.size > 1 }.map { "You had this on ${x.date().format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMM", java.util.Locale.ENGLISH))}" to it } }
        return Plate(d, goal(d), plan, entries(d), profile.diet, if (!profile.male && Her.carry?.pregnant == true) profile.warnAbout + "bump" else profile.warnAbout, often, (entries(d) + entries(d - 1)).map { it.food }.toSet(), own, vrat(d) != null) }
    /** What you meant the last time you corrected a name, so that it is right the next time. */
    fun meant(): Map<String, String> = runCatching { JSONObject(note("said") ?: "{}").let { o -> o.keys().asSequence().associateWith { o.getString(it) } } }.getOrDefault(emptyMap())
    fun meant(name: String, id: String) { val l = (meant() - name).entries.toList().takeLast(299); note("said", JSONObject().also { o -> l.forEach { o.put(it.key, it.value) }; o.put(name, id) }.toString()) }
    fun put(e0: Entry) { val e = if (e0.gid.isEmpty()) e0.with(gid = Db.gid()) else e0; work { val id = db.put(e); val r = e.with(id = id); ui.post { log = log + (e.day to (entries(e.day).filter { it.id != id } + r).sortedBy { it.at }) } } }
    fun remove(e: Entry) { log = log + (e.day to entries(e.day).filter { it.id != e.id }); work { db.dropEntry(e.id) } }
    fun change(e: Entry, amount: Float, meal: Meal) { val r = e.with(amount = amount, meal = meal, n = if (e.amount > 0) e.n * (amount / e.amount) else e.n); log = log + (e.day to entries(e.day).map { if (it.id == e.id) r else it }); work { db.put(r) } }
    fun copy(from: Int, to: Int) { val now = System.currentTimeMillis(); entries(from).forEachIndexed { i, e -> put(Entry(0, to, e.meal, e.food, e.name, e.amount, e.ml, e.n, now + i, e.score)) } }
    // ── saved meals ──
    fun keep(c: Combo) { combos = listOf(c) + combos.filter { it.id != c.id }; sp.edit().putString("combos", Wire.combos(combos)).apply(); touchMe() }
    fun remove(c: Combo) { combos = combos.filter { it.id != c.id }; sp.edit().putString("combos", Wire.combos(combos)).apply(); touchMe() }
    fun log(c: Combo, meal: Meal, d: Int = day) { val now = System.currentTimeMillis(); c.items.forEachIndexed { i, e -> put(Entry(0, d, meal, e.food, e.name, e.amount, e.ml, e.n, now + i, e.score)) } }
    /** Foods eaten most often lately, with the amount used last time. */
    fun usual(limit: Int = 12): List<Pair<Food, Float>> { val since = today() - 60; val c = LinkedHashMap<String, Int>(); val a = HashMap<String, Float>()
        log.keys.filter { it >= since }.sorted().forEach { d -> entries(d).forEach { c.merge(it.food, 1, Int::plus); a[it.food] = it.amount } }
        return c.entries.sortedByDescending { it.value }.mapNotNull { (id, _) -> food(id)?.let { it to a.getValue(id) } }.take(limit) }
    fun food(id: String) = mine.firstOrNull { it.id == id } ?: Catalog.byId(id)
    fun lastAmount(id: String) = log.keys.sortedDescending().firstNotNullOfOrNull { d -> entries(d).lastOrNull { it.food == id }?.amount }

    // ── my database ──
    fun put(f: Food) { mine = listOf(f) + mine.filter { it.id != f.id }; work { db.put(f) } }
    fun remove(f: Food) { mine = mine.filter { it.id != f.id }; work { db.dropFood(f.id) } }
    fun newId() = "m" + java.lang.Long.toString(System.currentTimeMillis(), 36) + (0..99).random()
    fun star(id: String) { stars = if (id in stars) stars - id else stars + id; sp.edit().putStringSet("stars", stars).apply(); touchMe() }
    fun byBarcode(c: String) = mine.firstOrNull { it.barcode == c } ?: Catalog.byBarcode(c)

    // ── body ──
    fun weigh(d: Int, kg: Float?) { weights = (weights.filter { it.first != d } + listOfNotNull(kg?.let { d to it })).sortedBy { it.first }; replan(); work { db.weight(d, kg) } }
    fun drink(d: Int, ml: Int) { val v = ((water[d] ?: 0) + ml).coerceIn(0, 12000); water = water + (d to v); work { db.water(d, v) } }
    fun put(m0: Move) { val m = if (m0.gid.isEmpty()) Move(m0.id, m0.day, m0.name, m0.mins, m0.kcal, Db.gid(), m0.x) else m0; work { val id = db.put(m); ui.post { moves = moves + (m.day to ((moves[m.day] ?: emptyList()).filter { it.id != id } + Move(id, m.day, m.name, m.mins, m.kcal, m.gid, m.x))) } } }
    fun remove(m: Move) { moves = moves + (m.day to (moves[m.day] ?: emptyList()).filter { it.id != m.id }); work { db.dropMove(m.id) }; if (m.x.isNotEmpty()) Train.undone(m) }

    // ── fasting ──
    /** The fast going on, the same on all your phones. */
    var fast by mutableStateOf<Fast?>(null); private set
    /** How long you fast for, as picked the last time. */
    var fastHours by mutableIntStateOf(16); private set
    fun fast(f: Fast?) { fast = f; note("fast", f?.write()); if (f != null) { fastHours = f.hours; sp.edit().putInt("fast.h", f.hours).apply() }; touchMe(); Remind.plan(app) }
    /** Ends the fast and writes its hours to the day it ended on, unless it was over in less than one. What it gives back undoes that. */
    fun endFast(at: Long): () -> Unit { val f = fast ?: return {}; val h = f.gone(at); val d = Fast.dayOf(at); val was = goals[d]?.get(Fast.DONE) ?: 0f; if (h >= 1f) set(d, Fast.DONE, max(was, min(h, 48f))); fast(null); return { set(d, Fast.DONE, was); fast(f) } }
    /** Why [d] is a vrat for you: a day you always keep, or one you chose. Null when it is none, or you do not keep it this time. */
    fun vrat(d: Int): Holy? = when (goals[d]?.get(Fast.VRAT)) { null, 0f -> Vrats.on(d, profile.vrats); 1f -> Vrats.on(d, profile.vrats) ?: Vrats.all(d).firstOrNull { it.kind!! < Vrat.Mon } ?: Holy(d, null, "Vrat"); else -> null }
    fun vrat(d: Int, on: Boolean) = set(d, Fast.VRAT, (Vrats.on(d, profile.vrats) != null).let { usual -> if (on == usual) 0f else if (on) 1f else 2f })

    /** Days in a row with something logged, ending today or yesterday. A streak shield can stand in for a missed day. */
    fun streak(): Int = game().streak
    fun daysLogged() = log.count { it.value.isNotEmpty() }
    fun rank(): Rank { val n = daysLogged(); return Rank.entries.last { n >= it.days } }

    // ── the plan ──
    /** What is on the plan for day [d]. A goal added today is not on the days before it. */
    fun planned(d: Int) = habits.filter { it.on(d) && (it.made == 0 || it.made <= d) }
    fun value(d: Int, h: Habit) = goals[d]?.get(h.id) ?: 0f
    fun planDone(d: Int) = planned(d).count { it.done(value(d, it)) }
    fun steps(d: Int) = (goals[d]?.get(Habit.STEPS) ?: 0f).toInt()
    private fun saveHabits() { sp.edit().putString("habits", Habit.write(habits)).apply(); touchMe(); Remind.plan(app) }
    /** Adds a goal, or changes one already on the plan. A new goal counts from today, never before. */
    fun put(h: Habit) { val old = habits.firstOrNull { h.id.isNotEmpty() && it.id == h.id }
        val n = if (old != null) Habit(old.id, h.name, h.icon, h.unit, h.target, h.days, h.at, old.made) else Habit(if (h.steps) Habit.STEPS else "h" + newId().drop(1), h.name, h.icon, h.unit, h.target, h.days, h.at, if (h.made in 1..now) h.made else now)
        habits = if (old != null) habits.map { if (it.id == n.id) n else it } else habits + n; saveHabits() }
    /** Small numbers the celebrations remember: the last level shown, the last day a chest was opened. */
    fun mark(k: String) = sp.getInt(k, Int.MIN_VALUE)
    fun mark(k: String, v: Int) = sp.edit().putInt(k, v).apply()
    fun marks(k: String): Set<String>? = sp.getStringSet(k, null)
    fun marks(k: String, v: Set<String>) = sp.edit().putStringSet(k, v).apply()
    /** Everything celebrated so far, as text. It goes along with the settings, so nothing is celebrated again on another phone. */
    private fun party(): String = JSONObject().put("b", JSONArray((marks("seen.badges") ?: emptySet()).sorted())).put("w", JSONArray(wins.sorted())).also { o -> SEEN.forEach { (k, j) -> o.put(j, mark(k)) } }.toString()
    /** Adds what another phone has celebrated. Nothing is ever taken away. True when this phone knows of more. */
    private fun party(s: String?): Boolean { val o = runCatching { JSONObject(s!!) }.getOrNull() ?: return false; val b = Port.strings(o.optJSONArray("b") ?: JSONArray()).toSet(); val w = Port.strings(o.optJSONArray("w") ?: JSONArray()).toSet(); val had = marks("seen.badges") ?: emptySet(); val more = had.any { it !in b } || wins.any { it !in w }
        marks("seen.badges", had + b); marks("seen.wins", (marks("seen.wins") ?: wins) + w); if (w.any { it !in wins }) { wins = wins + w; sp.edit().putStringSet("wins", wins).apply() }; SEEN.forEach { (k, j) -> val v = o.optInt(j, Int.MIN_VALUE); if (v > mark(k)) mark(k, v) }; return more }
    private val SEEN = listOf("seen.level" to "l", "seen.quests" to "q", "seen.plan" to "p")
    private fun hush() { val g = game(); marks("seen.badges", (marks("seen.badges") ?: emptySet()) + g.badges.filter { it.got }.map { it.id }); mark("seen.level", max(mark("seen.level"), g.level)); if (g.days[now]?.done?.let { d -> d.size == 3 && d.all { it } } == true) mark("seen.quests", now); touchMe() }
    fun remove(h: Habit) { habits = habits.filter { it.id != h.id }; saveHabits() }
    fun move(h: Habit, by: Int) { val i = habits.indexOfFirst { it.id == h.id }; val j = i + by; if (i < 0 || j !in habits.indices) return; habits = habits.toMutableList().also { val x = it[i]; it[i] = it[j]; it[j] = x }; saveHabits() }
    fun set(d: Int, hid: String, v: Float) { val x = v.coerceIn(0f, 1e6f); goals = goals + (d to ((goals[d] ?: emptyMap()) + (hid to x)).filterValues { it > 0f }); work { db.goal(d, hid, x) } }
    /** What a watch measured, many days at once. */
    internal fun measured(l: List<Triple<Int, String, Float>>) { val m = goals.toMutableMap(); l.forEach { (d, k, v) -> m[d] = (m[d] ?: emptyMap()) + (k to v) }; goals = m; work { db.batch { l.forEach { (d, k, v) -> db.goal(d, k, v) } } } }
    /** Ticks a goal off, or takes the tick back. Goals with an amount get one more step. */
    fun bump(d: Int, h: Habit) = set(d, h.id, if (h.check) (if (value(d, h) >= 1f) 0f else 1f) else value(d, h) + h.step)
    /** Steps the phone counted. They never lower a number typed in by hand. */
    internal fun counted(d: Int, n: Int) { if (n > steps(d)) set(d, Habit.STEPS, n.toFloat()) }
    fun autoSteps(on: Boolean) { autoSteps = on; sp.edit().putBoolean("steps.auto", on).apply(); Steps.reset(app); cvapps.startrack.Pulse.plan(app); Steps.watch(app, on); if (on) Steps.sample(app) }

    // ── the game ──
    /** Competitions won, kept on this phone. */
    var wins by mutableStateOf<Set<String>>(emptySet()); private set
    fun won(id: String) { if (id !in wins) { wins = wins + id; sp.edit().putStringSet("wins", wins).apply(); touchMe() } }
    fun facts(d: Int): Facts? { val e = entries(d); val ml = water[d]; val mv = moves[d]; val g = goals[d]; val kg = weights.binarySearchBy(d) { it.first } >= 0; val pl = planned(d)
        // A day fasted without any food at all is a kept day, not a forgotten one.
        val fasted = e.isEmpty() && ((g?.get(Fast.DONE) ?: 0f) >= 12f || (g?.get(Fast.VRAT) == 1f || d > now - 60 && profile.vrats.isNotEmpty()) && vrat(d) != null)
        if (e.isEmpty() && ml == null && mv.isNullOrEmpty() && g.isNullOrEmpty() && !kg && d != now && !fasted) return null
        val n = total(d)
        return Facts(e.size, e.fold(0) { a, x -> a or (1 shl x.meal.ordinal) }, e.map { it.food.ifEmpty { it.name } }.distinct().size, n[Nu.KCAL], goal(d), n[Nu.PROTEIN], plan.protein, n[Nu.FIBRE], n[Nu.ADDED], n[Nu.SODIUM], earned(d).count, ml ?: 0, plan.water,
            mv?.sumOf { it.mins } ?: 0, mv?.size ?: 0, kg, e.maxOfOrNull { it.score ?: 0f } ?: 0f, pl.size, pl.count { it.done(value(d, it)) }, steps(d), habits.any { it.made < d && it.on(d) }, habits.any { it.steps && it.made < d }, fasted) }
    private var memo: Pair<Array<Any?>, Game.Status>? = null
    /** XP, level, quests, shields and badges. Worked out again only when something they depend on changed. */
    fun game(): Game.Status { val ever = marks("seen.badges"); val key = arrayOf<Any?>(log, water, moves, goals, weights, habits, plan, profile.vrats, ever, mine.size, Friends.mates.size, wins.size, now)
        memo?.let { (k, s) -> if (k.indices.all { k[it] === key[it] || k[it] == key[it] && k[it] is Number }) return s }
        val first = listOfNotNull(log.keys.minOrNull(), water.keys.minOrNull(), moves.keys.minOrNull(), goals.keys.minOrNull(), weights.firstOrNull()?.first).minOrNull() ?: now
        return Game.play(maxOf(first, now - 3650), now, ::facts, Game.Extra(mine.size, Friends.mates.size, wins.size, moves.values.sumOf { l -> l.count { it.x.isNotEmpty() } })).with(ever ?: emptySet()).also { memo = key to it } }

    // ── settings ──
    fun theme(t: Int) { theme = t; sp.edit().putInt("theme", t).apply() }
    fun accent(a: Int) { accent = a; sp.edit().putInt("accent", a).apply(); touchMe() }
    fun haptics(on: Boolean) { haptics = on; sp.edit().putBoolean("haptics", on).apply() }
    fun alarm(k: String, a: Alarm) { when (k) { "weigh" -> weighIn = a; "log" -> logUp = a; "gym" -> trainUp = a; "vrat" -> vratUp = a; "week" -> weekUp = a; else -> drink = a }; sp.edit().putBoolean("$k.on", a.on).putInt("$k.at", a.at).apply(); Remind.plan(app) }
    fun saved(t: Long) { saved = t; sp.edit().putLong("saved", t).apply() }

    // ── moving data in and out ──
    fun export(onlyFoods: Boolean): String = Port.write(onlyFoods, mine, log, weights, water, moves, profile, combos, stars, habits, goals, Train.plan, Train.kept.values, if (onlyFoods) null else runCatching { Her.file() }.getOrNull())
    /** Adds what is in [text] to what is here. Nothing already logged is lost. Returns a sentence saying what came in. */
    fun import(text: String, done: (String) -> Unit) { val p = try { Port.read(text) } catch (e: Exception) { done("That file is not a Star Track backup, a food list or a CSV."); return }
        io.execute {
            val r = runCatching {
                val have = HashSet<String>(); val gids = HashSet<String>(); val ids = HashMap<String, String>(); db.log().forEach { have += "${it.day}|${it.at}|${it.name}|${it.amount}"; gids += it.gid }; val names = db.foods().associateBy { it.name.lowercase() + "|" + it.brand.lowercase() }; val hadMoves = db.moves().map { "${it.day}|${it.name}|${it.mins}" }.toSet(); var foods = 0; var logs = 0
                db.batch { p.foods.forEach { f -> val old = names[f.name.lowercase() + "|" + f.brand.lowercase()]; if (old != null) ids[f.id] = old.id; db.put(if (old != null) f.with(id = old.id) else f); foods++ }
                    p.log.forEach { if ("${it.day}|${it.at}|${it.name}|${it.amount}" !in have && (it.gid.isEmpty() || it.gid !in gids)) { db.put(ids[it.food]?.let { f -> Entry(0, it.day, it.meal, f, it.name, it.amount, it.ml, it.n, it.at, it.score, it.gid) } ?: it.with(id = 0)); logs++ } }
                    p.weights.forEach { db.weight(it.first, it.second) }; p.water.forEach { db.water(it.first, it.second) }; p.moves.forEach { if ("${it.day}|${it.name}|${it.mins}" !in hadMoves) db.put(Move(0, it.day, it.name, it.mins, it.kcal, x = it.x)) }
                    p.goals.forEach { (d, h, v) -> if ((db.goalOn(d, h) ?: 0f) < v) db.goal(d, h, v) } }
                val hers = p.her?.let { runCatching { Her.take(it) }.getOrNull() } ?: 0
                reload(true); Sync.poke()
                ui.post { if (p.profile != null && !profile.setUp) save(p.profile.copy(setUp = true)); p.combos.filter { c -> combos.none { it.id == c.id } }.forEach { keep(it) }; p.stars.filter { it !in stars }.forEach { star(it) }; p.habits.filter { h -> habits.none { it.id == h.id } }.forEach { put(it) }; if (Train.plan == null && p.routine != null) Train.restore(p.routine, p.waiting.associateBy { it.mode }) }
                listOfNotNull(if (foods > 0) "$foods foods" else null, if (logs > 0) "$logs log entries" else null, if (p.weights.isNotEmpty()) "${p.weights.size} weights" else null, if (hers > 0) "$hers days of your cycle" else null).joinToString(", ").ifEmpty { "nothing new" }.let { "Imported $it." }
            }.getOrElse { "Import failed. Nothing was changed." }
            ui.post { done(r) }
        }
    }
}
