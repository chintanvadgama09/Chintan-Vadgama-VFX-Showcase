package cvapps.expense.pay

// Turns the text of a bank message, a bank email or a payment app's notification into a payment, or into nothing.
// Plain Kotlin on purpose: every wording it has to understand is in src/test/…/ReaderTest.kt and runs without a phone.
// When in doubt it says no. A missed payment is typed in by hand; a made-up one would quietly spoil the totals.

enum class Kind { UPI, CARD, OTHER }
enum class Via { SMS, MAIL, APP }

/** [back]: the bank returned this money (a reversal), so the payment it belongs to should go. */
class Pay(val amount: Double, val payee: String, val vpa: String, val ref: String, val kind: Kind, val back: Boolean = false) {
    /** What the payee is remembered by, however the bank spells it that day. */
    val key: String get() = key(payee.ifEmpty { vpa })
    override fun toString() = "$amount|$payee|$vpa|$ref|$kind${if (back) "|back" else ""}"
    companion object { fun key(s: String) = s.lowercase().filter { it.isLetterOrDigit() || it == '@' }.take(40) }
}

object Reader {
    private fun rx(s: String) = Regex(s, RegexOption.IGNORE_CASE)
    private const val M = """(?<![a-z])(?:rs|inr|₹)\s*[.:]?\s*([\d,]+(?:\.\d{1,2})?)"""
    private const val END = """(?=\s*¶|\s+(?:on|via|from|using|ref|rrn|upi|dated|avl|avail|not you|if not)\b|[.;,(]\s|[.;,]?$|\s\()"""

    // ── what is never a payment that just happened ────────────
    private val SAFE_WORDS = rx("""(?:never|do not|don'?t|not to)\s+share[^.]*""") // "Never share your OTP" at the end of a real alert
    private val NO = rx(
        """\botp\b|one[- ]time pass|verification code|\brequest(?:ed|ing|s)?\b(?!\s*(?:id|no))|collect request|will be (?:debited|deducted|charged|paid)|to be (?:debited|deducted)|\bscheduled\b|\bupcoming\b""" +
            """|\bis due\b|\bdue (?:on|date|by)\b|\boverdue\b|\breminder\b|\bdeclined\b|\bfail(?:ed|ure)?\b|\bunsuccessful|\bcould not\b|\bnot processed\b|\binsufficient\b|\bpending\b|\bin progress\b|\bon hold\b""" +
            """|mandate[^.]{0,60}\b(?:created|registered|set up|approved|activated|revoked|cancelled|paused)\b|\bpre-?approved\b|\bapply now\b|\beligible\b""",
    )
    private val ADS = rx("""cash ?back|\boffers?\b|\bwin\b|\bwon\b|\bearn|\breward|\bcoupon|\bvoucher|\bscratch|\bhurry\b|\brefer\b|\bdiscount|\bloan\b|\bsale\b|\bpay now\b|\bup ?to\b|\bflat\b|\d%""")
    private val OUT = rx("""\b(?:debited|deducted|spent|withdrawn|sent|paid|trf|transferred)\b|\bdr\.?\s+from\b""")
    private val IN = rx("""\b(?:credited|received|deposited|refund(?:ed)?|revers(?:ed|al))\b|\b(?:paid|sent)\s+you\b|\bto you\b""")
    private val BACK = rx("""\brevers(?:ed|al)\b|\brefund(?:ed)?\b""")
    private val ACCOUNT = rx("""(?:a/?c|acct|account|card)[^\d¶]{0,26}\d{3,}""")

