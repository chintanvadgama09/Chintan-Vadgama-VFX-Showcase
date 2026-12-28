package cvapps.startrack.data

import cvapps.startrack.body.Move

/** Everything that is told about how an exercise goes besides its description: what happens right now and how to breathe with it, what people often get wrong, and what to search for to see real people do it. */
object Learn {
    /** What the figure is doing in [pose], in a few words, and how to breathe. [still] is whether it has got there. */
    fun says(e: Ex, m: Move, pose: Int, still: Boolean): Pair<String, String> { val n = m.poses.size; val k = pose % n; val last = k == n - 1
        flow(e)?.getOrNull(k)?.let { return it.name to if (it.inhale) IN else OUT }
        m.words.getOrNull(k)?.takeIf { it.isNotBlank() }?.let { w -> val i = w.indexOf(", breathe"); return if (i > 0) w.take(i) to w.drop(i + 2).cap() else w to ON }
        if (n == 1) return "Hold it" to ON; if (m.flow) return "Keep it going" to ON
        val hold = m.times[k * 2 + 1] >= 2f; val fills = m.filling == (k % 2 == 1)
        if (e.mode == Mode.Yoga || e.part == Part.Stretch) return if (n > 3) (if (k % 2 == 1) (if (still) "Stay for a moment" else "Slowly to the side") to OUT else "Back to the middle" to IN)
            else if (e.part in BREATHS) (if (fills) "Let the air in" else "Let it go") to if (fills) IN else OUT else if (k == 0) (if (still) "Get ready" else "Slowly back") to (if (m.filling) OUT else IN) else if (still && last) "Stay here" to CALM else (if (last) "Into the pose" else "Get into place") to (if (m.filling) IN else OUT)
        if (n > 2) return "Step ${k + 1} of $n" to ON
        return if (hold && k == 1 && still) "Hold it" to ON else if (m.lower) (if (k == 1) (if (hold) "Get into place" else "Slowly, you are in control") to IN else "Now with strength" to OUT) else if (k == 1) "Now with strength" to OUT else "Slowly back" to IN }
    private const val IN = "Breathe in"; private const val OUT = "Breathe out"; private const val ON = "Keep breathing"; private const val CALM = "Calm, deep breaths"
    private val BREATHS = setOf(Part.Breath, Part.Rest)
    private fun String.cap() = replaceFirstChar { it.uppercase() }
    private fun flow(e: Ex) = Yoga.FLOWS[if (e.id == "surya") "y.surya" else e.id]

    /** What each pose is called under its picture. */
    fun steps(e: Ex, m: Move): List<String> { flow(e)?.let { l -> return l.map { it.name } }; val n = m.poses.size; if (e.mode == Mode.Dance) return List(n) { i -> val a = m.beats * i + 1; val b = m.beats * (i + 1); if (b - a < 1f && a % 1 == 0f) "${a.toInt()}" else if (b < a) (if (a % 1 == 0f) "${a.toInt()}" else "and") else "${a.toInt()} to ${b.toInt()}" }
        return List(n) { i -> m.words.getOrNull(i)?.takeIf { it.isNotBlank() }?.substringBefore(", breathe") ?: if (n > 2) "${i + 1}" else if (i == 0) "Start" else if (e.mode == Mode.Yoga || m.times[3] >= 2f) "Hold" else if (m.lower) "Lowest point" else "End" } }

    /** What to type into YouTube to see real people do exactly this. */
    fun search(e: Ex): String = WORDS[e.id] ?: when { e.part == Part.Own -> "${e.name} exercise how to"; e.mode == Mode.Gym -> "${e.name} exercise proper form"; e.mode == Mode.Yoga -> "${e.name.replace(" at the wall", "")} ${e.aka} yoga".replace("Kursi", "Chair"); else -> "${e.name} ${Dance.rhythm(e.id).label} dance step tutorial" }
    fun video(e: Ex) = "https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(search(e), "UTF-8")
    /** Exercises whose name here is not what the world calls them. */
    private val WORDS: Map<String, String> by lazy { SEARCH.trim().lines().associate { it.substringBefore('|') to it.substringAfter('|') } }

