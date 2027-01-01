package cvapps.expense

import cvapps.expense.data.*
import org.junit.Assert.*
import org.junit.Test

class BalanceTest {
    private val m = monthOf(today()); private var n = 0
    private fun x(month: Int, a: Double, income: Boolean = false) = Txn("t${n++}", income, a, "food", str(firstDay(month)), "upi", "", n.toLong())
    private fun set(budget: Double, vararg fixed: Pair<Int, Double>, more: Map<String, Any?> = emptyMap()) =
        Settings.from(mapOf("currency" to "INR", "monthlyBudget" to budget, "budgets" to fixed.associate { (k, v) -> monthKey(k) to v }) + more)

    @Test fun whatIsLeftAddsUp() {
        val a = compute(listOf(x(m, 2000.0), x(m - 1, 7000.0), x(m - 2, 4000.0)), set(10000.0))
        assertEquals(8000.0, a.left, 0.0); assertEquals(9000.0, a.carry, 0.0); assertEquals(17000.0, a.total, 0.0)
        assertEquals("newest first", listOf(m - 1, m - 2), a.past.map { it.m })
        assertEquals("spending comes off this month, earlier months stay as they were", 9000.0, compute(listOf(x(m, 9999.0), x(m - 1, 7000.0), x(m - 2, 4000.0)), set(10000.0)).carry, 0.0)
    }

    @Test fun goingOverIsPaidByEarlierMonths() {
        val a = compute(listOf(x(m, 12000.0), x(m - 1, 7000.0)), set(10000.0))
        assertEquals(-2000.0, a.left, 0.0); assertEquals(1000.0, a.total, 0.0)
        assertEquals("a month over budget takes away", -5000.0, compute(listOf(x(m - 1, 15000.0)), set(10000.0)).carry, 0.0)
    }

    @Test fun everyMonthKeepsItsOwnBudget() {
        val l = listOf(x(m - 1, 1000.0), x(m - 2, 1000.0), x(m - 3, 1000.0))
        val a = compute(l, set(50000.0, m - 1 to 5000.0, m - 2 to 0.0, m - 3 to 3000.0))
        assertEquals("one is left out", 6000.0, a.carry, 0.0); assertEquals(56000.0, a.total, 0.0); assertEquals(listOf(true, false, true), a.past.map { it.counted })
    }

    @Test fun monthsWithoutEntriesDontCount() {
        assertEquals("the gap adds nothing", 9000.0, compute(listOf(x(m - 5, 1000.0)), set(10000.0, m - 2 to 10000.0)).carry, 0.0)
        assertTrue(compute(emptyList(), set(10000.0, m - 1 to 10000.0)).past.isEmpty())
        assertEquals("income is not budget, but the month was used", 10000.0, compute(listOf(x(m - 1, 500.0, true)), set(10000.0)).carry, 0.0)
        assertEquals("later entries wait", 0.0, compute(listOf(x(m + 1, 500.0)), set(10000.0)).carry, 0.0)
        assertEquals("no budget, nothing to add up", 0.0, compute(listOf(x(m - 1, 500.0)), set(0.0)).total, 0.0)
    }

    @Test fun budgetsToKeep() {
        val l = listOf(x(m - 1, 1000.0), x(m - 2, 1000.0))
        val s = set(8000.0, m - 2 to 3000.0)
        assertEquals(mapOf(monthKey(m - 1) to 8000.0), unkept(compute(l, s), s))
        val none = set(0.0); assertTrue(unkept(compute(l, none), none).isEmpty())
        assertEquals("2027-01", monthKey(2027 * 12)); assertEquals("2026-12", monthKey(2026 * 12 + 11))
    }

    @Test fun goal() {
        val s = set(10000.0, more = mapOf("goal" to mapOf("name" to "Phone", "amount" to 20000)))
        assertEquals("Phone", s.goal!!.name); assertNull(set(1.0).goal); assertNull(set(1.0, more = mapOf("goal" to mapOf("name" to "", "amount" to 0))).goal)
        val a = compute(listOf(x(m - 1, 6000.0), x(m - 2, 4000.0)), s) // 4000 and 6000 left, 5000 a month
        assertEquals(2, monthsToGo(20000.0, a)); assertEquals(1, monthsToGo(10001.0, a)); assertEquals(0, monthsToGo(10000.0, a))
        assertNull("never at this pace", monthsToGo(20000.0, compute(listOf(x(m - 1, 11000.0)), s))); assertNull(monthsToGo(20000.0, compute(emptyList(), s)))
    }
}
