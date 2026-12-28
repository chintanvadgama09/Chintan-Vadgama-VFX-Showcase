package cvapps.startrack.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cvapps.startrack.cycle.End
import cvapps.startrack.cycle.Gentle
import cvapps.startrack.cycle.Her
import kotlin.math.roundToInt

/**
 * The workout plan and the workout going on. The plan travels with your settings; a finished workout is an activity in the diary with its sets attached,
 * so calories, XP, competitions, sync and backups treat it like any other.
 */
object Train {
    /** The plan that is followed now. */
    var plan by mutableStateOf<Routine?>(null); private set
    /** The plans of the other modes, waiting. One at a time is followed, so a week never asks for more than one body can do. */
    var kept by mutableStateOf<Map<Mode, Routine>>(emptyMap()); private set
    var live by mutableStateOf<Live?>(null); private set
    internal fun load(p: String?, l: String?) { val a = Routine.all(p); plan = a.firstOrNull(); kept = a.drop(1).associateBy { it.mode }; live = Live.read(l)?.takeIf { it.done > 0 || !it.left(System.currentTimeMillis()) } }
    internal fun write(): String? = plan?.let { Routine.write(it, kept.values) }

    fun of(m: Mode) = plan?.takeIf { it.mode == m } ?: kept[m]
    /** Changes the plan that is followed. One of another mode takes over, and the old one waits. */
    fun set(r: Routine) { val old = plan; kept = (if (old != null && old.mode != r.mode) kept + (old.mode to old) else kept) - r.mode; plan = r; Hub.keepPlan(write()) }
    /** Changes a plan where it is: the one followed, or one that waits. */
    fun put(r: Routine) { if (plan == null || plan?.mode == r.mode) plan = r else kept = kept + (r.mode to r); Hub.keepPlan(write()) }
    /** The session with this id in any of the plans. */
    fun find(id: String): Pair<Routine, Session>? = (listOfNotNull(plan) + kept.values).firstNotNullOfOrNull { p -> p.sessions.firstOrNull { it.id == id }?.let { p to it } }
    /** Follows [m] from today on. The days since it was last followed do not count as missed. */
    fun follow(m: Mode) { kept[m]?.let { set(it.fresh(Hub.now)) } }
    /** Throws the plan of [m] away. If it was the one followed, one that waits takes over. */
    fun delete(m: Mode) { if (plan?.mode != m) kept = kept - m else { val n = kept.values.firstOrNull(); kept = if (n == null) kept else kept - n.mode; plan = n?.fresh(Hub.now) }; Hub.keepPlan(write()) }
    /** Puts everything back as it was, for undoing. */
    fun restore(p: Routine?, k: Map<Mode, Routine>) { plan = p; kept = k; Hub.keepPlan(write()) }

    // ── whose body it is ──
    /** In a pregnancy the weight from before it counts. */
    fun fit(level: Int = plan?.level ?: 1, of: Profile = Hub.profile, kg: Float? = null): Fit { val her = if (of.male) null else Her.carry; return Fit.of(of, (if (her?.pregnant == true) Her.before() else null) ?: kg ?: Hub.kg(), level, Hub.now.date().year, her) }
    /** Makes [p] again for the body as it is now: same goal, days and equipment. In a pregnancy the goal is a gentle one, and afterwards the one from before is back. */
    fun refit(p: Routine): Routine { val f = fit(p.level); val aim = if (f.tender) Gentle.aim(p.aim) else Gentle.home(before(p.mode)?.aim, p.aim)
        val r = Maker.plan(p.mode, aim, p.mins, p.days, p.gear, p.styles, Hub.now, System.nanoTime(), f); return r.copy(off = p.off, extra = p.extra) }

