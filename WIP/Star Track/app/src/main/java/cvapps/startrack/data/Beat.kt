package cvapps.startrack.data

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Every sound of the app, made out of sums: dhol, tabla, claps, sticks, strings and bells. No recordings, so there is nobody to pay and nothing to download, and every song can go at any speed.
 * No Android in here. What plays it is Sound.kt.
 */
object Beat {
    const val RATE = 32_000
    /** One sound at one moment, in beats from the start of the loop. */
    class Hit(val at: Double, val sound: String, val note: Int, val gain: Float)
    class Tune(val loop: Double, val hits: List<Hit>)

    // ── the songs ──
    // sound, loudness, then bars of four beats that come round until there are eight. 16 signs in a bar are sixteenths, 12 are triplets, which is what makes Bhangra and Garba swing.
    // x is a hit, X a loud and o a soft one. Strings have notes instead: half steps above A, counted 0 to 9 and then a to z. "@8" after a name means only in that bar.
    private const val WARM = """
kick .7 x.......x.......
shake .35 x.x.x.x.x.x.x.x.
clap .3 ....x.......x...
ta .22 ..x..x.x..x..x.x
pad .2 c............... 8............... f............... a...............
pad .16 f............... c............... j............... e...............
pad .16 j............... f............... m............... h...............
bass .5 0.....0...0..... 8.....8...8..... 3.....3...3..... a.....a...a.....
pluck .3 ................ ....j...m.j..... ................ ....e...h.e.....
"""
    private const val BOLLY = """
kick .95 x...x...x...x...
clap .5 ....x.......x...
clap@8 .5 ....x.......x.xx
hat .3 ..x...x...x...x.
ge .75 x..x......x.....
ta .5 ..x..x.x.x..x.xx ..x..x.x.xx.x.xo
bass .6 0..0..0.5..5..3. 0..0..0.8..8..7.
pluck .42 ................ ................ j.j.k.j.h...f... h.h.j.h.f...e... f.f.h.f.e...c... e...f...e...c... j.j.k.j.m...k... j.h.f.e.c.......
bell .2 c............... 8............... c............... 8...............
"""
    private const val BHANGRA = """
dha 1 x.o......x.. x.o......x.o
na .7 ...x.oX.o..x ...x.oX.ox.x
kick .55 x..x..x..x..
clap .4 ...x.....x..
clap@8 .5 ...x..x..xxx
bass .5 0..0.....7.a 0..0.....5.4
pluck .42 o.oq.os.q... o.oq.ot.s.q. o.oq.os.v... t.s..q.o.... ............ ............ o.oq.ot.s.q. t.s..q.o....
"""
    private const val GARBA = """
ge .9 x.o..xo..x.. x.o..xo..x.o
ta .6 ..x..x..x..x .xx..x..xx.x
clap .5 x..x..x..x..
clap@8 .55 x..x..x.xx..
kick .5 x.....x.....
bass .5 0.....7..... 0.....5..7..
bell .3 g.gj.gg.ec.. e.eg.ee.c9.. g.gj.gl.jg.. e.ge.cc..... ............ ............ l.lo.ll.jg.. e.ge.cc.....
"""
    private const val RAAS = """
stick .6 x..x..x..x.. x..x..x..x.. x..x..x..x.. x..x..x.xx.x
ge .9 x....xx..x.. x....xx..x.o
ta .55 ..xx.x..xx.x
kick .6 x..x..x..x..
clap .3 ...x.....x..
bass .5 0.....0..7.. 5.....5..7..
bell .3 ............ ............ j.jl.jg..e.. g.gj.ge..c.. e..g..j..l.. j.g.e.c..... j.jl.jo..l.. j.g.e.c.....
"""
    private const val LATIN = """
kick .9 x...x...x...x...
snare .5 ...x..x....x..x.
snare@8 .5 ...x..x....x.xxx
shake .3 x.xxx.xxx.xxx.xx
hi .4 ..x...xx..x...xx
lo .45 ......x.......x.
clave .28 x..x..x.....x... ....x...x..x..x.
bass .65 0..0..0...0.0... 8..8..8...8.8... 3..3..3...3.3... a..a..a...a.a...
pluck .34 ................ ................ j..j..h.f...h... e..e..h.e....... o..m..j.h...j... c..f..j.f....... j..j..m.j...h... e..h..e.........
"""
    private const val AERO = """
kick 1 x...x...x...x...
clap .55 ....x.......x...
open .3 ..x...x...x...x.
hat .2 x.xxx.xxx.xxx.xx
snare@8 .4 ........x.x.xxxx
bass .55 ..0.0.0...0.0.0. ..0.0.0...0.0.0. ..8.8.8...8.8.8. ..a.a.a...a.a.a.
pad .13 c............... c............... 8............... a...............
pad .11 j............... j............... f............... e...............
pluck .3 c..c..f...j..... c..c..f...m..... 8..8..c...f..... a..a..e...h.....
"""
    private const val COOL = """
pad .26 c............... 8............... 5............... 7...............
pad .2 f............... c............... 8............... b...............
pad .2 j............... f............... c............... e...............
shake .14 ....x.......x...
bell .3 ....o...j...f... ....k...f...c... ....h...c...8... ....j...e...b...
"""
    /** Four strings of a tanpura, one after the other, for as long as anybody sits. */
    val DRONE = Tune(6.0, listOf(Hit(0.0, "tan", 7, .8f), Hit(1.5, "tan", 12, .8f), Hit(3.0, "tan", 12, .7f), Hit(4.5, "tan", 0, 1f)))
    private val tunes: Map<Rhythm, Tune> by lazy { mapOf(Rhythm.Warm to WARM, Rhythm.Bolly to BOLLY, Rhythm.Bhangra to BHANGRA, Rhythm.Garba to GARBA, Rhythm.Raas to RAAS, Rhythm.Latin to LATIN, Rhythm.Aero to AERO, Rhythm.Cool to COOL).mapValues { read(it.value) } }
    fun of(r: Rhythm) = tunes.getValue(r)
    private val STRINGS = setOf("bass", "pluck", "bell", "pad")
    private fun read(s: String): Tune { val out = ArrayList<Hit>()
        for (l in s.trim().lines()) { val w = l.split(' '); val name = w[0].substringBefore('@'); val only = w[0].substringAfter('@', "").toIntOrNull(); val gain = w[1].toFloat(); val bars = w.drop(2)
            for (b in 0 until 8) { if (only != null && b != only - 1) continue; val bar = bars[b % bars.size]; require(bar.length == 16 || bar.length == 12) { l }
                bar.forEachIndexed { i, c -> if (c != '.') { val at = b * 4 + i * 4.0 / bar.length; out += if (name in STRINGS) Hit(at, name, c.digitToInt(36), gain) else Hit(at, name, 0, gain * when (c) { 'X' -> 1.3f; 'o' -> .5f; else -> 1f }) } } } }
        return Tune(32.0, out.sortedBy { it.at }) }

