package cvapps.startrack.data

import androidx.compose.runtime.Immutable
import cvapps.startrack.cycle.Carry
import cvapps.startrack.cycle.Gentle
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Who a plan is for. Age, sex, height, weight, daily life, health, what somebody can do and what they wish for go in; limits, rests, tempo, holds, starting weights and the reasons for them come out.
// Gym, Yoga and Dance all ask this one class, so a new rule holds everywhere. No Android in here.

/** The kinds of training. One is followed at a time, the others wait. */
enum class Mode(val label: String, val icon: String, val thing: String, val sub: String) {
    Gym("Gym", "dumbbell", "exercise", "Strength with what you own, or with nothing"), Yoga("Yoga", "calm", "pose", "Poses, breathing and rest, guided by voice"), Dance("Dance", "music", "step", "Bollywood, Bhangra, Garba and Latin, to a beat")
}

/** How bad a joint is. [room] is the most an exercise may still ask of it, see [Ex.load]. */
enum class Hurt(val code: Char, val label: String, val sub: String, val word: String, val room: Int) {
    Now('3', "Injured or healing", "Nothing that loads it", "injured", 0), Sore('2', "Often sore", "Only small, light moves", "often sore", 1), Old('1', "Old injury, mostly fine", "Lighter weights, no jumps", "old injury", 2)
}

/**
 * What somebody lives with. [code] is how it is stored, and how exercises name the conditions they are not for. [joint] is the place among the eight digits of an exercise, or -1 for what is not a joint.
 * [notes] say what the plan does about it: for a joint one for each [Hurt].
 */
enum class Care(val code: Char, val label: String, val joint: Int, private vararg val notes: String) {
    Knee('k', "Knee", 0, "nothing that bends it under load. No squats, lunges, leg presses or kneeling.", "no squats, lunges, kneeling or jumps. Straight-leg and hip work keep it steady.", "no jumps or deep bends under weight, and lighter weights for the legs."),
    Back('b', "Lower back", 3, "the spine carries no weight and stays still: lying down, sitting or leaning on something.", "no heavy bending, sit-ups or twists. The core is trained with the spine kept still.", "no heavy lifts from the floor, no jumps, and at least ten reps with lighter weights."),
    Shoulder('s', "Shoulder", 5, "no pushing, pulling or raising your arms. Legs and core instead.", "nothing overhead, no push-ups, dips or hanging. Light rows keep it strong.", "no dips or pull-ups, and lighter weights."),
    Neck('n', "Neck", 4, "nothing strains it or rests on it.", "nothing rests on it, and no dropping your head back.", "no bar on your upper back and no shoulder stands."),
    Hip('i', "Hip", 1, "no squats, lunges or leg lifts. Arms, chest and a still core instead.", "no deep bends, lunges or wide stances. Small moves lying down.", "no jumps or heavy lifts from the floor, and lighter weights for the legs."),
    Ankle('t', "Ankle or foot", 2, "you lie down, sit, or stand still on both feet.", "no lunges, one-leg stands or jumps. Seated heel raises keep it moving.", "no jumps, and heel raises with both feet."),
    Wrist('w', "Wrist or hand", 7, "no gripping and no weight on your hands. Legs, core and forearms instead.", "no weight on bent wrists. Forearms, the wall or straight grips instead.", "no push-ups on flat hands, and lighter weights."),
    Elbow('e', "Elbow", 6, "no pushing, pulling, curling or heavy grips. Legs and core instead.", "no curls, pull-ups or heavy grips. Bands and light presses instead.", "no dips or pull-ups, and lighter weights for your arms."),
    Pressure('p', "High blood pressure", -1, "no straining holds, no head-down poses and never holding the breath. Breathe out with the effort."),
    Heart('h', "Heart problem", -1, "easy to medium effort and long rests. Get your doctor's yes before you start."),
    Asthma('a', "Asthma", -1, "a longer warm-up and no all-out bursts. Keep your inhaler near."),
    Diabetes('d', "Diabetes", -1, "keep something sweet near, check your sugar before and after, and look after your feet."),
    Dizzy('z', "Dizziness", -1, "no spins, nothing head-down, and balance only next to a wall."),
    Floor('f', "Getting up from the floor is hard", -1, "everything is done standing or on a chair."),
    Surgery('u', "Operation in the last 6 months", -1, "everything stays gentle. Get your surgeon's or physio's yes before you start.");

