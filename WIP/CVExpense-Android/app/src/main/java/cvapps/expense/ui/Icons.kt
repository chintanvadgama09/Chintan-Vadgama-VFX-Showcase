package cvapps.expense.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Hand-drawn 24×24 line icons, shared with the web app (js/icons.js). Parsed on first use, then cached. */
object Ico {
    private val D = mapOf(
        "overview" to "M5 4h5a1 1 0 0 1 1 1v6H4V5a1 1 0 0 1 1-1zM14 4h5a1 1 0 0 1 1 1v3h-6zM14 11.500h6V19a1 1 0 0 1-1 1h-5zM4 14.500h7V20H5a1 1 0 0 1-1-1z",
        "ledger" to "M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01",
        "insights" to "M5 20v-6M11 20V6M17 20v-9M3 20h18",
        "budgets" to "M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18zM12 8a4 4 0 1 0 0 8 4 4 0 1 0 0-8zM12 12h.01",
        "settings" to "M4 7h9M17 7h3M4 17h3M11 17h9M15 5v4M9 15v4",
        "lend" to "M4 8h15M15 4l4 4-4 4M20 16H5M9 12l-4 4 4 4",
        "people" to "M9 4.500a3.200 3.200 0 1 0 0 6.400 3.200 3.200 0 0 0 0-6.400zM3 20c0-3.500 2.600-6 6-6s6 2.500 6 6M15.500 5a3.200 3.200 0 0 1 0 5.800M17.500 14.500c2.200.8 3.500 2.900 3.500 5.500",
        "link" to "M10 14a4 4 0 0 0 5.700 0l3.100-3.100a4 4 0 0 0-5.700-5.700L12 6.300M14 10a4 4 0 0 0-5.700 0l-3.100 3.100a4 4 0 0 0 5.700 5.700L12 17.700",
        "bolt" to "M13 3L5.500 13.500H12L11 21l7.500-10.500H12L13 3z",
        "ban" to "M12 4a8 8 0 1 0 0 16 8 8 0 1 0 0-16zM6.500 6.500l11 11",
        "contact" to "M6 3h13v18H6zM12.5 7.5a2.3 2.3 0 1 0 0 4.600 2.300 2.300 0 1 0 0-4.600zM8.800 17.500c.400-2 1.900-3 3.700-3s3.300 1 3.700 3M4 8h2M4 12h2M4 16h2",
        "bell" to "M6 16v-5a6 6 0 0 1 12 0v5l1.500 2h-15L6 16zM10 21h4",
        "lock" to "M6 11h12v9H6zM8.500 11V8a3.500 3.500 0 0 1 7 0v3M12 15v2",
        "chat" to "M4 5h16v11H9.500L5 20v-4H4zM8 9h8M8 12h5",
        "split" to "M12 21v-8M12 13L5 6M12 13l7-7M5 11V6h5M14 6h5v5",
        "share" to "M12 15V3M8 7l4-4 4 4M6 11H5v10h14V11h-1",
        "plus" to "M12 5v14M5 12h14",
        "panel" to "M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM9.5 4v16",
        "up" to "M12 19V5M6 11l6-6 6 6",
        "down" to "M12 5v14M6 13l6 6 6-6",
        "flat" to "M5 12h14",
        "chevD" to "M6 9l6 6 6-6",
        "arrow" to "M7 17L17 7M9 7h8v8",
        "search" to "M11 4a7 7 0 1 0 0 14 7 7 0 1 0 0-14zM20 20l-4-4",
        "x" to "M6 6l12 12M18 6L6 18",
        "trash" to "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5M14 11v5",
        "chevL" to "M15 6l-6 6 6 6",
        "chevR" to "M9 6l6 6-6 6",
        "download" to "M12 4v11M7 10l5 5 5-5M5 20h14",
        "upload" to "M12 15V4M7 9l5-5 5 5M5 20h14",
        "logout" to "M14 4h5v16h-5M10 8l-4 4 4 4M6 12h10",
        "login" to "M14 4h5v16h-5M9 8l4 4-4 4M3 12h10",
        "sun" to "M12 8a4 4 0 1 0 0 8 4 4 0 1 0 0-8zM12 2v2M12 20v2M2 12h2M20 12h2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4",
        "moon" to "M20 14.5A8 8 0 0 1 9.5 4 8 8 0 1 0 20 14.5z",
        "check" to "M5 12l5 5 9-10",
        "back" to "M9 6h11v12H9l-6-6 6-6zM12 10l4 4M16 10l-4 4",
        "calendar" to "M4 6h16v14H4zM4 10h16M8 3v4M16 3v4",
        "edit" to "M4 20h4L19 9l-4-4L4 16v4zM13 7l4 4",
        "cloud" to "M7 18a4 4 0 0 1-.6-7.96A6 6 0 0 1 18 9a4.5 4.5 0 0 1-.5 9H7z",
        "device" to "M7 3h10v18H7zM11 18h2",
        "command" to "M9 6a3 3 0 1 0-3 3h12a3 3 0 1 0-3-3v12a3 3 0 1 0 3-3H6a3 3 0 1 0 3 3V6z",
        "food" to "M7 3v18M4.5 3v5a2.5 2.5 0 0 0 5 0V3M17 21V3c-2 1.5-3 3.5-3 7v3h3",
        "cart" to "M3 4h2l2.4 11h10.2L20 8H6.2M9 20h.01M17 20h.01",
        "car" to "M5 17h14v-5l-2-5H7l-2 5v5zM5 17v2M19 17v2M5 12h14M8 14.5h.01M16 14.5h.01",
        "fuel" to "M5 21V5a2 2 0 0 1 2-2h6a2 2 0 0 1 2 2v16M4 21h12M7 9h6M15 11h2a2 2 0 0 1 2 2v4a1.5 1.5 0 0 0 3 0V9l-3-3",
        "bag" to "M5 8h14l-1 13H6L5 8zM9 11V6a3 3 0 0 1 6 0v5",
        "receipt" to "M6 3h12v18l-3-2-3 2-3-2-3 2V3zM9 8h6M9 12h6M9 16h3",
        "home" to "M4 11l8-7 8 7M6 9.5V20h12V9.5M10 20v-6h4v6",
        "pulse" to "M3 12h4l2-5 4 10 2-5h6",
        "play" to "M4 5h16v14H4zM10 9l5 3-5 3V9z",
        "plane" to "M3 13l18-8-7 16-2.5-6.5L3 13zM11.5 14.5L21 5",
        "book" to "M4 5a2 2 0 0 1 2-2h13v16H6a2 2 0 0 0-2 2V5zM4 21a2 2 0 0 1 2-2h13",
        "repeat" to "M17 2l3 3-3 3M4 11V9a4 4 0 0 1 4-4h12M7 22l-3-3 3-3M20 13v2a4 4 0 0 1-4 4H4",
        "gift" to "M4 11h16v10H4zM3 7h18v4H3zM12 7v14M12 7c-1.5-3-5-4-5-1.5S10 7 12 7zm0 0c1.5-3 5-4 5-1.5S14 7 12 7z",
        "spark" to "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8L12 3zM19 17l.7 2 2 .7-2 .7-.7 2-.7-2-2-.7 2-.7z",
        "dots" to "M6 12h.01M12 12h.01M18 12h.01",
        "briefcase" to "M4 8h16v12H4zM9 8V5h6v3M4 13h16",
        "laptop" to "M5 5h14v10H5zM3 19h18",
        "trend" to "M3 17l6-6 4 4 8-8M15 7h6v6",
        "refund" to "M9 14l-5-5 5-5M4 9h11a5 5 0 0 1 0 10h-3",
        "paw" to "M8 10a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM16 10a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM5 14a1.6 1.6 0 1 0 0-3.2A1.6 1.6 0 0 0 5 14zM19 14a1.6 1.6 0 1 0 0-3.2 1.6 1.6 0 0 0 0 3.2zM12 12c-3 0-5 4-5 6s2 2 5 2 5 0 5-2-2-6-5-6z",
        "coffee" to "M5 9h11v6a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5V9zM16 10h2a2 2 0 0 1 0 4h-2M8 3v3M11 3v3",
        "phone" to "M8 3h8v18H8zM11 18h2",
        "dumbbell" to "M4 9v6M7 7v10M17 7v10M20 9v6M7 12h10",
        "shield" to "M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6l8-3z",
        "kid" to "M12 4a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM6 21c0-4 2.7-7 6-7s6 3 6 7",
        // Google's G, drawn in four colours
        "g1" to "M43.6 20.5H42V20H24v8h11.3C33.7 32.7 29.2 36 24 36c-6.600 0-12-5.400-12-12s5.400-12 12-12c3.100 0 5.800 1.200 7.900 3.100l5.700-5.700C34 6.100 29.300 4 24 4 12.900 4 4 12.900 4 24s8.900 20 20 20 20-8.900 20-20c0-1.300-.1-2.400-.4-3.500z",
        "g2" to "M6.300 14.700l6.600 4.800C14.700 15.100 19 12 24 12c3.100 0 5.800 1.200 7.900 3.100l5.700-5.700C34 6.100 29.300 4 24 4 16.300 4 9.700 8.300 6.300 14.700z",
        "g3" to "M24 44c5.200 0 9.900-2 13.400-5.200l-6.200-5.200C29.200 35.100 26.700 36 24 36c-5.200 0-9.600-3.300-11.300-7.900l-6.500 5C9.500 39.600 16.200 44 24 44z",
        "g4" to "M43.600 20.500H42V20H24v8h11.300c-.8 2.200-2.200 4.200-4.100 5.600l6.200 5.200C37 39.200 44 34 44 24c0-1.300-.1-2.400-.4-3.500z",
    )
    private val cache = HashMap<String, Path>()
    fun path(n: String): Path = cache.getOrPut(n) { PathParser().parsePathString(D[n] ?: D.getValue("dots")).toPath() }
    private val lines = HashMap<String, List<android.graphics.PathMeasure>>()
    /** Each stroke of the icon on its own, so it can be drawn part way. */
    fun strokes(n: String): List<android.graphics.PathMeasure> = lines.getOrPut(n) {
        val m = android.graphics.PathMeasure(path(n).asAndroidPath(), false); val out = ArrayList<android.graphics.PathMeasure>()
        do { val one = android.graphics.Path(); if (m.length > 0f && m.getSegment(0f, m.length, one, true)) out += android.graphics.PathMeasure(one, false) } while (m.nextContour())
        out
    }
    private val DOTTY = setOf("dots", "ledger")
    fun weight(n: String, w: Float) = if (n in DOTTY) w * 1.5f else w

