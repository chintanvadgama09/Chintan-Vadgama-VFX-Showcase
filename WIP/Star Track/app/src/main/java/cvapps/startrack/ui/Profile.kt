package cvapps.startrack.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import cvapps.startrack.Widget
import cvapps.startrack.cycle.FoodNote
import cvapps.startrack.cycle.Her
import cvapps.startrack.cycle.careWord
import cvapps.startrack.cycle.noFast
import cvapps.startrack.cycle.scaleLine
import cvapps.startrack.data.Active
import cvapps.startrack.data.Bmi
import cvapps.startrack.data.Diet
import cvapps.startrack.data.Goal
import cvapps.startrack.data.Health
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Nutri
import cvapps.startrack.data.Port
import cvapps.startrack.data.Profile
import cvapps.startrack.data.Sync
import cvapps.startrack.scan.Rater
import java.time.LocalDate
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.animation.animateContentSize

private const val COFFEE = "https://buymeacoffee.com/chintanvadgama"
private fun file(ext: String) = "star-track-${LocalDate.now()}.$ext"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilePage() {
    val p = pal; val close = LocalClose.current; val v = LocalView.current; val ctx = LocalContext.current; val buzz = rememberBuzz(); val me = Hub.profile; val kg = Hub.kg(); val plan = Hub.plan; val io = rememberFiles { Hub.saved(System.currentTimeMillis()) }
    var name by remember { mutableStateOf(me.name) }; var born by remember { mutableStateOf(me.born.toString()) }; var target by remember { mutableStateOf(if (me.target > 0) Nutri.trim(me.target) else "") }; var kcal by remember { mutableStateOf(if (me.kcal > 0) me.kcal.toString() else "") }; var open by remember { mutableStateOf<String?>(null) }; var tall by remember { mutableStateOf(false) }
    val pad = Modifier.padding(horizontal = 16.dp)
    LazyColumn(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav(), contentPadding = PaddingValues(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); T("Profile", 20, 700) } }
        item { AccountCard(pad) }
        item { Fold("user", "About you", "${LocalDate.now().year - me.born} years, ${me.cm.roundToInt()} cm" + if (kg != null) ", ${f1(kg)} kg" else "", open, { open = it }, pad) { Field(name, { name = it; Hub.save(Hub.profile.copy(name = it.trim())) }, "Your name", Modifier.fillMaxWidth())
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) { Seg(listOf("Male", "Female"), if (me.male) 0 else 1, Modifier.weight(1.2f)) { Hub.save(Hub.profile.copy(male = it == 0)) }; Field(born, { born = it.take(4); it.toIntOrNull()?.takeIf { y -> y in 1920..LocalDate.now().year - 10 }?.let { y -> Hub.save(Hub.profile.copy(born = y)) } }, "Year", Modifier.weight(1f), number = true, unit = "born") }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).tap { tall = !tall }.clip(R16).background(p.sunk).padding(16.dp), Arrangement.SpaceBetween) { T("Height", 15, 500, p.ink2); T(height(me.cm), 15, 700) }; if (tall) Dial(me.cm, 120f, 220f, 1f, 10, Modifier.padding(top = 14.dp)) { Hub.save(Hub.profile.copy(cm = it)) }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).tap { Nav.open(Page.Weigh) }.clip(R16).background(p.sunk).padding(16.dp), Arrangement.SpaceBetween) { T("Weight", 15, 500, p.ink2); T(if (kg == null) "Add it" else if (scaleLine(kg) != null) "${f1(kg)} kg" else "${f1(kg)} kg, BMI ${"%.1f".format(Bmi.of(kg, me.cm))}", 15, 700) } } }
        item { Fold("target", "Goal and calories", (if (noFast() != null) "" else "${listOf("Lose", "Hold", "Gain")[me.goal.ordinal]}, ") + "${f0(plan.kcal)} kcal a day", open, { open = it }, pad) { FoodNote(Modifier.padding(bottom = 12.dp)); Seg(listOf("Lose", "Hold", "Gain"), me.goal.ordinal) { Hub.save(Hub.profile.copy(goal = Goal.entries[it])) }; Spacer(Modifier.height(10.dp))
            Active.entries.forEach { a -> Pick(a.label, a.sub, me.active == a) { buzz.tick(); Hub.save(Hub.profile.copy(active = a)) } }
            Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(10.dp)) { Field(target, { target = it; Hub.save(Hub.profile.copy(target = it.toFloatOrNull()?.takeIf { x -> x in 25f..220f } ?: 0f)) }, "Target", Modifier.weight(1f), number = true, unit = "kg"); Field(kcal, { kcal = it.filter { c -> c.isDigit() }.take(4); Hub.save(Hub.profile.copy(kcal = kcal.toIntOrNull()?.takeIf { x -> x in 1000..6000 } ?: 0)) }, "Auto: ${f0(Hub.planFor(me.copy(kcal = 0), kg ?: 65f).kcal)}", Modifier.weight(1.2f), number = true, unit = "kcal") }
            T("${f0(plan.kcal)} kcal a day: ${f0(plan.protein)} g protein, ${f0(plan.carb)} g carbs, ${f0(plan.fat)} g fat. Your body uses about ${f0(plan.bmr)} at rest and ${f0(plan.tdee)} with your routine (Mifflin-St Jeor).", 13, 400, p.ink2, Modifier.padding(top = 12.dp))
            Line(Modifier.padding(vertical = 14.dp)); Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Add burned calories to my goal", 15, 600); T(if (me.counted) "Your goal has your training in it already, so nothing is added." else if (me.eatBurned) "What you burn can be eaten on top of ${f0(plan.kcal)} kcal." else "Off: your goal stays ${f0(plan.kcal)} kcal, however much you burn.", 13, 400, p.ink2) }
                if (!me.counted) Switch(me.eatBurned) { Hub.save(Hub.profile.copy(eatBurned = it)) } } } }
        item { Fold("leaf", "Food and allergies", me.diet.label + if (me.avoid.isEmpty()) "" else ", warns about ${me.avoid.joinToString(", ")}", open, { open = it }, pad) { T("Search, tips and warnings follow this.", 13, 400, p.ink2, Modifier.padding(bottom = 12.dp)); Seg(Diet.entries.map { it.label }, me.diet.ordinal) { Hub.save(Hub.profile.copy(diet = Diet.entries[it])) }
            T("Warn me about", 15, 650, m = Modifier.padding(top = 18.dp)); T("Scanned packs that list these get a red flag.", 13, 400, p.ink2, Modifier.padding(bottom = 12.dp)); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Rater.ALLERGENS.keys.forEach { a -> val on = a in me.avoid; Box(Modifier.tap(a) { buzz.tick(); Hub.save(Hub.profile.copy(avoid = if (on) me.avoid - a else me.avoid + a)) }.clip(CircleShape).background(if (on) p.warn else p.sunk).padding(horizontal = 14.dp, vertical = 9.dp)) { T(a.replaceFirstChar { it.uppercase() }, 14, 600, if (on) androidx.compose.ui.graphics.Color.White else p.ink) } } }
        } }
        item { Door("moon", "Fasting and vrat", if (me.vrats.isEmpty()) "A timer, and the days you keep" else me.vrats.sortedBy { it.ordinal }.joinToString(", ") { it.label }, pad) { Nav.open(Page.Fast(me.vrats.isNotEmpty())) } }
        item { Fold("shield", "Health and training", (listOfNotNull(careWord()) + me.cares.entries.sortedBy { it.key.ordinal }.map { it.key.say(it.value) } + me.focus.sortedBy { it.ordinal }.map { "more ${it.label.lowercase()}" }).joinToString(", ").ifEmpty { "Nothing to look out for" }, open, { open = it }, pad) { T("Gym, Yoga and Dance leave out what does not suit you. This syncs to your own account only, and friends never see it.", 13, 400, p.ink2, Modifier.padding(bottom = 12.dp))
            T("Does something hurt?", 15, 650, m = Modifier.padding(bottom = 10.dp)); Cares(me.cares) { Hub.save(Hub.profile.copy(cares = it)) }; T("More of", 15, 650, m = Modifier.padding(top = 18.dp, bottom = 10.dp)); Pills(cvapps.startrack.data.Focus.entries, me.focus, { it.label }) { Hub.save(Hub.profile.copy(focus = it)) }
            if (!me.male) Row(Modifier.padding(top = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Period-friendly days", 15, 600); T("On the days of your period a softer version of the session is ready. When you use it is not written down.", 13, 400, p.ink2) }; Switch(me.periodDays) { Hub.save(Hub.profile.copy(periodDays = it)) } }
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).tap("Sound and voice") { Nav.open(Page.Sounds) }.padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico("sound", 20.dp, p.ink2); T("Sound and voice", 15, 600, m = Modifier.weight(1f)); Ico("next", 16.dp, p.ink3) } } }
        item { Door("pulse", "Watch and health data", if (Health.on) Health.can.sortedBy { it.ordinal }.joinToString(", ") { it.label } else "Not connected", pad) { Nav.open(Page.Body) } }
        item { val on = listOf(Hub.weighIn, Hub.logUp, Hub.drink, Hub.trainUp, Hub.weekUp).count { it.on }; Fold("bell", "Reminders", if (on == 0) "All off" else "$on on", open, { open = it }, pad) { Remember("Weigh in", "scale", Hub.weighIn, if (Hub.weighIn.on) clock(Hub.weighIn.at) else "Off") { Nav.open(Page.Clock("Weigh-in reminder", "weigh")) }; Line(); Remember("Log your food", "diary", Hub.logUp, if (Hub.logUp.on) clock(Hub.logUp.at) else "Off") { Nav.open(Page.Clock("Food log reminder", "log")) }; Line(); Remember("Drink water", "drop", Hub.drink, if (Hub.drink.on) "Every ${span(Hub.drink.at)}" else "Off") { Nav.open(Page.Clock("Water reminder", "drink")) }; Line(); Remember("Work out", "dumbbell", Hub.trainUp, if (Hub.trainUp.on) clock(Hub.trainUp.at) else "Off") { Nav.open(Page.Clock("Workout reminder", "gym")) }; Line(); Remember("Weekly report", "trends", Hub.weekUp, if (Hub.weekUp.on) "Mondays" else "Off") { Nav.open(Page.Clock("Weekly report, on Mondays", "week")) } } }
        item { Fold("sparkle", "Look and feel", listOf("Same as phone", "Light", "Dark")[Hub.theme], open, { open = it }, pad) { var at by remember { mutableStateOf<Offset?>(null) }; val a = rememberAnchor()
            Seg(listOf("Phone", "Light", "Dark"), Hub.theme, Modifier.anchor(a).pointerInput(Unit) { awaitPointerEventScope { while (true) { val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial); e.changes.firstOrNull()?.let { c -> a.rect?.let { r -> at = r.topLeft + c.position } } } } }) { t -> Wipe.run(v, at) { Hub.theme(t) } }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T("Vibration", 15, 600); Switch(Hub.haptics) { Hub.haptics(it) } }
            val w = remember { AppWidgetManager.getInstance(ctx)?.takeIf { it.isRequestPinAppWidgetSupported } }; if (w != null) Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Home screen widget", 15, 600); T("Calories left, protein and water", 13, 400, p.ink2) }; SoftBtn("Add", icon = "plus") { runCatching { w.requestPinAppWidget(ComponentName(ctx, Widget::class.java), null, null) } } }
            AccentPicker() } }
        item { Fold("db", "Your data", "Backup, restore", open, { open = it }, pad) { T("A backup file holds everything, and opens on any phone. Android can also keep a daily copy in your Google account." + if (Her.used) " Your cycle data is in the file too, so keep it somewhere safe. Android\u2019s copy does not have it." else "", 13, 400, p.ink2, Modifier.padding(top = 4.dp, bottom = 12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SoftBtn("Save backup", Modifier.weight(1f), "up2") { io.save(file("json"), "application/json") { Hub.export(false) } }; SoftBtn("Restore", Modifier.weight(1f), "down2") { io.open() } }
            if (Hub.saved > 0) T("Last saved ${java.time.Instant.ofEpochMilli(Hub.saved).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(DM)}", 13, 400, p.ink3, Modifier.padding(top = 10.dp))
            Row(Modifier.fillMaxWidth().padding(top = 4.dp).tap { runCatching { ctx.startActivity(Intent("android.settings.BACKUP_AND_RESET_SETTINGS")) }.onFailure { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) } } }.padding(vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico("cloud", 20.dp, p.ink2); T("Check that Google backup is on", 14, 600, m = Modifier.weight(1f)); Ico("next", 16.dp, p.ink3) } } }
        item { Fold("info", "Where the numbers come from", "", open, { open = it }, pad) { listOfNotNull("Indian Nutrient Databank" to "972 Indian recipes, measured from ingredients. Frying oil is corrected, because the original counts the whole pan.", "USDA FoodData Central" to "Fruit, vegetables, dals, dairy, meat and other basics. Public domain.", "Open Food Facts" to "More than 11,000 packaged products sold in India, and more by barcode. Typed in from labels by volunteers, so the odd mistake is possible: trust the pack in your hand. Entries whose numbers cannot be right are left out. Open Database Licence (ODbL). Scanning an unknown barcode sends that number to openfoodfacts.org and nothing else.", "Typical values" to "Street food and regional dishes, worked out from standard recipes.", "Veg marks" to "Worked out from the name of the food, and left out when that is not certain. On a pack, trust the mark printed on it.", "Rating" to "The public Nutri-Score method turned into 0 to 10, UK traffic-light limits for high and medium, and FSSAI reference intakes for the daily shares. When a pack leaves a value out, a typical one is used and the rating says so.", "Workouts" to "Energy from the 2024 Compendium of Physical Activities. Limits from the exercise guidelines of the WHO and the ACSM. Yoga cautions from the Common Yoga Protocol of the Ministry of Ayush. General advice, not medical advice.", ("Cycle" to "Worked out on this phone from what you write down: an estimate, no diagnosis and no contraception. The library was checked against the pages of the NHS, the WHO, the ICMR, India's Ministry of Health and others, and every subject names its own.").takeIf { !me.male }, "Vrat days" to "Worked out on the phone from the positions of the sun and the moon, seen from Ujjain. Family and temple calendars can differ by a day: go by yours.", "Watch and health data" to "Read from Android's Health Connect, only what you allow, and only by this phone. It syncs to your own account and nowhere else.", "New versions" to "Once a day the app asks GitHub which version is the newest. Nothing about you or your phone is sent.", "BMI" to "Cut-offs for Asian Indians: healthy is 18.5 to 22.9.", "Typeface" to "Figtree, SIL Open Font Licence.").forEach { (t, s) -> T(t, 14, 650, m = Modifier.padding(top = 14.dp)); T(s, 13, 400, p.ink2) }
                T("Star Track is a food diary, not a doctor. For a medical condition, follow your doctor's numbers.", 13, 500, p.ink2, Modifier.padding(top = 16.dp)) } }
        item { Card(pad) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(46.dp).background(p.accentSoft, CircleShape), Alignment.Center) { Ico("cup", 24.dp, p.accentText) }; Column(Modifier.weight(1f)) { Title("Buy me a coffee"); T("Star Track is free, with no ads. If it helps you, a coffee keeps it going.", 13, 400, p.ink2) } }
            SoftBtn("Open Buy Me a Coffee", Modifier.fillMaxWidth().padding(top = 14.dp), "heart") { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(COFFEE))) }.onFailure { Say.it("No browser found to open the page") } } } }
        item { VersionCard(pad.fillMaxWidth()) }
    }
}
/** A subject of the settings with a page of its own. */
@Composable
private fun Door(icon: String, title: String, now: String, m: Modifier, go: () -> Unit) { val p = pal; Row(m.fillMaxWidth().tap(title, onClick = go).clip(R24).background(p.card).padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(p.sunk, CircleShape), Alignment.Center) { Ico(icon, 21.dp, p.ink2) }; Column(Modifier.weight(1f)) { T(title, 16, 650, lines = 1); if (now.isNotEmpty()) T(now, 13, 400, p.ink2, lines = 1) }; Ico("next", 18.dp, p.ink3) } }
/** One subject of the settings: a line that says what it is set to, and opens in place. One at a time. */
@Composable
private fun Fold(icon: String, title: String, now: String, open: String?, set: (String?) -> Unit, m: Modifier, content: @Composable ColumnScope.() -> Unit) { val p = pal; val on = open == title
    Column(m.fillMaxWidth().clip(R24).background(p.card).animateContentSize(snappy())) {
        Row(Modifier.fillMaxWidth().tap(title) { set(if (on) null else title) }.padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Box(Modifier.size(42.dp).background(if (on) p.accentSoft else p.sunk, CircleShape), Alignment.Center) { Ico(icon, 21.dp, if (on) p.accentText else p.ink2) }
            Column(Modifier.weight(1f)) { T(title, 16, 650, lines = 1); if (now.isNotEmpty()) T(now, 13, 400, p.ink2, lines = 1) }; Ico(if (on) "minus" else "down", 18.dp, p.ink3) }
        if (on) Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 18.dp), content = content) } }