    fun note(h: Hurt) = notes.getOrElse(h.ordinal) { notes[0] }
    /** "Knee, often sore", "Asthma". */
    fun say(h: Hurt) = if (joint < 0) label else "$label, ${h.word}"
    companion object {
        val joints = entries.filter { it.joint >= 0 }; val health = entries.filter { it.joint < 0 }
        /** "k3p" is an injured knee and high blood pressure. A joint without a number comes from before the app asked how bad it is, and counts as sore. */
        fun read(s: String): Map<Care, Hurt> { val m = LinkedHashMap<Care, Hurt>(); s.forEachIndexed { i, x -> entries.firstOrNull { it.code == x }?.let { c -> m[c] = Hurt.entries.firstOrNull { it.code == s.getOrNull(i + 1) } ?: Hurt.Sore } }; return m }
        fun write(l: Map<Care, Hurt>) = entries.filter { it in l }.joinToString("") { if (it.joint < 0) "${it.code}" else "${it.code}${l.getValue(it).code}" }
        fun say(l: Map<Care, Hurt>) = l.entries.sortedBy { it.key.ordinal }.joinToString(", ") { it.key.say(it.value) }
    }
}

/** What somebody wants more of. */
enum class Focus(val code: Char, val label: String) {
    Belly('B', "Belly"), Arms('A', "Arms and shoulders"), Legs('L', "Legs and hips"), Posture('P', "Back and posture"), Flex('F', "Flexibility"), Balance('O', "Balance"), Calm('C', "Stress and sleep"), Stamina('S', "Stamina");
    companion object { fun read(s: String) = s.mapNotNull { c -> entries.firstOrNull { it.code == c } }.toSet(); fun write(l: Set<Focus>) = entries.filter { it in l }.joinToString("") { it.code.toString() } }
}

/** What somebody never wants to see, and the exercises that go with it. */
enum class Leave(val code: Char, val label: String, ids: String) {
    Run('R', "Running and skipping", "treadrun highknees rope"), Burpee('B', "Burpees", "burpee"), Push('P', "Push-ups", "pushup kneepush inclpush widepush declpush dand slowpush diamond pike y.lowplank"), Plank('K', "Planks", "plank sideplank wallplank planktap climber y.plank y.sideplank y.lowplank"),
    Squat('S', "Squats", "squat baithak jumpsquat pistol dbsquat goblet bbsquat frontsquat bandsquat wallsit y.utkata y.goddess y.garland"), Lunge('L', "Lunges", "splitsquat revlunge sidelunge walklunge dblunge bulgarian kblunge bblunge worldstretch y.vira1 y.vira2 y.anjaney y.angle"), Crunch('C', "Sit-ups", "crunch legraise hollow hangraise cabcrunch bicycle twist dbtwist y.boat y.legs"),
    Down('D', "Head-down poses", "pike wallhold downdog y.parvata y.sarvanga y.hala y.wide y.crow");
    val ids: Set<String> = ids.split(' ').toSet()
    companion object { /** The ones that make a difference in [m]. */ fun of(m: Mode) = when (m) { Mode.Gym -> entries - Down; Mode.Yoga -> listOf(Plank, Squat, Lunge, Crunch, Down); Mode.Dance -> emptyList() } }
}

/**
 * The answers that sharpen a plan, each as the place in its list of choices. A question somebody skipped is -1, and the plan then goes by age, weight and experience. [asked] is set once the questions were gone through.
 */