    // ── the pieces ────────────────────────────────────────────
    private val MONEY = rx(M)
    private val SBI_MONEY = rx("""debited\s+(?:by|for|with)\s*([\d,]+(?:\.\d{1,2})?)\b""")
    private val NOT_THIS = rx("""(?:bal|balance|limit|lmt|avl|avbl|available)[a-z.:\s]{0,12}$""")
    private val REFS = listOf(rx("""UPI/(?:P2[A-Z]/)?(\d{12})(?!\d)"""), rx("""(?:ref(?:erence)?|refno|rrn|utr|upi|txn|transaction)(?:\s*(?:ref|no|number|id|reference|txn))*[\s.:#\-]*(?:is\s*[:\-]?\s*)?(\d{12})(?!\d)"""))
    private const val VPA = """[\w.\-]{2,}@[a-z][\w.\-]*"""
    private val PAYEE = listOf(
        rx("""UPI/(?:P2[A-Z]/)?\d{12}/([^/¶]+?)$END"""), // Axis
        rx("""\bto\s+VPA\s+($VPA)\s*\(?\s*([a-z][^()¶]*?)??\)?\s*(?=on\s+\d|\(?UPI|\bRef|\.|$)"""), // HDFC, older and by email
        rx("""\btowards\s+VPA\s+($VPA)\s*\(\s*([^()¶]+?)\s*\)"""),
        rx("""\d\s*;\s*([^;¶]+?)\s+credited"""), // ICICI
        rx("""\b(?:trf|transfer(?:red)?)\s+to\s+([^¶]+?)\s+ref"""), // SBI
        rx("""\bto\s+([^¶]+?)\s+(?:¶\s*)?on\s+\d{1,2}[/\-]"""), // HDFC
        rx("""\bto\s+([^¶]+?)\s+\d{1,2}[/\-]\d{1,2}[/\-]\d{2}"""), // HDFC autopay
        rx("""\bto\s+([^¶]+?)\s+(?:thru|via)\s+UPI"""), // PNB
        rx("""\btowards\s+([^¶]+?)$END"""),
        rx("""\bto:?\s*($VPA)"""),
        rx("""\b(?:sent|paid|transferred)\b[^¶]*?\bto\s+([^¶]+?)$END"""),
    )
    private val CARD_AT = listOf(
        rx("""\d{2}-[a-z]{3}-\d{2,4}\s+(?:on|at)\s+([^¶]+?)(?=\.\s|\.$|\s+av|\s*¶|$)"""), // ICICI
        rx("""\bat\s+([^¶]+?)(?=\s+on\s+\d|\s+av[a-z]*l\b|\.\s|\.$|;|\s*¶|\s+not you|$)"""),
        rx("""\d{2}:\d{2}:\d{2}(?:\s*IST)?\s*¶?\s*([^¶]+?)\s*(?:¶\s*)?(?=av[a-z]*l\b)"""), // Axis
    )
    /** What payment apps say when you have paid. Nothing looser, because the same apps also send a lot of advertising. */
    private val APP = listOf(
        rx("""^(?:you(?:'ve| have)?\s+)?(?:successfully\s+)?(?:paid|sent)\s+$M\s+(?:successfully\s+)?to\s+(?<w>[^¶]+?)$END"""),
        rx("""^$M\s+(?:has been\s+|was\s+|is\s+)?(?:successfully\s+)?(?:paid|sent|transferred)\s+(?:successfully\s+)?to\s+(?<w>[^¶]+?)$END"""),
        rx("""^(?:your\s+)?payment\s+of\s+$M\s+to\s+(?<w>[^¶]+?)\s+(?:was\s+|is\s+|has been\s+)?(?:successful|completed?|done|success)\b"""),
        rx("""^(?:your\s+)?payment\s+to\s+(?<w>[^¶]+?)\s+(?:of|for)\s+$M\s+(?:was\s+|is\s+|has been\s+)?(?:successful|completed?|done|success)\b"""),
        rx("""^(?:payment|transaction|transfer)\s+(?:is\s+|was\s+)?(?:successful|completed?|done)[!.:\s¶]*(?:you\s+)?(?:paid\s+|sent\s+)?$M\s+(?:was\s+|has been\s+)?(?:paid\s+|sent\s+)?(?:successfully\s+)?to\s+(?<w>[^¶]+?)$END"""),
        rx("""^(?:paid|sent)\s+(?:successfully\s+)?to\s+(?<w>[^¶]+?)\s*[:·¶\-]+\s*$M"""),
    )

    fun tidy(text: String) = text.replace('\u00A0', ' ').replace(Regex("[\u200B-\u200F\u202A-\u202E\u2066-\u2069]"), "").replace(Regex("\\s*[\\r\\n]+\\s*"), " ¶ ").replace(Regex("[ \\t]+"), " ").trim()
    private fun num(s: String) = s.replace(",", "").toDoubleOrNull() ?: 0.0
    private fun ok(v: Double) = v > 0 && v < 10_000_000

    /** [title] only matters for notifications, where "Payment successful" may stand above the rest. */
    fun read(text: String, via: Via, title: String = ""): Pay? {
        val s = tidy(text)
        if (s.length < 8 || s.length > 1200) return null
        if (NO.containsMatchIn(s.replace(SAFE_WORDS, "")) || via == Via.APP && NO.containsMatchIn(title)) return null
        if (via == Via.APP) {
            (app(s) ?: if (title.isNotEmpty()) app(tidy("$title\n$text")) else null)?.let { return it }
            if (ADS.containsMatchIn(s)) return null
        }
        return bank(s)
    }

