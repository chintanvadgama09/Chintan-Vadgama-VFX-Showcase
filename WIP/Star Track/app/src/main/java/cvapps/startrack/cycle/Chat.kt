package cvapps.startrack.cycle

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// The assistant: questions in her own words, answers from the library and from her calendar. Nothing of it is kept or sent.

/** One thing that was said. Without a [reply] she said it. */
@Immutable internal class Said(val text: String, val reply: Reply? = null)

/** Where an answer leads, with the words on its button. */
internal fun lead(door: String): Pair<String, () -> At>? = when (door) { "log" -> "Write down today" to { At.Day(Hub.now) }; "calendar" -> "Open the calendar" to { At.Month() }; "bump" -> "Week by week" to { At.Weeks() }; "phases" -> "The four phases" to { At.Phases() }; "fertile" -> "Your fertile days" to { At.Fertile() }; "history" -> "Your past cycles" to { At.Past() }; "patterns" -> "Symptoms and moods" to { At.Signs() }; "report" -> "Report for your doctor" to { At.Report() }
    else -> if (door.startsWith("week:")) "Open this week" to { At.Weeks(door.drop(5).toIntOrNull()) } else null }

/** Speaking instead of typing. The phone's own service listens, the app only gets the words. */
@Composable
private fun rememberEar(onHeard: (List<String>) -> Unit): () -> Unit { val got by rememberUpdatedState(onHeard)
    val go = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> val l = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS); if (r.resultCode == Activity.RESULT_OK && !l.isNullOrEmpty()) got(l) }
    return remember(go) { { try { go.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN").putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask your question").putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)) } catch (e: ActivityNotFoundException) { Say.it("This phone has no voice input. Try the microphone on your keyboard") } } } }

@Composable
internal fun ChatPage(at: At.Chat) { val p = pal; val h = hue; val book = rememberBook(); val ask = Shelf.ask; val me = Her.me; val buzz = rememberBuzz(); val scope = rememberCoroutineScope(); val st = rememberLazyListState(); val said = at.said; var text by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    fun send(s: String) { val q = s.trim().take(400); val a = ask ?: return; if (q.isEmpty() || busy) return; text = ""; busy = true; said += Said(q)
        // The answer is there at once. A short pause lets the eye follow.
        scope.launch { val r = withContext(Dispatchers.Default) { runCatching { a.answer(q, me, at.last) }.getOrElse { Reply("none", "I did not get that. Please try it in other words.", chips = a.start(me)) } }; delay(450); said += Said(r.text, r); if (r.topic != null) at.last = r.topic; busy = false } }
    val hear = rememberEar { l -> val a = ask; send(if (a == null) l.first() else l.maxBy { x -> a.find(x).firstOrNull()?.second ?: 0f }) }
    LaunchedEffect(ask != null) { if (ask == null || at.begun) return@LaunchedEffect; at.begun = true; if (at.about != null) at.last = at.about; if (at.ask != null) send(at.ask) else if (at.speak) hear() }
    // The question stays in view, with its answer below it.
    LaunchedEffect(said.size) { if (said.isNotEmpty()) st.animateScrollToItem(said.indexOfLast { it.reply == null }.coerceAtLeast(0) + 1) }
    val chips = said.lastOrNull()?.reply?.chips ?: if (said.isEmpty() && ask != null) at.about?.let { t -> listOfNotNull("What helps?".takeIf { t.helps.isNotEmpty() }, "When should I see a doctor?".takeIf { t.doctor.isNotEmpty() }) + t.near.mapNotNull { book[it] }.filter { me.adult || !it.adult }.take(2).map { it.title } } ?: ask.start(me) else emptyList()
    Leaf("Assistant", { if (said.isNotEmpty()) IcoBtn("trash", "Clear the conversation") { buzz.tick(); said.clear(); at.last = null } }, st, 10.dp, {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Field(text, { text = it }, if (at.last != null) "Ask more, or something else" else "Your question", Modifier.weight(1f), fill = p.card, action = ImeAction.Search) { send(text) }
            if (text.isBlank()) IcoBtn("mic", "Speak", size = 52.dp, fill = p.card) { hear() } else IcoBtn("send", "Send", size = 52.dp, fill = h.late.c, ink = h.late.ink, solid = true) { buzz.key(); send(text) } } }) {
        item("hello") { Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) { val t = at.about; T(if (t != null) t.title else if (Hub.profile.name.isBlank()) "What is on your mind?" else "What is on your mind, ${Hub.profile.name.trim().substringBefore(' ')}?", 24, 750, lh = 1.2f); T(if (t != null) "What would you like to know about it?" else "I know the library of this app, and your calendar. Ask as you would ask a friend.", 15, 400, p.ink2, Modifier.padding(top = 4.dp))
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { Ico("lock", 15.dp, p.ink2, Modifier.padding(top = 2.dp), 2.2f); T("Answered on your phone. Nothing you type is sent or kept. The microphone is your phone\u2019s own voice input, which may use the internet. I am a program and no doctor.", 13, 400, p.ink2, Modifier.weight(1f)) } } }
        said.forEachIndexed { i, x -> item(i) { if (x.reply == null) Mine(x.text) else Answer(x.reply, i == said.lastIndex) } }
        if (busy) item("busy") { Dots() }
        if (!busy && chips.isNotEmpty()) item("chips") { FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { chips.distinct().forEach { c -> Offer(c) { buzz.tick(); send(c) } } } }
        // Room below, so that the last question can move up to the top.
        if (said.size > 1) item("room") { Spacer(Modifier.fillParentMaxHeight(.35f)) } } }

