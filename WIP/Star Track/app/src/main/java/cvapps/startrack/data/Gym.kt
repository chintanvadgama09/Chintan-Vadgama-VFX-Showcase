package cvapps.startrack.data

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.util.Random
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Workouts of every mode: exercises, sessions, the plan and what happens when you skip one. The gym part is here too: what you own, the exercises that fit it and a session for each training day.
// Yoga.kt and Dance.kt bring their own exercises and sessions. No Android in here, so all of it is unit tested.

/** Things to train with. [code] is how the exercise list names them. Your own body is always there. */
enum class Gear(val code: Char, val label: String, val icon: String) {
    Dumbbells('D', "Dumbbells", "dumbbell"), Barbell('B', "Barbell", "barbell"), Bench('N', "Bench", "bench"), Kettlebell('K', "Kettlebell", "kettlebell"), Bands('R', "Bands", "band"),
    Bar('P', "Pull-up bar", "pullbar"), Dips('I', "Dip bars", "dipbars"), Cable('C', "Cables", "cable"), Machines('M', "Machines", "machine"), Treadmill('T', "Treadmill", "treadmill"),
    Bike('Y', "Exercise bike", "bike"), Cross('X', "Cross trainer", "cross"), Rope('J', "Skipping rope", "rope"), Wheel('W', "Ab wheel", "wheel");
    companion object {
        fun read(s: String) = s.mapNotNull { c -> entries.firstOrNull { it.code == c } }.toSet()
        fun write(g: Set<Gear>) = entries.filter { it in g }.joinToString("") { it.code.toString() }
    }
}

/** What an exercise trains. [big] ones move several joints: they come first and get the longer rests. */
enum class Part(val label: String, val group: String, val big: Boolean = false, val lower: Boolean = false, val met: Float = 5f, val mode: Mode = Mode.Gym) {
    Press("Chest", "Chest", true), Fly("Chest", "Chest"), Shoulder("Shoulders", "Shoulders", true), Side("Side shoulders", "Shoulders"), Rear("Rear shoulders", "Shoulders"),
    Row("Upper back", "Back", true), Pull("Lats", "Back", true), Biceps("Biceps", "Arms"), Triceps("Triceps", "Arms"),
    Squat("Thighs", "Legs", true, true), Hinge("Hamstrings, glutes", "Legs", true, true), Lunge("Thighs, glutes", "Legs", true, true), Glute("Glutes", "Legs", lower = true), Ham("Hamstrings", "Legs", lower = true), Quad("Front of thighs", "Legs", lower = true), Calf("Calves", "Legs", lower = true),
    Core("Abs", "Core", met = 3.8f), Twist("Sides of the core", "Core", met = 3.8f), Cardio("Heart and lungs", "Cardio", met = 7.5f), Poise("Balance", "Core", met = 2.5f), Stretch("Mobility", "Stretch", met = 2.5f), Own("Your own", "Yours"),
    // Energy for these comes from the 2024 Compendium of Physical Activities: yoga 2 to 4, dancing at home about 5.5, folk dances 5 and up.
    Loosen("Loosening", "Loosening", met = 2.3f, mode = Mode.Yoga), Sun("Sun salutation", "Sun salutation", met = 3.5f, mode = Mode.Yoga), Stand("Standing", "Standing", met = 3f, mode = Mode.Yoga), Steady("Balance", "Balance", met = 2.8f, mode = Mode.Yoga),
    Sit("Sitting", "Sitting", met = 2.3f, mode = Mode.Yoga), Turn("Twist", "Sitting", met = 2.3f, mode = Mode.Yoga), Prone("On the belly", "On the belly", met = 2.7f, mode = Mode.Yoga), Supine("On the back", "On the back", met = 2.3f, mode = Mode.Yoga),
    Invert("Upside down", "Upside down", met = 2.6f, mode = Mode.Yoga), Breath("Breathing", "Breathing", met = 2f, mode = Mode.Yoga), Rest("Rest", "Rest", met = 1.2f, mode = Mode.Yoga),
    Warm("Warm-up", "Warm-up", met = 4f, mode = Mode.Dance), Bolly("Bollywood", "Bollywood", met = 5.5f, mode = Mode.Dance), Bhangra("Bhangra", "Bhangra", met = 6.8f, mode = Mode.Dance), Garba("Garba and Dandiya", "Garba", met = 5.3f, mode = Mode.Dance), Latin("Latin and aerobic", "Latin", met = 5.5f, mode = Mode.Dance), Cool("Cool-down", "Cool-down", met = 2.5f, mode = Mode.Dance);
    companion object { fun groups(m: Mode) = entries.filter { it.mode == m && it != Own }.map { it.group }.distinct() }
}

/** One exercise. [needs] lists the ways to do it: any one set of equipment is enough. [unit] is r reps, e reps each side, s seconds, t seconds each side, m minutes, n rounds, c counts of the beat.
 * [aka] is the English name of a yoga pose or what a dance step is like, [hi] the name for the Hindi voice. [avoid] says who should leave it out besides what [load] says about joints, and [serves] what it is good for, in the codes of [Fit] and [Focus]. */
@Immutable
class Ex(val id: String, val name: String, val part: Part, val needs: List<String>, val level: Int, val motion: String, val unit: Char, val how: String, val aka: String = "", val hi: String = "", val avoid: String = "", val serves: String = "") {
    val sides get() = unit == 'e' || unit == 't'
    val timed get() = unit == 's' || unit == 't'
    val minutes get() = unit == 'm'
    val mode get() = part.mode
    private val loads = Load.of(id)
    /** What it asks of a joint, from 0 for nothing to 3 for a lot. */
    fun load(c: Care) = if (c.joint < 0) 0 else loads[c.joint] - '0'
    /** Done sitting on a chair: only for people who do not get down to the floor. */
    val chair get() = id.startsWith("y.ch")
    /** Has a weight to write down. Bands do not say how heavy they are. */
    val loaded get() = needs.any { n -> n.any { it in "DBKCM" } }
    val free get() = needs.any { it.isEmpty() }
    fun fits(have: Set<Gear>) = needs.any { n -> n.all { c -> have.any { it.code == c } } }
    /** The equipment used here, given what you have. */
    fun uses(have: Set<Gear>): String = needs.filter { n -> n.all { c -> have.any { it.code == c } } }.maxByOrNull { it.length } ?: needs.first()
    /** "3 × 10", "3 × 30 s each side", "12 min". */
    fun say(sets: Int, reps: Int) = when { minutes -> if (sets > 1) "$sets \u00d7 $reps min" else "$reps min"; unit == 'n' -> if (reps == 1) "1 round" else "$reps rounds"; unit == 'c' -> "$sets \u00d7 $reps counts"; timed && sets == 1 -> long(reps) + if (sides) " each side" else ""; else -> "$sets \u00d7 $reps" + (if (timed) " s" else "") + if (sides) " each side" else "" }
    val word get() = when { minutes -> "min"; timed -> "seconds"; unit == 'n' -> "rounds"; unit == 'c' -> "counts"; else -> "reps" }
    companion object { /** "45 s", "2 min", "2:30 min". */ fun long(s: Int) = if (s < 90) "$s s" else if (s % 60 == 0) "${s / 60} min" else "%d:%02d min".format(s / 60, s % 60) }
}

object Moves {
    val all: List<Ex> by lazy { gym + Yoga.all + Dance.all }
    val gym: List<Ex> by lazy { val no = HashMap<String, String>(); AVOID.trim().lines().forEach { l -> l.drop(2).split(' ').forEach { no.merge(it, l.take(1), String::plus) } }
        LIST.trim().lines().map { l -> val f = l.split('|'); val p = Part.valueOf(f[2]); Ex(f[0], f[1], p, f[3].split('/'), f[4].toInt(), f[5], f[6][0], f[7], avoid = no[f[0]] ?: "", serves = when (p.group) { "Core" -> if (p == Part.Poise) "O" else "B"; "Arms", "Shoulders", "Chest" -> "A"; "Legs" -> "L"; "Back" -> "P"; "Stretch" -> "F"; else -> "S" }) } }
    /** Who should leave an exercise out besides what their joints say (that is [Load]): the letters of [Care] for conditions, then j jumps, o past sixty, v with a lot of weight, y under sixteen, m on period days. */
    internal const val AVOID = """
p wallhold wallsit hollow pike declpush dand burpee jumpsquat deadlift bbsquat downdog pullup skull surya plank climber slowpush
h wallhold wallsit hollow pike declpush dand burpee jumpsquat deadlift bbsquat downdog pullup climber highknees skater treadrun bikehard rope jacks swing surya plank
a burpee climber highknees skater treadrun bikehard jumpsquat rope
z wallhold pike burpee sldl pistol downdog swing goodm deadlift skater bulgarian worldstretch rope surya legraise seatfold bagrow bandhinge
f pushup kneepush widepush declpush dand dbfloor kbfloor slowpush floorfly planktap pike yraise superman snowangel dbpullover legraise crunch deadbug climber hollow plank sideplank birddog twist bicycle dbtwist bridge slbridge donkey dbbridge hipthrust walkout slidecurl catcow childpose hipflexor seatfold cobra downdog thread worldstretch surya burpee wheelroll cabcrunch wallhold sidelift clam squeeze pronelift slr quadset
u crunch legraise hollow hangraise wheelroll cabcrunch twist bicycle dbtwist climber plank sideplank superman burpee swing deadlift pullup chinup dand cobra
j jumpsquat jacks highknees skater burpee rope treadrun
o pistol wallhold jumpsquat burpee bulgarian dand declpush chestdip hollow hangraise wheelroll skater rope highknees walkout sldl
v pullup chinup pistol wallhold bulgarian hollow planktap hangraise chestdip bardip chairdip diamond declpush pike dand climber sldl slidecurl walkout wheelroll
y deadlift frontsquat bbincl bblunge bbsquat bbpress
m wallhold pike hangraise hollow legraise wheelroll deadlift
"""
    /** Easier than most people need. They are here so that a plan has something for every part of the body, whatever hurts. */
    val GENTLE = setOf("wallpush", "closewall", "palmpress", "wallslide", "standw", "seatext", "standcurl", "sidelegs", "backkick", "wallplank", "kneelift", "standside", "chairmarch", "bottleraise", "onelegstand", "tandem", "sitstand", "sidelift", "clam", "squeeze", "pronelift", "slr", "quadset", "seatcalf", "toeraise", "seatbox")
    private val byId by lazy { all.associateBy { it.id } }
    /** Exercises you make up carry everything about them in their id, so they need no list of their own: "+r:Rope climb". */
    fun of(id: String): Ex? = byId[id] ?: if (id.length > 3 && id[0] == '+' && id[2] == ':' && id[1] in "restm") Ex(id, id.drop(3), Part.Own, listOf(""), 1, "", id[1], "One of your own.") else null
    fun own(name: String, unit: Char) = "+$unit:" + name.trim().replace("|", "/").take(40)

