package cvapps.startrack.data

import java.util.Random
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A kind of song: the steps that belong to it, how fast it goes and which rhythm plays. */
enum class Rhythm(val code: Char, val label: String, val hi: String, val style: Char, val bpm: Int, val part: Part) {
    Warm('0', "Warm-up", "वार्म अप", ' ', 106, Part.Warm), Bolly('W', "Bollywood", "बॉलीवुड", 'W', 118, Part.Bolly), Bhangra('H', "Bhangra", "भांगड़ा", 'H', 104, Part.Bhangra), Garba('G', "Garba", "गरबा", 'G', 112, Part.Garba), Raas('R', "Dandiya", "डांडिया", 'G', 118, Part.Garba),
    Latin('L', "Latin", "लैटिन", 'L', 108, Part.Latin), Aero('A', "Aerobic", "एरोबिक", 'L', 126, Part.Latin), Cool('1', "Cool-down", "कूल डाउन", ' ', 72, Part.Cool)
}

/** The dances somebody can tick. */
enum class Style(val code: Char, val label: String) { Bolly('W', "Bollywood"), Bhangra('H', "Bhangra"), Garba('G', "Garba and Dandiya"), Latin('L', "Latin and aerobic") }

/** Dance: the steps, and how they become songs. What a step asks of each joint is in [Load]. Every song teaches its steps slowly once and then plays them in turn, at full speed. */
object Dance {
    /** Counts of the beat each time a step comes round. */
    const val COUNTS = 32
    /** How slow the first time is. */
    const val LEARN = .75f
    val all: List<Ex> by lazy { LIST.trim().lines().map { l -> val f = l.split('|'); Ex(f[0], f[1], rhythm(f[4][0]).part, listOf(""), f[5].toInt(), f[0], 'c', f[8], f[2], f[3], f[6], f[7]) } }
    private val tunes: Map<String, Rhythm> by lazy { LIST.trim().lines().associate { l -> l.split('|').let { it[0] to rhythm(it[4][0]) } } }
    private fun rhythm(c: Char) = Rhythm.entries.first { it.code == c }
    fun rhythm(id: String) = tunes[id] ?: Rhythm.Aero

