package cvapps.startrack.data

import java.util.Random
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Yoga: the poses, breathing exercises and rests, and how a class is put together from them. Who should leave a pose out follows the cautions in the Common Yoga Protocol
 * of the Ministry of Ayush; what a pose asks of each joint is in [Load]. Headstands are left out on purpose: too much can go wrong without a teacher in the room.
 */
object Yoga {
    /** Parts where holding on longer is not the point. */
    val STILL = setOf(Part.Breath, Part.Rest)
    val all: List<Ex> by lazy { LIST.trim().lines().map { l -> val f = l.split('|'); Ex(f[0], f[1], Part.valueOf(f[4]), listOf(""), f[5].toInt(), f[8], f[6][0], f[11], f[2], f[3], f[9], f[10]) } }
    private val base: Map<String, Int> by lazy { LIST.trim().lines().associate { l -> l.split('|').let { it[0] to it[7].toInt() } } }
    /** The order of the list is the order of a class: loosening, standing, sitting, lying, breathing, rest. */
    private val place: Map<String, Int> by lazy { all.withIndex().associate { it.value.id to it.index } }
    /** Only for people who need the easier way. */
    private val EASIER = setOf("y.walltree", "y.halfsun", "y.sitstand")

    // id | name | in English | for the Hindi voice | part | level | unit | seconds or rounds | figure | leave out for | good for | how
    private const val LIST = """
y.arrive|Settle in|Sit and arrive|आराम से बैठें|Loosen|1|s|45|yseat||C|Sit on the floor, on a cushion or against a wall. Close your eyes, let your shoulders drop, and follow a few slow breaths.
y.chair|Sit tall|Arrive on a chair|कुर्सी पर सीधे बैठें|Loosen|1|s|45|ychseat||C|Sit at the front of a steady chair, both feet flat. Close your eyes and follow a few slow breaths.
y.neck|Greeva Sanchalana|Neck stretches|ग्रीवा संचालन|Loosen|1|s|40|yneck||PC|Breathe out and let one ear sink towards the shoulder. Breathe in and come up, then the other side. Never roll the head back.
y.shoulder|Skandha Sanchalana|Shoulder circles|स्कंध संचालन|Loosen|1|s|40|yshoulder||PA|Fingertips on your shoulders. Draw big circles with your elbows, half the time forwards and half backwards.
y.side|Urdhva Hastottanasana|Swaying side bend|ऊर्ध्व हस्तोत्तानासन|Loosen|1|s|40|ysidebend||FP|Fingers locked, arms overhead. Breathe out and bend to one side, breathe in and come up. Both sides of the waist stretch in turn.
y.kati|Kati Chakrasana|Standing waist twist|कटि चक्रासन|Loosen|1|s|40|ytwiststand||BP|Feet apart. Swing your arms round to one side and look over that shoulder, then the other. Let the breath set the pace.
y.janu|Janu Shakti Vikasaka|Easy knee bends|जानु शक्ति विकासक|Loosen|1|s|40|yhalfsquat||L|Arms in front. Breathe out and bend your knees halfway, breathe in and stand up tall.
y.cat|Marjaryasana|Cat and cow|मार्जरी आसन|Loosen|1|s|45|catcow|f|PF|On all fours. Breathe in and let your belly sink, breathe out and round your back like a cat.
y.titli|Titli Asana|Butterfly flutter|तितली आसन|Loosen|1|s|40|ybutterfly|f|LF|Soles of the feet together, hands around them. Let your knees bounce up and down like wings, small and easy.
y.chtada|Kursi Tadasana|Seated reach|कुर्सी ताड़ासन|Loosen|1|s|40|ychtada||P|Sit tall. Breathe in and reach both arms up, breathe out and bring them back to your knees.
y.chcat|Kursi Marjaryasana|Seated cat and cow|कुर्सी मार्जरी आसन|Loosen|1|s|45|ychcat||PF|Hands on your knees. Breathe in and open your chest, breathe out and round your back.
y.chside|Kursi Parsvasana|Seated side bend|कुर्सी पार्श्वासन|Loosen|1|s|40|ychside||FP|Arms overhead. Lean to one side as you breathe out, come up as you breathe in, then the other side.
y.chmarch|Kursi Pada Sanchalana|Seated march|कुर्सी पाद संचालन|Loosen|1|s|40|chairmarch||S|Lift one knee after the other and swing your arms. Keep your back away from the back rest.
y.chsun|Kursi Surya Namaskar|Sun salutation on a chair|कुर्सी सूर्य नमस्कार|Sun|1|n|4|ychsun|z|SF|Eight moves on a chair, one breath each: reach up, fold, hug a knee, and back.
y.halfsun|Ardha Surya Namaskar|Half sun salutation|अर्ध सूर्य नमस्कार|Sun|1|n|4|halfsun|z|SF|Seven moves on your feet, one breath each. Bend your knees as much as you like, hands on your shins or the floor.
y.surya|Surya Namaskar|Sun salutation|सूर्य नमस्कार|Sun|1|n|4|sun|phzvfmu|SAF|Twelve moves, one breath each. The leg that steps back changes every round, so do an even number.
y.moon|Chandra Namaskar|Moon salutation|चंद्र नमस्कार|Sun|2|n|2|moon|z|CLF|A slower round for the evening: side bends, goddess, triangles, and back to standing.
y.tada|Tadasana|Palm tree|ताड़ासन|Stand|1|s|30|ytada||POF|Fingers locked, palms to the sky. Breathe in and grow taller. Lift your heels only if you feel steady.
y.utkata|Utkatasana|Chair pose|उत्कटासन|Stand|1|s|25|ychairpose|ph|LSA|Sit back as if onto a chair, arms up along your ears. Weight in your heels, and keep breathing.
y.hasta|Pada Hastasana|Standing forward fold|पाद हस्तासन|Stand|1|s|30|yfoldstand|zhp|FC|Breathe out and fold from your hips, knees soft. Let your head and arms hang. Come up slowly.
y.halfwheel|Ardha Chakrasana|Half wheel|अर्ध चक्रासन|Stand|1|s|20|yhalfwheel|zph|P|Hands on your lower back, elbows in. Breathe in, lift your chest and lean back a little. Look up, do not drop your head.
y.trikona|Trikonasana|Triangle|त्रिकोणासन|Stand|1|t|30|ytriangle|z|FLP|Feet wide, front foot turned out. Reach sideways, one hand to your shin, the other to the sky. Both legs stay long.
y.vira1|Virabhadrasana 1|Warrior one|वीरभद्रासन एक|Stand|1|t|30|ywar1|hp|LSO|A long step forward, front knee bent over the ankle, back leg strong. Arms up, chest lifted.
y.vira2|Virabhadrasana 2|Warrior two|वीरभद्रासन दो|Stand|1|t|30|ywar2||LAO|Feet wide, front knee bent over the ankle. Arms out level with your shoulders. Look over your front hand.
y.anjaney|Anjaneyasana|Low lunge|अंजनेयासन|Stand|1|t|30|ylowlunge|f|LFP|One foot forward, the other knee on the floor, on a folded blanket. Let your hips sink forward, then lift your arms and chest.
y.goddess|Utkata Konasana|Goddess|उत्कट कोणासन|Stand|1|s|30|ygoddess||LS|Feet wide, toes out. Sink down with a straight back, knees over your toes, elbows bent like a cactus.
y.angle|Utthita Parsvakonasana|Side angle|उत्थित पार्श्वकोणासन|Stand|2|t|30|yangle||LFB|From warrior two, rest your forearm on the front thigh and reach the other arm over your ear. One long line from foot to hand.
y.wide|Prasarita Padottanasana|Wide forward fold|प्रसारित पादोत्तानासन|Stand|1|s|35|ywidefold|zph|FLC|Feet wide apart. Hands on your hips, fold with a long back, then hands to the floor or a chair.
y.garland|Malasana|Garland squat|मालासन|Stand|2|s|35|ygarland|fv|LF|Feet a little wider than your hips. Sink all the way down and press your knees open with your elbows. A folded towel under your heels helps.
y.parvata|Adho Mukha Svanasana|Downward dog|अधोमुख श्वानासन|Stand|1|s|30|downdog|phzf|FAL|Hands and feet down, hips high. Bend your knees and make your back long first, then let the heels sink.
y.chdog|Ardha Uttanasana|Half fold at a chair|कुर्सी के सहारे अर्ध उत्तानासन|Stand|1|s|30|ychdog||PF|Hands on the back or seat of a steady chair. Walk your feet back until your back is long and level.
y.sitstand|Kursi Utkatasana|Sit and stand|कुर्सी से उठें और बैठें|Stand|1|s|40|sitstand||LSO|Stand up from the chair as you breathe out, sit down slowly as you breathe in. Push with your hands if you need to.
y.chwar|Kursi Virabhadrasana|Warrior on a chair|कुर्सी वीरभद्रासन|Stand|1|t|25|ychwarrior|h|LO|Sit sideways at the front of the chair, one knee bent, the other leg long behind you. Reach up.
y.chtree|Kursi Vrikshasana|Tree at a chair|कुर्सी के सहारे वृक्षासन|Steady|1|t|20|ychtree||OL|One hand on the back of the chair. Lift one foot a little off the floor and stand tall on the other leg.
y.ekapada|Eka Padasana|One-leg stand|एक पादासन|Steady|1|t|25|onelegstand||O|Next to a wall, one hand on it. Lift one knee and stand tall. Let go for a moment when it feels easy.
y.walltree|Vrikshasana at the wall|Tree at the wall|दीवार के सहारे वृक्षासन|Steady|1|t|25|ywalltree||OL|One hand on a wall. Rest the sole of one foot on your calf, never on the knee. Look at one point that does not move.
y.tree|Vrikshasana|Tree|वृक्षासन|Steady|1|t|30|ytree|z|OL|Sole of one foot on the calf or thigh of the other leg, never on the knee. Palms together overhead. Look at one point.
y.eagle|Garudasana|Eagle|गरुड़ासन|Steady|2|t|25|yeagle|zo|OAL|Wrap one leg over the other and one arm under the other, knees bent. Lift your elbows and keep your eyes still.
y.dancer|Natarajasana|Dancer|नटराजासन|Steady|3|t|25|ydancer|zov|OPF|Hold one foot behind you and reach the other arm forward. Press the foot into your hand and open like a bow.
y.vira3|Virabhadrasana 3|Warrior three|वीरभद्रासन तीन|Steady|3|t|20|ywar3|zohpv|OLP|Tip forward on one leg until your back, arms and other leg are one level line.
y.halfmoon|Ardha Chandrasana|Half moon|अर्ध चंद्रासन|Steady|3|t|20|yhalfmoon|zov|OLB|From triangle, one hand on a block or a pile of books. Lift the back leg level and open your chest to the side.
y.sideplank|Vasisthasana|Side plank|वशिष्ठासन|Steady|2|t|20|sideplank|fvphu|BAO|On one forearm or hand, body in one line. The lower knee may rest on the floor.
y.crow|Kakasana|Crow|काकासन|Steady|3|s|15|ycrow|zofvphym|AOB|Squat, hands down, knees on the backs of your arms. Lean forward until your feet get light. Put a cushion in front of your face.
y.danda|Dandasana|Staff|दंडासन|Sit|1|s|25|ystaff|f|P|Legs long, hands beside your hips. Grow taller with every breath in. Sit on a folded blanket if your back rounds.
y.bhadra|Bhadrasana|Bound angle|भद्रासन|Sit|1|s|40|ybutterfly|f|LFC|Soles of the feet together, knees falling open by themselves. Long back, and hold your feet or ankles.
y.vajra|Vajrasana|Thunderbolt|वज्रासन|Sit|1|s|40|yvajra|fv|C|Kneel and sit on your heels, back tall, hands on your thighs. Good after a meal too. A cushion between heels and hips makes it easier.
y.janushir|Janu Shirshasana|Head to knee|जानु शीर्षासन|Sit|1|t|35|yheadknee|f|FLC|One leg long, the other foot against that thigh. Fold over the long leg with a long back. The shin is far enough.
y.paschim|Paschimottanasana|Seated forward fold|पश्चिमोत्तानासन|Sit|1|s|40|fold|f|FC|Legs long. Fold from your hips and hold your shins, ankles or feet. Every breath out sinks a little deeper.
y.wideseat|Upavistha Konasana|Wide seated fold|उपविष्ट कोणासन|Sit|2|s|40|ywideseat|f|LF|Legs wide, knees to the ceiling. Walk your hands forward with a long back and stop where it pulls.
y.cowface|Gomukhasana|Cow face|गोमुखासन|Sit|2|t|30|ycowface|f|FPA|One knee over the other. One elbow up, one down, and let your hands find each other behind your back. A towel closes the gap.
y.boat|Naukasana|Boat|नौकासन|Sit|1|s|20|yboat|phfmu|B|Lean back a little, chest up, legs off the floor. Bend your knees if your back rounds. Keep breathing.
y.halfcamel|Ardha Ushtrasana|Half camel|अर्ध उष्ट्रासन|Sit|1|s|25|yhalfcamel|zf|P|Kneel tall, hands on your lower back, fingers down. Breathe in, lift your chest and lean back a little.
y.camel|Ushtrasana|Camel|उष्ट्रासन|Sit|2|s|25|ycamel|hzfpu|PF|Kneel, hips over your knees. Lift your chest and reach for your heels one hand at a time. Your neck stays long.
y.frog|Uttana Mandukasana|Raised frog|उत्तान मंडूकासन|Sit|2|s|30|yfrog|f|PA|Kneel with your knees wide and toes together. Cross your forearms behind your head, hands on the opposite shoulder blades.
y.shashanka|Shashankasana|Hare|शशांकासन|Sit|1|s|40|child|f|CFP|From kneeling, fold forward with your arms long and your forehead down. Let your back widen with every breath.
y.chfold|Kursi Uttanasana|Seated fold on a chair|कुर्सी पर आगे झुकें|Sit|1|s|30|ychfold|zph|FC|Feet wide. Slide your hands down your shins and let your back hang. Come up slowly, head last.
y.chhip|Kursi Kapotasana|Chair pigeon|कुर्सी कपोतासन|Sit|1|t|30|ychhip||LF|One ankle on the other knee. Sit tall, then lean forward a little until you feel it in your hip.
y.chtwist|Kursi Vakrasana|Chair twist|कुर्सी वक्रासन|Turn|1|t|25|ychairtwist||P|Sit tall, turn, and hold the back rest. Grow as you breathe in, turn a little as you breathe out.
y.vakra|Vakrasana|Seated twist|वक्रासन|Turn|1|t|30|ytwist|fm|PB|One leg long, the other foot beside its knee. Hug that knee, turn towards it, one hand behind you. Lead with your chest, not your neck.
y.matsyendra|Ardha Matsyendrasana|Half lord of the fishes|अर्ध मत्स्येन्द्रासन|Turn|2|t|30|yfishtwist|fm|PB|Like the seated twist, but with the lower leg folded in too. Both hips stay heavy.
y.thread|Parsva Balasana|Thread the needle|पार्श्व बालासन|Turn|1|t|30|thread|f|PFC|On all fours, slide one arm under the other and rest on that shoulder and the side of your head.
y.makara|Makarasana|Crocodile|मकरासन|Prone|1|s|40|ycroc|f|CP|Lie on your front, forehead on your folded arms, legs apart. Feel your belly press into the floor as you breathe in.
y.sphinx|Sarala Bhujangasana|Sphinx|सरल भुजंगासन|Prone|1|s|35|ysphinx|f|PC|On your front, elbows under your shoulders. Let your chest rise, and keep your bottom soft.
y.cobra|Bhujangasana|Cobra|भुजंगासन|Prone|1|s|25|cobra|fu|P|Hands beside your chest. Breathe in and lift your chest with your back, not with your hands. Your navel stays near the floor.
y.locust|Shalabhasana|Locust|शलभासन|Prone|1|s|20|ylocust|phfu|PBL|On your front, arms along your body. Breathe in and lift chest and legs. Long, not high.
y.plank|Phalakasana|Plank|फलकासन|Prone|1|s|25|yplank|phfu|BA|Hands under your shoulders, one straight line from head to heels. Knees down is fine. Do not hold your breath.
y.lowplank|Chaturanga Dandasana|Low plank|चतुरंग दंडासन|Prone|3|s|15|pushup|phfvou|AB|From plank, lower halfway with your elbows close to your ribs, and stay. Then press back up.
y.puppy|Anahatasana|Melting heart|अनाहतासन|Prone|1|s|35|ypuppy|f|PFC|On all fours, walk your hands forward and let your chest sink. Your hips stay over your knees.
y.bow|Dhanurasana|Bow|धनुरासन|Prone|2|s|20|ybow|phfmvu|PF|On your front, hold your ankles. Press your feet back into your hands so chest and thighs lift. Breathe into your belly.
y.balasana|Balasana|Child's pose|बालासन|Prone|1|s|30|child|f|CP|Sit back on your heels, forehead down, arms long or beside you. This is a rest: take it whenever you like.
y.setu|Setu Bandhasana|Bridge|सेतुबंधासन|Supine|1|s|30|bridge|f|PL|On your back, knees bent. Press your feet down and roll up, hips last. Roll down one bone at a time.
y.cycle|Pada Sanchalanasana|Cycling|पाद संचालनासन|Supine|1|s|30|ycycle|fmu|BS|On your back, cycle slowly in the air. Lower back on the floor. Change direction halfway.
y.oneleg|Eka Pada Uttanasana|One raised leg|एक पाद उत्तानासन|Supine|1|t|25|yoneleg|f|BL|On your back, lift one straight leg as you breathe in, and hold. The other stays long, or bent if your back complains.
y.legs|Uttana Padasana|Raised legs|उत्तान पादासन|Supine|2|s|20|yraisedlegs|phfmu|B|On your back, both legs a hand above the floor to halfway up. Your lower back stays down. Never hold your breath.
y.halfplough|Ardha Halasana|Legs to the sky|अर्ध हलासन|Supine|1|s|25|yhalfplough|phfmu|BL|On your back, both legs straight up. Press your palms down. One leg at a time is fine.
y.wind|Pavanamuktasana|Wind release|पवनमुक्तासन|Supine|1|s|35|ywind|f|CB|Hug both knees to your chest and rock a little from side to side. Your head stays down.
y.onewind|Eka Pada Pavanamuktasana|One knee to the chest|एक पाद पवनमुक्तासन|Supine|1|t|25|yonewind|f|LC|Hug one knee, the other leg long. The front of the long leg opens.
y.legstretch|Supta Padangusthasana|Lying leg stretch|सुप्त पादांगुष्ठासन|Supine|1|t|35|ylegstretch|f|FL|One leg up, hold behind the thigh or use a towel round the foot. Straighten it as far as it likes.
y.figure4|Supta Kapotasana|Figure four|सुप्त कपोतासन|Supine|1|t|35|yfigure4|f|LF|On your back, one ankle on the other knee. Draw that thigh towards you until you feel it in your hip.
y.happybaby|Ananda Balasana|Happy baby|आनंद बालासन|Supine|1|s|35|yhappybaby|f|LFC|On your back, hold your feet or shins and let your knees sink beside your ribs. Rock gently.
y.lyingtwist|Supta Matsyendrasana|Lying twist|सुप्त मत्स्येन्द्रासन|Supine|1|t|35|ysupinetwist|f|PC|On your back, knees bent, arms wide. Let both knees sink to one side and look the other way.
y.lyingbutterfly|Supta Baddha Konasana|Lying butterfly|सुप्त बद्ध कोणासन|Supine|1|s|50|ylyingbutterfly|f|CLF|On your back, soles of the feet together, knees falling open. Cushions under your knees make it lovely.
y.viparita|Viparita Karani|Legs up the wall|विपरीत करणी|Invert|1|s|70|ylegswall|fhm|C|Sit sideways to a wall, swing your legs up and lie back. Arms wide, eyes closed.
y.sarvanga|Sarvangasana|Shoulder stand|सर्वांगासन|Invert|3|s|40|yshoulderstand|phzfovmyu|BAO|Fold a blanket under your shoulders. Swing your legs up, hands on your back. Weight on your shoulders, never on your neck. Do not turn your head.
y.hala|Halasana|Plough|हलासन|Invert|3|s|30|yplough|phzfovmyu|FP|From the shoulder stand, lower your feet behind your head as far as they go. Hands on your back until the toes touch.
y.matsya|Matsyasana|Fish|मत्स्यासन|Invert|2|s|25|yfish|fpzhu|PF|On your back, hands under your hips. Press your elbows down and lift your chest. Hardly any weight on your head.
y.b.belly|Udar Shvasan|Belly breathing|उदर श्वसन|Breath|1|s|90|ybelly||C|One hand on your belly, one on your chest. Only the lower hand moves. In and out through your nose.
y.b.long|Dirgha Rechaka|Long breath out|दीर्घ रेचक|Breath|1|s|90|yseat||C|Breathe out twice as long as you breathe in. It slows your heart down, so it is good before sleep.
y.b.kapal|Kapalbhati|Shining skull breath|कपालभाति|Breath|2|s|120|ykapal|phzamyfu|SB|Twenty short breaths out through the nose, pulling your belly in. In comes by itself. Then breathe normally and rest. Stop if you feel dizzy.
y.b.bhastrika|Bhastrika|Bellows breath|भस्त्रिका|Breath|3|s|120|ybhastrika|phzamyofu|S|Ten strong breaths in and out, arms up as you breathe in, fists to the shoulders as you breathe out. Then rest.
y.b.nadi|Anulom Vilom|Alternate nostril breathing|अनुलोम विलोम|Breath|1|s|150|yanulom||C|Close the right nostril with your thumb and breathe in left. Close the left with your ring finger and breathe out right. Then in right, and out left.
y.b.ujjayi|Ujjayi|Ocean breath|उज्जायी|Breath|2|s|90|yseat||C|Narrow your throat a little so the breath sounds like the sea, mouth closed. Slow and even.
y.b.sheetali|Sheetali|Cooling breath|शीतली|Breath|1|s|90|yseat|a|C|Curl your tongue, or part your teeth, and sip the air in. Close your mouth and breathe out through your nose. Good on hot days.
y.b.box|Sama Vritti|Box breathing|सम वृत्ति|Breath|1|s|90|yseat|pha|C|In, hold, out, hold, all the same length. Make it shorter if you run out of air.
y.b.bhramari|Bhramari|Humming bee|भ्रामरी|Breath|1|s|100|ybhramari||C|Close your ears with your thumbs. Breathe in, and hum like a bee all the way out. Feel it in your forehead.
y.dhyana|Dhyana|Meditation|ध्यान|Rest|1|s|150|yseat||C|Sit still, on the floor or a chair. Watch your breath come and go. When a thought comes, let it pass and come back.
y.nidra|Yoga Nidra|Guided deep rest|योग निद्रा|Rest|1|s|360|yrest|f|C|Lie on your back and do nothing. The voice takes you through your body, one part at a time.
y.shava|Shavasana|Final rest|शवासन|Rest|1|s|150|yrest|f|C|Lie on your back, feet apart, palms up. Let the floor carry you. A pillow under your knees is kind to your back.
y.parsva|Parsva Shavasana|Rest on your side|करवट लेकर शवासन|Rest|1|s|150|yside|f|C|Lie on your left or right side with your knees bent. A pillow under your head and one between your knees. Let everything go heavy.
y.chrest|Kursi Shavasana|Rest on the chair|कुर्सी पर शवासन|Rest|1|s|150|ychseat||C|Lean back, hands in your lap, eyes closed. Let your face, shoulders and belly go soft.
"""

