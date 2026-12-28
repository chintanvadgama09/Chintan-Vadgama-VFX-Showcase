package cvapps.startrack.cycle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Moves
import cvapps.startrack.data.Train
import cvapps.startrack.ui.Btn
import cvapps.startrack.ui.Card
import cvapps.startrack.ui.ExRow
import cvapps.startrack.ui.Ico
import cvapps.startrack.ui.Nav
import cvapps.startrack.ui.Page
import cvapps.startrack.ui.T
import cvapps.startrack.ui.pal
import cvapps.startrack.ui.startWorkout

private val Lesson.tone: Tone @Composable get() = when (this) { Lesson.Cramps -> hue.period; Lesson.Bump -> hue.early; Lesson.After -> hue.early; Lesson.Change -> hue.late }
/** How long it takes this body, for the tile that leads to it. */
internal fun Lesson.mins() = Train.mins(make(Train.fit(1)))
@Composable
internal fun door(l: Lesson, title: String = l.title): Door { val m = remember(l, Hub.profile, Her.carry?.week) { l.mins() }; return Door("calm", title, "$m min, " + when (l) { Lesson.Cramps -> "slow, lying down"; Lesson.Bump -> "calm and upright"; Lesson.After -> "soft and slow"; Lesson.Change -> "legs and breath" }, l.tone) { At.Class(l) } }

/** A class: what it is good for, every pose in it, and the button that starts it. */
@Composable
internal fun LessonPage(l: Lesson) { val p = pal; val s = remember(l, Hub.profile, Her.carry?.week) { l.make(Train.fit(1)) }; val live = Train.live; val mins = Train.mins(s); val tone = l.tone
    Leaf(l.title, foot = { Btn(if (live == null) "Start, $mins min" else "Go on with \u201c${live.session.name}\u201d", Modifier.fillMaxWidth(), "play", tone.c, tone.ink) { startWorkout(s) } }) {
        item("top") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp), tone.soft) { Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(46.dp).background(p.card, CircleShape), Alignment.Center) { Ico(l.icon, 23.dp, tone.text, w = 2f) }; Column(Modifier.weight(1f)) { T("$mins minutes", 22, 750); T(l.sub, 14, 500, p.ink2) } }
            T(l.text, 16, 450, m = Modifier.padding(top = 12.dp), lh = 1.45f) } }
        item("care") { Card(Modifier.fillMaxWidth(), PaddingValues(18.dp)) { Cap("shield", "Before you start", tone); T(l.care, 15, 400, p.ink2, Modifier.padding(top = 6.dp), lh = 1.42f) } }
        item("poses") { Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 18.dp, vertical = 12.dp)) { T("${s.items.size} poses, a voice leads you", 16, 650, m = Modifier.padding(bottom = 4.dp)); s.items.forEach { i -> val e = Moves.of(i.ex)!!; ExRow(e, "${e.aka}, ${e.say(i.sets, i.reps)}", lines = 2, onClick = { Nav.open(Page.Exercise(e.id)) }) } } }
        item("fine") { Fine("In your diary it stands as \u201c${l.diary}\u201d, and nothing there says what it was for.") } } }
