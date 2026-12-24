package cvapps.startrack.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.util.Size as Px
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import cvapps.startrack.data.Food
import cvapps.startrack.data.Friends
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Wire
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import cvapps.startrack.scan.Fusion
import cvapps.startrack.scan.LabelParser
import cvapps.startrack.scan.Ocr
import cvapps.startrack.scan.Rater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.max

/** One scanning session: every frame and photo votes into the same [fusion]. With [list] it looks for the ingredients instead of the table, and counts them in [items]. */
private class Session(val list: Boolean = false) {
    var items by mutableIntStateOf(0)
    var fusion = Fusion()
    var seen by mutableStateOf<Map<Nu, Float>>(emptyMap()); var box by mutableStateOf<Rect?>(null)
    var code by mutableStateOf<String?>(null); var known by mutableStateOf<Food?>(null); var looking by mutableStateOf(false)
    var photo by mutableStateOf<Bitmap?>(null); var step by mutableIntStateOf(0); var draft by mutableStateOf<Draft?>(null); var torch by mutableStateOf(false); var hint by mutableStateOf<String?>(null)
    @Volatile var busy = false
    fun reset() { fusion = Fusion(); seen = emptyMap(); box = null; code = null; known = null; looking = false; photo = null; step = 0; draft = null; hint = null; busy = false }
}

@Composable
fun ScanPage() {
    val ctx = LocalContext.current; val close = LocalClose.current; val s = remember { Session() }; val scope = rememberCoroutineScope(); val buzz = rememberBuzz()
    DisposableEffect(Unit) { onDispose { s.busy = true; Ocr.close() } }
    /** A friend's code. With friends still off it waits until they are on. */
    fun friend(code: String) { close(); Nav.open(Page.Friends); if (Friends.on) AppScope.launch { Say.it(Friends.add(code)) } else { Friends.later = code; Say.it("Turn on friends, and they are asked at once") } }
    fun read(b: Bitmap) { s.busy = true; s.photo = b; s.step = 1
        scope.launch {
            // It may be a photo of a friend's code instead of a pack.
            Ocr.qr(b)?.takeIf { it.startsWith(Wire.QR) }?.let(Wire::code)?.let { friend(it); return@launch }
            val r = runCatching { val up = Ocr.still(b, s.fusion) { n -> scope.launch { s.step = n } }; if (s.code == null) Ocr.barcode(up)?.let { c -> s.code = c; s.known = Hub.byBarcode(c) }; withContext(Dispatchers.Default) { s.fusion.solve() } }
            val l = r.getOrNull()
            if (l == null || l.values.size < 3) { buzz.reject(); s.photo = null; s.step = 0; s.fusion = Fusion(); s.seen = emptyMap(); s.hint = if (r.isFailure) "The reader stopped. Try once more." else "Could not find a nutrition table. Fill the frame with it, keep it flat, and avoid glare."; s.busy = false }
            else { buzz.confirm(); s.draft = Draft.of(l, s.code, s.known) } } }
    // The barcode can name the product before the table is even read.
    LaunchedEffect(s.code) { val c = s.code ?: return@LaunchedEffect; s.known = Hub.byBarcode(c); if (s.known == null) { s.looking = true; s.known = lookUp(c); s.looking = false }; if (s.known != null) buzz.tick() }

    val d = s.draft
    if (d != null) ProductPage(d, "Scan result", { s.reset() }, { s.reset() }) { close() }
    else Viewfinder(s, { read(it) }) { friend(it) }
}