    // id | name | what it is like | for the Hindi voice | song | level | leave out for | good for | how
    private const val LIST = """
d.march|March and swing|Marching on the spot|मार्च|0|1||S|March on the spot, arms swinging. Get taller with every step.
d.step|Step touch|Side, together, clap|स्टेप टच|0|1||S|Step to the side, bring the other foot in and clap. Then back the other way.
d.roll|Shoulder rolls|Big easy circles|शोल्डर रोल|0|1||P|Roll your shoulders up, back and down. Let your knees bounce a little.
d.reach|Reach and sway|One arm up, hip out|हाथ ऊपर|0|1||F|Push your hip to one side and reach up with that arm. Change on every beat.
d.heel|Heel taps|Heel in front, arms out|हील टैप|0|1||L|Tap one heel in front of you, bring it back, then the other. Stand tall.
d.hips|Hip circles|Round and round|कमर घुमाओ|0|1||B|Hands on your hips. Draw a big circle with them: side, back, side, front.
d.thumka|Thumka|Hip bumps with an arm up|ठुमका|W|1||BL|Push your hip out sharply on the beat, twice to one side and twice to the other. The knee on that side bends.
d.bulb|Bulb and dog|Turn the bulb, pat the dog|बल्ब घुमाओ|W|1||A|One hand turns a light bulb, the other pats a dog. Change sides after four.
d.latka|Latka jhatka|Quick shoulder shakes|लटका झटका|W|1||S|Sink a little and shake your shoulders and hips fast from side to side. Laughing helps.
d.hero|Hero entry|Cross the arms, slide, open up|हीरो एंट्री|W|1||S|Cross one arm over, slide to the side and throw both arms up. This is your entrance.
d.nazar|Nazar|A hand past the eyes|नज़र|W|1||AP|Draw your fingers past your eyes and out to the side. Your eyes follow your hand and your hip follows your eyes.
d.dhak|Dhak dhak|Chest forward, chest back|धक धक|W|2||P|Hands at your heart. Push your chest forward on one beat and pull it back on the next.
d.naagin|Naagin|The snake|नागिन|W|1||BL|Palms together over your head like a snake's hood. Sway from side to side and sink lower and lower.
d.matka|Matka|A pot on your head|मटका|W|1||BO|One hand holds a water pot on your head. Only your hips move, the pot must not spill.
d.taal|Step and clap|Cross behind, clap|ताल|W|1||S|Step to the side with your arms open, bring the feet together and clap. Keep your chin up.
d.bahein|Open arms|Lean back and open up|बाहें खोलो|W|1||PA|Hands at your heart, then open your arms as wide as they go and sway in the wind.
d.hook|Hook step|Knee up, arms rolling|हुक स्टेप|W|2||BS|Lift a knee while your forearms roll round each other, then step down and roll the other way.
d.dhoom|Dhoom jump|Sink and jump|धूम जंप|W|2|hpazj|SL|Sink low, jump with your arms in a V, land softly, and jump again.
d.dhamaal|Dhamaal|Arms up, knees up|धमाल|H|1||SL|Both arms high, wrists turning, and lift one knee after the other. Shoulders bounce on every beat.
d.phuman|Phumaniyan|Turning wrists|फुमनियाँ|H|1||A|Arms up in a V and turn your wrists as if you ring small bells. Bounce your shoulders with the dhol.
d.chaal|Punjabi chaal|Walk with a kick|पंजाबी चाल|H|1||SL|Kick a foot out low to the side with one arm out, step down with a bounce, and change.
d.jhummar|Jhummar|The slow sway|झूमर|H|1||PO|Sway to one side with one arm high, like wheat in the wind. Take your time, this is where you catch your breath.
d.chaffa|Chaffa|Lunge and clap|चफ़्फ़ा|H|1||L|Lean into a wide lunge and clap low, come up with open arms, and clap on the other side.
d.mirza|Mirza|Draw the bow|मिर्ज़ा|H|1||A|One arm out long, the other hand at your chest, as if you draw a bow. Lift the knee on that side.
d.faslan|Faslan|Cutting the crops|फ़सलाँ|H|1||BF|Sweep both arms high to one side, bend and sweep them low, and rise to the other side.
d.morni|Morni|The peacock|मोरनी|H|2||PO|Hands behind your back like a tail, then open your wings and lift a knee.
d.luddi|Luddi|One hand at the ear, one at the back|लुड्डी|H|1||SO|One hand by your ear, the other behind your back. Kick a foot out and swing round to the other side.
d.dhamaalj|Dhamaal with hops|The real thing|धमाल जंप|H|2|hpazj|SL|Dhamaal with a hop on every knee. Land on the balls of your feet.
d.punjab|Punjab jump|Jump, land wide|पंजाब जंप|H|3|hpazjov|SL|Jump with both arms and a knee up, land wide with your hands on your hips and laugh at the crowd.
d.betaali|Be taali|Two-clap garba|बे ताली|G|1||S|Open your arms and step to the side, then lean in and clap low across your body.
d.trantaali|Tran taali|Three-clap garba|तीन ताली|G|1||SB|Clap low, clap in the middle, clap above, and open your arms. Then the other way.
d.dodhiyu|Dodhiyu|The turning garba|दोढियुं|G|2||SO|Swing out and clap, swing out the other way, then lift a foot and turn into the next one.
d.hinch|Hinch|The swing|हींच|G|1||SL|Swing a foot across with your arms open, step back in with a clap, and swing the other.
d.popat|Popatiyu|The parrot|पोपटियुं|G|1||A|Hands up like a parrot's wings and a foot off the floor, then step along with a clap.
d.garba|Garba walk|Cross and open|गरबा चाल|G|1||S|Cross one foot over with your arms sweeping up, open again, and go round your room in a circle.
d.fudardi|Fudardi|The spin|फुदरड़ी|G|2|zoh|O|Open your arms, cross your feet and turn once around yourself. Look at one point as long as you can.
d.dandiya|Dandiya five|Right, left, down, up|डांडिया|R|1||SA|Hit your sticks to one side, to the other, low and high. No sticks? Two wooden spoons or your hands do it.
d.raas|Raas swing|Reach over and strike|रास|R|1||BA|Reach one stick over to your partner's side, strike low in the middle, and swing to the other.
d.raaslow|Low and high|Sink and strike|नीचे ऊपर|R|1||L|Sink down and strike low, stand up and strike high.
d.merengue|Merengue|Hips and a march|मेरेंगे|L|1||BS|March in tiny steps and let every step push a hip out. Forearms roll in front of you.
d.salsa|Salsa basic|Back, together|साल्सा|L|1||SB|Step back on one foot, come together, step back on the other. Small steps, loose hips.
d.cumbia|Cumbia|Open to the back|कुम्बिया|L|1||SF|Step behind you and open that arm, come back to the middle, and change.
d.reggae|Reggaeton stomp|Low and wide|रेगेटन|L|2|q|L|Feet wide, sink into your hips. Stomp and push one shoulder forward, then the other.
d.chacha|Cha-cha-cha|Cross, back, cha-cha-cha|चा चा चा|L|2||SO|Step across, step back, then three quick steps on the spot.
d.mambo|Mambo|Forward and back|माम्बो|L|1||S|Rock forward on one foot, back on the other, and bring them together.
d.grape|Grapevine|Side, behind, side, clap|ग्रेपवाइन|A|1||SO|Step to the side, cross behind, step to the side, and clap. Then back again.
d.vstep|V-step|Out, out, in, in|वी स्टेप|A|1||SL|Step out wide with one foot, then the other, back in with the first, and the other.
d.box|Box step|Draw a square|बॉक्स स्टेप|A|1||SO|Cross one foot over, step back, step to the side, and come together. Your feet draw a square.
d.knee|Knee pulls|Reach up, pull down|नी पुल|A|1||BS|Reach up with both arms and pull them down as you lift a knee. Pull your belly in.
d.kick|Step kick|Kick and punch|किक|A|1||SL|Kick low and punch with the other arm, step down, and change.
d.squat|Squat and reach|Down and up|स्क्वाट|A|1||L|Feet wide. Sit back with your hands at your chest, stand up and reach for the ceiling.
d.twist|The twist|Turn on your toes|ट्विस्ट|A|1||B|Knees bent, turn on the balls of your feet and swing your arms the other way.
d.jack|Side taps|Jacks without the jump|साइड टैप|A|1||S|Tap a foot out to the side as that arm goes up. All of the fun and none of the landing.
d.jumpjack|Jumping jacks|Out and in|जंपिंग जैक|A|2|hpazj|S|Jump your feet out as your arms go up, and in as they come down. Soft knees.
d.sway|Slow sway|Side to side|धीरे धीरे झूमो|1|1||C|Let your weight go from one foot to the other and your arms float along.
d.breath|Big breaths|Arms up, arms down|गहरी साँस|1|1||C|Breathe in as your arms float up, breathe out as they come down. Let your heart slow down.
d.side|Side stretch|Long side|साइड स्ट्रेच|1|1||F|One hand on your hip, the other arm over your head. Lean and breathe, then change.
d.chest|Open and hug|Chest and back|छाती खोलो|1|1||PF|Open your arms wide, then hug yourself and round your back.
d.shake|Shake it out|Loose arms and legs|ढीला छोड़ो|1|1||C|Shake out your hands, arms and legs. Smile, that was good.
"""
    val sticks: Set<String> by lazy { tunes.filter { it.value == Rhythm.Raas }.keys }

