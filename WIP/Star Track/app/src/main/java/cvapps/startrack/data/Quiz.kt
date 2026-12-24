package cvapps.startrack.data

/** What a question before a workout plan is about. */
enum class Topic { Aim, Level, Still, Joints, How, Health, Weight, Gear, Styles, Days, Push, Hold, Legs, Wind, Bend, Steady, Focus, Leave, Quiet, Sleep, Drive, Time, Period, End }
/** One question. [care] is the joint it is about. */
data class Question(val topic: Topic, val care: Care? = null)

/** Which questions come before a plan, and in what order. Nothing is asked that would not change it. */
object Quiz {
    /** The ones no good plan can be made without. [still] is for somebody whose health the app knows from before: one page to look over instead of the same questions again. */
    fun must(m: Mode, joints: Collection<Care>, still: Boolean, weighed: Boolean): List<Question> = buildList {
        add(Question(Topic.Aim)); add(Question(Topic.Level))
        if (still) add(Question(Topic.Still)) else { add(Question(Topic.Joints)); joints.sorted().forEach { add(Question(Topic.How, it)) }; add(Question(Topic.Health)) }
        if (!weighed) add(Question(Topic.Weight)); if (m == Mode.Gym) add(Question(Topic.Gear)); if (m == Mode.Dance) add(Question(Topic.Styles)); add(Question(Topic.Days)) }

    /** The ones that make it better, and can be skipped. Nobody is asked to try what a sore joint or a weak heart should leave alone. What [was] answered for another mode is not asked twice, unless it is [all]. */
    fun may(m: Mode, cares: Map<Care, Hurt>, male: Boolean, was: Told, focus: Boolean, all: Boolean): List<Question> { val l = ArrayList<Question>()
        fun ask(t: Topic, known: Boolean = false) { if (all || !known) l += Question(t) }
        fun hurts(vararg c: Care) = c.any { cares[it] == Hurt.Now || cares[it] == Hurt.Sore }
        val frail = Care.Heart in cares || Care.Surgery in cares; val legs = hurts(Care.Knee, Care.Hip, Care.Ankle)
        if (m == Mode.Gym && !frail) { if (!hurts(Care.Shoulder, Care.Wrist, Care.Elbow)) ask(Topic.Push); if (!hurts(Care.Back, Care.Neck, Care.Shoulder, Care.Elbow)) ask(Topic.Hold); if (!legs && !hurts(Care.Back)) ask(Topic.Legs) }
        if (m != Mode.Yoga && !legs) ask(Topic.Wind, was.wind >= 0)
        if (m == Mode.Yoga) { if (!hurts(Care.Back, Care.Hip, Care.Knee)) ask(Topic.Bend); if (!legs && Care.Dizzy !in cares) ask(Topic.Steady) }
        ask(Topic.Focus, focus); if (m != Mode.Dance) ask(Topic.Leave, was.leave.isNotEmpty() && was.leave.all { it in Leave.of(m) }); if (m != Mode.Yoga) { ask(Topic.Quiet, was.quiet); ask(Topic.Drive, was.drive >= 0) }
        if (m == Mode.Gym) ask(Topic.Sleep, was.sleep >= 0); ask(Topic.Time, was.time >= 0); if (!male) ask(Topic.Period, was.asked)
        return l }
}
