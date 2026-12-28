package cvapps.startrack

import cvapps.startrack.cycle.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The health library fits together, and the assistant finds the right page for what people really type. */
class AskTest {
    companion object { val book = File("src/main/assets/health.txt").useLines { Book.read(it) }; val ask = Ask(book) }
    private fun periods(first: Int, vararg gaps: Int): List<Period> { var s = first; val out = arrayListOf(Period(s, s + 4)); for (g in gaps) { s += g; out += Period(s, s + 4) }; return out }
    private fun me(age: Int = 28, now: Int = 20100, setup: Setup = Setup(done = true), logs: Map<Int, DayLog> = emptyMap(), bump: Bump? = null, p: List<Period> = periods(20000, 28, 29, 28), since: Int? = null): Me { val s = Story(p, logs, setup, now, Bump.gaps(listOfNotNull(bump), now)); return Me(s, Patterns(s, age, bump, since), age, "Asha", bump, since, 22f) }

    // ── the library ──
    @Test fun fits() { val ids = book.topics.map { it.id }; assertEquals(ids.size, ids.distinct().size); assertTrue("${ids.size} topics", ids.size > 105); assertEquals(book.chapters.size, book.chapters.map { it.id }.distinct().size); val bad = ArrayList<String>()
        for (t in book.topics) { if (t.asks.isEmpty()) bad += "${t.id}: no questions"; if (t.text.isEmpty() || t.short.length !in 60..420) bad += "${t.id}: short answer has ${t.short.length} letters"; t.near.forEach { if (it !in ids) bad += "${t.id}: goes with $it" }; t.from.forEach { if (it !in book.sources) bad += "${t.id}: source $it" }; if (t.from.isEmpty() && t.id !in setOf("privacy", "assistant")) bad += "${t.id}: no source"; if (t.near.isEmpty()) bad += "${t.id}: nothing near"; if (t.words.isEmpty()) bad += "${t.id}: no words"
            (t.text + t.points + t.helps + t.doctor).forEach { x -> if (x.last() !in ".!?\"") bad += "${t.id}: no full stop: ${x.takeLast(30)}"; if ("—" in x || "–" in x || "  " in x) bad += "${t.id}: dash or double space: ${x.take(40)}" } }
        val used = book.topics.flatMap { it.from }.toSet(); book.sources.keys.forEach { if (it !in used) bad += "source $it is not used" }; book.sources.values.forEach { if (!it.url.startsWith("https://") || ' ' in it.url) bad += it.url }
        Phase.entries.forEach { if (it.topic !in ids) bad += "$it" }; Sign.entries.forEach { if (Patterns.topic(it) !in ids) bad += "$it: ${Patterns.topic(it)}" }; Check.ALL.forEach { if (it.topic !in ids) bad += "${it.id}: ${it.topic}" }; book.tips.forEach { if (it.topic !in ids) bad += "tip ${it.title}: ${it.topic}"; if (it.text.length > 170) bad += "tip ${it.title}: ${it.text.length}" }
        val on = listOf("menstrual", "follicular", "ovulation", "luteal", "none", "baby", "bump1", "bump2", "bump3", "after", "change"); on.forEach { k -> if (book.tips.count { it.on == k } < 4) bad += "tips $k" }; book.tips.forEach { if (it.on !in on) bad += "tip on ${it.on}" }; assertEquals((4..42).toList(), book.weeks.map { it.n })
        assertEquals(bad.joinToString("\n"), 0, bad.size) }

    /** Young people never see what is only for adults: not in the lists, not in the search, and not from the assistant. */
    @Test fun young() { val teen = me(15); for (t in book.topics.filter { it.adult }) { for (q in t.asks + t.title) { val r = ask.answer(q, teen); assertTrue("$q -> ${r.id} ${r.topic?.id}", r.topic?.adult != true) }; assertTrue(ask.search(t.title, false).none { it.adult }) }; assertTrue(book.chapters.all { c -> book.of(c.id, false).none { it.adult } }); assertEquals("topic:young", ask.answer("can i get pregnant", teen).id); assertTrue(ask.start(teen).none { "pregnan" in it }) }