@Immutable
data class Told(val push: Int = -1, val hold: Int = -1, val legs: Int = -1, val wind: Int = -1, val bend: Int = -1, val steady: Int = -1, val sleep: Int = -1, val drive: Int = -1, val time: Int = -1, val quiet: Boolean = false, val leave: Set<Leave> = emptySet(), val asked: Boolean = false) {
    private val all get() = listOf('p' to push, 'h' to hold, 'l' to legs, 'w' to wind, 'b' to bend, 'y' to steady, 's' to sleep, 'd' to drive, 't' to time)
    private fun text(only: String, l: Set<Leave>) = (all.filter { it.second >= 0 && it.first in only }.map { "${it.first}${it.second}" } + listOfNotNull(if (quiet && 'q' in only) "q" else null, if (l.isEmpty()) null else "-" + l.sortedBy { it.ordinal }.joinToString("") { "${it.code}" })).joinToString(".")
    fun write() = text("phlwbysdtq", leave) + if (asked) "!" else ""
    /** Only what matters to a plan of [m], so an answer about yoga does not make a gym plan look out of date. */
    fun sign(m: Mode) = text(when (m) { Mode.Gym -> "phlwsdtq"; Mode.Yoga -> "byt"; Mode.Dance -> "wdq" }, leave.filter { it in Leave.of(m) }.toSet())
    companion object {
        val PUSH = listOf("None yet", "1 to 5", "6 to 15", "More than 15"); val HOLD = listOf("Not 20 seconds", "20 to 45 seconds", "Up to 90 seconds", "Longer"); val LEGS = listOf("Fewer than 10", "10 to 20", "More than 20")
        val WIND = listOf("I need a break", "I am out of breath", "It is easy"); val BEND = listOf("My knees", "My shins", "My toes"); val STEADY = listOf("A few seconds", "Half a minute", "A minute")
        val SLEEP = listOf("Badly", "So-so", "Well"); val DRIVE = listOf("Easy to keep up", "Balanced", "Push me"); val TIME = listOf("Morning", "Midday", "Evening", "It varies")
        /** When to remind somebody who trains at that time, in minutes of the day. */
        val AT = listOf(7 * 60, 12 * 60 + 30, 18 * 60 + 30, 18 * 60)
        fun read(s: String): Told { var t = Told(asked = s.endsWith("!")); s.removeSuffix("!").split('.').filter { it.isNotEmpty() }.forEach { x -> val v = x.drop(1).toIntOrNull()?.takeIf { it in 0..3 } ?: -1
            t = when (x[0]) { 'p' -> t.copy(push = v); 'h' -> t.copy(hold = v); 'l' -> t.copy(legs = min(v, 2)); 'w' -> t.copy(wind = min(v, 2)); 'b' -> t.copy(bend = min(v, 2)); 'y' -> t.copy(steady = min(v, 2)); 's' -> t.copy(sleep = min(v, 2)); 'd' -> t.copy(drive = min(v, 2)); 't' -> t.copy(time = v); 'q' -> t.copy(quiet = true)
                '-' -> t.copy(leave = x.drop(1).mapNotNull { c -> Leave.entries.firstOrNull { it.code == c } }.toSet()); else -> t } }; return t }
    }
}

/**
 * One body and how used to training it is ([level] 1 to 3). Everything a plan needs to know follows from it.
 * The sources: ACSM's guidelines for exercise testing and prescription, the WHO's activity guidelines, the cautions in the Ministry of Ayush's Common Yoga Protocol, and BMI cut-offs for Asian bodies.
 */
@Immutable
class Fit(val age: Int, val male: Boolean, val cm: Float, val kg: Float, val active: Active = Active.Light, val goal: Goal = Goal.Keep, val cares: Map<Care, Hurt> = emptyMap(), val focus: Set<Focus> = emptySet(), val level: Int = 1, val told: Told = Told(), /** A pregnancy or the time after a birth: [Gentle] knows what that rules out. */ val carry: Carry? = null) {
    val bmi = Bmi.of(kg, cm)
    private fun has(vararg c: Care) = c.any { it in cares }
    private val out = Gentle.out(carry)
    /** Carrying a baby, or healing from its birth. */
    val tender = out.isNotEmpty()
    /** The joints that hurt. */
    private val joints = cares.filterKeys { it.joint >= 0 }
    /** Muscle weighs too: for somebody who trains hard the line is higher. */
    val heavy = bmi >= if (level == 3 || active == Active.High) 34f else 30f
    val chair = has(Care.Floor) || age >= 80 || bmi >= 40f
    val old = age >= 60
    /** Needs the easier exercises that would bore others. */
    val gentle = tender || age >= 65 || heavy || chair || cares.any { (c, h) -> if (c.joint < 0) c != Care.Diabetes && c != Care.Asthma else h != Hurt.Old }

