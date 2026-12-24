package dev.sujudcounter.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/** Umm al-Qura via java.time, as in [CalendarsTest]. 13 Rajab 1448 = 22 Dec 2026, 15 Rajab = 24 Dec. */
class EventScheduleTest {

    private val zone = ZoneId.of("America/Edmonton")
    private val hijri = DayMapper { d ->
        val h = HijrahDate.from(d)
        CalDay(h.get(ChronoField.YEAR), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.DAY_OF_MONTH), h.lengthOfMonth())
    }
    private val cals = Calendars(hijri, { d -> CalDay(d.year, d.monthValue, d.dayOfMonth, d.lengthOfMonth()) })
    private val eight = LocalTime.of(8, 0)
    private val twenty = LocalTime.of(20, 0)
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) = ZonedDateTime.of(y, m, d, h, min, 0, 0, zone)

    @Test fun `on-the-day reminder for the next chosen occasion`() {
        val due = EventSchedule.next(at(2026, 12, 23, 12), cals, setOf("7-15"), onDay = eight, dayBefore = null)
        assertEquals(at(2026, 12, 24, 8), due.single().at)
        assertEquals(LocalDate.of(2026, 12, 24), due.single().eventDate)
        assertEquals(false, due.single().dayBefore)
    }

    @Test fun `the day-before reminder comes first, on the evening before`() {
        val due = EventSchedule.next(at(2026, 12, 23, 12), cals, setOf("7-15"), onDay = eight, dayBefore = twenty)
        assertEquals(at(2026, 12, 23, 20), due.single().at)
        assertTrue(due.single().dayBefore)
    }

    @Test fun `a reminder whose time has passed is skipped`() {
        // 21:00 on the 23rd: the eve-before reminder is gone, the on-the-day one is next.
        val due = EventSchedule.next(at(2026, 12, 23, 21), cals, setOf("7-15"), onDay = eight, dayBefore = twenty)
        assertEquals(at(2026, 12, 24, 8), due.single().at)
    }

    @Test fun `unchosen occasions are ignored`() {
        // Only Mab'ath (27 Rajab = 5 Jan 2027) is chosen; 15 Rajab is passed over.
        val due = EventSchedule.next(at(2026, 12, 23, 12), cals, setOf("7-27"), onDay = eight, dayBefore = null)
        assertEquals(at(2027, 1, 5, 8), due.single().at)
    }

    @Test fun `reminders at the same time come together`() {
        // 3 and 4 Sha'ban (11 and 12 Jan 2027): the day-before for the 4th and the on-the-day for the 3rd, both at 20:00.
        val due = EventSchedule.next(at(2027, 1, 11, 9), cals, setOf("8-3", "8-4"), onDay = twenty, dayBefore = twenty)
        assertEquals(2, due.size)
        assertTrue(due.all { it.at == at(2027, 1, 11, 20) })
    }

    @Test fun `nothing chosen, or both times off, schedules nothing`() {
        assertTrue(EventSchedule.next(at(2026, 12, 23, 12), cals, emptySet(), eight, twenty).isEmpty())
        assertTrue(EventSchedule.next(at(2026, 12, 23, 12), cals, setOf("7-15"), null, null).isEmpty())
    }

    @Test fun `every occasion is found within the horizon`() {
        ShiaEvents.all.forEach { e ->
            val due = EventSchedule.next(at(2026, 12, 23, 12), cals, setOf(e.key), onDay = eight, dayBefore = null)
            assertEquals("${e.key} not found", 1, due.size)
        }
    }
}
