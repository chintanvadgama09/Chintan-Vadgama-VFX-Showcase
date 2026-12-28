package cvapps.startrack.ui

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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val D = mapOf(
    "home" to "M4 11.2 12 4.5l8 6.7V18a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2zM9.5 15.5h5",
    "diary" to "M6 4h10.5A1.5 1.5 0 0 1 18 5.5v13a1.5 1.5 0 0 1-1.5 1.5H6zM6 4v16M9.5 8.5H14M9.5 12H14",
    "foods" to "M3.5 11h17a8.5 7.5 0 0 1-5 7.2V20h-7v-1.8A8.5 7.5 0 0 1 3.5 11zM9 7.5c0-1.5 1.5-1.5 1.5-3M13.5 7.5c0-1.5 1.5-1.5 1.5-3",
    "trends" to "M4.5 19.5h15M7 16v-4M12 16V5.5M17 16V9",
    "scan" to "M4 8V6a2 2 0 0 1 2-2h2M16 4h2a2 2 0 0 1 2 2v2M20 16v2a2 2 0 0 1-2 2h-2M8 20H6a2 2 0 0 1-2-2v-2M8 9.5h8M8 12.5h8M8 15.5h5",
    "plus" to "M12 5v14M5 12h14", "minus" to "M5 12h14", "x" to "M6.5 6.5l11 11M17.5 6.5l-11 11", "back" to "M14.5 5.5 8 12l6.5 6.5", "next" to "M9.5 5.5 16 12l-6.5 6.5", "down" to "M5.5 9.5 12 16l6.5-6.5", "check" to "M5 12.5l4.5 4.5L19 7.5",
    "search" to "M10.8 17.6a6.8 6.8 0 1 0 0-13.6 6.8 6.8 0 0 0 0 13.6zM15.8 15.8 20 20",
    "flame" to "M12 21c3.9 0 6.5-2.6 6.5-6.2 0-4.3-3.6-5.9-4.3-10.8-2.6 1.3-4 3.4-4 5.7 0 1-.6 1.7-1.4 1.7-.9 0-1.5-.7-1.6-1.8-1.1 1.3-1.7 3-1.7 5C5.500 18.400 8.100 21 12 21z",
    "drop" to "M12 3.800c3.400 3.900 6 7 6 10.400a6 6 0 0 1-12 0c0-3.400 2.600-6.500 6-10.400z", "scale" to "M6.500 4h11A2.500 2.500 0 0 1 20 6.500v11a2.500 2.500 0 0 1-2.500 2.500h-11A2.500 2.500 0 0 1 4 17.500v-11A2.500 2.500 0 0 1 6.500 4zM8 10.500a5.500 5.500 0 0 1 8 0l-2.300 2.300h-3.400zM12 10.800l1-1.800",
    "pulse" to "M3 12h4l2.300-5.500L13 18l2.500-6H21", "bell" to "M6 16.500V11a6 6 0 0 1 12 0v5.500l1.500 1.500h-15zM10 20.500h4", "user" to "M12 11.500a3.700 3.700 0 1 0 0-7.400 3.700 3.700 0 0 0 0 7.400zM5 20c.6-3.700 3.300-5.500 7-5.500s6.400 1.800 7 5.500",
    "sun" to "M12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM12 3.500V5M12 19v1.500M3.500 12H5M19 12h1.500M6 6l1 1M17 17l1 1M6 18l1-1M17 7l1-1", "sunrise" to "M4 18.500h16M7.500 15a4.500 4.500 0 0 1 9 0M12 4v4M9.500 6 12 3.500 14.500 6M4.500 11l1.300.8M19.500 11l-1.300.8", "moon" to "M19.500 14.300A8 8 0 0 1 9.700 4.500a8 8 0 1 0 9.800 9.800z", "cookie" to "M12 4a8 8 0 1 0 8 8 3 3 0 0 1-3.500-3A3.200 3.200 0 0 1 12 4zM9 10.500v.1M9.500 15v.1M14 14.500v.1",
    "trash" to "M4.500 7h15M9.500 7V4.500h5V7M6.500 7l.8 12.500h9.400L17.500 7M10.200 11v5M13.800 11v5", "edit" to "M5 19l.8-3.800L16 5l3 3L8.800 18.200zM13.800 7.200l3 3", "star" to "M12 4l2.400 5 5.500.7-4 3.800 1 5.500L12 16.300 7.100 19l1-5.500-4-3.800 5.500-.7z",
    "down2" to "M12 4v11M7.500 11 12 15.500 16.500 11M5 19.500h14", "up2" to "M12 15.500V4.500M7.500 9 12 4.500 16.500 9M5 19.500h14", "bolt" to "M13 3.500 5.500 13.500H12l-1 7 7.500-10H12z", "image" to "M6 4.500h12A1.500 1.500 0 0 1 19.500 6v12a1.500 1.500 0 0 1-1.500 1.500H6A1.500 1.500 0 0 1 4.500 18V6A1.500 1.500 0 0 1 6 4.500zM5 16.500l4.500-4.500 4 4 2-2 3.700 3.500M15 9v.1",
    "info" to "M12 20a8 8 0 1 0 0-16 8 8 0 0 0 0 16zM12 11.500V16M12 8.300v.1", "warn" to "M12 4.500 20.500 19h-17zM12 10.500v4M12 16.800v.1", "run" to "M14.500 5.500v.1M6 11l3.500-2.500 4 1.500-2.500 4.500 3.500 2-1 4.500M11 14.500 9.500 17 5.500 17.500M13.500 10l2 2.500 3 .3", "copy" to "M9 8.500h9A1.500 1.500 0 0 1 19.500 10v9a1.500 1.500 0 0 1-1.500 1.500H9A1.500 1.500 0 0 1 7.500 19v-9A1.500 1.500 0 0 1 9 8.500zM4.500 15V5A1.500 1.500 0 0 1 6 3.500h9",
    "people" to "M9 11.200a3.300 3.300 0 1 0 0-6.600 3.300 3.300 0 0 0 0 6.600zM3 19c.500-3.300 2.900-5 6-5s5.500 1.700 6 5M15.500 5a3.300 3.300 0 0 1 0 5.900M17.300 14.400c2 .600 3.300 2.200 3.700 4.600", "heart" to "M12 19.500C7 16 4 13 4 9.400A4.200 4.200 0 0 1 8.200 5.200c1.600 0 3 .800 3.800 2.200.800-1.400 2.200-2.200 3.800-2.200A4.200 4.200 0 0 1 20 9.400c0 3.600-3 6.600-8 10.100z", "keep" to "M7.500 4.500h9A1.500 1.500 0 0 1 18 6v14l-6-4.200L6 20V6a1.500 1.500 0 0 1 1.500-1.500z",
    "qr" to "M4.500 4.500h5.500V10H4.500zM14 4.500h5.500V10H14zM4.500 14H10v5.500H4.500zM14 14h2v2h-2zM19.500 14v.100M19.500 19.500v-2.500M14 19.500h2.500",
    "steps" to "M8.500 4.300a2.300 3.700 0 1 0 0 7.400 2.300 3.700 0 1 0 0-7.400zM7 14.500h3M15.500 9.300a2.300 3.700 0 1 0 0 7.400 2.300 3.700 0 1 0 0-7.400zM14 19.500h3",
    "dumbbell" to "M3.800 9.500v5M6.500 7v10M17.500 7v10M20.200 9.500v5M6.500 12h11", "bike" to "M6.500 18a3.500 3.500 0 1 0 0-7 3.500 3.500 0 0 0 0 7zM17.500 18a3.500 3.500 0 1 0 0-7 3.500 3.500 0 0 0 0 7zM6.500 14.500 10 8.500h5.500M10 8.500l3 6H6.500M15 6.500l2.500 8M8.500 6.500h3",
    "calm" to "M12 7.500a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM12 9.500v5M6.500 13.500l5.500-2.500 5.500 2.500M5 18.500c2-1.500 4.500-2 7-2s5 .500 7 2", "book" to "M12 6.500C10 5 7.500 4.500 4.500 5v13c3-.500 5.500 0 7.500 1.500 2-1.500 4.500-2 7.500-1.500V5c-3-.500-5.500 0-7.500 1.500zM12 6.500v13",
    "bed" to "M3.500 18.500v-11M3.500 14.500h17v4M20.500 14.500V12a2.500 2.500 0 0 0-2.500-2.500h-7v5M7.500 12.500a1.800 1.800 0 1 0 0-3.600 1.800 1.800 0 0 0 0 3.600z",
    "apple" to "M12 8c-1.500-1.200-3.300-1.500-4.700-.800C5.300 8.200 4.800 10.800 5.500 13.500c.900 3.500 3 6 4.800 6 .700 0 1.100-.400 1.700-.400s1 .400 1.700.400c1.800 0 3.900-2.500 4.800-6 .700-2.700.200-5.300-1.800-6.300-1.400-.700-3.200-.400-4.700.800zM12 8c0-2 .800-3.300 2.300-4",
    "trophy" to "M8 4.500h8v5a4 4 0 0 1-8 0zM8 6.500H5.500a3 3 0 0 0 3 3.500M16 6.500h2.500a3 3 0 0 1-3 3.500M12 13.500v3.500M8.500 19.500h7M10 17h4", "medal" to "M12 20.500a4.500 4.500 0 1 0 0-9 4.500 4.500 0 0 0 0 9zM9.500 12.200 7 4.500h3.500L12 8.500l1.500-4H17l-2.500 7.700",
    "crown" to "M4.500 17.500 3.500 8l5 4 3.500-6 3.500 6 5-4-1 9.500zM5 20.500h14", "sparkle" to "M12 3.500c.600 4.200 1.800 5.400 6 6-4.200.600-5.400 1.800-6 6-.600-4.200-1.800-5.400-6-6 4.200-.600 5.400-1.800 6-6zM18.500 15.500c.300 1.700.800 2.200 2.500 2.500-1.700.300-2.200.800-2.500 2.500-.300-1.700-.800-2.200-2.500-2.500 1.700-.300 2.200-.800 2.500-2.500z",
    "calendar" to "M5.500 6h13A1.500 1.500 0 0 1 20 7.500v11a1.500 1.500 0 0 1-1.500 1.500h-13A1.500 1.500 0 0 1 4 18.500v-11A1.500 1.500 0 0 1 5.500 6zM4 10.500h16M8.500 4v4M15.500 4v4", "cup" to "M4.500 9.500H16v5a4.500 4.500 0 0 1-4.500 4.500H9a4.500 4.500 0 0 1-4.500-4.500zM16 11h1.300a2.400 2.400 0 0 1 0 4.800h-1.500M8.300 3.500c0 1.400 1 1.400 1 2.800M12 3.500c0 1.400 1 1.400 1 2.800", "gift" to "M4.500 9h15v3.500h-15zM6 12.500V20h12v-7.500M12 9v11M12 9c-1-2.500-4.500-4-5-2s2.500 2 5 2zM12 9c1-2.500 4.500-4 5-2s-2.500 2-5 2z",
    "lock" to "M7 11h10a1.500 1.500 0 0 1 1.500 1.500v6A1.500 1.500 0 0 1 17 20H7a1.500 1.500 0 0 1-1.500-1.500v-6A1.500 1.500 0 0 1 7 11zM8.500 11V8a3.500 3.500 0 0 1 7 0v3", "flag" to "M5.500 20.500V4.500M5.500 5h11l-2 4 2 4h-11", "clock" to "M12 20a8 8 0 1 0 0-16 8 8 0 0 0 0 16zM12 7.500V12l3 2",
    "barbell" to "M2.500 12h19M6 7.500v9M18 7.500v9M8.800 9.500v5M15.200 9.500v5", "bench" to "M3.500 8.500h17v3h-17zM6.500 11.500V19M17.500 11.500V19", "kettlebell" to "M8.300 10.700C7 5.800 8.500 4 12 4s5 1.800 3.700 6.700M12 20.500a5.600 5.600 0 1 0 0-11.200 5.600 5.600 0 0 0 0 11.200z", "band" to "M12 18.500c-4.500 0-7.500-2.600-7.500-6.500S7.500 5.500 12 5.500s7.500 2.600 7.500 6.500-3 6.500-7.500 6.500zM12 15c-2.500 0-4-1.100-4-3s1.500-3 4-3 4 1.100 4 3-1.500 3-4 3z",
    "pullbar" to "M3 5h18M5.500 5V3M18.500 5V3M9 5l1.200 6.500M15 5l-1.200 6.500M12 11.500a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM12 11.500V16M12 16l-1.500 4.500M12 16l1.500 4.500", "dipbars" to "M3.500 9h6.500M14 9h6.500M5 9v10.500M8.500 9v10.500M15.500 9v10.500M19 9v10.500", "cable" to "M6 20.500v-17h9M15 3.500v8M12 11.500h6M3.500 20.500h6", "machine" to "M5 4h14v16.500H5zM12 4v4.500M8.500 8.500h7M8.500 11.500h7M8.500 14.500h7M8.500 17.500h7",
    "treadmill" to "M3.500 18h13L19.500 5.500H15.500M16.500 18v2.500M5 18v2.500", "cross" to "M4 19.500h16M7.500 16.500 10 6.500M16.500 16.500 14 6.500M5.500 16.500h4M14.500 16.500h4M10 6.500 8 4M14 6.500 16 4", "rope" to "M6 4v5M18 4v5M6 9c0 14.500 12 14.500 12 0", "wheel" to "M12 17.500a5.500 5.500 0 1 0 0-11 5.500 5.500 0 0 0 0 11zM12 12v.1M2.500 12h4M17.500 12h4",
    "music" to "M9 17.500V6l10-2v11.500M9 17.500a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0zM19 15.500a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0z", "sound" to "M4 9.500v5h3.500l4.500 4v-13l-4.500 4zM15 9a4.200 4.200 0 0 1 0 6M17.500 6.500a7.800 7.800 0 0 1 0 11", "pause" to "M8.500 6v12M15.500 6v12", "prev" to "M18 6v12l-8.500-6zM6 6v12",
    "mic" to "M12 14.500a3.200 3.200 0 0 0 3.200-3.200V7a3.200 3.200 0 0 0-6.400 0v4.300a3.200 3.200 0 0 0 3.200 3.200zM5.800 11.300a6.200 6.200 0 0 0 12.400 0M12 17.500v3M9 20.500h6",
    "wind" to "M3.500 9.500h9.500a2.600 2.600 0 1 0-2.600-2.600M3.500 13h14.500a2.600 2.600 0 1 1-2.600 2.600M3.500 16.500h6.500a2 2 0 1 1-2 2",
    "man" to "M12 6.800a2.200 2.200 0 1 0 0-4.400 2.200 2.200 0 0 0 0 4.400zM8.500 9.300h7v6.200H14V21.500h-4v-6H8.500z", "woman" to "M12 6.800a2.200 2.200 0 1 0 0-4.400 2.200 2.200 0 0 0 0 4.400zM10 9.300h4l2.500 7.200H14v5h-4v-5H7.500z",
    "turn" to "M15.500 15.300c3-.500 5-1.800 5-3.300 0-2-3.800-3.500-8.500-3.500S3.500 10 3.500 12s3.800 3.500 8.500 3.500M9.500 12.800l2.700 2.700-2.700 2.700", "video" to "M5 6.500h9A1.500 1.500 0 0 1 15.500 8v8a1.500 1.500 0 0 1-1.500 1.500H5A1.500 1.500 0 0 1 3.500 16V8A1.500 1.500 0 0 1 5 6.500zM15.500 10.800l5-2.800v8l-5-2.800z",
    "play" to "M8 5.500v13l10.500-6.500z", "skip" to "M6 6v12l8.500-6zM18 6v12", "shuffle" to "M4 7.500h3.500l8 9H20M4 16.500h3.500l2.400-2.700M13.200 10.200l2.300-2.700H20M17.500 5 20 7.500 17.500 10M17.500 14l2.500 2.500-2.500 2.500",
    "goals" to "M12 20a8 8 0 1 0 0-16 8 8 0 0 0 0 16zM8.500 12.200l2.500 2.500 4.500-5",
    "target" to "M12 20a8 8 0 1 0 0-16 8 8 0 0 0 0 16zM12 16a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM12 12v.1", "leaf" to "M5.500 18.500C4 10 9 5 19.500 4.500 20 15 14.500 20 7.500 17zM5.500 18.500C8 14.500 11 12 14.500 10", "shield" to "M12 3.800l7 2.500v5.200c0 4.300-2.900 7.300-7 8.800-4.100-1.500-7-4.500-7-8.800V6.300zM9 12l2.200 2.200L15.300 10", "cloud" to "M7.500 18.500a4 4 0 0 1-.4-8 5.500 5.500 0 0 1 10.600 1.200 3.500 3.500 0 0 1-.7 6.800z", "code" to "M4.500 5.500v13M8 5.500v13M11 5.500v13M14.500 5.500v13M17 5.500v13M19.500 5.500v13", "db" to "M12 9.500c4 0 7-1.200 7-2.700S16 4 12 4 5 5.300 5 6.800s3 2.700 7 2.700zM5 6.800V17c0 1.700 3 3 7 3s7-1.300 7-3V6.800M5 12c0 1.500 3 2.700 7 2.700s7-1.200 7-2.700", "swap" to "M8 5 4.500 8.500 8 12M4.500 8.500h15M16 12l3.500 3.500L16 19M19.500 15.500h-15",
)
private val cache = HashMap<String, Path>()
private fun path(n: String) = cache.getOrPut(n) { PathParser().parsePathString(D.getValue(n)).toPath() }

