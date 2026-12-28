package cvapps.startrack.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cvapps.startrack.R
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Tint

/** Every colour in the app. [accent] is only ever a fill with [accentInk] on it; accent-coloured words use [accentText], which stays readable on both themes. */
@Immutable
data class Pal(val dark: Boolean, val bg: Color, val card: Color, val sunk: Color, val line: Color, val ink: Color, val ink2: Color, val ink3: Color, val accent: Color, val accentInk: Color, val accentText: Color, val accentSoft: Color,
          val warn: Color, val warnText: Color, val amber: Color, val protein: Color, val carb: Color, val fat: Color, val water: Color, val scrim: Color,
          /** "This is good" is always green, whatever the accent: a score must mean the same to everyone. */
          val good: Color = if (dark) Color(0xFFC6F24E) else Color(0xFFBDEB3F), val goodInk: Color = Color(0xFF14180A), val goodText: Color = if (dark) Color(0xFFC6F24E) else Color(0xFF4B6B00)) {
    /** Two colours for the logo that always stand apart. */
    val mark get() = if (dark) accent else ink; val markCut get() = if (dark || Tint.contrast(accent.toArgb(), ink.toArgb()) < 2) bg else accent
}

val Night = Pal(true, Color(0xFF0C0D0B), Color(0xFF181A17), Color(0xFF242722), Color(0xFF2B2E28), Color(0xFFF3F5EE), Color(0xFFA3A89B), Color(0xFF6C7166), Color(0xFFC6F24E), Color(0xFF14180A), Color(0xFFC6F24E), Color(0xFF2A3315),
    Color(0xFFFF6A45), Color(0xFFFF8A6B), Color(0xFFFFB93D), Color(0xFF7BA8FF), Color(0xFFFFC24A), Color(0xFFC79BFF), Color(0xFF4FCBE0), Color(0xB3000000))
val Day = Pal(false, Color(0xFFF0F2EB), Color(0xFFFFFFFF), Color(0xFFEBEEE4), Color(0xFFE0E4D7), Color(0xFF151810), Color(0xFF62685A), Color(0xFF8B9182), Color(0xFFBDEB3F), Color(0xFF151A08), Color(0xFF4B6B00), Color(0xFFE6F6BC),
    Color(0xFFF4552F), Color(0xFFC7381A), Color(0xFFEE9E12), Color(0xFF3F78EE), Color(0xFFEFA31A), Color(0xFF9C5FEA), Color(0xFF14A5BD), Color(0x66151810))

private fun dress(p: Pal, id: Int): Pal { val l = Tint.look(id, p.dark); return p.copy(accent = Color(l.fill), accentInk = Color(l.ink), accentText = Color(l.text), accentSoft = Color(l.soft)) }
@Composable private fun dressed(p: Pal): Pal { val id = Hub.hue; return androidx.compose.runtime.remember(p, id) { dress(p, id) } }
/** Always dark, for screens over the camera. */
val night: Pal @Composable get() = dressed(Night)
val LocalPal = staticCompositionLocalOf { Night }
val pal: Pal @Composable get() = LocalPal.current
@Composable fun isDark() = when (Hub.theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
@Composable fun Themed(content: @Composable () -> Unit) = CompositionLocalProvider(LocalPal provides dressed(if (isDark()) Night else Day), content = content)

fun Pal.score(s: Float) = when { s >= 6.5f -> good; s >= 5 -> amber; s >= 3 -> lerp(amber, warn, .55f); else -> warn }
fun Pal.scoreInk(s: Float) = if (s >= 3) goodInk else Color.White
fun Pal.nu(n: Nu) = when (n) { Nu.PROTEIN -> protein; Nu.CARB -> carb; Nu.FAT -> fat; Nu.KCAL -> accent; Nu.SUGAR, Nu.ADDED -> carb; Nu.SAT, Nu.TRANS, Nu.MUFA, Nu.PUFA, Nu.CHOL -> fat; Nu.SODIUM -> water; else -> accent }

@OptIn(ExperimentalTextApi::class)
private fun fig(w: Int) = Font(R.font.figtree, FontWeight(w), FontStyle.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(w)))
val Figtree = FontFamily(fig(400), fig(500), fig(600), fig(700), fig(800))

