package cvapps.startrack.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Comps
import cvapps.startrack.data.Game
import cvapps.startrack.data.Hub
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Moments worth a celebration: a new level, a badge, all three quests, a finished plan, a won competition. One at a time. */
object Fanfare {
    class Moment(val icon: String, val title: String, val text: String)
    val queue = mutableStateListOf<Moment>()
    fun cheer(icon: String, title: String, text: String) = add(Moment(icon, title, text))
    private fun add(m: Moment) { if (queue.none { it.title == m.title && it.text == m.text }) queue += m }

    /** Compares what is earned now with what was celebrated before. On the first run nothing is celebrated: old progress is simply taken as seen. What was celebrated once is remembered for good and never comes again, on this phone or the next. */
    fun check(g: Game.Status) { val now = Hub.now; var more = false
        val lv = Hub.mark("seen.level"); if (lv == Int.MIN_VALUE) Hub.mark("seen.level", g.level) else if (g.level > lv) { Hub.mark("seen.level", g.level); more = true; add(Moment("crown", "Level ${g.level}", "You are a ${levelName(g.level)} now. ${f0((g.span - g.into).toFloat())} XP to the next level.")) }
        val had = Hub.marks("seen.badges"); val fresh = g.fresh(had); if (had == null || fresh.isNotEmpty()) { more = true; Hub.marks("seen.badges", (had ?: emptySet()) + g.badges.filter { it.got }.map { it.id }) }
        if (fresh.size == 1) fresh[0].let { add(Moment(it.icon, it.title, "New badge: ${it.text.replaceFirstChar { c -> c.lowercase() }}.")) }
        else if (fresh.size > 1) add(Moment("medal", "${fresh.size} new badges", fresh.map { it.title }.let { l -> l.dropLast(1).joinToString(", ") + " and " + l.last() } + "."))
        val day = g.days[now]; val q = Hub.mark("seen.quests"); val all3 = day != null && day.done.size == 3 && day.done.all { it }
        if (q == Int.MIN_VALUE) Hub.mark("seen.quests", if (all3) now else now - 1)
        else if (all3 && q != now) { Hub.mark("seen.quests", now); more = true; add(Moment("gift", "All three quests done", "The daily chest is yours: +${Game.QUEST_XP * 3 + Game.CHEST_XP} XP from today's quests.")) }
        val pl = Hub.planned(now); val pm = Hub.mark("seen.plan")
        if (pl.size >= 2 && pl.all { it.done(Hub.value(now, it)) } && pm != now) { Hub.mark("seen.plan", now); more = true; add(Moment("check", "Plan complete", "Everything on today's plan, done. +20 XP for the whole plan.")) }
        val won = Hub.wins; val seenWins = Hub.marks("seen.wins"); val new = if (seenWins == null) emptySet() else won - seenWins
        if (seenWins == null || new.isNotEmpty()) { Hub.marks("seen.wins", (seenWins ?: emptySet()) + won); new.forEach { id -> val c = Comps.all.firstOrNull { it.id == id }; add(Moment("trophy", "You won!", if (c != null) "First place in \u201c${c.name}\u201d. Well played." else "First place. Well played.")) } }
        if (more) Hub.touchMe()
    }
}

private val COLORS = listOf(0xFFC6F24E, 0xFF4FCBE0, 0xFFFFB93D, 0xFF7BA8FF, 0xFFC79BFF, 0xFFFF8A6B).map { Color(it) }
private class Bit(val x: Float, val vx: Float, val vy: Float, val spin: Float, val c: Color, val w: Float, val h: Float, val star: Boolean)

@Composable
fun BoxScope.Party() {
    val g = Hub.game()
    LaunchedEffect(g, Hub.wins, Hub.now) { Fanfare.check(g) }
    val m = Fanfare.queue.firstOrNull() ?: return; val p = pal; val buzz = rememberBuzz()
    val t = remember(m) { Animatable(0f) }; val pop = remember(m) { Animatable(0f) }
    val bits = remember(m) { val r = java.util.Random(m.title.hashCode().toLong()); List(90) { Bit(r.nextFloat(), (r.nextFloat() - .5f) * .5f, -(.7f + r.nextFloat() * .9f), (r.nextFloat() - .5f) * 900f, COLORS[r.nextInt(COLORS.size)], 6f + r.nextFloat() * 6f, 9f + r.nextFloat() * 8f, r.nextInt(6) == 0) } }
    LaunchedEffect(m) { buzz.confirm(); launch { pop.animateTo(1f, bouncy()) }; t.animateTo(1f, tween(2800, easing = LinearEasing)) }
    fun done() { Fanfare.queue.remove(m) }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(p.scrim, alpha = (pop.value * 1.2f).coerceIn(0f, 1f) * .8f) }.pointerInput(m) { detectTapGestures { done() } }) {
        // Confetti: thrown up from the bottom, falling back with a little drift and spin. Drawn, not composed, so it costs one layer per frame.
        Spacer(Modifier.fillMaxSize().drawBehind { val k = t.value; if (k >= 1f) return@drawBehind; val gy = 2.2f
            for (b in bits) { val s = k * 1.6f; val x = size.width * (b.x + b.vx * s); val y = size.height * (1.02f + b.vy * s + gy * s * s * .5f); if (y > size.height * 1.05f && k > .3f) continue
                val a = (1f - ((k - .7f) / .3f).coerceIn(0f, 1f))
                rotate(b.spin * k, Offset(x, y)) { if (b.star) starShape(b.c.copy(alpha = a), Offset(x, y), b.h * 1.6f * density) else drawRect(b.c, Offset(x - b.w * density / 2, y - b.h * density / 2), Size(b.w * density, b.h * density), alpha = a) } } })
        Column(Modifier.align(Alignment.Center).padding(28.dp).widthIn(max = 380.dp).fillMaxWidth().graphicsLayer { val s = .7f + .3f * pop.value; scaleX = s; scaleY = s; alpha = pop.value.coerceIn(0f, 1f) }.clip(R24).background(p.card).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(96.dp).drawBehind { val k = pop.value; for (i in 0..11) { val a = i * PI.toFloat() / 6 + t.value * 2f; val r1 = size.minDimension * .42f; val r2 = size.minDimension * (.5f + .08f * sin(t.value * 12f + i)); drawLine(p.accent.copy(alpha = .5f * k), Offset(center.x + r1 * cos(a), center.y + r1 * sin(a)), Offset(center.x + r2 * cos(a), center.y + r2 * sin(a)), 3.dp.toPx()) }; drawCircle(p.accent, size.minDimension * .38f * k.coerceAtMost(1.1f)) }, Alignment.Center) { Ico(m.icon, 40.dp, p.accentInk, w = 2.2f) }
            T(m.title, 24, 750, m = Modifier.padding(top = 16.dp), align = TextAlign.Center); T(m.text, 15, 400, p.ink2, Modifier.padding(top = 6.dp), TextAlign.Center)
            Spacer(Modifier.height(20.dp)); Btn(if (Fanfare.queue.size > 1) "Next" else "Nice", Modifier.fillMaxWidth()) { done() }
        }
    }
}
