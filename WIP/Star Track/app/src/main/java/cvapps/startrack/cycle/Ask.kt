package cvapps.startrack.cycle

import androidx.compose.runtime.Immutable
import cvapps.startrack.data.date
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// The health assistant. It reads a question, finds the page of the library that answers it, and adds what the person wrote down.
// It never makes anything up: what it says is either in the library or counted from the calendar. Danger comes before everything else.

/** What is known about the person who asks. */
class Me(val s: Story, val p: Patterns, val age: Int, val name: String = "", val bump: Bump? = null, /** Days since a birth. */ val since: Int? = null, /** BMI before the pregnancy, or now. */ val bmi: Float? = null) { val adult get() = age >= 18; val now get() = s.now; val pregnant get() = bump?.going == true }

/** Which part of a page an answer shows. */
enum class Part { Short, Helps, Doctor, More, None }

/** An answer. [id] says how it was found. [level] 2 is "see a doctor", 3 is "now". [calls] are numbers to tap. */
@Immutable class Reply(val id: String, val text: String, val topic: Topic? = null, val part: Part = Part.None, val chips: List<String> = emptyList(), val level: Int = 0, val calls: List<Pair<String, String>> = emptyList(), /** A page of the section that fits. */ val door: String? = null)

class Ask(private val book: Book, /** How much counts: a question like it, words that belong to it, its text, its title. */ private val mix: FloatArray = floatArrayOf(.71f, .13f, .06f, .1f)) {
    // ── words ──
    private class Entry(val t: Topic, val asks: List<Set<String>>, val words: Set<String>, val title: Set<String>, val body: Set<String>)
    // The page for young people is only shown on purpose, never found.
    private val entries = book.topics.filter { it.id != "young" }.map { t -> Entry(t, (t.asks + t.title).map { set(it) }.filter { it.isNotEmpty() }, set(t.words) + set(t.title), set(t.title).filter { it !in SMALL }.toSet(), set((t.text + t.points + t.helps + t.doctor).joinToString(" "))) }
    private val idf: Map<String, Float> = HashMap<String, Int>().also { n -> entries.forEach { e -> (e.words + e.asks.flatten() + e.body).toSet().forEach { n[it] = (n[it] ?: 0) + 1 } } }.mapValues { ln(1f + entries.size / it.value.toFloat()) }
    private val known: List<String> = (idf.keys + SAME.keys + SAME.values.flatMap { it.split(' ') }).filter { it.length >= 4 }.distinct()
    /** Questions that are written in the library word for word. */
    private val exact: Map<String, Topic> = HashMap<String, Topic>().also { m -> book.topics.forEach { t -> t.asks.forEach { m.putIfAbsent(flat(it), t) } }; book.topics.forEach { m[flat(it.title)] = it } }

    /** The words of a question as they are compared: small letters, one word for things that mean the same, no endings. */
    private fun set(s: String): Set<String> = LinkedHashSet<String>().also { out -> tokens(s).forEach { out += it } }
    private fun tokens(s: String): List<String> { val x = phrases(phrases(flat(s)).split(' ').filter { it.isNotEmpty() }.joinToString(" ") { if (it in STOP) it else SAME[it] ?: SAME[stem(it)] ?: ENDS.firstNotNullOfOrNull { e -> if (it.endsWith(e)) SAME[it.removeSuffix(e)] else null } ?: stem(it) }); val l = x.split(' ').filter { it.isNotEmpty() && it !in STOP }
        // "At 45" is an age, "45 days" is not.
        return l.mapIndexed { i, w -> val n = w.removeSuffix("s").toIntOrNull(); if (n == null || l.getOrNull(i + 1) in UNITS) w else if (n in 40..59) "forties" else if (n in 35..39) "thirties" else w } }
    private fun phrases(s: String): String { var x = " $s "; for ((a, b) in PHRASES) if (a in x) x = x.replace(a, b); return x.trim() }
    /** Words nobody knows are taken for the nearest known one, if it is only a slip of the finger away. In a short word that is a swapped, missing or doubled letter: "write" is not "white". */
    private fun mend(l: List<String>): List<String> = l.flatMap { w -> if (w in idf || w.length < 4 || w.any { it.isDigit() }) listOf(w) else { val far = if (w.length >= 8) 2 else 1; val best = known.filter { abs(it.length - w.length) <= far && (it[0] == w[0] || w.length > 5) && (w.length > 6 || it.length != w.length || it.toList().sorted() == w.toList().sorted()) }.map { it to slips(it, w, far) }.filter { it.second <= far }.minByOrNull { it.second }?.first; if (best == null) listOf(w) else (SAME[best] ?: best).split(' ') } }
    private fun weight(t: String) = if (t in SMALL) .35f else idf[t] ?: 3.2f

    /** The pages that fit a question, the best first, with how well from 0 to 1. */
    fun find(q: String): List<Pair<Topic, Float>> { val w = mend(tokens(q)).toSet(); if (w.isEmpty()) return emptyList(); val all = w.sumOf { weight(it).toDouble() }.toFloat()
        fun share(of: Set<String>, inside: Set<String>, whole: Float) = of.sumOf { if (it in inside) weight(it).toDouble() else 0.0 }.toFloat() / whole
        return entries.map { e -> val best = e.asks.maxOf { a -> 2 * share(a, w, all + a.sumOf { weight(it).toDouble() }.toFloat()) }; val title = if (e.title.isEmpty()) 0f else share(e.title, w, e.title.sumOf { weight(it).toDouble() }.toFloat())
            e.t to best * mix[0] + share(w, e.words, all) * mix[1] + share(w, e.body, all) * mix[2] + title * mix[3] }.filter { it.second > .1f }.sortedByDescending { it.second } }
    /** The same for the search field: every word that was begun counts, and only pages for this age. */
    fun search(q: String, adult: Boolean): List<Topic> { val a = flat(q); if (a.isEmpty()) return emptyList(); val begun = book.topics.filter { t -> a.split(' ').all { w -> flat(t.title).split(' ').any { it.startsWith(w) } || t.words.split(' ').any { it.startsWith(w) } } }
        return (begun + find(q).filter { it.second > .3f }.map { it.first }).distinct().filter { adult || !it.adult }.take(30) }

    // ── answering ──
    /** Answers a question. [last] is the page the talk was about before. */
    fun answer(q: String, me: Me, last: Topic? = null): Reply { val f = flat(q); if (f.isEmpty()) return Reply("empty", "Type your question, or tap one of these.", chips = start(me))
        val w = mend(tokens(q)).toSet(); val x = " $f "
        return danger(x, w, me) ?: talk(f, me) ?: follow(x, w, last, me) ?: own(x, w, me) ?: exact[f]?.let { page(it, me) } ?: look(q, w, me) }