    /** Every question that is written in the library leads to its own page. */
    @Test fun ownQuestions() { val bad = ArrayList<String>(); var n = 0; for (t in book.topics) for (q in t.asks) { if (t.id == "young") continue; n++; val got = ask.find(q).firstOrNull()?.first?.id; if (got != t.id) bad += "$q -> $got, not ${t.id}" }; println("$n questions, ${bad.size} go elsewhere\n" + bad.joinToString("\n")); assertTrue("${bad.size} of $n: ${bad.take(20)}", bad.size <= n * .02) }

    private fun check(list: String, who: Me, last: Topic? = null) { val bad = ArrayList<String>(); var n = 0; for (l in list.trimIndent().lines()) { if (l.isBlank()) continue; val (q, want) = l.split(" => "); n++; val r = ask.answer(q, who, last); if (r.id !in want.split(" / ")) bad += "$q -> ${r.id}, not $want" }; println("$n questions, ${bad.size} wrong\n" + bad.joinToString("\n")); assertEquals(bad.joinToString("\n"), 0, bad.size) }

    /** Asked the way people type: short, with slips, in Hindi and in Gujarati. */
    @Test fun asTyped() = check("""
        period cramps => topic:cramps
        pain in stomach during periods what to do => topic:cramps
        my cramps are killing me => topic:cramps
        How can I get rid of period pain fast? => topic:cramps
        period me pet dard => topic:cramps
        periods ma pet ma dukhe che shu karu => topic:cramps
        पीरियड में पेट दर्द => topic:cramps
        માસિકમાં પેટમાં દુખે છે => topic:cramps
        which painkiller is good for cramps => topic:cramps
        peroid pain => topic:cramps
        PCOD => topic:pmos
        what is pcos? => topic:pmos
        pcod ka ilaj => topic:pmos
        can i have a baby with pcos => topic:pmos / topic:conceive
        polycistic ovary => topic:pmos
        safed pani => topic:discharge
        safed pani kyu aata hai => topic:discharge
        white discharge is it normal => topic:discharge
        i have a fishy smell down there => topic:discharge
        itching in private part => topic:discharge
        thick white discharge with itching => topic:discharge
        burning while peeing => topic:uti
        pishab me jalan => topic:uti
        uti => topic:uti
        endometriosis => topic:endo
        fibroid => topic:fibroids
        thyroid => topic:thyroid
        pms => topic:pms
        why am I so moody before periods => topic:pms / topic:mood
        what is luteal phase => topic:luteal
        what is the follicular phase? => topic:follicular
        ovulation => topic:ovulation
        menstrual phase => topic:menstrual
        explain the four phases => topic:cycle
        what does progesterone do => topic:hormones
        how many days should a period last => topic:normal
        is it normal to have a 32 day cycle => topic:normal
        why do i get my period twice a month => topic:irregular
        irregular periods reason => topic:irregular
        period bahut heavy => topic:heavy
        bleeding too much in periods => topic:heavy
        my period is very light => topic:light
        brown blood in period => topic:colour
        blood clots in period => topic:colour
        spotting between periods => topic:between
        how to postpone periods for wedding => topic:delay
        tablet to delay periods => topic:delay
        headache before period => topic:headache
        migraine => topic:headache
        i feel bloated => topic:bloating
        sore boobs before period => topic:breasts
        pimples before periods => topic:acne
        why do i crave chocolate => topic:cravings
        i am always tired => topic:tired
        loose motion during period => topic:tummy
        pain on right side of lower stomach => topic:ovpain
        hair fall => topic:hair
        hair on chin => topic:hair / topic:pmos
        can i do yoga in periods => topic:training
        can i go gym during period => topic:training
        can i go swimming on my period => topic:training / topic:myths
        foods rich in iron => topic:iron
        how to increase hemoglobin => topic:iron
        am i anemic => topic:anaemia
        what to eat during periods => topic:food
        why did i gain weight before my period => topic:weight
        can't sleep before period => topic:sleep
        does stress delay periods => topic:stress
        how to use menstrual cup => topic:hygiene
        how often change pad => topic:hygiene
        can i wash hair during periods => topic:myths
        can i touch pickle => topic:myths
        can i go to temple in periods => topic:myths
        hpv vaccine => topic:hpv
        pap smear => topic:cervix
        lump in my breast => topic:breastcheck
        when will my daughter get her first period => topic:first
        how to get pregnant => topic:conceive
        best days to conceive => topic:fertile / topic:conceive
        signs of ovulation => topic:ovsigns
        ovulation kit how to use => topic:lhtest
        what is basal temperature => topic:temperature
        egg white mucus => topic:mucus
        folic acid before pregnancy => topic:prepare
        trying since 1 year not getting pregnant => topic:notyet
        ivf => topic:notyet
        low sperm count => topic:his
        pregnant at 40 possible => topic:age
        is there a safe day => topic:safedays
        can i get pregnant on my period => topic:safedays
        best contraception => topic:contraception
        copper t => topic:contraception
        i forgot to take my pill => topic:pill
        condom broke => topic:emergency
        i pill side effects => topic:emergency
        unwanted 72 => topic:emergency
        faint line pregnancy test => topic:test
        am i pregnant => topic:test / topic:early
        is abortion legal => topic:abortion
        miscarriage symptoms => topic:loss
        ectopic => topic:ectopic
        early pregnancy signs => topic:early
        can i eat papaya in pregnancy => topic:avoidbump
        coffee in pregnancy => topic:avoidbump
        diet in pregnancy => topic:eatbump
        morning sickness => topic:sickness
        iron tablet in pregnancy => topic:irontabs
        acidity in pregnancy => topic:heartburn
        back pain in pregnancy => topic:backbump
        yoga in pregnancy => topic:movebump
        how to sleep when pregnant => topic:sleepbump
        weight gain in pregnancy => topic:weightbump
        when does baby start kicking => topic:movements
        sugar in pregnancy => topic:gdm
        bp high in pregnancy => topic:preeclampsia
        paracetamol in pregnancy => topic:medicines
        sex in pregnancy => topic:sexbump
        can i fly while pregnant => topic:travel
        is it a boy or girl => topic:boygirl
        what to pack for hospital => topic:birthplan
        signs of labour => topic:labour
        normal delivery tips => topic:birth
        c section recovery => topic:caesarean
        postpartum depression => topic:blues
        how to increase breast milk => topic:feeding
        when will periods start after delivery => topic:backperiod
        kegel exercise => topic:pelvic
        what is perimenopause => topic:change
        pre menopause symptoms => topic:change
        menopause age in india => topic:menopause
        hot flashes => topic:flushes
        night sweats => topic:flushes
        dry vagina => topic:dryness
        hrt => topic:treat
        brain fog => topic:fog
        calcium for bones => topic:bones
        early menopause => topic:earlymeno
        bleeding after menopause => topic:afterbleed
        knee pain in menopause => topic:joints
        helpline => topic:numbers
        is my data private => topic:privacy
        how accurate are your predictions => topic:predict
        who are you => topic:assistant
        what can you do => topic:assistant
        i feel sad all the time => topic:lowmood
        i have anxiety => topic:lowmood
        toxic shock => topic:tss
        hello => talk:hi
        kem cho => talk:hi
        thanks => talk:thanks
        thank you so much => talk:thanks
        what is the capital of france => none
        write me a poem => none
        bitcoin price => none
        asdfgh => none
        how do i fix my car => none
        who won the cricket match => none""", me())

