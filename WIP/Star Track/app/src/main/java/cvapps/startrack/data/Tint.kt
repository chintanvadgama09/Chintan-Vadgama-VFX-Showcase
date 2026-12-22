package cvapps.startrack.data

import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Accent colours. Every one is worked out from a hue in OKLCH, a colour space where equal numbers look equally bright,
 * so any hue you pick keeps text readable in both themes. The unit tests check the contrast of all 360.
 */
object Tint {
    class Look(val fill: Int, val ink: Int, val text: Int, val soft: Int)
    /** 0 lime, 1 to 8 the hues below, 9 plain ink, -1 the phone's wallpaper, 1000 and up your own hue. */
    val NAMES = listOf("Lime", "Mint", "Aqua", "Sky", "Iris", "Orchid", "Rose", "Tangerine", "Sun", "Ink")
    private val HUES = listOf(122, 165, 200, 240, 285, 325, 8, 58, 92, 0)
    const val WALL = -1; const val OWN = 1000
    fun hue(id: Int) = if (id >= OWN) (id - OWN).coerceIn(0, 359) else HUES[id.coerceIn(0, 9)]

    // how light each hue has to be to look its best: yellow is bright by nature, blue is not
    private val LIGHT = listOf(0 to .73f, 30 to .74f, 58 to .79f, 92 to .87f, 122 to .89f, 165 to .84f, 200 to .83f, 240 to .77f, 285 to .73f, 325 to .75f, 360 to .73f)
    private fun light(h: Int): Float { val i = LIGHT.indexOfFirst { it.first >= h }.coerceAtLeast(1); val (a, p) = LIGHT[i - 1]; val (b, q) = LIGHT[i]; return p + (q - p) * (h - a) / (b - a) }

    fun look(id: Int, dark: Boolean): Look = when {
        id == 0 -> if (dark) Look(0xFFC6F24E.toInt(), 0xFF14180A.toInt(), 0xFFC6F24E.toInt(), 0xFF2A3315.toInt()) else Look(0xFFBDEB3F.toInt(), 0xFF151A08.toInt(), 0xFF4B6B00.toInt(), 0xFFE6F6BC.toInt())
        id == 9 -> if (dark) Look(0xFFF3F5EE.toInt(), 0xFF14160F.toInt(), 0xFFF3F5EE.toInt(), 0xFF2B2E28.toInt()) else Look(0xFF1B1E16.toInt(), 0xFFFFFFFF.toInt(), 0xFF1B1E16.toInt(), 0xFFE0E4D7.toInt())
        else -> { val h = hue(id); val l = light(h); if (dark) Look(rgb(l, .175f, h), rgb(.2f, .035f, h), rgb(maxOf(l, .78f), .14f, h), rgb(.3f, .055f, h)) else Look(rgb(l, .175f, h), rgb(.2f, .04f, h), rgb(.46f, .13f, h), rgb(.945f, .045f, h)) }
    }

    private fun linear(l: Float, c: Float, h: Int): FloatArray { val r = Math.toRadians(h.toDouble()); val a = c * cos(r).toFloat(); val b = c * sin(r).toFloat()
        val x = (l + .3963377774f * a + .2158037573f * b).pow(3); val y = (l - .1055613458f * a - .0638541728f * b).pow(3); val z = (l - .0894841775f * a - 1.2914855480f * b).pow(3)
        return floatArrayOf(4.0767416621f * x - 3.3077115913f * y + .2309699292f * z, -1.2684380046f * x + 2.6097574011f * y - .3413193965f * z, -.0041960863f * x - .7034186147f * y + 1.7076147010f * z) }
    /** The colour, made less strong until a screen can show it. */
    fun rgb(l: Float, c0: Float, h: Int): Int { var c = c0; var v = linear(l, c, h); while (c > 0f && v.any { it < -.0005f || it > 1.0005f }) { c -= .004f; v = linear(l, maxOf(c, 0f), h) }
        fun ch(x: Float): Int { val q = x.coerceIn(0f, 1f); return Math.round((if (q <= .0031308f) 12.92f * q else 1.055f * q.pow(1 / 2.4f) - .055f) * 255) }
        return (0xFF shl 24) or (ch(v[0]) shl 16) or (ch(v[1]) shl 8) or ch(v[2]) }

    private fun lin(c: Int, shift: Int): Float { val v = (c shr shift and 255) / 255f; return if (v <= .04045f) v / 12.92f else ((v + .055f) / 1.055f).pow(2.4f) }
    /** The hue of any colour, for matching the wallpaper. */
    fun hueOf(c: Int): Int { val r = lin(c, 16); val g = lin(c, 8); val b = lin(c, 0); val l = cbrt(.4122214708f * r + .5363325363f * g + .0514459929f * b); val m = cbrt(.2119034982f * r + .6806995451f * g + .1073969566f * b); val s = cbrt(.0883024619f * r + .2817188376f * g + .6299787005f * b)
        val d = Math.toDegrees(atan2(.0259040371f * l + .7827717662f * m - .8086757660f * s, 1.9779984951f * l - 2.4285922050f * m + .4505937099f * s).toDouble()); return ((Math.round(d).toInt() % 360) + 360) % 360 }
    /** WCAG contrast between two colours. */
    fun contrast(a: Int, b: Int): Float { fun y(c: Int) = .2126f * lin(c, 16) + .7152f * lin(c, 8) + .0722f * lin(c, 0)
        val p = y(a); val q = y(b); return (maxOf(p, q) + .05f) / (minOf(p, q) + .05f) }
}