package cvapps.expense.ui

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontStyle
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cvapps.expense.Hub
import cvapps.expense.R
import cvapps.expense.data.Lang

// Neutral surfaces, one accent. Greys carry the data, the accent marks the one thing to look at,
// hatching means "light / not yet". Same tokens as css/app.css.
@Immutable
class Pal(
    val dark: Boolean, val bg: Color, val card: Color, val card2: Color, val card3: Color, val line: Color, val line2: Color,
    val text: Color, val muted: Color, val dim: Color, val grey: Color, val barA: Color, val barB: Color,
    val accent: Color, val accentTip: Color, val ok: Color, val warn: Color, val warnF: Color, val danger: Color, val scrim: Color,
) {
    val accentInk = if (accent.luminance() > .2f) Color(0xFF120D0A) else Color.White
    val accentLow = lerp(card, accent, .78f)
    fun tint(c: Color) = if (dark) c else lerp(c, Color.Black, .28f)
    fun level(lv: Int?) = when (lv) { null, 4, 5 -> text; 3 -> warnF; else -> danger }
}

fun darkPal(a: Color) = Pal(true, Color(0xFF111113), Color(0xFF18181A), Color(0xFF202023), Color(0xFF2B2B2F), Color(0xFF242427), Color(0xFF333338),
    Color(0xFFF4F4F5), Color(0xFFA2A2AB), Color(0xFF7F7F89), Color(0xFF8D8D97), Color(0xFF46464D), Color(0xFF232326),
    a, lerp(a, Color.White, .55f), Color(0xFF3ECF8E), Color(0xFFF2B02E), Color(0xFFF2B02E), Color(0xFFFF5D5D), Color(0xB0040405))

fun lightPal(a: Color) = Pal(false, Color(0xFFF6F6F7), Color(0xFFFFFFFF), Color(0xFFF1F1F3), Color(0xFFE4E4E8), Color(0xFFE6E6EA), Color(0xFFD3D3D9),
    Color(0xFF18181B), Color(0xFF5F5F69), Color(0xFF767681), Color(0xFF9A9AA5), Color(0xFFC3C3CB), Color(0xFFE9E9ED),
    a, lerp(a, Color.White, .3f), Color(0xFF12804F), Color(0xFF8F6000), Color(0xFFEBA51C), Color(0xFFCF3030), Color(0x6618181B))

val LocalPal = staticCompositionLocalOf<Pal> { error("no palette") }
val pal: Pal @Composable @ReadOnlyComposable get() = LocalPal.current

@Immutable class Dims(val gap: Dp, val pad: Dp)
val LocalDims = staticCompositionLocalOf { Dims(10.dp, 16.dp) }
val dims: Dims @Composable @ReadOnlyComposable get() = LocalDims.current

@Composable fun isDark() = when (Hub.theme) { "light" -> false; "system" -> isSystemInDarkTheme(); else -> true }

@Composable
fun ExpenseTheme(content: @Composable () -> Unit) {
    val dark = isDark()
    val accent = Hub.accent
    val p = remember(dark, accent) { if (dark) darkPal(accent) else lightPal(accent) }
    val d = LocalDensity.current
    val k = Hub.scale / 1.1f
    val dm = remember(Hub.compact) { if (Hub.compact) Dims(8.dp, 13.dp) else Dims(10.dp, 16.dp) }
    CompositionLocalProvider(LocalPal provides p, LocalDims provides dm, LocalDensity provides remember(d, k) { Density(d.density, d.fontScale * k) }, content = content)
}

// ── type ──────────────────────────────────────────────────────
object Fonts {
    lateinit var regular: FontFamily private set
    lateinit var medium: FontFamily private set
    lateinit var mono: FontFamily private set