    /** A move inside a salutation: its name, and whether you breathe in or out. */
    class Move(val name: String, val hi: String, val inhale: Boolean)
    private fun moves(s: String) = s.trim().lines().map { l -> val f = l.split('|'); Move(f[0], f[1], f[2] == "in") }
    val FLOWS: Map<String, List<Move>> by lazy { mapOf(
        "y.surya" to moves("""
Prayer|प्रणामासन|out
Raised arms|हस्त उत्तानासन|in
Hand to foot|पाद हस्तासन|out
Lunge|अश्व संचालनासन|in
Plank|दंडासन|out
Eight points|अष्टांग नमस्कार|out
Cobra|भुजंगासन|in
Mountain|पर्वतासन|out
Lunge|अश्व संचालनासन|in
Hand to foot|पाद हस्तासन|out
Raised arms|हस्त उत्तानासन|in
Stand tall|ताड़ासन|out"""),
        "y.halfsun" to moves("""
Prayer|प्रणामासन|out
Raised arms|हस्त उत्तानासन|in
Fold|आगे झुकें|out
Long back|पीठ सीधी|in
Fold|आगे झुकें|out
Raised arms|हस्त उत्तानासन|in
Stand tall|ताड़ासन|out"""),
        "y.chsun" to moves("""
Sit tall|सीधे बैठें|out
Reach up|हाथ ऊपर|in
Fold|आगे झुकें|out
Hug a knee|घुटना छाती की ओर|in
Reach up|हाथ ऊपर|in
Fold|आगे झुकें|out
The other knee|दूसरा घुटना|in
Sit tall|सीधे बैठें|out"""),
        "y.moon" to moves("""
Reach up|हाथ ऊपर|in
Bend to one side|एक ओर झुकें|out
And the other|अब दूसरी ओर|out
Goddess|उत्कट कोणासन|out
Star|हाथ और पैर फैलाएँ|in
Triangle|त्रिकोणासन|out
The other side|दूसरी ओर त्रिकोणासन|out
Goddess|उत्कट कोणासन|out
Stand tall|ताड़ासन|in""")) }

