package cvapps.expense

import cvapps.expense.data.*
import org.junit.Assert.*
import org.junit.Test

/** Trips with friends: who may do what, the activity list, and the QR code of an invitation. */
class ShareTest {
    private val people = mapOf("o" to mapOf("name" to "Olga", "uid" to "O", "at" to 1), "a" to mapOf("name" to "Anu", "uid" to "A", "at" to 2), "m" to mapOf("name" to "Mia", "uid" to "M", "at" to 3, "upi" to "mia@ybl"), "r" to mapOf("name" to "Ravi", "at" to 4))
    private fun cost(by: String, u: String? = null, pay: Boolean = false) = buildMap { put("kind", if (pay) "pay" else "spend"); put("amount", 100); put("date", "2026-12-26"); put("by", by); put("createdAt", 5); if (pay) put("to", "r") else put("split", mapOf(by to 100)); if (u != null) put("u", u) }
    private val doc = mapOf("kind" to "trip", "name" to "Goa", "cur" to "INR", "owner" to "O", "code" to "ABCDEFGHJK", "uids" to listOf("O", "A", "M", "N"), "admins" to listOf("A"), "people" to people, "createdAt" to 1, "budget" to 5000,
        "items" to mapOf("io" to cost("o", "O"), "im" to cost("o", "M"), "iold" to cost("m"), "ip" to cost("m", "M", true)), "asks" to mapOf("Q" to mapOf("name" to "Quinn", "at" to 9)), "ask" to true,
        "log" to mapOf("x" to mapOf("u" to "N", "a" to "Nil", "at" to 10, "k" to "join", "id" to "N"), "y" to mapOf("u" to "M", "a" to "Mia", "at" to 20, "k" to "add", "id" to "im", "n" to "Chai", "v" to 100), "z" to mapOf("u" to "O", "a" to "Olga", "at" to 30, "k" to "from the future", "id" to "")))
    private fun seen(uid: String, more: Map<String, Any> = emptyMap()) = Trip.from(doc + more, "t", uid)!!
    private fun Trip.can() = items.filter(::canChange).map { it.id }.sorted().joinToString(" ")
    private fun Trip.out() = people.filter(::canRemove).joinToString(" ") { it.id }

    @Test fun whoMayChangeWhat() {
        assertEquals("im io iold ip", seen("O").can()); assertEquals("im io iold ip", seen("A").can())
        assertEquals("your own, and old ones you paid for", "im iold ip", seen("M").can()); assertEquals("", seen("N").can())
        assertTrue(seen("O").boss && seen("A").boss && !seen("M").boss && !seen("N").boss); assertTrue(seen("O").mineToEnd && !seen("A").mineToEnd)
        val over = mapOf("done" to true); assertEquals("only payments move in a finished trip", "ip", seen("O", over).can()); assertEquals("ip", seen("M", over).can()); assertEquals("", seen("N", over).can())
        assertEquals("nobody removes the owner, themselves or somebody in an expense", "m", seen("A").out()); assertEquals("a m", seen("O").out().split(" ").sorted().joinToString(" ")); assertEquals("", seen("M").out())
    }

    @Test fun waitingAndNameless() {
        val x = seen("O"); assertEquals("Quinn", x.asks.single().name); assertTrue(x.ask && !x.paused); assertEquals(5000.0, x.budget, 0.0); assertEquals("mia@ybl", x.mate("m")!!.upi)
        assertEquals(listOf("N"), x.nameless); assertEquals("Nil", x.nameless("N")); assertTrue(seen("N").unclaimed)
        // a trip from before all this
        val old = Trip.from(doc - listOf("admins", "asks", "ask", "log", "budget"), "t", "A")!!; assertFalse(old.boss); assertTrue(old.log.isEmpty()); assertEquals(0.0, old.budget, 0.0)
    }

    @Test fun activityInWords() {
        val x = seen("M"); assertEquals(listOf("z", "y", "x"), x.log.map { it.id })
        assertEquals("You added Chai, ${cash(100.0, "INR")}", x.tell(x.log[1])); assertEquals("Nil joined", x.tell(x.log[2])); assertEquals("Olga changed something", x.tell(x.log[0]))
        assertEquals("Mia added Chai, ${cash(100.0, "INR")}", seen("O").let { it.tell(it.log[1]) })
        val a = Act("i", "u".repeat(28), "n".repeat(90), 5, "add", "id", "x".repeat(200), 1.0).toMap(); assertEquals(40, (a["a"] as String).length); assertEquals(80, (a["n"] as String).length)
    }

    @Test fun whatIsWritten() {
        val c = Cost.from("c", cost("o", "M"))!!; assertEquals("M", c.toMap()["u"]); assertEquals("M", Cost.from("c", c.toMap())!!.own); assertFalse(Cost.from("c", cost("o"))!!.toMap().containsKey("u"))
        val m = seen("O").mate("m")!!; assertEquals("mia@ybl", m.copy(name = "M").toMap()["upi"]); assertFalse(m.copy(uid = "", upi = "").toMap().let { "upi" in it || "uid" in it })
        for (good in listOf("mia@ybl", " 98765@okaxis ", "a.b-c_d@upi")) assertNotNull(good, readUpi(good)); for (bad in listOf("", "mia", "@ybl", "mia@", "a b@ybl", "mia@gmail.com", "x@y&am=1")) assertNull(bad, readUpi(bad))
        val w = Wait("t", "Goa", "C", 5); assertEquals("Goa", Wait.from(w.toMap())!!.name); assertNull(Wait.from(null)); assertTrue(w.old(15 * 86400000L) && !w.old(13 * 86400000L))
    }