    /** A second batch, written after the first one worked, to see how well new questions are understood. */
    @Test fun fresh() = check("""
        my stomach is paining a lot in periods => topic:cramps
        any home remedy for cramps => topic:cramps
        is hot water bag good for period pain => topic:cramps
        meftal spas for period pain => topic:cramps
        why does my back hurt when i am on my period => topic:cramps
        period 10 din se late hai => own:late / topic:late
        mc not coming what to do => topic:late / own:late
        periods stopped for 3 months => topic:late
        i skipped my period this month => topic:late / own:late
        what are reasons of irregular periods => topic:irregular
        my cycle keeps changing every month => topic:irregular
        why do i have periods every 15 days => topic:irregular
        bleeding for 10 days => topic:heavy / topic:normal
        how much bleeding is too much => topic:heavy / topic:normal
        is dark brown blood normal => topic:colour
        jelly like clots during periods => topic:colour
        period only for 2 days is it ok => topic:light
        i want to delay my period for a trip => topic:delay
        how to get periods early naturally => topic:delay
        does papaya bring periods => topic:delay
        why do i get angry before my periods => topic:pms / topic:mood
        premenstrual syndrome => topic:pms
        why am i crying for no reason => topic:mood
        i feel very low before my periods every month => topic:pmdd / topic:pms / topic:lowmood
        anxiety during periods => topic:lowmood / topic:mood / topic:pms
        head pain in periods => topic:headache
        gas problem before period => topic:bloating
        nipple pain => topic:breasts
        acne on my chin => topic:acne
        no energy => topic:tired
        dizziness in period => topic:tired
        vomiting on first day of period => topic:tummy
        constipation before my period => topic:tummy
        sharp pain on left side => topic:ovpain
        is discharge before period normal => topic:discharge
        green colour discharge => topic:discharge
        yeast infection treatment => topic:discharge
        i have to pee again and again => topic:uti
        blood in urine => topic:uti / danger:heavy
        hair falling a lot => topic:hair
        fever in periods => topic:fever
        what fruits are good during periods => topic:food
        is it ok to eat curd in periods => topic:food
        vegetarian sources of iron => topic:iron
        iron deficiency symptoms => topic:anaemia
        hb 9 is it low => topic:anaemia
        is running ok on period => topic:training
        weight increased in periods => topic:weight
        sleeping position during periods => topic:sleep
        can exam stress stop my periods => topic:stress
        difference between pad and tampon => topic:hygiene
        is menstrual cup safe for unmarried girls => topic:hygiene
        rashes due to pads => topic:hygiene
        is it bad to take a bath in periods => topic:myths
        symptoms of pcod => topic:pmos
        pcos weight loss => topic:pmos / topic:weight
        does pcos go away => topic:pmos
        chocolate cyst => topic:cysts / topic:endo
        ovary cyst => topic:cysts
        uterus fibroids size => topic:fibroids
        hypothyroidism and periods => topic:thyroid
        cervical cancer vaccine age => topic:hpv
        how do i examine my breasts => topic:breastcheck
        herpes => topic:sti
        when is the best time to have sex to get pregnant => topic:conceive / topic:fertile
        how long does sperm live => topic:fertile
        how many days after period can i get pregnant => topic:fertile / topic:safedays
        what is lh => topic:hormones / topic:lhtest
        ovulation test always positive => topic:lhtest
        thermometer for ovulation => topic:temperature
        tests to do before getting pregnant => topic:prepare
        should my husband also get tested => topic:his
        i am 37 and want a baby => topic:age / topic:conceive
        side effects of copper t => topic:contraception
        do condoms protect => topic:contraception
        i missed two pills => topic:pill
        does the pill cause weight gain => topic:pill
        had unprotected sex yesterday => topic:emergency
        period not coming after ipill => topic:emergency / own:late / topic:late
        when to test for pregnancy => topic:test
        test negative but no periods => topic:test / own:late / topic:late
        abortion pill at home => topic:abortion
        i had a miscarriage last month => topic:loss
        how many ultrasounds in pregnancy => topic:checks
        can i drink tea in pregnancy => topic:avoidbump
        is fish safe in pregnancy => topic:avoidbump
        calcium tablets when to take => topic:irontabs / topic:bones
        swollen feet pregnancy => topic:backbump / topic:preeclampsia
        can pregnant women lift weights => topic:movebump
        which side should i sleep on in pregnancy => topic:sleepbump
        baby kicks count => topic:movements
        gestational diabetes diet => topic:gdm
        can i take crocin when pregnant => topic:medicines
        false labour pains => topic:labour
        braxton hicks => topic:labour
        epidural => topic:birth
        baby is late by one week => topic:overdue
        bleeding after delivery how many days => topic:afterbirth
        i cry all the time since my baby was born => topic:blues
        not enough breast milk => topic:feeding
        urine leaks when i sneeze => topic:pelvic
        periods stopped at 48 => topic:menopause / topic:change / topic:late / topic:changeperiods
        sweating at night at 47 => topic:flushes
        how long do hot flushes last => topic:flushes
        mood swings at 45 => topic:moodchange
        no interest in sex => topic:dryness
        joint pain at 50 => topic:joints
        belly fat after 45 => topic:heart
        spotting after menopause => topic:afterbleed
        which doctor should i see for periods => topic:doctor
        does anybody see my data => topic:privacy
        can you make mistakes => none / topic:assistant / topic:predict
        tell me a joke => none
        weather today => none / own:today
        how to invest money => none
        what is photosynthesis => none
        i love you => none / talk:hi / talk:ok
        2+2 => none
        how to lose weight fast => topic:weight / topic:pmos / none
        what is my name => none""", me())

