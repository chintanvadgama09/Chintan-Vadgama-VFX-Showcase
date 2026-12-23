package cvapps.startrack.data

/** The languages the voice speaks. The screens stay in English. */
enum class Lang(val label: String, val own: String, val tag: String) { En("English", "English", "en-IN"), Hi("Hindi", "हिन्दी", "hi-IN"), Gu("Gujarati", "ગુજરાતી", "gu-IN") }

/** Something the voice says, in every language. Without a Gujarati text the Hindi one is written in Gujarati letters, which is right for the names of poses and dances: they are the same words. */
class Spoken(val en: String, val hi: String, val gu: String = Speak.gujarati(hi)) {
    fun of(l: Lang) = when (l) { Lang.En -> en; Lang.Hi -> hi; Lang.Gu -> gu }
    operator fun plus(o: Spoken?) = if (o == null) this else Spoken("$en. ${o.en}", "$hi. ${o.hi}", "$gu. ${o.gu}")
    companion object {
        /** The name of a move. In the gym everybody says "push-ups", so those stay as they are and the voice reads them with its own accent. Poses are said in Sanskrit and in English. */
        fun of(e: Ex) = when (e.mode) { Mode.Yoga -> Spoken(if (e.aka.isEmpty() || e.aka == e.name) e.name else "${e.name}. ${e.aka}", e.hi.ifEmpty { e.name }); Mode.Dance -> Spoken(e.name, e.hi.ifEmpty { e.name }); Mode.Gym -> Spoken(e.name, e.name, e.name) }
    }
}

object Speak {
    /** Devanagari in Gujarati letters. The two scripts have the same letters in the same order, so each one is a fixed step away. Dots under letters do not exist in Gujarati, and it writes the nasal sign one way only. */
    fun gujarati(s: String) = buildString { for (c in s) when (c) { '\u093C' -> {}; '\u0901' -> append('\u0A82'); '\u0964' -> append('.'); in '\u0958'..'\u095F' -> append("કખગજડઢફય"["\u0958\u0959\u095A\u095B\u095C\u095D\u095E\u095F".indexOf(c)]); in '\u0902'..'\u096F' -> append(c + 0x180); else -> append(c) } }

    val NEXT = Spoken("Next", "अगला", "હવે"); val AGAIN = Spoken("Once more", "एक बार और", "ફરી એક વાર"); val OTHER = Spoken("Now the other side", "अब दूसरी तरफ़", "હવે બીજી બાજુ"); val RIGHT = Spoken("Right side", "दाईं ओर", "જમણી બાજુ")
    val IN = Spoken("Breathe in", "साँस लें", "શ્વાસ લો"); val OUT = Spoken("Breathe out", "साँस छोड़ें", "શ્વાસ છોડો"); val HOLD = Spoken("Hold", "रोकें", "રોકો"); val HUM = Spoken("Hum", "गुंजन करें", "ગુંજન કરો")
    val INL = Spoken("In, left", "बाईं नासिका से साँस लें", "ડાબી નાસિકાથી શ્વાસ લો"); val INR = Spoken("In, right", "दाईं नासिका से साँस लें", "જમણી નાસિકાથી શ્વાસ લો"); val OUTL = Spoken("Out, left", "बाईं नासिका से साँस छोड़ें", "ડાબી નાસિકાથી શ્વાસ છોડો"); val OUTR = Spoken("Out, right", "दाईं नासिका से साँस छोड़ें", "જમણી નાસિકાથી શ્વાસ છોડો")
    val PUMP = Spoken("Short breaths out", "छोटी साँसें बाहर छोड़ें", "ટૂંકા શ્વાસ બહાર છોડો"); val STRONG = Spoken("Strong breaths, in and out", "ज़ोर से साँस लें और छोड़ें", "જોરથી શ્વાસ લો અને છોડો"); val NORMAL = Spoken("Breathe normally", "सामान्य साँस लें", "સામાન્ય શ્વાસ લો")
    val SOFT = Spoken("Relax your shoulders and keep breathing", "कंधे ढीले रखें, साँस लेते रहें", "ખભા ઢીલા રાખો, શ્વાસ લેતા રહો"); val STEADY = Spoken("Look at one point and keep breathing", "एक जगह देखें, साँस लेते रहें", "એક જગ્યાએ જુઓ, શ્વાસ લેતા રહો")
    val RELEASE = Spoken("Slowly come back", "धीरे से वापस आएँ", "ધીમેથી પાછા આવો"); val TEN = Spoken("Ten seconds more", "दस सेकंड और", "દસ સેકન્ડ વધુ"); val WAKE = Spoken("Slowly move your fingers and toes", "धीरे-धीरे हाथ और पैर की उँगलियाँ हिलाएँ", "ધીમે ધીમે હાથ અને પગની આંગળીઓ હલાવો")
    val LEARN = Spoken("Slowly first", "पहले धीरे-धीरे", "પહેલાં ધીમે ધીમે"); val FULL = Spoken("Now with the beat", "अब ताल के साथ", "હવે તાલ સાથે"); val COUNT = Spoken("Five, six, seven, eight", "पाँच, छह, सात, आठ", "પાંચ, છ, સાત, આઠ"); val BREATHER = Spoken("Take a breather and drink something", "थोड़ा रुकें और पानी पिएँ", "થોડું થોભો અને પાણી પીઓ")
    val CHEER = listOf(Spoken("Lovely", "बहुत बढ़िया", "ખૂબ સરસ"), Spoken("Keep going", "चलते रहो", "ચાલુ રાખો"), Spoken("And smile", "और मुस्कुराओ", "અને સ્મિત કરો"), Spoken("Arms up", "हाथ ऊपर", "હાથ ઉપર"), Spoken("Loose shoulders", "कंधे ढीले", "ખભા ઢીલા"), Spoken("Feel the beat", "ताल को महसूस करो", "તાલ અનુભવો"))
    val REST = Spoken("Rest", "आराम करें", "આરામ કરો"); val DONE = Spoken("Well done. That was all of it.", "शाबाश! आपने पूरा कर लिया।", "શાબાશ! તમે પૂરું કર્યું."); val PAUSED = Spoken("Paused", "रुका हुआ", "થોભાવ્યું"); val TEST = Spoken("Hello! This is how I sound.", "नमस्ते! मेरी आवाज़ ऐसी है।", "નમસ્તે! મારો અવાજ આવો છે.")
    /** The gym between two sets: what comes, how often and how heavy. */
    fun set(i: Item, set: Int, kg: Float, reps: Int): Spoken { val e = i.e; val w = if (kg > 0) Coach.kg(kg) else ""; val n = Spoken.of(e); val timed = e.timed || e.minutes
        val en = "Set ${set + 1} of ${i.sets}. $reps ${if (e.minutes) "minutes" else e.word}" + (if (e.sides) " each side" else "") + if (w.isEmpty()) "" else ", $w kilos"
        val hi = "सेट ${set + 1}। $reps " + (if (e.minutes) "मिनट" else if (timed) "सेकंड" else "बार") + (if (e.sides) ", दोनों तरफ़" else "") + if (w.isEmpty()) "" else ", $w किलो"
        val gu = "સેટ ${set + 1}. $reps " + (if (e.minutes) "મિનિટ" else if (timed) "સેકન્ડ" else "વાર") + (if (e.sides) ", બંને બાજુ" else "") + if (w.isEmpty()) "" else ", $w કિલો"
        return if (set == 0) n + Spoken(en, hi, gu) else Spoken(en, hi, gu) }
    fun number(n: Int) = Spoken("$n", "$n", "$n")

