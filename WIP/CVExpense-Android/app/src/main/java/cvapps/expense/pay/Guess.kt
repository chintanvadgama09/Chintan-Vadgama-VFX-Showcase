package cvapps.expense.pay

/** A first idea of what a payment was for, from the shop's name alone. What you choose yourself always wins over this. */
object Guess {
    class Brand(val name: String?, val cat: String)

    // name = as it should read in the list; null when the words only hint at a kind of shop
    private val BRANDS = ("""
        food: Swiggy, Zomato, Domino's=domino, McDonald's=mcdonald, KFC=\bkfc\b, Burger King, Pizza Hut=pizza ?hut, Starbucks, Chaayos=chaayos, Chai Point=chai ?point, Haldiram's=haldiram, EatClub=eat ?club, EatSure=eat ?sure, Faasos, Subway=\bsubway\b, Barbeque Nation=barbeque, Baskin Robbins=baskin, Third Wave Coffee=third ?wave, Blue Tokai=blue ?tokai, Magicpin
        groceries: Swiggy Instamart=instamart, Blinkit=blinkit|grofers, Zepto=\bzepto, BigBasket=big ?basket|innovative retail, DMart=\bd-?mart\b|avenue supermart|avenue e-?com, JioMart=jio ?mart, Reliance Fresh=reliance (?:fresh|smart|retail), Country Delight, Milkbasket, Amul, Mother Dairy, Licious, More Supermarket=more (?:super|retail), Nature's Basket=natures? basket, Star Bazaar=star ?bazaa?r, Spencer's=spencers?
        transport: Uber=\buber, Ola=\bola\b|ani technologies, Rapido=rapido|roppen, IRCTC=irctc|indian railway, Namma Yatri=namma ?yatri, BluSmart=blu ?smart, Delhi Metro=dmrc|delhi metro, Metro=metro (?:rail|card)|\bgmrc\b|\bbmrcl\b, FASTag=fastag|\bnetc\b, Chalo=\bchalo\b, GSRTC=gsrtc, MSRTC=msrtc, Yulu=\byulu\b, Park+=park ?\+|parkplus
        fuel: HP Petrol=hindustan petroleum|hpcl|\bhp pay, Indian Oil=indian ?oil|\biocl?\b, Bharat Petroleum=bharat petrol|bpcl, Shell=\bshell\b, Nayara=nayara, Jio-bp=jio ?-?bp
        shopping: Amazon Pay=amazon ?pay, Amazon=amazon|amzn, Flipkart, Myntra, Ajio=\bajio\b, Meesho, Nykaa=nykaa|fsn e-?comm, Croma=\bcroma\b|infiniti retail, Reliance Digital=reliance digital, Decathlon, IKEA=\bikea\b, Zara=\bzara\b, H&M=\bh ?& ?m\b, Westside, Zudio, Max Fashion=max fashion, Pantaloons, Lenskart, Snapdeal, Tata CLiQ=tata ?cliq, Shoppers Stop, Lifestyle=lifestyle inter, Trends=reliance trends, Titan, Miniso, FirstCry=first ?cry
        bills: Airtel, Jio=\bjio\b(?!mart)|reliance jio, Vi=vodafone|\bvi postpaid|\bvi prepaid, BSNL=\bbsnl\b, ACT Fibernet=\bact fiber|atria conv, Tata Power=tata power, Torrent Power=torrent power, Adani Electricity=adani elec, Adani Gas=adani (?:total )?gas, Gujarat Gas=gujarat gas, BESCOM=bescom, MSEDCL=msedcl|mahavitaran, Tata Play=tata (?:play|sky), Dish TV=dish ?tv, Indane=indane|indian gas, LIC=\blic\b|life insurance corp, Hathway, DGVCL=[dmpu]gvcl
        subs: Netflix, Spotify, YouTube=youtube, JioHotstar=hotstar, Prime Video=prime ?video, SonyLIV=sony ?liv, ZEE5=zee ?5, Apple=apple (?:media|services|india|com)|itunes, Google Play=google ?play, Google One=google ?one, Google=google (?:india|cloud|services|digital), iCloud=icloud, Audible, Kuku FM=kuku ?fm, Adobe=\badobe\b, Microsoft, OpenAI=openai|chatgpt, Claude=anthropic, Canva=\bcanva\b, Notion=\bnotion\b, LinkedIn
        health: Apollo Pharmacy=apollo, PharmEasy=pharm ?easy, Tata 1mg=1 ?mg, MedPlus=med ?plus, Netmeds, Practo, Dr Lal PathLabs=lal ?path, Thyrocare, Wellness Forever=wellness forever, Medanta, Fortis=\bfortis\b, Star Health
        fun: BookMyShow=book ?my ?show|bigtree, PVR INOX=\bpvr\b|\binox\b, Cinépolis=cinepolis, Steam=steam ?(?:games|purchase)|valve, PlayStation, Dream11=dream ?11, District=\bdistrict\b, Smaaash, Wonderla
        travel: MakeMyTrip=make ?my ?trip|\bmmt\b, Goibibo=goibibo|\bibibo\b, OYO=\boyo\b|oravel, IndiGo=\bindigo\b|interglobe, Air India=air ?india, Akasa Air=\bakasa\b, SpiceJet, redBus=red ?bus, Yatra=yatra ?online, Cleartrip, Airbnb, Booking.com=booking ?\.? ?com, ixigo, EaseMyTrip=ease ?my ?trip, AbhiBus=abhi ?bus, Agoda, Zoomcar
        education: Udemy, Coursera, Unacademy, BYJU'S=\bbyju, Physics Wallah=physics ?wallah, upGrad=\bupgrad\b, Crossword=crossword
        care: Urban Company=urban ?company|urban ?clap, Cult.fit=\bcult|curefit, Looks Salon=looks salon, Lakmé Salon=lakme, Naturals, Gold's Gym=golds? gym, Anytime Fitness
        home: NoBroker=no ?broker, MyGate=my ?gate, Livspace, Pepperfry, Home Centre=home ?cent(?:re|er), Asian Paints, Wakefit
        gifts: FNP=ferns|\bfnp\b, IGP=\bigp\b, Archies, Tanishq
    """).lines().filter { ':' in it }.flatMap { line ->
        val cat = line.substringBefore(':').trim()
        line.substringAfter(':').split(", ").map { it.trim() }.filter { it.isNotEmpty() }.map { e ->
            val name = e.substringBefore('='); val rx = if ('=' in e) e.substringAfter('=') else "\\b" + Regex.escape(name.lowercase())
            Regex(rx, RegexOption.IGNORE_CASE) to Brand(name, cat)
        }
    }
    // the order matters where words overlap: "medical store" is a pharmacy before it is a store
    private val WORDS = listOf(
        "health" to """medic|pharma|chemist|clinic|hospital|\bdr\b|doctor|dental|dentist|patholog|diagnost|\blabs?\b|physio|optic|\bdawa""",
        "fuel" to """petrol|diesel|\bfuel|filling stat|\bcng\b|gas stat|\bpump\b""",
        "food" to """\bchai\b|\btea\b|coffee|\bcafe|caf[eé]|restaurant|\bresto|dhaba|bakery|\bbakers?\b|sweet|mithai|farsan|juice|pizza|burger|biryani|\bfoods?\b|kitchen|canteen|\bmess\b|snack|ice ?cream|\bdosa|idli|\bpan ?shop|\bpaan|\bbhel|vada ?pav|\brolls?\b|\bmomo|tiffin|caterer|lunch|dinner|breakfast|\bbar\b|\bpub\b""",
        "groceries" to """grocer|kirana|provision|super ?market|\bmart\b|dairy|\bmilk|vegetable|\bsabzi|\bfruits?\b|general store|departmental|\bration|\beggs?\b|\bmeat|\bfish|chicken|\bbread\b""",
        "transport" to """\btaxi|\bcabs?\b|\bauto\b|rickshaw|\bbus\b|\bmetro\b|railway|\btrain\b|parking|\btoll\b|travels\b""",
        "care" to """salon|saloon|parlou?r|\bspa\b|barber|hair ?cut|\bgym\b|fitness|beauty|\byoga""",
        "bills" to """electric|\bpower\b|water bill|broadband|recharge|postpaid|prepaid|insurance|\bgas\b|\bdth\b|municipal|\btax\b|wifi|\bbill\b""",
        "home" to """\brent\b|society|maintenance|furniture|hardware|plumb|laundry|dry ?clean|\bmaid\b|apartment|housing""",
        "education" to """school|college|universit|tuition|academy|institute|classes|coaching|stationer|\bbooks?\b|\bexam""",
        "travel" to """\bhotels?\b|resort|guest ?house|\bhostel|tours?\b|airline|flight|\blodge""",
        "fun" to """cinema|movie|theat(?:re|er)|gaming|\bgames?\b|\bclub\b|turf|\bpark\b|concert""",
        "shopping" to """fashion|garment|textile|cloth|foot ?wear|\bshoes?\b|jewel|mobile|electronic|\bmall\b|boutique|\bstores?\b|\bshop\b|\btraders?\b|cosmetic""",
        "gifts" to """\bgifts?\b|flower|florist|donation|temple|mandir|trust\b|foundation""",
        "subs" to """subscription|\bott\b|autopay""",
    ).map { (c, r) -> Regex(r, RegexOption.IGNORE_CASE) to c }

    fun brand(s: String): Brand? = if (s.length < 2) null else BRANDS.firstOrNull { it.first.containsMatchIn(s) }?.second
    /** The category these words point to, or null when they could be anything. */
    fun cat(s: String): String? = if (s.length < 3) null else brand(s)?.cat ?: WORDS.firstOrNull { it.first.containsMatchIn(s) }?.second
}
