package cvapps.expense.data

import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

// ── currencies ────────────────────────────────────────────────
/** rate = from INR, only used to scale sample data. */
class Currency(val code: String, val sym: String, val name: String, val rate: Double)
val CURRENCIES = listOf(
    Currency("INR", "₹", "Indian Rupee", 1.0), Currency("USD", "$", "US Dollar", .012), Currency("EUR", "€", "Euro", .011),
    Currency("GBP", "£", "British Pound", .0094), Currency("AED", "AED\u00A0", "UAE Dirham", .044), Currency("CAD", "$", "Canadian Dollar", .016),
    Currency("AUD", "$", "Australian Dollar", .018), Currency("SGD", "$", "Singapore Dollar", .016), Currency("JPY", "¥", "Japanese Yen", 1.8),
)
fun currency(code: String) = CURRENCIES.firstOrNull { it.code == code } ?: CURRENCIES[1]
fun sym(code: String) = currency(code).sym

fun guessCurrency(): String {
    if (Regex("Kolkata|Calcutta").containsMatchIn(TimeZone.getDefault().id)) return "INR"
    return when (Locale.getDefault().country) {
        "IN" -> "INR"; "US" -> "USD"; "GB" -> "GBP"; "AE" -> "AED"; "CA" -> "CAD"; "AU" -> "AUD"; "SG" -> "SGD"; "JP" -> "JPY"
        "DE", "FR", "ES", "IT", "NL", "IE", "PT", "BE", "AT", "FI" -> "EUR"
        else -> "USD"
    }
}

// ── money ─────────────────────────────────────────────────────
// Hand-written instead of NumberFormat: it runs inside scroll and scrub frames, and it must match the web app digit for digit.
private fun group(n: Long, indian: Boolean): String {
    val s = n.toString()
    if (s.length <= 3) return s
    val b = StringBuilder(s.length + 4)
    val head = s.length - 3
    for (i in 0 until head) {
        b.append(s[i])
        val left = head - 1 - i
        if (left > 0 && (if (indian) left % 2 == 0 else left % 3 == 0)) b.append(',')
    }
    return b.append(',').append(s, head, s.length).toString()
}

private fun plain(a: Double, dec: Int, indian: Boolean): String {
    val p = if (dec == 0) 1L else 10.0.pow(dec).toLong()
    val r = Math.round(a * p)
    val whole = group(r / p, indian)
    return if (dec == 0) whole else whole + "." + (r % p).toString().padStart(dec, '0')
}

private fun compactNum(a: Double, cur: String): String {
    val (div, suffix) = when {
        cur == "INR" -> if (a >= 1e7) 1e7 to "Cr" else if (a >= 1e5) 1e5 to "L" else 1e3 to "K"
        a >= 1e9 -> 1e9 to "B"
        a >= 1e6 -> 1e6 to "M"
        else -> 1e3 to "K"
    }
    val r = Math.round(a / div * 10)
    val whole = group(r / 10, cur == "INR")
    return (if (r % 10 == 0L) whole else "$whole.${r % 10}") + suffix
}

/** Number without the currency symbol. [dec] = null picks decimals the way the web app does. */
fun num(v: Double, cur: String, compact: Boolean = false, dec: Int? = null): String {
    val a = abs(v)
    val s = if (compact && a >= 10000) compactNum(a, cur)
    else plain(a, dec ?: if (cur == "JPY") 0 else if (a < 1000 && Math.round(a * 100) % 100 != 0L) 2 else 0, cur == "INR")
    return if (v <= -0.005) "−$s" else s
}

/** Never rounded: for money that somebody actually has to hand over. */
fun cash(v: Double, cur: String): String = money(v, cur, dec = if (Math.round(v * 100) % 100 == 0L) 0 else 2)
fun money(v: Double, cur: String, compact: Boolean = false, dec: Int? = null): String {
    val s = num(v, cur, compact, dec)
    return if (s[0] == '−') "−" + sym(cur) + s.substring(1) else sym(cur) + s
}
fun short(v: Double, cur: String) = money(v, cur, compact = true, dec = 0)

