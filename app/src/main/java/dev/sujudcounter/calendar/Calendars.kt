package dev.sujudcounter.calendar

import android.icu.util.Calendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import java.time.LocalDate
import java.time.ZoneOffset

/** The calendars the month view can follow. [icuName] is the ICU calendar keyword. */
enum class CalendarKind(val icuName: String) {
    GREGORIAN("gregorian"),
    HIJRI("islamic-umalqura"),
    SOLAR("persian"),
}

/** One civil day as seen in some calendar. [month] is 1-based (1 = Muharram, Farvardin, January). */
data class CalDay(val year: Int, val month: Int, val day: Int, val monthLength: Int)

/** Maps a civil date to its day in one calendar. */
fun interface DayMapper {
    fun map(date: LocalDate): CalDay
}

/**
 * Month arithmetic over civil dates for all three calendars.
 *
 * [hijriOffset] shifts the Hijri calendar to match local moon sighting:
 * +1 means the Hijri date is one day later than Umm al-Qura says.
 */
class Calendars(
    private val hijri: DayMapper,
    private val solar: DayMapper,
    val hijriOffset: Int = 0,
) {
    fun day(kind: CalendarKind, date: LocalDate): CalDay = when (kind) {
        CalendarKind.GREGORIAN -> CalDay(date.year, date.monthValue, date.dayOfMonth, date.lengthOfMonth())
        CalendarKind.HIJRI -> hijri.map(date.plusDays(hijriOffset.toLong()))
        CalendarKind.SOLAR -> solar.map(date)
    }

    /** Every civil date in the [kind] month that contains [date]. */
    fun monthDays(kind: CalendarKind, date: LocalDate): List<LocalDate> {
        val d = day(kind, date)
        val first = date.minusDays(d.day - 1L)
        return List(d.monthLength) { first.plusDays(it.toLong()) }
    }

    /** A date in the month before / after the one containing [date]. */
    fun previousMonth(kind: CalendarKind, date: LocalDate): LocalDate = monthDays(kind, date).first().minusDays(1)
    fun nextMonth(kind: CalendarKind, date: LocalDate): LocalDate = monthDays(kind, date).last().plusDays(1)

    /** Shia occasions on [date], by its (adjusted) Hijri day. */
    fun events(date: LocalDate): List<ShiaEvent> = ShiaEvents.on(day(CalendarKind.HIJRI, date))

    companion object {
        /** The real calendars, from Android's ICU. */
        fun icu(hijriOffset: Int) = Calendars(IcuDayMapper(CalendarKind.HIJRI), IcuDayMapper(CalendarKind.SOLAR), hijriOffset)
    }
}

/** A calendar from Android's ICU (Umm al-Qura for Hijri, the Iranian calendar for Solar Hijri). */
class IcuDayMapper(kind: CalendarKind) : DayMapper {
    private val cal = Calendar.getInstance(TimeZone.GMT_ZONE, ULocale("en@calendar=${kind.icuName}"))

    @Synchronized
    override fun map(date: LocalDate): CalDay {
        cal.timeInMillis = date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return CalDay(
            year = cal.get(Calendar.YEAR),
            month = cal.get(Calendar.MONTH) + 1,
            day = cal.get(Calendar.DAY_OF_MONTH),
            monthLength = cal.getActualMaximum(Calendar.DAY_OF_MONTH),
        )
    }
}