    /** What a breathing exercise is made of: i in, o out, h hold, each with how long compared to a normal breath in or out of that person. l and r are the nostrils, * is a quick pump of the belly and _ a rest, in seconds. */
    val PATTERN = mapOf("y.b.belly" to "i1 o1", "y.b.long" to "i1 o1.4", "y.b.nadi" to "il1 or1 ir1 ol1", "y.b.ujjayi" to "i1.2 o1.1", "y.b.sheetali" to "i1.1 o1.1", "y.b.box" to "i1 h1 oi1 h1", "y.b.bhramari" to "i1 u1.5", "y.b.kapal" to "*20 _20", "y.b.bhastrika" to "b10 _20")

    /** [l] in the order of a class. */
    fun order(l: List<Item>) = l.sortedBy { place[it.ex] ?: 0 }

    // ── a class ──
    /** [serves] is what it is about, [parts] which poses it wants, most wanted first, [sun] and [quiet] the share of the time for salutations and for breathing and rest. */
    private class Kind(val serves: String, val parts: String, val sun: Float, val quiet: Float)
    private val KINDS = mapOf(
        "Whole body" to Kind("", "TTOSUPNPTSNIOU", .16f, .24f), "Hips and hamstrings" to Kind("LF", "TSSTNSUNPSTN", .08f, .22f), "Back and shoulders" to Kind("PA", "TPPUSPNTPSNU", .08f, .24f),
        "Strong and steady" to Kind("LAO", "TOTPTONOTPNT", .14f, .18f), "Sun salutations" to Kind("SA", "TOTPUNTP", .36f, .18f), "Twists and core" to Kind("B", "TNUNPNSUPTN", .1f, .2f),
        "Balance" to Kind("O", "TOOTOSUPNO", .08f, .22f), "Calm and restore" to Kind("C", "SNSPNUINSP", 0f, .42f), "Breath and rest" to Kind("C", "SNISN", 0f, .62f))
    private val PART = mapOf('T' to Part.Stand, 'O' to Part.Steady, 'S' to Part.Sit, 'U' to Part.Turn, 'P' to Part.Prone, 'N' to Part.Supine, 'I' to Part.Invert)