    /** Yoga nidra: a walk through the body, spread over the minutes there are. */
    val NIDRA = listOf(
        Spoken("Lie still and close your eyes. You have nothing to do now.", "शांत लेट जाएँ और आँखें बंद करें। अब कुछ नहीं करना है।", "શાંત સૂઈ જાઓ અને આંખો બંધ કરો. હવે કંઈ કરવાનું નથી."),
        Spoken("Follow your breath, in and out.", "अपनी साँस को आते और जाते देखें।", "તમારા શ્વાસને આવતો અને જતો જુઓ."),
        Spoken("Feel your right hand. Let it get heavy.", "अपने दाएँ हाथ को महसूस करें। उसे भारी होने दें।", "તમારા જમણા હાથને અનુભવો. તેને ભારે થવા દો."),
        Spoken("Your right arm and shoulder. Heavy and warm.", "दायाँ हाथ और कंधा। भारी और गर्म।", "જમણો હાથ અને ખભો. ભારે અને હૂંફાળો."),
        Spoken("Your left hand. Let it get heavy.", "अपने बाएँ हाथ को महसूस करें। उसे भारी होने दें।", "તમારા ડાબા હાથને અનુભવો. તેને ભારે થવા દો."),
        Spoken("Your left arm and shoulder. Heavy and warm.", "बायाँ हाथ और कंधा। भारी और गर्म।", "ડાબો હાથ અને ખભો. ભારે અને હૂંફાળો."),
        Spoken("Your right foot, your calf, your thigh. Let them sink.", "दायाँ पैर, पिंडली, जाँघ। उन्हें ढीला छोड़ दें।", "જમણો પગ, પિંડી, સાથળ. તેમને ઢીલા છોડી દો."),
        Spoken("Your left foot, your calf, your thigh. Let them sink.", "बायाँ पैर, पिंडली, जाँघ। उन्हें ढीला छोड़ दें।", "ડાબો પગ, પિંડી, સાથળ. તેમને ઢીલા છોડી દો."),
        Spoken("Your belly rises and falls by itself.", "आपका पेट अपने आप उठता और गिरता है।", "તમારું પેટ આપમેળે ઊંચું અને નીચું થાય છે."),
        Spoken("Your chest is wide and quiet.", "आपकी छाती खुली और शांत है।", "તમારી છાતી ખુલ્લી અને શાંત છે."),
        Spoken("The whole length of your back rests on the floor.", "आपकी पूरी पीठ ज़मीन पर आराम कर रही है।", "તમારી આખી પીઠ જમીન પર આરામ કરે છે."),
        Spoken("Your neck and throat are soft.", "गर्दन और गला ढीले हैं।", "ગરદન અને ગળું ઢીલાં છે."),
        Spoken("Your jaw, your cheeks, your forehead. All of it lets go.", "जबड़ा, गाल, माथा। सब ढीला छोड़ दें।", "જડબું, ગાલ, કપાળ. બધું ઢીલું છોડી દો."),
        Spoken("Your whole body is resting. Stay with the quiet.", "पूरा शरीर आराम कर रहा है। इस शांति में रहें।", "આખું શરીર આરામ કરે છે. આ શાંતિમાં રહો."),
        Spoken("Hear the sounds around you again. Take a deeper breath.", "आसपास की आवाज़ें सुनें। एक गहरी साँस लें।", "આસપાસના અવાજો સાંભળો. એક ઊંડો શ્વાસ લો."),
        Spoken("Slowly move your fingers and toes. Turn to one side and sit up when you are ready.", "धीरे-धीरे उँगलियाँ हिलाएँ। करवट लें और जब तैयार हों, बैठ जाएँ।", "ધીમે ધીમે આંગળીઓ હલાવો. પડખું ફરો અને તૈયાર હો ત્યારે બેસી જાઓ."))
}
