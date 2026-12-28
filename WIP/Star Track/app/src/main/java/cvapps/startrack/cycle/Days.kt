package cvapps.startrack.cycle

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

// What somebody writes down about a day. No Android in here, so all of it can be tested on a computer.
// The two letters of a sign or a feeling are how it is stored. They never change, the words may.

/** How much it bleeds. Spotting alone does not make a period. */
enum class Bleed(val label: String, val sub: String) { Spot("Spotting", "A few drops, a liner is enough"), Light("Light", "A pad lasts most of the day"), Medium("Medium", "A new pad every 3 to 4 hours"), Heavy("Heavy", "A new pad every 1 to 2 hours") }

/** What signs are about, in the order they are asked. */
enum class About(val label: String) { Pain("Pain"), Body("Body"), Change("Sleep, heat and memory"), Skin("Skin and hair"), Below("Discharge") }

/** Everything the body can tell. [adult] ones are only asked from eighteen on. [word] is what it is called in the middle of a sentence. */
enum class Sign(val code: String, val label: String, val about: About, val adult: Boolean = false, private val short: String? = null) {
    Cramps("cr", "Cramps", About.Pain), Back("ba", "Lower back pain", About.Pain), Head("he", "Headache", About.Pain, short = "headaches"), Migraine("mi", "Migraine", About.Pain, short = "migraines"), Breasts("br", "Tender breasts", About.Pain), Joints("jo", "Aching joints", About.Pain), OneSide("ov", "Pain on one side", About.Pain), Sex("sx", "Pain during sex", About.Pain, true), Burn("pe", "Burning when you pee", About.Pain),
    Bloat("bl", "Bloating", About.Body), Tired("ti", "Tiredness", About.Body), Nausea("na", "Nausea", About.Body), Vomit("vo", "Vomiting", About.Body), Dizzy("di", "Dizziness", About.Body), Crave("cv", "Cravings", About.Body), Hungry("hu", "Hungry all day", About.Body, short = "a bigger appetite"), NoHunger("no", "No appetite", About.Body), Hard("co", "Constipation", About.Body), Loose("lo", "Loose motions", About.Body), Gas("ga", "Gas", About.Body), Acid("hb", "Heartburn", About.Body), Swollen("sw", "Swollen hands or feet", About.Body), Breath("sb", "Short of breath", About.Body), Legs("lc", "Leg cramps", About.Body), Tight("bh", "Belly goes tight", About.Body, short = "a tight belly"), Fever("fe", "Fever", About.Body),
    Hot("ht", "Hot flushes", About.Change), Sweat("ns", "Night sweats", About.Change), Sleep("sl", "Trouble sleeping", About.Change), Fog("fo", "Forgetful, foggy", About.Change, short = "a foggy head"), Heart("pa", "Racing heart", About.Change, short = "a racing heart"), Dry("dr", "Vaginal dryness", About.Change, true), Leak("le", "Leaking urine", About.Change), Libido("li", "Less interest in sex", About.Change, true),
    Pimples("ac", "Pimples", About.Skin), DrySkin("ds", "Dry or itchy skin", About.Skin), HairFall("hf", "Hair fall", About.Skin), NewHair("ex", "New hair on the face", About.Skin, short = "new facial hair"),
    Discharge("dc", "Unusual discharge", About.Below), Itch("it", "Itching", About.Below), Smell("sm", "Strong smell", About.Below, short = "a strong smell");

    /** In the middle of a sentence. */
    val word get() = short ?: label.lowercase()
    companion object {
        private val byCode = entries.associateBy { it.code }
        fun of(code: String) = byCode[code]
        /** The name of any sign. One somebody made up carries it after a plus. */
        fun label(code: String) = byCode[code]?.label ?: code.removePrefix("+")
        fun word(code: String) = byCode[code]?.word ?: code.removePrefix("+").lowercase()
        fun own(name: String) = "+" + name.trim().replace(Regex("\\s+"), " ").take(28)
        /** What is asked first, depending on what the section is used for. The rest is one tap away. */
        fun first(w: Way) = when (w) {
            Way.Bump -> listOf(Nausea, Tired, Acid, Back, Head, Swollen, Hard, Legs, Tight, Breath, Sleep, Dizzy)
            Way.After -> listOf(Tired, Sleep, Cramps, Back, Head, Breasts, Hard, Leak, Fever, HairFall)
            Way.Change -> listOf(Hot, Sweat, Sleep, Fog, Joints, Heart, Dry, Leak, Tired, Head, Bloat, Libido)
            else -> listOf(Cramps, Bloat, Head, Back, Breasts, Tired, Pimples, Crave, Nausea, Sleep, Dizzy, Loose) }
    }
}

/** How strong a sign is: 1 to 3. */
val STRENGTH = listOf("", "Mild", "Medium", "Strong")

/** The daily check-in, 1 to 5. */
val MOODS = listOf("", "Awful", "Low", "Okay", "Good", "Great")

