package cvapps.startrack.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnCompleteListener { r -> val e = r.exception; if (e != null) c.resumeWithException(e) else if (r.isCanceled) c.cancel() else c.resume(r.result) }
}

/** Google's on-device text and barcode readers. The models ship inside the app: nothing is uploaded and nothing costs money. */
object Ocr {
    private var textClient: TextRecognizer? = null; private var codeClient: BarcodeScanner? = null
    val text: TextRecognizer @Synchronized get() = textClient ?: TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).also { textClient = it }
    val codes: BarcodeScanner @Synchronized get() = codeClient ?: BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E, Barcode.FORMAT_QR_CODE).build()).also { codeClient = it }
    /** Frees the models' memory when the scanner closes. */
    @Synchronized fun close() { textClient?.close(); codeClient?.close(); textClient = null; codeClient = null }

    /** Debug builds set this to record what the reader saw. */
    var tap: ((String, List<Word>) -> Unit)? = null

    fun words(t: Text, k: Float = 1f, dx: Float = 0f, dy: Float = 0f): List<Word> {
        val out = ArrayList<Word>(); var line = 0
        for (b in t.textBlocks) for (l in b.lines) { line++
            for (e in l.elements) { val p = e.cornerPoints ?: continue; if (p.size < 4) continue
                out += Word(e.text, (p[0].x + p[3].x) / 2f * k + dx, (p[0].y + p[3].y) / 2f * k + dy, (p[1].x + p[2].x) / 2f * k + dx, (p[1].y + p[2].y) / 2f * k + dy, hypot((p[3].x - p[0].x).toFloat(), (p[3].y - p[0].y).toFloat()) * k, line) } }
        return out
    }

    private suspend fun read(b: Bitmap, name: String): Pair<List<Word>, Pass?> { val w = words(text.process(InputImage.fromBitmap(b, 0)).await()); tap?.invoke(name, w); return w to LabelParser.parse(w) }

    /** Reads a photo several ways and pours everything into [into]. Returns the upright photo it worked from. */
    suspend fun still(photo: Bitmap, into: Fusion, step: (Int) -> Unit = {}): Bitmap = withContext(Dispatchers.Default) {
        var src = photo
        // 1. the whole photo, to find the table
        step(1)
        var small = fit(src, 2000); var k = src.width.toFloat() / small.width
        var (w, p) = read(small, "whole")
        if ((p?.labels ?: 0) < 3) { // maybe it was held sideways
            var best = p?.labels ?: 0; var turned: Bitmap? = null; var bw = w; var bp = p
            for (deg in listOf(90, 270, 180)) { val r = turn(small, deg); val (w2, p2) = read(r, "turned$deg"); if ((p2?.labels ?: 0) > best) { best = p2!!.labels; turned = turn(src, deg); bw = w2; bp = p2 }; if (best >= 4) break }
            turned?.let { src = it; small = fit(src, 2000); k = src.width.toFloat() / small.width; w = bw; p = bp }
        }
        p?.let { into.add(it, 1.4f) }
        // 2. the table alone, straight from the full-size photo, at sizes the reader likes best
        val a = p?.area
        if (a != null) {
            step(2)
            val x0 = (a[0] * k).toInt().coerceIn(0, src.width - 2); val y0 = (a[1] * k).toInt().coerceIn(0, src.height - 2); val x1 = (a[2] * k).toInt().coerceIn(x0 + 1, src.width); val y1 = (a[3] * k).toInt().coerceIn(y0 + 1, src.height)
            val crop = Bitmap.createBitmap(src, x0, y0, x1 - x0, y1 - y0)
            val h = w.map { it.h }.sorted().let { if (it.isEmpty()) 24f else it[it.size / 2] } * k
            val side = max(crop.width, crop.height)
            fun size(px: Float) = (side * px / h).toInt().coerceIn(500, 2400)
            val first = scaleTo(crop, size(38f)); read(first, "crop").second?.let { into.add(it, 1.8f) }
            step(3)
            read(punch(first, (38f * 1.6f).toInt()), "punch").second?.let { into.add(it, 1.5f) }
            step(4)
            val other = scaleTo(crop, size(27f)); if (kotlin.math.abs(other.width - first.width) > first.width / 12) read(other, "crop27").second?.let { into.add(it, 1.3f) }
        }
        src
    }

    /** Reads a list of ingredients off a photo, several ways, and keeps the reading that makes the most sense. */
    suspend fun list(photo: Bitmap, step: (Int) -> Unit = {}): String? = withContext(Dispatchers.Default) {
        suspend fun see(b: Bitmap) = LabelParser.list(words(text.process(InputImage.fromBitmap(b, 0)).await()))
        step(1); var src = photo; val small = fit(src, 2000); var best = see(small)
        if ((best?.hits ?: 0) < 4) for (deg in listOf(90, 270, 180)) { val l = see(turn(small, deg)); if (l != null && l.score > (best?.score ?: 0)) { best = l; src = turn(photo, deg) }; if ((best?.hits ?: 0) >= 5) break }
        val first = best ?: return@withContext null; val k = max(src.width, src.height).toFloat() / max(small.width, small.height); val a = first.area; val notes = ArrayList(first.allergy); var top: Listed = first
        val x0 = (a[0] * k).toInt().coerceIn(0, src.width - 2); val y0 = (a[1] * k).toInt().coerceIn(0, src.height - 2); val x1 = (a[2] * k).toInt().coerceIn(x0 + 1, src.width); val y1 = (a[3] * k).toInt().coerceIn(y0 + 1, src.height)
        val crop = Bitmap.createBitmap(src, x0, y0, x1 - x0, y1 - y0); val side = max(crop.width, crop.height); fun size(px: Float) = (side * px / (first.h * k)).toInt().coerceIn(500, 2600)
        val sharp = scaleTo(crop, size(38f)); listOf({ sharp }, { punch(sharp, (38f * 1.6f).toInt()) }, { scaleTo(crop, size(27f)) }).forEachIndexed { i, b -> step(i + 2); see(b())?.let { notes += it.allergy; if (it.score > top.score) top = it } }
        top.whole(notes)
    }

    suspend fun barcode(b: Bitmap): String? = runCatching { codes.process(InputImage.fromBitmap(fit(b, 1800), 0)).await().firstOrNull { it.format != Barcode.FORMAT_QR_CODE }?.rawValue }.getOrNull()

    /** What a QR code in the picture says. */
    suspend fun qr(b: Bitmap): String? = runCatching { codes.process(InputImage.fromBitmap(fit(b, 1800), 0)).await().firstOrNull { it.format == Barcode.FORMAT_QR_CODE }?.rawValue }.getOrNull()

    // ── pictures ───────────────────────────────────────────────────────────────────────────────────────
    fun fit(b: Bitmap, side: Int): Bitmap = if (max(b.width, b.height) <= side) b else scaleTo(b, side)
    private fun scaleTo(b: Bitmap, side: Int): Bitmap { val k = side.toFloat() / max(b.width, b.height); return if (k in .97f..1.03f) b else Bitmap.createScaledBitmap(b, max(32, (b.width * k).toInt()), max(32, (b.height * k).toInt()), true) }
    fun turn(b: Bitmap, deg: Int): Bitmap = if (deg % 360 == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg.toFloat()) }, true)

    /** Evens out glare, shadow and shiny foil: each spot is compared with its own neighbourhood. */
    private fun punch(b: Bitmap, r: Int): Bitmap {
        val w = b.width; val h = b.height; val px = IntArray(w * h); b.getPixels(px, 0, w, 0, 0, w, h)
        val g = FloatArray(w * h) { val c = px[it]; .3f * (c shr 16 and 255) + .59f * (c shr 8 and 255) + .11f * (c and 255) }
        val s = DoubleArray((w + 1) * (h + 1)); val q = DoubleArray((w + 1) * (h + 1))
        for (y in 0 until h) { var a = 0.0; var d = 0.0; for (x in 0 until w) { val v = g[y * w + x]; a += v; d += v * v; val i = (y + 1) * (w + 1) + x + 1; s[i] = s[i - w - 1] + a; q[i] = q[i - w - 1] + d } }
        for (y in 0 until h) { val y0 = max(0, y - r); val y1 = min(h, y + r + 1); for (x in 0 until w) { val x0 = max(0, x - r); val x1 = min(w, x + r + 1); val n = (x1 - x0) * (y1 - y0)
            fun box(m: DoubleArray) = m[y1 * (w + 1) + x1] - m[y0 * (w + 1) + x1] - m[y1 * (w + 1) + x0] + m[y0 * (w + 1) + x0]
            val mean = box(s) / n; val sd = sqrt(max(0.0, box(q) / n - mean * mean)); val v = (128 + (g[y * w + x] - mean) * 58 / (sd + 9)).toInt().coerceIn(0, 255); px[y * w + x] = -0x1000000 or (v shl 16) or (v shl 8) or v } }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    fun load(ctx: Context, uri: Uri): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ -> d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; val m = max(info.size.width, info.size.height); if (m > 4200) d.setTargetSize(info.size.width * 4200 / m, info.size.height * 4200 / m) }
        else ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
    }.getOrNull()
}
