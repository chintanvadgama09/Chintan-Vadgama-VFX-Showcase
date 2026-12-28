package cvapps.startrack.body

/** Poses that many moves go through: a name, then how it is written. */
fun shared(text: String): Map<String, String> = text.trim().lines().filter { it.isNotBlank() && it[0] != '#' }.associate { it.substringBefore(' ') to it.substringAfter(' ') }

val SHARED: Map<String, String> by lazy { shared("""
stand a7,25,0,12
table quad p90 g-60 L0,0,0,88,85 A0,0,0,2 o:flat
plank quad p66 l0,0,0,1,-28,58 A0,0,0,2 o:flat g-62
seat sit0 p0 Ll92,46,134,140,34 Lr92,49,138,116,34 hk-5,8,3,20 o:dn g0
heels lie p0 L84,7,0,160,80 hk0,9,-10,20 o:dn g0
chair sit46 p0 f12,37,5 hk0,9,-10,20 o:dn g0
""") }

private val LISTS get() = listOf(GYM_CHEST, GYM_BACK, GYM_LEGS, GYM_GLUTES, GYM_CORE, GYM_CARDIO, GYM_EASY, YOGA_LOOSEN, YOGA_SUN, YOGA_STAND, YOGA_STEADY, YOGA_SIT, YOGA_PRONE, YOGA_SUPINE, YOGA_BREATH, DANCE_WARM, DANCE_BOLLY, DANCE_BHANGRA, DANCE_GARBA, DANCE_LATIN, DANCE_COOL)
/** The line every move is written in. Reading all of them takes long enough to be felt, so a move is read when somebody wants to see it. */
private val LINES: Map<String, String> by lazy { LinkedHashMap<String, String>(512).also { m -> for (l in LISTS) for (line in l.lineSequence()) if (line.isNotBlank() && line[0] != '#') for (id in line.substringBefore(';').substringBefore('<').split(',')) m[id.trim()] = line } }
private val READ = java.util.concurrent.ConcurrentHashMap<String, Move>()
/** The move of the exercise [id], always the same one. */
fun moveOf(id: String): Move? = READ[id] ?: LINES[id]?.let { l -> val m = Move.read(id, l, ::moveOf); READ.putIfAbsent(id, m) ?: m }
/** Every move there is, by the id of its exercise. */
val MOVES: Map<String, Move> by lazy { LINES.keys.associateWith { moveOf(it)!! } }
/** Somebody who only stands there, arms a little out and palms to the front, to show the muscles on. */
val STAND: Move by lazy { Move.read("stand", "stand;cam:0,5;a19,88,0,8 o:fw;;", ::moveOf) }
/** How an exercise goes with what is in the hands: some look different with a dumbbell than with a kettlebell. [like] is a move of the same kind, for when it has none of its own. */
fun moveOf(id: String, held: String, like: String): Move? = held.firstNotNullOfOrNull { moveOf("$id.$it") } ?: moveOf(id) ?: moveOf(like)
