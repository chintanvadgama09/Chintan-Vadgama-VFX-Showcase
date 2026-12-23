package cvapps.startrack.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Catalog
import cvapps.startrack.data.Food
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import cvapps.startrack.scan.Basis
import cvapps.startrack.scan.Fusion
import cvapps.startrack.scan.Label
import cvapps.startrack.scan.Rater
import cvapps.startrack.scan.Rating
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.animation.animateContentSize

/** A product being checked or typed in. Everything on the page reads from here, so the score moves as you correct a number. */
@Stable
class Draft(val id: String?, val scanned: Boolean) {
    var name by mutableStateOf(""); var brand by mutableStateOf(""); var cat by mutableStateOf("Packaged"); var ml by mutableStateOf(false)
    /** Typed values are per serving, not per 100. */
    var perServe by mutableStateOf(false)
    var serving by mutableStateOf("serving"); var grams by mutableStateOf("30"); var barcode by mutableStateOf<String?>(null); var ingredients by mutableStateOf("")
    val v = mutableStateMapOf<Nu, String>()
    /** Values the scanner was not sure of. They stay marked until you touch them. */
    val check = mutableStateMapOf<Nu, Boolean>()
    var flags = ""; var made = 0L; var fits = true

    val size get() = grams.toFloatOrNull()?.takeIf { it > 0 }
    fun per100(): Nutri { val s = size; val k = if (perServe) (if (s != null) 100f / s else 1f) else 1f; return Nutri.EMPTY.with(v.mapNotNull { (n, t) -> t.toFloatOrNull()?.let { n to it * k } }.toMap()) }
    fun tags() = if (ingredients.isBlank()) flags.filter { it in "PMGCWHU" } else Rater.tags(ingredients)
    fun rating(): Rating? { val n = per100(); return if (cat in Rater.UNRATED) null else Rater.rate(n, ml, tags(), size, Rater.allergens(ingredients).filter { it in Hub.profile.warnAbout }, pack = true, group = Rater.group(name, cat, n)) }
    fun food() = Food(id ?: Hub.byBarcode(barcode ?: "-")?.takeIf { it.mine }?.id ?: Hub.newId(), name.trim(), "", cat, ml, serving.trim().ifEmpty { "serving" }, size ?: 100f, tags(), per100(), brand.trim(), barcode?.takeIf { it.isNotBlank() }, ingredients.trim().ifEmpty { null }, if (made > 0) made else System.currentTimeMillis())
    /** Printed energy against what the macros add up to. Null when there is not enough to check. */
    fun gap(): Float? { val n = per100(); return if (listOf(Nu.KCAL, Nu.PROTEIN, Nu.CARB, Nu.FAT).all { n.has(it) }) Fusion.gap(n[Nu.KCAL], n[Nu.PROTEIN], n[Nu.CARB], n[Nu.FAT], n[Nu.FIBRE]) else null }

    companion object {
        fun of(f: Food?) = Draft(f?.id?.takeIf { it.startsWith("m") }, false).apply { if (f != null) { name = f.name; brand = f.brand; cat = f.cat; ml = f.ml; serving = f.serving; grams = Nutri.trim(f.grams); barcode = f.barcode; ingredients = f.ingredients ?: ""; flags = f.flags; made = f.made; Nu.all.forEach { n -> f.n.orNull(n)?.let { x -> v[n] = Nutri.trim(x) } } } }
        fun of(l: Label, code: String?, known: Food?) = Draft(null, true).apply {
            ml = l.basis == Basis.ML100; perServe = l.basis == Basis.SERVE; l.serving?.let { grams = Nutri.trim(it) } ?: run { grams = if (perServe) "" else "30" }; barcode = code; ingredients = l.ingredients ?: ""; fits = l.balanced
            if (known != null) { name = known.name; brand = known.brand; cat = known.cat; if (l.serving == null) grams = Nutri.trim(known.grams); serving = known.serving; if (ingredients.isEmpty()) ingredients = known.ingredients ?: "" } else if (ml) cat = "Drinks"
            l.allergy?.let { ingredients = (ingredients.trim() + "\n\nAllergy note: $it.").trim() }
            l.values.forEach { (n, r) -> v[n] = Nutri.trim(r.value); if (r.sure < .72f) check[n] = true } }
    }
}

