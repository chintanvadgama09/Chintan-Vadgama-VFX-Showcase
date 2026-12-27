package cvapps.expense.data

import cvapps.expense.pay.Guess

/** Small guesses that save taps while typing. Whatever you pick yourself always stays. */
object Smart {
    /** Where a note like this went before, or where it most likely belongs. */
    fun cat(note: String, sn: Snap): String? {
        val q = note.trim().lowercase(); if (q.length < 3) return null
        val mine = sn.own.asSequence().filter { !it.income && it.note.isNotEmpty() }.take(1500)
        return (mine.firstOrNull { it.note.lowercase() == q } ?: if (q.length > 3) mine.firstOrNull { it.note.lowercase().startsWith(q) } else null)?.category?.takeIf { c -> sn.s.cats(false).any { it.id == c } } ?: Guess.cat(note)
    }
    private val NUM = Regex("""(?:^|\s)(?:₹|rs\.?)?\s?(\d{1,7}(?:\.\d{1,2})?)(?:\s?(?:₹|rs\.?|/-))?(?=\s|$)""", RegexOption.IGNORE_CASE)
    /** "chai 20" is an amount and a note in one go. Only when there is exactly one number and some words. */
    fun split(note: String): Pair<String, Double>? {
        val m = NUM.findAll(note).toList().singleOrNull() ?: return null
        val rest = note.removeRange(m.range).trim().replace(Regex("\\s+"), " "); val v = m.groupValues[1].toDoubleOrNull() ?: return null
        return if (v > 0 && rest.count { it.isLetter() } >= 2 && rest.none { it.isDigit() }) rest to v else null
    }
}