    private const val LIST = """
pushup|Push-ups|Press||2|pushup|r|Hands a little wider than your shoulders, body in one straight line. Lower until your chest is just above the floor, then push it away.
kneepush|Knee push-ups|Press||1|kneepush|r|Knees down, straight from knees to head. Lower your chest between your hands and push back up.
inclpush|Raised push-ups|Press||1|pushinc|r|Hands on a sofa, bed or sturdy table. The higher your hands, the easier it gets.
widepush|Wide push-ups|Press||2|pushup|r|Hands well outside your shoulders. Go down slowly and keep your hips from sagging.
declpush|Feet-up push-ups|Press||3|pushdec|r|Feet on a chair, hands on the floor. Keep your belly tight so your back stays flat.
dand|Dand (Hindu push-ups)|Press||3|dand|r|From a high hip position, swoop your chest low between your hands and up into an arch, then push back.
dbbench|Dumbbell bench press|Press|DN|1|bench|r|Feet flat, shoulder blades pulled together. Lower the dumbbells beside your chest, then press them up over your shoulders.
dbfloor|Dumbbell floor press|Press|D|1|floor|r|Lie on the floor with your knees bent. Lower until your upper arms touch the floor, pause, and press.
dbincl|Incline dumbbell press|Press|DN|2|pressinc|r|Bench at about 30 degrees. Press up and slightly together, and lower slowly.
bbbench|Barbell bench press|Press|BN|2|bench|r|Grip a little wider than your shoulders. Bring the bar to your lower chest and press it back over your shoulders. Have someone spot heavy sets.
bbincl|Incline barbell press|Press|BN|3|pressinc|r|Bench at about 30 degrees. The bar comes down to your upper chest.
machpress|Chest press machine|Press|M|1|chestm|r|Set the handles level with the middle of your chest. Push without locking your elbows hard.
cabpress|Standing cable press|Press|C|2|cabpress|r|Stand in a split stance and press both handles forward until your hands meet.
bandpress|Band chest press|Press|R|1|cabpress|r|Loop the band round your upper back or a door anchor. Press forward and come back slowly.
kbfloor|Kettlebell floor press|Press|K|1|floor|r|Lie down with the bell resting on your forearm. Press straight up and lower until your arm touches the floor.
chestdip|Chest dips|Press|I|3|bardip|r|Lean forward a little and lower until your upper arms are level with the floor.
slowpush|Slow push-ups|Fly||1|kneepush|r|Three seconds down, one second up. Do them on your knees if you need to.
dbfly|Dumbbell fly|Fly|DN|2|flybench|r|Elbows slightly bent the whole way. Open your arms wide like a hug, then bring them back together.
floorfly|Dumbbell floor fly|Fly|D|1|flyfloor|r|Like a fly on a bench, but the floor stops your arms from going too deep.
cabfly|Cable fly|Fly|C|1|fly|r|Handles at shoulder height. Bring your hands together in front of you in a wide curve.
pecdeck|Chest fly machine|Fly|M|1|fly|r|Back flat on the pad. Squeeze for a second when the handles meet.
bandfly|Band fly|Fly|R|1|fly|r|Band behind your back, arms wide. Bring your hands together without bending your elbows more.
pike|Pike push-ups|Shoulder||2|pike|r|Hips high, like an upside-down V. Lower the top of your head towards the floor and push back.
planktap|Plank shoulder taps|Shoulder||1|planktap|e|From the top of a push-up, touch one shoulder with the other hand. Keep your hips still.
wallhold|Wall handstand hold|Shoulder||3|handstand|s|Kick up with your heels against a wall and push the floor away. Come down before you are worn out.
dbpress|Dumbbell shoulder press|Shoulder|D|1|ohp|r|Start at your ears and press up without leaning back. Lower with control.
arnold|Arnold press|Shoulder|D|2|ohp|r|Start with your palms facing you and turn them outwards as you press.
bbpress|Barbell overhead press|Shoulder|B|2|ohp|r|Bar at your collarbones, belly and glutes tight. Press up and move your head through under the bar.
machshoulder|Shoulder press machine|Shoulder|M|1|shoulderm|r|Handles level with your ears to start. Keep your lower back on the pad.
bandshoulder|Band shoulder press|Shoulder|R|1|ohp|r|Stand on the band and press from your shoulders to straight arms.
kbpress|Kettlebell press|Shoulder|K|2|ohp|e|One bell at your shoulder, wrist straight. Press up next to your ear.
armcircle|Arm circles|Side||1|armcircle|s|Arms straight out to the sides. Small circles forward for half the time, then backward.
dblat|Lateral raise|Side|D|1|latraise|r|Raise your arms out to shoulder height, elbows slightly bent. Light weights, no swinging.
cablat|Cable lateral raise|Side|C|2|latraise|e|The low handle crosses in front of you. Raise it out to shoulder height.
bandlat|Band lateral raise|Side|R|1|latraise|r|Stand on the band and raise both arms to shoulder height.
yraise|Prone Y raise|Rear||1|yraise|r|Lie on your front with your arms in a Y. Lift them with your thumbs up and hold for a second.
dbrear|Bent-over rear fly|Rear|D|1|rearfly|r|Hinge forward with a flat back. Open your arms to the sides and squeeze your shoulder blades.
facepull|Face pull|Rear|C|1|facepull|r|Rope at face height. Pull towards your eyes with your elbows high.
bandpull|Band pull-apart|Rear|R|1|pullapart|r|Hold the band in front of you with straight arms and pull it apart to your chest.
revdeck|Reverse fly machine|Rear|M|1|rearfly|r|Chest on the pad. Open your arms wide and come back slowly.
bagrow|Backpack row|Row||1|row|r|Fill a backpack with books or water bottles. Hinge forward and pull it to your belly.
superman|Superman|Row||1|superman|r|Lie on your front. Lift your arms, chest and legs a little off the floor and hold for two seconds.
dbrow|One-arm dumbbell row|Row|D|1|dbrow|e|One hand on a bench or chair, back flat. Pull the dumbbell to your hip, not your shoulder.
dbchest|Chest-supported row|Row|DN|2|supprow|r|Lie face down on a raised bench and row both dumbbells, squeezing your shoulder blades.
bbrow|Barbell row|Row|B|2|row|r|Hinge until your chest is nearly level. Pull the bar to your lower ribs without jerking.
cabrow|Seated cable row|Row|C|1|seatrow|r|Sit tall. Pull the handle to your belly and let your shoulders reach forward on the way back.
machrow|Row machine|Row|M|1|seatrow|r|Chest on the pad. Pull your elbows behind you and pause.
bandrow|Band row|Row|R|1|seatrow|r|Loop the band round your feet or a post. Pull your elbows back past your ribs.
kbrow|Kettlebell row|Row|K|1|dbrow|e|Lean on a chair with one hand. Pull the bell to your hip.
invrow|Inverted row|Row|I|2|invrow|r|Hang under the bars with a straight body and pull your chest up to them.
snowangel|Reverse snow angels|Pull||1|snowangel|r|Lie on your front with your arms off the floor. Sweep them from overhead to your hips and back.
pullup|Pull-ups|Pull|P|3|pullup|r|Palms away from you. Pull your elbows to your ribs until your chin is over the bar.
chinup|Chin-ups|Pull|P|2|pullup|r|Palms towards you, hands shoulder-wide. Go all the way down each time.
negpull|Slow-down pull-ups|Pull|P|1|pullup|r|Step or jump to the top, then lower yourself for five seconds. The quickest way to a first pull-up.
pulldown|Lat pulldown|Pull|M/C|1|pulldown|r|Lean back slightly and pull the bar to your upper chest. Do not swing.
bandpulldown|Band pulldown|Pull|R|1|pulldown|r|Fix the band over a door. Kneel or sit and pull your elbows down to your sides.
dbpullover|Dumbbell pullover|Pull|D|2|pullover|r|Lie down with one dumbbell over your chest. Lower it behind your head with nearly straight arms.
strpull|Straight-arm pulldown|Pull|C|2|strpull|r|Arms straight, lean forward a little. Sweep the bar down to your thighs.
bagcurl|Backpack curl|Biceps||1|curl|r|Hold a loaded bag by its top handle and curl it. Elbows stay at your sides.
dbcurl|Dumbbell curl|Biceps|D|1|curl|r|Elbows pinned to your sides. Turn your palms up as you lift.
hammer|Hammer curl|Biceps|D|1|curl|r|Palms face each other all the way. Lower slowly.
inclcurl|Incline curl|Biceps|DN|2|inclcurl|r|Lie back on a raised bench so your arms hang behind you, then curl.
bbcurl|Barbell curl|Biceps|B|1|curl|r|Stand tall and curl without swinging your back.
cabcurl|Cable curl|Biceps|C|1|curl|r|Low pulley. The cable keeps pulling, so take your time on the way down.
bandcurl|Band curl|Biceps|R|1|curl|r|Stand on the band. It gets harder near the top, so squeeze there.
chairdip|Chair dips|Triceps||1|chairdip|r|Hands on the edge of a steady chair. Bend your elbows straight back. Feet closer makes it easier.
diamond|Diamond push-ups|Triceps||3|pushup|r|Hands together under your chest, thumbs and fingers touching. Elbows stay close.
dbext|Overhead triceps extension|Triceps|D|1|ohext|r|Hold one dumbbell with both hands behind your head. Straighten your arms without moving your elbows.
kick|Dumbbell kickback|Triceps|D|1|kick|r|Hinge forward with your upper arms along your sides. Straighten your elbows behind you.
skull|Lying triceps extension|Triceps|BN/DN|2|skull|r|Upper arms stay still. Lower the weight towards your forehead and straighten.
closeb|Close-grip bench press|Triceps|BN|2|bench|r|Hands shoulder-wide and elbows close to your body.
pushdown|Cable pushdown|Triceps|C|1|pushdown|r|Elbows at your sides. Push down until your arms are straight and pause.
bandpush|Band pushdown|Triceps|R|1|pushdown|r|Band over a door. Push down and let it up slowly.
bardip|Triceps dips|Triceps|I|2|bardip|r|Stay upright with your elbows close. Lower until your upper arms are level.
squat|Squats|Squat||1|squat|r|Feet shoulder-wide. Sit back and down as if onto a chair, knees over your toes, heels on the floor.
sitstand|Sit to stand|Squat||1|sitstand|r|Stand up from a chair without using your hands, and sit back down slowly.
baithak|Baithak (Hindu squats)|Squat||2|squat|r|Squat deep and rise onto your toes at the bottom, swinging your arms. Find a steady rhythm.
jumpsquat|Jump squats|Squat||3|jumpsquat|r|Squat, then jump. Land softly on the whole foot and go straight into the next one.
pistol|One-leg squat to a chair|Squat||3|pistol|e|Hold one leg out in front. Sit down to a chair on the other and stand back up.
dbsquat|Dumbbell squat|Squat|D|1|dbsquat|r|A dumbbell in each hand at your sides, chest up. Sit back and down.
goblet|Goblet squat|Squat|K/D|1|goblet|r|Hold the weight against your chest. Your elbows go down between your knees.
bbsquat|Barbell squat|Squat|B|2|bbsquat|r|Bar on your upper back, big breath into your belly. Go down until your thighs are level. Use a rack with safety bars.
frontsquat|Front squat|Squat|B|3|goblet|r|Bar across the front of your shoulders, elbows high, chest up.
legpress|Leg press|Squat|M|1|legpress|r|Feet shoulder-wide on the plate. Lower until your knees are at a right angle, and never lock them hard.
bandsquat|Band squat|Squat|R|1|goblet|r|Stand on the band and hold it at your shoulders.
goodm|Good mornings|Hinge||1|goodm|r|Hands behind your head, knees soft. Push your hips back until you feel your hamstrings, then stand tall.
sldl|One-leg deadlift|Hinge||2|sldl|e|Balance on one leg and tip forward with a flat back, the other leg reaching behind you.
rdl|Dumbbell deadlift|Hinge|D|1|hinge|r|Knees soft. Push your hips back and slide the dumbbells down your legs. Your back stays flat.
bbrdl|Romanian deadlift|Hinge|B|2|hinge|r|From standing, push your hips back until the bar is just below your knees, then stand up.
deadlift|Barbell deadlift|Hinge|B|3|deadlift|r|Bar over the middle of your feet, flat back, arms straight. Push the floor away and stand tall.
kbdeadlift|Kettlebell deadlift|Hinge|K|1|deadlift|r|Bell between your feet. Hips back, flat back, stand up tall.
swing|Kettlebell swing|Hinge|K|2|swing|r|Snap your hips to send the bell to chest height. Your arms only guide it.
bandhinge|Band good morning|Hinge|R|1|goodm|r|Stand on the band with the other end over your shoulders. Hips back, then stand tall.
pullthrough|Cable pull-through|Hinge|C|1|pullthrough|r|Face away from the low pulley, rope between your legs. Push your hips back, then forward.
backext|Back extension|Hinge|M|1|backext|r|Hips on the pad. Lower with a flat back and come up to a straight line, no further.
splitsquat|Split squat|Lunge||1|splitsquat|e|One foot forward, one back. Lower straight down until the back knee nearly touches the floor.
revlunge|Reverse lunge|Lunge||1|lunge|e|Step back and lower both knees to about a right angle. Push off the front foot.
stepup|Step-ups|Lunge||1|stepup|e|Step onto a stair or sturdy chair. Push through the heel on top, not the foot on the floor.
sidelunge|Side lunge|Lunge||2|sidelunge|e|A big step to the side. Sit into that hip and keep the other leg straight.
walklunge|Walking lunge|Lunge||2|lunge|e|Long steps forward, upright chest, back knee close to the floor.
dblunge|Dumbbell lunge|Lunge|D|1|lunge|e|A dumbbell in each hand. Step back, lower, and drive up through the front heel.
bulgarian|Bulgarian split squat|Lunge|D|3|bulgarian|e|Back foot on a chair or bench, dumbbells at your sides. Lower straight down.
dbstep|Dumbbell step-ups|Lunge|DN|2|stepup|e|Step onto the bench with a dumbbell in each hand. Come down slowly.
kblunge|Kettlebell lunge|Lunge|K|1|lungegob|e|Hold the bell at your chest, step back and lower.
bblunge|Barbell lunge|Lunge|B|3|lungebar|e|Bar on your back. Step back, lower with control and stand up.
bridge|Glute bridge|Glute||1|bridge|r|Lie on your back with your knees bent. Lift your hips and squeeze your glutes for a second at the top.
slbridge|One-leg glute bridge|Glute||2|slbridge|e|One foot down, the other leg straight. Lift your hips without letting them tilt.
donkey|Donkey kicks|Glute||1|donkey|e|On all fours, push one heel to the ceiling with the knee bent.
dbbridge|Dumbbell glute bridge|Glute|D|1|bridgeload|r|Rest a dumbbell on your hips and lift.
hipthrust|Barbell hip thrust|Glute|BN|2|hipthrust|r|Upper back on the bench, a padded bar over your hips. Lift until your body is level.
bandwalk|Band side steps|Glute|R|1|bandwalk|e|Band round your legs, knees soft. Take slow steps to the side and keep the band tight.
cabkick|Cable kickback|Glute|C|1|cabkick|e|Strap on your ankle. Push the leg back without arching your lower back.
walkout|Bridge walk-outs|Ham||1|slidecurl|r|From a glute bridge, walk your heels away in small steps, then back in.
slidecurl|Sliding leg curl|Ham||2|slidecurl|r|Heels on a towel on a smooth floor. Lift your hips, slide your feet out and pull them back.
bandlegcurl|Band leg curl|Ham|R|1|bandlegcurl|e|Band round your ankle and a table leg. Bend your knee against it.
legcurl|Leg curl machine|Ham|M|1|legcurl|r|Pad just above your heels. Curl all the way and lower for three seconds.
wallsit|Wall sit|Quad||1|wallsit|s|Back flat on a wall, knees at a right angle. Breathe, and stay.
legext|Leg extension machine|Quad|M|1|legext|r|Straighten your knees, pause at the top, and lower slowly.
calf|Calf raises|Calf||1|calf|r|Rise onto your toes, pause, and lower slowly. A stair edge gives you more range.
slcalf|One-leg calf raises|Calf||2|calf|e|Hold a wall for balance. All the way up, all the way down.
dbcalf|Dumbbell calf raises|Calf|D|1|calf|r|A dumbbell in each hand. Pause at the top every time.
bbcalf|Barbell calf raises|Calf|B|2|calf|r|Bar on your back. Rise slowly and hold for a second.
machcalf|Calf press|Calf|M|1|calf|r|On the leg press or calf machine. Push with the balls of your feet.
plank|Plank|Core||1|plank|s|Forearms down, body in a straight line. Squeeze your belly and glutes, and keep breathing.
crunch|Crunches|Core||1|crunch|r|Lift only your shoulders off the floor. Your chin stays off your chest.
deadbug|Dead bug|Core||1|deadbug|e|On your back, lower the opposite arm and leg while your lower back stays on the floor.
legraise|Lying leg raises|Core||2|legraise|r|Hands under your hips. Lower your legs only as far as your back stays down.
climber|Mountain climbers|Core||2|climber|s|From the top of a push-up, drive your knees in one after the other.
hollow|Hollow hold|Core||3|hollow|s|Lower back pressed down, arms and legs just off the floor.
hangraise|Hanging knee raises|Core|P|2|hangraise|r|Hang from the bar and bring your knees up without swinging.
wheelroll|Ab wheel rollout|Core|W|2|wheelroll|r|From your knees, roll out as far as your back stays flat, then pull back in.
cabcrunch|Cable crunch|Core|C|2|cabcrunch|r|Kneel under the pulley and curl your ribs towards your hips.
sideplank|Side plank|Twist||1|sideplank|t|On one forearm, body in a line. Bend your knees to make it easier.
birddog|Bird dog|Twist||1|birddog|e|On all fours, reach the opposite arm and leg out and hold for two seconds.
twist|Russian twist|Twist||1|twist|e|Sit leaning back and turn your chest from side to side.
bicycle|Bicycle crunch|Twist||2|bicycle|e|Bring your elbow towards the opposite knee, slowly.
dbtwist|Weighted Russian twist|Twist|D/K|2|twist|e|The same twist with a weight held close to your chest.
farmer|Farmer's walk|Twist|D/K|1|walk|s|Walk tall with a heavy weight in each hand. Short steps, shoulders back.
pallof|Pallof press|Twist|C/R|1|pallof|e|Stand side-on to the pull. Press your hands forward and do not let it turn you.
march|March on the spot|Cardio||1|highknees|s|Lift your knees to hip height and swing your arms. No jumping, so the neighbours are safe.
jacks|Jumping jacks|Cardio||1|jacks|s|Jump your feet out as your arms go up. Step instead of jumping if your knees complain.
shadowbox|Shadow boxing|Cardio||1|shadowbox|s|Light on your feet, straight punches, hands back to your chin.
highknees|High knees|Cardio||2|highknees|s|Run on the spot with your knees up to your hips.
skater|Skater hops|Cardio||2|skater|s|Hop from side to side and land softly on one leg.
burpee|Burpees|Cardio||3|burpee|r|Hands down, feet back, feet in, stand and reach up. Steady beats fast.
rope|Skipping|Cardio|J|1|rope|s|Small jumps, wrists do the turning. If you trip, just carry on.
treadwalk|Uphill treadmill walk|Cardio|T|1|treadwalk|m|Slope at 5 to 10 percent, a pace where you can still talk. Do not hold the rails.
treadrun|Treadmill intervals|Cardio|T|2|treadrun|m|One minute fast, one minute easy. Keep swapping until the time is up.
bikeride|Exercise bike|Cardio|Y|1|bike|m|Seat at hip height. A pace where you can still talk.
bikehard|Bike intervals|Cardio|Y|2|bike|m|Thirty seconds hard, ninety seconds easy, and again.
crosstrain|Cross trainer|Cardio|X|1|cross|m|Push and pull with your arms too, and stay upright.
catcow|Cat-cow|Stretch||1|catcow|s|On all fours, round your back, then let it sink. Move with your breath.
childpose|Child's pose|Stretch||1|child|s|Sit back on your heels, arms long in front, forehead down. Breathe slowly.
hipflexor|Hip flexor stretch|Stretch||1|hipflexor|t|One knee down, hips forward and tucked under. You feel it at the front of the back hip.
seatfold|Seated forward fold|Stretch||1|fold|s|Legs long. Reach for your shins or feet with a long back, no bouncing.
doorchest|Doorway chest stretch|Stretch||1|doorway|s|Forearms on the door frame. Lean through until your chest opens.
cobra|Cobra|Stretch||1|cobra|s|Lie on your front and press your chest up. Your hips stay down.
downdog|Downward dog|Stretch||1|downdog|s|Hips high, long back, heels towards the floor. Bend your knees as much as you like.
thread|Thread the needle|Stretch||1|thread|t|On all fours, slide one arm under you and rest on that shoulder.
worldstretch|Lunge and reach|Stretch||2|worldstretch|t|A long lunge, one hand down, the other to the ceiling. Look up at it.
surya|Surya Namaskar|Stretch||1|surya|r|One round covers both sides. Match each move to a breath.
wallpush|Wall push-ups|Press||1|wallpush|r|Stand an arm's length from a wall, hands at chest height. Bring your chest to the wall and push away. Step further back to make it harder.
palmpress|Palm press|Fly||1|palmpress|s|Press your palms together in front of your chest as hard as feels good. Keep breathing all the way.
wallslide|Wall slides|Pull||1|wallslide|r|Back and arms against a wall, elbows bent. Slide your arms up and pull them down again as if against water.
standw|W squeeze|Rear||1|standw|r|Arms like a W beside you. Pull your elbows back and down and squeeze your shoulder blades for two seconds.
closewall|Close wall push-ups|Triceps||1|wallpush|r|Hands close together on a wall, elbows along your sides. Lean in slowly and push away.
bottleraise|Bottle raise|Shoulder||1|frontraise|r|A full water bottle in each hand. Raise your arms in front of you to shoulder height and lower them slowly.
seatext|Seated leg straightening|Quad||1|seatext|e|Sit tall on a chair. Straighten one knee, hold for two seconds and lower slowly.
standcurl|Standing leg curl|Ham||1|standcurl|e|Hold on to a chair or wall. Bring one heel towards your bottom without moving the knee forward.
sidelegs|Side leg raise|Glute||1|sidelegs|e|Hold on to a chair. Lift one leg out to the side without leaning over.
backkick|Standing kickback|Glute||1|backkick|e|Hold on to a wall. Push one straight leg back and squeeze your glutes, back still.
wallplank|Wall plank|Core||1|wallplank|s|Forearms on a wall, feet a step back, body in one line. Pull your belly in and keep breathing.
kneelift|Seated knee lifts|Core||1|kneelift|e|Sit tall at the front of a chair. Lift one knee without leaning back, and lower it slowly.
standside|Standing side crunch|Twist||1|standside|e|One hand behind your head. Bring that elbow and the knee on the same side together.
chairmarch|Seated march|Cardio||1|chairmarch|s|Sit tall and march with your knees and arms, as fast as you can still talk.
onelegstand|One-leg stand|Poise||1|onelegstand|t|Next to a wall or chair, fingertips on it. Lift one foot and stand tall. Let go for a moment when it feels easy.
tandem|Heel-to-toe walk|Poise||1|walk|s|Walk along a wall with your heel touching your toes at every step. Look ahead, not at your feet.
calfstretch|Calf stretch|Stretch||1|calfstretch|t|Hands on a wall, one leg back with the heel down. Lean in until you feel it in your calf.
neckstretch|Neck stretch|Stretch||1|yneck|s|Let one ear sink towards your shoulder, then the other. Slowly, and never roll the head back.
seattwist|Seated twist|Stretch||1|ychairtwist|t|Sit tall on a chair, turn, and hold the back rest. Grow taller as you breathe in.
sidebend|Side bend|Stretch||1|ysidebend|s|Arms overhead, fingers locked. Bend to one side, come up, and bend to the other.
sidelift|Lying side leg raise|Glute||1|sidelift|e|Lie on your side on the floor or your bed, legs long. Lift the top leg without rolling back, and lower it slowly.
clam|Clamshell|Glute||1|clam|e|Lie on your side with your knees bent and your heels together. Open the top knee like a shell while your hips stay still.
squeeze|Glute squeeze|Glute||1|squeeze|r|Lie on your back. Squeeze your glutes for five seconds, then let go. Nothing else moves.
pronelift|Lying leg lift back|Ham||1|pronelift|e|Lie on your front, forehead on your hands. Lift one straight leg a little and squeeze your glutes. Your hips stay down.
slr|Straight leg raise|Quad||1|slr|e|On your back, one knee bent. Tighten the thigh of the long leg and lift it as high as the other knee.
quadset|Knee press-down|Quad||1|quadset|e|Sit with your legs long and a rolled towel under one knee. Press the knee down for five seconds, then let go.
seatcalf|Seated heel raise|Calf||1|seatcalf|r|Sit tall, feet flat. Lift both heels as high as they go and lower them slowly.
toeraise|Toe raises|Calf||1|toeraise|r|Lean your back on a wall, heels a step in front of it. Pull your toes up, hold for a second, and lower them slowly.
seatbox|Seated boxing|Cardio||1|seatbox|s|Sit tall at the front of a chair. Quick straight punches, hands back to your chin every time.
"""
}

