package cvapps.expense.pay

import kotlin.math.abs

/** Added: became an entry. Known: you had typed it in yourself. Skipped: left out on purpose. Gone: undone, or returned by the bank. */
enum class State { New, Added, Known, Skipped, Gone }

/** One payment that was noticed, and what became of it. [ways]: where it was heard about. [sure]: the category is more than a guess at "other". */
class Seen(val id: String, val at: Long, val pay: Pay, val ways: Set<String>, val state: State = State.New, val txn: String = "", val sure: Boolean = true) {
    fun copy(pay: Pay = this.pay, ways: Set<String> = this.ways, state: State = this.state, txn: String = this.txn, sure: Boolean = this.sure) = Seen(id, at, pay, ways, state, txn, sure)
}

sealed interface Take {
    /** Not heard of before. */
    class New(val seen: Seen) : Take
    /** Heard about again from somewhere else; [seen] now knows everything both said, [before] is how it was. */
    class Same(val seen: Seen, val before: Seen) : Take
    /** The bank gave this money back. */
    class Back(val seen: Seen?) : Take
}

/**
 * Everything noticed so far, newest first. One payment is usually announced two or three times (the bank by message and by
 * email, the payment app on screen), and it must become one entry. The bank's 12-digit reference settles it; where one of them
 * doesn't carry it, the same amount within a quarter of an hour from a place that hasn't spoken yet is the same payment.
 */
class Log(val items: List<Seen> = emptyList()) {
    fun find(id: String) = items.firstOrNull { it.id == id }
    fun with(s: Seen) = Log(items.map { if (it.id == s.id) s else it })

    fun take(p: Pay, way: String, at: Long, id: String): Pair<Log, Take> {
        val same = items.filter { cents(it.pay.amount) == cents(p.amount) }
        if (p.back) {
            val hit = same.firstOrNull { p.ref.isNotEmpty() && it.pay.ref == p.ref } ?: same.firstOrNull { it.state == State.Added && (p.ref.isEmpty() || it.pay.ref.isEmpty()) && at - it.at in 0..4 * DAY }
            return this to Take.Back(hit)
        }
        val hit = (if (p.ref.isNotEmpty()) items.firstOrNull { it.pay.ref == p.ref } else null)
            ?: same.filter { (p.ref.isEmpty() || it.pay.ref.isEmpty()) && way !in it.ways && abs(at - it.at) <= (if (way == "mail" || "mail" in it.ways) 45 * MIN else 15 * MIN) }
                .minWithOrNull(compareBy<Seen> { it.pay.key != p.key || p.key.isEmpty() }.thenBy { abs(at - it.at) })
        if (hit == null) { val n = Seen(id, at, p, setOf(way)); return Log((items + n).sortedByDescending { it.at }.take(KEEP)) to Take.New(n) }
        val o = hit.pay
        val name = if (o.payee.isEmpty()) p.payee else o.payee
        val m = hit.copy(pay = Pay(o.amount, name, o.vpa.ifEmpty { p.vpa }, o.ref.ifEmpty { p.ref }, o.kind), ways = hit.ways + way)
        return with(m) to Take.Same(m, hit)
    }

    companion object {
        private const val MIN = 60_000L; private const val DAY = 86_400_000L; private const val KEEP = 800
        fun cents(v: Double) = Math.round(v * 100)
    }
}
