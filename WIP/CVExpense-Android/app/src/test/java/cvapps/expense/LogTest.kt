package cvapps.expense

import cvapps.expense.pay.*
import org.junit.Assert.*
import org.junit.Test

class LogTest {
    private var log = Log(); private var n = 0
    private val min = 60_000L
    private fun hear(at: Long, way: String, amount: Double, who: String = "", ref: String = "", back: Boolean = false): Take { val (l, t) = log.take(Pay(amount, who, "", ref, Kind.UPI, back), way, at * min, "s${n++}"); log = l; return t }
    private fun Take.isNew() = this is Take.New
    private fun added() { log = Log(log.items.map { it.copy(state = State.Added) }) }

    @Test fun onePaymentThreeAnnouncements() {
        assertTrue(hear(0, "app:phonepe", 250.0, "Swiggy").isNew())
        assertFalse(hear(1, "sms", 250.0, "Swiggy Limited", "636012345678").isNew())
        assertFalse("much later, but the reference is the same", hear(300, "mail", 250.0, "", "636012345678").isNew())
        val s = log.items.single(); assertEquals("636012345678", s.pay.ref); assertEquals("Swiggy", s.pay.payee); assertEquals(3, s.ways.size)
    }
    @Test fun aNameThatComesLater() { hear(0, "sms", 45.0, "", "636000000001"); val t = hear(2, "app:gpay", 45.0, "Raju Tea Stall") as Take.Same; assertEquals("", t.before.pay.payee); assertEquals("Raju Tea Stall", t.seen.pay.payee) }
    @Test fun twoEqualPaymentsStayTwo() {
        assertTrue(hear(0, "sms", 20.0, "Chai", "636000000001").isNew()); assertFalse(hear(0, "app:p", 20.0, "Chai").isNew())
        assertTrue(hear(5, "sms", 20.0, "Chai", "636000000002").isNew()); assertFalse(hear(5, "app:p", 20.0, "Chai").isNew())
        assertEquals(2, log.items.size); assertTrue(log.items.all { it.ways.size == 2 })
    }
    @Test fun sameAppTwice() { assertTrue(hear(0, "app:p", 20.0, "Chai").isNew()); assertTrue(hear(6, "app:p", 20.0, "Chai").isNew()) }
    @Test fun otherAmountsAndLaterOnes() { assertTrue(hear(0, "sms", 20.0).isNew()); assertTrue(hear(0, "app:p", 21.0).isNew()); assertTrue(hear(40, "app:p", 20.0).isNew()) }
    @Test fun theSameShopIsPreferred() { hear(0, "sms", 20.0, "Asha", "636000000001"); hear(3, "sms", 20.0, "Raju", "636000000002"); val t = hear(4, "app:p", 20.0, "Asha") as Take.Same; assertEquals("636000000001", t.seen.pay.ref) }
    @Test fun moneyBack() {
        hear(0, "sms", 250.0, "Swiggy", "636012345678"); added()
        assertEquals("636012345678", (hear(60, "sms", 250.0, "", "636012345678", true) as Take.Back).seen!!.pay.ref)
        assertNull((hear(60, "sms", 250.0, "", "999999999999", true) as Take.Back).seen); assertNull((hear(60, "sms", 99.0, "", "", true) as Take.Back).seen)
        assertNotNull((hear(60, "sms", 250.0, "", "", true) as Take.Back).seen); assertNull("a week later it is something else", (hear(60 * 24 * 7, "sms", 250.0, "", "", true) as Take.Back).seen)
    }
}