/** The second, optional scan: only the list of ingredients, handed to [then] as text. */
@Composable
fun IngredientsPage(then: (String) -> Unit) {
    val close = LocalClose.current; val s = remember { Session(true) }; val scope = rememberCoroutineScope(); val buzz = rememberBuzz()
    DisposableEffect(Unit) { onDispose { s.busy = true; Ocr.close() } }
    Viewfinder(s, { b -> s.busy = true; s.photo = b; s.step = 1
        scope.launch { val r = runCatching { Ocr.list(b) { n -> scope.launch { s.step = n } } }; val t = r.getOrNull()
            if (t == null) { buzz.reject(); s.photo = null; s.step = 0; s.items = 0; s.hint = if (r.isFailure) "The reader stopped. Try once more." else "Could not find a list of ingredients. Move closer, keep it flat, and avoid glare."; s.busy = false }
            else { buzz.confirm(); then(t); close(); Say.it("Ingredients added") } } }) { s.busy = false }
}

/** The camera with everything around it: asking for it, photos from the gallery, and the picture while it is read. */
@Composable
private fun Viewfinder(s: Session, read: (Bitmap) -> Unit, onFriend: (String) -> Unit) {
    val ctx = LocalContext.current; val close = LocalClose.current; val scope = rememberCoroutineScope()
    var allowed by remember { mutableStateOf(ctx.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }; var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it; refused = !it }
    LaunchedEffect(Unit) { if (!allowed) { delay(350); ask.launch(Manifest.permission.CAMERA) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) scope.launch { s.busy = true; val b = withContext(Dispatchers.IO) { Ocr.load(ctx, u) }; if (b == null) { s.busy = false; Say.it("Could not open that picture") } else read(b) } }
    // Light status icons over the camera, whatever the theme; back to the theme's own on leaving.
    val dark = isDark(); DisposableEffect(dark) { val w = ctx.activity()?.window; fun icons(white: Boolean) { if (w != null) androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).isAppearanceLightStatusBars = !white }; icons(true); onDispose { icons(dark) } }
    Box(Modifier.fillMaxSize().background(Color(0xFF0A0B09))) {
        val shot = s.photo
        if (shot != null) { Image(remember(shot) { Ocr.fit(shot, 1600).asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = if (shot.height > shot.width * 1.25f) ContentScale.Crop else ContentScale.Fit); Reading(s.step, s.list) }
        else if (allowed) Finder(s, onFriend, read)
        Hud(s, allowed, refused, { ask.launch(Manifest.permission.CAMERA) }, close) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }
}

