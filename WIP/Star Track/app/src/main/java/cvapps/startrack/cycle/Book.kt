package cvapps.startrack.cycle

import androidx.compose.runtime.Immutable

// The health library: one text file that the pages and the assistant both read from. No Android in here.
//
//   = id | icon | title | what it is about        a chapter
//   # id | title | 18                             a topic, 18 when it is only for adults
//   ? how people ask for it | another way         questions, for the assistant and the search
//   k words that belong to it
//   text                                          the first paragraph is the short answer
//   * text                                        a point in a list
//   + text                                        something that helps
//   ! text                                        when to see a doctor
//   > id, id                                      goes with
//   @ id, id                                      where it comes from
//   w 12 | like a plum | the baby | you | a tip   a week of a pregnancy
//   t phase | icon | title | text | topic         something for today
//   s id | name | address                         a source

@Immutable class Chapter(val id: String, val icon: String, val title: String, val sub: String)
@Immutable class Source(val id: String, val name: String, val url: String)
@Immutable class Topic(val id: String, val title: String, val adult: Boolean, val chapter: String, val asks: List<String>, val words: String, val text: List<String>, val points: List<String>, val helps: List<String>, val doctor: List<String>, val near: List<String>, val from: List<String>) {
    /** One or two sentences that answer it. */
    val short get() = text.firstOrNull() ?: ""
}
@Immutable class Week(val n: Int, val like: String, val baby: String, val you: String, val tip: String)
@Immutable class Tip(val on: String, val icon: String, val title: String, val text: String, val topic: String)

class Book(val chapters: List<Chapter>, val topics: List<Topic>, val weeks: List<Week>, val tips: List<Tip>, val sources: Map<String, Source>) {
    private val byId = topics.associateBy { it.id }
    operator fun get(id: String): Topic? = byId[id]
    /** The topics of a chapter that somebody of this age sees. */
    fun of(chapter: String, adult: Boolean) = topics.filter { it.chapter == chapter && (adult || !it.adult) }
    /** The week of a pregnancy, the nearest one that is written about. */
    fun week(n: Int): Week? = weeks.firstOrNull { it.n == n.coerceIn(weeks.firstOrNull()?.n ?: 0, weeks.lastOrNull()?.n ?: 0) }
    /** What to suggest on a day: goes round all that fit. */
    /** What fits [on]. Under eighteen there is no hint about a subject for adults, and none about checking the breasts: that begins around twenty. */
    fun tips(on: String, adult: Boolean = true): List<Tip> = tips.filter { it.on == on && (adult || it.topic != "breastcheck" && this[it.topic]?.adult != true) }
    fun tip(on: String, day: Int, adult: Boolean = true): Tip? = tips(on, adult).let { if (it.isEmpty()) null else it[Math.floorMod(day, it.size)] }

    companion object {
        val EMPTY = Book(emptyList(), emptyList(), emptyList(), emptyList(), emptyMap())
        fun read(lines: Sequence<String>): Book { val chapters = ArrayList<Chapter>(); val topics = ArrayList<Topic>(); val weeks = ArrayList<Week>(); val tips = ArrayList<Tip>(); val sources = LinkedHashMap<String, Source>(); var now: Draft? = null
            fun close() { now?.let { topics += it.done(chapters.last().id) }; now = null }
            for (raw in lines) { val line = raw.trim(); if (line.isEmpty() || line.startsWith("//")) continue; val rest = line.drop(1).trim(); val mark = if (line.length > 1 && line[1] == ' ') line[0] else ' '
                when (mark) { '=' -> { close(); cut(rest).let { chapters += Chapter(it[0], it[1], it[2], it[3]) } }; '#' -> { close(); cut(rest).let { now = Draft(it[0], it[1], it.getOrNull(2) == "18") } }; 'w' -> { close(); cut(rest).let { weeks += Week(it[0].toInt(), it[1], it[2], it[3], it[4]) } }; 't' -> { close(); cut(rest).let { tips += Tip(it[0], it[1], it[2], it[3], it[4]) } }; 's' -> { close(); cut(rest).let { sources[it[0]] = Source(it[0], it[1], it[2]) } }
                    '?' -> now!!.asks += cut(rest); 'k' -> now!!.words = rest; '*' -> now!!.points += rest; '+' -> now!!.helps += rest; '!' -> now!!.doctor += rest; '>' -> now!!.near += rest.split(',').map { it.trim() }; '@' -> now!!.from += rest.split(',').map { it.trim() }; else -> now!!.text += line } }
            close(); return Book(chapters, topics, weeks.sortedBy { it.n }, tips, sources) }
        private fun cut(s: String) = s.split('|').map { it.trim() }
        private class Draft(val id: String, val title: String, val adult: Boolean) { val asks = ArrayList<String>(); var words = ""; val text = ArrayList<String>(); val points = ArrayList<String>(); val helps = ArrayList<String>(); val doctor = ArrayList<String>(); val near = ArrayList<String>(); val from = ArrayList<String>()
            fun done(chapter: String) = Topic(id, title, adult, chapter, asks, words, text, points, helps, doctor, near, from) }
    }
}