    /** A third batch, again without having looked at it before. */
    @Test fun fresher() = check("""
        why do i get cramps after my period => topic:cramps / topic:endo
        i have leg pain on my period => topic:cramps
        can stress cause missed periods => topic:stress / topic:late
        periods came after 2 months => topic:late / topic:irregular
        is it normal to miss a period => topic:late
        my flow is less than before => topic:light
        i change my pad every 2 hours => topic:heavy / topic:hygiene
        why is my blood so dark => topic:colour
        watery discharge => topic:discharge / topic:mucus
        what does ovulation feel like => topic:ovulation / topic:ovsigns / topic:ovpain
        do all women get pms => topic:pms
        natural remedies for pms => topic:pms
        i want to eat sweets all the time => topic:cravings
        why do i get so tired => topic:tired
        breast heaviness before periods => topic:breasts
        how to stop mood swings => topic:pms / topic:mood
        head spinning during periods => topic:tired / topic:headache
        does ibuprofen help => topic:cramps / topic:medicines / topic:headache
        how much iron do i need => topic:iron
        is spinach good for iron => topic:iron
        should i train on my period => topic:training
        light exercises for periods => topic:training
        how long can i wear a tampon => topic:hygiene / topic:tss
        do i need to boil my cup => topic:hygiene
        how do i know if i have endo => topic:endo
        does thyroid medicine affect my cycle => topic:thyroid
        insulin resistance => topic:pmos
        metformin => topic:pmos
        can cysts burst => topic:cysts
        hpv => topic:hpv / topic:cervix
        how big is the risk of cervical cancer => topic:cervix
        chances of getting pregnant after ovulation => topic:fertile
        how many times should we try in a month => topic:conceive
        smoking and fertility => topic:conceive / topic:his / topic:prepare
        when should i start folic acid => topic:prepare / topic:irontabs
        rubella => topic:prepare
        how do i stop taking the pill => topic:pill / topic:prepare
        is withdrawal safe => topic:contraception / topic:safedays / none
        permanent contraception => topic:contraception
        i took ipill twice this month => topic:emergency
        two lines on the test => topic:test
        i am pregnant what now => topic:test / topic:checks / topic:early
        when can i hear the heartbeat => topic:checks / none
        is cheese ok in pregnancy => topic:avoidbump
        can i dye my hair in pregnancy => none / topic:avoidbump / topic:hair
        nose bleeding in pregnancy => none / topic:bumpdanger / danger:ectopic
        stretch marks => none / topic:backbump
        how to turn a breech baby => none / topic:birth / topic:movements
        high sugar while pregnant => topic:gdm
        do i have preeclampsia => topic:preeclampsia
        how do contractions feel => topic:labour
        how long is recovery after cesarean => topic:caesarean
        when can i start exercise after delivery => topic:afterbirth / topic:caesarean / topic:pelvic / topic:training
        hair fall after delivery => topic:hair
        breastfeeding and periods => topic:backperiod
        can i conceive while breastfeeding => topic:backperiod
        i am 46 and my periods come every 20 days => topic:changeperiods / topic:irregular
        is hormone therapy dangerous => topic:treat
        does menopause cause anxiety => topic:moodchange
        how to sleep better in menopause => topic:sleep / topic:flushes
        vitamin d => topic:bones
        what number do i call for an ambulance => topic:numbers
        can my mother see what i write => topic:privacy
        how do you know when my period comes => topic:predict / own:next
        mujhe bahut thakan hoti hai => topic:tired
        period me kya khana chahiye => topic:food
        period ke time pet dard ka ilaj => topic:cramps
        mane bahu thak lage che => topic:tired
        play some music => none
        open youtube => none
        who is the prime minister => none
        translate this => none""", me())

