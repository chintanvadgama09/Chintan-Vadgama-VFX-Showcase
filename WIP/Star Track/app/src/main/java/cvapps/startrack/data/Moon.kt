package cvapps.startrack.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** The Indian calendar, worked out on the phone from where the sun and the moon stand, as seen from Ujjain, the old prime meridian of Indian astronomy. No list of dates that runs out one day. */
object Moon {
    private const val RAD = PI / 180
    private const val SPEED = 12.190749 // degrees a day the moon gains on the sun
    private fun wrap(x: Double) = ((x % 360) + 360) % 360
    /** [hour] o'clock Indian time on [day], as a Julian day in the even time that astronomers count in. */
    private fun jd(day: Int, hour: Double) = 2440587.5 + day + (hour - 5.5) / 24 + 70 / 86400.0
    private fun age(jd: Double) = (jd - 2451545.0) / 36525

    private fun sun(jd: Double): Double { val t = age(jd); val m = (357.52911 + 35999.05029 * t) * RAD
        return wrap(280.46646 + 36000.76983 * t + .0003032 * t * t + (1.914602 - .004817 * t) * sin(m) + .019993 * sin(2 * m) + .000289 * sin(3 * m) - .00569) }

    /** Meeus, Astronomical Algorithms, chapter 47: D, M, M', F and millionths of a degree, the largest terms only. Right to about a minute of time. */
    private val TERMS = intArrayOf(0, 0, 1, 0, 6288774, 2, 0, -1, 0, 1274027, 2, 0, 0, 0, 658314, 0, 0, 2, 0, 213618, 0, 1, 0, 0, -185116, 0, 0, 0, 2, -114332, 2, 0, -2, 0, 58793, 2, -1, -1, 0, 57066, 2, 0, 1, 0, 53322, 2, -1, 0, 0, 45758, 0, 1, -1, 0, -40923,
        1, 0, 0, 0, -34720, 0, 1, 1, 0, -30383, 2, 0, 0, -2, 15327, 0, 0, 1, 2, -12528, 0, 0, 1, -2, 10980, 4, 0, -1, 0, 10675, 0, 0, 3, 0, 10034, 4, 0, -2, 0, 8548, 2, 1, -1, 0, -7888, 2, 1, 0, 0, -6766, 1, 0, -1, 0, -5163, 1, 1, 0, 0, 4987, 2, -1, 1, 0, 4036,
        2, 0, 2, 0, 3994, 4, 0, 0, 0, 3861, 2, 0, -3, 0, 3665, 0, 1, -2, 0, -2689, 2, 0, -1, 2, -2602, 2, -1, -2, 0, 2390, 1, 0, 1, 0, -2348, 2, -2, 0, 0, 2236, 0, 1, 2, 0, -2120, 0, 2, 0, 0, -2069, 2, -2, -1, 0, 2048, 2, 0, 1, -2, -1773, 2, 0, 0, 2, -1595,
        4, -1, -1, 0, 1215, 0, 0, 2, 2, -1110, 3, 0, -1, 0, -892, 2, 1, 1, 0, -810, 4, -1, -2, 0, 759, 0, 2, -1, 0, -713, 2, 2, -1, 0, -700, 2, 1, -2, 0, 691, 2, -1, 0, -2, 596, 4, 0, 1, 0, 549, 0, 0, 4, 0, 537, 4, -1, 0, 0, 520, 1, 0, -2, 0, -487)
    private fun moon(jd: Double): Double { val t = age(jd); val l = 218.3164477 + 481267.88123421 * t - .0015786 * t * t; val d = 297.8501921 + 445267.1114034 * t - .0018819 * t * t; val m = 357.5291092 + 35999.0502909 * t; val a = 134.9633964 + 477198.8675055 * t + .0087414 * t * t; val f = 93.2720950 + 483202.0175233 * t - .0036539 * t * t; val e = 1 - .002516 * t
        var s = 3958 * sin((119.75 + 131.849 * t) * RAD) + 1962 * sin((l - f) * RAD) + 318 * sin((53.09 + 479264.290 * t) * RAD)
        for (i in TERMS.indices step 5) { val k = abs(TERMS[i + 1]); s += TERMS[i + 4] * (if (k == 0) 1.0 else if (k == 1) e else e * e) * sin((TERMS[i] * d + TERMS[i + 1] * m + TERMS[i + 2] * a + TERMS[i + 3] * f) * RAD) }
        return wrap(l + s / 1e6) }