    private fun page(t: Topic, me: Me, sure: Boolean = true, others: List<Topic> = emptyList()): Reply { if (t.adult && !me.adult) return book["young"]!!.let { Reply("topic:young", it.short, it, Part.Short, listOfNotNull(book["numbers"]?.title), calls = listOf(CHILD)) }
        val near = (others.filter { me.adult || !it.adult } + t.near.mapNotNull { book[it] }.filter { fits(it, t, me) }).distinct().filter { it != t }.take(3).map { it.title }
        return Reply("topic:${t.id}", (if (sure) "" else "I think this is what you mean. ") + t.short, t, Part.Short, listOfNotNull("What helps?".takeIf { t.helps.isNotEmpty() }, "When should I see a doctor?".takeIf { t.doctor.isNotEmpty() }) + near) }

    /** Whether [x] is worth offering after [t]: nothing for adults to a girl, and no pages about a pregnancy or a baby to somebody who neither has nor plans nor asked about one. */
    private fun fits(x: Topic, t: Topic, me: Me) = (me.adult || !x.adult) && (x.chapter !in BABY || t.chapter in BABY || t.chapter == "fertility" || concerned(me))
    private fun concerned(me: Me) = me.pregnant || me.s.setup.way == Way.Baby || me.s.setup.way == Way.After

    private fun look(q: String, w: Set<String>, me: Me): Reply { val baby = concerned(me) || w.any { it.startsWith("pregnan") || it in BABIES }
        // "Back pain" means something else to somebody who is not pregnant. A page that nothing else comes near is still found.
        val l = find(q).let { l -> if (baby) l else l.sortedByDescending { (t, v) -> if (t.chapter in BABY) v * .7f else v } }; val best = l.firstOrNull(); val real = w.filter { it !in SMALL && it.toIntOrNull() == null }
        if (best != null && real.any { it in idf }) { val (t, v) = best; val next = l.drop(1).filter { it.second > v * .8f && (baby || fits(it.first, t, me)) }.map { it.first }.take(2); if (v >= .5f) return page(t, me, others = next); if (v >= .3f) return page(t, me, sure = false, others = next) }
        // A key word of one or two pages only, such as the name of a medicine.
        if (real.isNotEmpty() && real.count { it !in idf } <= 1) { val rare = real.filter { x -> x.length > 3 && entries.count { x in it.words } in 1..2 }; if (rare.isNotEmpty()) entries.filter { e -> rare.all { it in e.words } }.maxByOrNull { e -> l.firstOrNull { it.first == e.t }?.second ?: 0f }?.let { return page(it.t, me, sure = false) } }
        val maybe = l.filter { it.second > .18f && (me.adult || !it.first.adult) }.take(3).map { it.first.title }
        return Reply("none", "I don't know that one, and I would rather say so than guess. " + (if (maybe.isEmpty()) "Try it in other words, or ask me about periods, symptoms, moods, ${if (me.adult) "fertility, pregnancy or the menopause" else "sport, food or sleep"}." else "Is it one of these?") + " If something worries you, ask a doctor. On 104 somebody answers by phone in many states.", chips = maybe.ifEmpty { start(me) }) }

    /** What to begin with, depending on what the section is used for. */
    fun start(me: Me): List<String> = when { me.pregnant -> listOf("How is my baby this week?", "What should I eat?", "What should I leave out?", "Which signs are dangerous?", "Can I exercise?"); me.s.setup.way == Way.After -> listOf("When will my period come back?", "I feel low since the birth", "Pelvic floor", "What should I eat while breastfeeding?"); me.s.setup.way == Way.Change -> listOf("What helps against hot flushes?", "How do periods change?", "What does hormone therapy do?", "Strong bones"); me.s.setup.way == Way.Baby && me.adult -> listOf("When am I fertile?", "How to get pregnant faster", "Ovulation tests", "Before you get pregnant")
        else -> listOf("When is my next period?", "Which phase am I in?", "What helps with cramps?", "Is my cycle normal?", "Why am I so tired before my period?", "Is white discharge normal?") }

    private fun follow(x: String, w: Set<String>, last: Topic?, me: Me): Reply? { val t = last ?: return null; if (" today " in x || w.count { it !in SMALL } > 3) return null
        // Another subject in the question: then it is a new one.
        val own = entries.firstOrNull { it.t == t }?.words ?: emptySet(); if (w.any { it !in SMALL && it in idf && it !in own && it !in setOf("doctor", "help", "dangerous", "worry", "serious") }) return null; fun ask(vararg s: String) = s.any { " $it" in x }
        val rest = t.near.mapNotNull { book[it] }.filter { fits(it, t, me) }.take(3).map { it.title }
        return when { ask("see a doctor", "when doctor", "go to a doctor", "is it dangerous", "is this dangerous", "is that dangerous", "should i worry", "is it serious", "is this serious", "worry about") && t.doctor.isNotEmpty() -> Reply("follow:doctor", "See a doctor if this is you:", t, Part.Doctor, listOf("What helps?").filter { t.helps.isNotEmpty() } + rest)
            ask("what helps", "what can i do", "what should i do", "how to treat", "how can i treat", "what to do", "remedy", "remedies", "treatment", "how to stop", "how do i stop", "kya karu", "shu karu", "upay") && t.helps.isNotEmpty() -> Reply("follow:helps", "This helps many people:", t, Part.Helps, listOf("When should I see a doctor?").filter { t.doctor.isNotEmpty() } + rest)
            ask("tell me more", "more", "explain", "why", "how come", "details", "go on", "aur batao") && w.count { it !in SMALL } <= 1 -> Reply("follow:more", t.text.drop(1).joinToString(" ").ifEmpty { "That is all I have on this." }, t, Part.More, rest)
            else -> null } }

    private fun talk(f: String, me: Me): Reply? { val hi = if (me.name.isBlank()) "Hello!" else "Hello ${me.name}!"
        return when { f in HELLO -> Reply("talk:hi", "$hi Ask me anything about your cycle, your body or how you feel. I work without internet, and I know what you wrote down here.", chips = start(me)); THANKS.any { f == it || f.startsWith("$it ") && f.length < it.length + 12 } -> Reply("talk:thanks", "You are welcome. Take good care of yourself.", chips = start(me).take(3))
            f in setOf("ok", "okay", "good", "great", "nice", "bye", "goodbye", "yes", "no", "hmm") -> Reply("talk:ok", "I am here whenever something comes to your mind.", chips = start(me).take(3)); f.startsWith("how are you") -> Reply("talk:how", "I am a program, so always the same. More important: how are you today? A check-in takes ten seconds.", door = "log"); else -> null } }