/** The live picture. Frames are read as fast as the phone manages and never queue up; the photo is taken once the readings agree. */
@Composable
private fun BoxScope.Finder(s: Session, onFriend: (String) -> Unit, onPhoto: (Bitmap) -> Unit) {
    val ctx = LocalContext.current; val owner = LocalLifecycleOwner.current; val main = remember { ContextCompat.getMainExecutor(ctx) }; val worker = remember { Executors.newSingleThreadExecutor() }
    val view = remember { PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var cam by remember { mutableStateOf<Camera?>(null) }; val focus = remember { Animatable(0f) }; var at by remember { mutableStateOf(Offset.Zero) }; val scope = rememberCoroutineScope(); val p = night; val buzz = rememberBuzz()
    val shape = AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)
    val photo = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(shape).setResolutionStrategy(ResolutionStrategy(Px(3264, 2448), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()).build() }
    fun shoot() { if (s.busy) return; s.busy = true; buzz.key()
        photo.takePicture(worker, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(i: ImageProxy) { val b = runCatching { i.use { Ocr.turn(it.toBitmap(), it.imageInfo.rotationDegrees) } }.getOrNull(); main.execute { if (b != null) onPhoto(b) else { s.busy = false; s.hint = "The photo did not come through. Try again." } } }
            override fun onError(e: ImageCaptureException) { main.execute { s.busy = false; s.hint = "The camera could not take a photo. Try again." } } }) }
    DisposableEffect(owner) {
        val f = ProcessCameraProvider.getInstance(ctx); var provider: ProcessCameraProvider? = null; var gone = false
        f.addListener({ if (gone) return@addListener; val pr = runCatching { f.get() }.getOrNull(); if (pr == null) { s.hint = "This phone's camera is not available"; return@addListener }; provider = pr
            val preview = Preview.Builder().setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(shape).build()).build().also { it.surfaceProvider = view.surfaceProvider }
            val frames = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(shape).setResolutionStrategy(ResolutionStrategy(Px(1600, 1200), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)).build()).build()
            var n = 0; var codeWas: String? = null; var steady = 0; var before = 0
            fun place(r: Look) = r.box?.let { b -> val k = max(view.width / r.w, view.height / r.h); val dx = (view.width - r.w * k) / 2; val dy = (view.height - r.h * k) / 2; Rect(b.left * k + dx, b.top * k + dy, b.right * k + dx, b.bottom * k + dy) }
            if (s.list) frames.setAnalyzer(worker) { i -> i.use { runCatching { if (!s.busy) { val (r, items) = lookList(it)
                steady = if (items >= 3 && kotlin.math.abs(items - before) <= 2) steady + 1 else 0; before = items
                main.execute { if (!s.busy) { if (items > 0) s.hint = null; s.items = items; s.box = place(r) } }; if (steady >= 3) { steady = 0; main.execute { shoot() } } } } } }
            else frames.setAnalyzer(worker) { i -> i.use { runCatching { if (!s.busy) { n++; val r = look(it, s, n % 5 == 1)
                // A new barcode twice in a row means a new pack: what was read off the last one does not belong to it.
                r.code?.let { c -> val friend = if (c.startsWith(Wire.QR)) Wire.code(c) else null
                    if (friend != null) main.execute { if (!s.busy) { s.busy = true; buzz.confirm(); onFriend(friend) } } else if (c.all { it.isDigit() }) { if (c == codeWas && c != s.code) main.execute { if (!s.busy) { if (s.code != null) { s.fusion = Fusion(); s.seen = emptyMap(); s.known = null }; s.code = c } }; codeWas = c } }
                val seen = s.fusion.locked(); val core = listOf(Nu.KCAL, Nu.PROTEIN, Nu.CARB, Nu.FAT).count { x -> x in seen }
                steady = if (core >= 3 && seen.size >= 5 && seen.size == before) steady + 1 else 0; before = seen.size
                main.execute { if (!s.busy) { if (seen.isNotEmpty()) s.hint = null; s.seen = seen; s.box = place(r) } }
                if (steady >= 3) { steady = 0; main.execute { shoot() } } } } } }
            runCatching { pr.unbindAll(); cam = pr.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, frames, photo) }.onFailure { s.hint = "This phone's camera is not available" }
        }, main)
        onDispose { gone = true; runCatching { provider?.unbindAll() }; worker.shutdown() } }
    LaunchedEffect(cam, s.torch) { runCatching { cam?.cameraControl?.enableTorch(s.torch) } }
    AndroidView({ view }, Modifier.fillMaxSize().pointerInput(cam) { detectTapGestures { o -> at = o; scope.launch { focus.snapTo(1f); focus.animateTo(0f, tween(900)) }; runCatching { cam?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(view.meteringPointFactory.createPoint(o.x, o.y)).setAutoCancelDuration(4, TimeUnit.SECONDS).build()) } } })
    Spacer(Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(0f to Color(0x73000000), .16f to Color.Transparent, .6f to Color.Transparent, 1f to Color(0xB3000000))) })
    Brackets(s.box, if (s.list) s.items else s.seen.size)
    Spacer(Modifier.fillMaxSize().drawBehind { val f = focus.value; if (f > 0f) drawCircle(p.accent, 34.dp.toPx() * (1 + .3f * f), at, alpha = f, style = Stroke(2.dp.toPx())) })
    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 26.dp).size(76.dp).tap("Take the photo", deep = true) { shoot() }.drawBehind { drawCircle(Color.White, style = Stroke(4.dp.toPx()), radius = size.minDimension / 2 - 2.dp.toPx()); drawCircle(p.accent, size.minDimension / 2 - 8.dp.toPx()) }, Alignment.Center) { Ico("scan", 28.dp, p.accentInk, w = 2.2f) }
}