/** Text. Numbers line up because every digit has the same width. */
@Composable
fun T(s: String, size: Int = 15, w: Int = 400, c: Color = pal.ink, m: Modifier = Modifier, align: TextAlign = TextAlign.Start, lines: Int = Int.MAX_VALUE, lh: Float = 1.3f, track: Float = if (size >= 26) -.03f else if (size >= 18) -.015f else 0f) =
    BasicText(s, m, style(size, w, c, align, lh, track), overflow = TextOverflow.Ellipsis, maxLines = lines)
@Composable
fun T(s: AnnotatedString, size: Int = 15, w: Int = 400, c: Color = pal.ink, m: Modifier = Modifier, align: TextAlign = TextAlign.Start, lines: Int = Int.MAX_VALUE) =
    BasicText(s, m, style(size, w, c, align, 1.3f, if (size >= 26) -.03f else 0f), overflow = TextOverflow.Ellipsis, maxLines = lines)
fun style(size: Int, w: Int, c: Color, align: TextAlign = TextAlign.Start, lh: Float = 1.3f, track: Float = 0f) =
    TextStyle(color = c, fontFamily = Figtree, fontSize = size.sp, fontWeight = FontWeight(w), textAlign = align, lineHeight = (size * lh).sp, letterSpacing = track.em, fontFeatureSettings = "tnum")
/** A label for a narrow place. It looks like [T] as long as there is room, and gets smaller before it is cut off, down to [least] of its size. That matters when the phone is set to large text. */
@Composable
fun Fit(s: String, size: Int = 15, w: Int = 400, c: Color = pal.ink, m: Modifier = Modifier, align: TextAlign = TextAlign.Start, lines: Int = 1, lh: Float = 1.3f, track: Float = if (size >= 26) -.03f else if (size >= 18) -.015f else 0f, least: Float = .62f) =
    BasicText(s, m, style(size, w, c, align, lh, track), overflow = TextOverflow.Ellipsis, maxLines = lines, autoSize = Shrink(size, least))
private data class Shrink(val size: Int, val least: Float) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit { val low = minOf(least, .9f / fontScale); var k = 1f; while (k > low && !fits(performLayout(constraints, text, (size * k).sp))) k -= .04f; return (size * k.coerceAtLeast(low)).sp }
    /** Nothing is cut off, and no line ends in the middle of a word. */
    private fun fits(r: TextLayoutResult): Boolean { val s = r.layoutInput.text; return !r.hasVisualOverflow && (0 until r.lineCount).none { r.isLineEllipsized(it) } && (0 until r.lineCount - 1).all { val e = r.getLineEnd(it); e !in 1 until s.length || !s[e - 1].isLetterOrDigit() || !s[e].isLetterOrDigit() } }
}
/** A big number with a small unit after it. */
@Composable
fun Amount(v: String, unit: String, size: Int, w: Int = 700, c: Color = pal.ink, m: Modifier = Modifier) { val c2 = pal.ink2
    T(buildAnnotatedString { append(v); withStyle(SpanStyle(fontSize = (size * .48f).coerceAtLeast(11f).sp, fontWeight = FontWeight(500), color = c2, letterSpacing = 0.em)) { append(" $unit") } }, size, w, c, m, lines = 1) }

fun f0(v: Float) = "%,d".format(Math.round(v))
fun f1(v: Float) = if (v >= 100) f0(v) else "%.1f".format(v).removeSuffix(".0")
fun amt(v: Float, n: Nu) = when (n.unit) { "kcal" -> f0(v); "mg" -> if (v >= 10) f0(v) else f1(v); else -> if (v in .001f.. .0999f) "%.2f".format(v) else f1(v) }