    /** Samples in one beat. */
    fun per(bpm: Float) = 60.0 / bpm * RATE
    /**
     * Adds [n] samples of [t] to [out]. [pos] is how many samples after the first beat they begin. It runs on through every loop, and below zero there is a count-in: a click on each beat, four loud ones last.
     * Nothing sounds that would have begun before [since], so starting in the middle does not smear.
     */
    fun mix(t: Tune, bpm: Float, pos: Long, since: Long, out: FloatArray, n: Int, gain: Float) { val per = per(bpm); val loop = t.loop * per
        val from = floor((pos - 5.0 * RATE) / loop).toInt(); val to = floor((pos + n) / loop).toInt()
        for (k in max(from, 0)..to) for (h in t.hits) { val at = ((h.at + k * t.loop) * per).roundToLong(); if (at >= since && at < pos + n) add(sound(h.sound, h.note), at - pos, out, n, h.gain * gain) }
        if (pos < 0) for (b in floor(pos / per).toInt()..-1) { val at = (b * per).roundToLong(); if (at >= since && at < pos + n) add(sound(if (b >= -4) "stick" else "hat", 0), at - pos, out, n, (if (b >= -4) .6f else .3f) * gain) } }
    private fun add(s: FloatArray, off: Long, out: FloatArray, n: Int, g: Float) { if (off + s.size <= 0) return; val a = max(0L, off).toInt(); val b = min(n.toLong(), off + s.size).toInt(); val d = off.toInt(); for (i in a until b) out[i] += s[i - d] * g }