private class Look(val box: Rect?, val w: Float, val h: Float, val code: String?)
@OptIn(ExperimentalGetImage::class)
private fun look(i: ImageProxy, s: Session, codes: Boolean): Look {
    val rot = i.imageInfo.rotationDegrees; val side = rot % 180 != 0; val w = (if (side) i.height else i.width).toFloat(); val h = (if (side) i.width else i.height).toFloat(); val m = i.image ?: return Look(null, w, h, null); val img = InputImage.fromMediaImage(m, rot)
    val code = if (codes) Tasks.await(Ocr.codes.process(img)).mapNotNull { it.rawValue }.let { l -> l.firstOrNull { it.startsWith(Wire.QR) } ?: l.firstOrNull { x -> x.all { it.isDigit() } } } else null
    val p = LabelParser.parse(Ocr.words(Tasks.await(Ocr.text.process(img)))); if (p != null && p.labels >= 2) s.fusion.add(p, .8f)
    return Look(p?.takeIf { it.labels >= 2 }?.area?.let { a -> Rect(a[0], a[1], a[2], a[3]) }, w, h, code)
}

/** The same for a list of ingredients: where it is, and how many things are on it. */
@OptIn(ExperimentalGetImage::class)
private fun lookList(i: ImageProxy): Pair<Look, Int> { val rot = i.imageInfo.rotationDegrees; val side = rot % 180 != 0; val w = (if (side) i.height else i.width).toFloat(); val h = (if (side) i.width else i.height).toFloat(); val m = i.image ?: return Look(null, w, h, null) to 0
    val l = LabelParser.list(Ocr.words(Tasks.await(Ocr.text.process(InputImage.fromMediaImage(m, rot))))); return Look(l?.area?.let { a -> Rect(a[0], a[1], a[2], a[3]) }, w, h, null) to (l?.items ?: 0) }

/** Four corners that settle around the table once it is found. */
@Composable
private fun Brackets(box: Rect?, n: Int) {
    val lit = night.accent; val found = box != null && n > 0; val spec = spring<Float>(.8f, 140f); var last by remember { mutableStateOf<Rect?>(null) }; if (box != null) last = box
    val k by animateFloatAsState(if (found) 1f else 0f, spec, label = "found"); val b = last; val l by animateFloatAsState(b?.left ?: 0f, spec, label = "l"); val t by animateFloatAsState(b?.top ?: 0f, spec, label = "t"); val r by animateFloatAsState(b?.right ?: 0f, spec, label = "r"); val e by animateFloatAsState(b?.bottom ?: 0f, spec, label = "b"); val path = remember { Path() }
    Spacer(Modifier.fillMaxSize().drawBehind { val pad = 26.dp.toPx(); fun mix(a: Float, z: Float) = a + (z - a) * k
        val x0 = mix(pad, l.coerceIn(8f, size.width * .6f)); val y0 = mix(size.height * .2f, t.coerceIn(80.dp.toPx(), size.height * .6f)); val x1 = mix(size.width - pad, r.coerceIn(size.width * .4f, size.width - 8f)); val y1 = mix(size.height * .62f, e.coerceIn(size.height * .3f, size.height * .72f)); val q = 34.dp.toPx(); val rr = 14.dp.toPx(); val c = androidx.compose.ui.graphics.lerp(Color.White, lit, k)
        for ((x, y, sx, sy) in listOf(floatArrayOf(x0, y0, 1f, 1f), floatArrayOf(x1, y0, -1f, 1f), floatArrayOf(x0, y1, 1f, -1f), floatArrayOf(x1, y1, -1f, -1f))) { path.rewind(); path.moveTo(x, y + sy * q); path.lineTo(x, y + sy * rr); path.quadraticTo(x, y, x + sx * rr, y); path.lineTo(x + sx * q, y); drawPath(path, c, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) } })
}

