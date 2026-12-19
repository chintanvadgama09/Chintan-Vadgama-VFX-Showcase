package cvapps.expense.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.data.*
import kotlin.math.abs
import kotlin.math.max

@Composable
fun BudgetsTab() {
    val sn = rememberSnap(); val a = sn.a
    val stage = rememberStage(6)
    TabPage(Tab.Budgets, longMonth(a.m)) {
        Column(Modifier.padding(start = 4.dp, top = 6.dp, bottom = 8.dp).reveal("b.h")) {
            Tx(longMonth(a.m), Ty.h1, maxLines = 1)
            Tx(if (a.daysLeft == 1) t("b.day_left") else t("b.days_left", "n" to a.daysLeft), Ty.body, pal.muted)
        }
        Hero(sn)
        if (stage > 2) RatingCard(sn)
        if (stage > 3) Limits(sn)
    }
}

// ── month budget ──────────────────────────────────────────────
@Composable
private fun Hero(sn: Snap) {
    val p = pal; val a = sn.a; val c = sn.cur; val b = a.budget; val mx = sn.s.maxLimit
    val left = b - a.monthOut; val used = if (b > 0) a.monthOut / b else 0.0
    Card(Modifier.reveal("b.hero", 1)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Tx(if (b > 0) t(if (left >= 0) "d.remaining" else "app.bud_over") else t("b.none"), Ty.body, p.muted)
            if (b > 0) Tx(t("a.pct_b", "p" to Math.round(used * 100)), Ty.sm, p.dim)
        }
        Figure(if (b > 0) num(abs(left), c, compact = abs(left) >= 1e7, dec = 0) else "—", c, Ty.figXl, if (b > 0 && left < 0) p.danger else p.text, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
        Meter(used.toFloat(), b > 0, a.dayN, a.dim)
        Grid(2, 14.dp, Modifier.padding(top = 18.dp)) {
            Kv(t("a.spent"), money(a.monthOut, c, dec = 0)); Kv(t("b.safe"), if (b > 0) money(a.allowance, c, dec = 0) else "—")
            Kv(t("b.proj"), a.rating?.let { money(it.proj, c, dec = 0) } ?: if (a.dayN >= 2) money(a.monthOut / a.dayN * a.dim, c, dec = 0) else "—"); Kv(t("b.days"), "${a.daysLeft}")
        }
        Spacer(Modifier.height(18.dp))
        val hints = remember(sn.txns, a.m) { spendHints(sn, null) }
        Grid(2, 8.dp) {
            LimitBox(t("b.monthly"), b, c) { r -> Nav.open(Page.Limit(t("b.monthly"), t("x.month", "v" to money(a.monthOut, c, dec = 0)), b, hints) { Hub.save("monthlyBudget" to it) }, r, 13.dp, p.card2) }
            LimitBox(t("r.max"), mx, c, t("b.optional")) { r -> Nav.open(Page.Limit(t("r.max"), t("b.max_sub"), mx, if (b > 0) listOf("${t("r.budget")} + 10%" to b * 1.1, "${t("r.budget")} + 25%" to b * 1.25) else emptyList()) { Hub.save("maxLimit" to it) }, r, 13.dp, p.card2) }
        }
        AnimatedVisibility(b > 0 && mx > 0 && mx <= b, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { Tx(t("b.max_hint"), Ty.sm, p.warn, Modifier.padding(top = 10.dp)) }
    }
}

/** Last month and the recent average, offered as one-tap starting points. */
private fun spendHints(sn: Snap, cat: String?): List<Pair<String, Double>> {
    val m = sn.a.m; val v = DoubleArray(3)
    for (x in sn.txns) if (!x.income && x.mi in m - 3 until m && (cat == null || x.category == cat)) v[m - 1 - x.mi] += x.amount
    val n = v.count { it > 0 }
    fun tidy(x: Double): Double { val s = if (x >= 10000) 500.0 else if (x >= 1000) 100.0 else if (x >= 100) 10.0 else 1.0; return Math.ceil(x / s) * s }
    return buildList { if (v[0] > 0) add(t("d.last_m") to tidy(v[0])); if (n > 1) add(t("x.avg3") to tidy(v.sum() / n)) }
}

@Composable
private fun LimitBox(label: String, v: Double, c: String, hint: String = "", onOpen: (androidx.compose.ui.geometry.Rect?) -> Unit) {
    val a = rememberAnchor(); val p = pal
    Column(Modifier.anchor(a).tap { onOpen(a.rect) }.bg(p.card2, 13.dp).padding(horizontal = 13.dp, vertical = 11.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Tx(label, Ty.xs, p.dim, Modifier.weight(1f, fill = false), maxLines = 1); Icon("edit", p.dim, 13.dp) }
        Spacer(Modifier.height(3.dp))
        if (v > 0) Odo(money(v, c, dec = 0), Ty.btn, p.text) else Tx(hint.ifEmpty { t("b.set_amt") }, Ty.btn, p.dim, maxLines = 1)
    }
}

/** Budget as a row of cells: solid is spent, hatched is left, and the flag marks where an even pace would put you today. */
@Composable
private fun Meter(used: Float, on: Boolean, day: Int, dim: Int) {
    val p = pal; val lab = rememberLabels()
    val hatch = rememberHatch(p.grey.copy(alpha = .5f), 3.4.dp, 1.dp)
    val active = LocalActive.current.value
    val v = remember { Animatable(0f) }
    LaunchedEffect(used, active) { if (active) v.animateTo(used.coerceIn(0f, 1f), spring(.9f, 45f)) }
    val mark = rememberEnter(ms = 800, wait = 350)
    val col = if (used > 1f) p.danger else if (used > .85f) p.warnF else p.accent
    val text = t("b.today_mark", "n" to day, "d" to dim)
    Spacer(Modifier.fillMaxWidth().height(if (on) 62.dp else 34.dp).drawBehind {
        val n = 26; val g = 3.dp.toPx(); val w = (size.width - g * (n - 1)) / n; val h = 34.dp.toPx(); val r = CornerRadius(3.dp.toPx())
        val lit = v.value * n
        for (i in 0 until n) {
            val x = i * (w + g); val f = (lit - i).coerceIn(0f, 1f)
            drawRoundRect(p.card2, Offset(x, 0f), Size(w, h), r)
            if (f < 1f) drawRoundRect(hatch, Offset(x, 0f), Size(w, h), r, alpha = 1f - f)
            if (f > 0f) { val hh = h * (.5f + .5f * f); drawRoundRect(col, Offset(x, (h - hh) / 2), Size(w, hh), r, alpha = f) }
        }
        if (on) {
            val q = mark.value; val x = (size.width * day / dim).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
            drawLine(p.text, Offset(x, -4.dp.toPx()), Offset(x, -4.dp.toPx() + (h + 12.dp.toPx()) * q), 2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
            val l = lab(text, Ty.xs)
            drawText(l, p.muted, Offset((if (day * 2 > dim) x - l.size.width else x).coerceIn(0f, size.width - l.size.width), h + 11.dp.toPx()), q)
        }
    })
}

// ── rating ────────────────────────────────────────────────────
@Composable
private fun RatingCard(sn: Snap) {
    val p = pal; val c = sn.cur; val r = sn.a.rating
    var how by remember { mutableStateOf(false) }
    val turn by animateFloatAsState(if (how) 1f else 0f, snappy(), label = "how")
    Card(Modifier.reveal("b.rate", 3)) {
        CardHead(t("r.title"), t("r.sub"))
        Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) { RateDial(r, 188.dp, r?.label ?: "") }
        if (r == null) Tx(t("r.empty"), Ty.body, p.dim, Modifier.padding(bottom = 10.dp)) else {
            val auto = " · " + t("r.auto")
            Grid(2, 14.dp, Modifier.padding(bottom = 8.dp)) {
                Kv(t("r.proj"), money(r.proj, c, dec = 0)); Kv(t("r.budget") + if (r.b0 > 0) "" else auto, money(r.b, c, dec = 0))
                Kv(t("r.pace"), money(r.rate, c, dec = 0)); Kv(t("r.max") + if (r.m0 > r.b) "" else auto, money(r.m, c, dec = 0))
            }
        }
        Row(Modifier.tap { how = !how }.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { Tx(t("r.how"), Ty.sm, p.muted); Icon("chevD", p.dim, 17.dp, Modifier.graphicsLayer { rotationZ = 180f * turn }) }
        AnimatedVisibility(how, enter = expandVertically(spring(.9f, 380f)) + fadeIn(tween(260, 60)), exit = shrinkVertically(spring(1f, 500f)) + fadeOut(tween(120))) {
            Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(7.dp)) { for (k in listOf("r.e1", "r.e2", "r.e3", "r.e4")) Row { Tx("·", Ty.sm, p.accent, Modifier.width(14.dp)); Tx(t(k), Ty.sm, p.muted) } }
        }
    }
}

// ── category limits ───────────────────────────────────────────
@Composable
private fun Limits(sn: Snap) {
    val p = pal; val a = sn.a; val c = sn.cur; val cb = sn.s.catBudgets
    val by = remember(a) { a.cats.associate { it.id to it.v } }
    val cats = remember(sn) { sn.s.cats(false).sortedByDescending { max(by[it.id] ?: 0.0, if ((cb[it.id] ?: 0.0) > 0) .01 else 0.0) } }
    val alloc = cb.values.sum()
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 2.dp).reveal("b.sec", 5), Arrangement.SpaceBetween, Alignment.Bottom) {
        Tx(t("b.cats_t"), Ty.h3); Tx(if (alloc > 0) (if (a.budget > 0) t("b.alloc_of", "a" to money(alloc, c, true), "b" to money(a.budget, c, true)) else t("b.alloc", "a" to money(alloc, c, true))) else t("b.set_limits"), Ty.xs, p.dim, maxLines = 1)
    }
    Grid(2, dims.gap) {
        cats.forEachIndexed { i, k -> key(k.id) {
            val s = by[k.id] ?: 0.0; val b = cb[k.id] ?: 0.0; val q = if (b > 0) s / b else 0.0
            val anchor = rememberAnchor()
            val state = if (b > 0 && q > 1) p.danger else if (b > 0 && q > .85) p.warn else p.dim
            Column(Modifier.reveal("b.c$i", 5 + i / 2).anchor(anchor).tap(t("b.cat_b", "c" to k.name)) {
                Nav.open(Page.Limit(k.name, t("x.month", "v" to money(s, c, dec = 0)), b, spendHints(sn, k.id)) { Hub.setBudget(k.id, it) }, anchor.rect, CardR)
            }.card(p).padding(14.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { CatIcon(k, 36.dp); if (b > 0) Tx("${Math.round(q * 100)}%", Ty.sm, state) else Icon("plus", p.dim, 16.dp) }
                Tx(k.name, Ty.bodyM, modifier = Modifier.padding(top = 11.dp), maxLines = 1)
                Tx(if (b <= 0) t("b.no_limit") else if (s > b) t("b.over_v", "v" to money(s - b, c, dec = 0)) else t("b.left_v", "v" to money(b - s, c, dec = 0)), Ty.xs, state, maxLines = 1)
                Spacer(Modifier.height(11.dp))
                Track(q.toFloat(), if (q > 1) p.danger else if (q > .85) p.warnF else p.accent, back = p.card2, wait = 200 + i * 30)
                Spacer(Modifier.height(9.dp))
                Tx(money(s, c, compact = s >= 1e6, dec = 0) + if (b > 0) " / ${money(b, c, compact = b >= 1e5, dec = 0)}" else "", Ty.sm, p.muted, maxLines = 1)
            }
        } }
    }
}