    fun dose(e: Ex) = Item(e.id, if (rhythm(e.id).style == ' ') 1 else 4, COUNTS)
    /** A song is a stretch of steps that share a rhythm. A long stretch is cut into songs of four steps at most. */
    class Song(val rhythm: Rhythm, val items: IntRange) { val teaches get() = rhythm.style != ' ' }
    fun songs(l: List<Item>): List<Song> { val out = ArrayList<Song>(); var i = 0
        while (i < l.size) { val t = rhythm(l[i].ex); var j = i; while (j < l.size && rhythm(l[j].ex) == t) j++; val n = j - i; val k = if (t.style == ' ') 1 else (n + 3) / 4; for (q in 0 until k) out += Song(t, i + n * q / k until i + n * (q + 1) / k); i = j }; return out }

    private val NAMES = mapOf('W' to "Bollywood night", 'H' to "Bhangra power", 'G' to "Garba night", 'L' to "Latin party")
    /** Each day belongs to one style. It has every other song, and the rest share what is in between. */
    fun week(aim: Aim, mins: Int, n: Int, styles: String, fit: Fit, seed: Long): List<Session> { val s = styles.ifEmpty { Style.entries.joinToString("") { it.code.toString() } }; val used = HashMap<String, Int>(); val r = Random(seed); val kinds = List(n) { i -> s.drop(i % s.length) + s.take(i % s.length) }; val names = Maker.names(kinds.map { NAMES.getValue(it[0]) })
        return kinds.mapIndexed { i, k -> build("d${i + 1}", names[i], k, aim, mins, fit, used, r).also { x -> x.items.forEach { used.merge(it.ex, 1, Int::plus) } } } }
    fun again(p: Routine, s: Session, seed: Long, fit: Fit): Session { val used = HashMap<String, Int>(); p.sessions.forEach { x -> x.items.forEach { used.merge(it.ex, if (x.id == s.id) 2 else 1, Int::plus) } }; return build(s.id, s.name, s.kind.ifEmpty { "WHGL" }, p.aim, p.mins, fit, used, Random(seed)).copy(pace = s.pace) }