/** Draws an icon from its 24-unit grid. Lines keep the same weight at every size. */
fun DrawScope.icon(name: String, c: Color, s: Float, at: Offset = Offset((size.width - s) / 2, (size.height - s) / 2), w: Float = 1.9f, alpha: Float = 1f, fill: Boolean = false) {
    val k = s / 24f; val a = alpha.coerceIn(0f, 1f); if (a <= 0f) return
    withTransform({ translate(at.x, at.y); scale(k, k, Offset.Zero) }) { if (fill) drawPath(path(name), c, a); drawPath(path(name), c, a, Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}
@Composable fun Ico(name: String, size: Dp = 22.dp, c: Color = pal.ink, m: Modifier = Modifier, w: Float = 1.9f, fill: Boolean = false) = Spacer(m.size(size).drawBehind { icon(name, c, this.size.minDimension, Offset.Zero, w, fill = fill) })

// The mark. Paths come from tools/logo.py, on a 100-unit grid.
private val STAR by lazy { PathParser().parsePathString("M53.69,18.10Q57.69,12.42 59.28,19.18L63.11,35.53Q63.92,39.01 67.18,40.51L77.04,45.02Q83.35,47.91 77.92,52.24L69.45,59.00Q66.65,61.23 66.03,64.76L64.46,73.58Q63.25,80.42 57.24,76.95L49.47,72.48Q46.37,70.69 42.82,71.19L33.94,72.43Q27.06,73.39 28.50,66.59L30.36,57.83Q31.10,54.32 29.34,51.20L24.02,41.76Q20.61,35.71 27.55,35.40L38.37,34.91Q41.95,34.74 44.02,31.81Z").toPath() }
private val PULSE by lazy { PathParser().parsePathString("M-0.40,56.48L35.44,56.48L41.60,45.84L49.44,63.76L57.28,39.68L62.88,56.48L100.40,56.48").toPath() }
private val TRAIL by lazy { PathParser().parsePathString("M-0.40,56.48L35.44,56.48M62.88,56.48L100.40,56.48").toPath() }
fun DrawScope.starShape(c: Color, center: Offset, s: Float) = withTransform({ translate(center.x - 50f * s / 100, center.y - 50f * s / 100); scale(s / 100, s / 100, Offset.Zero) }) { drawPath(STAR, c) }
/** The star with the pulse cut through it. With [trail] the pulse runs on past both sides; without it the star fills the space, for small sizes. */
@Composable
fun Logo(size: Dp, c: Color = pal.accent, cut: Color = pal.bg, m: Modifier = Modifier, trail: Boolean = true) = Spacer(m.size(size).drawBehind {
    val k = this.size.minDimension / 100f * (if (trail) 1f else 1.32f); val o = (this.size.minDimension - 100f * k) / 2; val st = Stroke(5.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    withTransform({ translate(o, o); scale(k, k, Offset.Zero) }) { if (trail) drawPath(TRAIL, c, style = st); drawPath(STAR, c); clipPath(STAR) { drawPath(PULSE, cut, style = st) } }
})