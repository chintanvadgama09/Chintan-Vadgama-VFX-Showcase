package cvapps.beam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.Base64
import android.util.LruCache
import android.view.View
import org.json.JSONObject
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Pictures of reactions, drawn once and reused */
object Art {
    private val made = LruCache<String, Bitmap>(80)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textAlign = Paint.Align.CENTER }
    /** GIFs and other moving pictures: a fresh one each time, playing from the start. Null when it doesn't move */
    fun moving(r: Hub.Rx, px: Int): Drawable? {
        if (Build.VERSION.SDK_INT < 28 || !(r.img.startsWith("data:image/gif") || r.img.startsWith("data:image/webp"))) return null
        return try {
            val b = files.get(r.id) ?: Base64.decode(r.img.substringAfter(','), Base64.DEFAULT).also { files.put(r.id, it) }
            val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(b)))
            if (d !is AnimatedImageDrawable) return null
            val k = px.toFloat() / max(d.intrinsicWidth, d.intrinsicHeight)
            d.setBounds(0, 0, max(1, (d.intrinsicWidth * k).toInt()), max(1, (d.intrinsicHeight * k).toInt()))
            d.start()
            d
        } catch (_: Exception) { null }
    }
    private val files = LruCache<String, ByteArray>(24)
    fun of(r: Hub.Rx, px: Int): Bitmap = made.get(r.id + px) ?: draw(r, px).also { made.put(r.id + px, it) }
    private fun draw(r: Hub.Rx, px: Int): Bitmap {
        if (r.img.startsWith("data:image/")) try {
            val b = Base64.decode(r.img.substringAfter(','), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(b, 0, b.size)?.let { s ->
                val k = px.toFloat() / max(s.width, s.height)
                return Bitmap.createScaledBitmap(s, max(1, (s.width * k).toInt()), max(1, (s.height * k).toInt()), true)
            }
        } catch (_: Exception) { }
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val t = r.emoji.ifBlank { r.id }
        text.color = runCatching { Color.parseColor(r.color) }.getOrDefault(Color.WHITE)
        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = px * 0.8f
        val w = text.measureText(t)
        if (w > px * 0.98f) text.textSize *= px * 0.98f / w
        Canvas(b).drawText(t, px / 2f, px / 2f - (text.ascent() + text.descent()) / 2, text)
        return b
    }
}

/** Reactions floating up one edge of the screen. The window only exists while something is moving. */
class RxView(ctx: Context, private val empty: () -> Unit) : View(ctx) {
    private class P(val art: Bitmap, val film: Drawable?, val name: String, val color: Int, val x: Float, val sway: Float, val phase: Float, val rise: Float, val life: Float, val tilt: Float, val born: Long)
    private class Dot(val x: Float, val y: Float, val vx: Float, val vy: Float, val color: Int, val born: Long)
    private val d = resources.displayMetrics.density
    private val all = ArrayList<P>()
    private val dots = ArrayList<Dot>()
    private val pic = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val pill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 10.5f * d; typeface = Type.bold(ctx); color = Color.WHITE }
    private val box = RectF()

    fun play(r: Hub.Rx, name: String, scale: Float, calm: Boolean) {
        if (all.size > 40) all.removeAt(0)
        val now = System.nanoTime()
        val size = (46 * d * scale).toInt()
        all += P(Art.of(r, size), if (all.count { it.film != null } < 6) Art.moving(r, size) else null, name.take(14), Type.color(name), 0.3f + Random.nextFloat() * 0.4f, (6 + Random.nextFloat() * 9) * d, Random.nextFloat() * 6f, 0.72f + Random.nextFloat() * 0.24f, 2.5f + Random.nextFloat() * 0.7f, (Random.nextFloat() - 0.5f) * 22f, now)
        if (!calm && (r.fx == "confetti" || r.emoji == "🎉" || r.emoji == "🥳")) repeat(18) {
            dots += Dot(0.5f, 0.93f, (Random.nextFloat() - 0.5f) * 210 * d, -(300 + Random.nextFloat() * 330) * d, PARTY[it % PARTY.size], now)
        }
        postInvalidateOnAnimation()
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime()
        val w = width.toFloat(); val h = height.toFloat()
        val i = all.iterator()
        while (i.hasNext()) {
            val p = i.next()
            val t = (now - p.born) / 1e9f / p.life
            if (t >= 1f) { i.remove(); continue }
            val pop = if (t < 0.1f) spring(t / 0.1f) else 1f - max(0f, t - 0.75f) * 0.7f
            val a = if (t > 0.72f) 1f - (t - 0.72f) / 0.28f else min(1f, t / 0.05f)
            val x = w * p.x + sin(t * 2.2f * PI.toFloat() + p.phase) * p.sway
            val y = h - p.art.height * 0.9f - (h * p.rise - p.art.height) * (1f - (1f - t).pow(1.7f))
            c.save()
            c.translate(x, y)
            c.rotate(p.tilt * sin(t * 5f + p.phase))
            c.scale(pop, pop)
            pic.alpha = (a * 255).toInt()
            if (p.film != null) { c.translate(-p.film.bounds.width() / 2f, -p.film.bounds.height() / 2f); p.film.alpha = pic.alpha; p.film.draw(c); c.translate(p.film.bounds.width() / 2f, p.film.bounds.height() / 2f) }
            else c.drawBitmap(p.art, -p.art.width / 2f, -p.art.height / 2f, pic)
            if (p.name.isNotEmpty()) {
                val tw = label.measureText(p.name) / 2 + 6 * d; val ty = p.art.height / 2f + 9 * d
                box.set(-tw, ty - 8 * d, tw, ty + 8 * d)
                pill.color = Color.argb((a * 175).toInt(), 0, 0, 0)
                c.drawRoundRect(box, 8 * d, 8 * d, pill)
                label.alpha = (a * 255).toInt()
                c.drawText(p.name, 0f, ty + 3.8f * d, label)
            }
            c.restore()
        }
        val j = dots.iterator()
        while (j.hasNext()) {
            val p = j.next()
            val t = (now - p.born) / 1e9f
            if (t > 1.5f) { j.remove(); continue }
            pill.color = p.color; pill.alpha = ((1.5f - t) / 1.5f * 255).toInt()
            c.save()
            c.translate(w * p.x + p.vx * t, h * p.y + p.vy * t + 330 * d * t * t)
            c.rotate(t * 520 + p.vx)
            c.drawRect(-3 * d, -2 * d, 3 * d, 2 * d, pill)
            c.restore()
        }
        if (all.isEmpty() && dots.isEmpty()) post(empty) else postInvalidateOnAnimation()
    }
    private fun spring(t: Float): Float { val s = 1.9f; val u = t - 1; return u * u * ((s + 1) * u + s) + 1 }
    private companion object { val PARTY = intArrayOf(0xFFFF5A6A.toInt(), 0xFFFFB547.toInt(), 0xFF3DDC97.toInt(), 0xFF6CA8FF.toInt(), 0xFFC99AE8.toInt(), Color.WHITE) }
}