    @Test fun everyLanguageIsComplete() {
        val hole = Regex("\\{\\w+\\}")
        for ((k, v) in DICT) { assertEquals(k, 3, v.size); val want = hole.findAll(v[0]).map { it.value }.toSet(); for (s in v) { assertTrue(k, s.isNotBlank()); assertEquals(k, want, hole.findAll(s).map { it.value }.toSet()) } }
    }

    // ── QR ────────────────────────────────────────────────────
    @Test fun repairBytes() { // the worked example every QR tutorial uses
        val data = intArrayOf(32, 91, 11, 120, 209, 114, 220, 77, 67, 64, 236, 17, 236, 17, 236, 17)
        assertArrayEquals(intArrayOf(196, 35, 39, 119, 235, 215, 231, 226, 93, 23), Qr.repair(data, 10))
    }

    /** Reads a code back from nothing but its squares, the way a scanner does. */
    private fun read(d: Array<BooleanArray>): String {
        val n = d.size; val ver = (n - 17) / 4; fun b(r: Int, c: Int) = if (d[r][c]) 1 else 0
        // both copies of the format line, highest bit first, have to agree and be one of the eight for medium correction
        val one = ((0..5).map { b(8, it) } + b(8, 7) + b(8, 8) + b(7, 8) + (5 downTo 0).map { b(it, 8) }).joinToString("")
        val two = ((n - 1 downTo n - 7).map { b(it, 8) } + (n - 8 until n).map { b(8, it) }).joinToString(""); assertEquals(one, two)
        val mask = listOf("101010000010010", "101000100100101", "101111001111100", "101101101001011", "100010111111001", "100000011001110", "100111110010111", "100101010100000").indexOf(one); assertTrue("format $one", mask >= 0)
        assertTrue("the square that is always dark", d[n - 8][8])
        val eye = listOf("1111111", "1000001", "1011101", "1011101", "1011101", "1000001", "1111111"); for ((r, c) in listOf(0 to 0, 0 to n - 7, n - 7 to 0)) for (i in 0..6) assertEquals(eye[i], (0..6).joinToString("") { "${b(r + i, c + it)}" })
        for (i in 8..n - 9) { assertEquals((i + 1) % 2, b(6, i)); assertEquals((i + 1) % 2, b(i, 6)) }
        val al = if (ver > 1) n - 7 else -9
        if (ver > 1) assertEquals("1111110001101011000111111", (al - 2..al + 2).joinToString("") { r -> (al - 2..al + 2).joinToString("") { "${b(r, it)}" } })
        fun taken(r: Int, c: Int) = r == 6 || c == 6 || (r < 9 && c < 9) || (r < 9 && c > n - 9) || (r > n - 9 && c < 9) || (r in al - 2..al + 2 && c in al - 2..al + 2)
        val bits = StringBuilder(); var c = n - 1; var up = true
        while (c > 0) { if (c == 6) c--; for (k in 0 until n) { val r = if (up) n - 1 - k else k; for (x in listOf(c, c - 1)) if (!taken(r, x)) bits.append(if (Qr.masked(mask, r, x)) 1 - b(r, x) else b(r, x)) }; up = !up; c -= 2 }
        val (blocks, data, ec) = listOf(Triple(1, 16, 10), Triple(1, 28, 16), Triple(1, 44, 26), Triple(2, 32, 18), Triple(2, 43, 24), Triple(4, 27, 16))[ver - 1]
        val words = bits.chunked(8).filter { it.length == 8 }.map { it.toInt(2) }; assertEquals("every byte has its place", blocks * (data + ec), words.size)
        val out = ArrayList<Int>()
        for (k in 0 until blocks) { val part = IntArray(data) { words[it * blocks + k] }; assertArrayEquals(Qr.repair(part, ec), IntArray(ec) { words[blocks * data + it * blocks + k] }); out += part.toList() }
        val s = out.joinToString("") { it.toString(2).padStart(8, '0') }; assertEquals("bytes", "0100", s.take(4)); val len = s.substring(4, 12).toInt(2)
        return String(ByteArray(len) { s.substring(12 + it * 8, 20 + it * 8).toInt(2).toByte() })
    }
    @Test fun qrReadsBack() {
        val r = java.util.Random(3)
        for (len in 1..106) { val s = String(CharArray(len) { (33 + r.nextInt(90)).toChar() }); assertEquals(s, read(Qr.of(s)!!)) }
        assertNull(Qr.of("x".repeat(107)))
        val link = "https://chintanart.in/WIP/CVExpense/?trip=${Trip.newCode()}"; val q = Qr.of(link)!!; assertEquals(33, q.size); assertEquals(link, read(q))
    }
}