    /** Whether landing from a jump is a good idea. An injury anywhere feels it. */
    private val lands = !tender && Hurt.Now !in joints.values && !has(Care.Knee, Care.Hip, Care.Ankle, Care.Back, Care.Neck, Care.Heart, Care.Pressure, Care.Dizzy, Care.Floor, Care.Surgery) && !heavy && (level > 1 || bmi < 27.5f) && age < listOf(50, 58, 65)[level - 1]
    val jumps = lands && !told.quiet
    /** Getting down to the floor and up again is a job for the legs: with one of them injured there are poses on a chair too. */
    private val sits = joints.any { (c, h) -> h == Hurt.Now && c in LOWER }
    /** Everything this body stays away from besides what its joints cannot carry, as the codes exercises are marked with: conditions, then j jumps, q loud on the floor, o risky past sixty, v hard with a lot of weight, y not for the young. */
    val not: Set<Char> = buildSet { cares.keys.forEach { if (it.joint < 0) add(it.code) }; if (!jumps) add('j'); if (told.quiet) add('q'); if (old && level < 3 || age >= 75) add('o'); if (heavy) add('v'); if (age < 16) add('y'); if (chair) add('f') }
    /** How much [e] may ask of a joint that hurts. Dancing puts no load on arms: one that hurts can rest on the hip, so only reaching up is out. */
    private fun room(c: Care, e: Ex) = joints.getValue(c).room.let { if (e.mode == Mode.Dance && c in UPPER) max(1, it) else it }
    /** The joint [e] asks too much of, or null. */
    fun hurts(e: Ex): Care? = joints.keys.firstOrNull { e.load(it) > room(it, e) }
    fun ok(e: Ex) = hurts(e) == null && e.id !in out && e.avoid.none { it in not } && told.leave.none { e.id in it.ids } && (!e.chair || chair || sits || e.id == "y.chair")
    /** How much [e] asks of joints with an old injury. It is allowed, but the gentler of two exercises is the better one. */
    fun strain(e: Ex) = joints.entries.sumOf { (c, h) -> if (h == Hurt.Old) e.load(c) else 0 }
    /** Why [e] is not in the plan, for somebody who picks it by hand. */
    fun against(e: Ex): String? { if (carry != null && e.id in out) return Gentle.against(e.id, carry); hurts(e)?.let { c -> val n = c.label.lowercase(); return when (cares.getValue(c)) { Hurt.Now -> "Loads your $n, and that is injured."; Hurt.Sore -> "Too much for a sore $n."; Hurt.Old -> "Hard on your $n, with the old injury." } }
        e.avoid.firstOrNull { it in not }?.let { c -> return Care.entries.firstOrNull { it.code == c }?.let { "Not a good match for: ${it.label.replaceFirstChar { x -> x.lowercase() }}." } ?: when (c) { 'j' -> if (lands) "It has jumps in it, and you asked for a quiet plan." else "It has jumps in it. A version without them suits you better for now."; 'q' -> "It is loud on the floor, and you asked for a quiet plan."; 'o' -> "A fall risk past sixty unless you do it often."; 'v' -> "Hard on the joints at your weight. Leave it for later."; else -> "Better after sixteen." } }
        return told.leave.firstOrNull { e.id in it.ids }?.let { "You asked to leave out ${it.label.lowercase()}." } }
    /** Why a mode has to wait altogether, or null. */
    fun wait(m: Mode): String? { Gentle.wait(carry, m)?.let { return it }; val legs = joints.filter { it.value == Hurt.Now && it.key in LOWER }.keys
        if (m == Mode.Dance && legs.isNotEmpty()) return "Dancing has to wait until your ${legs.joinToString(" and ") { it.label.lowercase() }} has healed. Gym and Yoga work around it."
        return if (m == Mode.Gym && Moves.gym.count { it.free && ok(it) } < 5) "With this much hurting, training has to wait. Ask your doctor or physio what you may do. The breathing and rest in Yoga are always fine." else null }