    fun load(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 29) {
            regular = chain(ctx, R.font.geist, 400); medium = chain(ctx, R.font.geist, 500); mono = chain(ctx, R.font.geist_mono, 400)
        } else {
            regular = plain(400); medium = plain(500)
            mono = FontFamily(androidx.compose.ui.text.font.Font(R.font.geist_mono))
        }
    }

    /** Geist first, then Anek for Hindi and Gujarati, then whatever the phone has. */
    @RequiresApi(29)
    private fun chain(ctx: Context, first: Int, w: Int): FontFamily {
        fun fam(id: Int, weight: Boolean = true) = android.graphics.fonts.FontFamily.Builder(
            Font.Builder(ctx.resources, id).apply { if (weight) setFontVariationSettings("'wght' $w") }.setWeight(w).build()).build()
        return FontFamily(Typeface.CustomFallbackBuilder(fam(first, first == R.font.geist))
            .addCustomFallback(fam(R.font.anek_deva)).addCustomFallback(fam(R.font.anek_gujr))
            .setSystemFallback("sans-serif").setStyle(FontStyle(w, FontStyle.FONT_SLANT_UPRIGHT)).build())
    }
    @OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
    private fun plain(w: Int) = FontFamily(androidx.compose.ui.text.font.Font(R.font.geist, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w))))
}

private val centred = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
private fun style(size: Float, family: FontFamily, lh: Float, track: Float) = TextStyle(fontSize = size.sp, fontFamily = family, lineHeight = (size * lh).sp,
    letterSpacing = track.em, fontFeatureSettings = "tnum", lineHeightStyle = centred)

object Ty {
    val body = style(14f, Fonts.regular, 1.5f, 0f)
    val bodyM = style(14f, Fonts.medium, 1.5f, 0f)
    val sm = style(13f, Fonts.regular, 1.4f, 0f)
    val smM = style(13f, Fonts.medium, 1.4f, 0f)
    val xs = style(12f, Fonts.regular, 1.4f, 0f)
    val tab = style(11f, Fonts.medium, 1.3f, 0f)
    val mono = style(12f, Fonts.mono, 1.5f, 0f)
    val btn = style(15f, Fonts.medium, 1.4f, 0f)
    val fig = style(24f, Fonts.medium, 1.15f, -.03f)
    val figMd = style(19f, Fonts.medium, 1.2f, -.02f)
    val figLg = style(32f, Fonts.medium, 1.1f, -.03f)
    val figXl = style(46f, Fonts.medium, 1.1f, -.035f)
    val dial = style(44f, Fonts.medium, 1.1f, -.04f)
    val amount = style(48f, Fonts.medium, 1.15f, -.04f)
    val key = style(22f, Fonts.medium, 1.2f, 0f)

    // Tracking breaks the headline stroke that joins Hindi letters, and matras need taller lines.
    private val h1En = style(27f, Fonts.medium, 1.2f, -.03f); private val h1In = style(26f, Fonts.medium, 1.45f, 0f)
    private val h2En = style(22f, Fonts.medium, 1.2f, -.02f); private val h2In = style(21f, Fonts.medium, 1.45f, 0f)
    private val h3En = style(17f, Fonts.medium, 1.3f, -.01f); private val h3In = style(17f, Fonts.medium, 1.45f, 0f)
    private val heroEn = style(42f, Fonts.medium, 1.06f, -.04f); private val heroIn = style(36f, Fonts.medium, 1.3f, 0f)
    val h1 get() = if (Lang.idx == 0) h1En else h1In
    val h2 get() = if (Lang.idx == 0) h2En else h2In
    val h3 get() = if (Lang.idx == 0) h3En else h3In
    val hero get() = if (Lang.idx == 0) heroEn else heroIn
}

@Composable
fun Tx(
    text: String, style: TextStyle = Ty.body, color: Color = pal.text, modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Unspecified,
) = BasicText(text, modifier, if (align == TextAlign.Unspecified) style else style.copy(textAlign = align), maxLines = maxLines,
    overflow = if (maxLines == Int.MAX_VALUE) TextOverflow.Clip else TextOverflow.Ellipsis, color = { color })
