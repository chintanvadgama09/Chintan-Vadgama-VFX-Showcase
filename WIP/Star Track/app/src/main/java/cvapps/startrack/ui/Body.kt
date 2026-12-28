package cvapps.startrack.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import cvapps.startrack.data.Fast
import cvapps.startrack.data.Habit
import cvapps.startrack.data.Health
import cvapps.startrack.data.Hub
import cvapps.startrack.data.date
import java.time.LocalDate
import kotlin.math.roundToInt

// ── what a watch measured ─────────────────────────────────────────────────────────────────────────────

/** Whether a watch or a health app gave anything for day [d]. */
fun bodyOn(d: Int) = Hub.goals[d]?.let { it.containsKey(Health.SLEEP) || it.containsKey(Health.REST) || it.containsKey(Health.BEAT) } == true

/** Sleep, heart and steps on one line, as many of them as there are. */
@Composable
fun BodyCard(d: Int, m: Modifier) { val p = pal; val g = Hub.goals[d] ?: emptyMap(); val sleep = g[Health.SLEEP]; val rest = g[Health.REST]; val heart = rest ?: g[Health.BEAT]; val steps = Hub.steps(d)
    val facts = listOfNotNull(sleep?.let { listOf("bed", "Sleep", "%d:%02d".format(it.toInt() / 60, it.toInt() % 60), "h") }, heart?.let { listOf("pulse", if (rest != null) "At rest" else "Heart", f0(it), "bpm") }, if (steps > 0) listOf("steps", "Steps", f0(steps.toFloat()), "") else null)
    Card(m, PaddingValues(horizontal = 18.dp, vertical = 16.dp), onClick = { Nav.open(Page.Body) }) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { facts.forEach { (icon, l, v, unit) -> Column(Modifier.weight(1f)) { Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Ico(icon, 16.dp, p.ink2, w = 2.1f); T(l, 13, 500, p.ink2, lines = 1) }; Amount(v, unit, 21, m = Modifier.padding(top = 3.dp)) } } } } }