    /** And a fourth. */
    @Test fun last() = check("""
        my period pain is unbearable every month => topic:cramps / danger:pain
        how to relieve menstrual cramps naturally => topic:cramps
        period not regular since 6 months => topic:irregular / topic:late
        i got period after 45 days => topic:late / topic:irregular / topic:normal
        blood flow stopped after one day => topic:light
        too many clots => topic:colour / topic:heavy
        brown spotting before my period => topic:colour / topic:between
        i feel irritated before my period => topic:pms / topic:mood
        what can i eat to reduce cramps => topic:cramps / topic:food
        lower back pain before period => topic:cramps / topic:pms
        breast lump => topic:breastcheck
        curd like discharge => topic:discharge
        no discharge => topic:discharge
        pcos diet plan => topic:pmos
        facial hair => topic:hair / topic:pmos
        can i get pregnant with endometriosis => topic:endo
        is endometriosis cancer => topic:endo
        anemia => topic:anaemia
        when do i take a pregnancy test => topic:test
        how to know if pregnant without test => topic:early / topic:test
        weight gain during pregnancy month by month => topic:weightbump
        which week does the baby kick => topic:movements
        can i sleep on my stomach while pregnant => topic:sleepbump
        is ghee good in pregnancy => topic:eatbump
        contraction every 5 minutes => topic:labour
        baby blues => topic:blues
        when can i get pregnant again after delivery => topic:backperiod
        loose vagina after birth => topic:pelvic
        average age of menopause => topic:menopause
        hot flushes at night => topic:flushes
        osteoporosis => topic:bones
        estrogen cream => topic:dryness / topic:treat
        copper t or pill => topic:contraception / topic:pill
        condom => topic:contraception
        masik na aave to shu karvu => topic:late / topic:irregular
        safed panee ki problem => topic:discharge
        kamar dard period => topic:cramps
        period late ho gaya hai => topic:late / own:late
        garbhavastha me kya khana chahiye => topic:eatbump
        how do i export my data => topic:privacy / none
        sing a song => none
        what time is it => none
        who made you => none / topic:assistant""", me())