    /** Icons offered for custom categories. */
    val NAMES = listOf("food","cart","car","fuel","bag","receipt","home","pulse","play","plane","book","repeat","gift","spark","coffee","phone","dumbbell","paw","shield","kid","briefcase","laptop","trend","refund","dots")
}

/** Draws an icon with its top-left corner at [at]. */
fun DrawScope.icon(name: String, color: Color, px: Float, at: Offset = Offset.Zero, weight: Float = 1.7f, alpha: Float = 1f) {
    withTransform({ translate(at.x, at.y); scale(px / 24f, px / 24f, Offset.Zero) }) {
        drawPath(Ico.path(name), color, alpha, Stroke(Ico.weight(name, weight), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** The icon as if a pen were drawing it; [q] is how much is done. */
fun DrawScope.iconDrawn(name: String, color: Color, px: Float, at: Offset, weight: Float, q: Float) {
    if (q >= 1f) { icon(name, color, px, at, weight); return }
    withTransform({ translate(at.x, at.y); scale(px / 24f, px / 24f, Offset.Zero) }) {
        for (m in Ico.strokes(name)) { val part = android.graphics.Path(); m.getSegment(0f, m.length * q, part, true); drawPath(part.asComposePath(), color, style = Stroke(Ico.weight(name, weight), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

@Composable
fun Icon(name: String, color: Color, size: Dp = 18.dp, modifier: Modifier = Modifier, weight: Float = 1.7f) =
    Spacer(modifier.size(size).drawBehind { icon(name, color, this.size.width, weight = weight) })

@Composable
fun GoogleG(size: Dp = 18.dp) = Spacer(Modifier.size(size).drawBehind {
    withTransform({ scale(this@drawBehind.size.width / 48f, this@drawBehind.size.width / 48f, Offset.Zero) }) {
        drawPath(Ico.path("g1"), Color(0xFFFFC107)); drawPath(Ico.path("g2"), Color(0xFFFF3D00))
        drawPath(Ico.path("g3"), Color(0xFF4CAF50)); drawPath(Ico.path("g4"), Color(0xFF1976D2))
    }
})
