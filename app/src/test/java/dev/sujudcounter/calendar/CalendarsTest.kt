package dev.sujudcounter.calendar

import dev.sujudcounter.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/**
 * Uses java.time's Umm al-Qura calendar in place of Android's ICU one (same tables).
 * Solar Hijri isn't available on the JVM, so its tests use the Gregorian mapper as a stand-in.
 */
class CalendarsTest {

    private val hijri = DayMapper { d ->
        val h = HijrahDate.from(d)
        CalDay(h.get(ChronoField.YEAR), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.DAY_OF_MONTH), h.lengthOfMonth())
    }
    private val gregorian = DayMapper { d -> CalDay(d.year, d.monthValue, d.dayOfMonth, d.lengthOfMonth()) }
    private fun cals(offset: Int = 0) = Calendars(hijri, gregorian, offset)

    @Test fun `Rajab 1448 starts on 10 December 2026 and has 30 days`() {
        val days = cals().monthDays(CalendarKind.HIJRI, LocalDate.of(2026, 12, 23))
        assertEquals(LocalDate.of(2026, 12, 10), days.first())
        assertEquals(30, days.size)
        assertEquals(CalDay(1448, 7, 1, 30), cals().day(CalendarKind.HIJRI, days.first()))
    }

    @Test fun `month navigation lands in the neighbouring Hijri months`() {
        val c = cals()
        val rajab = LocalDate.of(2026, 12, 23)
        assertEquals(6, c.day(CalendarKind.HIJRI, c.previousMonth(CalendarKind.HIJRI, rajab)).month)
        val shaban = c.nextMonth(CalendarKind.HIJRI, rajab)
        assertEquals(LocalDate.of(2027, 1, 9), shaban)
        assertEquals(CalDay(1448, 8, 1, 30), c.day(CalendarKind.HIJRI, shaban))
    }

    @Test fun `Gregorian month view is the civil month`() {
        val days = cals().monthDays(CalendarKind.GREGORIAN, LocalDate.of(2027, 2, 14))
        assertEquals(LocalDate.of(2027, 2, 1), days.first())
        assertEquals(28, days.size)
    }

    @Test fun `13 Rajab is the birth of Imam Ali, and moves with the adjustment`() {
        val names = { c: Calendars, d: LocalDate -> c.events(d).map { it.name } }
        assertEquals(listOf(R.string.ev_ali_birth), names(cals(), LocalDate.of(2026, 12, 22)))
        // Moon sighting a day later: 13 Rajab falls on 23 December.
        assertEquals(listOf(R.string.ev_ali_birth), names(cals(-1), LocalDate.of(2026, 12, 23)))
        assertTrue(names(cals(-1), LocalDate.of(2026, 12, 22)).isEmpty())
    }

    @Test fun `the Hijri adjustment shifts month boundaries too`() {
        val days = cals(-1).monthDays(CalendarKind.HIJRI, LocalDate.of(2026, 12, 23))
        assertEquals(LocalDate.of(2026, 12, 11), days.first())
    }

    @Test fun `last-day events follow the month length`() {
        val safar29 = CalDay(1448, 2, 29, 29)
        val safar29of30 = CalDay(1448, 2, 29, 30)
        val safar30 = CalDay(1448, 2, 30, 30)
        assertEquals(listOf(R.string.ev_reza_martyrdom), ShiaEvents.on(safar29).map { it.name })
        assertTrue(ShiaEvents.on(safar29of30).isEmpty())
        assertEquals(listOf(R.string.ev_reza_martyrdom), ShiaEvents.on(safar30).map { it.name })
    }

    @Test fun `Ashura and Eid al-Ghadir are major days`() {
        assertTrue(ShiaEvents.on(CalDay(1448, 1, 10, 30)).single().major)
        assertTrue(ShiaEvents.on(CalDay(1448, 12, 18, 29)).single().major)
    }

    @Test fun `no two occasions share a day except where intended`() {
        val keys = ShiaEvents.all.map { it.month to it.day }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(ShiaEvents.all.all { it.month in 1..12 && it.day in 0..30 })
    }
}
