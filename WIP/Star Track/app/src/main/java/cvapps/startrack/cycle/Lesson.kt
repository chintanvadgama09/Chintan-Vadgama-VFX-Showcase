package cvapps.startrack.cycle

import cvapps.startrack.data.Fit
import cvapps.startrack.data.Item
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Session
import cvapps.startrack.data.Yoga

/**
 * Short yoga classes that belong to this section, made of poses the app has. They need no plan, and nothing but a mat. [diary] is what the diary calls it afterwards, so it gives nothing away.
 * [line] holds the poses with their seconds. After a slash comes what takes its place when the first one does not suit somebody. No Android in here.
 */
enum class Lesson(val title: String, val diary: String, val icon: String, val sub: String, val text: String, val care: String, private val line: String) {
    Cramps("Yoga for cramps", "Gentle yoga", "drop", "Slow, and mostly lying down", "Rocking your back, opening your hips and breathing deep into your belly. It brings warmth to where it cramps, and in studies yoga made period pain milder.",
        "Nothing should hurt more than before. A hot water bottle on your belly goes well with the last ten breaths. Pain that keeps you from your day belongs to a doctor.",
        "y.arrive:40/y.chair:40 y.cat:60/y.chcat:60 y.titli:40/y.chside:40 y.cobra:20/y.sphinx:25 y.balasana:75/y.chfold:40 y.onewind:30/y.chtwist:30 y.lyingtwist:30 y.lyingbutterfly:90 y.b.belly:90 y.shava:120/y.parsva:120/y.chrest:120"),
    Bump("Yoga in pregnancy", "Calm yoga", "baby", "Standing, sitting and breathing", "Loose shoulders, open hips, strong legs and a long breath: what helps now and at the birth. Nothing lies flat on the back, presses on the belly or can end in a fall.",
        "Ask your doctor before the first time. Keep a wall or a chair close, spread your knees to make room for the belly, and always be able to talk. Stop with bleeding, dizziness, pain, regular tightening or fluid.",
        "y.arrive:45/y.chair:45 y.neck:40 y.shoulder:40 y.side:40/y.chside:40 y.cat:60/y.chcat:60 y.titli:40 y.goddess:25 y.vira2:20 y.chdog:30 y.bhadra:60 y.balasana:45 y.b.nadi:120/y.b.belly:120 y.b.bhramari:80 y.parsva:180/y.chrest:180"),
    After("First yoga after the birth", "Soft yoga", "heart", "When you feel like it, not before", "For a neck and shoulders that carry and feed, a back that has worked hard, and a belly that learns to hold again. Breathe out slowly each time you move.",
        "After a caesarean, wait until your doctor has seen the scar. Nothing should pull, drip or bleed more afterwards. If it does, wait another week.",
        "y.arrive:40/y.chair:40 y.neck:45 y.shoulder:45 y.cat:60/y.chcat:60 y.balasana:45 y.setu:20 y.b.belly:120 y.shava:150/y.parsva:150/y.chrest:150"),
    Change("Yoga for these years", "Cooling yoga", "sun", "Steady legs, then a cool breath", "Strength for legs and bones, a little balance, and then the cooling breath and a long rest. It helps many with sleep, mood and hot flushes.",
        "Stand next to a wall for the balance. Skip what makes your joints complain.",
        "y.arrive:40/y.chair:40 y.side:40/y.chside:40 y.cat:45/y.chcat:45 y.vira2:25 y.tree:25/y.walltree:25/y.chtree:25 y.setu:30 y.viparita:120/y.lyingbutterfly:90 y.b.sheetali:90/y.b.long:90 y.b.nadi:120 y.shava:120/y.parsva:120/y.chrest:120");

    /** The class for a body like [fit]. */
    fun make(fit: Fit): Session { val l = line.split(' ').mapNotNull { x -> x.split('/').firstOrNull { fit.ok(Moves.of(it.substringBefore(':'))!!) }?.let { Item(it.substringBefore(':'), 1, it.substringAfter(':').toInt()) } }
        return Session("her.${name.lowercase()}", diary, "Calm and restore", Yoga.order(l.distinctBy { it.ex }), pace = fit.flow) }
    /** Every exercise that can be in it, for the tests. */
    internal val all get() = line.split(' ').flatMap { it.split('/') }.map { it.substringBefore(':') }
}