@Composable private fun Mine(s: String) = Row(Modifier.fillMaxWidth().padding(start = 48.dp, top = 8.dp), Arrangement.End) { T(s, 16, 500, pal.bg, Modifier.clip(RoundedCornerShape(22.dp, 22.dp, 6.dp, 22.dp)).background(pal.ink).padding(horizontal = 16.dp, vertical = 11.dp), lh = 1.4f) }

@Composable
private fun Answer(r: Reply, last: Boolean) { val p = pal; val h = hue; val e = if (last) rememberEnter(r, 420) else null; val t = r.topic; val urgent = r.level >= 3; val from = t?.from?.mapNotNull { Shelf.book.sources[it]?.name?.substringBefore(':') }?.distinct()?.take(3) ?: emptyList(); val rise = if (e == null) Modifier else Modifier.graphics(e)
    Column(rise.fillMaxWidth().padding(end = 12.dp).clip(RoundedCornerShape(24.dp, 24.dp, 24.dp, 6.dp)).background(p.card).then(if (urgent) Modifier.background(p.warn.copy(alpha = .15f)) else Modifier).padding(16.dp).semantics { if (last) liveRegion = LiveRegionMode.Polite }) {
        if (r.level >= 2) Row(Modifier.padding(bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ico("warn", 18.dp, p.warnText, w = 2.2f); T(if (urgent) "Please act now" else "Worth an appointment", 14, 700, p.warnText) }
        T(r.text, 16, 450, lh = 1.5f)
        when (r.part) { Part.Helps -> t?.helps?.forEach { Point(it, h.early, "check") }; Part.Doctor -> t?.doctor?.forEach { Point(it, null) }; else -> {} }
        if (r.calls.isNotEmpty()) FlowRow(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { r.calls.forEach { (n, x) -> Call(n, x) } }
        val door = r.door?.let { lead(it) }; if (t != null || door != null) FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { if (door != null) SoftFill(door.first) { go(door.second()) }; if (t != null) SoftFill(if (r.part == Part.None) "About it" else "Read the page") { open(t.id) } }
        if (from.isNotEmpty() && r.part != Part.None) T("Based on ${from.joinToString(", ")}", 12, 450, p.ink3, Modifier.padding(top = 10.dp)) } }
private fun Modifier.graphics(e: Animatable<Float, *>) = graphicsLayer { alpha = e.value; translationY = (1 - e.value) * 14.dp.toPx() }

@Composable
private fun Dots() { val p = pal; val t = rememberInfiniteTransition(); val a by t.animateFloat(0f, 3f, infiniteRepeatable(tween(900, easing = LinearEasing)))
    Spacer(Modifier.size(64.dp, 40.dp).clip(CircleShape).background(p.card).semanticsLabel("Looking it up").drawBehind { for (i in 0..2) { val x = (a - i + 3) % 3; drawCircle(p.ink2, (if (x < 1) 3f + 1.6f * (1 - x) else 3f).dp.toPx(), Offset(center.x + (i - 1) * 12.dp.toPx(), center.y), alpha = if (x < 1) 1f else .5f) } }) }

/** A question to tap. A long one goes on in a second line. */
@Composable
private fun Offer(text: String, onClick: () -> Unit) = Box(Modifier.tap(text, onClick = onClick).clip(RoundedCornerShape(20.dp)).background(hue.late.soft).heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 8.dp), Alignment.Center) { T(text, 14, 550) }
