package cvapps.startrack

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import cvapps.startrack.body.MOVES
import cvapps.startrack.data.Aim
import cvapps.startrack.data.Gear
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Item
import cvapps.startrack.data.Maker
import cvapps.startrack.data.Mode
import cvapps.startrack.data.Profile
import cvapps.startrack.data.Session
import cvapps.startrack.data.Train
import cvapps.startrack.ui.Nav
import cvapps.startrack.ui.Page
import cvapps.startrack.ui.Tab
import cvapps.startrack.ui.Day
import cvapps.startrack.ui.LocalPal
import cvapps.startrack.ui.Model
import cvapps.startrack.ui.Night
import cvapps.startrack.ui.R24
import cvapps.startrack.ui.Scene
import cvapps.startrack.ui.Still
import cvapps.startrack.ui.T
import cvapps.startrack.ui.Turn

/** Opens the app at [what]: me:man or me:woman for somebody made up, dark:1, ex:id, tab:Train, quiz:Gym, lib:Gym.ch, plan:Gym, play:id*sets*reps,id, did:id*sets*reps,id for one that is over. */
private fun go(what: String) { val a = what.substringAfter(':'); fun items() = a.split(',').map { x -> val f = x.split('*'); Item(f[0], f.getOrNull(1)?.toInt() ?: 1, f.getOrNull(2)?.toInt() ?: 30) }.filter { i -> (cvapps.startrack.data.Moves.of(i.ex) != null).also { if (!it) Log.w("startrack-test", "there is no ${i.ex}") } }
    when (what.substringBefore(':')) { "me" -> { Hub.note("tour", null); Hub.save(Profile("Test", male = a == "man", born = 1995, setUp = true)) }; "her" -> herCase(a); "at" -> herPage(a); "own" -> cvapps.startrack.cycle.Her.set(cvapps.startrack.cycle.Her.own.copy(home = "home" in a, lock = "lock" in a, plain = "plain" in a)); "weight" -> a.split(',').forEach { x -> Hub.weigh(Hub.now - x.substringBefore('@').toInt(), x.substringAfter('@').toFloat()) }
        "fasting" -> Hub.fast(if (a == "0") null else cvapps.startrack.data.Fast(System.currentTimeMillis() - a.toInt() * 3_600_000L, 16)); "page" -> Nav.open(when (a) { "fast" -> Page.Fast(); "vrat" -> Page.Fast(true); "weigh" -> Page.Weigh; "me" -> Page.Profile; "week" -> Page.Week(); "new" -> Page.New; "setup" -> Page.Setup(Train.plan!!.mode); "ideas" -> Page.Ideas(cvapps.startrack.data.Meal.Snacks, Hub.now); else -> Page.Friends }); "dark" -> Hub.theme(if (a == "1") 2 else 1); "lib" -> Nav.open(Page.Library(Mode.valueOf(a.substringBefore('.')), cvapps.startrack.body.Muscle.of(a.substringAfter('.', "")))); "quiz" -> Nav.open(Page.Quiz(Mode.valueOf(a))); "ex" -> if (cvapps.startrack.data.Moves.of(a) != null) Nav.open(Page.Exercise(a)) else Log.w("startrack-test", "there is no $a"); "tab" -> Nav.go(Tab.valueOf(a)); "did" -> { Train.drop(); Train.did(Session("d", "Test", "", items())) }; "drop" -> Train.drop(); "play" -> { Train.drop(); Train.start(Session("t", "Test", "", items())); Nav.open(Page.Player()) }
        "plan" -> { val m = Mode.valueOf(a); Train.put(Maker.plan(m, Aim.of(m).first(), 30, 127, if (m == Mode.Gym) Gear.entries.toSet() else emptySet(), "WHGL", Hub.now, 7, Train.fit())); Nav.go(Tab.Train) } } }

/** Test builds only: one figure as large as the screen, or with [list] the pictures of many. id, woman, dark, yaw and pose come with the call. */
class ModelActivity : ComponentActivity() {
    override fun onCreate(b: Bundle?) { super.onCreate(b); val i = intent
        i.getStringExtra("go")?.let { w -> startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); val h = Handler(Looper.getMainLooper()); fun open() { if (Hub.ready) w.split(' ').forEach(::go) else h.postDelayed(::open, 100) }
            h.postDelayed(::open, 600); finish(); return }
        val woman = i.getBooleanExtra("woman", false); val p = if (i.getBooleanExtra("dark", true)) Night else Day; val ids = (i.getStringExtra("id") ?: "squat").split(',')
        val t = System.nanoTime()
        setContent { CompositionLocalProvider(LocalPal provides p) { Box(Modifier.fillMaxSize().background(p.bg)) {
            if (i.hasExtra("babies")) Babies(i.getStringExtra("babies")!!.split(',').map { it.toInt() }, i.getIntExtra("columns", 5), i.getBooleanExtra("twins", false)) else
            if (ids.size > 1 || "*" in ids[0]) { val all = ids.flatMap { x -> if (x.endsWith("*")) MOVES.keys.filter { it.startsWith(x.dropLast(1)) } else listOf(x) }.drop(i.getIntExtra("from", 0)); LazyVerticalGrid(GridCells.Fixed(5), Modifier.fillMaxSize().padding(top = 40.dp)) { items(all) { x -> Column(Modifier.padding(3.dp)) { Box(Modifier.clip(R24).background(p.sunk)) { Still(MOVES.getValue(x), 80.dp, 80.dp, woman = woman) }; T(x, 9) } } } }
            else { val s = remember { Scene(if (i.hasExtra("yaw")) Turn.Still else Turn.Round).also { s -> if (i.hasExtra("yaw")) s.view(Turn.Still, i.getIntExtra("yaw", 0).toFloat()); if (i.hasExtra("pose")) s.upTo(i.getIntExtra("pose", 1) - 1) } }
                LaunchedEffect(s.shown) { if (s.shown) Log.i("startrack-test", "first picture after ${(System.nanoTime() - t) / 1000000} ms") }
                Column(Modifier.padding(16.dp).padding(top = 40.dp)) { T(ids[0], 24, 700); Box(Modifier.fillMaxWidth().height(420.dp).clip(R24).background(p.card)) { Model(s, MOVES[ids[0]], ids[0], woman = woman) }; T("pose ${s.pose + 1} ${if (s.still) "still" else "moving"} ${if (s.mirrored) "right" else "left"}") } } } } } }
}