/** Scan results, new foods and edits all use this page. */
@Composable
fun ProductPage(d: Draft, title: String, onBack: () -> Unit, again: (() -> Unit)? = null, onDone: (Food) -> Unit) {
    val p = pal; val buzz = rememberBuzz(); val st = rememberLazyListState(); val scope = rememberCoroutineScope(); val nameFocus = remember { FocusRequester() }; val r = d.rating(); var more by remember { mutableStateOf(!d.scanned) }
    fun save(then: (Food) -> Unit) {
        val miss = when { d.name.isBlank() -> "Give it a name first"; !d.per100().has(Nu.KCAL) -> "Energy is missing"; d.perServe && d.size == null -> "Add the serving size, so it can work out 100 g"; else -> null }
        if (miss != null) { buzz.reject(); Say.it(miss); scope.launch { st.animateScrollToItem(if (d.name.isBlank()) 1 else 3 + (if (r != null && r.flags.isNotEmpty()) 1 else 0) + if (r != null && r.score < 6) 1 else 0); if (d.name.isBlank()) runCatching { nameFocus.requestFocus() } } } else { buzz.confirm(); val f = d.food(); Hub.put(f); then(f) } }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().imeNav()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { IcoBtn("back", "Back", onClick = onBack); T(title, 20, 700, m = Modifier.weight(1f), lines = 1); if (again != null) SoftBtn("Scan again", icon = "scan", onClick = again)
            if (d.id != null) IcoBtn("trash", "Delete", ink = p.warnText) { Hub.food(d.id)?.let { f -> Hub.remove(f); Say.it("${f.name} deleted", "Undo") { Hub.put(f) } }; onBack() } }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), st, PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("score") { ScoreCard(d, r) }
            item("name") { Card { Field(d.name, { d.name = it }, "Product name", Modifier.fillMaxWidth(), focus = nameFocus, action = ImeAction.Next); Spacer(Modifier.height(10.dp)); Field(d.brand, { d.brand = it }, "Brand (optional)", Modifier.fillMaxWidth())
                Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { (listOf("Packaged", "Chips & namkeen", "Biscuits", "Noodles & pasta", "Chocolates", "Drinks", "Dairy", "Sweets") + Catalog.cats).distinct().forEach { c -> val on = d.cat == c; Box(Modifier.tap(c) { buzz.tick(); d.cat = c; if (c == "Drinks") d.ml = true }.clip(CircleShape).background(if (on) p.ink else p.sunk).padding(horizontal = 14.dp, vertical = 9.dp)) { T(c, 13, 600, if (on) p.bg else p.ink, lines = 1) } } } } }
            item("ingredients") { IngredientsCard(d) }
            if (r != null && r.flags.isNotEmpty()) item("flags") { Card { Title("What stands out"); Spacer(Modifier.height(6.dp)); r.flags.forEach { FlagRow(it) } } }
            if (r != null && r.score < 6) item("better") { val f = remember(d.name, d.cat, d.ml) { Food(d.id ?: "", d.name, "", d.cat, d.ml, "", 100f, "", Nutri.EMPTY) }; Better(f, r.score, Modifier.clip(R24).background(p.card)) { Nav.open(Page.Eat(it)) } }
            item("values") { ValuesCard(d, more) { more = !more } }
        }
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(10.dp)) {
            if (d.id != null) Btn("Save changes", Modifier.weight(1f)) { save { onDone(it); Say.it("Saved") } }
            else { SoftBtn("Save", Modifier.weight(.6f), tall = true) { save { onDone(it); Say.it("In your database") } }; Btn("Save and log", Modifier.weight(1f)) { save { f -> onDone(f); Nav.open(Page.Eat(f)) } } } }
    }
}

