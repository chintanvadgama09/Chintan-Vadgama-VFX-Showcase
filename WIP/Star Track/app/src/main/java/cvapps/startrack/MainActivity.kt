package cvapps.startrack

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import cvapps.startrack.cycle.Gate
import cvapps.startrack.cycle.Her
import cvapps.startrack.data.Health
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Meal
import cvapps.startrack.data.Steps
import cvapps.startrack.data.Sync
import cvapps.startrack.data.Train
import cvapps.startrack.ui.Tab
import cvapps.startrack.data.today
import cvapps.startrack.ui.Nav
import cvapps.startrack.ui.Page
import cvapps.startrack.ui.Shell
import cvapps.startrack.ui.Themed
import cvapps.startrack.ui.isDark
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { !Hub.ready }
        super.onCreate(b); enableEdgeToEdge(); Hub.start(this)
        Hub.tick()
        // Coming back through the recent apps list hands over the old intent again. That must not reopen the weight sheet.
        if (b == null) { Remind.plan(this); Pulse.plan(this); Hub.whenReady { runCatching { Her.tidy(applicationContext) } }; if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) open(intent) }
        setContent { val dark = isDark()
            LaunchedEffect(dark) { val s = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0); enableEdgeToEdge(s, s); androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightNavigationBars = !dark; isAppearanceLightStatusBars = !dark }; if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false }
            LaunchedEffect(Hub.now) { while (true) { val now = java.time.LocalDateTime.now(); delay(java.time.Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMillis() + 500); Hub.tick() } }
            Themed { Shell() } }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); open(i) }
    /** The app can stay open past midnight. "Today" moves on with the clock. */
    override fun onResume() { super.onResume(); Hub.tick(); Sync.wake() }
    // While the app is on screen, news from friends shows inside it; the step sensor reports while it is open.
    override fun onStart() { super.onStart(); Hub.front = true; Hub.whenReady { Steps.watch(applicationContext, true); Health.refresh() } }
    // The Cycle section is locked again as soon as the app is out of sight, if she wants it locked.
    override fun onStop() { Hub.front = false; Gate.shut(); Steps.watch(applicationContext, false); super.onStop() }
    private fun open(i: Intent?) {
        // Android asks from its own health settings what the data is for. The page that connects it says so.
        if (i?.action == "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE" || i?.action == "android.intent.action.VIEW_PERMISSION_USAGE") Nav.open(Page.Body)
        i?.getStringExtra("open")?.takeIf { it.startsWith("cycle") }?.let { x -> Hub.whenReady { Hub.day = today(); Her.open(x) } }
        when (i?.getStringExtra("open")) { "weigh" -> { Hub.day = today(); Nav.open(Page.Weigh) }; "add" -> { Hub.day = today(); Nav.open(Page.Add(Meal.now(), today())) }; "water" -> { Hub.day = today(); Nav.open(Page.Water) }; "scan" -> Nav.open(Page.Scan)
        "friends" -> Nav.open(Page.Friends); "fast" -> Nav.open(Page.Fast()); "week" -> Nav.open(Page.Week()); "vrat" -> Nav.open(Page.Fast(true)); "gym" -> { Nav.stack.clear(); if (Nav.tab != Tab.Train) Nav.go(Tab.Train); if (Train.live != null) Nav.open(Page.Player()) }; "goals" -> { Hub.day = today(); Nav.stack.clear(); Nav.go(Tab.Goals) } }; i?.removeExtra("open") }
}