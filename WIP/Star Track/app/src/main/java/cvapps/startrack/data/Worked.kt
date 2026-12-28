package cvapps.startrack.data

import cvapps.startrack.body.Move
import cvapps.startrack.body.Muscle
import cvapps.startrack.body.moveOf
import kotlin.math.max
import kotlin.math.min

/** What a number of exercises does to the muscles, added up. Each comes with how many sets of it there are; a muscle that only helps gets half of them. */
class Worked(l: List<Pair<Ex, Int>>) {
    private val sets = FloatArray(Move.MUSCLES); private val main = BooleanArray(Move.MUSCLES); private val pulled = BooleanArray(Move.MUSCLES)
    init { for ((e, n) in l) { val g = moveOf(e.id, "", e.motion)?.glow ?: continue
        for (m in sets.indices) { val hi = max(g[m], g[m + Move.MUSCLES]); if (hi > .9f) { main[m] = true; sets[m] += n.toFloat() } else if (hi > 0f) sets[m] += n / 2f; if (min(g[m], g[m + Move.MUSCLES]) < 0f) pulled[m] = true } } }
    fun of(m: Muscle) = sets[m.ordinal]
    /** The muscles that got something, the ones with the most first, and the ones that were only stretched. */
    val worked = Muscle.entries.filter { of(it) > 0f }.sortedWith(compareByDescending<Muscle> { main[it.ordinal] }.thenByDescending { of(it) })
    val stretched = Muscle.entries.filter { pulled[it.ordinal] && of(it) == 0f }
    /** The ones that are what an exercise is for, not only helpers. */
    val aims = worked.filter { main[it.ordinal] }
    /** The big ones that got nothing at all. */
    val missing = BIG.filter { of(it) == 0f }
    val empty get() = worked.isEmpty() && stretched.isEmpty()
    /** How the figure shows it. Red are the muscles with [lot] sets or more, or without a number the ones an exercise is for. */
    fun glow(lot: Float? = null) = FloatArray(Move.MUSCLES * 2) { val i = it % Move.MUSCLES; if (if (lot != null) sets[i] >= lot else main[i]) 1f else if (sets[i] > 0f) .45f else if (pulled[i]) -1f else 0f }

    companion object {
        /** From this many sets in a week on, a muscle counts as well trained on the map. */
        const val LOT = 6f
        private val BIG = listOf(Muscle.Chest, Muscle.Lats, Muscle.SideDelt, Muscle.Abs, Muscle.Glutes, Muscle.Quads, Muscle.Hams, Muscle.Calves)
        /** Everything done in the seven days up to [day]. */
        fun week(day: Int) = Worked(Train.history().filter { it.first.day in day - 6..day }.flatMap { (_, w) -> w.done.mapNotNull { (id, l) -> Moves.of(id)?.let { it to l.size } } })
        fun of(s: Session) = Worked(s.items.map { it.e to it.sets })
        /** What [e] does for [m]: 1 is made for it, 2 stretches it, 3 helps a little, 0 nothing. */
        fun rank(e: Ex, m: Muscle): Int { val g = moveOf(e.id, "", e.motion)?.glow ?: return 0; val hi = max(g[m.ordinal], g[m.ordinal + Move.MUSCLES]); return if (hi > .9f) 1 else if (min(g[m.ordinal], g[m.ordinal + Move.MUSCLES]) < 0f) 2 else if (hi > 0f) 3 else 0 }
    }
}
