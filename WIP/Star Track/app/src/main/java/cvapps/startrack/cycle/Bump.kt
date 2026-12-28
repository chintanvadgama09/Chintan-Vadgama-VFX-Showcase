package cvapps.startrack.cycle

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

// The maths behind a pregnancy: how far along, how much a baby weighs by then, what is checked when. No Android in here.
// Sources: NHS (lengths), Hadlock 1991 (weights), ICMR standard treatment workflow 2025 (check-ups in India), CDC (weight gain), ICMR-NIN 2020 (food).

/** What the date of birth is counted from. */
enum class From(val label: String, val sub: String) {
    Last("First day of my last period", "The usual way to begin with"), Scan("An ultrasound scan", "Weeks and days from the report, the most exact"), Date("A date from my doctor", "The due date itself"), Five("IVF, day 5 embryo", "The day of the transfer"), Three("IVF, day 3 embryo", "The day of the transfer")
}
enum class End { Born, Lost }

/** One pregnancy. Everything is counted from [due]. [over] is the day it ended, 0 while it goes on. */
@Immutable
data class Bump(val due: Int, val from: From = From.Last, val over: Int = 0, val end: End? = null, /** Height-free start weight in kg for the weight range, 0 when not told. */ val kg: Float = 0f, val twins: Boolean = false, /** What the family calls the baby. */ val name: String = "", /** After the birth: born by an operation. */ val cut: Boolean = false) {
    val going get() = over == 0
    /** Days of pregnancy on [d], counted the way doctors do: from the first day of the last period. */
    fun age(d: Int) = TERM - (due - d)
    /** Completed weeks. */
    fun week(d: Int) = Math.floorDiv(age(d), 7)
    fun third(d: Int) = when { age(d) < 14 * 7 -> 1; age(d) < 28 * 7 -> 2; else -> 3 }
    /** The month people say out loud, 1 to 10. */
    fun month(d: Int) = (week(d).coerceAtLeast(0) / 4.35f).toInt() + 1
    /** Her weight before it: as told, or the last one on record by then. Null when nobody knows, because a weight from later says nothing about it. */
    fun weight(l: List<Pair<Int, Float>>): Float? = kg.takeIf { it > 0 } ?: l.lastOrNull { it.first in began - 365..began + 60 }?.second
    /** The first day of the last period, by the count. */
    val began get() = due - TERM
    /** "12 weeks + 3 days". */
    fun say(d: Int): String { val a = age(d).coerceAtLeast(0); val w = a / 7; val x = a % 7; return "$w week${if (w == 1) "" else "s"}" + if (x == 0) "" else " + $x day${if (x == 1) "" else "s"}" }

    fun json(): JSONObject = JSONObject().put("due", due).put("from", from.name).put("over", over).put("end", end?.name ?: "").put("kg", kg.toDouble()).put("twins", twins).put("name", name).put("cut", cut)
    companion object {
        const val TERM = 280
        /** Longer than this no pregnancy goes on. */
        const val LAST = 44 * 7
        /** The due date from what is known. [cycle] is how long cycles usually are: with 35 days the egg comes a week later, and so does the baby. */
        fun due(from: From, day: Int, cycle: Int = 28, weeks: Int = 0, days: Int = 0) = when (from) { From.Last -> day + TERM + (cycle - 28).coerceIn(-7, 14); From.Scan -> day + TERM - weeks * 7 - days; From.Date -> day; From.Five -> day + 261; From.Three -> day + 263 }
        fun read(o: JSONObject): Bump? = runCatching { Bump(o.getInt("due"), From.entries.firstOrNull { it.name == o.optString("from") } ?: From.Last, o.optInt("over"), End.entries.firstOrNull { it.name == o.optString("end") }, o.optDouble("kg", 0.0).toFloat().takeIf { it in 25f..300f } ?: 0f, o.optBoolean("twins"), o.optString("name").take(30), o.optBoolean("cut")) }.getOrNull()
        fun write(l: List<Bump>): String = JSONArray(l.map { it.json() }).toString()
        fun list(s: String?): List<Bump> = runCatching { val a = JSONArray(s ?: "[]"); (0 until a.length()).mapNotNull { read(a.getJSONObject(it)) } }.getOrDefault(emptyList())
        /** The times without cycles: from the last period before a pregnancy to its end. */
        fun gaps(l: List<Bump>, now: Int): List<IntRange> = l.map { it.began..(if (it.going) now else it.over) }
    }
}