enum class Aim(val label: String, val sub: String, val mode: Mode = Mode.Gym) { Muscle("Build muscle", "8 to 12 reps, solid rests"), Strong("Get stronger", "Heavier, fewer reps, long rests"), Lean("Lose fat", "Short rests and some cardio"), Fit("Stay fit", "A bit of everything"),
    Whole("Whole body", "A bit of everything", Mode.Yoga), Bend("Get flexible", "Longer holds, hips and back", Mode.Yoga), Power("Strength and balance", "Sun salutations, standing and core", Mode.Yoga), Calm("Calm and sleep", "Slow poses, breathing and rest", Mode.Yoga),
    Joy("Have fun", "Learn the steps, mix the styles", Mode.Dance), Burn("Burn more", "More songs, short breaks", Mode.Dance), Easy("Easy on the body", "No jumps, slower songs", Mode.Dance);
    companion object { fun of(m: Mode) = entries.filter { it.mode == m } } }

/** One line of a session: an exercise, how many sets, and how many reps, seconds or minutes in each. */
@Immutable class Item(val ex: String, val sets: Int, val reps: Int) { val e: Ex get() = Moves.of(ex)!!; fun copy(ex: String = this.ex, sets: Int = this.sets, reps: Int = this.reps) = Item(ex, sets, reps) }

