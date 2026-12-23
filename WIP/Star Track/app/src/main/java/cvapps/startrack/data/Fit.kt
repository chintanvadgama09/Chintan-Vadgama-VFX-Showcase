package cvapps.startrack.data

import androidx.compose.runtime.Immutable
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Who a plan is for. Age, sex, height, weight, daily life, health and wishes go in; limits, rests, tempo, holds, starting weights and the reasons for them come out.
// Gym, Yoga and Dance all ask this one class, so a new rule holds everywhere. No Android in here.

/** The kinds of training. One is followed at a time, the others wait. */
enum class Mode(val label: String, val icon: String, val thing: String, val sub: String) {
    Gym("Gym", "dumbbell", "exercise", "Strength with what you own, or with nothing"), Yoga("Yoga", "calm", "pose", "Poses, breathing and rest, guided by voice"), Dance("Dance", "music", "step", "Bollywood, Bhangra, Garba and Latin, to a beat")
}

/** What somebody lives with. [code] is how exercises name what they are not for, and [note] is what the plan does about it. */
enum class Care(val code: Char, val label: String, val note: String) {
    Knee('k', "Knee pain", "No jumps, lunges or deep bends. Standing up from a chair and hip work instead."),
    Back('b', "Back pain", "No heavy bending, sit-ups or deep forward folds. The core is trained with the spine kept still."),
    Neck('n', "Neck pain", "Nothing rests on your neck, and no dropping the head back."),
    Shoulder('s', "Shoulder pain", "Nothing heavy overhead, no dips and no hanging."),
    Wrist('w', "Wrist pain", "No weight on bent wrists. Forearms or the wall instead."),
    Pressure('p', "High blood pressure", "No straining holds, no head-down poses and never holding the breath. Breathe out with the effort."),
    Heart('h', "Heart problem", "Easy to medium effort and long rests. Get your doctor's yes before you start."),
    Asthma('a', "Asthma", "A longer warm-up and no all-out bursts. Keep your inhaler near."),
    Diabetes('d', "Diabetes", "Keep something sweet near, check your sugar before and after, and look after your feet."),
    Dizzy('z', "Dizziness", "No spins, nothing head-down, and balance only next to a wall."),
    Floor('f', "Getting up from the floor is hard", "Everything is done standing or on a chair.");
    companion object { fun read(s: String) = s.mapNotNull { c -> entries.firstOrNull { it.code == c } }.toSet(); fun write(l: Set<Care>) = entries.filter { it in l }.joinToString("") { it.code.toString() } }
}

/** What somebody wants more of. */
enum class Focus(val code: Char, val label: String) {
    Belly('B', "Belly"), Arms('A', "Arms and shoulders"), Legs('L', "Legs and hips"), Posture('P', "Back and posture"), Flex('F', "Flexibility"), Balance('O', "Balance"), Calm('C', "Stress and sleep"), Stamina('S', "Stamina");
    companion object { fun read(s: String) = s.mapNotNull { c -> entries.firstOrNull { it.code == c } }.toSet(); fun write(l: Set<Focus>) = entries.filter { it in l }.joinToString("") { it.code.toString() } }
}

/**
 * One body and how used to training it is ([level] 1 to 3). Everything a plan needs to know follows from it.
 * The sources: ACSM's guidelines for exercise testing and prescription, the WHO's activity guidelines, the cautions in the Ministry of Ayush's Common Yoga Protocol, and BMI cut-offs for Asian bodies.
 */
@Immutable
class Fit(val age: Int, val male: Boolean, val cm: Float, val kg: Float, val active: Active = Active.Light, val goal: Goal = Goal.Keep, val cares: Set<Care> = emptySet(), val focus: Set<Focus> = emptySet(), val level: Int = 1) {
    val bmi = Bmi.of(kg, cm)
    private fun has(vararg c: Care) = c.any { it in cares }
    /** Muscle weighs too: for somebody who trains hard the line is higher. */
    val heavy = bmi >= if (level == 3 || active == Active.High) 34f else 30f
    val chair = has(Care.Floor) || age >= 80 || bmi >= 40f
    val old = age >= 60
    /** Needs the easier exercises that would bore others. */
    val gentle = age >= 65 || heavy || chair || cares.any { it != Care.Diabetes && it != Care.Asthma }

    /** Whether landing from a jump is a good idea. */
    val jumps = !has(Care.Knee, Care.Back, Care.Heart, Care.Pressure, Care.Dizzy, Care.Floor) && !heavy && (level > 1 || bmi < 27.5f) && age < listOf(50, 58, 65)[level - 1]
    /** Everything this body stays away from, as the codes exercises are marked with: health, then j jumps, o risky past sixty, v hard with a lot of weight, y not for the young. */
    val not: Set<Char> = buildSet { cares.forEach { add(it.code) }; if (!jumps) add('j'); if (old && level < 3 || age >= 75) add('o'); if (heavy) add('v'); if (age < 16) add('y'); if (chair) add('f') }
    fun ok(e: Ex) = e.avoid.none { it in not } && (e.chair == chair || !e.chair)
    /** Why [e] is not in the plan, for somebody who picks it by hand. */
    fun against(e: Ex): String? = e.avoid.firstOrNull { it in not }?.let { c -> Care.entries.firstOrNull { it.code == c }?.let { "Not a good match for: ${it.label.replaceFirstChar { x -> x.lowercase() }}." } ?: when (c) { 'j' -> "It has jumps in it. A version without them suits you better for now."; 'o' -> "A fall risk past sixty unless you do it often."; 'v' -> "Hard on the joints at your weight. Leave it for later."; else -> "Better after sixteen." } }

