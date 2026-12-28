package cvapps.startrack.cycle

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.ui.*

/** The lock of the section: the phone's own fingerprint, face or PIN. It closes again as soon as the app leaves the screen. */
object Gate {
    var open by mutableStateOf(false)
    /** The question is on screen right now. */
    internal var asking = false
    /** Pages with something private on them that are on screen. While there are any and the lock is on, no other app may take pictures of the window. */
    private var pages = 0
    /** The app left the screen. */
    fun shut() { if (!asking) open = false }
    /** Whether the phone has a screen lock that could be asked for. */
    fun able(ctx: Context) = ctx.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
    internal fun cover(a: Activity?, more: Int) { pages += more; if (a == null) return; if (pages > 0) a.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else a.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
}

/** Something that asks for the fingerprint or PIN and says whether it was right. */
@Composable
internal fun rememberKey(): ((Boolean) -> Unit) -> Unit { val ctx = LocalContext.current; val then = remember { arrayOfNulls<(Boolean) -> Unit>(1) }
    fun done(ok: Boolean) { Gate.asking = false; then[0]?.invoke(ok); then[0] = null }
    val old = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { done(it.resultCode == Activity.RESULT_OK) }
    return { f -> if (!Gate.asking) { then[0] = f; Gate.asking = true
        runCatching { if (Build.VERSION.SDK_INT >= 30) BiometricPrompt.Builder(ctx).setTitle("Star Track").setSubtitle("Unlock your Cycle section").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL).build()
            .authenticate(CancellationSignal(), ctx.mainExecutor, object : BiometricPrompt.AuthenticationCallback() { override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult?) = done(true); override fun onAuthenticationError(c: Int, s: CharSequence?) = done(false) })
        else @Suppress("DEPRECATION") old.launch(checkNotNull(ctx.getSystemService(KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Star Track", "Unlock your Cycle section"))) }.onFailure { done(false) } } } }

/** Shows [content] only once it is unlocked. What was typed on a page is still there after unlocking, it is just not on screen meanwhile. */
@Composable
internal fun Locked(full: Boolean = true, content: @Composable () -> Unit) { val ctx = LocalContext.current; val lock = Her.own.lock && Gate.able(ctx); val shut = lock && !Gate.open; val a = ctx.activity(); val active = LocalActive.current.value
    if (lock && active) DisposableEffect(Unit) { Gate.cover(a, 1); onDispose { Gate.cover(a, -1) } }
    Box(if (full) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
        Box(Modifier.layout { m, c -> val r = m.measure(c); if (shut && !full) layout(r.width, 0) {} else layout(r.width, r.height) { if (!shut) r.place(0, 0) } }) { content() }
        if (shut) Shut(full, active) } }

@Composable
private fun Shut(full: Boolean, active: Boolean) { val p = pal; val h = hue; val key = rememberKey(); val ask = { key { if (it) Gate.open = true } }
    LaunchedEffect(active) { if (active) { kotlinx.coroutines.delay(250); ask() } }
    Column((if (full) Modifier.fillMaxSize().background(p.bg) else Modifier.fillMaxWidth()).padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) { Badge("lock", h.period, 72.dp); T("This section is locked", 22, 700, m = Modifier.padding(top = 18.dp), align = TextAlign.Center)
        T("Use your fingerprint, face or PIN.", 15, 400, p.ink2, Modifier.padding(top = 4.dp, bottom = 22.dp), TextAlign.Center); Btn("Unlock", icon = "lock", fill = h.period.c, ink = h.period.ink) { ask() } } }