    /** What often goes wrong, and what to do instead. */
    fun tips(e: Ex): List<String> = TIPS[e.id] ?: emptyList()
    private val TIPS: Map<String, List<String>> by lazy { val m = LinkedHashMap<String, MutableList<String>>(); for (l in WRONG.trim().lines()) for (id in l.substringAfter('|').trim().split(' ')) m.getOrPut(id) { ArrayList() } += l.substringBefore('|'); m }

    private const val SEARCH = """
inclpush|incline push ups on sofa proper form
declpush|decline push ups proper form
widepush|wide grip push ups proper form
kneepush|knee push ups proper form
dand|dand hindu push up proper form
baithak|baithak hindu squat proper form
slowpush|slow tempo push ups 3 seconds down
machpress|machine chest press proper form
cabpress|standing cable chest press proper form
bandpress|resistance band chest press standing proper form
bandfly|resistance band chest fly proper form
bandshoulder|resistance band shoulder press proper form
bandlat|resistance band lateral raise proper form
bandpull|resistance band pull apart proper form
bandrow|seated resistance band row proper form
bandpulldown|resistance band lat pulldown door anchor proper form
bandcurl|resistance band bicep curl proper form
bandpush|resistance band tricep pushdown door anchor
bandsquat|resistance band squat proper form
bandhinge|resistance band good morning exercise proper form
bandwalk|lateral band walk glutes proper form
bandlegcurl|lying resistance band leg curl
wallhold|wall handstand hold for beginners
planktap|plank shoulder taps proper form
dbrear|bent over reverse dumbbell fly proper form
revdeck|reverse pec deck machine rear delt proper form
yraise|prone y raise exercise proper form
snowangel|reverse snow angels exercise proper form
bagrow|backpack bent over row at home
bagcurl|backpack bicep curl at home
dbchest|chest supported dumbbell row proper form
dbrow|one arm dumbbell row proper form
machrow|seated row machine proper form
negpull|negative pull ups for beginners
strpull|straight arm lat pulldown cable proper form
chairdip|tricep dips on chair proper form
skull|skull crushers lying tricep extension proper form
closeb|close grip bench press proper form
sitstand|sit to stand exercise from chair
pistol|pistol squat to chair box for beginners
sldl|single leg deadlift bodyweight proper form
rdl|dumbbell romanian deadlift proper form
stepup|step ups exercise on chair or stairs proper form
dbstep|dumbbell step ups on bench proper form
kblunge|kettlebell goblet reverse lunge proper form
bblunge|barbell reverse lunge proper form
dblunge|dumbbell reverse lunge proper form
bridge|glute bridge proper form
dbbridge|dumbbell glute bridge proper form
walkout|glute bridge walkouts hamstring walkouts
slidecurl|towel sliding hamstring curl on floor
legcurl|lying leg curl machine proper form
legext|leg extension machine proper form
slcalf|single leg calf raise proper form
machcalf|calf press on leg press machine proper form
cabkick|cable glute kickback proper form
hollow|hollow body hold proper form
hangraise|hanging knee raises proper form
wheelroll|ab wheel rollout from knees proper form
dbtwist|weighted russian twist proper form
march|marching in place low impact cardio
shadowbox|shadow boxing workout for beginners
rope|skipping rope for beginners how to jump rope
treadwalk|incline treadmill walk proper form
treadrun|treadmill interval running for beginners
bikeride|exercise bike proper position for beginners
bikehard|stationary bike interval workout beginners
crosstrain|cross trainer elliptical proper form
doorchest|doorway chest stretch how to
worldstretch|world's greatest stretch lunge with rotation
surya|surya namaskar 12 steps for beginners
wallpush|wall push ups for beginners seniors
closewall|close grip wall push ups triceps
palmpress|isometric palm press chest exercise prayer squeeze
wallslide|wall slides wall angels shoulder exercise
standw|standing w raise shoulder blade squeeze exercise
bottleraise|front raise with water bottles at home
seatext|seated knee extension exercise chair
standcurl|standing hamstring curl holding chair
sidelegs|standing side leg raise holding chair
backkick|standing glute kickback holding wall
wallplank|wall plank forearm for beginners
kneelift|seated knee lifts chair core exercise
standside|standing side crunch elbow to knee
chairmarch|seated marching chair exercise
onelegstand|single leg stand balance exercise seniors
tandem|heel to toe walk balance exercise
calfstretch|standing calf stretch against wall
neckstretch|neck side stretch ear to shoulder
seattwist|seated spinal twist on chair
sidebend|standing side bend stretch arms overhead
sidelift|side lying leg raise hip abduction proper form
squeeze|glute sets gluteal squeeze exercise lying
pronelift|prone hip extension leg lift lying on stomach
slr|straight leg raise exercise for knee
quadset|quad set exercise towel under knee
seatcalf|seated heel raises chair exercise
toeraise|standing toe raises against wall tibialis
seatbox|seated boxing chair workout
y.arrive|sukhasana easy pose breathing how to sit
y.chair|chair yoga seated mountain pose breathing
y.neck|greeva sanchalana neck stretch yoga
y.shoulder|skandha sanchalana shoulder rotation yoga
y.side|urdhva hastottanasana side bend yoga
y.janu|janu shakti vikasaka knee movement yoga
y.chtada|chair yoga seated mountain pose raised arms
y.chcat|chair yoga seated cat cow
y.chside|chair yoga seated side bend
y.chmarch|chair yoga seated marching
y.chsun|chair sun salutation surya namaskar on chair
y.halfsun|half sun salutation ardha surya namaskar
y.moon|chandra namaskar moon salutation steps
y.parvata|adho mukha svanasana downward facing dog how to
y.chdog|half fold ardha uttanasana with chair yoga
y.sitstand|chair yoga sit to stand utkatasana
y.chwar|chair yoga warrior pose seated virabhadrasana
y.chtree|tree pose with chair support yoga
y.walltree|tree pose against wall for beginners yoga
y.plank|phalakasana plank pose yoga how to
y.lowplank|chaturanga dandasana how to for beginners
y.puppy|anahatasana puppy pose melting heart yoga
y.chfold|chair yoga seated forward fold
y.chhip|chair yoga seated pigeon figure four
y.chtwist|chair yoga seated twist
y.thread|parsva balasana thread the needle pose
y.cycle|pada sanchalanasana cycling yoga pose
y.oneleg|eka pada uttanasana single leg raise yoga
y.wind|pavanamuktasana wind relieving pose yoga
y.onewind|single leg pavanamuktasana knee to chest yoga
y.legstretch|supta padangusthasana with strap how to
y.figure4|supta kapotasana reclined figure four pigeon yoga
y.b.belly|diaphragmatic belly breathing how to
y.b.long|extended exhale breathing 4 8 for relaxation
y.b.nadi|anulom vilom pranayama how to
y.b.sheetali|sheetali pranayama cooling breath how to
y.b.box|sama vritti box breathing guided
y.dhyana|dhyana meditation for beginners guided
y.nidra|yoga nidra guided
y.parsva|side lying savasana pregnancy how to
y.chrest|chair yoga savasana relaxation
d.march|march in place dance warm up
d.step|step touch dance step tutorial for beginners
d.roll|shoulder rolls dance warm up
d.reach|reach and sway dance warm up side reach
d.heel|heel taps dance fitness step tutorial
d.hips|hip circles dance warm up tutorial
d.thumka|thumka dance step tutorial bollywood
d.bulb|bhangra light bulb pat the dog dance step
d.latka|bollywood latka jhatka shimmy dance step tutorial
d.hero|shah rukh khan bollywood signature steps tutorial
d.nazar|easy bollywood dance steps for beginners face and hand expressions
d.dhak|dhak dhak karne laga dance step tutorial
d.naagin|naagin dance step tutorial
d.matka|matki dance pot on head steps tutorial
d.taal|bollywood step touch clap dance tutorial beginners
d.bahein|shah rukh khan open arms pose dance step
d.hook|easy bollywood hook steps tutorial beginners
d.dhoom|dhoom machale dance step tutorial
d.dhamaal|bhangra dhamaal step tutorial
d.phuman|bhangra phumaniya step tutorial
d.chaal|bhangra punjabi chaal step tutorial
d.jhummar|jhummar bhangra step tutorial
d.chaffa|bhangra chaffa step tutorial
d.mirza|bhangra mirza step tutorial
d.faslan|bhangra faslan step tutorial
d.morni|bhangra morni step tutorial
d.luddi|bhangra luddi step tutorial
d.dhamaalj|bhangra dhamaal jumping step tutorial
d.punjab|bhangra punjab step tutorial jump
d.betaali|be taali garba steps tutorial
d.trantaali|tran taali garba steps tutorial
d.dodhiyu|dodhiyu garba steps tutorial
d.hinch|hinch garba steps tutorial
d.popat|popatiyu garba steps tutorial
d.garba|basic garba steps for beginners tutorial
d.fudardi|garba spin turn chakkar step tutorial
d.dandiya|dandiya raas steps for beginners tutorial
d.raas|dandiya raas basic steps tutorial
d.raaslow|dandiya raas easy steps tutorial
d.merengue|merengue basic step tutorial zumba
d.salsa|salsa basic step solo tutorial beginners
d.cumbia|cumbia basic step tutorial zumba
d.reggae|reggaeton stomp step tutorial zumba
d.chacha|cha cha basic step solo tutorial beginners
d.mambo|mambo basic step tutorial aerobics
d.grape|grapevine step tutorial
d.vstep|v step aerobics tutorial
d.box|box step jazz square tutorial beginners
d.knee|knee pull down aerobic step standing knee lift
d.kick|step kick aerobics dance fitness tutorial
d.squat|squat and reach overhead dance fitness
d.twist|how to do the twist dance tutorial
d.jack|low impact jumping jacks side taps
d.jumpjack|jumping jacks how to
d.sway|slow sway dance cool down
d.breath|cool down deep breathing arms up dance workout
d.side|standing side stretch cool down
d.chest|chest opener and hug stretch cool down
d.shake|shake it out cool down exercise
"""

