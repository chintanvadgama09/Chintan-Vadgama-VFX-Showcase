package cvapps.startrack.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cvapps.startrack.body.Move
import cvapps.startrack.body.Muscle
import cvapps.startrack.body.moveOf
import cvapps.startrack.data.Ex
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Train
import kotlin.math.abs
import kotlin.math.roundToInt

/** How this exercise goes in 3D, with the equipment it would be done with here. Null for one of your own. */
fun Ex.move3(): Move? = moveOf(id, held(), motion)
/** What the hands hold in the picture: the equipment you would use for it. */
internal fun Ex.held(): String = uses(Train.plan?.gear ?: emptySet()).filter { it in "DBKR" }

/** Whether a woman or a man shows the exercises. It is the one from the profile until somebody picks the other. */
var womanShows: Boolean
    get() = when (picked.value) { "w" -> true; "m" -> false; else -> !Hub.profile.male }
    set(v) { val s = if (v == !Hub.profile.male) null else if (v) "w" else "m"; picked.value = s; Hub.note("figure", s) }
private val picked by lazy { mutableStateOf(Hub.note("figure")) }

/** The piece of glass the figure is drawn on. */
private class Glass(c: Context, private val scene: Scene) : TextureView(c), TextureView.SurfaceTextureListener { private var on: SurfaceTexture? = null
    init { isOpaque = false; surfaceTextureListener = this }
    override fun onSurfaceTextureAvailable(t: SurfaceTexture, w: Int, h: Int) { on = t; Studio.open(scene, t, w, h) }
    override fun onSurfaceTextureSizeChanged(t: SurfaceTexture, w: Int, h: Int) = Studio.size(t, w, h)
    override fun onSurfaceTextureDestroyed(t: SurfaceTexture): Boolean { on = null; Studio.close(t); return false }
    override fun onSurfaceTextureUpdated(t: SurfaceTexture) {}
    override fun onVisibilityAggregated(seen: Boolean) { super.onVisibilityAggregated(seen); on?.let { Studio.seen(it, seen) } }
}

/**
 * The figure in 3D, doing [move]. Turn it with a finger, come closer with two. [head] and [foot] are shares of the height that something else covers.
 * [onTouch] tells which muscle was tapped, if there is one. */
@Composable
fun Model(scene: Scene, move: Move?, label: String, m: Modifier = Modifier, head: Float = 0f, foot: Float = 0f, woman: Boolean = womanShows, glow: FloatArray? = null, onTouch: ((Muscle?) -> Unit)? = null, onTap: (() -> Unit)? = null) { val p = pal; val dress = Dress(p.dark, p.accent.toArgb()); val ctx = LocalContext.current; remember { Studio.begin(ctx) }
    val front = inFront(); SideEffect { scene.set(move?.let { Cast(it, woman) }, dress, glow, head, foot); scene.wake(front) }
    key(scene) { AndroidView({ Glass(it, scene) }, m.fillMaxSize().semantics { contentDescription = label }.turning(scene) { x, y -> if (onTouch != null) Studio.touch(scene, x, y, onTouch) else onTap?.invoke() }) } }

/** One finger turns. Two come closer to where they are, and move the picture then; before that they turn it and look from higher up. Up and down with one finger is left to the page, which scrolls. */
@Composable
private fun Modifier.turning(s: Scene, onTap: (Float, Float) -> Unit): Modifier { val tap by rememberUpdatedState(onTap); return pointerInput(s) { awaitEachGesture { val first = awaitFirstDown(false); var mode = 0; var gone = Offset.Zero; val v = VelocityTracker(); v.addPosition(first.uptimeMillis, first.position); val k = 190f / size.width.coerceAtLeast(1); val slop = viewConfiguration.touchSlop
    while (true) { val e = awaitPointerEvent(PointerEventPass.Main); val down = e.changes.filter { it.pressed }; if (down.isEmpty()) break
        if (down.size > 1) { mode = 2; val at = e.calculateCentroid(); val pan = e.calculatePan(); val w = size.width.toFloat(); val h = size.height.toFloat(); if (at.isSpecified && w > 0 && h > 0) s.pinch(e.calculateZoom(), at.x / w, at.y / h, pan.x / w, pan.y / h, w / h); e.changes.forEach { it.consume() }; continue }
        val c = down[0]; val d = c.positionChange(); if (mode == 0) { if (c.isConsumed) { mode = -1; break }; gone += d; if (abs(gone.x) > slop && abs(gone.x) > abs(gone.y)) mode = 1 else if (abs(gone.y) > slop) { mode = -1; break } }
        if (mode > 0) { v.addPosition(c.uptimeMillis, c.position); s.drag(-d.x * k); c.consume() } }
    if (mode > 0) s.release(if (mode == 1) -v.calculateVelocity().x * k else 0f) else if (mode == 0) tap(first.position.x / size.width.coerceAtLeast(1), first.position.y / size.height.coerceAtLeast(1)) } } }

/** A picture of an exercise that stands still, drawn once and kept. */
@Composable
fun Still(move: Move, w: Dp, h: Dp, m: Modifier = Modifier, woman: Boolean = womanShows, yaw: Float? = null, glow: FloatArray? = null, pose: Int = -1) { val p = pal; val ctx = LocalContext.current; val d = LocalDensity.current; val shot = remember(move, woman, w, h, yaw, glow, pose, p.accent) { Studio.begin(ctx); with(d) { Studio.Shot(Cast(move, woman), w.roundToPx(), h.roundToPx(), p.accent.toArgb(), yaw, glow, pose) } }
    var b by remember(shot) { mutableStateOf<Bitmap?>(Studio.kept(shot)) }; val a = remember(shot) { Animatable(if (b == null) 0f else 1f) }
    if (b == null) DisposableEffect(shot) { val stop = Studio.ask(shot) { b = it }; onDispose { stop() } } else LaunchedEffect(shot) { a.animateTo(1f, tween(180)) }
    Box(m.size(w, h).drawBehind { b?.let { drawImage(it.asImageBitmap(), IntOffset.Zero, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = a.value, filterQuality = FilterQuality.Medium) } }) }