/**
 * What you do on one training day. [kind] is the recipe it was made from, for making it again. The rest is what the body asked for: [warm] minutes to warm up (Gym),
 * [slow] the rests in percent of the usual (Gym), and [pace] the speed of the songs or of moving between poses, in percent (Dance, Yoga).
 */
@Immutable
class Session(val id: String, val name: String, val kind: String, val items: List<Item>, val pace: Int = 100, val slow: Int = 100, val warm: Int = Maker.WARM) {
    fun copy(name: String = this.name, items: List<Item> = this.items, pace: Int = this.pace) = Session(id, name, kind, items, pace, slow, warm)
    val mode get() = items.firstOrNull()?.e?.mode ?: Mode.Gym
    /** Runs by itself, pose after pose or step after step. */
    val guided get() = mode != Mode.Gym
    fun mins(aim: Aim) = if (items.isEmpty()) 0 else if (guided) (Flow.secs(this) / 60f).roundToInt().coerceAtLeast(1) else (warm + items.sumOf { Maker.secs(it, aim, slow) } / 60f).roundToInt()
    val sets get() = items.sumOf { it.sets }
    /** "6 exercises", "24 poses", "5 songs". */
    val count get() = if (mode == Mode.Dance) Dance.songs(items).count { it.teaches }.let { if (it == 1) "1 song" else "$it songs" } else "${items.size} ${mode.thing}${if (items.size == 1) "" else "s"}"
    /** What it is made of, for sessions too long to list: the songs of a dance session, the stages of a yoga class. */
    val chapters: List<Pair<String, List<Item>>> get() = if (mode == Mode.Dance) Dance.songs(items).map { it.rhythm.label to it.items.map { i -> items[i] } } else items.fold(ArrayList<Pair<String, MutableList<Item>>>()) { l, i -> if (l.isEmpty() || l.last().first != i.e.part.group) l += i.e.part.group to mutableListOf(i) else l.last().second += i; l }
    /** Adds [i] where it belongs: poses in the order of a class, steps to the song they go with. */
    fun plus(i: Item): Session = copy(items = when (mode) { Mode.Gym -> items + i; Mode.Yoga -> Yoga.order(items + i); Mode.Dance -> { val r = Dance.rhythm(i.ex); val k = items.indexOfLast { Dance.rhythm(it.ex) == r }.let { x -> if (x >= 0) x + 1 else if (r == Rhythm.Warm) 0 else items.indexOfFirst { Dance.rhythm(it.ex) == Rhythm.Cool }.let { c -> if (c < 0) items.size else c } }; items.toMutableList().also { it.add(k, i) } } })
    /** "Chest, shoulders, arms". */
    val trains get() = items.map { it.e.part.group }.distinct().joinToString(", ") { it.lowercase() }.replaceFirstChar { it.uppercase() }
    /** Energy per minute compared with sitting still, over the whole session. */
    fun met(aim: Aim): Float { val s = { i: Item -> if (guided) Flow.secs(i, pace).roundToInt() else Maker.secs(i, aim, slow) }; val t = items.sumOf { s(it) }; return if (t == 0) 4f else items.sumOf { (it.e.part.met * s(it)).toDouble() }.toFloat() / t * if (mode == Mode.Dance) .5f + pace / 200f else 1f }
}

/**
 * The plan. [sessions] go round in order and [next] is the one whose turn it is. It only moves on when a session is finished or left out.
 * The calendar is worked out from that, which is what makes skipping simple: a skipped or missed day uses up nothing, so everything after it moves along.
 * [days] has one bit per weekday, Monday first. [off] are days skipped, [extra] are days added once.
 * [fit] is the body it was made for (see [Fit.sign]) and [styles] the dances in it.
 */