/** Big figures on cards: whole numbers above a thousand, compact above a crore. */
fun fig(v: Double, cur: String) = num(v, cur, compact = abs(v) >= 1e7, dec = if (abs(v) >= 1000) 0 else null)

fun change(a: Double, b: Double): Double? = if (b != 0.0) (a - b) / b else if (a != 0.0) null else 0.0

/** Round axis: a tidy max and evenly spaced ticks from 0. */
class Axis(val max: Double, val ticks: List<Double>)
fun axis(v: Double, n: Int = 4): Axis {
    if (!(v > 0)) return Axis(1.0, listOf(0.0))
    val raw = v / n
    val p = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * p }.firstOrNull { it >= raw - 1e-9 } ?: (10 * p)
    val count = ceil(v / step - 1e-9).toInt().coerceAtLeast(1)
    return Axis(step * count, List(count + 1) { it * step })
}

// ── dates ─────────────────────────────────────────────────────
fun today(): Int = LocalDate.now().toEpochDay().toInt()
fun dateOf(day: Int): LocalDate = LocalDate.ofEpochDay(day.toLong())
fun str(day: Int): String = dateOf(day).toString()
fun monthOf(day: Int): Int = dateOf(day).let { it.year * 12 + it.monthValue - 1 }
/** "2027-01", the way a month is stored. */
fun monthKey(mi: Int): String = "${mi / 12}-${(mi % 12 + 1).toString().padStart(2, '0')}"
fun daysIn(mi: Int): Int = LocalDate.of(mi / 12, mi % 12 + 1, 1).lengthOfMonth()
fun firstDay(mi: Int): Int = LocalDate.of(mi / 12, mi % 12 + 1, 1).toEpochDay().toInt()
/** Sunday = 0, like JavaScript. 1 Jan 1970 was a Thursday. */
fun dow(day: Int): Int = Math.floorMod(day + 4, 7)

fun monName(mi: Int) = Lang.loc.mon[mi % 12]
fun fmtDay(day: Int): String {
    val d = dateOf(day)
    return "${Lang.loc.dow[dow(day)]} ${d.dayOfMonth.toString().padStart(2, '0')} ${Lang.loc.mon[d.monthValue - 1]}"
}
fun fmtMonth(mi: Int) = "${monName(mi)} ${mi / 12}"
fun monthOnly(mi: Int): String = Month.of(mi % 12 + 1).getDisplayName(TextStyle.FULL_STANDALONE, Locale.forLanguageTag(Lang.code))
fun longMonth(mi: Int) = "${monthOnly(mi)} ${mi / 12}"
fun relDay(day: Int): String {
    val n = today()
    return if (day == n) t("rel.today") else if (day == n - 1) t("rel.yesterday") else fmtDay(day)
}

// ── keypad maths ──────────────────────────────────────────────
private val PART = Regex("""[+-]?[\d.]+""")
fun evaluate(expr: String): Double = Math.round(PART.findAll(expr).sumOf { it.value.toDoubleOrNull() ?: 0.0 } * 100) / 100.0
fun trimNum(v: Double): String = plain(v, 2, false).replace(",", "").trimEnd('0').trimEnd('.')

/** "1200-350" → "1,200 − 350", grouping each number as it is typed. */
fun pretty(expr: String, cur: String): String {
    val out = StringBuilder()
    val seg = StringBuilder()
    fun flush() {
        if (seg.isEmpty()) return
        val dot = seg.indexOf('.')
        val whole = if (dot < 0) seg.toString() else seg.substring(0, dot)
        out.append(if (whole.isEmpty()) "0" else group(whole.toLongOrNull() ?: 0, cur == "INR"))
        if (dot >= 0) out.append('.').append(seg, dot + 1, seg.length)
        seg.clear()
    }
    for (c in expr) if (c == '+' || c == '-') { flush(); out.append(if (c == '-') " − " else " + ") } else seg.append(c)
    flush()
    return out.toString()
}