    // ── a pregnancy, and the time after a birth ──
    private fun before(m: Mode) = if (Hub.profile.male || m in Her.own.free) null else Routine.all(Her.plans).firstOrNull { it.mode == m }
    /**
     * What a body may do changes from one day to the next when a pregnancy begins, in week 16 and after a birth. The plans follow by themselves then: they are made again when it begins, and later only what does
     * not suit any more is swapped. None of this is written into a plan, because plans are synced: [cvapps.startrack.cycle.Own.plan] remembers it, on this phone alone.
     */
    fun suit() { if (Hub.profile.male || !Her.ready) return; val m = Gentle.mark(Her.carry); val was = Her.own.plan; if (m.isEmpty() || m == was) return; val all = listOfNotNull(plan) + kept.values
        // A second pregnancy may find a plan that was never asked about after the first one: the goal counts, whatever was before.
        if (was.isEmpty() || all.any { !fit(it.level).suits(it.aim) }) Her.plans(write())
        fun one(p: Routine): Routine { val f = fit(p.level); return if (!f.suits(p.aim) || was.isEmpty() && Maker.wrong(p, f).isNotEmpty()) refit(p) else Maker.mend(p, f, System.nanoTime()).let { if (m == "b1") it.fresh(Hub.now) else it } }
        if (all.isNotEmpty()) { plan = plan?.let(::one); kept = kept.mapValues { one(it.value) }; Hub.keepPlan(write()) }
        Her.set(Her.own.copy(plan = m, news = all.isNotEmpty(), free = emptySet())) }
    /** Set up by mistake: the plans are what they were. */
    internal fun back() { Routine.all(Her.plans).forEach { if (of(it.mode) != null) put(it) }; closed() }
    private fun closed() { Her.plans(null); Her.set(Her.own.copy(plan = "", news = false, free = emptySet())) }
    private val over: Boolean get() = !Hub.profile.male && Her.own.plan.isNotEmpty() && Gentle.mark(Her.carry).isEmpty()
    /** The plan was made for a gentler time, and that is over. Not in the weeks after a loss: nobody has to read about it then. */
    val again: Boolean get() = over && plan?.let { it.mode !in Her.own.free } == true && Her.bumps.none { it.end == End.Lost && Hub.now - it.over < 28 }
    /** Whether the plan had another goal before. */
    val before: Boolean get() = plan?.let { p -> Gentle.home(before(p.mode)?.aim, p.aim) != p.aim } == true
    /** All of them for the body as it is now, or left as they are. */
    fun renew(yes: Boolean) { fun one(p: Routine): Routine { return if (p.mode in Her.own.free) p else refit(p) }
        if (yes) { plan = plan?.let(::one); kept = kept.mapValues { one(it.value) }; Hub.keepPlan(write()) }; closed() }
    /** She has just made the plan of [m] new herself, for the body as it is now: nothing asks about that one any more. Gives back the way to undo this. */
    fun made(m: Mode): () -> Unit { if (!over) return {}; val old = Her.plans; val own = Her.own; val free = own.free + m; if ((listOfNotNull(plan) + kept.values).all { it.mode in free }) closed() else Her.set(own.copy(free = free))
        return { Her.plans(old); Her.set(Her.own.copy(plan = own.plan, news = own.news, free = own.free)) } }
    /** In the first weeks after a birth the plan that is followed waits. */
    val resting: Boolean get() = !Hub.profile.male && plan?.let { Gentle.wait(Her.carry, it.mode) } != null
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
    fun missed(): Int? = if (resting) null else plan?.missed(Hub.now, ::did)
    /** What to try for an exercise, from the last time. */
    fun coach(i: Item) = Coach.next(i, past(i.ex).firstOrNull()?.second, if (i.e.loaded) Starter.kg(i.e, of(Mode.Gym)?.gear ?: emptySet(), fit(of(Mode.Gym)?.level ?: 1), aim(Mode.Gym)) else 0f, Gentle.on(if (Hub.profile.male) null else Her.carry))
    /** The set that a tick stands for: the same as the last one of today, or what the coach would try. */
    fun target(i: Item, today: List<SetDone> = emptyList()): SetDone = today.lastOrNull() ?: coach(i).let { SetDone(it.reps, if (i.e.loaded) it.kg else 0f) }
    /** What moving burns on top of resting. Resting is worked out from weight, height, age and sex, so two people doing the same get different numbers. */
    fun kcal(met: Float, mins: Int) = ((met - 1) * Hub.plan.bmr / 1440 * mins).roundToInt().coerceAtLeast(1)
    fun aim(m: Mode) = of(m)?.aim ?: Aim.of(m).first()
    fun mins(s: Session) = s.mins(aim(s.mode))
    /** Remembers how the last session felt: next time it is a little more, or a little less. Gives the sentence that says so. */
    fun felt(s: Session, feel: Int): String? { val (p, was) = find(s.id) ?: return null; val (n, say) = Tune.after(was, feel, fit(p.level).tempo); put(p.with(n)); return say }
    /** Whether asking makes sense: a lighter version, or a bit of it, says nothing about the whole. */
    fun whole(l: Live) = find(l.session.id)?.second?.let { mins(l.session) >= mins(it) * .85f && l.done >= l.of * .6f } == true