@Immutable
class Routine(val aim: Aim, val level: Int, val mins: Int, val days: Int, val gear: Set<Gear>, val sessions: List<Session>, val next: Int = 0, val off: Set<Int> = emptySet(), val extra: Set<Int> = emptySet(), val made: Int = 0, val mode: Mode = Mode.Gym, val fit: String = "", val styles: String = "") {
    val now get() = sessions[next.mod(sessions.size)]
    val perWeek get() = Integer.bitCount(days)
    fun copy(sessions: List<Session> = this.sessions, next: Int = this.next, off: Set<Int> = this.off, extra: Set<Int> = this.extra, days: Int = this.days, made: Int = this.made, fit: String = this.fit) = Routine(aim, level, mins, days, gear, sessions, next.mod(sessions.size.coerceAtLeast(1)), off, extra, made, mode, fit, styles)
    /** Taken up again after another mode: the days in between were not missed. */
    fun fresh(today: Int) = copy(off = emptySet(), extra = emptySet(), made = today)
    private fun usual(d: Int) = days and (1 shl (d.date().dayOfWeek.value - 1)) != 0
    fun trains(d: Int) = d !in off && (d in extra || usual(d))

    /** The coming training days and whose turn it is on each, as places in [sessions]. */
    fun ahead(today: Int, doneToday: Boolean, n: Int = 14): List<Pair<Int, Int>> { val out = ArrayList<Pair<Int, Int>>(); var k = next
        for (d in today until today + n) if (trains(d) && !(d == today && doneToday)) out += d to (k++).mod(sessions.size)
        return out }
    /** Old marks are of no use to anyone. */
    private fun tidy(today: Int) = copy(off = off.filter { it >= today - 30 }.toSet(), extra = extra.filter { it >= today - 30 }.toSet())

    /** No training on [n] days from [d]. The session of that day and all after it move to the following training days. */
    fun skip(d: Int, n: Int = 1): Routine { val gone = (d until d + n).toSet(); return copy(off = off + gone, extra = extra - gone).tidy(d) }
    /** Only this session moves, to the day after. */
    fun later(d: Int) = copy(off = off + d - (d + 1), extra = extra - d + (d + 1)).tidy(d)
    /** The session whose turn it is gets left out. The rest keep their days. */
    fun leaveOut(d: Int) = copy(off = off + d, extra = extra - d, next = next + 1).tidy(d)
    /** Training on a day that was free or skipped. Everything after it comes sooner. */
    fun add(d: Int) = copy(off = off - d, extra = if (usual(d)) extra else extra + d).tidy(d)
    /** Session [i] now, and the one whose turn it was takes its place. */
    fun instead(i: Int): Routine { val a = next.mod(sessions.size); if (i == a || i !in sessions.indices) return this; return copy(sessions = sessions.toMutableList().also { val x = it[a]; it[a] = it[i]; it[i] = x }) }
    fun with(s: Session) = copy(sessions = sessions.map { if (it.id == s.id) s else it })
    /** After finishing [id]. A session done out of turn changes nothing. */
    fun finished(id: String) = if (now.id == id) copy(next = next + 1) else this
    fun undone(id: String) = if (sessions[(next - 1).mod(sessions.size)].id == id) copy(next = next - 1) else this
    /** The training day before [today] that came and went without a workout, if the last one did. */
    fun missed(today: Int, done: (Int) -> Boolean): Int? { for (d in today - 1 downTo max(made, today - 7)) { if (done(d)) return null; if (trains(d)) return d }; return null }

    fun write(): String = JSONObject().put("a", aim.name).put("l", level).put("m", mins).put("d", days).put("g", Gear.write(gear)).put("i", next).put("o", JSONArray(off.sorted())).put("e", JSONArray(extra.sorted())).put("t", made).put("s", JSONArray(sessions.map { json(it) })).put("y", mode.name).put("f", fit).put("c", styles).toString()
    companion object {
        fun json(s: Session): JSONObject = JSONObject().put("id", s.id).put("n", s.name).put("k", s.kind).put("x", JSONArray(s.items.map { JSONArray().put(it.ex).put(it.sets).put(it.reps) })).also { o -> if (s.pace != 100) o.put("p", s.pace); if (s.slow != 100) o.put("r", s.slow); if (s.warm != Maker.WARM) o.put("w", s.warm) }
        fun session(o: JSONObject): Session { val x = o.getJSONArray("x"); return Session(o.getString("id"), o.getString("n").take(40), o.optString("k"), (0 until x.length()).mapNotNull { i -> runCatching { val a = x.getJSONArray(i); Item(a.getString(0), a.getInt(1).coerceIn(1, 12), a.getInt(2).coerceIn(1, 1800)) }.getOrNull()?.takeIf { Moves.of(it.ex) != null } }, o.optInt("p", 100).coerceIn(40, 130), o.optInt("r", 100).coerceIn(50, 200), o.optInt("w", Maker.WARM).coerceIn(0, 20)) }
        /** The followed plan with the ones that wait inside it, so whatever stores or syncs one plan stores them all. */
        fun write(p: Routine, waiting: Collection<Routine>): String = JSONObject(p.write()).also { o -> if (waiting.isNotEmpty()) o.put("z", JSONArray(waiting.map { it.write() })) }.toString()
        /** All plans in [s], the followed one first. */
        fun all(s: String?): List<Routine> { val p = read(s) ?: return emptyList(); val z = runCatching { JSONObject(s!!).optJSONArray("z") }.getOrNull() ?: return listOf(p); return listOf(p) + (0 until z.length()).mapNotNull { read(z.optString(it)) }.filter { it.mode != p.mode }.distinctBy { it.mode } }
        private fun ints(a: JSONArray?): Set<Int> = if (a == null) emptySet() else (0 until a.length()).map { a.getInt(it) }.toSet()
        fun read(s: String?): Routine? = if (s.isNullOrBlank()) null else runCatching { val o = JSONObject(s); val l = o.getJSONArray("s"); val ss = (0 until l.length()).map { session(l.getJSONObject(it)) }; require(ss.isNotEmpty())
            Routine(Aim.valueOf(o.getString("a")), o.getInt("l").coerceIn(1, 3), o.getInt("m").coerceIn(10, 180), o.getInt("d").coerceIn(1, 127), Gear.read(o.optString("g")), ss, o.optInt("i").mod(ss.size), ints(o.optJSONArray("o")), ints(o.optJSONArray("e")), o.optInt("t"), runCatching { Mode.valueOf(o.optString("y")) }.getOrDefault(Mode.Gym), o.optString("f"), o.optString("c")) }.getOrNull()
    }
}

/** Fills the sessions: a good split for the number of days, then for each slot the exercise that suits the equipment, the level and what the other days already have. */
object Maker {
    const val WARM = 4
    private val KINDS: Map<String, List<Part>> = mapOf(
        "Full body A" to listOf(Part.Squat, Part.Press, Part.Row, Part.Hinge, Part.Shoulder, Part.Core, Part.Biceps, Part.Lunge, Part.Triceps, Part.Calf),
        "Full body B" to listOf(Part.Hinge, Part.Pull, Part.Shoulder, Part.Lunge, Part.Fly, Part.Twist, Part.Triceps, Part.Glute, Part.Side, Part.Core),
        "Full body C" to listOf(Part.Lunge, Part.Press, Part.Row, Part.Glute, Part.Side, Part.Core, Part.Biceps, Part.Squat, Part.Rear, Part.Calf),
        "Push" to listOf(Part.Press, Part.Shoulder, Part.Fly, Part.Triceps, Part.Side, Part.Press, Part.Triceps, Part.Core, Part.Shoulder),
        "Pull" to listOf(Part.Pull, Part.Row, Part.Rear, Part.Biceps, Part.Row, Part.Biceps, Part.Pull, Part.Twist, Part.Core),
        "Legs" to listOf(Part.Squat, Part.Hinge, Part.Lunge, Part.Calf, Part.Ham, Part.Quad, Part.Glute, Part.Core, Part.Squat),
        "Upper body" to listOf(Part.Press, Part.Row, Part.Shoulder, Part.Pull, Part.Biceps, Part.Triceps, Part.Side, Part.Rear, Part.Fly),
        "Lower body" to listOf(Part.Squat, Part.Hinge, Part.Lunge, Part.Glute, Part.Calf, Part.Ham, Part.Quad, Part.Core, Part.Twist),
        "Cardio and core" to listOf(Part.Cardio, Part.Core, Part.Cardio, Part.Twist, Part.Core, Part.Cardio, Part.Twist, Part.Cardio),
        // For days that a joint which hurts makes impossible as they were.
        "Legs and core" to listOf(Part.Squat, Part.Core, Part.Lunge, Part.Glute, Part.Twist, Part.Calf, Part.Ham, Part.Quad, Part.Core, Part.Hinge),
        "Hips and core" to listOf(Part.Glute, Part.Core, Part.Ham, Part.Twist, Part.Glute, Part.Calf, Part.Core, Part.Quad),
        "Core and calves" to listOf(Part.Core, Part.Calf, Part.Quad, Part.Twist, Part.Core, Part.Calf, Part.Ham),
        "Mobility" to List(10) { Part.Stretch })

    /** The sessions of a week with [n] training days. */
    fun split(aim: Aim, level: Int, n: Int): List<String> { val lift = aim == Aim.Muscle || aim == Aim.Strong
        return when (n) {
            1 -> listOf("Full body A"); 2 -> listOf("Full body A", "Full body B")
            3 -> if (lift && level > 1) listOf("Push", "Pull", "Legs") else listOf("Full body A", "Full body B", "Full body C")
            4 -> if (lift) listOf("Upper body", "Lower body", "Upper body", "Lower body") else listOf("Upper body", "Lower body", "Cardio and core", "Full body B")
            5 -> if (lift) listOf("Push", "Pull", "Legs", "Upper body", "Lower body") else listOf("Upper body", "Cardio and core", "Lower body", "Mobility", "Full body B")
            6 -> if (lift) listOf("Push", "Pull", "Legs", "Push", "Pull", "Legs") else listOf("Upper body", "Lower body", "Cardio and core", "Push", "Pull", "Mobility")
            else -> if (lift) listOf("Push", "Pull", "Legs", "Mobility", "Upper body", "Lower body", "Cardio and core") else listOf("Upper body", "Lower body", "Cardio and core", "Mobility", "Push", "Pull", "Mobility") } }
    /** What this body can train with [gear] at all. */
    private fun can(gear: Set<Gear>, fit: Fit) = Moves.gym.filter { it.fits(gear) && fit.ok(it) && it.level <= fit.cap(it) }.map { it.part }.toSet()
    /** The parts a day is named after have to be possible. One whose first four mostly are not goes to something this body can do, so "Legs" is never a day of leftovers. */
    private fun kinds(l: List<String>, gear: Set<Gear>, fit: Fit?): List<String> { if (fit == null || !fit.tender && fit.cares.none { it.key.joint >= 0 }) return l; val can = can(gear, fit)
        fun full(k: String): Boolean { val p = KINDS[k] ?: return false; return if (k == "Mobility") Moves.gym.count { it.part == Part.Stretch && fit.ok(it) } >= 4 else if (k.startsWith("Full")) p.any { it.lower && it in can } && p.any { it.group in UPPER && it in can } && p.take(4).count { it in can } >= 2 else p.take(4).count { it in can } >= 3 }
        val main = listOf("Legs and core", "Hips and core", "Core and calves", "Upper body").firstOrNull(::full); val move = listOf("Cardio and core", "Mobility").filter(::full); val turns = (if (l.size < 5) listOfNotNull(main, move.firstOrNull(), main) + move.drop(1) else listOfNotNull(main) + move); var i = 0
        return if (turns.isEmpty()) l else l.map { if (full(it)) it else turns[i++ % turns.size] } }
    private val UPPER = setOf("Chest", "Shoulders", "Back", "Arms")
    /** Two of a kind in one week are told apart: "Push 1", "Push 2". */
    fun names(l: List<String>) = l.mapIndexed { i, k -> if (l.count { it == k } > 1) "$k ${l.take(i + 1).count { it == k }}" else if (k.startsWith("Full body") && l.count { it.startsWith("Full body") } == 1) "Full body" else k }