/** What viewers draw or point at, on your own screen */
class InkView(ctx: Context, private val empty: () -> Unit) : View(ctx) {
    private class Line(val color: Int, val laser: Boolean, val name: String) { val pts = ArrayList<Float>(); var at = System.nanoTime() }
    private val d = resources.displayMetrics.density
    private val all = LinkedHashMap<String, Line>()
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11 * d; typeface = Type.bold(ctx); color = Color.WHITE }
    private val path = Path()

    fun add(o: JSONObject) {
        val p = o.optJSONArray("p") ?: return
        val laser = o.optString("k") == "l"
        val key = o.optString("from") + ":" + if (laser) "laser" else o.optString("id")
        val l = all.getOrPut(key) { Line(runCatching { Color.parseColor(o.optString("c")) }.getOrDefault(Color.WHITE), laser, o.optString("n").take(14)) }
        l.at = System.nanoTime()
        for (i in 0 until p.length()) l.pts += p.optInt(i) / 10000f
        val keep = if (laser) 24 else 1600
        while (l.pts.size > keep) { l.pts.removeAt(0); l.pts.removeAt(0) }
        if (all.size > 40) all.remove(all.keys.first())
        postInvalidateOnAnimation()
    }

    override fun onDraw(c: Canvas) {
        val now = System.nanoTime(); val w = width.toFloat(); val h = height.toFloat()
        val i = all.values.iterator()
        while (i.hasNext()) {
            val l = i.next()
            val age = (now - l.at) / 1e9f; val hold = if (l.laser) 0.5f else 4f
            val a = 1f - (age - hold).coerceIn(0f, 0.6f) / 0.6f
            if (a <= 0f || l.pts.size < 2) { i.remove(); continue }
            val x = l.pts[l.pts.size - 2] * w; val y = l.pts[l.pts.size - 1] * h
            path.reset(); path.moveTo(l.pts[0] * w, l.pts[1] * h)
            var k = 2
            while (k < l.pts.size - 1) { path.lineTo(l.pts[k] * w, l.pts[k + 1] * h); k += 2 }
            pen.color = l.color
            pen.alpha = (a * 70).toInt(); pen.strokeWidth = 11 * d; c.drawPath(path, pen)
            pen.alpha = (a * 255).toInt(); pen.strokeWidth = 3.6f * d; c.drawPath(path, pen)
            if (l.laser) { fill.color = l.color; fill.alpha = (a * 80).toInt(); c.drawCircle(x, y, 13 * d, fill); fill.alpha = (a * 255).toInt(); c.drawCircle(x, y, 6 * d, fill) }
            if (l.name.isNotEmpty()) {
                val tw = label.measureText(l.name)
                fill.color = Color.argb((a * 190).toInt(), 0, 0, 0)
                c.drawRoundRect(x + 10 * d, y + 10 * d, x + 22 * d + tw, y + 30 * d, 10 * d, 10 * d, fill)
                label.alpha = (a * 255).toInt(); c.drawText(l.name, x + 16 * d, y + 24 * d, label)
            }
        }
        if (all.isEmpty()) post(empty) else postInvalidateOnAnimation()
    }
}

/** Beam's font, and the same colour for a name as everywhere else in Beam */
object Type {
    private var b: Typeface? = null
    private var m: Typeface? = null
    private fun load(ctx: Context, w: Int) = runCatching { Typeface.Builder(ctx.assets, "web/_app/fonts/Inter.ttf").setFontVariationSettings("'wght' $w").build() }.getOrNull() ?: Typeface.DEFAULT_BOLD
    fun bold(ctx: Context) = b ?: load(ctx, 700).also { b = it }
    fun medium(ctx: Context) = m ?: load(ctx, 500).also { m = it }
    fun color(name: String): Int {
        var x = 0x811c9dc5.toInt()
        name.ifEmpty { "?" }.forEach { x = (x xor it.code) * 0x01000193 }
        return Color.HSVToColor(floatArrayOf((x.toLong() and 0xffffffffL) % 360 + 0f, 0.324f, 0.883f))
    }
}