    /** The hardest level this body should try at all, however used to training it is. */
    private val ceiling = when { age >= 75 || has(Care.Surgery) || tender && !carry!!.pregnant -> 1; age >= 65 || heavy || tender || has(Care.Heart, Care.Pressure, Care.Dizzy) -> 2; else -> 3 }
    /** The hardest level an exercise may have. */
    val top = min(level, ceiling)
    /** What the quick check said about this kind of exercise, as a level. Null when that was skipped. */
    private fun checked(e: Ex): Int? = when { e.mode == Mode.Yoga -> if (e.part == Part.Steady) told.steady else if ('F' in e.serves) told.bend else -1; e.mode == Mode.Dance -> -1; e.part == Part.Cardio -> told.wind; e.part.group == "Core" -> if (told.hold < 0) -1 else max(0, told.hold - 1)
        !e.free -> -1; e.part.group in ARMS -> if (told.push < 0) -1 else max(0, told.push - 1); e.part.lower -> told.legs; else -> -1 }.takeIf { it >= 0 }?.let { min(it + 1, ceiling) }
    /** The hardest level for one exercise: by the check, or else a guess. Pushing your own weight with the arms is harder for most women, past fifty-five and with more weight. */
    fun cap(e: Ex) = if (told.push == 0 && e.id in NOT_YET || told.legs == 0 && e.id in NO_SQUAT || told.steady == 0 && e.id == "y.tree") 0 else checked(e) ?: if (level < 3 && e.free && e.part.group in ARMS && (!male || age >= 55 || bmi >= 27.5f)) max(1, top - 1) else top
    /** The level somebody is at for one exercise, which decides how many reps to begin with. */
    fun able(e: Ex) = checked(e) ?: level
    /** Seconds for the first planks, when the check said something about it. */
    val holds = listOf(15, 25, 40, 60).getOrNull(told.hold)

    /** Rest between sets, in percent of the usual. */
    val rest = (100 + (if (age >= 65) 30 else if (age >= 50) 15 else 0) + (if (heavy) 15 else 0) + (if (has(Care.Heart, Care.Asthma, Care.Pressure, Care.Surgery)) 20 else 0) + (if (told.wind == 0) 15 else 0) + (if (told.sleep == 0) 10 else 0) + (if (tender) 20 else 0) + when (told.drive) { 0 -> 15; 2 -> -15; else -> 0 }).coerceIn(80, 160)
    /** Minutes to warm up. */
    val warm = min(10, (when { age >= 65 -> 8; age >= 55 -> 7; age >= 45 -> 5; else -> 4 }) + (if (has(Care.Heart, Care.Asthma)) 3 else 0) + (if (tender) 2 else 0) + if (told.time == 0) 2 else 0)
    /** Medium weights and at least ten reps instead of few heavy ones. */
    val light = tender || age < 18 || age >= 65 && level < 3 || has(Care.Pressure, Care.Heart, Care.Back, Care.Surgery)
    /** Weights are lighter for everything a joint that hurts has a part in. */
    fun ease(e: Ex) = joints.minOfOrNull { (c, h) -> if (e.load(c) == 0) 1f else if (h == Hurt.Old) .8f else .65f } ?: 1f
    /** How fast Dance goes, in percent of the song's full speed. */
    val tempo = ((listOf(84, 92, 100)[level - 1]) - (when { age >= 70 -> 16; age >= 60 -> 10; age >= 50 -> 5; else -> 0 }) - (if (heavy) 6 else 0) - (if (has(Care.Heart, Care.Pressure, Care.Asthma, Care.Dizzy, Care.Knee, Care.Hip, Care.Ankle, Care.Surgery)) 6 else 0) - (if (told.wind == 0) 6 else 0) - (if (tender) 8 else 0) + if (told.drive == 2) 4 else 0).coerceAtLeast(60)
    /** How fast Yoga moves from pose to pose, in percent. */
    val flow = ((listOf(82, 92, 100)[level - 1]) - (when { age >= 65 -> 14; age >= 50 -> 6; else -> 0 }) - (if (heavy) 6 else 0) - if (chair || tender || has(Care.Dizzy, Care.Surgery)) 6 else 0).coerceAtLeast(60)
    /** How long a pose is held, in percent. */
    val hold = (listOf(75, 100, 130)[level - 1] * (if (age >= 65) .8f else 1f) * if (tender || has(Care.Pressure, Care.Heart, Care.Surgery)) .75f else 1f).roundToInt()
    /** Seconds to breathe in and out. Longer out than in is what calms. */
    val breath: Pair<Int, Int> = when { age >= 70 || has(Care.Asthma) -> 3 to 5; level == 1 -> 3 to 4; level == 2 -> 4 to 6; else -> 5 to 7 }