    /** Seconds to rest after a set. */
    fun rest(e: Ex, aim: Aim): Int = when { e.part == Part.Stretch -> 10; e.minutes -> 30; e.part == Part.Cardio -> 25; e.part.group == "Core" -> if (aim == Aim.Lean) 30 else 40
        e.part.big -> when (aim) { Aim.Strong -> if (e.loaded) 150 else 90; Aim.Muscle -> 90; Aim.Lean -> 45; else -> 60 }
        else -> when (aim) { Aim.Strong -> 90; Aim.Lean -> 40; else -> 60 } }
    /** Seconds one set takes. */
    fun work(e: Ex, reps: Int) = (when { e.minutes -> reps * 60f; e.timed -> reps.toFloat(); e.id == "surya" -> reps * 12 * Flow.MOVE; else -> reps * 3.5f } * if (e.sides) 2 else 1).roundToInt()
    fun secs(i: Item, aim: Aim, slow: Int = 100): Int { val e = i.e; return i.sets * (work(e, i.reps) + rest(e, aim) * slow / 100) + 30 }

    /** An exercise picked by hand, with sets and reps that suit the plan. */
    fun item(e: Ex, p: Routine?, fit: Fit? = null) = when (e.mode) { Mode.Yoga -> Yoga.dose(e, p?.aim ?: Aim.Whole, fit); Mode.Dance -> Dance.dose(e); Mode.Gym -> dose(e, p?.aim ?: Aim.Fit, p?.level ?: 1, p?.mins ?: 30, fit) }
    /** Sets and reps for one exercise. Where the body asks for care nothing gets really heavy: at least ten reps. */
    private fun dose(e: Ex, aim: Aim, usual: Int, mins: Int, fit: Fit? = null): Item { val level = fit?.able(e) ?: usual; val light = fit != null && (fit.light || fit.ease(e) < 1f); val hold = fit?.holds
        val up = level - 1
        if (e.minutes) return Item(e.id, 1, (mins * .35f).roundToInt().coerceIn(6, 25))
        if (e.id == "surya") return Item(e.id, 1, 3 + up * 2)
        if (e.part == Part.Stretch) return Item(e.id, 1, if (e.timed) 30 else 10)
        if (e.part == Part.Cardio) return Item(e.id, 3, if (e.timed) 30 + up * 10 else 8 + up * 2)
        if (hold != null && e.id in PLANKS) return Item(e.id, if (level == 1) 2 else 3, if (e.sides) (hold * .7f / 5).roundToInt() * 5 else hold)
        if (e.timed) return Item(e.id, if (level == 1) 2 else 3, 20 + up * 10 + if (e.unit == 's' && e.part.lower) 10 else 0)
        val reps = when { e.part == Part.Calf -> 15; e.part.group == "Core" -> if (e.sides) 8 + up * 2 else 12 + up * 3
            e.part.big && e.loaded -> when (aim) { Aim.Strong -> 5; Aim.Muscle -> 8; Aim.Lean -> 12; else -> 10 }.let { if (light) max(10, it) else it }
            e.part.big -> if (e.level > level) 5 else if (e.level == level) 8 + up else 12
            else -> when (aim) { Aim.Strong -> if (light) 12 else 8; Aim.Lean -> 15; else -> 12 } }
        return Item(e.id, if (aim == Aim.Strong && e.part.big && e.loaded && !light) 4 else if (level == 1 && !e.part.big) 2 else 3, reps)
    }

    private val PLANKS = setOf("plank", "sideplank", "hollow")

    /** What makes a joint that hurts stronger again, without asking much of it. One of them opens the day. */
    private val HELP: Map<Care, List<String>> = mapOf(Care.Knee to "slr clam bridge quadset seatext sidelift", Care.Back to "birddog deadbug bridge wallplank", Care.Shoulder to "standw bandpull bandrow armcircle", Care.Neck to "standw bandpull", Care.Hip to "clam bridge squeeze slr", Care.Ankle to "calf seatcalf toeraise").mapValues { it.value.split(' ') }
    private fun help(kind: String, gear: Set<Gear>, used: Map<String, Int>, fit: Fit, n: Int): List<Ex> { val up = kind in setOf("Push", "Pull", "Upper body"); val out = ArrayList<Ex>()
        for ((c, l) in HELP) { val h = fit.cares[c] ?: continue; if (h == Hurt.Now || out.size == n || if (c == Care.Shoulder || c == Care.Neck) !up && !kind.startsWith("Full") else c != Care.Back && (up || kind == "Cardio and core")) continue
            l.map { Moves.of(it)!! }.filter { it !in out && it.fits(gear) && fit.ok(it) && it.level <= fit.cap(it) }.minByOrNull { (used[it.id] ?: 0) * 10 + l.indexOf(it.id) }?.let { out += it } }; return out }

    /** More of what somebody asked for: these parts come right after the big lifts. */
    private val MORE: Map<Focus, List<Part>> = mapOf(Focus.Belly to listOf(Part.Core, Part.Twist), Focus.Arms to listOf(Part.Biceps, Part.Triceps), Focus.Legs to listOf(Part.Glute, Part.Lunge), Focus.Posture to listOf(Part.Rear, Part.Row), Focus.Balance to listOf(Part.Poise))
    private fun slots(kind: String, fit: Fit?): List<Part> { val base = KINDS[kind] ?: KINDS.getValue("Full body A"); if (fit == null || kind == "Mobility") return base; val more = fit.focus.sortedBy { it.ordinal }.flatMap { MORE[it] ?: emptyList() }.toMutableList()
        // Past sixty, or dizzy, every session has some balance in it. After long days of sitting the upper back and glutes get a place.
        if ((fit.old || fit.cares.contains(Care.Dizzy)) && Part.Poise !in more) more.add(0, Part.Poise); if (fit.active == Active.Low && more.isEmpty()) more += if (kind == "Push" || kind == "Upper body") Part.Rear else Part.Glute
        val at = if (base.size > 6) 2 else 1; val new = more.distinct().take(3); return base.take(at) + new + base.drop(at).let { l -> val left = new.toMutableList(); l.filter { !left.remove(it) } } }

    /** The exercise for [p] that suits best. [have] is what the day has already and [used] what the week has. */
    private fun pick(p: Part, have: Set<String>, aim: Aim, level: Int, gear: Set<Gear>, used: Map<String, Int>, r: Random, fit: Fit?): Ex? = Moves.gym.filter { it.part == p && it.id !in have && it.fits(gear) && (fit == null || fit.ok(it)) }.let { l -> l.filter { it.level <= (fit?.cap(it) ?: level) }.ifEmpty { if (fit == null) l else emptyList() } }
        .maxByOrNull { e -> score(e, aim, fit?.able(e) ?: level, gear) - 2.5f * (used[e.id] ?: 0) - (if (e.id in Moves.GENTLE && fit?.gentle != true) 5f else 0f) - (fit?.strain(e) ?: 0) * .7f + r.nextFloat() * 1.6f }