    /** The hardest level an exercise may have. */
    val top = when { age >= 75 -> 1; age >= 65 || heavy || has(Care.Heart, Care.Pressure, Care.Dizzy) -> min(level, 2); else -> level }
    /** The same for one exercise: pushing your own weight with the arms is harder for most women, past fifty-five and with more weight. */
    fun cap(e: Ex) = if (level < 3 && e.free && e.part.group in ARMS && (!male || age >= 55 || bmi >= 27.5f)) max(1, top - 1) else top

    /** Rest between sets, in percent of the usual. */
    val rest = (100 + (if (age >= 65) 30 else if (age >= 50) 15 else 0) + (if (heavy) 15 else 0) + if (has(Care.Heart, Care.Asthma, Care.Pressure)) 20 else 0).coerceAtMost(160)
    /** Minutes to warm up. */
    val warm = min(10, (when { age >= 65 -> 8; age >= 55 -> 7; age >= 45 -> 5; else -> 4 }) + if (has(Care.Heart, Care.Asthma)) 3 else 0)
    /** Medium weights and at least ten reps instead of few heavy ones. */
    val light = age < 18 || age >= 65 && level < 3 || has(Care.Pressure, Care.Heart, Care.Back)
    /** How fast Dance goes, in percent of the song's full speed. */
    val tempo = ((listOf(84, 92, 100)[level - 1]) - (when { age >= 70 -> 16; age >= 60 -> 10; age >= 50 -> 5; else -> 0 }) - (if (heavy) 6 else 0) - if (has(Care.Heart, Care.Pressure, Care.Asthma, Care.Dizzy, Care.Knee)) 6 else 0).coerceAtLeast(60)
    /** How fast Yoga moves from pose to pose, in percent. */
    val flow = ((listOf(82, 92, 100)[level - 1]) - (when { age >= 65 -> 14; age >= 50 -> 6; else -> 0 }) - (if (heavy) 6 else 0) - if (chair || has(Care.Dizzy)) 6 else 0).coerceAtLeast(60)
    /** How long a pose is held, in percent. */
    val hold = (listOf(75, 100, 130)[level - 1] * (if (age >= 65) .8f else 1f) * if (has(Care.Pressure, Care.Heart)) .75f else 1f).roundToInt()
    /** Seconds to breathe in and out. Longer out than in is what calms. */
    val breath: Pair<Int, Int> = when { age >= 70 || has(Care.Asthma) -> 3 to 5; level == 1 -> 3 to 4; level == 2 -> 4 to 6; else -> 5 to 7 }

    /** Heartbeats a minute to aim for (208 less 0.7 for each year). Medicine for the heart or blood pressure makes the number wrong, so then there is none. */
    val beats: IntRange? = if (has(Care.Heart, Care.Pressure)) null else (208 - .7f * age).let { m -> val (a, b) = listOf(.55f to .7f, .6f to .78f, .65f to .85f)[min(level, max(1, top)) - 1]; ((m * a / 5).roundToInt() * 5)..((m * b / 5).roundToInt() * 5) }
    val effort get() = beats?.let { "Aim for ${it.first} to ${it.last} heartbeats a minute: you can talk, but not sing." } ?: "Go by feel: you should always be able to talk."

    // ── what to begin with ──
    val aims: Map<Mode, Aim> get() = mapOf(
        Mode.Gym to when { bmi < 18.5f || goal == Goal.Gain -> Aim.Muscle; goal == Goal.Lose || bmi >= 27.5f -> Aim.Lean; else -> Aim.Fit },
        Mode.Yoga to when { Focus.Calm in focus -> Aim.Calm; Focus.Flex in focus -> Aim.Bend; Focus.Belly in focus || Focus.Balance in focus -> Aim.Power; else -> Aim.Whole },
        Mode.Dance to when { gentle || age >= 60 -> Aim.Easy; goal == Goal.Lose || bmi >= 25f -> Aim.Burn; else -> Aim.Joy })
    /** Days and minutes to suggest: small when the days are spent sitting, because the plan that gets done is the one that works. */
    fun start(m: Mode): Pair<Int, Int> { val few = active == Active.Low || gentle; return when (m) { Mode.Gym -> 0b0010101 to if (few) 30 else 45; Mode.Yoga -> (if (few) 0b0010101 else 0b0011111) to if (few) 20 else 30; Mode.Dance -> (if (few) 0b0010010 else 0b0101010) to if (few) 20 else 30 } }

