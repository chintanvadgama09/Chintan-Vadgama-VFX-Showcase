package cvapps.startrack.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.ConnectivityManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Bite
import cvapps.startrack.data.Catalog
import cvapps.startrack.data.Eaten
import cvapps.startrack.data.Fast
import cvapps.startrack.data.Food
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Idea
import cvapps.startrack.data.Lang
import cvapps.startrack.data.Meal
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import cvapps.startrack.data.Suggest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

// ── say or type what you ate ──────────────────────────────────────────────────────────────────────────

/** A whole meal in one sentence. What was understood shows up while you type, and everything can be put right before it is logged. */
@Composable
fun AtePage(meal0: Meal, day: Int) {
    val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val fm = LocalFocusManager.current; val scope = rememberCoroutineScope(); val diet = Hub.profile.diet; val mine = Hub.mine; val ready = Hub.catalog > 0
    var meal by remember { mutableStateOf(meal0) }; var text by rememberSaveable { mutableStateOf("") }; var lang by remember { mutableStateOf(Lang.entries.firstOrNull { it.name == Hub.note("talk.lang") } ?: Sound.lang) }
    // What was read, each under a key that stays the same while the rest of the sentence changes, so a correction is kept while you go on typing.
    var read by remember { mutableStateOf<List<Pair<String, Bite>>>(emptyList()) }; val fixed = remember { mutableStateMapOf<String, Bite?>() }; var open by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(ready) { if (ready) withContext(Dispatchers.Default) { Eaten.warm() } }
    LaunchedEffect(text, mine, diet, ready) { if (text.isBlank()) { read = emptyList(); fixed.clear(); open = null; return@LaunchedEffect }; delay(200); read = withContext(Dispatchers.Default) { keyed(Eaten.read(text, mine, Hub.meant(), diet)) } }
    val rows = read.mapNotNull { (k, b) -> if (k in fixed) fixed[k]?.let { k to it } else k to b }; val good = rows.map { it.second }.filter { it.food != null || it.water }
    val hear = rememberEars { l -> scope.launch { val m = Hub.meant(); val s = withContext(Dispatchers.Default) { l.maxByOrNull { sense(Eaten.read(it, mine, m, diet)) } } ?: return@launch; text = if (text.isBlank()) s else text.trimEnd(' ', ',', '.') + ", " + s } }
    fun log() { buzz.confirm(); fm.clearFocus(true); val ml = good.filter { it.water }.sumOf { it.amount.roundToInt() }; val food = good.filter { !it.water }; val back = Hub.put(food.map { it.food!!.entry(it.amount, it.meal ?: meal, day) }); if (ml > 0) Hub.drink(day, ml)
        val lost = rows.map { it.second }.firstOrNull { it.food == null && !it.water }; close()
        Say.it(if (lost != null) "${good.size} logged. \u201c${lost.said}\u201d was not found" else if (good.size == 1) "${good[0].food?.name ?: "Water"} logged" else "${good.size} things logged", "Undo") { back(); if (ml > 0) Hub.drink(day, -ml) } }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = close); Column(Modifier.weight(1f)) { T("What did you eat?", 20, 700, lines = 1); if (day != Hub.now) T(dayName(day), 13, 450, p.ink2) } }
        Seg(Meal.entries.map { it.label }, meal.ordinal, Modifier.padding(horizontal = 16.dp), p.card) { meal = Meal.entries[it] }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item("say") { Words(text, { text = it }, lang, { lang = it; Hub.note("talk.lang", it.name) }) { buzz.key(); fm.clearFocus(true); hear(lang) } }
            if (text.isBlank()) item("try") { Column(Modifier.padding(top = 6.dp)) { T("For example", 13, 600, p.ink2, Modifier.padding(start = 4.dp, bottom = 2.dp))
                Eaten.TRY.getValue(lang).forEach { s -> Row(Modifier.fillMaxWidth().tap { buzz.tick(); text = s }.padding(horizontal = 4.dp, vertical = 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(s, 16, 500, m = Modifier.weight(1f)); Ico("next", 16.dp, p.ink3) } }
                T("Say it or type it in English, Hindi or Gujarati. You see what was understood before anything is logged.", 13, 400, p.ink2, Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp)) } }
            items(rows, { it.first }) { (k, b) -> BiteRow(b, open == k, meal, Modifier.animateItem(), { open = if (open == k) null else k }, { x -> fixed[k] = x; if (x.food != null && x.food.id != b.food?.id) { Hub.meant(Eaten.nameKey(b.said), x.food.id); open = null } }) { fixed[k] = null; open = null } }
        }
        if (rows.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) { Amount(f0(rolling(good.sumOf { it.kcal.toDouble() }.toFloat(), 300)), "kcal", 24, 750); Btn(if (good.size == 1) "Log it" else "Log all ${good.size}", Modifier.weight(1f), "check", enabled = good.isNotEmpty()) { log() } }
    }
}
private fun keyed(l: List<Bite>): List<Pair<String, Bite>> { val n = HashMap<String, Int>(); return l.map { b -> val k = "${b.said}|${b.count}|${b.unit}"; val i = (n[k] ?: 0) + 1; n[k] = i; "$k#$i" to b } }
/** How much of a sentence made sense, to pick the best of several ways the phone may have heard it. */
private fun sense(l: List<Bite>) = l.sumOf { if (it.food == null && !it.water) -1.0 else if (it.sure) 1.0 else .2 }