/** The average baby. Lengths are from head to bottom until week 19 and from head to heel from week 20, as they are measured. */
object Grow {
    private val cm = floatArrayOf(.1f, .2f, .6f, 1f, 1.6f, 2.3f, 3.1f, 4.1f, 5.4f, 6.8f, 8.4f, 10f, 11.6f, 13f, 14.2f, 15.3f, 25.6f, 27.1f, 28.6f, 30.1f, 31.6f, 33f, 34.4f, 35.8f, 37.2f, 38.6f, 39.9f, 41.1f, 42.4f, 43.7f, 45f, 46.2f, 47.4f, 48.6f, 49.8f, 50.7f, 51.2f)
    private val g = intArrayOf(35, 45, 58, 73, 93, 117, 146, 181, 223, 273, 331, 399, 478, 568, 670, 785, 913, 1055, 1210, 1379, 1559, 1751, 1953, 2162, 2377, 2595, 2813, 3028, 3236, 3435, 3619)
    /** Length in cm at the start of a week, 4 to 40. The common tables are put together from two sources and jump at week 13 and week 25. A baby does not, so these run evenly there. */
    fun cm(week: Int): Float? = cm.getOrNull(week.coerceAtMost(40) - 4)
    /** Weight in grams, from week 10 on. Before that a baby weighs next to nothing. */
    fun g(week: Int): Int? = g.getOrNull(week.coerceAtMost(40) - 10)
    fun sayCm(week: Int): String? = cm(week)?.let { if (it < 1) "${(it * 10).roundToInt()}\u00a0mm" else if (it < 20) "${("%.1f".format(java.util.Locale.ENGLISH, it)).removeSuffix(".0")}\u00a0cm" else "${it.roundToInt()}\u00a0cm" }
    fun sayG(week: Int): String? = g(week)?.let { if (it < 1000) "${(it / 5f).roundToInt() * 5}\u00a0g" else "%.1f\u00a0kg".format(java.util.Locale.ENGLISH, it / 1000f) }

    /** How much weight is usual to gain in the whole pregnancy, by the BMI before it (CDC). With twins it is more. */
    fun gain(bmi: Float, twins: Boolean = false): ClosedFloatingPointRange<Float> = if (twins) when { bmi < 18.5f -> 22.5f..28f; bmi < 25 -> 17f..24.5f; bmi < 30 -> 14f..22.5f; else -> 11.5f..19f } else when { bmi < 18.5f -> 12.5f..18f; bmi < 25 -> 11.5f..16f; bmi < 30 -> 7f..11.5f; else -> 5f..9f }
    /** The same up to a certain week: half a kilo to two in the first three months, then evenly. */
    fun gain(bmi: Float, week: Int, twins: Boolean = false): ClosedFloatingPointRange<Float> { val all = gain(bmi, twins); val w = week.coerceIn(0, 40); return if (w <= 13) .5f * w / 13..2f * w / 13 else { val k = (w - 13) / 27f; .5f + (all.start - .5f) * k..2f + (all.endInclusive - 2f) * k } }

    /** Extra food a day (ICMR-NIN 2020): nothing more in the first three months, then 350 kcal. While breastfeeding 600, and 520 after half a year. */
    fun kcal(week: Int) = if (week >= 14) 350 else 0
    fun nursing(months: Int) = if (months < 6) 600 else if (months < 13) 520 else 0
    fun protein(week: Int) = if (week >= 28) 22 else if (week >= 14) 10 else 1
}

