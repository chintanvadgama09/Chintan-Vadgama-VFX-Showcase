package cvapps.startrack.cycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Every page of the section. [key] tells two of a kind apart. One that is not [full] comes up from below. */
sealed class At(val key: String, val full: Boolean = true) {
    /** The first questions, for a new use of the section too. */
    class Start(val way: Way? = null) : At("start")
    /** The calendar, on a day, or to tick the days of a period. */
    class Month(val day: Int? = null, val tick: Boolean = false) : At("month")
    /** Writing down a day. */
    class Day(val day: Int) : At("day")
    class Past : At("past")
    class Edit(val period: Period) : At("edit", false)
    class Signs(val mood: Boolean = false) : At("signs")
    class Sign(val code: String) : At("sign:$code", false)
    class Phases(val phase: Phase? = null) : At("phases")
    class Fertile : At("fertile")
    // a pregnancy and after it
    class Weeks(val week: Int? = null) : At("weeks")
    class Checks : At("checks")
    class Visits : At("visits")
    class OneVisit(val visit: Visit?) : At("visit", false)
    class Kicks : At("kicks")
    class Waves : At("waves")
    class Bag : At("bag")
    class Weight : At("weight")
    class Born : At("born", false)
    class Ended : At("ended", false)
    class After : At("after")
    class Change : At("change")
    /** A circle to breathe or to squeeze along with. */
    class Pace(val kind: cvapps.startrack.cycle.Pace) : At("pace:${kind.name}")
    class Class(val lesson: Lesson) : At("class:${lesson.name}")
    // notes and records
    class Journal(val records: Boolean = false) : At("journal")
    class OneRecord(val record: Record?, val kind: Kind? = null) : At("record", false)
    class Tablets : At("tablets")
    class OneTablet(val tablet: Tablet?) : At("tablet", false)
    // the library
    class Library : At("library")
    class Topic(val id: String) : At("topic:$id")
    /** The conversation lives as long as its page: it is written nowhere. [about] is the subject it begins with. */
    class Chat(val ask: String? = null, val speak: Boolean = false, val about: cvapps.startrack.cycle.Topic? = null) : At("chat") { internal val said = androidx.compose.runtime.mutableStateListOf<Said>(); internal var last: cvapps.startrack.cycle.Topic? by mutableStateOf(null); internal var begun = false }
    // everything else
    class Report : At("report")
    class More : At("more")
    class About : At("about")
    class Cloud : At("cloud", false)
    class Ringer(val ring: Ring) : At("ring:${ring.code}", false)
    class Erase : At("erase", false)
}

@Composable
fun HerPage(at: At) = Locked(at.full) {
    when (at) { is At.Start -> StartPage(at.way); is At.Month -> MonthPage(at.day, at.tick); is At.Day -> DayPage(at.day); is At.Past -> PastPage(); is At.Edit -> EditSheet(at.period); is At.Signs -> SignsPage(at.mood); is At.Sign -> SignSheet(at.code); is At.Phases -> PhasesPage(at.phase); is At.Fertile -> FertilePage()
        is At.Weeks -> WeeksPage(at.week); is At.Checks -> ChecksPage(); is At.Visits -> VisitsPage(); is At.OneVisit -> VisitSheet(at.visit); is At.Kicks -> KicksPage(); is At.Waves -> WavesPage(); is At.Bag -> BagPage(); is At.Weight -> WeightPage(); is At.Born -> BornSheet(); is At.Ended -> EndedSheet(); is At.After -> AfterPage(); is At.Change -> ChangePage(); is At.Pace -> PacePage(at.kind)
        is At.Class -> LessonPage(at.lesson); is At.Journal -> JournalPage(at.records); is At.OneRecord -> RecordSheet(at.record, at.kind); is At.Tablets -> TabletsPage(); is At.OneTablet -> TabletSheet(at.tablet)
        is At.Library -> LibraryPage(); is At.Topic -> TopicPage(at.id); is At.Chat -> ChatPage(at); is At.Report -> ReportPage(); is At.More -> MorePage(); is At.About -> AboutPage(); is At.Cloud -> CloudSheet(); is At.Ringer -> RingSheet(at.ring); is At.Erase -> EraseSheet() }
}