    private fun build(id: String, name: String, kind: String, aim: Aim, mins: Int, fit: Fit, used0: Map<String, Int>, r: Random): Session {
        val total = mins * 60f; val pace = fit.tempo; val used = HashMap(used0); val slow = fit.rest * (if (aim == Aim.Burn) 75 else if (aim == Aim.Easy) 130 else 100) / 100
        fun pool(t: Rhythm) = all.filter { rhythm(it.id) == t && it.level <= fit.cap(it) && fit.ok(it) && !(aim == Aim.Easy && ('j' in it.avoid || it.level > 1)) }
        fun take(t: Rhythm, n: Int): List<Item> { val mine = fit.focus.map { it.code }; return pool(t).sortedByDescending { e -> 1.2f * e.serves.count { it in mine } - 1.6f * (used[e.id] ?: 0) + (if (aim == Aim.Burn && 'S' in e.serves) 1f else 0f) + (e.level - 1) * (if (fit.level > 1) .5f else -.5f) + r.nextFloat() * 1.8f }.take(n).onEach { used.merge(it.id, 3, Int::plus) }.map { dose(it) } }
        val edge = max(70f, min(total * .13f, fit.warm * 45f)); val one = COUNTS * 60f / (Rhythm.Warm.bpm * pace / 100f); val last = COUNTS * 60f / (Rhythm.Cool.bpm * pace / 100f)
        val warm = take(Rhythm.Warm, max(3, (edge / one).roundToInt())); val cool = take(Rhythm.Cool, max(2, (edge * .9f / last).roundToInt()))
        // How many songs fit, and how often each step comes round in them.
        val k = if (kind.length == 1) 4 else if (fit.level == 1 || aim == Aim.Easy || mins <= 15) 3 else 4; val room = total - Flow.secs(Session(id, name, kind, warm + cool, pace, slow)); val long = when (aim) { Aim.Burn -> 235f; Aim.Easy -> 190f; else -> 215f }; val songs = max(1, (room / long).roundToInt())
        val order = List(songs) { i -> if (i % 2 == 0 || kind.length == 1) kind[0] else kind[1 + (i / 2) % (kind.length - 1)] }; val seen = HashMap<Char, Int>(); val out = ArrayList<List<Item>>()
        for (c in order) { val l = Rhythm.entries.filter { it.style == c && pool(it).size >= 3 }; if (l.isEmpty()) continue; val t = l[(seen.merge(c, 1, Int::plus)!! - 1 + (if (songs == 1) r.nextInt(l.size) else 0)) % l.size]; out += take(t, k) }
        // Hardly anything of the chosen dances left that does not hurt: then whatever is.
        if (out.isEmpty()) Rhythm.entries.filter { it.style != ' ' && pool(it).size >= 2 }.take(max(1, songs)).forEach { out += take(it, k) }
        // Two songs of the same kind next to each other would run into one, so they are kept apart.
        for (i in 1 until out.size) if (rhythm(out[i][0].ex) == rhythm(out[i - 1][0].ex)) { val j = (i + 1 until out.size).firstOrNull { rhythm(out[it][0].ex) != rhythm(out[i][0].ex) } ?: break; val x = out[i]; out[i] = out[j]; out[j] = x }
        fun all() = Session(id, name, kind, warm + out.flatten() + cool, pace, slow)
        var grew = true; fun fits() = Flow.secs(all()) <= total + 20
        for (s in out.indices) out[s] = out[s].map { it.copy(sets = 2) }
        // Slow songs take long. Better one song less than half an hour more.
        while (!fits()) { if (out.size > 1) out.removeAt(out.lastIndex) else if (out.size == 1 && out[0].size > 2) out[0] = out[0].dropLast(1) else break }
        while (grew) { grew = false; for (s in out.indices.sortedBy { out[it][0].sets }) { val old = out[s]; if (old[0].sets >= 8) continue; out[s] = old.map { it.copy(sets = it.sets + 1) }; if (fits()) grew = true else out[s] = old } }
        return all()
    }

    /** Fewer songs, slower, and nothing that leaves the floor. */
    fun softer(s: Session, fit: Fit): Session { val l = s.items; val songs = songs(l); val main = songs.filter { it.teaches }; val gone = main.filterIndexed { i, _ -> i % 3 == 2 }.toSet()
        return Session(s.id, s.name, s.kind, songs.filter { it !in gone }.flatMap { x -> x.items.map { l[it] } }.map { i -> if ('j' in i.e.avoid) Item(if (rhythm(i.ex) == Rhythm.Bolly) "d.matka" else if (rhythm(i.ex) == Rhythm.Bhangra) "d.jhummar" else "d.vstep", i.sets, i.reps) else i }.distinctBy { it.ex }.map { it.copy(sets = if (it.sets > 3) it.sets - 1 else it.sets) }, max(60, s.pace - 10), s.slow + 20) }
}