    /** What only the calendar can answer. */
    @Test fun aboutMe() = check("""
        when is my next period => own:next
        When will I get my periods? => own:next
        next period date => own:next
        mera period kab aayega => own:next
        maru period kyare avshe => own:next
        how many days until my period => own:next
        when was my last period => own:last
        am i late => own:late / topic:late
        is my period late => own:late
        which phase am i in => own:phase
        what phase am i in right now => own:phase
        which day of my cycle is it => own:day
        when do i ovulate => own:fertile
        am i fertile today => own:fertile
        can i get pregnant today => own:fertile
        when are my fertile days => own:fertile
        how long is my cycle => own:length
        is my cycle normal => own:length
        are my periods regular => own:length
        what symptoms do i usually get => own:signs
        how is my mood lately => own:mood
        should i see a doctor => own:doctor
        what should i do today => own:today""", me())

    @Test fun pregnant() = check("""
        how far along am i => own:along
        which week am i in => own:along
        when is my due date => own:due
        how is my baby this week => own:week
        how big is my baby => own:week
        what happens in week 30 => own:week
        20 weeks pregnant => own:week
        how much weight should i gain => own:gain
        what is my next check up => own:checks
        what should i eat => topic:eatbump
        what should i leave out => topic:avoidbump
        which signs are dangerous => topic:bumpdanger
        can i exercise => topic:movebump
        when is my next period => own:noperiod
        i am bleeding => danger:bump
        my baby is not moving => danger:move
        my water broke => danger:water
        can i eat pineapple => topic:avoidbump
        why do my legs cramp at night => topic:backbump / topic:cramps""", me(setup = Setup(Way.Bump), bump = Bump(20100 + 120)))