    /** [used] counts how often each exercise is already in the week, so two days do not end up the same. */
    fun session(id: String, name: String, kind: String, aim: Aim, level: Int, mins0: Int, gear: Set<Gear>, used: Map<String, Int> = emptyMap(), r: Random = Random(7), fit: Fit? = null): Session {
        val slots = slots(kind, fit); val warm = fit?.warm ?: WARM; val slow = fit?.rest ?: 100; val mins = if (kind == "Mobility") min(mins0, 25) else mins0; val out = ArrayList<Item>()
        val end = ArrayList<Item>()
        fun pick(p: Part) = pick(p, (out + end).map { it.ex }.toSet(), aim, level, gear, used, r, fit)
        if (fit != null && kind != "Mobility") help(kind, gear, used, fit, if (mins < 40) 1 else 2).forEach { out += dose(it, aim, level, mins, fit).copy(sets = 2) }; val first = out.size
        if ((aim == Aim.Lean || fit != null && Focus.Stamina in fit.focus) && kind != "Mobility" && kind != "Cardio and core") pick(Part.Cardio)?.let { e -> end += dose(e, aim, level, mins, fit).let { if (e.minutes) it.copy(reps = 6) else it.copy(sets = 3) } }
        if (fit != null && kind != "Mobility" && (Focus.Flex in fit.focus || Focus.Calm in fit.focus || fit.age >= 50) && mins >= 30) repeat(2) { pick(Part.Stretch)?.let { e -> end += dose(e, aim, level, mins, fit) } }
        val room = (mins - warm) * 60 - end.sumOf { secs(it, aim, slow) }; fun spent() = out.sumOf { secs(it, aim, slow) }
        for (p in slots) { val e = pick(p) ?: continue; val i = dose(e, aim, level, mins, fit); if (spent() + secs(i, aim, slow) <= room + 45) out += i else if (out.size < 3) out += i.copy(sets = min(i.sets, 2)) else break }
        // Too few stretches for a mobility day: small loosening moves fill it up.
        if (fit != null && kind == "Mobility") for (e in easy(LOOSE, gear, fit)) { if (spent() > room * .85f) break; out += dose(e, aim, 1, mins, fit).copy(sets = 2) }
        // Health can rule whole parts out. What is left over goes to whatever else is fine.
        if (fit != null && kind != "Mobility") for (p in SPARE) { if (spent() > room * .8f && out.size >= 3) break; pick(p)?.let { out += dose(it, aim, level, mins, fit).copy(sets = 2) } }
        // Too long even with three exercises: fewer sets. Time left over: more sets, the big ones first.
        while (spent() > room + 90) { val i = out.indices.filter { out[it].sets > 1 }.maxByOrNull { out[it].sets } ?: break; out[i] = out[i].copy(sets = out[i].sets - 1) }
        var grew = true
        while (grew) { grew = false; for (i in out.indices.sortedBy { if (it < first) 2 else if (out[it].e.part.big) 0 else 1 }) { val x = out[i]; val e = x.e; val top = when { i < first && out.size > first -> 3; e.minutes -> 1; e.part == Part.Stretch -> 3; e.part == Part.Cardio -> 6; aim == Aim.Strong && e.part.big -> 5; else -> 4 }
            if (x.sets < top && out.all { it.sets >= x.sets || it.e.minutes || !e.part.big }) { val y = x.copy(sets = x.sets + 1); if (spent() - secs(x, aim, slow) + secs(y, aim, slow) <= room) { out[i] = y; grew = true } } } }
        out += end
        return Session(id, name, kind, out, slow = slow, warm = warm)
    }
    /** Moves that ask next to nothing, and those of them that suit this body. */
    private val LOOSE = "armcircle sidelegs wallslide kneelift toeraise standw standcurl seatcalf bridge clam birddog squeeze".split(' ')
    private fun easy(l: List<String>, gear: Set<Gear>, fit: Fit) = l.map { Moves.of(it)!! }.filter { it.fits(gear) && fit.ok(it) && it.level <= fit.cap(it) }
    private val SPARE = listOf(Part.Core, Part.Glute, Part.Row, Part.Pull, Part.Press, Part.Shoulder, Part.Squat, Part.Calf, Part.Biceps, Part.Quad, Part.Rear, Part.Twist, Part.Triceps, Part.Fly, Part.Side, Part.Ham, Part.Poise, Part.Cardio, Part.Stretch, Part.Stretch, Part.Stretch, Part.Stretch, Part.Core, Part.Cardio)
    /** Equipment you own beats doing without: that is why you ticked it. */
    private fun score(e: Ex, aim: Aim, level: Int, gear: Set<Gear>): Float { var s = -kotlin.math.abs(level - e.level) * 1.2f; if (!e.free) s += if (e.part == Part.Core || e.part == Part.Twist) 1.5f else 4f
        val u = e.uses(gear); if ('B' in u && level > 1) s += if (aim == Aim.Strong) 3f else 1f; if ('M' in u && level == 1) s += .8f; if (u == "R" && gear.any { it.code in "DBKCM" }) s -= 1.5f; if (e.id == "surya" || e.id == "negpull") s -= 1f
        // With a bench there is no reason to press from the floor.
        if (Gear.Bench in gear) { if ('N' in u) s += 1.5f; if (e.id in FLOOR) s -= 2.5f }; return s }
    private val FLOOR = setOf("dbfloor", "kbfloor", "floorfly")

    /** A plan for any mode. [fit] is whose it is. */
    fun plan(m: Mode, aim: Aim, mins: Int, days: Int, gear: Set<Gear>, styles: String, today: Int, seed: Long, fit: Fit): Routine = when (m) { Mode.Gym -> make(aim, fit.level, mins, days, gear, today, seed, fit)
        else -> { val n = Integer.bitCount(days); Routine(aim, fit.level, mins, days, gear, if (m == Mode.Yoga) Yoga.week(aim, mins, n, fit, seed) else Dance.week(aim, mins, n, styles, fit, seed), made = today, mode = m, fit = fit.sign(m), styles = styles) } }

    fun make(aim: Aim, level: Int, mins: Int, days: Int, gear: Set<Gear>, today: Int, seed: Long = 1, fit: Fit? = null): Routine {
        val kinds = kinds(split(aim, level, Integer.bitCount(days)), gear, fit); val names = names(kinds); val used = HashMap<String, Int>(); val r = Random(seed)
        val s = kinds.mapIndexed { i, k -> session("s${i + 1}", names[i], k, aim, level, mins, gear, used, r, fit).also { x -> x.items.forEach { used.merge(it.ex, 1, Int::plus) } } }
        return Routine(aim, level, mins, days, gear, s, made = today, fit = fit?.sign(Mode.Gym) ?: "")
    }
    /** The same day with other exercises. */
    fun again(p: Routine, s: Session, seed: Long, fit: Fit? = null): Session { if (p.mode == Mode.Yoga) return Yoga.again(p, s, seed, fit!!); if (p.mode == Mode.Dance) return Dance.again(p, s, seed, fit!!); val used = HashMap<String, Int>(); p.sessions.forEach { x -> x.items.forEach { used.merge(it.ex, if (x.id == s.id) 2 else 1, Int::plus) } }; val k = kinds(listOf(s.kind), p.gear, fit)[0]; return session(s.id, call(p, s, k), k, p.aim, p.level, p.mins, p.gear, used, Random(seed), fit) }
    /** The name of a day that is about something else now. One that somebody typed in stays. */
    internal fun call(p: Routine, s: Session, kind: String): String { if (kind == s.kind || !s.name.startsWith(s.kind.substringBefore(" A").substringBefore(" B").substringBefore(" C"))) return s.name; val taken = p.sessions.filter { it.id != s.id }.map { it.name }; return (listOf(kind) + (2..8).map { "$kind $it" }).first { it !in taken } }

    /** What [p] asks for that this body should not do now, each exercise once. What somebody made up themself is their own business. */
    fun wrong(p: Routine, fit: Fit): List<Ex> = p.sessions.flatMap { it.items }.map { it.e }.distinctBy { it.id }.filter { it.part != Part.Own && !fit.ok(it) }
    /** Takes what does not suit this body out of [p] and puts something for the same part in its place. Everything else stays as it is. A day that is mostly wrong is made again. */
    fun mend(p: Routine, fit: Fit, seed: Long): Routine { val r = Random(seed); val used = HashMap<String, Int>(); p.sessions.forEach { s -> s.items.forEach { used.merge(it.ex, 1, Int::plus) } }; var now = p; val bad = { i: Item -> i.e.part != Part.Own && !fit.ok(i.e) }
        for (s in p.sessions) { val n = s.items.count(bad); if (n == 0) continue
            now = now.with(if (n * 2 > s.items.size || p.mode == Mode.Dance) again(now, s, r.nextLong(), fit) else { val l = s.items.toMutableList(); for (k in l.indices.reversed()) { val i = l[k]; if (!bad(i)) continue; val have = l.map { it.ex }.toSet()
                val e = if (p.mode == Mode.Yoga) Yoga.instead(i.e, have, fit, used, r) else (listOf(i.e.part) + SPARE).firstNotNullOfOrNull { pick(it, have, p.aim, p.level, p.gear, used, r, fit) }
                if (e == null) { if (l.size > 1) l.removeAt(k) } else { used.merge(e.id, 1, Int::plus); l[k] = item(e, p, fit).let { if (p.mode == Mode.Gym) it.copy(sets = i.sets.coerceAtMost(5)) else it } } }; val x = s.copy(items = if (p.mode == Mode.Yoga) Yoga.order(l) else l)
                // In a pregnancy so many poses go that a class could end up half as long. Then it is made again in full.
                if (fit.tender && p.mode == Mode.Yoga && x.mins(p.aim) < s.mins(p.aim) * .85f) again(now, s, r.nextLong(), fit) else x }) }
        return now.copy(fit = fit.sign(p.mode)) }

    /** The same session made easy, for a tired day or a period day: about two thirds of it, nothing hard, and the plan moves on as if it were whole. */
    fun softer(s: Session, fit: Fit): Session = when (s.mode) { Mode.Yoga -> Yoga.softer(s, fit); Mode.Dance -> Dance.softer(s, fit)
        Mode.Gym -> { val easy = s.items.filter { 'm' !in it.e.avoid && 'j' !in it.e.avoid && (fit.ok(it.e) || it.e.part == Part.Own) }; val l = easy.take(max(3, (easy.size * .67f).roundToInt())).map { it.copy(sets = min(it.sets, 2)) }
            // Mostly hard things that day: loosening moves instead of them.
            s.copy(items = l + easy(listOf("catcow", "childpose") + LOOSE, emptySet(), fit).filter { e -> 'm' !in e.avoid && l.none { it.ex == e.id } }.take(max(0, 3 - l.size)).map { dose(it, Aim.Fit, 1, 30, fit).copy(sets = 2) }) } }
}

/** What "too easy", "just right" and "too hard" do to a session. */
object Tune {
    /** [feel] is -1 for too hard, 0 for right and 1 for too easy. Gives the session for next time and a line about it. */
    fun after(s: Session, feel: Int, top: Int = 100): Pair<Session, String> = when (s.mode) { Mode.Gym -> gym(s, feel); Mode.Yoga -> yoga(s, feel); Mode.Dance -> { val p = (s.pace + when (feel) { 1 -> 5; 0 -> 1; else -> -6 }).coerceIn(56, max(top + 8, 100)); s.copy(pace = p) to if (p == s.pace) "Same speed next time." else if (p > s.pace) "The songs get a little faster next time." else "Slower songs next time." } }
    private fun gym(s: Session, feel: Int): Pair<Session, String> { if (feel == 0) return s to "Same again next time. Weights and reps rise as you manage them."
        val l = s.items.toMutableList(); val fit = l.indices.filter { !l[it].e.minutes && l[it].e.part != Part.Stretch && if (feel > 0) l[it].sets < 5 else l[it].sets > 1 }.sortedBy { (if (l[it].e.part.big) 0 else 10) + if (feel > 0) l[it].sets else -l[it].sets }.take(2)
        if (fit.isEmpty()) return s to "It stays as it is."; fit.forEach { l[it] = l[it].copy(sets = l[it].sets + feel) }; val names = fit.joinToString(" and ") { l[it].e.name.replaceFirstChar { c -> c.lowercase() } }
        return s.copy(items = l) to if (feel > 0) "One more set of $names next time." else "One set less of $names next time." }
    private fun yoga(s: Session, feel: Int): Pair<Session, String> { val hold = s.items.filter { it.e.timed && it.e.part !in Yoga.STILL }
        // Right as it was: the three shortest holds still grow a little, which is how anybody gets anywhere with yoga.
        val some = if (feel == 0) hold.sortedBy { it.reps }.take(3).map { it.ex }.toSet() else hold.map { it.ex }.toSet(); fun cap(e: Ex) = if (e.part == Part.Invert && e.id != "y.viparita") 60 else 120
        val l = s.items.map { i -> if (i.ex in some) i.copy(reps = when (feel) { 1 -> (i.reps * 1.2f / 5).roundToInt() * 5; 0 -> i.reps + 5; else -> (i.reps * .8f / 5).toInt() * 5 }.coerceIn(10, max(cap(i.e), i.reps))) else i }
        return s.copy(items = l) to when (feel) { 1 -> "Every pose is held a little longer next time."; 0 -> "Three poses are held five seconds longer next time."; else -> "Shorter holds next time." } }
}

