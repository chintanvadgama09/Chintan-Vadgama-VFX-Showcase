package cvapps.startrack.cycle

import cvapps.startrack.data.Aim
import cvapps.startrack.data.Mode

/**
 * What a pregnancy and the weeks after a birth change about training. After the NHS, the CDC and the Ministry of Ayush: nothing with jumps or a risk of falling, nothing on the belly, no deep twists,
 * strong backbends or head-down poses, no straining and no held breath. From week 16 nothing flat on the back either, and nothing that needs the belly or perfect balance.
 * After a birth the belly muscles and the pelvic floor heal first: sport begins after the check at six weeks, jumps and hard work for the belly six weeks later.
 * No Android in here, and tests go through every exercise there is.
 */
object Gentle {
    /** Weeks in which only walking, breathing, stretching and the pelvic floor are asked for, and when jumps and planks are back. In days after the birth. */
    const val REST = 42; const val FRESH = 84
    /** The first week in which lying flat on the back is out. */
    const val FLAT = 16

    private fun ids(s: String) = s.split(' ', '\n').filter { it.isNotEmpty() }.toSet()
    /** Not at any time in a pregnancy. */
    val never = ids("""
burpee jumpsquat jacks highknees skater rope climber treadrun bikehard
superman snowangel yraise dbchest cobra pronelift backext legcurl surya
crunch legraise hollow hangraise wheelroll cabcrunch twist bicycle dbtwist worldstretch seattwist
pike wallhold declpush dand pistol sldl bulgarian walklunge
deadlift bbsquat frontsquat bblunge bbrdl bbpress bbrow bbbench bbincl closeb bbcalf hipthrust swing pullup chinup negpull bardip chestdip farmer
y.surya y.halfwheel y.boat y.halfcamel y.camel y.vakra y.matsyendra y.lyingtwist y.chtwist y.kati y.makara y.sphinx y.cobra y.locust y.bow y.lowplank y.sideplank y.crow
y.sarvanga y.hala y.halfplough y.matsya y.legs y.cycle y.wind y.paschim y.tree y.eagle y.dancer y.vira3 y.halfmoon y.b.kapal y.b.bhastrika y.b.box
d.dhoom d.dhamaalj d.punjab d.jumpjack d.fudardi d.twist""")
    /** Flat on the back: not from week [FLAT] on. */
    val flat = ids("""
bridge slbridge dbbridge walkout slidecurl squeeze slr deadbug dbbench dbfloor kbfloor dbfly floorfly dbpullover skull
y.setu y.oneleg y.onewind y.legstretch y.figure4 y.happybaby y.lyingbutterfly y.viparita y.nidra y.shava""")
    /** Where the belly is in the way, or balance has to be better than it is then: not from week [FLAT] on. */
    val big = ids("""
plank sideplank planktap pushup widepush diamond slowpush downdog invrow chairdip wallsit legpress machrow revdeck seatfold thread
kblunge dblunge sidelunge stepup dbstep slcalf
y.hasta y.wide y.parvata y.garland y.janushir y.shashanka y.puppy y.plank y.thread y.halfsun y.moon y.chsun y.chfold y.anjaney
d.chaffa d.reggae d.faslan d.raaslow d.naagin d.latka d.hook""")
    /** Too much for a belly and a pelvic floor that are still healing. */
    val healing = ids("""
burpee jumpsquat jacks highknees skater rope climber treadrun bikehard
crunch legraise hollow hangraise wheelroll cabcrunch twist bicycle dbtwist plank sideplank planktap pike wallhold surya
pushup widepush diamond slowpush declpush dand pullup chinup negpull bardip chestdip invrow
deadlift bbsquat frontsquat bblunge bbrdl bbpress bbrow bbbench bbincl closeb bbcalf hipthrust swing farmer pistol bulgarian
y.surya y.boat y.legs y.halfplough y.cycle y.crow y.sarvanga y.hala y.camel y.bow y.locust y.matsya y.halfwheel y.plank y.lowplank y.sideplank y.vira3 y.halfmoon y.dancer y.b.kapal y.b.bhastrika
d.dhoom d.dhamaalj d.punjab d.jumpjack d.reggae""")
    private val late = never + flat + big

    /** Whether it still matters for training. A year after a birth nothing is left of it. */
    fun on(c: Carry?) = c != null && (c.pregnant || (c.days ?: 999) < FRESH)
    /** The exercises, poses and steps that are out for now. */
    fun out(c: Carry?): Set<String> = if (c == null || !on(c)) emptySet() else if (!c.pregnant) healing else if (c.week!! < FLAT) never else late
    /** The part of [c] a plan depends on, as one word. Empty when there is none. */
    fun mark(c: Carry?) = if (c == null || !on(c)) "" else if (!c.pregnant) (if ((c.days ?: 0) < REST) "b0" else "b1") else if (c.week!! < FLAT) "w1" else "w2"
    /** Why something is out, for somebody who picks it by hand. */
    fun against(id: String, c: Carry) = when { c.hush -> "Not for you right now."; !c.pregnant -> "Too early. Your belly and pelvic floor get twelve weeks after the birth."
        id in never -> "Not during a pregnancy."; id in flat -> "Not from week $FLAT on: lying flat on your back for long can make you dizzy."; else -> "Not from week $FLAT on: your belly and your balance have changed." }

    /** Goals that suit it: nothing about losing fat, heavy weights or speed. */
    fun aim(a: Aim) = when (a) { Aim.Muscle, Aim.Strong, Aim.Lean -> Aim.Fit; Aim.Power, Aim.Bend -> Aim.Whole; Aim.Burn -> Aim.Easy; else -> a }
    /** The goal once it is over: the one from before is back, unless she has picked another one since. */
    fun home(old: Aim?, now: Aim) = if (old != null && aim(old) == now) old else now
    /** Why a plan has to wait altogether, or null. While the section is locked it does not say why. */
    fun wait(c: Carry?, m: Mode): String? = if (c == null || c.pregnant || (c.days ?: 999) >= REST || m == Mode.Yoga) null else if (c.hush) "${m.label} rests for now. Short walks and slow breathing are all you need, and gentle Yoga is fine as soon as you feel like it."
        else "Your body is healing from the birth. Short walks, slow breathing and the pelvic floor are all it needs now. Gentle Yoga is fine as soon as you feel like it, and ${m.label} is back after your check at six weeks."

    /** What a plan does about it, an icon and a sentence each. */
    fun why(c: Carry): List<Pair<String, String>> = if (c.hush) listOf("leaf" to "Gentler for now: no jumps, lighter weights and longer rests.", "shield" to "You should always be able to talk. Stop when something does not feel right.")
        else if (c.pregnant) listOf(
            "baby" to "Week ${c.week}: no jumps, nothing that can end in a fall, nothing on your belly and no deep twists" + (if (c.week!! >= FLAT) ", and nothing flat on your back." else ". From week $FLAT on nothing flat on your back either."),
            "calm" to "You should always be able to talk. Drink enough, keep cool, and rest longer whenever you like.",
            "shield" to "Ask your doctor before you start. Stop with bleeding, dizziness, chest pain, pain in the calf, regular tightening or fluid.")
        else listOf("baby" to "${(c.days ?: 0) / 7} weeks after the birth: no jumps, no planks and no sit-ups until week 12, so that your belly and pelvic floor can close and get strong again.",
            "shield" to "Stop when something pulls, drips or bleeds, and ask at your check-up.")
}