    /** The classes of a week with [n] days. */
    private fun split(aim: Aim, n: Int, fit: Fit): List<String> { val l = when (aim) {
            Aim.Bend -> listOf("Hips and hamstrings", "Back and shoulders", "Whole body", "Hips and hamstrings", "Calm and restore", "Back and shoulders", "Whole body")
            Aim.Power -> listOf("Sun salutations", "Strong and steady", "Twists and core", "Balance", "Sun salutations", "Strong and steady", "Calm and restore")
            Aim.Calm -> listOf("Calm and restore", "Breath and rest", "Back and shoulders", "Calm and restore", "Hips and hamstrings", "Breath and rest", "Calm and restore")
            else -> listOf("Whole body", "Hips and hamstrings", "Back and shoulders", "Strong and steady", "Calm and restore", "Twists and core", "Whole body") }.take(n).toMutableList()
        // What somebody asked for has its own day, and past sixty-five so has balance.
        val want = ArrayList<String>(); if (Focus.Belly in fit.focus) want += "Twists and core"; if (Focus.Balance in fit.focus || fit.age >= 65) want += "Balance"; if (Focus.Flex in fit.focus || Focus.Legs in fit.focus) want += "Hips and hamstrings"; if (Focus.Posture in fit.focus) want += "Back and shoulders"; if (Focus.Calm in fit.focus) want += "Calm and restore"
        for (w in want) if (w !in l && l.size > 1) l[l.indices.reversed().firstOrNull { l[it] !in want && it > 0 } ?: break] = w; var i = 0; return l.map { kind(it, fit, i).also { k -> if (k != it) i++ } } }
    /** What a day is about. With that joint injured it is about something else until it has healed. */
    private val ABOUT = mapOf("Hips and hamstrings" to setOf(Care.Hip, Care.Knee, Care.Back), "Back and shoulders" to setOf(Care.Back, Care.Shoulder, Care.Neck), "Balance" to setOf(Care.Knee, Care.Hip, Care.Ankle), "Strong and steady" to setOf(Care.Knee, Care.Hip, Care.Ankle, Care.Shoulder, Care.Wrist),
        "Sun salutations" to setOf(Care.Knee, Care.Hip, Care.Ankle, Care.Back, Care.Shoulder, Care.Wrist), "Twists and core" to setOf(Care.Back, Care.Hip))
    /** Days there is nothing left of in a pregnancy and the weeks after a birth. */
    private val HARD = setOf("Sun salutations", "Twists and core", "Balance")
    /** [k], or the [i]th of the kinds that are fine for what is injured. */
    private fun kind(k: String, fit: Fit, i: Int = 0): String { val fine = { x: String -> !(fit.tender && x in HARD) && ABOUT[x]?.none { fit.cares[it] == Hurt.Now } != false }; return if (fine(k)) k else listOf("Whole body", "Back and shoulders", "Hips and hamstrings", "Twists and core", "Calm and restore").filter(fine).let { it[i % it.size] } }
    /** Another pose of the same kind that this body can do. */
    internal fun instead(e: Ex, have: Set<String>, fit: Fit, used: Map<String, Int>, r: Random): Ex? = (if (e.id == "y.arrive") Moves.of("y.chair") else null) ?: all.filter { it.part == e.part && it.id !in have && fit.ok(it) && it.level <= fit.cap(it) && (fit.tender || it.id != "y.parsva") }.maxByOrNull { -(used[it.id] ?: 0) * 2f + it.serves.count { c -> c in e.serves } + (if (it.id in EASIER && !fit.gentle) -3f else 0f) + r.nextFloat() }