/** Listens through the phone's own voice input. It needs no permission of ours: the phone asks and listens, and hands over the words. */
@Composable
private fun rememberEars(onHeard: (List<String>) -> Unit): (Lang) -> Unit {
    val ctx = LocalContext.current; val got by rememberUpdatedState(onHeard)
    val go = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> val l = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS); if (r.resultCode == Activity.RESULT_OK && !l.isNullOrEmpty()) got(l) }
    return remember(go) { { lang ->
        val online = runCatching { ctx.getSystemService(ConnectivityManager::class.java).activeNetwork != null }.getOrDefault(true)
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.tag).putExtra(RecognizerIntent.EXTRA_PROMPT, Eaten.TRY.getValue(lang)[0]).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        if (!online) i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        try { go.launch(i) } catch (e: ActivityNotFoundException) { Say.it("This phone has no voice input. Try the microphone on your keyboard") } } }
}

@Composable
private fun Words(text: String, set: (String) -> Unit, lang: Lang, speak: (Lang) -> Unit, hear: () -> Unit) { val p = pal; val fm = LocalFocusManager.current; val buzz = rememberBuzz(); val fr = remember { FocusRequester() }; val keys = LocalSoftwareKeyboardController.current
    var tf by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }; if (tf.text != text) tf = TextFieldValue(text, TextRange(text.length))
    Column(Modifier.fillMaxWidth().clip(R24).background(p.card).pointerInput(Unit) { detectTapGestures { fr.requestFocus(); keys?.show() } }.padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 12.dp)) {
        BasicTextField(tf, { x -> tf = x; if (x.text != text) set(x.text.take(600)) }, Modifier.focusRequester(fr).fillMaxWidth().defaultMinSize(minHeight = 78.dp).padding(end = 6.dp), textStyle = style(19, 550, p.ink), maxLines = 7, cursorBrush = SolidColor(p.accentText),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { fm.clearFocus() })) { inner -> Box { if (text.isEmpty()) T("Say or type all of it", 19, 450, p.ink3, lines = 1); inner() } }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f)) { Lang.entries.forEach { l -> Box(Modifier.tap("Speak ${l.label}") { if (l != lang) { buzz.tick(); speak(l) } }.clip(CircleShape).background(if (l == lang) p.sunk else Color.Transparent).padding(horizontal = 12.dp, vertical = 8.dp)) { T(l.own, 13, if (l == lang) 650 else 500, if (l == lang) p.ink else p.ink3, lines = 1) } } }
            if (text.isNotEmpty()) IcoBtn("x", "Clear", Modifier.padding(end = 8.dp), size = 40.dp, fill = p.sunk, ink = p.ink2) { set("") }
            IcoBtn("mic", "Speak", size = 56.dp, fill = p.accent, ink = p.accentInk, onClick = hear) }
    }
}