    /** Heartbeats a minute to aim for (208 less 0.7 for each year). Medicine for the heart or blood pressure and a pregnancy make the number wrong, so then there is none. */
    val beats: IntRange? = if (tender || has(Care.Heart, Care.Pressure, Care.Surgery)) null else (208 - .7f * age).let { m -> val (a, b) = listOf(.55f to .7f, .6f to .78f, .65f to .85f)[min(level, max(1, top)) - 1]; ((m * a / 5).roundToInt() * 5)..((m * b / 5).roundToInt() * 5) }
    val effort get() = beats?.let { "Aim for ${it.first} to ${it.last} heartbeats a minute: you can talk, but not sing." } ?: "Go by feel: you should always be able to talk."

    // ── what to begin with ──
    val aims: Map<Mode, Aim> get() = mapOf(
        Mode.Gym to when { tender -> Aim.Fit; bmi < 18.5f || goal == Goal.Gain -> Aim.Muscle; goal == Goal.Lose || bmi >= 27.5f -> Aim.Lean; else -> Aim.Fit },
        Mode.Yoga to when { Focus.Calm in focus || told.sleep == 0 -> Aim.Calm; tender -> Aim.Whole; Focus.Flex in focus -> Aim.Bend; Focus.Belly in focus || Focus.Balance in focus -> Aim.Power; else -> Aim.Whole },
        Mode.Dance to when { gentle || age >= 60 -> Aim.Easy; goal == Goal.Lose || bmi >= 25f -> Aim.Burn; else -> Aim.Joy })
    /** Whether a goal suits this body now. */
    fun suits(a: Aim) = !tender || Gentle.aim(a) == a
    /** Days and minutes to suggest: small when the days are spent sitting, because the plan that gets done is the one that works. */
    fun start(m: Mode): Pair<Int, Int> { val few = active == Active.Low || gentle; return when (m) { Mode.Gym -> 0b0010101 to if (few) 30 else 45; Mode.Yoga -> (if (few) 0b0010101 else 0b0011111) to if (few) 20 else 30; Mode.Dance -> (if (few) 0b0010010 else 0b0101010) to if (few) 20 else 30 } }