/** While the photo is read: a light passes over it, and each pass is named. */
@Composable
private fun BoxScope.Reading(step: Int, list: Boolean) {
    val p = night; val a by rememberInfiniteTransition(label = "scan").animateFloat(0f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Reverse), label = "y")
    Spacer(Modifier.fillMaxSize().drawBehind { drawRect(Color(0x99000000)); val y = size.height * (.14f + .6f * a); drawRect(p.accent, Offset(0f, y - 26.dp.toPx()), Size(size.width, 52.dp.toPx()), alpha = .13f); drawRect(p.accent, Offset(0f, y), Size(size.width, 2.5f.dp.toPx())) })
    Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) { T(when (step) { 0, 1 -> if (list) "Finding the list" else "Finding the table"; 2 -> if (list) "Reading every word" else "Reading every number"; 3 -> "Reading again with more contrast"; else -> if (list) "Checking the words" else "Checking that it adds up" }, 20, 700, Color.White)
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(6.dp)) { for (i in 1..4) Spacer(Modifier.size(34.dp, 5.dp).background(if (i <= step) p.accent else Color(0x44FFFFFF), CircleShape)) } }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxScope.Hud(s: Session, allowed: Boolean, refused: Boolean, ask: () -> Unit, close: () -> Unit, gallery: () -> Unit) {
    val glass = Color(0x8F0A0B09); val ctx = LocalContext.current; val p = night
    Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { IcoBtn("x", "Close", fill = glass, ink = Color.White, onClick = close); if (s.list && s.photo == null) Tag("Ingredients", glass)
        if (s.photo == null && allowed) IcoBtn("bolt", "Torch", fill = if (s.torch) p.accent else glass, ink = if (s.torch) p.accentInk else Color.White) { s.torch = !s.torch } }
    if (s.photo != null) return
    if (!allowed) { Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) { Ico("scan", 48.dp, p.accent); T("Camera access", 22, 700, Color.White, Modifier.padding(top = 16.dp)); T("Used only to read labels. Photos are read on this phone and are not kept.", 15, 400, Color(0xFFB9BDB2), Modifier.padding(top = 6.dp, bottom = 20.dp), TextAlign.Center)
        Btn(if (refused) "Open settings" else "Allow camera") { if (refused) runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) } else ask() }; Spacer(Modifier.height(10.dp)); Btn("Use a photo instead", fill = Color(0xFF242722), ink = Color.White, tall = false, onClick = gallery) }; return }

    // what has been read so far
    Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 122.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        s.known?.let { f -> Row(Modifier.fillMaxWidth().clip(R24).background(Color(0xE6181A17)).padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Score(f.rating?.score, size = 44.dp); Column(Modifier.weight(1f)) { T(f.name, 15, 650, Color.White, lines = 1); T("Found by barcode. Scan the table to check it.", 13, 400, Color(0xFFB9BDB2), lines = 1) }; Btn("Use", tall = false) { close(); val mine = if (f.mine || Hub.food(f.id) != null) f else f.with(id = Hub.newId(), made = System.currentTimeMillis()).also { Hub.put(it) }; Nav.open(Page.Eat(mine)) } } }
        if (s.known == null && s.looking) Tag("Looking up the barcode", glass)
        if (s.list) { if (s.items > 0) Tag("${s.items} ingredients in view", glass) }
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) { Nu.label.take(10).forEach { n -> val v = s.seen[n]; val a by animateFloatAsState(if (v != null) 1f else 0f, spring(.6f, 400f), label = "chip")
            Row(Modifier.clip(CircleShape).background(androidx.compose.ui.graphics.lerp(glass, p.accent, a.coerceIn(0f, 1f))).padding(horizontal = 11.dp, vertical = 6.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { T(short(n), 12, 600, if (v != null) p.accentInk else Color(0xFFD5D8CE), lines = 1); if (v != null) T(Rater.fmt(v), 12, 800, p.accentInk, lines = 1) } } }
        T(s.hint ?: if (s.list) (if (s.items == 0) "Point at the list of ingredients" else if (s.items < 3) "Move a little closer" else "Hold steady") else if (s.seen.isEmpty()) "Point at the nutrition table, a barcode or a friend's code" else if (s.seen.size < 5) "Hold steady, move a little closer" else "Got it. Taking the photo", 14, 550, Color.White, align = TextAlign.Center) }
    Box(Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 30.dp, bottom = 38.dp)) { IcoBtn("image", "Pick a photo", size = 52.dp, fill = glass, ink = Color.White, onClick = gallery) }
    if (!s.list) Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 30.dp, bottom = 38.dp)) { IcoBtn("edit", "Type it in", size = 52.dp, fill = glass, ink = Color.White) { close(); Nav.open(Page.Edit(null)) } }
}
@Composable private fun Tag(t: String, c: Color) = Box(Modifier.clip(CircleShape).background(c).padding(horizontal = 14.dp, vertical = 8.dp)) { T(t, 13, 550, Color.White) }
private fun short(n: Nu) = when (n) { Nu.CARB -> "Carbs"; Nu.SUGAR -> "Sugar"; Nu.ADDED -> "Added"; Nu.FAT -> "Fat"; Nu.SAT -> "Sat fat"; Nu.TRANS -> "Trans"; Nu.CHOL -> "Chol."; else -> n.label }