    // The mistake, what to do instead | who makes it
    private const val WRONG = """
Hips sagging or sticking up. Stay one straight line from head to heels.|pushup widepush declpush inclpush wallpush closewall y.plank y.lowplank
Elbows straight out to the sides. About 45 degrees is kinder to your shoulders.|pushup inclpush declpush kneepush slowpush wallpush dbbench dbfloor kbfloor machpress cabpress bandpress
Bending at the hips. Stay straight from your knees to your head.|kneepush slowpush
Head hanging down. Look at the floor a little in front of your hands.|widepush declpush
Elbows drifting out wide. They brush along your ribs.|diamond closewall closeb y.lowplank
Forcing it when your wrists hurt. Move your hands a little further apart.|diamond
Rushing it. Swoop down, chest up, and take the same calm way back.|dand
Letting your hips drop hard at the end. Your thighs stay off the floor.|dand
Wrists bending back. Keep them straight above your elbows.|bbbench bbincl closeb kbfloor kbpress
Bouncing the bar off your chest. Touch it lightly and press.|bbbench bbincl
Lower back lifting off the bench. Keep your feet flat and your belly tight.|dbbench dbincl bbincl dbfly
Shoulders rolling forward as you push. Keep your shoulder blades back.|machpress cabpress bandpress dbincl
Bouncing your arms off the floor. Pause there for a moment.|dbfloor kbfloor floorfly
Elbows bending and stretching as you go. Keep the same small bend all the way.|dbfly floorfly cabfly bandfly pecdeck
Opening too far. Stop at a gentle stretch across your chest.|cabfly bandfly pecdeck
Shoulders creeping up to your ears. Push down and stay tall.|chestdip bardip chairdip
Going too deep. Stop when your upper arms are level.|chestdip bardip chairdip
Hips dropping. Keep them high, so your shoulders do the work.|pike
Hips rocking from side to side. Set your feet wider and move slower.|planktap
Bent elbows. Lock them and push yourself tall.|wallhold
Holding your breath. Count it out loud if that helps.|wallhold wallsit hollow squeeze quadset palmpress
Leaning back to get the weight up. Squeeze your glutes and pull your ribs down.|dbpress arnold bbpress bandshoulder kbpress
Lower back leaving the pad. Take less weight.|machshoulder
Stopping halfway. Press until your arms are long.|dbpress machshoulder bandshoulder
Turning and pressing apart from each other. It is one smooth move.|arnold
Bar far out in front. It goes up close to your face.|bbpress
Big fast circles. Small and slow ones burn more and are kinder.|armcircle
Shoulders up at your ears. Keep them low.|armcircle bandpull dbrear revdeck facepull standw wallslide y.sphinx y.cobra
Swinging the weight up. If you have to, it is too heavy.|dblat cablat bandlat bottleraise dbrear
Hands higher than your elbows. Lead with your elbows.|dblat cablat bandlat
Looking up. Eyes on the floor, neck long.|yraise snowangel superman pronelift y.locust birddog
Jerking up. Rise slowly and only a little.|superman y.locust pronelift
Elbows dropping. Keep them as high as your hands.|facepull
Leaning back as you pull. Only your arms move.|bandpull facepull revdeck
Rounding your back. Chest proud, back long.|bagrow bbrow dbrow kbrow goodm rdl bbrdl deadlift kbdeadlift swing bandhinge sldl
Jerking the weight up with your body. Slow it down or go lighter.|bagrow bbrow dbrow kbrow dbchest
Rocking back and forth. Your upper body stays still.|cabrow machrow bandrow
Pulling with your hands only. Think of your elbows going back.|cabrow machrow bandrow invrow dbchest
Hips sagging as you pull. Stay as stiff as a board.|invrow
Arms sinking to the floor. Let them hover all the way.|snowangel
Going only halfway down. Straighten your arms every time.|pullup chinup
Kicking and swinging. Cross your feet and stay still.|pullup chinup hangraise
Dropping the last bit. Keep braking until your arms are straight.|negpull
Leaning far back and pulling with your weight. Go lighter.|pulldown bandpulldown
Pulling the bar behind your neck. It belongs in front of you.|pulldown
Ribs and lower back lifting. Go less far behind your head.|dbpullover
Bending your elbows. Keep your arms long and pull from your armpits.|strpull
Swinging your back. If you have to, it is too heavy.|bagcurl dbcurl hammer bbcurl cabcurl bandcurl
Elbows sliding forward. Pin them to your sides.|bagcurl dbcurl hammer bbcurl cabcurl bandcurl
Upper arms coming forward. They hang still, only your elbows bend.|inclcurl
Elbows opening out to the sides. Keep them where they are.|dbext skull
Arching your lower back. Squeeze your belly and glutes.|dbext cabkick donkey backkick
Upper arms dropping. Only your elbows move.|kick
Elbows leaving your sides. Keep them pinned.|pushdown bandpush
Leaning your weight on it. Stand tall and push with your arms.|pushdown bandpush
Knees falling in. Push them out over your toes.|squat sitstand jumpsquat dbsquat goblet bbsquat frontsquat bandsquat legpress pistol y.utkata y.goddess y.garland d.squat
Heels coming up. Sit back into them.|squat dbsquat goblet bbsquat frontsquat bandsquat
Falling onto the chair. Brake all the way down.|sitstand pistol y.sitstand
Dropping fast into the bottom. Find a calm rhythm.|baithak
Landing with stiff legs. Land softly and sink right in.|jumpsquat jacks skater d.dhoom d.punjab d.dhamaalj d.jumpjack
Locking your knees at the top. Keep them a little bent.|legpress
Hips rolling off the pad. Lower only as far as your back stays flat.|legpress
Squatting instead of bending. Your hips go back, your knees bend only a little.|goodm rdl bbrdl bandhinge swing pullthrough
Opening your hip to the side. Both hip bones face the floor.|sldl y.vira3
The bar drifting away from your legs. Keep it close all the way.|deadlift bbrdl
Leaning back at the top. Stand tall, that is enough.|deadlift kbdeadlift pullthrough
Lifting the bell with your arms. The push comes from your hips.|swing
Swinging up past a straight line. Stop when your body is level.|backext
Front knee falling in. It follows your toes.|splitsquat revlunge stepup walklunge dblunge bulgarian dbstep kblunge bblunge sidelunge y.vira1 y.vira2 y.angle y.anjaney y.chwar
Too short a step. Your front heel should stay down.|splitsquat revlunge walklunge dblunge bulgarian kblunge bblunge
Pushing off with the foot on the floor. Let the upper leg do it.|stepup dbstep
Heel of the bent leg lifting. Sit back into that hip.|sidelunge
Pushing up with your lower back. Tuck your hips first and squeeze your glutes.|bridge slbridge dbbridge hipthrust walkout y.setu
One hip dropping. Keep both level.|slbridge
Looking at the ceiling. Tuck your chin, so your ribs stay down.|hipthrust
Swinging the leg. Lift it slowly and stop where your back stays still.|donkey cabkick backkick sidelegs sidelift
Feet coming together. Keep the band tight at every step.|bandwalk
Rocking your upper body from side to side.|bandwalk sidelegs
Hips dropping as your feet move away. Take smaller steps.|walkout slidecurl
Hips lifting off. Press them down.|legcurl bandlegcurl
Letting it snap back. Three seconds down.|legcurl legext bandlegcurl
Hands pushing on your thighs. Let your legs do it.|wallsit
Feet too close to the wall. Your knees stay above your ankles.|wallsit
Kicking the weight up. Lift slowly and pause.|legext
Bouncing. Pause at the top and at the bottom.|calf slcalf dbcalf bbcalf machcalf seatcalf
Rolling onto the outside of your feet. Press through your big toes.|calf slcalf dbcalf bbcalf machcalf
Hips sagging. Squeeze your belly and your glutes.|plank wallplank sideplank y.sideplank climber
Holding your breath. Short, calm breaths all the way.|plank wallplank sideplank y.plank y.boat y.crow
Pulling on your neck. Elbows wide, chin off your chest.|crunch bicycle standside
Sitting all the way up. Only your shoulders leave the floor.|crunch
Lower back lifting off the floor. Go less far.|deadbug hollow legraise y.legs y.cycle
Rushing. Slow is harder and better.|deadbug bicycle birddog clam
Hips bobbing up and down. Keep them low and level.|climber
Lower back sagging. Roll out less far.|wheelroll
Sitting back with your hips. They stay still, your ribs go down.|cabcrunch
Swinging your legs. Lift with your belly and lower slowly.|hangraise legraise
Hips opening to the side. Imagine a glass of water on your lower back.|birddog donkey
Only your arms moving. Turn your chest with them.|twist dbtwist
Rounding your back. Sit tall and lean back a little.|twist dbtwist y.boat
Leaning to one side. Walk as if a string pulls you up.|farmer
Letting the pull turn you. Your belly button faces forward.|pallof
Leaning back to lift your knees. Stay tall.|march highknees d.march chairmarch kneelift y.chmarch
Landing on your heels. Stay light on the balls of your feet.|highknees rope
Locking your elbow at the end of a punch. Keep it soft.|shadowbox seatbox
Hands dropping. They come back to your chin every time.|shadowbox seatbox
Knee falling in as you land. It stays over your foot.|skater
Hips sagging when your feet go back. Tighten your belly first.|burpee
Jumping too high. A finger's width off the floor is enough.|rope
Holding on to the rails. That takes the work away.|treadwalk treadrun
Seat too low. Your knee should be almost straight at the bottom.|bikeride bikehard
Leaning on the handles. Stand tall.|crosstrain
Moving only your neck. The wave goes through your whole back.|catcow y.cat y.chcat
Bouncing. Ease into it and stay.|seatfold doorchest calfstretch worldstretch y.paschim y.titli
Forcing your hips down. Put a cushion on your heels.|childpose y.balasana y.shashanka y.vajra
Arching your lower back. Tuck your hips under first.|hipflexor y.anjaney
Rounding your back to get further. Fold from your hips and soften your knees.|seatfold y.hasta y.wide y.paschim y.janushir y.wideseat y.chfold y.danda
Pushing up with straight arms. Your back does the lifting.|cobra y.cobra
Heels forced down with a round back. Long back first, heels later.|downdog y.parvata
Weight on your neck. It rests on your shoulder and the side of your head.|thread y.thread
Rushing. One calm breath for every move.|surya y.surya y.halfsun y.moon y.chsun
Back arching off the wall. Pull your ribs in.|wallslide
Leaning back as your leg goes up. Sit tall.|seatext kneelift
Knee drifting forward. Both knees stay side by side.|standcurl
Looking at your feet. Pick one point ahead and keep your eyes there.|onelegstand tandem y.tree y.walltree y.chtree y.ekapada y.eagle y.dancer y.halfmoon d.fudardi
Back heel lifting. Press it down and lean in from there.|calfstretch
Pulling on your head with your hand. Its own weight is enough.|neckstretch y.neck
Shoulder coming up to meet your ear. Let it hang.|neckstretch y.neck
Turning from your neck. The turn starts at your belly.|seattwist y.chtwist y.vakra y.matsyendra y.lyingtwist y.kati
Leaning forward as you bend. Move as if between two walls.|sidebend y.side y.chside y.trikona d.side
Hips rolling back as your knee opens. Keep them stacked.|clam sidelift
Knee bending on the way up. Tighten your thigh first.|slr y.oneleg
Rocking with your hips. Only your feet move.|toeraise
Foot pressing against the side of your knee. Above or below it, never on it.|y.tree y.walltree
Dropping your head back. Keep your neck long.|y.halfwheel y.camel y.halfcamel y.puppy
Bending only in your lower back. Lift your chest first.|y.halfwheel y.camel y.halfcamel y.bow y.dancer
Hand pushing hard on your shin or knee. Just rest it there.|y.trikona y.angle
Leaning back as you reach. Ribs in, weight in the middle of your feet.|y.tada y.chtada y.vira1
Upper body leaning over the front leg. Keep it above your hips.|y.vira2
Knees pressed down with your hands. Let them sink by themselves.|y.bhadra y.titli y.lyingbutterfly
Forcing the bind. Use a towel between your hands.|y.cowface
Pulling with your arms. Press your feet into your hands instead.|y.bow
Turning your head while you are up there. Look straight at the ceiling.|y.sarvanga y.hala y.setu
Weight on your head. Your elbows carry you.|y.matsya
Tensing your shoulders. Let them melt into the floor.|y.happybaby y.legstretch y.figure4 y.wind y.onewind y.viparita
Slumping. Sit tall, as if a thread pulled you up by the top of your head.|y.arrive y.chair y.dhyana y.vajra y.b.bhramari y.b.nadi
Shrugging as you circle. Big, slow circles with your neck long.|y.shoulder
Knees falling towards each other. They point where your toes point.|y.janu
Head hanging or looking ahead. Your ears stay level with your arms.|y.chdog
Ribs and lower back pushing forward. Draw your lower ribs in as your arms go up.|y.frog y.chwar
Ankle resting right on the knee. Put it just above and keep that foot flexed.|y.chhip y.figure4
Legs swinging up. Bend your knees first and lift them slowly.|y.halfplough
Forcing big breaths. They should feel easy.|y.b.belly y.b.long y.b.ujjayi y.b.box y.b.sheetali y.b.nadi
Moving your shoulders and chest. Only your belly pumps.|y.b.kapal
Carrying on when you feel dizzy. Stop and breathe normally.|y.b.kapal y.b.bhastrika
Trying to stop thinking. Notice the thought and come back to your breath.|y.dhyana
"""
}