    // ── going through one ──
    /** Starts [s]. If it is not the one whose turn it is, the two swap places in the plan. */
    fun start(s: Session) { turn(s); set(Live.begin(s, Hub.now, System.currentTimeMillis())) }
    private fun turn(s: Session) { val p = find(s.id)?.first ?: return; if (p.now.id != s.id) put(p.instead(p.sessions.indexOfFirst { it.id == s.id })) }
    fun edit(l: Live) = set(l.after(live, Hub.now))
    /** Ticks exercise [i] of [s] off, or takes the tick back. The first tick of the day starts the workout. */
    fun tick(s: Session, i: Int) { if (live == null) start(s); val l = live ?: return; if (i !in l.sets.indices) return; edit(if (l.full(i)) l.untick(i) else l.tick(i, target(l.session.items[i], l.sets[i]), System.currentTimeMillis())) }
    fun drop() = set(null as Live?)

    /** Puts a finished workout in the diary and gives the next session its turn. [mins] can differ from the clock: only you know when you stopped. */
    fun finish(l: Live, mins: Int) { save(l.session, l.workout(), l.day, mins); set(null as Live?) }
    /** Done without the app: the session as planned, with last time's weights. */
    fun did(s: Session) { turn(s)
        save(s, Workout(s.id, s.items.map { x -> val t = coach(x); val kg = past(x.ex).firstOrNull()?.second?.maxOf { it.kg } ?: 0f; x.ex to List(x.sets) { SetDone(if (kg > 0) x.reps else t.reps.coerceAtMost(x.reps), kg) } }), Hub.now, mins(s)) }
    private fun save(s: Session, w: Workout, day: Int, mins: Int) {
        Hub.put(Move(0, day, s.name, mins, kcal(s.met(aim(s.mode)), mins), x = w.write())); find(s.id)?.let { (p, _) -> put(p.finished(s.id)) }
        // "Go to the gym" on the day's plan is then done too.
        Hub.planned(day).firstOrNull { it.check && GYM.containsMatchIn(it.name) && !it.done(Hub.value(day, it)) }?.let { Hub.set(day, it.id, 1f) }
    }
    private val GYM = Regex("\\b(gym|work ?out|training|exercise|yoga|dance|garba|zumba)\\b", RegexOption.IGNORE_CASE)
    /** Takes an activity out of the diary, with a way back: a whole workout is too much to lose to one tap. */
    fun remove(m: Move, say: (String, () -> Unit) -> Unit) { Hub.remove(m); say("${m.name} removed") { Hub.put(m); val w = Workout.read(m.x); if (w != null && m.day == Hub.now) find(w.session)?.let { (p, _) -> put(p.finished(w.session)) } } }
    /** A workout was deleted from the diary. If it was today's, its session gets its turn back. */
    internal fun undone(m: Move) { if (m.day != Hub.now) return; val w = Workout.read(m.x) ?: return; find(w.session)?.let { (p, _) -> put(p.undone(w.session)) } }
}
