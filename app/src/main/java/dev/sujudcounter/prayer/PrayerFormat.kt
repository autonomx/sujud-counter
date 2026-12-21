package dev.sujudcounter.prayer

import android.icu.text.SimpleDateFormat
import android.icu.util.ULocale
import java.text.NumberFormat
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

/** Locale-aware formatting (Persian digits and calendars in Farsi). */
object PrayerFormat {

    fun time(t: ZonedDateTime, locale: Locale): String =
        DateTimeFormatter.ofPattern("HH:mm", locale).withDecimalStyle(DecimalStyle.of(locale)).format(t)

    fun number(n: Number, locale: Locale): String = NumberFormat.getInstance(locale).format(n)

    fun gregorian(t: ZonedDateTime, locale: Locale): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
            .withDecimalStyle(DecimalStyle.of(locale)).format(t)

    /** Lunar Hijri date (Umm al-Qura tables; local moon sighting may differ by a day). */
    fun hijri(t: ZonedDateTime, locale: Locale): String =
        icu(t, ULocale.forLocale(locale).setKeywordValue("calendar", "islamic-umalqura"))

    /** Solar Hijri (Iranian) date. */
    fun solarHijri(t: ZonedDateTime, locale: Locale): String =
        icu(t, ULocale.forLocale(locale).setKeywordValue("calendar", "persian"))

    private fun icu(t: ZonedDateTime, uLocale: ULocale): String {
        val fmt = SimpleDateFormat("d MMMM y", uLocale)
        fmt.timeZone = android.icu.util.TimeZone.getTimeZone(t.zone.id)
        return fmt.format(Date.from(t.toInstant()))
    }
}