@Composable
private fun ScoreCard(d: Draft, r: Rating?) {
    val p = pal; val gap = d.gap()
    Card {
        if (r == null) { T("No score yet", 20, 700); T("Fill in energy, or at least two of sugar, fat, saturated fat and sodium.", 14, 400, p.ink2, Modifier.padding(top = 4.dp)) }
        else Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Orbit(r.score / 10f, Modifier.size(136.dp), 11.dp, p.score(r.score)) { Column(horizontalAlignment = Alignment.CenterHorizontally) { T("%.1f".format(rolling(r.score, 900)), 36, 750, lh = 1.05f, lines = 1); T("out of 10", 12, 500, p.ink2) } }
            Column(Modifier.weight(1f)) { T(r.word, 26, 750); T(r.line, 14, 400, p.ink2, Modifier.padding(top = 2.dp)); val n = d.per100(); val s = d.size; if (s != null) T("${f0(n[Nu.KCAL] * s / 100)} kcal in ${f1(s)} ${if (d.ml) "ml" else "g"}", 14, 600, m = Modifier.padding(top = 8.dp)) } }
        var why by remember { mutableStateOf(false) }
        if (r != null && r.parts.isNotEmpty()) { Row(Modifier.fillMaxWidth().padding(top = 8.dp).tap("Why this score") { why = !why }.padding(vertical = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { T("Why this score", 14, 600, p.ink2); Ico(if (why) "minus" else "plus", 16.dp, p.ink2) }
            if (why) { T("Starts from ${Rater.fmt(r.base)}, per 100 ${if (d.ml) "ml" else "g"}", 13, 400, p.ink2, Modifier.padding(bottom = 4.dp)); val top = r.parts.maxOf { abs(it.points) }.coerceAtLeast(.5f); r.parts.filter { abs(it.points) >= .05f }.forEach { x -> PartRow(x.label, x.points, top) } } }
        val marks = d.check.count { it.value }
        if (gap != null && gap > .12f) Note("The energy does not match the protein, carbs and fat. One of the four is probably misread.", true)
        else if (marks > 0) Note(if (marks == 1) "One value needs a look. It is marked below." else "$marks values need a look. They are marked below.", true)
        else if (d.scanned && gap != null) Note("Energy, protein, carbs and fat all add up.", false)
    }
}
/** The list of ingredients. It is never needed to save a food: one line offers to scan it, and the rest shows once there is something to show. */
@Composable
private fun IngredientsCard(d: Draft) { val p = pal; val a = rememberAnchor(); var typing by remember { mutableStateOf(false) }; val text = d.ingredients; fun scan() = Nav.open(Page.Ingredients { d.ingredients = it; typing = false }, a.rect)
    Card(Modifier.anchor(a).animateContentSize(snappy())) {
        if (text.isBlank()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Ingredients", 17, 650); T("Optional. Finds palm oil, additives and allergens, and makes the score surer.", 13, 400, p.ink2) }; Btn("Scan", icon = "scan", tall = false) { scan() } }
        else { val adds = remember(text) { Rater.additives(text) }; val al = remember(text) { Rater.allergens(text) }; Title("Ingredients") { SoftBtn("Scan again", icon = "scan") { scan() } }
            if (al.isNotEmpty()) T("Contains or may contain ${al.joinToString(", ")}", 14, 600, if (al.any { it in Hub.profile.warnAbout }) p.warnText else p.ink, Modifier.padding(top = 8.dp))
            adds.forEach { x -> Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.width(58.dp).clip(R12).background(if (x.limit) p.amber.copy(alpha = .24f) else p.sunk).padding(vertical = 6.dp), Alignment.Center) { T("E${x.code}", 13, 700, lines = 1) }; Column { T(x.name, 14, 600); T(x.what, 13, 400, p.ink2) } } } }
        if (typing) Box(Modifier.padding(top = 12.dp).fillMaxWidth().clip(R16).background(p.sunk).padding(14.dp)) { if (text.isEmpty()) T("Type or paste the list", 14, 400, p.ink3); BasicTextField(text, { d.ingredients = it }, Modifier.fillMaxWidth(), textStyle = style(14, 400, p.ink, lh = 1.45f), cursorBrush = SolidColor(p.accentText)) }
        else if (text.isNotBlank()) Box(Modifier.padding(top = 12.dp).fillMaxWidth().tap("Correct the list") { typing = true }.clip(R16).background(p.sunk).padding(14.dp)) { T(text, 14, 400, lines = 5) }
        if (!typing) Box(Modifier.tap("Type the ingredients") { typing = true }.padding(top = 10.dp, end = 12.dp)) { T(if (text.isBlank()) "Or type them in" else "Correct it by hand", 13, 600, p.ink2) }
        if (d.barcode != null && text.isNotBlank()) T("Barcode ${d.barcode}", 13, 450, p.ink3, Modifier.padding(top = 10.dp)) } }

@Composable private fun Note(s: String, bad: Boolean) { val p = pal; Row(Modifier.padding(top = 14.dp).fillMaxWidth().clip(R16).background(if (bad) p.amber.copy(alpha = if (p.dark) .16f else .22f) else p.accentSoft).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ico(if (bad) "warn" else "check", 18.dp, if (bad) (if (p.dark) p.amber else p.ink) else p.accentText); T(s, 13, 500, m = Modifier.weight(1f)) } }