/** One set as it was done. [reps] is seconds or minutes for exercises that are held or timed. [ticked] sets came from ticking off the whole exercise, so unticking takes back just those. */
@Immutable class SetDone(val reps: Int, val kg: Float, val ticked: Boolean = false)
/** A finished workout, kept with its activity in the diary. */
@Immutable
class Workout(val session: String, val done: List<Pair<String, List<SetDone>>>) {
    val sets get() = done.sumOf { it.second.size }
    /** Kilograms lifted in all, both sides counted. */
    val volume get() = done.sumOf { (id, l) -> val two = Moves.of(id)?.sides == true; l.sumOf { (it.kg * it.reps * if (two) 2 else 1).toDouble() } }.toFloat()
    fun write(): String = JSONObject().put("s", session).put("l", JSONArray(done.map { (id, l) -> JSONObject().put("e", id).put("s", sets(l)) })).toString()
    companion object {
        fun sets(l: List<SetDone>) = JSONArray(l.map { s -> JSONArray().put(s.reps).put((s.kg * 100).roundToInt() / 100.0).also { if (s.ticked) it.put(1) } })
        fun sets(a: JSONArray) = (0 until a.length()).map { i -> a.getJSONArray(i).let { SetDone(it.getInt(0), it.getDouble(1).toFloat(), it.optInt(2) == 1) } }
        fun read(s: String): Workout? = if (s.isEmpty()) null else runCatching { val o = JSONObject(s); val l = o.getJSONArray("l"); Workout(o.optString("s"), (0 until l.length()).map { i -> l.getJSONObject(i).let { it.getString("e") to sets(it.getJSONArray("s")) } }) }.getOrNull()
    }
}

/** Says what to try next, from what you managed last time. */
object Coach {
    class Try(val kg: Float, val reps: Int, val why: String)
    /** The smallest step up that makes sense for the weight. */
    fun step(e: Ex, kg: Float): Float { val hand = e.needs.any { 'D' in it || 'K' in it }; return if (hand) (if (kg < 10) 1f else 2f) else if (e.part.lower && kg >= 40) 5f else 2.5f }
    fun kg(x: Float) = if (x == x.toInt().toFloat()) "${x.toInt()}" else "%.2f".format(java.util.Locale.ENGLISH, x).trimEnd('0').trimEnd('.')

    /** [first] is the weight to begin with when there is no last time. [hold]: nothing goes up for now. */
    fun next(i: Item, last: List<SetDone>?, first: Float = 0f, hold: Boolean = false): Try { val e = i.e
        if (last.isNullOrEmpty()) return Try(first, i.reps, if (e.loaded && first > 0) "First time: start with about ${kg(first)} kg. You should have two more reps left in you." else if (e.loaded) "First time: pick a weight you could lift ${i.reps + 2} times." else if (e.timed || e.minutes) "First time: stop while it still looks tidy." else "First time: stop with two reps left in you.")
        val top = last.maxOf { it.kg }; val at = last.filter { it.kg >= top - .01f }; val low = at.minOf { it.reps }; val full = last.size >= i.sets && low >= i.reps
        val was = "Last time ${short(e, last)}."
        if (hold) return Try(if (first > 0 && top > 0) min(top, first) else top, min(low, i.reps).coerceAtLeast(1), "$was No more than that for now, and less on a tired day.")
        if (e.loaded && top > 0) return if (full && at.size >= min(i.sets, last.size)) Try(top + step(e, top), i.reps, "$was All of it done, so try ${kg(top + step(e, top))} kg.") else Try(top, i.reps, "$was Same weight, aim for ${i.reps} each.")
        if (!full) return Try(top, i.reps, "$was Aim for ${i.reps} ${e.word}.")
        val cap = when { e.minutes -> i.reps * 2; e.timed -> 120; else -> 30 }; val more = min(low + when { e.minutes -> 1; e.timed -> 5; else -> 1 }, max(cap, low))
        return Try(top, more, if (more == low) "$was That is plenty: swap it for a harder one when you like." else "$was Try $more ${e.word}.") }

    /** "3 × 10 at 12.5 kg", or "12, 10, 8" when the sets differ. */
    fun short(e: Ex, l: List<SetDone>): String { val same = l.all { it.reps == l[0].reps }; val kg = l.maxOf { it.kg }; val u = if (e.timed) " s" else if (e.minutes) " min" else ""
        if (e.unit == 'n') return e.say(1, l.sumOf { it.reps }); if (e.unit == 'c') return "${l.size} ${if (l.size == 1) "round" else "rounds"}"; if (e.timed && l.size == 1) return Ex.long(l[0].reps)
        return (if (same) (if (e.minutes && l.size == 1) "${l[0].reps}" else "${l.size} \u00d7 ${l[0].reps}") else l.joinToString(", ") { "${it.reps}" }) + u + if (kg > 0) (if (l.all { it.kg == kg }) " at ${kg(kg)} kg" else ", up to ${kg(kg)} kg") else "" }

    /** One number for how good a set was: the weight you could probably lift once, or simply the reps. */
    fun strength(s: SetDone) = if (s.kg > 0) s.kg * (1 + min(s.reps, 20) / 30f) else s.reps.toFloat()
    /** Exercises in [w] done better than ever before. The first time is not a record. */
    fun records(w: Workout, before: (String) -> List<SetDone>): List<Pair<Ex, SetDone>> = w.done.mapNotNull { (id, l) -> val e = Moves.of(id) ?: return@mapNotNull null; val old = before(id); val top = l.maxByOrNull { strength(it) } ?: return@mapNotNull null
        if (old.isEmpty() || strength(top) <= old.maxOf { strength(it) } + .01f) null else e to top }
}

/** The workout going on right now. Saved after every tap, so a closed app or a flat battery loses nothing. Times are the phone's clock. */
@Immutable
class Live(val session: Session, val day: Int, val start: Long, val last: Long, val at: Int, val sets: List<List<SetDone>>, val restTo: Long = 0, val rest: Int = 0) {
    fun copy(session: Session = this.session, last: Long = this.last, at: Int = this.at, sets: List<List<SetDone>> = this.sets, restTo: Long = this.restTo, rest: Int = this.rest) = Live(session, day, start, last, at, sets, restTo, rest)
    val item get() = session.items.getOrNull(at)
    fun full(i: Int) = sets[i].size >= session.items[i].sets
    val done get() = sets.sumOf { it.size }; val of get() = session.sets
    val over get() = session.items.indices.all { full(it) }
    /** The next exercise with sets left, looking forward first and then back at what was passed over. */
    fun next(): Int { val n = session.items.size; return (1..n).map { (at + it) % n }.firstOrNull { !full(it) } ?: at }
    /** Ticks off exercise [i]: the sets still open are done as [s]. If it was the one going on, it is on to the next, without a rest. */
    fun tick(i: Int, s: SetDone, now: Long): Live { val open = session.items[i].sets - sets[i].size; if (open <= 0) return this
        val y = copy(sets = sets.mapIndexed { k, x -> if (k == i) x + List(open) { SetDone(s.reps, s.kg, true) } else x }, last = now, restTo = 0, rest = 0); return if (i == at) y.copy(at = y.next()) else y }
    /** Takes the tick back, or the last set when every set was done one by one. */
    fun untick(i: Int) = copy(sets = sets.mapIndexed { k, x -> if (k != i) x else x.dropLastWhile { it.ticked }.let { if (it.size == x.size) x.dropLast(1) else it } }, at = i, restTo = 0, rest = 0)
    /** What is done of it, in words. */
    val tell get() = if (session.guided) "${session.items.indices.count { full(it) }} of ${session.items.size} ${session.mode.thing}s done" else "$done of $of sets done"
    /** Nobody touched it for hours: it was forgotten, and is not going on any more. */
    fun left(now: Long) = now - max(start, last) > LONG
    /** This workout without the hours it lay forgotten since [was], when somebody goes on with it after all. It then belongs to the day they do that. */
    fun after(was: Live?, today: Int): Live { val gap = if (was == null || was.start != start) 0L else last - was.last; return if (gap <= LONG) this else Live(session, today, if (session.guided) start else start + gap, last, at, sets, restTo, rest) }
    /** Minutes from the start to the last set. Forgetting to press Finish does not count as training. When exercises were ticked off after the fact the clock knows nothing, and the plan's own time is the better guess. */
    fun mins(aim: Aim): Int { if (session.guided) { val t = session.items.map { Flow.secs(it, session.pace) }; return (session.mins(aim) * session.items.indices.sumOf { (t[it] * sets[it].size / session.items[it].sets).toDouble() } / t.sum().coerceAtLeast(1f)).roundToInt().coerceIn(1, 240) }
        val clock = ((last - start) / 60_000f).roundToInt().coerceIn(1, 240); if (sets.none { l -> l.any { it.ticked } }) return clock
        val plan = (session.mins(aim) * done / of.coerceAtLeast(1).toFloat()).roundToInt(); return if (clock * 3 < plan) plan.coerceIn(1, 240) else clock }
    fun workout() = Workout(session.id, session.items.mapIndexed { i, x -> x.ex to sets[i] }.filter { it.second.isNotEmpty() })
    fun write(): String = JSONObject().put("s", Routine.json(session)).put("d", day).put("b", start).put("l", last).put("a", at).put("r", restTo).put("w", rest).put("x", JSONArray(sets.map { Workout.sets(it) })).toString()
    companion object {
        private const val LONG = 3 * 3_600_000L
        fun begin(s: Session, day: Int, now: Long) = Live(s, day, now, now, 0, s.items.map { emptyList() })
        fun read(s: String?): Live? = if (s.isNullOrBlank()) null else runCatching { val o = JSONObject(s); val x = o.getJSONArray("x"); Live(Routine.session(o.getJSONObject("s")), o.getInt("d"), o.getLong("b"), o.getLong("l"), o.getInt("a"), (0 until x.length()).map { Workout.sets(x.getJSONArray(it)) }, o.optLong("r"), o.optInt("w")).also { require(it.sets.size == it.session.items.size && it.sets.isNotEmpty() && it.at in it.sets.indices) } }.getOrNull()
    }
}