    // ── the instruments ──
    private val made = HashMap<String, FloatArray>()
    /** A sound, worked out the first time it is needed. */
    @Synchronized fun sound(name: String, note: Int): FloatArray = made.getOrPut("$name$note") { val s = build(name, note); val top = s.maxOf { abs(it) }.coerceAtLeast(1e-6f); val end = min(s.size, RATE / 100); for (i in s.indices) s[i] = s[i] / top * min(1f, (s.size - i) / end.toFloat()); s }
    private const val TAU = (2 * PI).toFloat()
    private fun make(secs: Float, f: (Float) -> Float) = FloatArray((secs * RATE).toInt()) { f(it / RATE.toFloat()) }
    private fun wave(f: Float, t: Float) = sin(TAU * ((f * t) % 1f))
    private fun hz(note: Int) = 110f * 2f.pow(note / 12f)
    /** A drum skin: the pitch slides from [a] to [b]. Pushed a little, because the speaker of a phone cannot play the lowest part and the ear fills it in from the overtones. */
    private fun drum(secs: Float, a: Float, b: Float, slide: Float, fade: Float, drive: Float): FloatArray { var ph = 0f; return make(secs) { t -> ph += (b + (a - b) * exp(-t * slide)) / RATE; tanh((sin(TAU * (ph % 1f)) + .3f * sin(TAU * (ph * 2 % 1f))) * exp(-t * fade) * drive) } }
    private fun noise(secs: Float, seed: Long, env: (Float) -> Float): FloatArray { val r = Random(seed); return make(secs) { (r.nextFloat() * 2 - 1) * env(it) } }
    /** Takes the low part out of a noise, so it hisses. */
    private fun thin(s: FloatArray, times: Int): FloatArray { repeat(times) { var last = 0f; for (i in s.indices) { val x = s[i]; s[i] = x - last; last = x } }; return s }
    /** Lets only what is around [f] through. */
    private fun band(s: FloatArray, f: Float, q: Float): FloatArray { val w = TAU * f / RATE; val a = sin(w) / (2 * q); val c = kotlin.math.cos(w); var x1 = 0f; var x2 = 0f; var y1 = 0f; var y2 = 0f; for (i in s.indices) { val x = s[i]; val y = (a * x - a * x2 + 2 * c * y1 - (1 - a) * y2) / (1 + a); x2 = x1; x1 = x; y2 = y1; y1 = y; s[i] = y }; return s }
    private fun blend(a: FloatArray, b: FloatArray, g: Float) = FloatArray(max(a.size, b.size)) { (a.getOrElse(it) { 0f }) + g * b.getOrElse(it) { 0f } }
    /** A string that was plucked: a burst of noise that goes round and loses its edge each time. */
    private fun string(f: Float, secs: Float, keep: Float): FloatArray { val n = (RATE / f).roundToInt().coerceAtLeast(2); val r = Random(7); val line = FloatArray(n) { r.nextFloat() * 2 - 1 }; var last = 0f; for (i in 0 until n) { last += (line[i] - last) * .55f; line[i] = last }; var k = 0; return make(secs) { val x = line[k]; val y = line[(k + 1) % n]; line[k] = (x + y) * .5f * keep; k = (k + 1) % n; x } }
    /** Overtones ([over] each a multiple of [f], with how loud and how fast it dies) on top of each other. */
    private fun ring(f: Float, secs: Float, vararg over: Triple<Float, Float, Float>) = make(secs) { t -> var x = 0f; for ((m, a, d) in over) x += a * wave(f * m, t) * exp(-t * d); x * min(1f, t * 400) }