/** The last days of it, and what is connected. */
@Composable
fun BodySheet() { val p = pal; val ctx = LocalContext.current; val buzz = rememberBuzz(); val now = Hub.now; val goals = Hub.goals; var sure by remember { mutableStateOf(false) }
    val state = remember { Health.state(ctx) }; LaunchedEffect(Unit) { Health.refresh() }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { ok -> if (ok.any { it in Health.ASK }) { Health.connect(); Say.it("Connected. Reading the last days") } else Say.it("Nothing was allowed, so nothing is read") }
    val go = { runCatching { ask.launch(Health.ASK) }.onFailure { Say.it("Health Connect did not open") }; Unit }
    val kinds = listOf(Triple("Sleep", Health.SLEEP, "bed"), Triple("Heart", if (goals.values.any { Health.REST in it }) Health.REST else Health.BEAT, "pulse"), Triple("Steps", Habit.STEPS, "steps")); val have = kinds.filter { (_, k, _) -> (now - 29..now).any { (goals[it]?.get(k) ?: 0f) > 0f } }
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet("Watch and health data", if (Health.on) (if (Health.busy) "Reading\u2026" else "Read ${clock(Fast.minuteOf(Health.at))}") else "Steps, sleep, heart rate and weight, without typing") {
        if (have.isNotEmpty()) { var at by remember { mutableIntStateOf(0) }; var long by remember { mutableStateOf(false) }; val (label, k, _) = have[at.coerceAtMost(have.size - 1)]; var pick by remember(k, long) { mutableStateOf<Int?>(null) }
            if (have.size > 1) Seg(have.map { it.first }, at.coerceAtMost(have.size - 1), Modifier.fillMaxWidth()) { at = it }
            val n = if (long) 30 else 7; val v = remember(goals, k, n, now) { (now - n + 1..now).map { goals[it]?.get(k) ?: 0f } }; val some = v.filter { it > 0 }; val x = pick?.let { v[it] } ?: if (some.isEmpty()) 0f else some.average().toFloat(); val sleep = k == Health.SLEEP
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.Bottom) { Column(Modifier.weight(1f)) { T(pick?.let { dayName(now - n + 1 + it) } ?: "On average", 13, 450, p.ink2); if (sleep) T(if (x > 0) Fast.say(x / 60) else "None", 30, 750, lines = 1) else Amount(f0(x), if (label == "Heart") "bpm" else "", 30, 750) }; SoftBtn(if (long) "7 days" else "30 days") { buzz.tick(); long = !long } }
            Bars(if (sleep) v.map { it / 60 } else v, (now - n + 1..now).mapIndexed { i, d -> if (!long) "MTWTFSS"[d.date().dayOfWeek.value - 1].toString() else if ((n - 1 - i) % 7 == 0) d.date().format(DM) else "" }, if (sleep) need().first else if (label == "Steps") Hub.habits.firstOrNull { it.steps }?.target ?: 0f else 0f, if (sleep) p.water else if (label == "Heart") p.warn else p.accent, false, pick, Modifier.padding(top = 12.dp)) { pick = it }
            T(when { sleep -> "At your age, ${need().first.toInt()} to ${need().second.toInt()} hours are recommended. A short night makes you hungrier and weaker the next day."; k == Health.REST -> "60 to 100 is usual at rest, and less for people who train a lot. What counts is where yours goes over the months."; k == Health.BEAT -> "The average over the whole day, workouts included."; else -> "From your watch or your phone, whichever counted more." }, 13, 400, p.ink2, Modifier.padding(top = 10.dp)); Line(Modifier.padding(vertical = 18.dp)) }
        if (!Health.on) {
            if (have.isEmpty()) listOf("steps" to "Steps from your watch count for your plan and for competitions", "bed" to "Sleep shows on Home, and a workout after a short night can be lighter", "pulse" to "Your heart rate at rest, day by day", "scale" to "A smart scale weighs you in by itself").forEach { (i, t) -> Row(Modifier.padding(bottom = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico(i, 21.dp, p.ink2) }; T(t, 15, 500, m = Modifier.weight(1f)) } }
            when (state) { 2 -> Btn("Connect", Modifier.fillMaxWidth(), "heart") { buzz.confirm(); go() }
                1 -> { Btn("Get Health Connect", Modifier.fillMaxWidth(), "down2") { val id = "com.google.android.apps.healthdata"; runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$id"))) }.onFailure { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$id"))) } } }; T("A free app from Google that this phone needs for it, or has in an old version. Come back here afterwards.", 13, 400, p.ink2, Modifier.padding(top = 10.dp)) }
                else -> T("This phone has no Health Connect, which Star Track would read from.", 14, 500, p.ink2) }
            T("It works through Health Connect, Android's own place for health data. In your watch's app, such as Samsung Health, Fitbit or Zepp, switch on sharing with Health Connect.", 13, 400, p.ink2, Modifier.padding(top = 14.dp))
        } else {
            if (have.isEmpty() && !Health.busy) T("Nothing was there to read yet. Open your watch's app, such as Samsung Health, Fitbit or Zepp, and switch on sharing with Health Connect. Star Track looks again every time you open it.", 14, 450, p.ink2, Modifier.padding(bottom = 18.dp))
            T("What is read", 16, 650, m = Modifier.padding(bottom = 4.dp)); Health.What.entries.forEach { w -> val ok = w in Health.can; Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico(w.icon, 20.dp, p.ink2); T(w.label, 15, 600, if (ok) p.ink else p.ink3, Modifier.weight(1f)); if (ok) Ico("check", 18.dp, p.goodText, w = 2.4f) else T("Not allowed", 13, 500, p.ink3) } }
            Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) { if (Health.can.size < Health.What.entries.size) SoftBtn("Allow more", Modifier.weight(1f)) { go() }; SoftBtn("Manage", Modifier.weight(1f)) { runCatching { ctx.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }.onFailure { Say.it("Health Connect did not open") } }
                SoftBtn(if (sure) "Sure?" else "Disconnect", Modifier.weight(1f)) { if (!sure) { buzz.tick(); sure = true } else { buzz.reject(); sure = false; Health.disconnect(); Say.it("Disconnected. What was read stays in your diary") } } } }
        Spacer(Modifier.height(4.dp)); T("Star Track only reads what you allow and keeps one number a day. It never writes to your health data. It syncs to your own account only, and friends see your steps only in a competition about steps.", 13, 400, p.ink3, Modifier.padding(top = 12.dp)) } } }
/** Hours of sleep that are recommended at this age. */
private fun need(): Pair<Float, Float> = (LocalDate.now().year - Hub.profile.born).let { if (it < 14) 9f to 11f else if (it < 18) 8f to 10f else if (it < 65) 7f to 9f else 7f to 8f }

/** What the softer session of today is called. Who uses the section Cycle has a word of its own for period days there, see [cvapps.startrack.cycle.softToday]. */
internal fun softWord() = if (Hub.profile.periodDays && !cvapps.startrack.cycle.Her.used) "Period-friendly" else "Lighter today"
/** Said above today's workout after a short night. */
fun shortNight(): String? = Hub.goals[Hub.now]?.get(Health.SLEEP)?.takeIf { it in 30f..330f }?.let { "You slept only ${Fast.say((it.roundToInt()) / 60f)}. \u201c${softWord()}\u201d below is a good choice." }