    // ── danger first ──
    private fun danger(x: String, w: Set<String>, me: Me): Reply? { fun any(vararg s: String) = s.any { " $it" in x }
        val pregnant = me.pregnant || "pregnant" in w; val bleed = "bleed" in w || "blood" in w || "spotting" in w; fun page(id: String) = book[id]?.takeIf { me.adult || !it.adult }
        return when {
            HARM.any { it in x } -> Reply("danger:harm", "I am glad that you say it. You matter, and you do not have to carry this alone. Please call now: Tele-MANAS on 14416, free, day and night, in your language. If you are in danger this minute, call 112, or go to somebody and tell them." + (if ("period" in w || me.p.flags.any { it.id == "pmdd" }) " If these thoughts come before each period and leave with it, that is PMDD. It is an illness, and it can be treated well." else ""), book["lowmood"], Part.None, listOf(book["lowmood"]!!.title, book["pmdd"]!!.title), 3, listOf(MANAS, SOS) + listOfNotNull(CHILD.takeIf { !me.adult }))
            VIOLENCE.any { it in x } -> Reply("danger:violence", "What happened to you is not your fault. You can get help now, day and night: 181 for women, 1098 if you are under 18, and 112 when you are in danger. A hospital has to treat you for free and right away, without a police report first. Some medicines, against an infection or an unwanted pregnancy, only work within the first three days, so please go soon.", null, Part.None, listOf(book["numbers"]!!.title), 3, listOf(WOMEN, CHILD, SOS))
            any("chest pain", "pain in my chest", "pain in chest", "can t breathe", "cannot breathe", "can not breathe", "heart attack", "unconscious", "seizure", "having fits") -> Reply("danger:now", "This cannot wait for an app. Call 112 or 108 now, or have somebody take you to the nearest hospital.", null, Part.None, emptyList(), 3, listOf(SOS, AMBULANCE))
            ("tampon" in w || "cup" in w) && ("fever" in w || "rash" in w || "faint" in w) && !any("rash from", "pad") -> Reply("danger:tss", "Take the tampon or cup out now. Fever, a rash, vomiting or dizziness while using one can be toxic shock. That is rare, but it needs a hospital at once.", book["tss"], Part.None, listOf(book["tss"]!!.title), 3, listOf(SOS, AMBULANCE))
            me.pregnant && bleed && !any("stop bleeding after", "nose", "gums", "when will") -> Reply("danger:bump", "Bleeding in pregnancy is often harmless, but it always has to be looked at on the same day. Call your doctor or hospital now. If it is a lot, or you have strong pain or feel faint, go at once.", book["bumpdanger"], Part.None, listOf(book["bumpdanger"]!!.title), 3, listOf(BUMP, AMBULANCE))
            "pregnant" in w && bleed && "implantation" !in w && me.adult && !me.pregnant && any("pain", "a lot", "heavy", "faint", "dizzy") -> Reply("danger:ectopic", "If you are pregnant or could be, bleeding together with pain, a lot of blood or feeling faint is an emergency. Go to a hospital now.", page("ectopic"), Part.None, listOfNotNull(page("ectopic")?.title, page("loss")?.title), 3, listOf(AMBULANCE, SOS))
            me.adult && ("baby" in w && ("move" in w || "kick" in w)) && any("not moving", "isn t moving", "less", "stopped", "no movement", "hasn t moved", "has not moved", "did not move", "didn t move", "not moved", "not feeling", "no kicks", "can t feel") -> Reply("danger:move", "Do not wait, also not until tomorrow. If your baby moves less or differently than usual, call your hospital now and let them listen to its heart. Most of the time all is well, and they are glad when you come.", book["movements"], Part.None, listOf(book["movements"]!!.title), 3, listOf(BUMP, AMBULANCE))
            me.adult && any("water broke", "waters broke", "water has broken", "water is leaking", "waters have broken", "leaking fluid", "leaking water") && (pregnant || "baby" in w || !any("bottle")) -> Reply("danger:water", "Call your hospital now and go there, also without contractions." + (if (me.pregnant && me.bump!!.week(me.now) < 37) " It is before week 37, so this is urgent." else "") + " Put in a pad, and look at the colour: green or brown water, or blood, means right away. Do not take a bath.", book["labour"], Part.None, listOf(book["labour"]!!.title), 3, listOf(BUMP, AMBULANCE))
            any("pad every hour", "pads every hour", "pad an hour", "pads an hour", "pad in an hour", "pad each hour", "pad every half hour", "pad in one hour", "pads in one hour") || bleed && any("every half hour", "won t stop bleeding", "doesn t stop bleeding", "and dizzy", "and faint", "feel faint", "fainted", "passed out", "soaking through") -> Reply("danger:heavy", "That is too much. If you soak a pad every hour for several hours, or feel faint, go to a hospital now and do not go alone.", book["heavy"], Part.None, listOf(book["heavy"]!!.title), 3, listOf(AMBULANCE, SOS))
            any("worst headache", "worst headache of my life") || "headache" in w && any("blurred", "blurry", "can t see", "seeing spots", "stiff neck") -> Reply("danger:head", (if (pregnant || (me.since ?: 99) < 42) "In pregnancy and in the weeks after a birth this can be pre-eclampsia. Go to a hospital now." else "A headache like that belongs in a hospital now, above all with trouble seeing, a stiff neck, weakness or a fever. If flickering comes before your usual migraine and goes within an hour, it is an aura. Tell your doctor about it."), book["headache"], Part.None, listOf(book["headache"]!!.title), 3, listOf(AMBULANCE, SOS))
            any("severe pain", "unbearable pain", "unbearable", "extreme pain", "sudden pain", "worst pain", "can t stand the pain") && ("pain" in w || "cramp" in w) && !any("period", "every month") -> Reply("danger:pain", "Sudden or unbearable pain in the belly has to be looked at today, above all with a fever, vomiting, feeling faint, or when your period is missing. Go to a hospital, or call 108.", book["ovpain"], Part.None, listOfNotNull(book["cramps"]!!.title, book["ovpain"]!!.title, page("ectopic")?.title), 3, listOf(AMBULANCE, SOS))
            else -> null } }