@Composable
private fun PartRow(label: String, v: Float, top: Float) { val p = pal; val a by animateFloatAsState(v / top, spring(.8f, 90f), label = "part")
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { T(label, 14, 500, m = Modifier.width(128.dp), lines = 1)
        Spacer(Modifier.weight(1f).height(10.dp).drawBehind { val mid = size.width * .68f; val w = if (a < 0) mid * -a else (size.width - mid) * a.coerceAtMost(1f); drawRect(p.line, Offset(mid - density / 2, 0f), Size(density, size.height)); drawRoundRect(if (a < 0) p.warn else p.good, Offset(if (a < 0) mid - w else mid, 0f), Size(w, size.height), CornerRadius(size.height / 2)) })
        T((if (v > 0) "+" else "\u2212") + "%.1f".format(abs(v)), 14, 700, m = Modifier.width(48.dp), align = TextAlign.End) } }

@Composable
private fun ValuesCard(d: Draft, more: Boolean, toggle: () -> Unit) {
    val p = pal; val u = if (d.ml) "ml" else "g"
    Card(pad = PaddingValues(vertical = 18.dp)) {
        Column(Modifier.padding(horizontal = 18.dp)) { Title("Nutrition"); Spacer(Modifier.height(12.dp))
            Seg(listOf("Per 100 g", "Per 100 ml", "Per serving"), if (d.perServe) 2 else if (d.ml) 1 else 0) { when (it) { 0 -> { d.perServe = false; d.ml = false }; 1 -> { d.perServe = false; d.ml = true }; else -> d.perServe = true } }
            Row(Modifier.padding(top = 10.dp, bottom = 8.dp), Arrangement.spacedBy(10.dp)) { Field(d.serving, { d.serving = it }, "serving, biscuit\u2026", Modifier.weight(1f)); Field(d.grams, { d.grams = it }, "size", Modifier.weight(.8f), number = true, unit = u) } }
        val shown = Nu.label + Nu.all.filter { it !in Nu.label && (it in d.v || more) }
        shown.forEach { n -> val mark = d.check[n] == true; val sub = n in setOf(Nu.SUGAR, Nu.ADDED, Nu.SAT, Nu.TRANS, Nu.MUFA, Nu.PUFA)
            Row(Modifier.fillMaxWidth().background(if (mark) p.amber.copy(alpha = if (p.dark) .12f else .16f) else p.card).padding(horizontal = 18.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                T(n.label, 15, if (sub) 450 else 600, if (sub) p.ink2 else p.ink, Modifier.weight(1f).padding(start = if (sub) 12.dp else 0.dp), lines = 1)
                if (mark) Box(Modifier.tap("This value is right") { d.check.remove(n) }.clip(CircleShape).background(p.amber).padding(horizontal = 10.dp, vertical = 5.dp)) { T("Looks right?", 12, 700, Night.accentInk) }
                Num(d.v[n] ?: "", { t -> if (t.isEmpty()) d.v.remove(n) else d.v[n] = t; d.check.remove(n) }, Modifier.padding(start = 10.dp).width(82.dp)); T(n.unit, 13, 450, p.ink2, Modifier.padding(start = 8.dp).width(30.dp)) } }
        if (!more) Row(Modifier.fillMaxWidth().tap(onClick = toggle).padding(start = 18.dp, end = 18.dp, top = 12.dp), Arrangement.SpaceBetween) { T("Add vitamins and minerals", 14, 600, p.ink2); Ico("plus", 18.dp, p.ink2) }
    }
}
@Composable private fun Num(v: String, onV: (String) -> Unit, m: Modifier) { val p = pal
    BasicTextField(v, { x -> val t = x.replace(',', '.'); if (t.length <= 7 && t.count { it == '.' } <= 1 && t.all { it.isDigit() || it == '.' }) onV(t) }, m.clip(R12).background(p.sunk).padding(horizontal = 10.dp, vertical = 9.dp), textStyle = style(15, 650, p.ink, TextAlign.End), singleLine = true, cursorBrush = SolidColor(p.accentText), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next)) { inner -> Box(contentAlignment = Alignment.CenterEnd) { if (v.isEmpty()) T("\u2013", 15, 500, p.ink3); inner() } } }

@Composable
fun EditPage(f: Food?, then: (Food) -> Unit) { val close = LocalClose.current; val d = remember { Draft.of(f) }; ProductPage(d, if (d.id != null) "Edit food" else "New food", close) { then(it); close() } }