    fun week(aim: Aim, mins: Int, n: Int, fit: Fit, seed: Long): List<Session> { val kinds = split(aim, n, fit); val names = Maker.names(kinds); val used = HashMap<String, Int>(); val r = Random(seed)
        return kinds.mapIndexed { i, k -> build("y${i + 1}", names[i], k, aim, mins, fit, used, r).also { s -> s.items.forEach { used.merge(it.ex, 1, Int::plus) } } } }
    fun again(p: Routine, s: Session, seed: Long, fit: Fit): Session { val used = HashMap<String, Int>(); p.sessions.forEach { x -> x.items.forEach { used.merge(it.ex, if (x.id == s.id) 2 else 1, Int::plus) } }; val k = kind(s.kind, fit); return build(s.id, Maker.call(p, s, k), k, p.aim, p.mins, fit, used, Random(seed)) }

    /** How long [e] is held, or how many rounds it gets. */
    fun dose(e: Ex, aim: Aim, fit: Fit?): Item { val b = base[e.id] ?: 30; if (e.unit == 'n') return Item(e.id, 1, b); if (e.part in STILL || e.part == Part.Loosen) return Item(e.id, 1, b)
        val x = b * (fit?.hold ?: 100) / 100f * when (aim) { Aim.Bend -> if (e.serves.contains('F') || e.serves.contains('C')) 1.4f else 1f; Aim.Calm -> 1.4f; else -> 1f }; return Item(e.id, 1, ((x / 5).roundToInt() * 5).coerceIn(10, if (e.part == Part.Invert && e.id != "y.viparita") 60 else 120)) }