    private fun app(s: String): Pay? {
        for (r in APP) {
            val m = r.find(s) ?: continue
            val amount = m.groupValues.drop(1).firstOrNull { g -> g.isNotEmpty() && g.all { it.isDigit() || it == ',' || it == '.' } }?.let(::num) ?: continue
            val (name, vpa) = who(m.groups["w"]?.value.orEmpty())
            if (!ok(amount) || Regex("^(?:you|your|win|get)\\b", RegexOption.IGNORE_CASE).containsMatchIn(m.groups["w"]?.value.orEmpty())) return null
            return Pay(amount, name, vpa, ref(s), Kind.UPI)
        }
        return null
    }

    private fun bank(s: String): Pay? {
        if (!ACCOUNT.containsMatchIn(s)) return null
        val out = OUT.find(s)?.range?.first ?: Int.MAX_VALUE; val inn = IN.find(s)?.range?.first ?: Int.MAX_VALUE
        val back = inn < out && BACK.containsMatchIn(s)
        if (inn <= out && !back) return null
        val amount = SBI_MONEY.find(s)?.let { num(it.groupValues[1]) }
            ?: MONEY.findAll(s).firstOrNull { m -> !NOT_THIS.containsMatchIn(s.substring((m.range.first - 24).coerceAtLeast(0), m.range.first)) }?.let { num(it.groupValues[1]) } ?: return null
        if (!ok(amount)) return null
        val upi = Regex("""\bUPI\b(?! (?:to|id)\b)|\bVPA\b|$VPA""", RegexOption.IGNORE_CASE).containsMatchIn(s.replace(Regex("(?i)block ?upi"), "")) || Regex("""(?i)^(?:amt )?sent\b.*\bfrom\b.*\ba/?c\b.*\bto\b.*\bref\b""").containsMatchIn(s)
        val card = !upi && Regex("(?i)\\bcard\\b").containsMatchIn(s) && !Regex("(?i)\\bwithdrawn\\b|\\batm\\b").containsMatchIn(s)
        val kind = if (upi) Kind.UPI else if (card) Kind.CARD else Kind.OTHER
        if (back) return Pay(amount, "", "", ref(s), kind, true)
        for (r in if (kind == Kind.CARD) CARD_AT + PAYEE else PAYEE) {
            val g = r.find(s)?.groupValues ?: continue
            val a = who(g[1]); val b = g.getOrNull(2)?.takeIf { it.isNotBlank() }?.let(::who)
            if (a.first.isEmpty() && a.second.isEmpty() && b == null) continue
            return Pay(amount, b?.first?.ifEmpty { a.first } ?: a.first, a.second, ref(s), kind)
        }
        return Pay(amount, "", "", ref(s), kind)
    }

    private fun ref(s: String): String { for (r in REFS) r.find(s)?.let { return it.groupValues[1] }; return "" }

    // ── names ─────────────────────────────────────────────────
    private val CODE = rx("""^(?:paytmqr|paytm[-.]|gpay-|bharatpe|vyapar|pos\.|ezetap|razorpay|q\d|pinelabs|mswipe|ombk|getepay|\d)""")
    private val LEGAL = rx("""(?:\s+|^)(?:pvt|private|ltd|limited|llp|inc|co|corp|india|technologies|services|enterprises?|solutions?)\.?$""")

    /** Name and UPI ID out of whatever stands where the payee should be. Shop QR codes have an ID but no name. */
    private fun who(raw: String): Pair<String, String> {
        val s = raw.replace("¶", " ").trim().trim('.', ',', '-', ':', '*', ' ', '(', ')')
        Regex(VPA, RegexOption.IGNORE_CASE).find(s)?.let { m ->
            val id = m.value.lowercase(); val rest = s.replace(m.value, " ").trim(' ', '(', ')', '-')
            if (rest.length > 2 && rest.any { it.isLetter() }) return pretty(rest) to id
            val user = id.substringBefore('@')
            return (if (CODE.containsMatchIn(user) || user.count { it.isDigit() } > user.length / 2) "" else pretty(user.replace(Regex("[._\\-\\d]+"), " "))) to id
        }
        if (Regex("(?i)^(?:a/?c|acct|account|your|beneficiary)\\b").containsMatchIn(s) || s.count { it.isLetter() } < 2) return "" to ""
        return pretty(s) to ""
    }

    fun pretty(raw: String): String {
        var s = raw.trim().replace(Regex("(?i)^(?:m/s|messrs|mr|mrs|ms|shri|smt)\\.?\\s+"), "").replace(Regex("\\s+"), " ")
        Guess.brand(s)?.name?.let { return it }
        repeat(3) { s = s.replace(LEGAL, "").ifEmpty { s } }
        if (s.any { it.isLowerCase() } && s.any { it.isUpperCase() }) return s.take(40).trim()
        return s.lowercase().split(' ').joinToString(" ") { w -> if (w.length <= 3 && w.none { it in "aeiou" }) w.uppercase() else w.replaceFirstChar { it.uppercase() } }.take(40).trim()
    }
}