/** One thing that was understood. Tapped, it opens to change how much it was or what it was. */
@Composable
private fun BiteRow(b: Bite, on: Boolean, meal: Meal, m: Modifier, flip: () -> Unit, set: (Bite) -> Unit, drop: () -> Unit) { val p = pal; val buzz = rememberBuzz(); val f = b.food; val none = f == null && !b.water
    Column(m.fillMaxWidth().clip(R24).background(p.card).animateContentSize(snappy())) {
        Row(Modifier.fillMaxWidth().tap(f?.name ?: b.said, onClick = flip).padding(14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            val r = f?.rating?.score; if (r != null) Score(r, size = 40.dp) else Box(Modifier.size(40.dp).background(p.sunk, R12), Alignment.Center) { if (b.water) Ico("drop", 20.dp, p.water, w = 2.2f) else if (none) Ico("search", 20.dp, p.ink2) }
            Column(Modifier.weight(1f)) { T(if (b.water) "Water" else f?.name ?: "\u201c${b.said}\u201d", 15, 600, lines = 1)
                T(if (none) "Not found. Tap to look for it" else b.label + (if (b.meal != null && b.meal != meal) "  \u00b7  ${b.meal.label}" else ""), 13, 400, if (none) p.warnText else p.ink2, lines = 1); if (!none && !b.sure) T("Closest match, tap to change it", 13, 500, p.accentText, lines = 1) }
            if (f != null) Amount(f0(b.kcal), "kcal", 15, 650); Ico(if (on) "minus" else "down", 16.dp, p.ink3) }
        if (on) Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
            if (!none) Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                IcoBtn("minus", "Less", size = 48.dp, fill = p.sunk) { if (b.count > b.step + .01f) { buzz.tick(); set(b.with(count = b.count - b.step)) } else buzz.reject() }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { T(if (b.unit.isEmpty()) "${b.amount.roundToInt()} ${b.u}" else "${Nutri.trim(b.count)} ${Eaten.many(b.unit, b.count)}", 19, 700, align = TextAlign.Center, lines = 1); if (b.unit.isNotEmpty()) T("${f1(b.amount)} ${b.u}", 13, 400, p.ink2, lines = 1) }
                IcoBtn("plus", "More", size = 48.dp, fill = p.sunk) { buzz.tick(); set(b.with(count = b.count + b.step)) } }
            if (!b.water) Else(b, Modifier.padding(top = if (none) 0.dp else 16.dp)) { buzz.tick(); set(Eaten.swap(b, it)) }
            SoftBtn("Remove", Modifier.padding(top = 14.dp).fillMaxWidth(), "trash") { buzz.tick(); drop() } } }
}
/** Something else it could have been: the next best matches, or any food there is. */
@Composable
private fun Else(b: Bite, m: Modifier, pick: (Food) -> Unit) { val p = pal; val mine = Hub.mine; val diet = Hub.profile.diet; var q by remember(b.said) { mutableStateOf("") }
    val near by produceState(emptyList<Food>(), b.said, b.food?.id) { value = withContext(Dispatchers.Default) { Eaten.others(b, mine, diet) } }
    val hits by produceState<List<Food>?>(null, q) { if (q.isBlank()) { value = null; return@produceState }; delay(80); value = withContext(Dispatchers.Default) { Catalog.search(q, null, mine, 6, diet) } }
    Column(m) { T(if (b.food == null) "What was it?" else "Was it something else?", 13, 600, p.ink2)
        if (q.isBlank() && near.isNotEmpty()) Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { near.forEach { f -> Box(Modifier.tap(f.name) { pick(f) }.clip(CircleShape).background(p.sunk).padding(horizontal = 14.dp, vertical = 10.dp)) { T(f.name.substringBefore(" (").take(34), 13, 600, lines = 1) } } }
        Field(q, { q = it }, "Look for another food", Modifier.padding(top = 8.dp).fillMaxWidth(), icon = "search", action = ImeAction.Search)
        hits?.let { l -> if (l.isEmpty()) T("Nothing by that name", 13, 400, p.ink2, Modifier.padding(top = 10.dp)); l.forEach { f -> Row(Modifier.fillMaxWidth().tap(f.name) { pick(f) }.padding(vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T(f.name, 15, 600, lines = 1); if (f.alt.isNotEmpty() && !f.packaged) T(f.alt, 13, 400, p.ink2, lines = 1) }; Amount(f0(f.n[Nu.KCAL]), "kcal / 100 ${f.u}", 14, 650) } } } }
}

// ── what should I eat now ─────────────────────────────────────────────────────────────────────────────