    private fun build(id: String, name: String, kind: String, aim: Aim, mins: Int, fit: Fit, used: Map<String, Int>, r: Random): Session {
        val k = KINDS[kind] ?: KINDS.getValue("Whole body"); val total = mins * 60; val pace = fit.flow; val out = ArrayList<Item>(); val time = { i: Item -> Flow.secs(i, pace) }
        fun spent() = out.sumOf { time(it).toDouble() }.toFloat()
        val wants = k.serves + (if (aim == Aim.Calm) "C" else if (aim == Aim.Bend) "F" else ""); val mine = fit.focus.map { it.code }
        fun score(e: Ex) = -kotlin.math.abs(fit.level - e.level) * .9f + 1.6f * e.serves.count { it in wants } + 1.2f * e.serves.count { it in mine } - 2.2f * (used[e.id] ?: 0) + (if (fit.active == Active.Low && 'P' in e.serves) .8f else 0f) - (if (e.id in EASIER && !fit.gentle) 6f else 0f) + r.nextFloat() * 1.8f
        fun pick(p: Part, fine: (Ex) -> Boolean = { true }): Ex? = all.filter { it.part == p && fit.ok(it) && it.level <= fit.cap(it) && out.none { o -> o.ex == it.id } && fine(it) }.maxByOrNull { score(it) }
        fun add(i: Item) { out += i }

        // First the frame: arriving, loosening up, breathing and rest. What is left in the middle belongs to the poses.
        val quiet = total * k.quiet; val seat = Moves.of("y.arrive")!!.takeIf { !fit.chair && fit.ok(it) } ?: Moves.of("y.chair")!!; add(Item(seat.id, 1, if (mins < 15) 30 else 45))
        repeat(if (mins <= 12) 1 else if (mins <= 22) 2 else if (mins <= 40) 3 else 4) { pick(Part.Loosen) { it.id != "y.arrive" && it.id != "y.chair" }?.let { add(dose(it, aim, fit).let { i -> if (fit.warm > 5) i.copy(reps = i.reps + 10) else i }) } }
        val back = if (kind == "Breath and rest" && !fit.chair) "y.nidra" else if (fit.chair) "y.chrest" else "y.shava"; val lie = if (!fit.tender) back else listOf(back, "y.parsva", "y.chrest").first { it == "y.chrest" || fit.ok(Moves.of(it)!!) }; val rest = ((quiet * .5f / 15).roundToInt() * 15).coerceIn(45, 720); val air = quiet - rest
        val n = if (air < 100) 1 else if (air < 330) 2 else 3; val breaths = ArrayList<Ex>(); repeat(n) { i -> pick(Part.Breath) { e -> e !in breaths && (i > 0 || 'S' !in e.serves) && !(wants.contains('C') && 'S' in e.serves) }?.let { breaths += it } }
        breaths.forEach { add(Item(it.id, 1, ((air / breaths.size / 10).roundToInt() * 10).coerceIn(40, 300))) }; add(Item(lie, 1, rest))
        if (kind == "Breath and rest" || mins >= 40 && r.nextBoolean()) add(Item("y.dhyana", 1, if (mins >= 40) 180 else 90))
        if (k.sun > 0) { val e = listOf("y.chsun", "y.halfsun", "y.surya", "y.moon").map { Moves.of(it)!! }.filter { fit.ok(it) && it.level <= fit.cap(it) }.maxByOrNull { score(it) + (if (it.id == "y.surya") 4f else if (it.id == "y.moon" && wants.contains('C')) 2f else 0f) }
            if (e != null) { val one = Flow.secs(Item(e.id, 1, 2), pace) - Flow.secs(Item(e.id, 1, 1), pace); val step = if (e.id == "y.surya") 2 else 1; val x = ((total * k.sun / one / step).roundToInt() * step).coerceIn(0, 12); if (x > 0) add(Item(e.id, 1, x)) } }

        // Then the poses, most wanted kinds first, until the time is full.
        var dry = 0; var at = 0; while (dry < k.parts.length && spent() < total - 25) { val p = PART.getValue(k.parts[at++ % k.parts.length]); val e = pick(p); val i = e?.let { dose(it, aim, fit) }
            if (i != null && spent() + time(i) <= total + 20) { add(i); dry = 0; if (e!!.id in ARCH && out.none { it.ex == "y.balasana" || it.ex == "y.shashanka" }) Moves.of("y.balasana")!!.takeIf { fit.ok(it) }?.let { add(Item(it.id, 1, 25)) } } else dry++ }
        // Few poses left that suit somebody: twice the ones there are, then longer breathing and rest.
        while (spent() < total - 40) { val i = out.indices.filter { out[it].sets == 1 && out[it].e.timed && out[it].e.part !in STILL && out[it].e.part != Part.Loosen }.firstOrNull { spent() + time(out[it].copy(sets = 2)) - time(out[it]) <= total + 20 } ?: break; out[i] = out[i].copy(sets = 2) }
        val left = total - spent(); if (left > 30) { val q = out.indices.filter { out[it].e.part in STILL || out[it].e.part == Part.Loosen }; q.forEach { out[it] = out[it].copy(reps = (out[it].reps + (left / q.size / 5).roundToInt() * 5).coerceAtMost(900)) } }
        // A handful of minutes cannot hold everything: the frame gives some back.
        while (spent() > total + 45) { val i = out.indices.filter { out[it].reps > 40 && out[it].e.part in STILL }.maxByOrNull { out[it].reps } ?: break; out[i] = out[i].copy(reps = out[i].reps - 10) }
        return Session(id, name, kind, out.sortedBy { place[it.ex] ?: 0 }, pace = pace)
    }
    /** Strong backbends: the back wants to be round for a moment afterwards. */
    private val ARCH = setOf("y.cobra", "y.locust", "y.bow", "y.camel", "y.halfcamel", "y.puppy")

    /** A restful class in place of [s]: no salutations, nothing upside down, no strong twists or bellies pulled in. Same length, much less work. */
    fun softer(s: Session, fit: Fit): Session { val easy = Fit(fit.age, fit.male, fit.cm, fit.kg, fit.active, fit.goal, fit.cares, setOf(Focus.Calm), 1, fit.told, fit.carry); val not = s.items.map { it.ex }.filter { x -> Moves.of(x)!!.let { 'm' in it.avoid || it.level > 1 } }.toSet()
        val mins = max(10, min(40, (Flow.secs(s) / 60f * .85f).roundToInt())); val x = build(s.id, s.name, "Calm and restore", Aim.Calm, mins, easy, not.associateWith { 9 }, Random(s.id.hashCode().toLong()))
        return Session(s.id, s.name, s.kind, x.items.filter { 'm' !in it.e.avoid }, pace = min(s.pace, x.pace)) }
}
