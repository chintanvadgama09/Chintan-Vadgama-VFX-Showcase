package cvapps.startrack

import cvapps.startrack.data.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Sleep from one or more watches, turned into one number a day. */
class HealthTest {
    private val z = ZoneId.of("Asia/Kolkata"); private val d = LocalDate.parse("2026-12-24").toEpochDay().toInt(); private val h = 3_600_000L
    private fun at(day: Int, hour: Int, min: Int = 0) = day.date().atTime(hour, min).atZone(z).toInstant().toEpochMilli()
    private fun night(from: Long, to: Long, by: String = "watch", awake: Long = 0) = Night(from, to, to - from - awake, by)

    @Test fun nightsCountForTheMorning() {
        assertEquals(mapOf(d to 450f), Night.days(listOf(night(at(d - 1, 23), at(d, 6, 30))), z)); assertEquals("the time awake is left out", mapOf(d to 420f), Night.days(listOf(night(at(d - 1, 23), at(d, 6, 30), awake = h / 2)), z))
        assertEquals("a nap counts too", mapOf(d to 480f), Night.days(listOf(night(at(d - 1, 23), at(d, 6, 30)), night(at(d, 14), at(d, 14, 30))), z)); assertEquals("asleep after midnight", mapOf(d to 300f), Night.days(listOf(night(at(d, 1), at(d, 6))), z)) }

    @Test fun aWalkIsNotCountedTwice() { val l = listOf(Triple(d, "watch", 3000L), Triple(d, "watch", 2500L), Triple(d, "phone", 4800L), Triple(d - 1, "phone", 700L))
        assertEquals("the app that counted more", mapOf(d to 5500f, d - 1 to 700f), Health.steps(l)); assertTrue(Health.steps(emptyList()).isEmpty()) }

    @Test fun oneNightIsNotCountedTwice() { val a = night(at(d - 1, 23), at(d, 6, 30))
        assertEquals("two apps", mapOf(d to 450f), Night.days(listOf(a, night(at(d - 1, 23, 30), at(d, 6), "phone")), z)); assertEquals("the same app twice", mapOf(d to 450f), Night.days(listOf(a, a), z)); assertEquals("overlapping", mapOf(d to 480f), Night.days(listOf(a, night(at(d, 6), at(d, 7))), z))
        assertTrue(Night.days(emptyList(), z).isEmpty()); assertTrue("nonsense is left out", Night.days(listOf(night(at(d, 6), at(d, 5)), Night(at(d, 1), at(d, 2), 0, "x")), z).isEmpty()) }
}