/** Meals that fit what is left of the day, three at a time. */
@Composable
fun IdeasSheet(meal0: Meal, day: Int) {
    val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val log = Hub.log; val me = Hub.profile; val plate = remember(log, me, day, Hub.combos) { Hub.plate(day) }; var meal by remember { mutableStateOf(meal0) }; var at by remember(meal) { mutableIntStateOf(0) }; var open by remember(meal, at) { mutableStateOf<Int?>(null) }
    val list by produceState<List<Idea>?>(null, meal, plate, Hub.catalog) { value = withContext(Dispatchers.Default) { Suggest.ideas(plate, meal) } }; val room = Suggest.room(plate, meal); val fast = Hub.fast?.takeIf { day == Hub.now }?.let { it.hours - it.gone(System.currentTimeMillis()) }?.takeIf { it > 0f }; val what = if (meal == Meal.Snacks) "a snack" else meal.label.lowercase()
    Column(Modifier.verticalScroll(rememberScrollState())) { Sheet("What to eat now", (if (fast != null) "You are fasting for ${Fast.say(fast)} more. " else "") + if (room < Suggest.LIGHT) "You had what you planned for today. If you are still hungry, these are light." else "About ${f0((room / 10).roundToInt() * 10f)} kcal are free for $what${if (plate.eaten.isEmpty()) ", nothing is logged yet today" else ""}." + if (plate.fast) " Vrat food only, for ${Hub.vrat(day)?.name?.substringBefore(", day")?.takeIf { it != "Vrat" } ?: "today"}." else "") {
        Seg(Meal.entries.map { it.label }, meal.ordinal) { meal = Meal.entries[it] }
        val l = list; if (l != null && l.isEmpty()) Empty("foods", "Nothing fits right now", "Try another meal, or search for something you have at home.") else if (l != null) { val pages = (l.size + 2) / 3; val show = l.drop((at % pages) * 3).take(3)
            Column(Modifier.padding(top = 14.dp).animateContentSize(snappy()), Arrangement.spacedBy(10.dp)) { show.forEachIndexed { i, x -> IdeaCard(x, open == i, { open = if (open == i) null else i }) { buzz.confirm(); val back = Hub.put(x.items); close(); Say.it("Added to ${meal.label.lowercase()}", "Undo") { back() } } } }
            if (pages > 1) SoftBtn("More ideas", Modifier.padding(top = 12.dp).fillMaxWidth(), "shuffle", tall = true) { buzz.tick(); at++ } }
        T("From what you logged, your goal, and ${if (me.warnAbout.isEmpty()) "what you like" else "what you leave out"}. Amounts are a normal home helping.", 13, 400, p.ink3, Modifier.padding(top = 12.dp)) } }
}
@Composable
private fun IdeaCard(x: Idea, on: Boolean, flip: () -> Unit, add: () -> Unit) { val p = pal
    Column(Modifier.fillMaxWidth().clip(R24).background(p.sunk)) {
        Row(Modifier.fillMaxWidth().tap(x.name, onClick = flip).padding(start = 14.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Score(x.score, size = 42.dp)
            Column(Modifier.weight(1f)) { T(x.name, 16, 650, lines = 2, lh = 1.25f); T("${f0(x.n[Nu.KCAL])} kcal  \u00b7  ${f0(x.n[Nu.PROTEIN])} g protein", 13, 550, p.ink2, Modifier.padding(top = 2.dp), lines = 1); T(x.why, 13, 400, p.ink2, lines = 2) }
            IcoBtn("plus", "Log ${x.name}", size = 42.dp, fill = p.card, onClick = add) }
        if (on) Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) { Line(); x.items.forEach { e -> Row(Modifier.fillMaxWidth().padding(top = 9.dp), Arrangement.spacedBy(10.dp)) { T(e.name, 14, 550, m = Modifier.weight(1f), lines = 1); T("${f1(e.amount)} ${if (e.ml) "ml" else "g"}", 14, 450, p.ink2); T(f0(e.n[Nu.KCAL]) + " kcal", 14, 650) } }
            Spacer(Modifier.height(8.dp)); T("Salt ${f0(x.n[Nu.SODIUM])} mg sodium  \u00b7  Fibre ${f0(x.n[Nu.FIBRE])} g", 13, 400, p.ink2) } }
}