    // ── what the calendar knows ──
    private fun own(x: String, w: Set<String>, me: Me): Reply? { val s = me.s; val now = me.now; fun any(vararg q: String) = q.any { " $it" in x }
        val mine = any("my ", "i ", "me ", "am i", "mine ", "mera ", "meri ", "mujhe ", "maru ", "mane ", "mari ", "do i", "we "); val period = "period" in w; val after = me.since != null || "birth" in w || any("after birth", "after delivery", "after baby", "breastfeeding", "come back", "after stopping", "after pill")
        Regex("(?:week|weeks) (\\d{1,2})|(\\d{1,2})(?:st|nd|rd|th)? (?:week|weeks)").find(x)?.let { m -> val n = m.groupValues.drop(1).first { it.isNotEmpty() }.toInt(); if (n in 4..42 && !period && !any("late", "after birth", "after delivery", "old", "how many months", "scan at")) return if (!me.adult) page(book["young"]!!, me) else week(n, me) }
        if (me.pregnant) { val b = me.bump!!; val n = b.week(now)
            if (any("how far along", "how many weeks", "which week", "what week", "which month", "how many months", "which trimester", "what trimester") && !any("is a pregnancy", "are in a")) return Reply("own:along", "You are ${b.say(now)} pregnant. That is month ${b.month(now)} and the ${THIRD[b.third(now)]} trimester. The date is ${long(b.due)}: ${left(b.due - now)}.", chips = listOf("How is my baby this week?", book["duedate"]!!.title), door = "bump")
            if (any("due date", "when is my baby due", "when will my baby come", "when is the baby coming", "when is the birth", "delivery date")) return Reply("own:due", "Around ${long(b.due)}, ${left(b.due - now)}. Only 1 in 20 babies comes on the day. Everything between ${short(b.due - 21)} and ${short(b.due + 14)} is on time.", book["duedate"], Part.None, listOf(book["duedate"]!!.title, book["labour"]!!.title), door = "bump")
            if ("baby" in w && any("this week", "how is my baby", "how big", "baby now", "size of my baby", "how is the baby", "my baby doing", "baby growth", "baby today")) return week(n, me)
            if ("weight" in w && any("how much", "should i gain", "too much", "gaining", "gain")) me.bmi?.let { v -> val a = Grow.gain(v, b.twins); val r = Grow.gain(v, n, b.twins); return Reply("own:gain", "With your weight before the pregnancy, ${kg(a.start)} to ${kg(a.endInclusive)} kg in all are usual. By week $n that is about ${kg(r.start)} to ${kg(r.endInclusive)} kg.", book["weightbump"], Part.None, listOf(book["weightbump"]!!.title, book["eatbump"]!!.title), door = "bump") }
            if (any("next check", "next test", "next scan", "which check", "what tests", "which tests")) Check.ALL.filter { it.to >= n }.sortedBy { it.from }.take(3).let { l -> return Reply("own:checks", "Coming up: " + l.joinToString("; ") { "${it.title.replaceFirstChar { c -> c.lowercase() }} (week ${it.from} to ${it.to})" } + ". Your doctor may add or move some.", book["checks"], Part.None, listOf(book["checks"]!!.title), door = "bump") }
            if (period && any("next period", "my period", "when will i get")) return Reply("own:noperiod", "During a pregnancy there are no periods. Any bleeding now should be looked at by a doctor on the same day.", book["bumpdanger"], Part.None, listOf(book["bumpdanger"]!!.title, book["backperiod"]!!.title)) }
        if (any("what should i eat", "what to eat", "eat today") && !period && "phase" !in w && !me.pregnant && me.s.setup.way != Way.After) return page(book["food"]!!, me)
        if (any("eat", "food") && me.pregnant && w.none { it in setOf("avoid", "not", "papaya", "fish", "egg", "coffee", "tea", "pineapple", "leave", "safe") }) return page(book["eatbump"]!!, me)
        if (me.pregnant && any("leave out", "avoid")) return page(book["avoidbump"]!!, me); if (me.pregnant && any("dangerous", "danger sign")) return page(book["bumpdanger"]!!, me); if (me.pregnant && any("can i exercise", "can i do yoga", "can i work out", "can i dance", "can i lift")) return page(book["movebump"]!!, me)

        if (period && !after && !any("first period", "delay my", "postpone", "prepone", "stop my", "predict", "calculate", "blood look") && (any("next period", "next mc", "next date") || mine && any("when is", "when will", "when does", "when do", "when should", "kab ", "kyare ", "due", "expect", "how many days until", "days left", "how long until") && !any("see a doctor", "take", "weigh", "check", "stop", "end"))) return next(me)
        if (mine && period && any("last period", "previous period", "when was", "when did") && !any("late", "missed")) return s.last?.let { p -> val n = s.endOf(p) - p.start + 1; Reply("own:last", "Your last period began on ${long(p.start)}, ${ago(now - p.start)}" + (if (s.on != null) ", and goes on. Today is day ${now - p.start + 1}." else ", and lasted $n day${if (n == 1) "" else "s"}."), chips = listOf("When is my next period?", "Is my cycle normal?"), door = "calendar") } ?: unknown(me)
        if (any("am i late", "i am late", "i m late") && !me.pregnant && s.start != null) return late(me)
        if (mine && period && ("late" in w || any("not come", "didn t come", "hasn t come", "has not come", "did not come", "nahi aaya", "nathi avyu", "not coming", "not started")) && s.start != null && !me.pregnant && s.setup.way != Way.After) return late(me)
        if (any("which phase am i", "what phase am i", "my phase", "current phase", "phase today", "phase now", "phase am i", "which phase is", "phase i am")) return phase(me)
        if (any("cycle day", "day of my cycle", "day of the cycle am i", "which day am i", "what day am i", "day am i on")) return s.day?.let { d -> Reply("own:day", "Today is day $d of your cycle" + (s.phase?.let { ", in the ${it.label.lowercase()}." } ?: "."), s.phase?.let { book[it.topic] }, Part.None, listOfNotNull(s.phase?.let { book[it.topic]?.title }, "When is my next period?"), door = "calendar") } ?: unknown(me)
        if ((("ovulate" in w || "fertile" in w) && (mine || any("today", "now", "this month")) && any("when", "am i", "today", "now", "this month", "my fertile", "next") && !any("how do i know", "how to", "signs", "sign ", "track", "test", "find", "after ovulation", "symptoms", "how many days")) || ("pregnant" in w || "conceive" in w) && any("can i", "could i", "will i", "chance", "chances") && any("today", "now", "this week", "tonight", "yesterday", "tomorrow")) return if (!me.adult && ("pregnant" in w || "conceive" in w)) page(book["young"]!!, me) else fertile(me)
        if (mine && any("how long is my cycle", "how long are my cycles", "my cycle length", "average cycle", "my average", "is my cycle", "are my cycles", "is my period normal", "are my periods normal", "are my periods regular", "is my period regular", "my cycle normal", "my cycles normal")) return length(me)
        if (mine && any("symptoms do i", "my symptoms", "my pattern", "my patterns", "usually feel", "usually get", "do i usually", "signs do i") ) return patterns(me)
        if ("mood" in w && any("how is my mood", "how was my mood", "my mood this", "my mood lately", "mood pattern", "my moods", "how has my mood", "my mood been")) return mood(me)
        if (any("should i see a doctor", "is something wrong with me", "am i healthy", "do i need a doctor", "anything unusual", "am i normal", "am i ok")) return doctor(me)
        if (any("what should i do today", "tip for today", "any tips", "tip today", "advice for today", "what can i do today", "how should i train today", "workout today")) return today(me)
        return null }