/** A check-up or something to have done, between two weeks. */
@Immutable class Check(val id: String, val from: Int, val to: Int, val title: String, val text: String, val topic: String = "checks") {
    companion object {
        /** After the Indian plan for care in pregnancy. A doctor may add some or move them. */
        val ALL = listOf(
            Check("first", 6, 13, "First check-up", "Blood group, haemoglobin, sugar, urine, blood pressure and weight, and tests for infections such as HIV, syphilis and hepatitis B. Bring earlier reports along."),
            Check("scan1", 7, 13, "First scan", "Shows the heartbeat, how far along you are, and whether it is one baby or two."),
            Check("nt", 11, 13, "Scan and blood test for the chance of a genetic condition", "Offered in weeks 11 to 13. It is your choice whether you want to know."),
            Check("td1", 8, 20, "First tetanus-diphtheria injection (Td)", "As early as possible. If you had two in a pregnancy within the last three years, one is enough."),
            Check("iron", 14, 40, "Iron, folic acid and calcium tablets begin", "Every day from the fourth month on. Take the iron and the calcium at different times of the day, and the iron away from tea, coffee and milk.", "irontabs"),
            Check("td2", 12, 28, "Second tetanus-diphtheria injection", "At least four weeks after the first."),
            Check("scan2", 18, 20, "The big scan", "Looks at the baby from head to toe. The most important scan of all, so do not miss these weeks."),
            Check("second", 14, 27, "Second check-up", "Haemoglobin, urine, blood pressure, weight, and how the bump grows. A worm tablet is often given once, too."),
            Check("sugar", 24, 28, "Sugar test", "A drink with glucose and a blood test, to find sugar in pregnancy. It often has no signs.", "gdm"),
            Check("tdap", 27, 36, "Whooping cough and flu vaccines", "Ask your doctor. They protect the baby in the first months, when it is too young for its own."),
            Check("third", 28, 34, "Third check-up", "Blood pressure, urine, haemoglobin, the way the baby grows and lies. Ask everything you want to know about the birth."),
            Check("growth", 32, 36, "Growth scan, if your doctor wants one", "Shows how big the baby is, how it lies and how much water there is."),
            Check("fourth", 36, 40, "Fourth check-up", "How the baby lies, blood pressure, urine and haemoglobin. After this usually every week."),
            Check("plan", 32, 36, "Plan the birth", "Which hospital, who comes along, how you get there at night, and who gives blood if it is needed.", "birthplan"),
            Check("over", 41, 42, "Past the date", "From week 41 on a doctor should look at you and the baby and talk about starting the birth.", "overdue"))
    }
}

/** A visit to the doctor or anything else with a date. */
@Immutable data class Visit(val id: String, val day: Int, val min: Int, val title: String, val note: String = "", val done: Boolean = false) {
    companion object { fun write(l: List<Visit>): String = JSONArray(l.map { JSONObject().put("id", it.id).put("day", it.day).put("min", it.min).put("title", it.title).put("note", it.note).put("done", it.done) }).toString()
        fun read(s: String?): List<Visit> = runCatching { val a = JSONArray(s ?: "[]"); (0 until a.length()).map { a.getJSONObject(it) }.map { Visit(it.getString("id"), it.getInt("day"), it.optInt("min", 600).coerceIn(0, 1439), it.optString("title").take(80), it.optString("note").take(600), it.optBoolean("done")) }.sortedBy { it.day * 1440L + it.min } }.getOrDefault(emptyList()) }
}

/** Counting the baby's movements: when it began (milliseconds), how many, and how long it took in seconds. */
@Immutable data class Kicks(val at: Long, val n: Int, val secs: Int) {
    companion object { fun write(l: List<Kicks>): String = JSONArray(l.map { JSONArray(listOf(it.at, it.n, it.secs)) }).toString(); fun read(s: String?): List<Kicks> = runCatching { val a = JSONArray(s ?: "[]"); (0 until a.length()).map { i -> a.getJSONArray(i).let { Kicks(it.getLong(0), it.getInt(1), it.getInt(2)) } } }.getOrDefault(emptyList()) }
}