    /** What was done with all of it, in words: an icon and a sentence each. What hurts comes first. */
    fun why(m: Mode): List<Pair<String, String>> { val l = ArrayList<Pair<String, String>>(); val b = "%.1f".format(java.util.Locale.ENGLISH, bmi); val who = if (male) "man" else "woman"; if (carry != null && tender) l += Gentle.why(carry)
        cares.entries.sortedBy { it.key.ordinal }.forEach { (c, h) -> l += "warn" to "${c.say(h)}: " + if (m == Mode.Dance && c in UPPER) "no reaching up. Let that arm rest on your hip whenever you like." else c.note(h) }
        when { age < 18 -> l += "user" to "You are $age and still growing: light to medium weights, ten reps or more, and nothing to the limit."
            age >= 65 -> l += "user" to "At $age: balance in every session, ${if (m == Mode.Gym) "$warm minutes to warm up, longer rests" else "a longer, slower start"}, and nothing with a high risk of a fall."
            age >= 45 -> l += "user" to "At $age joints like a longer start${if (m == Mode.Gym) ": $warm minutes to warm up" + (if (rest > 100) ", and rests ${rest - 100}% longer" else "") else ", so more of the time goes into warming up"}."
            cares.isEmpty() && !tender -> l += "user" to "At $age there is nothing to hold back for: the pace follows your experience." }
        when { tender -> {}; heavy -> l += "scale" to "BMI $b: no jumping, and nothing where your arms or one knee carry all of you. It opens up as the number comes down."
            !lands && bmi >= 27.5f && level == 1 -> l += "scale" to "BMI $b: no jumps for the first months, to give knees and ankles time."
            bmi < 18.5f -> l += "scale" to "BMI $b is underweight: building strength comes before burning calories. Eat enough around it."
            bmi >= 23f -> l += "scale" to "BMI $b: the parts that keep the heart working are a little longer." }
        val can = when (m) { Mode.Gym -> listOf(listOf("pressing starts at the wall or with raised hands", "push-ups start on your knees", "push-ups from the floor, a few at a time", "the harder push-ups are in").getOrNull(told.push).takeIf { !has(Care.Shoulder, Care.Wrist, Care.Elbow) && Leave.Push !in told.leave }, holds?.let { if (it == 60) "planks from a minute" else "planks from $it seconds" }.takeIf { Leave.Plank !in told.leave }, listOf("chair stands before squats", null, "harder leg work").getOrNull(told.legs).takeIf { !has(Care.Knee, Care.Hip, Care.Ankle) }, listOf("longer rests until stairs feel easier", null, "harder cardio").getOrNull(told.wind))
            Mode.Yoga -> listOf(listOf("soft knees in every fold", null, "deeper folds").getOrNull(told.bend), listOf("balance next to a wall", null, "harder balances").getOrNull(told.steady)); Mode.Dance -> listOf(listOf("slower songs until stairs feel easier", null, null).getOrNull(told.wind)) }.filterNotNull()
        if (can.isNotEmpty()) l += "check" to "Going by what you can do now: ${can.joinToString(", ")}."
        if (m == Mode.Gym) l += "dumbbell" to "Starting weights are worked out for a $who of $age and ${kg.roundToInt()} kg, on the light side. They rise as you do."
        if (!male && age >= 45 && m != Mode.Dance) l += "shield" to "After 45 bones need load: standing and weight-bearing work is always in."
        if (active == Active.Low) l += "clock" to "Your days are mostly spent sitting, so ${when (m) { Mode.Gym -> "hips, glutes and upper back get their share"; Mode.Yoga -> "hips, chest and upper back are opened first"; else -> "the songs start slower than they could" }}."
        if (m == Mode.Dance) l += "heart" to effort + " Speed: $tempo%."
        if (m == Mode.Yoga) l += "wind" to "Breathe in for ${breath.first} and out for ${breath.second} seconds. Holds are ${if (hold < 100) "shorter" else if (hold > 100) "longer" else "medium"}."
        if (m == Mode.Gym && told.drive == 2) l += "bolt" to "You want to be pushed: shorter rests, so more sets fit in."; if (m == Mode.Gym && told.drive == 0) l += "calm" to "Easy to keep up: longer rests, and you always stop with something left."
        if (m == Mode.Gym && told.sleep == 0) l += "moon" to "You sleep badly right now: a little less work, so you recover from it."; if (told.time == 0 && m != Mode.Dance) l += "sunrise" to "Mornings: a longer start for a stiff body."
        if (told.quiet && m != Mode.Yoga) l += "home" to "Quiet: no jumps, for whoever lives below you."
        told.leave.filter { it in Leave.of(m) }.let { x -> if (x.isNotEmpty()) l += "x" to "Left out, as you asked: ${x.sortedBy { it.ordinal }.joinToString(", ") { it.label.lowercase() }}." }
        if (focus.isNotEmpty()) l += "target" to "More for: ${focus.sortedBy { it.ordinal }.joinToString(", ") { it.label.lowercase() }}." + if (Focus.Belly in focus) " It makes the belly firm; the fat on it goes with the rest of you, mostly through food." else ""
        return l }

    // ── has the person changed since the plan was made? ──
    private val ageBand get() = listOf(16, 18, 45, 50, 55, 60, 65, 70, 75, 80).count { age >= it }
    private val bmiBand get() = listOf(18.5f, 27.5f, 30f, 34f, 40f).count { bmi >= it }
    /** The parts of a person a plan of [m] depends on. A few kilos up or down change nothing until they cross a line. A pregnancy is not among them: plans are synced, and that is hers alone (see Train.suit). */
    fun sign(m: Mode) = listOf("$ageBand", if (male) "m" else "f", "$bmiBand", "${active.ordinal}", "-" + Care.write(cares), "-" + Focus.write(focus), "-" + told.sign(m)).joinToString(" ")
    /** What is different from the person a plan of [m] with [old] on it was made for, or null. */
    fun changed(old: String, m: Mode): String? { val now = sign(m); if (old == now) return null; val o = old.split(' '); val n = now.split(' ')
        return when { o.size < 6 -> "This plan does not know your age, weight and health yet."; o[4] != n[4] -> "Your health notes changed."; o.size == 6 -> NEW; o[2] != n[2] -> "Your weight moved into another range."; o[0] != n[0] -> "You are $age now, and a few things change with that."; o[5] != n[5] -> "You want to work on other things now."; o[6] != n[6] -> "You answered some questions anew."; else -> "Your profile changed." } }