private fun height(cm: Float): String { val i = (cm / 2.54f).roundToInt(); return "${cm.roundToInt()} cm, ${i / 12}\u2032${i % 12}\u2033" }

@Composable
private fun Remember(t: String, icon: String, a: Hub.Alarm, v: String, f: () -> Unit) { val p = pal; Row(Modifier.fillMaxWidth().tap(onClick = f).padding(vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ico(icon, 20.dp, p.ink2); T(t, 15, 600, m = Modifier.weight(1f)); T(v, 15, 600, if (a.on) p.accentText else p.ink3); Ico("next", 16.dp, p.ink3) } }
@Composable
private fun Pick(t: String, s: String, on: Boolean, f: () -> Unit) { val p = pal; Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).tap(onClick = f).clip(R16).background(if (on) p.ink else p.sunk).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(t, 15, 650, if (on) p.bg else p.ink); T(s, 13, 400, if (on) p.bg.copy(alpha = .72f) else p.ink2) }; if (on) Ico("check", 20.dp, p.bg, w = 2.4f) } }

/** First run: three short steps, then the app. Every answer can be changed later. */
@Composable
fun Welcome() {
    val p = pal; val buzz = rememberBuzz(); val io = rememberFiles(); var step by remember { mutableIntStateOf(0) }; var me by remember { mutableStateOf(Profile(name = Hub.profile.name)) }; var kg by remember { mutableFloatStateOf(65f) }; var born by remember { mutableStateOf("") }
    val a = remember { Animatable(0f) }; LaunchedEffect(step) { a.snapTo(0f); a.animateTo(1f, tween(460, easing = EaseOut)) }
    val year = born.toIntOrNull()?.takeIf { it in 1920..LocalDate.now().year - 10 }
    androidx.activity.compose.BackHandler(step > 0) { step-- }
    Column(Modifier.fillMaxSize().background(p.bg).pointerInput(Unit) { detectTapGestures { } }.statusBarsPadding().imeNav()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(6.dp)) { for (i in 0..3) Spacer(Modifier.weight(1f).height(5.dp).background(if (i <= step) p.accent else p.line, CircleShape)) }
        Column(Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = a.value; translationX = (1 - a.value) * 40.dp.toPx() }.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
            when (step) {
                0 -> { Spacer(Modifier.height(40.dp)); Logo(132.dp, p.mark, p.markCut); T("Star Track", 44, 800, m = Modifier.padding(top = 20.dp), lh = 1.1f); T("Scan a pack, get a rating out of 10, and know what you ate today.", 18, 400, p.ink2, Modifier.padding(top = 10.dp, bottom = 28.dp)); Field(me.name, { me = me.copy(name = it) }, "What should we call you?", Modifier.fillMaxWidth(), fill = p.card)
                    T("Used Star Track before?", 14, 500, p.ink2, Modifier.padding(top = 26.dp, bottom = 10.dp)); val u = Sync.user; LaunchedEffect(u) { if (me.name.isBlank()) u?.name?.let { me = me.copy(name = it.substringBefore(' ')) } }
                    if (u == null) GoogleBtn(rememberGoogle(), Modifier.fillMaxWidth(), p.card) else T("Signed in as ${u.email ?: u.name}. There is no diary in this account yet, so let's start one.", 14, 500, p.goodText); Spacer(Modifier.height(8.dp)); Btn("Open a backup file", Modifier.fillMaxWidth(), "down2", p.card, p.ink) { io.open() } }
                1 -> { T("About you", 32, 750, m = Modifier.padding(top = 16.dp)); T("Used for your calorie goal and BMI, and never shown to anyone.", 15, 400, p.ink2, Modifier.padding(top = 4.dp, bottom = 22.dp)); Seg(listOf("Male", "Female"), if (me.male) 0 else 1, fill = p.card) { me = me.copy(male = it == 0) }; Field(born, { born = it.filter { c -> c.isDigit() }.take(4) }, "Year you were born", Modifier.fillMaxWidth().padding(top = 12.dp), number = true, fill = p.card)
                    Card(Modifier.fillMaxWidth().padding(top = 12.dp)) { T("Height", 14, 500, p.ink2); T(height(me.cm), 30, 750); Dial(170f, 120f, 220f, 1f, 10, Modifier.padding(top = 10.dp)) { me = me.copy(cm = it) } } }
                2 -> { T("Your weight", 32, 750, m = Modifier.padding(top = 16.dp)); T("A guess is fine. You can weigh in properly tomorrow morning.", 15, 400, p.ink2, Modifier.padding(top = 4.dp, bottom = 22.dp)); Card(Modifier.fillMaxWidth()) { Amount("%.1f".format(kg), "kg", 52, 750, m = Modifier.align(Alignment.CenterHorizontally)); Dial(kg, 25f, 220f, .1f, 10, Modifier.padding(top = 10.dp)) { kg = it } }
                    val b = Bmi.of(kg, me.cm); Card(Modifier.fillMaxWidth().padding(top = 12.dp)) { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { T("BMI %.1f".format(b), 20, 700); T(Bmi.word(b), 15, 600, if (Bmi.level(b) == -2) p.warnText else if (Bmi.level(b) == 1) p.goodText else p.ink2) }; Spacer(Modifier.height(10.dp)); BmiScale(b); val (lo, hi) = Bmi.range(me.cm); T("Healthy for your height is ${lo.roundToInt()} to ${hi.roundToInt()} kg.", 14, 400, p.ink2, Modifier.padding(top = 10.dp)) } }
                else -> { T("Your goal", 32, 750, m = Modifier.padding(top = 16.dp, bottom = 18.dp)); Goal.entries.forEach { g -> Pick(g.label, g.sub, me.goal == g) { buzz.tick(); me = me.copy(goal = g) } }; T("What do you eat?", 18, 650, m = Modifier.padding(top = 14.dp, bottom = 10.dp)); Seg(Diet.entries.map { it.label }, me.diet.ordinal, fill = p.card) { me = me.copy(diet = Diet.entries[it]) }; T("How active are you?", 18, 650, m = Modifier.padding(top = 20.dp, bottom = 10.dp)); Active.entries.forEach { x -> Pick(x.label, x.sub, me.active == x) { buzz.tick(); me = me.copy(active = x) } }
                    val pl = Hub.planFor(me.copy(born = year ?: 1998), kg); Card(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), fill = p.accentSoft) { Amount(f0(rolling(pl.kcal, 400)), "kcal a day", 30, 750); T("${f0(pl.protein)} g protein, ${f0(pl.carb)} g carbs, ${f0(pl.fat)} g fat", 14, 500, p.ink2) } }
            }
            Spacer(Modifier.height(20.dp))
        }
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp)) { if (step > 0) IcoBtn("back", "Back", size = 54.dp) { step-- }
            Btn(if (step == 3) "Start" else "Continue", Modifier.weight(1f), enabled = step != 1 || year != null) { buzz.confirm(); if (step < 3) step++ else { Hub.weigh(Hub.now, kg); Hub.save(me.copy(name = me.name.trim(), born = year ?: 1998, setUp = true)) } } }
    }
}