enum class Feel(val code: String, val label: String, val good: Boolean) {
    Calm("ca", "Calm", true), Happy("ha", "Happy", true), Energy("en", "Full of energy", true), Loving("lo", "Loving", true), Sure("co", "Confident", true), Focused("fo", "Focused", true), Grateful("gr", "Grateful", true), Hopeful("ho", "Hopeful", true),
    Irritable("ir", "Irritable", false), Sad("sa", "Sad", false), Anxious("an", "Anxious", false), Stressed("st", "Stressed", false), Tearful("te", "Close to tears", false), Angry("ag", "Angry", false), Lonely("ln", "Lonely", false), Over("ov", "Overwhelmed", false), Empty("em", "Empty", false), Swings("sw", "Mood swings", false);
    companion object { private val byCode = entries.associateBy { it.code }; fun of(code: String) = byCode[code] }
}

/** What the fluid from the cervix is like. The later in the list, the closer to an egg on its way. */
enum class Mucus(val label: String, val sub: String) { Dry("Dry", "Nothing to see"), Sticky("Sticky", "Thick, like paste"), Creamy("Creamy", "White, like lotion"), Watery("Watery", "Clear and wet"), Egg("Stretchy", "Clear, like raw egg white") }

/** One day. Zero, null and empty all mean "not said". */
@Immutable
data class DayLog(val bleed: Bleed? = null, val signs: Map<String, Int> = emptyMap(), val mood: Int = 0, val feels: Set<Feel> = emptySet(), val energy: Int = 0, val sleep: Int = 0,
                  /** Waking temperature in degrees Celsius. */ val temp: Float = 0f, val mucus: Mucus? = null,
                  /** Ovulation test, sex and pregnancy test: 1 is negative or protected, 2 positive or unprotected. */ val lh: Int = 0, val sex: Int = 0, val test: Int = 0,
                  /** The tablets taken, by their id. */ val took: Set<String> = emptySet(), val note: String = "") {
    val empty get() = this == NONE
    fun has(s: Sign) = (signs[s.code] ?: 0) > 0
    fun with(code: String, strength: Int) = copy(signs = if (strength in 1..3) signs + (code to strength) else signs - code)
    /** Only what somebody noticed about themself: a tablet alone is no check-in. */
    val told get() = bleed != null || signs.isNotEmpty() || mood > 0 || feels.isNotEmpty() || energy > 0 || sleep > 0 || note.isNotBlank()

    fun write(): String { val o = JSONObject(); bleed?.let { o.put("b", it.ordinal + 1) }; if (signs.isNotEmpty()) o.put("s", JSONObject().also { j -> signs.toSortedMap().forEach { (k, v) -> j.put(k, v) } }); if (mood > 0) o.put("m", mood); if (feels.isNotEmpty()) o.put("f", feels.sorted().joinToString(" ") { it.code }); if (energy > 0) o.put("e", energy); if (sleep > 0) o.put("z", sleep)
        if (temp > 0) o.put("t", Math.round(temp * 100)); mucus?.let { o.put("c", it.ordinal + 1) }; if (lh > 0) o.put("l", lh); if (sex > 0) o.put("x", sex); if (test > 0) o.put("p", test); if (took.isNotEmpty()) o.put("d", JSONArray(took.sorted())); if (note.isNotBlank()) o.put("n", note); return if (o.length() == 0) "" else o.toString() }
    companion object {
        val NONE = DayLog()
        /** Reads a day. Anything unknown or out of range is left out, so a file from elsewhere cannot break the calendar. */
        fun read(s: String?): DayLog = if (s.isNullOrBlank()) NONE else runCatching { val o = JSONObject(s); val j = o.optJSONObject("s")
            DayLog(Bleed.entries.getOrNull(o.optInt("b") - 1), j?.keys()?.asSequence()?.filter { (it in CODES || it.length in 2..29 && it[0] == '+') && j.optInt(it) in 1..3 }?.associateWith { j.optInt(it) } ?: emptyMap(), o.optInt("m").takeIf { it in 1..5 } ?: 0, o.optString("f").split(' ').mapNotNull { Feel.of(it) }.toSet(), o.optInt("e").takeIf { it in 1..3 } ?: 0, o.optInt("z").takeIf { it in 1..3 } ?: 0,
                (o.optInt("t") / 100f).takeIf { it in 34f..42f } ?: 0f, Mucus.entries.getOrNull(o.optInt("c") - 1), o.optInt("l").takeIf { it in 1..2 } ?: 0, o.optInt("x").takeIf { it in 1..2 } ?: 0, o.optInt("p").takeIf { it in 1..2 } ?: 0, o.optJSONArray("d")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(), o.optString("n").take(NOTE)) }.getOrDefault(NONE)
        private val CODES = Sign.entries.map { it.code }.toSet()
        /** As long as an entry in the journal may get. */
        const val NOTE = 8000
    }
}