    /** What was done with all of it, in words: an icon and a sentence each. */
    fun why(m: Mode): List<Pair<String, String>> { val l = ArrayList<Pair<String, String>>(); val b = "%.1f".format(java.util.Locale.ENGLISH, bmi); val who = if (male) "man" else "woman"
        when { age < 18 -> l += "user" to "You are $age and still growing: light to medium weights, ten reps or more, and nothing to the limit."
            age >= 65 -> l += "user" to "At $age: balance in every session, ${if (m == Mode.Gym) "$warm minutes to warm up, longer rests" else "a longer, slower start"}, and nothing with a high risk of a fall."
            age >= 45 -> l += "user" to "At $age joints like a longer start${if (m == Mode.Gym) ": $warm minutes to warm up" + (if (rest > 100) ", and rests ${rest - 100}% longer" else "") else ", so more of the time goes into warming up"}."
            else -> l += "user" to "At $age there is nothing to hold back for: the pace follows your experience." }
        when { heavy -> l += "scale" to "BMI $b: no jumping, and nothing where your arms or one knee carry all of you. It opens up as the number comes down."
            !jumps && bmi >= 27.5f && level == 1 -> l += "scale" to "BMI $b: no jumps for the first months, to give knees and ankles time."
            bmi < 18.5f -> l += "scale" to "BMI $b is underweight: building strength comes before burning calories. Eat enough around it."
            bmi >= 23f -> l += "scale" to "BMI $b: the parts that keep the heart working are a little longer." }
        if (m == Mode.Gym) l += "dumbbell" to "Starting weights are worked out for a $who of $age and ${kg.roundToInt()} kg, on the light side. They rise as you do."
        if (!male && age >= 45 && m != Mode.Dance) l += "shield" to "After 45 bones need load: standing and weight-bearing work is always in."
        if (active == Active.Low) l += "clock" to "Your days are mostly spent sitting, so ${when (m) { Mode.Gym -> "hips, glutes and upper back get their share"; Mode.Yoga -> "hips, chest and upper back are opened first"; else -> "the songs start slower than they could" }}."
        if (m == Mode.Dance) l += "heart" to effort + " Speed: $tempo%."
        if (m == Mode.Yoga) l += "wind" to "Breathe in for ${breath.first} and out for ${breath.second} seconds. Holds are ${if (hold < 100) "shorter" else if (hold > 100) "longer" else "medium"}."
        cares.sortedBy { it.ordinal }.forEach { l += "warn" to "${it.label}: ${it.note.replaceFirstChar { c -> c.lowercase() }}" }
        if (focus.isNotEmpty()) l += "target" to "More for: ${focus.sortedBy { it.ordinal }.joinToString(", ") { it.label.lowercase() }}." + if (Focus.Belly in focus) " It makes the belly firm; the fat on it goes with the rest of you, mostly through food." else ""
        return l }

    // ── has the person changed since the plan was made? ──
    private val ageBand get() = listOf(16, 18, 45, 50, 55, 60, 65, 70, 75, 80).count { age >= it }
    private val bmiBand get() = listOf(18.5f, 27.5f, 30f, 34f, 40f).count { bmi >= it }
    /** The parts of a person a plan depends on. A few kilos up or down change nothing until they cross a line. */
    val sign get() = listOf("$ageBand", if (male) "m" else "f", "$bmiBand", "${active.ordinal}", "-" + Care.write(cares), "-" + Focus.write(focus)).joinToString(" ")
    /** What is different from the person a plan with [old] on it was made for, or null. */
    fun changed(old: String): String? { if (old == sign) return null; val o = old.split(' '); if (o.size != 6) return "This plan does not know your age, weight and health yet."; val n = sign.split(' ')
        return when { o[4] != n[4] -> "Your health notes changed."; o[2] != n[2] -> "Your weight moved into another range."; o[0] != n[0] -> "You are $age now, and a few things change with that."; o[5] != n[5] -> "You want to work on other things now."; else -> "Your profile changed." } }

    companion object {
        private val ARMS = setOf("Chest", "Shoulders", "Arms", "Back")
        fun of(p: Profile, kg: Float?, level: Int, year: Int) = Fit((year - p.born).coerceIn(8, 100), p.male, p.cm, kg ?: (22f * (p.cm / 100) * (p.cm / 100)), p.active, p.goal, p.cares, p.focus, level)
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
        val x = body * base * sex * years * listOf(.75f, 1f, 1.35f)[f.level - 1] * (HALF[e.id] ?: 1f) * (if (f.light) .85f else 1f) * when (aim) { Aim.Strong -> 1.12f; Aim.Lean -> .92f; else -> 1f }
        return if (bar) max(if (f.male) 20f else 15f, (x / 2.5f).toInt() * 2.5f) else if (hand) (if (x < 10) max(1f, x.toInt().toFloat()) else (x / 2).toInt() * 2f) else max(5f, (x / 2.5f).toInt() * 2.5f) }
}
