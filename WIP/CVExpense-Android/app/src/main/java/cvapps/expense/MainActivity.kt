package cvapps.expense

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import cvapps.expense.data.Trip
import cvapps.expense.ui.AuthScreen
import cvapps.expense.ui.ExpenseTheme
import cvapps.expense.ui.LockScreen
import cvapps.expense.ui.Shell
import cvapps.expense.ui.WipeHost
import cvapps.expense.ui.isDark
import cvapps.expense.ui.pal

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        Hub.boot()
        splash.setKeepOnScreenCondition { Hub.phase == Phase.Boot }
        splash.setOnExitAnimationListener { s ->
            s.iconView.animate().scaleX(1.35f).scaleY(1.35f).alpha(0f).setDuration(220).start()
            s.view.animate().alpha(0f).setDuration(280).setInterpolator(PathInterpolator(.3f, 0f, .2f, 1f)).withEndAction { s.remove() }.start()
        }
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        fastestScreen()
        if (savedInstanceState == null) shortcut(intent)

        setContent {
            ExpenseTheme {
                val dark = isDark(); val p = pal
                SideEffect {
                    val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    enableEdgeToEdge(style, style)
                    Lock.shield(this@MainActivity, Hub.lock)
                }
                Box(Modifier.fillMaxSize().drawBehind { drawRect(p.bg) }) {
                    val hidden = Hub.locked && Hub.phase == Phase.App
                    AnimatedContent(Hub.phase, if (hidden) Modifier.clearAndSetSemantics {} else Modifier, transitionSpec = {
                        (fadeIn(tween(320, 60)) + scaleIn(spring(.9f, 260f), .96f)) togetherWith (fadeOut(tween(180)) + scaleOut(tween(240), 1.04f))
                    }, label = "phase") { phase ->
                        when (phase) { Phase.App -> Shell(); Phase.Auth -> AuthScreen(); Phase.Boot -> {} }
                    }
                    WipeHost()
                    if (Hub.locked && Hub.phase == Phase.App) LockScreen(this@MainActivity)
                }
            }
        }
    }

    /** Android 15+ picks the refresh rate per animation; older phones need to be asked for their fastest mode. */
    private fun fastestScreen() {
        if (Build.VERSION.SDK_INT >= 35) return
        @Suppress("DEPRECATION") val d = windowManager.defaultDisplay ?: return
        val now = d.mode
        val best = d.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }.maxByOrNull { it.refreshRate } ?: return
        if (best.modeId != now.modeId) window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }

    private fun shortcut(i: Intent?) {
        val u = i?.data
        if (i?.action == Intent.ACTION_VIEW && u?.scheme == "cvexpense") { Hub.pendingShortcut = Trip.readCode(u.lastPathSegment.orEmpty())?.let { "join:$it" }; return }
        if (i?.action == "cvapps.expense.PAY") { Hub.pendingShortcut = "pay:" + i.getStringExtra("txn").orEmpty(); return }
        if (i?.action == "cvapps.expense.TRIP") { Hub.pendingShortcut = i.getStringExtra("trip")?.let { "trip:$it" }; return }
        Hub.pendingShortcut = when (i?.action) { "cvapps.expense.ADD_EXPENSE" -> "expense"; "cvapps.expense.ADD_INCOME" -> "income"; "cvapps.expense.ADD_LEND" -> "lend"
            "cvapps.expense.LEDGER" -> "ledger"; "cvapps.expense.LENDING" -> "lending"; else -> return }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); shortcut(intent) }
    override fun onStart() { super.onStart(); Hub.back() }
    override fun onResume() { super.onResume(); Hub.resumed() }
    override fun onStop() { super.onStop(); Hub.left() }
    @Deprecated("Only for the phone's own unlock screen before Android 11")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == Lock.REQ) Lock.result(resultCode)
    }
}