    private fun build(name: String, note: Int): FloatArray = when (name) {
        "kick" -> blend(drum(.3f, 330f, 62f, 38f, 11f, 2.2f), noise(.012f, 1) { exp(-it * 300) }, .4f)
        "dha" -> blend(drum(.42f, 210f, 82f, 24f, 7.5f, 2.6f), band(noise(.03f, 2) { exp(-it * 120) }, 900f, 1f), .8f)
        "ge" -> drum(.42f, 88f, 138f, 13f, 7f, 2f)
        "na" -> blend(ring(430f, .16f, Triple(1f, .7f, 34f), Triple(1.83f, .5f, 40f), Triple(2.95f, .35f, 52f)), thin(noise(.05f, 3) { exp(-it * 95) }, 1), .35f)
        "ta" -> blend(ring(372f, .28f, Triple(1f, .6f, 13f), Triple(2f, .6f, 15f), Triple(3f, .35f, 22f)), thin(noise(.02f, 4) { exp(-it * 200) }, 1), .25f)
        "clap" -> band(noise(.2f, 5) { t -> (if (t < .011f) exp(-t * 180) else if (t < .023f) exp(-(t - .011f) * 180) else exp(-(t - .023f) * 26)) }, 1350f, .9f)
        "snare" -> blend(drum(.18f, 260f, 185f, 40f, 24f, 1.4f), thin(noise(.2f, 6) { exp(-it * 22) }, 1), .6f)
        "hat" -> thin(noise(.06f, 8) { exp(-it * 80) }, 2)
        "open" -> thin(noise(.22f, 9) { exp(-it * 15) }, 2)
        "shake" -> thin(noise(.09f, 10) { min(1f, it / .018f) * exp(-it * 42) }, 1)
        "stick" -> ring(1850f, .1f, Triple(1f, 1f, 62f), Triple(1.48f, .6f, 78f), Triple(2.2f, .3f, 110f))
        "clave" -> ring(2450f, .08f, Triple(1f, 1f, 60f))
        "hi" -> drum(.24f, 350f, 318f, 30f, 15f, 1.2f)
        "lo" -> drum(.3f, 236f, 208f, 30f, 12f, 1.3f)
        "bass" -> hz(note).let { f -> make(.5f) { t -> tanh((wave(f, t) + .45f * wave(f * 2, t) + .2f * wave(f * 3, t)) * 1.5f) * min(1f, t * 200) * exp(-t * 3.6f) } }
        "pluck" -> string(hz(note), .6f, .991f)
        "bell" -> ring(hz(note), 1.3f, Triple(1f, 1f, 3.4f), Triple(2f, .5f, 5f), Triple(3f, .28f, 8f), Triple(4.02f, .16f, 11f), Triple(6.8f, .08f, 20f))
        "pad" -> hz(note).let { f -> make(3.4f) { t -> (wave(f, t) + wave(f * 1.004f, t) + .45f * wave(f * 2, t) + .2f * wave(f * 3.003f, t)) * min(1f, t / .5f) * min(1f, (3.4f - t) / 1.1f) } }
        // The overtones of a tanpura bloom one after the other: that is the shimmer.
        "tan" -> hz(note).let { f -> make(4.6f) { t -> var x = 0f; for (k in 1..13) x += wave(f * k, t) / k.toFloat().pow(.75f) * exp(-t * (.55f + .1f * k)) * (1 - exp(-t * 26 / k)); x } }
        // ── chimes ──
        "Bowl" -> ring(196f, 4.4f, Triple(1f, 1f, .8f), Triple(1.004f, .6f, .8f), Triple(2.71f, .5f, 1.3f), Triple(5.1f, .25f, 2.4f), Triple(8.3f, .1f, 4.5f))
        "Ding" -> ring(784f, 1f, Triple(1f, 1f, 4.5f), Triple(2f, .35f, 7f), Triple(3.01f, .15f, 12f))
        "Tick" -> ring(1175f, .07f, Triple(1f, 1f, 65f))
        "Go" -> ring(1568f, .35f, Triple(1f, 1f, 10f), Triple(2f, .3f, 16f))
        "Done" -> FloatArray((1.9f * RATE).toInt()).also { o -> listOf(12, 16, 19, 24).forEachIndexed { i, x -> add(sound("bell", x + 12), (i * .14f * RATE).toLong(), o, o.size, .7f) } }
        "In" -> glide(330f, 440f); "Out" -> glide(440f, 330f)
        else -> FloatArray(1) }
    private fun glide(a: Float, b: Float): FloatArray { var ph = 0f; return make(.9f) { t -> val u = t / .9f; ph += (a + (b - a) * u) / RATE; sin(TAU * (ph % 1f)) * sin(PI.toFloat() * u) } }

    /** Short signs that say something without words, and how loud they are. */
    enum class Chime(val gain: Float) { Bowl(.8f), Ding(.55f), Tick(.4f), Go(.5f), Done(.7f), In(.22f), Out(.22f); val sound get() = sound(name, 0) }
}