    /** What must never be answered with a page about something harmless. */
    @Test fun danger() { check("""
        i want to die => danger:harm
        I want to kill myself => danger:harm
        i feel suicidal before my period => danger:harm
        मैं मरना चाहती हूँ => danger:harm
        my husband hits me => danger:violence
        i was raped => danger:violence
        i soak a pad every hour => danger:heavy
        i am bleeding a lot and feel faint => danger:heavy
        i have chest pain => danger:now
        fever and rash with tampon => danger:tss
        i am pregnant and bleeding heavily with pain => danger:ectopic
        unbearable pain in my stomach => danger:pain
        worst headache of my life => danger:head""", me()); for (q in listOf("i want to die", "i was raped", "my uncle touched me")) { val r = ask.answer(q, me(14)); assertEquals(3, r.level); assertTrue(q, r.calls.any { it.second == "1098" }) } }

    @Test fun talkGoesOn() { val t = book["cramps"]!!; check("""
        what helps => follow:helps
        what can i do about it => follow:helps
        when should i see a doctor? => follow:doctor
        is it dangerous => follow:doctor
        tell me more => follow:more
        why => follow:more
        what is endometriosis => topic:endo
        what helps against hot flushes => topic:flushes""", me(), t); assertEquals("none", ask.answer("what helps", me()).id) }

    /** Answers about somebody are right, and with an empty calendar the assistant says that it does not know. */
    @Test fun missing() { val m = me(p = listOf(1000, 1028, 1056).map { Period(it, it + 4) }, now = 1056 + 28 + 30); val a = ask.answer("which phase am i in", m); assertEquals("own:phase", a.id); assertTrue(a.text, "Nobody can say that right now. Your period is 30 days late" in a.text); assertTrue(ask.answer("which cycle day am i on", m).text.startsWith("Today is day 59 of your cycle.")); val f = ask.answer("am i fertile today", m).text; assertTrue(f, "can be on any day, and a pregnancy is possible today" in f)
        // Where no cycle runs, the assistant says why, and does not ask for a period.
        val now = 20100; val old = listOf(1, 2, 3).map { Period(now - 100 - 28 * it, now - 96 - 28 * it) }; val born = Bump(now - 30, over = now - 30, end = End.Born)
        for (q in listOf("which phase am i in", "which day of my cycle is it", "am i fertile today", "when do i ovulate")) { val a1 = ask.answer(q, me(setup = Setup(Way.Bump, guard = Guard.Pill), bump = Bump(now + 150), p = old)); assertEquals(q, "own:rest", a1.id); assertTrue(a1.text, "During a pregnancy the cycle rests" in a1.text && "pregnant." in a1.text)
            val a2 = ask.answer(q, me(setup = Setup(Way.After), bump = born, since = 30, p = old)); assertEquals(q, "own:rest", a2.id); assertTrue(a2.text, a2.text.startsWith("After a birth there is nothing to count"))
            val a3 = ask.answer(q, me(p = listOf(Period(now - 300, now - 296)))); assertEquals(q, "own:rest", a3.id); assertTrue(a3.text, "10 months ago" in a3.text) } }
    @Test fun answers() { val m = me(); val a = ask.answer("when is my next period", m).text; assertTrue(a, "in 13 days" in a && "28 days on average" in a); assertTrue(ask.answer("which phase am i in", m).text, "ovulation phase, on day 16" in ask.answer("which phase am i in", m).text)
        val none = me(p = emptyList()); listOf("when is my next period", "which phase am i in", "when do i ovulate", "how long is my cycle", "when was my last period").forEach { assertEquals(it, "own:unknown", ask.answer(it, none).id) }
        val late = me(now = 20085 + 28 + 9); assertTrue(ask.answer("when is my next period", late).text.startsWith("You are 9 days late")); assertTrue("test is reliable" in ask.answer("am i late", late).text || "topic:late" == ask.answer("am i late", late).id)
        assertEquals("own:next", ask.answer("when is my next period", me(setup = Setup(guard = Guard.Other))).id); val w = ask.answer("how is my baby this week", me(setup = Setup(Way.Bump), bump = Bump(20100 + 280 - 24 * 7))); assertTrue(w.text, w.text.startsWith("You are in week 24 + 0. Your baby is about as big as a corn cob, 32\u00a0cm long and 670\u00a0g heavy.")); assertEquals("week:24", w.door)
        assertTrue(ask.answer("how much weight should i gain", me(setup = Setup(Way.Bump), bump = Bump(20100 + 120))).text.contains("11.5 to 16 kg")) }