    /** How far the moon is ahead of the sun, 0 at new moon and 180 at full moon. */
    private fun gap(jd: Double) = wrap(moon(jd) - sun(jd))

    /** Sunrise and sunset, in hours of Indian time. */
    fun light(day: Int): Pair<Double, Double> { val j = jd(day, 12.0); val t = age(j); val l = sun(j) * RAD; val e = 23.4393 * RAD; val decl = asin(sin(e) * sin(l)); val turn = 280.46646 + 36000.76983 * t - .0057183 - atan2(cos(e) * sin(l), cos(l)) / RAD
        val noon = 12 + (82.5 - 75.77) / 15 - (wrap(turn + 180) - 180) / 15; val lat = 23.18 * RAD; val half = acos((sin(-.833 * RAD) - sin(lat) * sin(decl)) / (cos(lat) * cos(decl))) / RAD / 15
        return noon - half to noon + half }

    /** The lunar day at that hour, 1 to 30: 15 is the full moon, 16 the first of the dark half, 30 the new moon. */
    fun tithi(day: Int, hour: Double = light(day).first) = floor(gap(jd(day, hour)) / 12).toInt() + 1

    /** [n] is 0 for Chaitra to 11 for Phalguna, counted from new moon to new moon as in Gujarat, Maharashtra and the South. [extra] is the thirteenth month that comes every third year. */
    class Month(val n: Int, val extra: Boolean)
    fun month(day: Int): Month { val t = jd(day, light(day).first); val a = dark(t - gap(t) / SPEED); val s = sign(a); return Month((s + 1) % 12, s == sign(dark(a + 29.53))) }
    /** The new moon nearest to [near]. */
    private fun dark(near: Double): Double { var t = near; repeat(6) { t -= (wrap(gap(t) + 180) - 180) / SPEED }; return t }
    /** The sign of the Indian zodiac the sun is in, 0 for Mesha. It is measured against the stars, not from the spring point. */
    private fun sign(jd: Double) = (wrap(sun(jd) - 23.853 - 1.39663 * age(jd)) / 30).toInt()
}

/** What somebody fasts on. */
enum class Vrat(val label: String, val sub: String) {
    Ekadashi("Ekadashi", "The 11th day after new and full moon"), Navratri("Navratri", "Nine days, in spring and in autumn"), Shravan("Shravan Mondays", "As kept in Gujarat, Maharashtra and the South"), Sawan("Sawan Mondays", "As kept in North India, two weeks earlier"),
    Pradosh("Pradosh", "Twice a month"), Purnima("Purnima", "Full moon"), Chaturthi("Sankashti Chaturthi", "Once a month, until the moon rises"), Shivratri("Maha Shivratri", "Once a year"), Janmashtami("Janmashtami", "Once a year"), RamNavami("Ram Navami", "Once a year"), Teej("Hartalika Teej", "Once a year"), Karva("Karva Chauth", "Once a year"),
    Mon("Mondays", "Every week"), Tue("Tuesdays", "Every week"), Thu("Thursdays", "Every week"), Fri("Fridays", "Every week"), Sat("Saturdays", "Every week");

    companion object {
        fun read(s: String?): Set<Vrat> = s?.split(',')?.mapNotNull { x -> entries.firstOrNull { it.name == x } }?.toSet() ?: emptySet()
        fun write(s: Set<Vrat>) = s.sortedBy { it.ordinal }.joinToString(",") { it.name }
    }
}

/** A day to fast. [kind] is null when somebody chose the day themselves. */
class Holy(val day: Int, val kind: Vrat?, val name: String)

/** Which day is a vrat, and what is eaten on one. */
object Vrats {
    private val BRIGHT = listOf("Kamada", "Mohini", "Nirjala", "Devshayani", "Shravana Putrada", "Parivartini", "Papankusha", "Devutthana", "Mokshada", "Pausha Putrada", "Jaya", "Amalaki")
    private val DARK = listOf("Varuthini", "Apara", "Yogini", "Kamika", "Aja", "Indira", "Rama", "Utpanna", "Saphala", "Shattila", "Vijaya", "Papmochani")
    private val seen = java.util.concurrent.ConcurrentHashMap<Int, List<Holy>>()

