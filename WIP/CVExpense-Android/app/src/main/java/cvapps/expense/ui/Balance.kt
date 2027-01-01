package cvapps.expense.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import cvapps.expense.Hub
import cvapps.expense.data.*

// ── everything left so far: this month plus what earlier months didn't use ──
@Composable
fun BalancePage() {
    val sn = rememberSnap(); val p = pal; val a = sn.a; val c = sn.cur; val close = LocalClose.current
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.statusBarsPadding().widthIn(max = MaxW).fillMaxWidth().height(TopH).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn("chevL", t("x.back"), size = 44.dp, iconSize = 22.dp, tint = p.text, onClick = close)
            Tx(t("bal.total"), Ty.h3, modifier = Modifier.padding(start = 4.dp), maxLines = 1)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).widthIn(max = MaxW).fillMaxWidth().padding(horizontal = 12.dp), Arrangement.spacedBy(dims.gap)) {
            Card(Modifier.rise(0)) {
                if (a.budget > 0 || a.past.isNotEmpty()) {
                    Figure(num(a.total, c, compact = kotlin.math.abs(a.total) >= 1e7, dec = 0), c, Ty.figXl, if (a.total < 0) p.danger else p.text)
                    Grid(2, 14.dp, Modifier.padding(top = 14.dp)) {
                        Kv(t("h.left_m"), money(a.left, c, dec = 0), if (a.left < 0) p.danger else p.text)
                        Kv(t("bal.before"), money(a.carry, c, dec = 0), if (a.carry < 0) p.danger else p.text)
                    }
                } else {
                    val at = rememberAnchor()
                    Tx(t("bal.none"), Ty.body, p.muted, Modifier.padding(bottom = 12.dp))
                    Btn(t("d.set_budget"), "plus", modifier = Modifier.anchor(at).fillMaxWidth()) { Nav.open(budgetPage(sn), at.rect, 13.dp, p.card2) }
                }
            }
            GoalCard(sn, Modifier.rise(1))
            Column(Modifier.rise(2).fillMaxWidth().card(p).padding(horizontal = dims.pad, vertical = 5.dp)) { TotalSwitch() }
            Card(Modifier.rise(3)) {
                Tx(t("bal.months"), Ty.body, p.muted); Tx(t(if (a.past.isEmpty()) "bal.empty" else "bal.months_s"), Ty.xs, p.dim, Modifier.padding(bottom = 6.dp))
                for (x in a.past) key(x.m) { PastRow(x, sn) }
            }
            Spacer(Modifier.navigationBarsPadding()); BottomGap(16.dp)
        }
    }
}

/** The choice of which number comes first. Shown here and in Settings. */
@Composable
fun TotalSwitch() = SetRow(t("bal.first"), t("bal.first_s")) { Toggle(Hub.total, t("bal.first")) { Hub.chooseTotal(it) } }

@Composable
private fun PastRow(x: MonthLeft, sn: Snap) {
    val p = pal; val c = sn.cur; val at = rememberAnchor()
    Column(Modifier.anchor(at).tap {
        val hints = if (sn.a.budget > 0) listOf(t("r.budget") to sn.a.budget) else emptyList()
        Nav.open(Page.Limit(t("bal.budget", "m" to longMonth(x.m)), t("b.spent_v", "v" to money(x.out, c, dec = 0)), x.budget, hints, t("bal.skip")) { Hub.setMonthBudget(x.m, it) }, at.rect, 13.dp)
    }.fillMaxWidth().padding(vertical = 9.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Tx(longMonth(x.m), Ty.bodyM, if (x.counted) p.text else p.dim, maxLines = 1)
                Tx(if (x.counted) t("bal.of", "a" to money(x.out, c, dec = 0), "b" to money(x.budget, c, dec = 0)) else t("bal.out"), Ty.xs, p.dim, maxLines = 1)
            }
            if (x.counted) Tx((if (x.left > 0) "+" else "") + money(x.left, c, dec = 0), Ty.bodyM, if (x.left < 0) p.danger else p.ok, maxLines = 1)
            Spacer(Modifier.width(6.dp)); Icon("edit", p.dim, 14.dp)
        }
        if (x.counted) { Spacer(Modifier.height(8.dp)); Track((x.out / x.budget).toFloat(), if (x.left < 0) p.danger else p.grey, back = p.card2) }
    }
}

// ── something to save for ─────────────────────────────────────
/** Only money from finished months counts: what is left this month may still be spent. */
@Composable
private fun GoalCard(sn: Snap, modifier: Modifier) {
    val p = pal; val c = sn.cur; val at = rememberAnchor(); val g = sn.s.goal; val open = { Nav.open(Page.Goal, at.rect, CardR) }
    if (g == null) {
        Row(modifier.anchor(at).tap(onClick = open).fillMaxWidth().card(p).padding(dims.pad), verticalAlignment = Alignment.CenterVertically) {
            Icon("spark", p.accent, 20.dp); Column(Modifier.weight(1f).padding(horizontal = 13.dp)) { Tx(t("goal.new"), Ty.bodyM); Tx(t("goal.new_b"), Ty.xs, p.dim) }; Icon("chevR", p.dim, 17.dp)
        }
        return
    }
    val have = sn.a.carry.coerceAtLeast(0.0); val done = have >= g.amount; val n = monthsToGo(g.amount, sn.a)
    Card(modifier.anchor(at).tap(onClick = open)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (done) "check" else "spark", if (done) p.ok else p.accent, 18.dp); Spacer(Modifier.width(9.dp))
            Tx(g.name.ifEmpty { t("goal.t") }, Ty.bodyM, modifier = Modifier.weight(1f), maxLines = 1); Tx("${(have / g.amount * 100).toInt().coerceAtMost(100)}%", Ty.smM, p.muted)
        }
        Spacer(Modifier.height(11.dp)); Track((have / g.amount).toFloat(), if (done) p.ok else p.accent, h = 8.dp, back = p.card2, wait = 250)
        Tx(t("goal.of", "a" to money(have, c, dec = 0), "b" to money(g.amount, c, dec = 0)), Ty.sm, p.muted, Modifier.padding(top = 10.dp))
        Tx(if (done) t("goal.done") else if (n == null) t("goal.slow") else if (n == 1) t("goal.left1") else t("goal.left", "n" to n), Ty.xs, p.dim)
    }
}

@Composable
fun GoalSheet() {
    val sn = rememberSnap(); val p = pal; val close = LocalClose.current; val buzz = rememberBuzz(); val fm = LocalFocusManager.current
    val old = remember { sn.s.goal }; val ty = remember { Typed(old?.amount ?: 0.0) }
    var name by remember { mutableStateOf(old?.name ?: "") }; var typing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        SheetTitle(t("goal.t"))
        AmountBox(ty, sn.cur, p.text, !typing) { fm.clearFocus() }
        Field(name, { name = it }, t("goal.ph"), Modifier.padding(horizontal = 16.dp).fillMaxWidth(), "edit", max = 40, onFocus = { typing = it })
        Spacer(Modifier.height(4.dp))
        PadArea(0, ty, sn.a.t) { }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
            if (old != null) Btn(t("goal.remove"), h = 52.dp) { Hub.setGoal("", 0.0); buzz.confirm(); close() }
            Btn(t("x.set"), look = Look.Solid, modifier = Modifier.weight(1f), h = 52.dp) { if (ty.value > 0) { Hub.setGoal(name, ty.value); buzz.confirm(); close() } else { ty.no(); buzz.reject() } }
        }
        BottomGap()
    }
}
