package cvapps.expense

import cvapps.expense.data.*
import org.junit.Assert.*
import org.junit.Test

class TripTest {
    private fun trip(vararg c: Cost, people: List<String> = listOf("me", "asha", "ravi", "zoya")) =
        Trip("t", "Goa", 0, "INR", false, "", "", emptyList(), people.mapIndexed { i, p -> Mate(p, p, at = i.toLong()) }, c.toList(), "me", false, 0)
    private var n = 0
    private fun spend(by: String, a: Double, vararg who: String) = Cost("c${n++}", false, a, "", "food", "2026-12-26", by, "", evenSplit(a, who.toList(), "INR"), true, n.toLong())
    private fun pay(by: String, to: String, a: Double) = Cost("c${n++}", true, a, "", "", "2026-12-27", by, to, emptyMap(), true, n.toLong())
    private fun Trip.show() = moves.joinToString { "${it.from}>${it.to} ${it.amount}" }

    @Test fun partsAddUp() {
        for (a in listOf(100.0, 0.01, 99.99, 1000.0, 33.33, 7.0)) for (k in 1..7) assertEquals("$a/$k", paise(a), evenSplit(a, (1..k).map { "$it" }, "INR").values.sumOf(::paise))
        assertEquals(mapOf("a" to 34.0, "b" to 33.0, "c" to 33.0), evenSplit(100.0, listOf("a", "b", "c"), "JPY"))
        assertTrue(evenSplit(5.0, emptyList(), "INR").isEmpty())
    }

    @Test fun balances() {
        val t = trip(spend("me", 1200.0, "me", "asha", "ravi", "zoya"), spend("asha", 400.0, "me", "asha"))
        assertEquals(1600.0, t.total, 0.0); assertEquals(500.0, t.mine, 0.0); assertEquals(700.0, t.myBalance, 0.0)
        assertEquals(0L, t.balance.values.sum())
        assertEquals("ravi>me 300.0, zoya>me 300.0, asha>me 100.0", t.show())
        val u = trip(*t.items.toTypedArray(), pay("ravi", "me", 300.0), pay("zoya", "me", 300.0), pay("asha", "me", 100.0))
        assertTrue(u.settled); assertEquals(0.0, u.myBalance, 0.0); assertEquals("settling up is not spending", 500.0, u.mine, 0.0)
    }

    @Test fun fewPayments() {
        // four people, everything cancels in pairs: two payments, not three
        val t = trip(spend("me", 100.0, "asha"), spend("ravi", 60.0, "zoya"))
        assertEquals("asha>me 100.0, zoya>ravi 60.0", t.show())
        val r = java.util.Random(7)
        repeat(300) {
            val ids = (1..2 + r.nextInt(8)).map { "p$it" }
            val x = trip(*Array(1 + r.nextInt(25)) { spend(ids[r.nextInt(ids.size)], (1 + r.nextInt(500000)) / 100.0, *ids.shuffled(r).take(1 + r.nextInt(ids.size)).toTypedArray()) }, people = ids)
            assertEquals(0L, x.balance.values.sum()); assertTrue(x.moves.size <= ids.size - 1)
            val left = HashMap(x.balance); for (m in x.moves) { assertTrue(m.amount > 0); left[m.from] = left[m.from]!! + paise(m.amount); left[m.to] = left[m.to]!! - paise(m.amount) }
            assertTrue("everybody is even afterwards", left.values.all { it == 0L })
        }
    }

    @Test fun savedAndRead() {
        val t = trip(spend("me", 100.0, "me", "asha", "ravi"), pay("asha", "me", 33.33))
        val back = Trip.from(t.toMap(false), "t", null)!!
        assertEquals(t.balance, back.balance); assertEquals("me", back.me); assertEquals(t.people.map { it.id }, back.people.map { it.id }); assertFalse(back.shared)
        val s = t.copy(shared = true, owner = "U1", code = "23456789AB", uids = listOf("U1"), people = t.people.map { if (it.id == "me") Mate("me", "Chintan", "U1", it.at) else it })
        assertEquals("me", Trip.from(s.toMap(false), "t", "U1")!!.me)
        assertTrue("joined, but nobody in the list yet", Trip.from(s.toMap(false), "t", "U2")!!.unclaimed)
        assertFalse(s.toMap(false).containsKey("me")); assertEquals("a backup keeps who you are", "me", s.toMap(true)["me"])
    }

    @Test fun damagedEntries() {
        fun one(vararg p: Pair<String, Any?>) = Cost.from("x", mapOf("kind" to "spend", "amount" to 100, "date" to "2026-12-26", "by" to "a", "split" to mapOf("a" to 50, "b" to 50)) + p)
        assertNotNull(one()); assertNull(one("amount" to -5)); assertNull(one("amount" to "100")); assertNull(one("date" to "2026-13-40")); assertNull(one("by" to null)); assertNull(one("kind" to "pay"))
        assertEquals("what is missing falls to whoever paid", mapOf("a" to 60.0, "b" to 40.0), one("split" to mapOf("a" to 50, "b" to 40))!!.split)
        assertEquals(mapOf("a" to 100.0), one("split" to null)!!.split)
        assertNull("parts larger than the whole", one("split" to mapOf("b" to 900)))
    }

    @Test fun codes() {
        val c = Trip.newCode(); assertEquals(c, Trip.readCode(c)); assertEquals(c, Trip.readCode(" ${Trip.showCode(c).lowercase()} "))
        assertEquals(c, Trip.readCode("Join us! https://chintanart.in/WIP/CVExpense/?trip=$c#/lending"))
        for (bad in listOf("", "hello", "0123456789", "ABCDE")) assertNull(bad, Trip.readCode(bad))
    }
}