    private fun before(t: Int) = (t + 28) % 30 + 1; private fun after(t: Int) = t % 30 + 1
    /** The lunar day [t] is there at that hour of [day], and was not yet the day before. One that falls between two such hours counts for the day that has more of its daylight: when sunrise decides that is the day it begins on, and else the next one. */
    private fun first(day: Int, t: Int, hour: (Int) -> Double): Boolean { val a = Moon.tithi(day, hour(day)); return if (a == t) Moon.tithi(day - 1, hour(day - 1)) != t else if (hour === rise) a == before(t) && Moon.tithi(day + 1, rise(day + 1)) == after(t) else a == after(t) && Moon.tithi(day - 1, hour(day - 1)) == before(t) }
    /** Ekadashi as families keep it (smarta): the fast has to be broken while the 12th is there, so it moves by a day when the 12th would be missed. */
    private fun eleventh(day: Int, t: Int): Boolean { val a = Moon.tithi(day); val b = Moon.tithi(day + 1); val c = Moon.tithi(day + 2); return when { a == t && b == t -> c != after(t); a == t -> b == after(t); a == before(t) -> b == after(t) || b == t && c == after(after(t)); else -> false } }
    private val rise = { d: Int -> Moon.light(d).first }; private val dusk = { d: Int -> Moon.light(d).second + .8 }; private val moonrise = { d: Int -> Moon.light(d).second + 2.6 }; private val noon = { _: Int -> 12.3 }; private val midnight = { _: Int -> 24.4 }

    /** Everything [day] is, whether somebody keeps it or not. */
    fun all(day: Int): List<Holy> = seen.getOrPut(day) { buildList {
        fun add(k: Vrat, name: String = k.label) { add(Holy(day, k, name)) }
        val t = Moon.tithi(day); val mo = Moon.month(day); val m = mo.n; val week = day.date().dayOfWeek.value
        if (eleventh(day, 11)) add(Vrat.Ekadashi, (if (mo.extra) "Padmini" else BRIGHT[m]) + " Ekadashi"); if (eleventh(day, 26)) add(Vrat.Ekadashi, (if (mo.extra) "Parama" else DARK[m]) + " Ekadashi")
        nine(day)?.let { (n, spring) -> add(Vrat.Navratri, "${if (spring) "Chaitra" else "Sharad"} Navratri, day $n") }
        if (m == 9 + 1 && !mo.extra && first(day, 29, midnight)) add(Vrat.Shivratri)
        if (m == 4 && !mo.extra && first(day, 23, rise)) add(Vrat.Janmashtami); if (m == 0 && !mo.extra && first(day, 9, noon)) add(Vrat.RamNavami); if (m == 5 && !mo.extra && first(day, 3, rise)) add(Vrat.Teej); if (m == 6 && !mo.extra && first(day, 19, moonrise)) add(Vrat.Karva)
        if (week == 1 && m == 4 && !mo.extra) add(Vrat.Shravan, "Shravan Monday"); if (week == 1 && (m == 3 && !mo.extra && t > 15 || m == 4 && (t <= 15 || mo.extra))) add(Vrat.Sawan, "Sawan Monday")
        if (first(day, 13, dusk) || first(day, 28, dusk)) add(Vrat.Pradosh); if (first(day, 15, noon)) add(Vrat.Purnima); if (first(day, 19, moonrise)) add(Vrat.Chaturthi)
        when (week) { 1 -> Vrat.Mon; 2 -> Vrat.Tue; 4 -> Vrat.Thu; 5 -> Vrat.Fri; 6 -> Vrat.Sat; else -> null }?.let { add(it, it.label.dropLast(1) + " fast") } } }
    /** Which day of Navratri it is, and whether it is the one in spring. */
    private fun nine(day: Int): Pair<Int, Boolean>? { val t = Moon.tithi(day); val starts = t == 30 && Moon.tithi(day + 1) == 2; if (t !in 1..9 && !starts) return null; val m = Moon.month(if (starts) day + 1 else day); if (m.extra || m.n != 0 && m.n != 6) return null
        if (t == 9 && Moon.tithi(day - 1) == 9) return null; var from = day; while (from > day - 11 && !first(from, 1, rise)) from--; return day - from + 1 to (m.n == 0) }

    /** What [day] is for somebody who keeps [picks], the greater one first. */
    fun on(day: Int, picks: Set<Vrat>): Holy? = if (picks.isEmpty()) null else all(day).firstOrNull { it.kind in picks }
    /** The next [n] days to fast, after [from]. */
    fun next(from: Int, picks: Set<Vrat>, n: Int): List<Holy> { val out = ArrayList<Holy>(); if (picks.isEmpty()) return out; var d = from + 1; while (out.size < n && d < from + 400) { on(d, picks)?.let { out += it }; d++ }; return out }