    companion object {
        /** For plans from before the questions. */
        const val NEW = "There are new questions that make a plan fit better."
        private val ARMS = setOf("Chest", "Shoulders", "Arms", "Back")
        /** Too much for somebody who cannot do a push-up yet, or ten squats. */
        private val NOT_YET = setOf("kneepush", "slowpush", "planktap", "pike", "chairdip"); private val NO_SQUAT = setOf("squat", "splitsquat", "revlunge")
        private val LOWER = setOf(Care.Knee, Care.Hip, Care.Ankle); private val UPPER = setOf(Care.Shoulder, Care.Elbow, Care.Wrist)
        fun of(p: Profile, kg: Float?, level: Int, year: Int, carry: Carry? = null) = Fit((year - p.born).coerceIn(8, 100), p.male, p.cm, kg ?: (22f * (p.cm / 100) * (p.cm / 100)), p.active, p.goal, p.cares, p.focus, level, p.told, carry)
    }
}

/** Weights to begin with, for exercises never done before: a share of the body's weight for a beginner, then sex, age and experience. Meant to be too light rather than too heavy. */
object Starter {
    /** Shares for a man who is new to it: one dumbbell, a barbell with its plates, a cable or machine. */
    private val SHARE: Map<Part, Triple<Float, Float, Float>> = mapOf(
        Part.Press to Triple(.15f, .5f, .35f), Part.Fly to Triple(.07f, 0f, .22f), Part.Shoulder to Triple(.1f, .3f, .22f), Part.Side to Triple(.05f, 0f, .05f), Part.Rear to Triple(.05f, 0f, .14f),
        Part.Row to Triple(.17f, .38f, .38f), Part.Pull to Triple(.14f, 0f, .38f), Part.Biceps to Triple(.09f, .22f, .18f), Part.Triceps to Triple(.08f, .22f, .18f),
        Part.Squat to Triple(.15f, .55f, .9f), Part.Hinge to Triple(.17f, .55f, .3f), Part.Lunge to Triple(.1f, .32f, 0f), Part.Glute to Triple(.22f, .6f, .09f), Part.Ham to Triple(0f, 0f, .24f), Part.Quad to Triple(0f, 0f, .28f), Part.Calf to Triple(.15f, .5f, .5f),
        Part.Core to Triple(0f, 0f, .22f), Part.Twist to Triple(.12f, 0f, .1f))
    private val HALF = mapOf("dbext" to 1.3f, "goblet" to 1.2f, "frontsquat" to .75f, "deadlift" to 1.2f, "farmer" to 1.7f, "dbtwist" to .6f, "kick" to .6f, "skull" to .8f, "closeb" to 1.7f, "inclcurl" to .8f, "arnold" to .85f, "strpull" to .5f, "kbdeadlift" to 1.5f, "dbpullover" to .8f, "swing" to .9f)

    fun kg(e: Ex, gear: Set<Gear>, f: Fit, aim: Aim): Float { val s = SHARE[e.part] ?: return 0f; val u = e.uses(gear); val bar = 'B' in u; val hand = 'D' in u || 'K' in u; val base = if (bar) s.second else if (hand) s.first else if ('C' in u || 'M' in u) s.third else return 0f; if (base == 0f) return 0f
        // Fat lifts nothing: past a BMI of 23 only a quarter of the extra weight counts.
        val fine = 23f * (f.cm / 100) * (f.cm / 100); val body = if (f.kg > fine) fine + (f.kg - fine) * .25f else f.kg
        val sex = if (f.male) 1f else if (e.part.lower) .74f else .56f; val years = when { f.age < 16 -> .55f; f.age < 18 -> .75f; f.age > 40 -> max(.5f, 1f - (f.age - 40) * .009f); else -> 1f }
        val x = body * base * sex * years * listOf(.75f, 1f, 1.35f)[f.level - 1] * (HALF[e.id] ?: 1f) * (if (f.light) .85f else 1f) * f.ease(e) * when (aim) { Aim.Strong -> 1.12f; Aim.Lean -> .92f; else -> 1f }
        return if (bar) max(if (f.male) 20f else 15f, (x / 2.5f).toInt() * 2.5f) else if (hand) (if (x < 10) max(1f, x.toInt().toFloat()) else (x / 2).toInt() * 2f) else max(5f, (x / 2.5f).toInt() * 2.5f) }
}