/** Asks the free Open Food Facts database about a barcode. Only the barcode leaves the phone. Null when it is unknown or there is no internet. */
private suspend fun lookUp(code: String): Food? = withContext(Dispatchers.IO) { runCatching {
    require(code.length in 8..14 && code.all { it.isDigit() })
    val c = URL("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=product_name,product_name_en,brands,nutriments,serving_quantity,ingredients_text_en,ingredients_text,nutrition_data_per,product_quantity_unit").openConnection() as HttpURLConnection
    c.connectTimeout = 5000; c.readTimeout = 7000; c.setRequestProperty("User-Agent", "FoodLabelReader/1.0 (Android)")
    val o = try { if (c.responseCode != 200) return@runCatching null; JSONObject(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
    fromOff(code, o.optJSONObject("product") ?: return@runCatching null) }.getOrNull() }
private fun fromOff(code: String, p: JSONObject): Food? {
    val name = p.optString("product_name_en").ifBlank { p.optString("product_name") }.trim(); if (name.isEmpty()) return null; val q = p.optJSONObject("nutriments") ?: return null
    fun g(k: String, mul: Float = 1f): Float? = if (q.has("${k}_100g")) q.optDouble("${k}_100g").toFloat().takeIf { it.isFinite() && it >= 0 }?.times(mul) else null
    val m = listOf(Nu.KCAL to g("energy-kcal"), Nu.PROTEIN to g("proteins"), Nu.CARB to g("carbohydrates"), Nu.SUGAR to g("sugars"), Nu.ADDED to g("added-sugars"), Nu.FIBRE to g("fiber"), Nu.FAT to g("fat"), Nu.SAT to g("saturated-fat"), Nu.TRANS to g("trans-fat"), Nu.CHOL to g("cholesterol", 1000f), Nu.SODIUM to g("sodium", 1000f)).mapNotNull { (n, v) -> v?.let { n to it } }.toMap()
    if (Nu.KCAL !in m || m.getValue(Nu.KCAL) > 950 || m.size < 4) return null; val ing = p.optString("ingredients_text_en").ifBlank { p.optString("ingredients_text") }.trim().ifEmpty { null }; val ml = p.optString("product_quantity_unit").lowercase() in setOf("ml", "l")
    return Food("p$code", name, "", if (ml) "Drinks" else "Packaged", ml, "serving", p.optDouble("serving_quantity", 0.0).toFloat().takeIf { it.isFinite() && it in 1f..1000f } ?: if (ml) 200f else 30f, Rater.tags(ing), Nutri.EMPTY.with(m), p.optString("brands").substringBefore(',').trim(), code, ing)
}