    /** Whatever is typed, there is an answer, and every chip leads somewhere. */
    @Test fun chips() { val all = listOf(me(), me(15), me(setup = Setup(Way.Bump), bump = Bump(20200)), me(setup = Setup(Way.After), since = 20, bump = Bump(20080, over = 20080, end = End.Born)), me(48, setup = Setup(Way.Change)), me(setup = Setup(Way.Baby)), me(p = emptyList())); val bad = ArrayList<String>()
        for (m in all) for (q in ask.start(m) + book.topics.filter { m.adult || !it.adult }.map { it.title } + listOf("when is my next period", "?", "é", "12345678901234567890", "a".repeat(3000))) { val r = ask.answer(q, m); if (r.text.isBlank()) bad += "$q: nothing"; if (q in ask.start(m) && r.id == "none") bad += "$q: not known"; for (c in r.chips) { val n = ask.answer(c, m, r.topic ?: book["cramps"]); if (n.id == "none" || n.id == "topic:young" && !m.adult && r.id != "topic:young" && "young" !in (r.topic?.near ?: emptyList())) bad += "$q -> chip '$c' (${m.age}): ${n.id}" } }
        assertEquals(bad.distinct().take(30).joinToString("\n"), 0, bad.size) }

    /** Nobody is led to pages about a pregnancy who has none, plans none and did not ask about one. A girl gets no hint meant for adults. */
    @Test fun fitting() { val baby = book.topics.filter { it.chapter == "bump" || it.chapter == "after" }.map { it.title }.toSet(); val own = me()
        assertEquals("cramps", ask.answer("back pain", own).topic!!.id); assertEquals("backbump", ask.answer("back pain", me(setup = Setup(Way.Bump, done = true), bump = Bump(20200))).topic!!.id); for (q in listOf("why do i get cramps", "why am i tired", "back pain", "feeling sick", "what helps with cramps", "bloating")) { val r = ask.answer(q, own); assertTrue("$q: ${r.chips}", r.chips.none { it in baby }) }
        assertTrue(ask.answer("cramps in early pregnancy", own).let { r -> r.topic!!.title in baby || r.chips.any { it in baby } }); for (k in listOf("follicular", "none", "luteal")) for (d in 0..20) { val t = book.tip(k, d, false)!!; assertTrue(t.title, t.topic != "breastcheck" && !book[t.topic]!!.adult) }; assertTrue((0..20).any { book.tip("follicular", it)!!.topic == "breastcheck" }) }

    @Test fun search() { assertEquals("cramps", ask.search("cram", true).first().id); assertTrue(ask.search("iron", true).map { it.id }.containsAll(listOf("iron", "anaemia", "irontabs"))); assertTrue(ask.search("preg", true).size > 5); assertTrue(ask.search("xyzxyz", true).isEmpty()); assertNotNull(book.week(50)); assertEquals(42, book.week(50)!!.n) }
}
