package cvapps.startrack.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt

/**
 * The workout plan and the workout going on. The plan travels with your settings; a finished workout is an activity in the diary with its sets attached,
 * so calories, XP, competitions, sync and backups treat it like any other.
 */
object Train {
    var plan by mutableStateOf<Routine?>(null); private set
    var live by mutableStateOf<Live?>(null); private set
    internal fun load(p: String?, l: String?) { plan = Routine.read(p); live = Live.read(l) }

    fun set(r: Routine?) { plan = r; Hub.keepPlan(r?.write()) }
    private fun set(l: Live?) { live = l; Hub.note("gym.live", l?.write()) }

    // ── what was done ──
    private var memo: Pair<Any, List<Pair<Move, Workout>>>? = null
    /** Every finished workout, newest first. Worked out again only when an activity changed. */
    fun history(): List<Pair<Move, Workout>> { val m = Hub.moves; memo?.let { if (it.first === m) return it.second }
        return m.entries.sortedByDescending { it.key }.flatMap { (_, l) -> l.reversed().mapNotNull { x -> Workout.read(x.x)?.let { x to it } } }.also { memo = m to it } }
    fun on(d: Int) = Hub.moves[d]?.mapNotNull { m -> Workout.read(m.x)?.let { m to it } } ?: emptyList()
    fun did(d: Int) = Hub.moves[d]?.any { it.x.isNotEmpty() } == true
    /** Each time an exercise was done, newest first. */
    fun past(ex: String): List<Pair<Int, List<SetDone>>> = history().mapNotNull { (m, w) -> w.done.firstOrNull { it.first == ex }?.let { m.day to it.second } }
    fun ahead(n: Int = 14) = plan?.ahead(Hub.now, did(Hub.now), n) ?: emptyList()
    /** The session planned for [d], today or later. */
    fun planned(d: Int): Session? = plan?.let { p -> if (d < Hub.now) null else ahead(d - Hub.now + 1).lastOrNull()?.takeIf { it.first == d }?.let { p.sessions[it.second] } }
    fun missed(): Int? = plan?.missed(Hub.now, ::did)
    /** What to try for an exercise, from the last time. */
    fun coach(i: Item) = Coach.next(i, past(i.ex).firstOrNull()?.second)
    /** The set that a tick stands for: the same as the last one of today, or what the coach would try. */
    fun target(i: Item, today: List<SetDone> = emptyList()): SetDone = today.lastOrNull() ?: coach(i).let { SetDone(it.reps, if (i.e.loaded) it.kg else 0f) }
    fun kcal(met: Float, mins: Int) = ((met - 1) * (Hub.kg() ?: 65f) * mins / 60).roundToInt().coerceAtLeast(1)
    fun aim() = plan?.aim ?: Aim.Fit

    // ── going through one ──
    /** Starts [s]. If it is not the one whose turn it is, the two swap places in the plan. */
    fun start(s: Session) { val p = plan; val i = p?.sessions?.indexOfFirst { it.id == s.id } ?: -1; if (p != null && i >= 0 && p.now.id != s.id) set(p.instead(i)); set(Live.begin(s, Hub.now, System.currentTimeMillis())) }
    fun edit(l: Live) = set(l)
    /** Ticks exercise [i] of [s] off, or takes the tick back. The first tick of the day starts the workout. */
    fun tick(s: Session, i: Int) { if (live == null) start(s); val l = live ?: return; if (i !in l.sets.indices) return; set(if (l.full(i)) l.untick(i) else l.tick(i, target(l.session.items[i], l.sets[i]), System.currentTimeMillis())) }
    fun drop() = set(null as Live?)

    /** Puts a finished workout in the diary and gives the next session its turn. [mins] can differ from the clock: only you know when you stopped. */
    fun finish(l: Live, mins: Int) { save(l.session, l.workout(), l.day, mins); set(null as Live?) }
    /** Done without the app: the session as planned, with last time's weights. */
    fun did(s: Session) { val p = plan; val i = p?.sessions?.indexOfFirst { it.id == s.id } ?: -1; if (p != null && i >= 0 && p.now.id != s.id) set(p.instead(i))
        save(s, Workout(s.id, s.items.map { x -> val t = coach(x); val kg = past(x.ex).firstOrNull()?.second?.maxOf { it.kg } ?: 0f; x.ex to List(x.sets) { SetDone(if (kg > 0) x.reps else t.reps.coerceAtMost(x.reps), kg) } }), Hub.now, s.mins(aim())) }
    private fun save(s: Session, w: Workout, day: Int, mins: Int) {
        Hub.put(Move(0, day, s.name, mins, kcal(s.met(aim()), mins), x = w.write())); plan?.let { p -> set(p.finished(s.id)) }
        // "Go to the gym" on the day's plan is then done too.
        Hub.planned(day).firstOrNull { it.check && GYM.containsMatchIn(it.name) && !it.done(Hub.value(day, it)) }?.let { Hub.set(day, it.id, 1f) }
    }
    private val GYM = Regex("\\b(gym|work ?out|training|exercise)\\b", RegexOption.IGNORE_CASE)
    /** Takes an activity out of the diary, with a way back: a whole workout is too much to lose to one tap. */
    fun remove(m: Move, say: (String, () -> Unit) -> Unit) { Hub.remove(m); say("${m.name} removed") { Hub.put(m); val w = Workout.read(m.x); if (w != null && m.day == Hub.now) plan?.let { set(it.finished(w.session)) } } }
    /** A workout was deleted from the diary. If it was today's, its session gets its turn back. */
    internal fun undone(m: Move) { if (m.day != Hub.now) return; val w = Workout.read(m.x) ?: return; plan?.let { set(it.undone(w.session)) } }
}