    /** What to say when there is no cycle to count in: in a pregnancy, after a birth, after a long gap, or because nothing is written down yet. */
    private fun unknown(me: Me): Reply { val s = me.s; return when {
        me.pregnant -> Reply("own:rest", "During a pregnancy the cycle rests: there are no phases, no fertile days and no periods. You are ${me.bump!!.say(me.now)} pregnant.", chips = listOf("How is my baby this week?", book["duedate"]!!.title), door = "bump")
        s.setup.way == Way.After -> Reply("own:rest", "After a birth there is nothing to count until your period is back. That can take some weeks, and many months if you breastfeed. The first egg comes before the first period, so a new pregnancy is possible even without one.", book["backperiod"], Part.None, listOf(book["backperiod"]!!.title, book["contraception"]!!.title))
        s.last != null && s.start == null -> Reply("own:rest", "Your last period was ${ago(me.now - s.last.start)}. That is too long ago to count from. When a new one starts, I can tell you more.", chips = listOf(book["late"]!!.title, "Irregular periods"), door = "calendar")
        else -> Reply("own:unknown", "I don't know that yet. Write down the first day of your last period, then I can tell you.", chips = listOf("What is a normal cycle", "How a cycle works"), door = "calendar") } }
    private fun next(me: Me): Reply { val s = me.s; if (s.setup.guard == Guard.Other) return Reply("own:next", "With an injection, an implant or a hormonal coil, bleeding does not follow a rhythm, so I cannot forecast it. It can get rare or stop, and that is not harmful.", chips = listOfNotNull(book["contraception"]?.title.takeIf { me.adult }))
        val a = s.next ?: return if (s.last != null && s.start == null && s.setup.way != Way.After) Reply("own:next", "Your last period was ${ago(me.now - s.last.start)}. That is too long ago for a forecast.", chips = listOf("Why is my period late?", "Irregular periods")) else unknown(me)
        if (s.late > 0) return late(me); val d = a.start - me.now; return Reply("own:next", (if (d == 0) "It is due today." else "Around ${long(a.start)}, ${left(d)}.") + " Most likely between ${short(a.from)} and ${short(a.to)}." + (if (s.good.size >= 2) " I count that from your last ${s.good.size.coerceAtMost(12)} cycles, ${s.average} days on average." else " I know only little of your cycle yet, so it gets better with each period you write down.") + (s.on?.let { " Today is day ${me.now - it.start + 1} of your period." } ?: ""), chips = listOf("Which phase am I in?", book["predict"]!!.title, "Is my cycle normal?"), door = "calendar") }
    private fun late(me: Me): Reply { val s = me.s; val t = book["late"]!!; return if (s.late == 0) Reply("own:late", s.due?.let { "By my count you are not late. It is due around ${long(it)}${if (it == me.now) ", today" else ", ${left(it - me.now)}"}." } ?: "By my count you are not late.", t, Part.None, listOf(t.title, "Irregular periods"), door = "calendar")
        else Reply("own:late", "You are ${s.late} day${if (s.late == 1) "" else "s"} late. It was due around ${long(s.due!!)}. " + (if (!s.missed) "That is still within what is usual for you, so there is no reason to worry." else "That is more than usual for you.") + (if (me.adult && !s.setup.guard.stops) " If a pregnancy is possible, a test is reliable now." else "") + (if (me.now - (s.start ?: me.now) > 90) " More than 90 days have passed, so please see a doctor." else ""), t, Part.None, listOfNotNull(t.title, book["test"]?.title.takeIf { me.adult }, "Stress and your cycle"), if (me.now - (s.start ?: me.now) > 90) 2 else 0, door = "calendar") }
    private fun phase(me: Me): Reply { val s = me.s; val p = s.phase ?: return if (me.pregnant) unknown(me) else if (s.setup.guard.stops) Reply("own:phase", "With hormones there are no real phases, because no egg ripens. That is how they work.", chips = listOfNotNull(book["pill"]?.title.takeIf { me.adult }, "What the hormones do"))
            else if (s.missed) Reply("own:phase", "Nobody can say that right now. Your period is ${s.late} days late, so the egg came later than I counted, or not at all this time." + (if (me.adult) " If a pregnancy is possible, a test is reliable now." else ""), book["late"], Part.None, listOfNotNull(book["late"]!!.title, book["test"]?.title.takeIf { me.adult }), door = "phases") else unknown(me); val t = book[p.topic]!!
        return Reply("own:phase", "You are in the ${p.label.lowercase()}, on day ${s.day}. ${t.short}", t, Part.More, listOf(t.title, "Eating with your cycle", "Sport and your cycle"), door = "phases") }
    private fun fertile(me: Me): Reply { val s = me.s; if (me.pregnant) return unknown(me); if (!me.adult) return s.ov?.let { o -> Reply("own:fertile", if (o.day >= me.now) "Your ovulation is likely around ${long(o.day)}. That is an estimate." else "Your ovulation was likely around ${long(o.day)}.", book["ovulation"], Part.None, listOf(book["ovulation"]!!.title)) } ?: unknown(me)
        if (s.setup.guard.stops) return Reply("own:fertile", "With hormonal birth control there is normally no egg, so there are no fertile days to show.", chips = listOf(book["pill"]!!.title, book["contraception"]!!.title)); val r = s.fertile ?: return unknown(me); val c = s.chance(me.now) ?: 0
        if (s.missed) return Reply("own:fertile", "Your period is ${s.late} days late, so nobody can say when the next egg comes. It can be on any day, and a pregnancy is possible today. If you could be pregnant already, a test is reliable now.", book["late"], Part.None, listOfNotNull(book["late"]!!.title, book["test"]?.title, book["fertile"]!!.title), door = "fertile")
        return Reply("own:fertile", (if (me.now in r) "Yes, you are likely fertile now, until ${long(r.last)}." else "Your next fertile days are likely from ${long(r.first)} to ${short(r.last)}, ${left(r.first - me.now)}.") + " Ovulation is expected around ${short(r.last)}. " + (if (c == 0) "Today a pregnancy is unlikely, but not impossible." else CHANCE[c]) + " This is an estimate and no way to prevent a pregnancy.", book["fertile"], Part.None, listOf(book["fertile"]!!.title, book["ovsigns"]!!.title, book["safedays"]!!.title), door = "fertile") }
    private fun length(me: Me): Reply { val s = me.s; val a = s.average ?: return unknown(me); val n = s.good.size.coerceAtMost(8); val lo = if (me.age < 18) 21 else 24; val hi = if (me.age < 18) 45 else 38; val flags = me.p.flags.filter { it.id in setOf("short", "long", "vary", "lasts", "heavy") }
        return Reply("own:length", "Your last $n cycle${if (n == 1) "" else "s"} took $a days on average" + (if (n > 1) ", from ${s.shortest} to ${s.longest}" else "") + ", with about ${s.bleed} days of bleeding. " + (if (flags.isNotEmpty()) flags.first().text else if (a in lo..hi && (s.vary ?: 0) <= 9) "That is within what is normal at your age: $lo to $hi days." else if (a in lo..hi) "The length is normal, but it changes by ${s.vary} days. Up to 9 is usual." else "$lo to $hi days are usual at your age."), book["normal"], Part.None, listOf(book["normal"]!!.title, book["irregular"]!!.title), flags.maxOfOrNull { it.level } ?: 0, door = "history") }
    private fun patterns(me: Me): Reply { val l = me.p.traces.filter { it.with >= 2 }.take(4); return if (l.isEmpty()) Reply("own:signs", "I cannot see a pattern yet. If you check in on most days, I can say more after two cycles.", door = "log") else Reply("own:signs", "From your last ${me.p.cycles} cycles: " + l.joinToString("; ") { "${it.label.replaceFirstChar { c -> c.lowercase() }} in ${it.with}${it.time?.let { t -> ", mostly $t" } ?: ""}" } + ".", chips = l.mapNotNull { t -> Sign.of(t.code)?.let { book[Patterns.topic(it)] } }.filter { me.adult || !it.adult }.map { it.title }.distinct().take(3), door = "patterns") }
    private fun mood(me: Me): Reply { val r = (me.now - 13..me.now).mapNotNull { me.s.logs[it]?.mood?.takeIf { m -> m > 0 } }; if (r.isEmpty()) return Reply("own:mood", "You have not written down a mood in the last two weeks. One tap a day is enough.", book["mood"], Part.None, listOf(book["mood"]!!.title), door = "log"); val a = r.average(); val flag = me.p.flags.firstOrNull { it.id == "low" || it.id == "pmdd" }
        return Reply("own:mood", "In the last two weeks you were ${MOODS[a.roundToInt()].lowercase()} on average, from ${r.size} check-in${if (r.size == 1) "" else "s"}. " + (flag?.text ?: me.p.insights.firstOrNull { it.icon == "mood" }?.text ?: "A pattern through the cycle does not show yet."), book[if (flag?.id == "pmdd") "pmdd" else if (flag != null) "lowmood" else "mood"], Part.None, listOf(book["mood"]!!.title, book["pms"]!!.title), flag?.level ?: 0, if (flag?.id == "low") listOf(MANAS) else emptyList(), "patterns") }
    private fun doctor(me: Me): Reply { val l = me.p.flags; return if (l.isEmpty()) Reply("own:doctor", "From what you wrote down I see nothing that is out of the ordinary. That is no check-up, though. If something feels wrong to you, that is reason enough to go.", book["doctor"], Part.None, listOf(book["doctor"]!!.title, book["normal"]!!.title)) else Reply("own:doctor", l.first().title + ": " + l.first().text + (if (l.size > 1) " Also: " + l.drop(1).joinToString(", ") { it.title.replaceFirstChar { c -> c.lowercase() } } + "." else ""), book[l.first().topic], Part.None, l.mapNotNull { book[it.topic]?.title }.distinct().take(3), l.first().level, door = "report") }
    private fun today(me: Me): Reply { val on = on(me); val t = book.tip(on, me.now, me.adult) ?: return unknown(me); return Reply("own:today", "${t.title}. ${t.text}", book[t.topic], Part.None, (listOf(t.topic) + if (me.pregnant) listOf("movebump", "eatbump") else if (on == "after") listOf("pelvic", "feeding") else listOf("training", "food")).distinct().mapNotNull { book[it]?.title }) }
    /** Which of the daily tips fit. */
    fun on(me: Me): String = when { me.pregnant -> "bump" + me.bump!!.third(me.now); me.s.setup.way == Way.After -> "after"; me.s.setup.way == Way.Change && (me.s.phase == null || me.s.quiet >= 2 || me.now % 2 == 0) -> "change"; me.s.setup.way == Way.Baby && me.adult && me.now % 3 == 0 -> "baby"; else -> me.s.phase?.name?.lowercase() ?: "none" }
    private fun week(n: Int, me: Me): Reply { val w = book.week(n)!!; val own = me.pregnant && me.bump!!.week(me.now) == n; return Reply("own:week", (if (own) "You are in week $n + ${me.bump!!.age(me.now) % 7}. " else "Week $n: ") + (if (n <= 40) "Your baby is about as big as ${w.like}, ${Grow.sayCm(n)} long" + (Grow.sayG(n)?.let { " and $it heavy" } ?: "") + ". " else "") + w.baby + " " + w.you, null, Part.None, listOf(book["checks"]!!.title, book["eatbump"]!!.title, book["bumpdanger"]!!.title), door = if (me.pregnant) "week:$n" else null) }