/** One contraction: when it began (milliseconds) and how many seconds it lasted, 0 while it goes on. */
@Immutable data class Wave(val at: Long, val secs: Int = 0) {
    companion object { fun write(l: List<Wave>): String = JSONArray(l.map { JSONArray(listOf(it.at, it.secs)) }).toString(); fun read(s: String?): List<Wave> = runCatching { val a = JSONArray(s ?: "[]"); (0 until a.length()).map { i -> a.getJSONArray(i).let { Wave(it.getLong(0), it.getInt(1)) } } }.getOrDefault(emptyList())

        /** What the last contractions say. 0 nothing yet, 1 keep going, 2 call and get ready, 3 go now. */
        fun advice(l: List<Wave>, week: Int): Pair<Int, String> { val done = l.filter { it.secs > 0 }; val last = done.takeLast(6); if (done.any { it.secs > 120 && it === done.last() }) return 3 to "One lasted longer than two minutes. Call your hospital now."
            if (done.size < 3) return 0 to "Tap when one begins, and again when it is over. After three of them there is something to say."
            val every = last.zipWithNext { a, b -> (b.at - a.at) / 60_000f }.average().toFloat(); val long = last.map { it.secs }.average().toFloat()
            val ten = done.count { it.at > done.last().at - 600_000 }; if (ten >= 6) return 3 to "$ten in ten minutes is a lot. Call your hospital now."
            if (week in 20..36 && every <= 10) return 3 to "It is before week 37, and they come regularly. Call your hospital now, also when they do not hurt."
            return if (every <= 5.5f && long >= 45 && last.size >= 4) 2 to "About every ${every.roundToInt()} minutes, for ${long.roundToInt()} seconds. This looks like labour. Call your hospital and get ready to go." else if (every <= 5.5f) 1 to "They come close together but are short. Go on timing them." else 1 to "About every ${every.roundToInt()} minutes. Early labour can take many hours. Eat something light, rest, and go on timing." }
        /** The average gap in minutes and length in seconds of the last six. */
        fun average(l: List<Wave>): Pair<Int, Int>? { val last = l.filter { it.secs > 0 }.takeLast(6); return if (last.size < 2) null else last.zipWithNext { a, b -> (b.at - a.at) / 60_000f }.average().roundToInt() to last.map { it.secs }.average().roundToInt() } }
}

/** The bag for the hospital. Two letters say what is stored when something is packed. */
object Bag {
    val LIST = listOf(
        "For you" to listOf("pa" to "Hospital file, reports and ID", "ca" to "Insurance or Ayushman card", "cl" to "Two loose night dresses or gowns that open in front", "sl" to "Slippers and warm socks", "un" to "5 or 6 large cotton panties", "mp" to "2 packs of maternity pads", "br" to "2 feeding bras and breast pads", "wa" to "Toothbrush, soap, comb, lip balm, towel", "sn" to "Snacks and a water bottle", "ph" to "Phone and a long charging cable", "me" to "Your medicines", "ho" to "Loose clothes for going home"),
        "For the baby" to listOf("bv" to "4 or 5 soft cotton vests or jhablas", "bn" to "Nappies for newborns", "bh" to "Cap, mittens and socks", "bl" to "2 soft blankets or swaddles", "bw" to "Cotton wool or wipes without perfume", "bc" to "Burp cloths", "bg" to "Something to wear for the way home"),
        "For whoever comes along" to listOf("pc" to "A change of clothes", "pt" to "Toothbrush and things to wash", "pm" to "Some cash and cards", "ps" to "Snacks, water and a charger", "pd" to "Phone numbers of family, and of blood donors"))
    val all = LIST.flatMap { it.second }
}

/** Something taken every day: a tablet, a vitamin. */
@Immutable data class Tablet(val id: String, val name: String, val min: Int = 0, val on: Boolean = false, /** For the pill with a break: days of tablets, then days without. */ val run: Int = 0, val rest: Int = 0, val from: Int = 0) {
    /** Whether it is due on a day. */
    fun due(d: Int) = run <= 0 || rest <= 0 || from <= 0 || Math.floorMod(d - from, run + rest) < run
    companion object { fun write(l: List<Tablet>): String = JSONArray(l.map { JSONObject().put("id", it.id).put("name", it.name).put("min", it.min).put("on", it.on).put("run", it.run).put("rest", it.rest).put("from", it.from) }).toString()
        fun read(s: String?): List<Tablet> = runCatching { val a = JSONArray(s ?: "[]"); (0 until a.length()).map { a.getJSONObject(it) }.map { Tablet(it.getString("id"), it.optString("name").take(60), it.optInt("min").coerceIn(0, 1439), it.optBoolean("on"), it.optInt("run").coerceIn(0, 365), it.optInt("rest").coerceIn(0, 60), it.optInt("from")) } }.getOrDefault(emptyList()) }
}