    // ── what is eaten ─────────────────────────────────────────────────────────────────────────────────────
    private fun r(s: String) = Regex("""\b(${s.replace(" ", " ?")})\b""")
    /** What is left out on a vrat day, and the dishes made of it. */
    private val OUT = listOf(
        "wheat" to r("wheat|atta|maida|flour|roti|chapat\\w*|phulka|paratha|parantha|parotta|naan|kulcha|bread|bun|buns|pav|poori|puri|bhatura|bhature|luchi|thepla|khakhra|samosa|kachori|pasta|penne|fettuccine|noodles?|maggi|macaroni|spaghetti|lasagne|chowmein|chow mein|chopsuey|vermicelli|sevai|seviyan|jave|biscuits?|cookies?|cakes?|cheesecake|brownie|muffin|pastry|gateau|pizza|burger|sandwich|upma|sooji|suji|rava|semolina|daliya|dalia|lapsi|toast|toasts|tukre|tukda|puffs?|patties|pancake|croissant|rusk|litti|mathri|momos?|frankie|wrap|kaa?thi roll|tikka roll|spring roll|egg roll|swiss roll|poli|gulab jamun|pantua|ghughra|gunjia|gujiya|ghujia|jalebi|imarti|mal ?pua|balushahi|ghevar|muthiyas?|muthias?|namak paras?|shakarpara|churma|koki|bhakri|bhakar|couscous|sukhdi|cereal|rolls?(?= with)|dabeli|kesari bath|thekua|siddu|khaja|papdi|pani puri|golgappa|fries with cheese|horns|swans|aigrettes|loaf|finger|roux|white sauce|pie|tart|bebinca|eclairs?|flan|straws|cream shells|waffles?|triffle|trifle|ghari"),
        "rice" to r("rice|chawal|pulao|pulav|biryani|poha|pohe|idli|dosa|dosai|uttapam|appam|puttu|idiyappam|paniyaram|unniyappam|murmura|bhel|puffed rice|khichdi|khichri|pongal|phirni|payasam|tahar|dhansak|sadya|meals|thali|modak|khichu|patishapta|adhirasam|sheer khurma|anarsa|jhal ?muri|canjee"),
        "pulses or gram flour" to r("dal|dhal|dalma|lentils?|pulses?|chana|channa|chanay|chole|chickpeas?|besan|rajma|beans?|lobia|moong|mung|masoor|urad|toor|tuvar|arhar|soya\\w*|soy|tofu|edamame|peas|matar|(green|black|bengal|red|horse) gram\\w*|gram flour|dhokla|khaman|khandvi|fafda|gathiya|sev|bhujia|boondi|bhalla|pakoras?|pakodas?|bhajiyas?|bhajji|vadas?|bonda|punugulu|papads?|sambhar|sambar|rasam|kadhi|chill?a|cheela|hummus|handvo|patra|sattu|zunka|thalipeeth|locho|chorafali|chakli|murukku|laddoo gram|mohanthal|mysore pak|motichoor|kofta|ragda|undhiyu|lilva|moongphali dal|falafel|dahi ?bara|kootu|avial with dal"),
        "grain" to r("corn|cornflakes|corn flakes|popcorn|maize|makk?ai?|makki|oats?|oatmeal|barley|millets?|bajra|jowar|ragi|nachni|sorghum|quinoa|muesli|granola|nachos|rotlo|horlicks|bournvita|falooda|bombay halwa|karachi halwa"), "alcohol" to r("beer|wine|whisky|whiskey|rum|vodka|gin|liqueur"),
        "onion or garlic" to r("onions?|garlic|pyaza?|do pyaza|lahsun|schezwan|manchurian|manchow|hot and sour"))
    private val SURE = r("sabu ?dan\\w*|sago|rajgira|amaranth|kuttu|singh?ara|water chestnuts?|samo|samak|sama|moraiyo|farali\\w*|falahari|vrat|upvas|makhana|lotus seeds?")
    /** What is in [f] that is left out on a vrat day, as far as its name tells. Families differ, so this is a help and not a rule. */
    fun because(f: Food): String? { val k = f.kind ?: 0; if (k > 0) return if (k == 1) "egg" else "meat or fish"; val s = "${f.name} ${f.alt}".lowercase()
        return if (SURE.containsMatchIn(s) && "wheat" !in s.replace("buckwheat", "") && "maida" !in s) null else OUT.firstOrNull { it.second.containsMatchIn(s) }?.first }
}