    companion object {
        val SOS = "Emergency" to "112"; val AMBULANCE = "Ambulance" to "108"; val BUMP = "Ambulance for mothers" to "102"; val MANAS = "Tele-MANAS" to "14416"; val WOMEN = "Women's helpline" to "181"; val CHILD = "Childline" to "1098"; val ADVICE = "Health advice" to "104"
        private val CHANCE = listOf("", "Today a pregnancy is possible.", "Today the chance of a pregnancy is good.", "Today is one of the best days for a pregnancy.")
        private val THIRD = listOf("", "first", "second", "third")
        private val LONG = DateTimeFormatter.ofPattern("EEE, d MMMM", Locale.ENGLISH); private val SHORT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
        private fun long(d: Int) = d.date().format(LONG); private fun short(d: Int) = d.date().format(SHORT)
        private fun left(n: Int) = when { n == 0 -> "today"; n == 1 -> "tomorrow"; n in 2..20 -> "in $n days"; n > 20 -> "in ${n / 7} weeks" + (if (n % 7 == 0) "" else " and ${n % 7} day${if (n % 7 == 1) "" else "s"}"); n == -1 -> "yesterday"; else -> "${-n} days ago" }
        private fun ago(n: Int) = when { n == 0 -> "today"; n == 1 -> "yesterday"; n < 60 -> "$n days ago"; else -> "${(n / 30.44f).roundToInt()} months ago" }
        private fun kg(v: Float) = "%.1f".format(Locale.ENGLISH, v).removeSuffix(".0")

        /** Small letters, letters and digits only, one space between. Accents and scripts stay. */
        fun flat(s: String) = s.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{M}\\p{N}]+"), " ").trim()
        /** "Stopped" and "stopping" are "stop" with a letter doubled. */
        private fun once(w: String) = if (w.length > 3 && w[w.length - 1] == w[w.length - 2] && w.last() !in "ls") w.dropLast(1) else w
        internal fun stem(w: String): String = when { w.length > 5 && w.endsWith("ies") -> w.dropLast(3) + "y"; w.length > 5 && w.endsWith("ing") -> once(w.dropLast(3)); w.length > 5 && w.endsWith("ed") -> once(w.dropLast(2)); w.length > 3 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") && !w.endsWith("is") -> w.dropLast(1); else -> w }
        /** How many letters are wrong, missing, too many or swapped. Stops counting above [far]. */
        internal fun slips(a: String, b: String, far: Int): Int { if (abs(a.length - b.length) > far) return far + 1; var p2 = IntArray(b.length + 1); var p = IntArray(b.length + 1) { it }
            for (i in 1..a.length) { val c = IntArray(b.length + 1); c[0] = i; var low = i; for (j in 1..b.length) { c[j] = min(min(c[j - 1], p[j]) + 1, p[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1); if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) c[j] = min(c[j], p2[j - 2] + 1); low = min(low, c[j]) }; if (low > far) return far + 1; p2 = p; p = c }
            return p[b.length] }

        private val HELLO = setOf("hi", "hello", "hey", "hii", "hiii", "helo", "namaste", "namaskar", "kem cho", "good morning", "good evening", "good afternoon", "hi there", "hello there", "jai shree krishna", "ram ram", "salaam", "नमस्ते", "નમસ્તે", "કેમ છો")
        private val THANKS = listOf("thank you", "thanks", "thank u", "thx", "dhanyavad", "shukriya", "aabhar", "धन्यवाद", "આભાર")
        private val HARM = listOf("kill myself", "suicide", "suicidal", "want to die", "wanna die", "end my life", "ending my life", "hurt myself", "hurting myself", "harm myself", "self harm", "don t want to live", "do not want to live", "dont want to live", "better off dead", "no reason to live", "cut myself", "marna chahti", "mar jana chahti", "mar jaun", "khudkushi", "khudkhushi", "aatmahatya", "atmahatya", "jeena nahi", "jina nahi", "jivvu nathi", "mari javu", "आत्महत्या", "मरना चाहती", "जीना नहीं", "આપઘાત", "આત્મહત્યા", "મરી જવું", "જીવવું નથી")
        private val VIOLENCE = listOf(" rape", "raped", "forced me", "forces me", "sexually assault", "sexual assault", "molest", "hits me", "beats me", "beat me", "hit me", "abuses me", "abused me", "abusive", "being abused", "touched me", "touches me without", "domestic violence", "maarta hai", "marta hai mujhe", "मारता है", "મારે છે મને")

        /** Words that hardly say what a question is about. */
        private val STOP = setOf("a", "an", "the", "is", "are", "am", "was", "were", "be", "been", "do", "does", "did", "have", "has", "had", "i", "my", "me", "you", "your", "we", "it", "its", "this", "that", "these", "to", "of", "in", "on", "at", "for", "with", "and", "or", "if", "so", "by", "from", "about", "can", "could", "should", "would", "will", "may", "there", "any", "some", "get", "got", "getting", "give", "tell", "please", "just", "also", "s", "t", "m", "re", "ve", "d", "ll", "see", "really", "very", "her", "she", "bahut", "bahu", "bohot", "lage", "lagti", "hota", "hoti", "karu", "karna", "chahiye", "they", "them", "their", "our", "us", "as", "all", "every", "since", "keep", "than", "then", "too", "hai", "hain", "ho", "raha", "rahi", "ka", "ki", "ke", "ko", "se", "me", "mein", "mai", "main", "mera", "meri", "mere", "mujhe", "maru", "mari", "mane", "che", "chhe", "thay", "nu", "ni", "no", "na", "है", "हैं", "का", "की", "के", "में", "से", "को", "मेरा", "मेरी", "मुझे", "छे", "છે", "નું", "ની", "ને", "માં", "મને", "મારું", "મારી", "थाय", "થાય", "रहा", "रही")
        /** Question words and the like: they decide only when nothing else does. */
        /** The chapters about a pregnancy and the time after it, and words that say a question is about them. */
        private val BABY = setOf("bump", "after"); private val BABIES = setOf("baby", "babies", "birth", "delivery", "newborn", "garbh", "garbhavastha")
        private val SMALL = setOf("what", "why", "when", "how", "which", "who", "much", "many", "long", "often", "best", "good", "bad", "normal", "help", "during", "before", "after", "take", "use", "mean", "woman", "need", "make", "happen", "work", "know", "like", "thing", "cause", "reason", "stop", "time", "day", "not", "feel", "go", "say", "today", "now", "more", "want", "come", "came", "start", "begin", "find", "lot")
        /** Gujarati writes "in", "from" and "of" onto the word. */
        private val ENDS = listOf("માં", "થી", "નું", "ની", "નો", "ના", "ને")
        private val UNITS = setOf("day", "week", "month", "hour", "minute", "kg", "kilo", "ml", "mg", "year", "time", "percent", "din")
        /** Several words that are one thing. Looked for with spaces around, the longer ones first. */
        private val PHRASES = listOf(" emergency contraceptive pill " to " ipill ", " morning after pill " to " ipill ", " emergency pill " to " ipill ", " i pill " to " ipill ", " plan b " to " ipill ", " urine infection " to " uti ", " urinary infection " to " uti ", " bladder infection " to " uti ", " burning urine " to " burning pee ", " white water " to " white discharge ", " safed pani " to " white discharge ", " safed paani " to " white discharge ", " safed panee " to " white discharge ", " सफेद पानी " to " white discharge ", " સફેદ પાણી " to " white discharge ", " masik dharm " to " period ", " masik dharma " to " period ", " मासिक धर्म " to " period ", " માસિક ધર્મ " to " period ",
            " pet me dard " to " stomach pain ", " pet mein dard " to " stomach pain ", " pet dard " to " stomach pain ", " pet ma dukhe " to " stomach pain ", " petma dukhe " to " stomach pain ", " pet dukhe " to " stomach pain ", " पेट दर्द " to " stomach pain ", " पेट में दर्द " to " stomach pain ", " પેટમાં દુખે " to " stomach pain ", " પેટ દુખે " to " stomach pain ", " kamar dard " to " back pain ", " kamar me dard " to " back pain ", " कमर दर्द " to " back pain ", " sir dard " to " headache ", " sar dard " to " headache ", " sir me dard " to " headache ", " सिर दर्द " to " headache ", " mathu dukhe " to " headache ", " માથું દુખે " to " headache ", " head ache " to " headache ", " head pain " to " headache ",
            " nahi aaya " to " late ", " nahi aayi " to " late ", " nahi aa raha " to " late ", " nahi aa rahe " to " late ", " nahi aaye " to " late ", " nhi aaya " to " late ", " nathi aavyu " to " late ", " nathi avyu " to " late ", " na aave " to " late ", " na aaye " to " late ", " nathi aavta " to " late ", " nathi avta " to " late ", " nathi aavya " to " late ", " नहीं आया " to " late ", " नहीं आ रहा " to " late ", " नहीं आए " to " late ", " નથી આવ્યું " to " late ", " not come " to " late ", " didn t come " to " late ", " hasn t come " to " late ", " has not come " to " late ", " not coming " to " late ", " did not come " to " late ", " no period " to " late period ", " not getting period " to " late period ", " not getting my period " to " late period ", " period stop after " to " light period after ", " bleed stop after " to " light period after ", " blood flow " to " flow ", " bleed flow " to " flow ", " flow stop after " to " light period after ", " period stop " to " late period ", " period have stop " to " late period ", " hot water bag " to " heatbag ", " hot water bottle " to " heatbag ", " heating pad " to " heatbag ",
            " get pregnant " to " conceive ", " getting pregnant " to " conceive ", " got pregnant " to " pregnant ", " fall pregnant " to " conceive ", " trying for a baby " to " conceive ", " have a baby " to " conceive ", " having a baby " to " pregnant ", " pet se " to " pregnant ", " c section " to " csection ", " hot flashes " to " flush ", " hot flash " to " flush ", " pre menopause " to " perimenopause ", " before menopause " to " perimenopause ", " birth control " to " contraception ", " family planning " to " contraception ", " private parts " to " vagina ", " private part " to " vagina ", " down there " to " vagina ", " down below " to " vagina ", " self exam " to " check ", " high bp " to " preeclampsia ", " high blood pressure " to " preeclampsia ", " blood pressure " to " pressure ", " blood clots " to " clot ", " blood clot " to " clot ", " loose motions " to " loosemotion ", " loose motion " to " loosemotion ", " by train " to " travel ", " in train " to " travel ", " work out " to " exercise ", " sanitary pad " to " pad ", " sanitary pads " to " pad ", " sanitary napkin " to " pad ", " menstrual cup " to " cup ", " moon cup " to " cup ", " vitamin d " to " vitamind ", " vit d " to " vitamind ", " pap smear " to " papsmear ", " pap test " to " papsmear ", " facial hair " to " facehair ", " hair on face " to " facehair ", " hair on my face " to " facehair ", " hair on chin " to " facehair ", " hair on my chin " to " facehair ", " hair loss " to " hairfall ", " hair fall " to " hairfall ", " hair falling " to " hairfall ", " weight gain " to " weight gain ", " mood swings " to " moodswing ", " mood swing " to " moodswing ", " tt injection " to " vaccine ", " iron tablets " to " irontablet ", " iron tablet " to " irontablet ", " iron pills " to " irontablet ")
        /** One word for all that mean the same, also from Hindi and Gujarati, in Latin letters and in their own. */
        private val SAME: Map<String, String> = """
            period: periods menses menstruation menstruate menstruating menstrual mc chums monthlies mahavari mahwari maahwari masik maasik mahina mahine पीरियड पीरियड्स पीरियड्ज़ मासिक माहवारी महीना પીરિયડ પીરિયડ્સ માસિક priod periad perod peroid
            bleed: bleeding bleeds bled khoon khun lohi खून લોહી blood
            cramp: cramps cramping crampy dysmenorrhea dysmenorrhoea
            pain: pains painful hurt hurts hurting ache aches aching sore dard dukhe dukhavo dukhavu दर्द दुख દુખાવો દુખે painkillers
            stomach: tummy belly abdomen abdominal pet पेट પેટ
            late: delayed missed miss overdue skip skipped der deri mod modu देर देरी મોડું મોડા लेट
            delay: postpone postponing prepone defer
            pregnant: pregnancy pregnent preggo pregnancies prego expecting garbhvati garbhavastha garbhwati sagarbha गर्भवती गर्भ गर्भावस्था प्रेग्नेंट प्रेगनेंसी ગર્ભવતી સગર્ભા ગર્ભાવસ્થા પ્રેગ્નન્ટ
            conceive: conceiving conception ttc concieve
            baby: babies bacha baccha bachcha bachha child infant foetus fetus balak बच्चा શિશુ બાળક
            ovulate: ovulation ovulating ovulated ovluation ovulaton ઓવ્યુલેશન ओव्यूलेशन
            fertile: fertility fertil
            discharge: leucorrhoea leukorrhea leucorrhea likoria secretion likoriya
            mucus: cervicalmucus
            menopause: rajonivrutti rajonivritti रजोनिवृत्ति રજોનિવૃત્તિ menopausal manopause menapause
            oestrogen: estrogen
            1: one
            2: two twice
            3: three
            perimenopause: premenopause premenopausal perimenopausal
            pmos: pcos pcod pcodd polycystic polycistic पीसीओडी पीसीओएस પીસીઓડી
            endometriosis: endo endometriossis
            fibroid: fibroids myoma myomas rasoli गांठ
            heavy: heavily zyada jyada vadhare flooding excessive heavey
            light: scanty kam ochhu less
            headache: headaches migraine migraines
            tired: tiredness fatigue fatigued exhausted exhaustion weak weakness thakan thaak thak kamzori kamjori ashakti sleepy थकान कमजोरी થાક નબળાઈ
            dizzy: dizziness spinning faint fainting chakkar चक्कर ચક્કર lightheaded
            vomit: vomiting nausea nauseous puke puking throwing ulti उल्टी ઉલટી nauseated
            fever: bukhar tav temperature बुखार તાવ
            itch: itching itchy khujli khanjval खुजली ખંજવાળ
            burn: burning burns jalan badtara जलन બળતરા
            pee: peeing urine urinate urinating urination pishab peshab पेशाब પેશાબ
            swell: swelling swollen sujan sojo सूजन સોજો
            bloat: bloating bloated bloats gas gassy puffy
            pimple: pimples acne breakout breakouts muhase khil मुंहासे ખીલ zits
            crave: craving cravings
            hungry: hunger appetite bhookh bhukh
            eat: eating food foods diet khana khaana khau khavu khaye meal meals खाना खाएं ખાવું nutrition
            sleep: sleeping insomnia neend nind ungh नींद ઊંઘ asleep
            sad: sadness udaas udas depressed depression depressing cry crying hopeless उदास ઉદાસ unhappy
            anxiety: anxious worried panic nervous chinta चिंता ચિંતા ghabrahat
            angry: anger irritable irritated irritability rage gussa gusso chidchidapan चिड़चिड़ापन गुस्सा ગુસ્સો
            mood: moods emotional emotions emotion moody feelings
            moodswing: moodswings
            weight: vajan wajan kilos वजन વજન
            exercise: train exercising exercises workout workouts gym sport sports training vyayam kasrat व्यायाम કસરત
            yoga: yog योग યોગ asana asanas
            tablet: tablets pill pills medicine medicines dawa dawai goli dava दवा दवाई गोली દવા ગોળી
            breast: breasts boobs boob nipple nipples chest stan स्तन
            sex: sexual intercourse intimacy sexually
            contraception: contraceptive contraceptives contraceptions protection
            condom: condoms
            coppert: copper iud iucd coil multiload
            uti: utis cystitis
            thrush: yeast candida fungal fungus
            pad: pads napkin napkins
            tampon: tampons
            clot: clots clotting
            cycle: cycles चक्र ચક્ર
            symptom: symptoms sign signs lakshan लक्षण લક્ષણ
            why: kyu kyun kyon kyo kem क्यों क्यूं કેમ
            when: kab kyare कब ક્યારે
            how: kaise kaisay kevi rite कैसे કેવી
            what: kya shu su क्या શું kaunsa whats
            help: helps helping relief relieve cure treat treatment remedy remedies ilaj upay इलाज उपाय ઉપાય reduce ease fix
            test: tests testing kit kits
            scan: ultrasound sonography usg scans
            doctor: gynaecologist gynecologist gynac gynec physician doctors
            check: checking examination examine examining checkup checkups
            cancer: cancerous
            thyroid: hypothyroidism hyperthyroidism hypothyroid tsh थायराइड થાઇરોઇડ thyriod
            iron: ferritin
            anaemia: anemia anaemic anemic haemoglobin hemoglobin hb khoonkikami
            milk: doodh dudh दूध દૂધ
            breastfeed: breastfeeding lactation lactating nursing feeding
            birth: delivery delivered childbirth postpartum postnatal postnatally born prasav
            csection: caesarean cesarean caesarian cesarian cesarian
            labour: labor contractions contraction
            move: moving movement movements moves
            kick: kicks kicking
            vaccine: vaccines vaccination injection injections vaccinated
            miscarriage: miscarried miscarry
            abortion: abort aborted mtp garbhpat गर्भपात ગર્ભપાત
            travel: travelling traveling trip journey safar fly flying flight
            bone: bones osteoporosis
            joint: joints
            flush: flushes flashes flash sweats sweating
            hairfall: hairloss
            stress: stressed tension tanav तनाव
            private: privacy secret
            tss: toxic shock
            girl: daughter teen teenager teenage beti dikri
            husband: partner boyfriend male man men pati
            spotting: spots spot
            smell: smelly smells odour odor fishy badbu
            infertility: infertile ivf iui
            bath: bathe bathing shower nahana nahavu
            temple: mandir pray prayer
            puja: pooja
            pickle: achar athanu""".trimIndent().lines().flatMap { l -> val (a, b) = l.split(": ", limit = 2); b.split(' ').filter { it.isNotBlank() }.map { it to a } }.toMap()
    }
}
