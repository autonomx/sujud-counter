package dev.sujudcounter.calendar

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import dev.sujudcounter.MainActivity
import dev.sujudcounter.R
import dev.sujudcounter.prayer.PrayerAlarms
import dev.sujudcounter.prayer.PrayerFormat
import dev.sujudcounter.settings.AppSettings
import dev.sujudcounter.settings.SettingsStore
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** One reminder: [event] falls on [eventDate]; [dayBefore] if this is the eve-before reminder. */
data class EventReminder(val at: ZonedDateTime, val eventDate: LocalDate, val event: ShiaEvent, val dayBefore: Boolean)

/** Which occasion reminders come next. Pure, so it can be unit-tested. */
object EventSchedule {

    /** About a year ahead: every occasion comes round within one Hijri year. */
    const val HORIZON_DAYS = 400

    /** All reminders due at the earliest time after [now] (several when they share a time). */
    fun next(
        now: ZonedDateTime, cals: Calendars, selected: Set<String>,
        onDay: LocalTime?, dayBefore: LocalTime?,
    ): List<EventReminder> {
        if (selected.isEmpty() || (onDay == null && dayBefore == null)) return emptyList()
        val zone = now.zone
        val today = now.toLocalDate()
        var due = emptyList<EventReminder>()
        for (i in 0..HORIZON_DAYS) {
            val date = today.plusDays(i.toLong())
            // Reminders for later dates are never earlier than the day before them.
            if (due.isNotEmpty() && date.minusDays(1).atStartOfDay(zone).isAfter(due.first().at)) break
            for (event in cals.events(date)) {
                if (event.key !in selected) continue
                val candidates = listOfNotNull(
                    dayBefore?.let { EventReminder(date.minusDays(1).atTime(it).atZone(zone), date, event, true) },
                    onDay?.let { EventReminder(date.atTime(it).atZone(zone), date, event, false) },
                )
                for (r in candidates) {
                    if (!r.at.isAfter(now)) continue
                    due = when {
                        due.isEmpty() || r.at.isBefore(due.first().at) -> listOf(r)
                        r.at.isEqual(due.first().at) -> due + r
                        else -> due
                    }
                }
            }
        }
        return due
    }

    fun next(now: ZonedDateTime, s: AppSettings): List<EventReminder> = next(
        now, Calendars.icu(s.hijriOffset), s.eventReminders,
        onDay = if (s.remindOnDay) LocalTime.of(s.onDayMinutes / 60, s.onDayMinutes % 60) else null,
        dayBefore = if (s.remindDayBefore) LocalTime.of(s.dayBeforeMinutes / 60, s.dayBeforeMinutes % 60) else null,
    )
}

/**
 * Occasion reminders, scheduled like the prayer ones: only the next one is set; when it
 * fires the receiver posts it and sets the one after.
 */
object EventAlarms {

    private const val CHANNEL_ID = "occasions"
    private const val REQUEST_CODE = 1002
    private const val EXTRA_AT = "at"

    fun reschedule(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
        val am = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, EventAlarmReceiver::class.java)
        val due = EventSchedule.next(now, SettingsStore.get(context).current)
        if (due.isEmpty()) {
            PendingIntent.getBroadcast(context, REQUEST_CODE, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                ?.let { am.cancel(it) }
            return
        }
        val at = due.first().at.toInstant().toEpochMilli()
        val pi = PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent.putExtra(EXTRA_AT, at),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setWindow(AlarmManager.RTC_WAKEUP, at, 10 * 60_000, pi)
    }

    /** Posts the reminders that were due at [atMillis], then schedules the next ones. */
    fun fire(context: Context, atMillis: Long) {
        val zone = ZoneId.systemDefault()
        val at = Instant.ofEpochMilli(atMillis).atZone(zone)
        // Recompute what was due then, so a change of settings since scheduling is respected.
        EventSchedule.next(at.minusSeconds(1), SettingsStore.get(context).current)
            .filter { it.at.isEqual(at) }
            .forEach { notify(context, it) }
        reschedule(context, maxOf(at, ZonedDateTime.now(zone)))
    }

    private fun notify(context: Context, r: EventReminder) {
        if (!PrayerAlarms.canNotify(context)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.occasions_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val locale = context.resources.configuration.locales[0]
        val offset = SettingsStore.get(context).current.hijriOffset
        val hijri = PrayerFormat.inCalendar(CalendarKind.HIJRI, r.eventDate.plusDays(offset.toLong()), locale, "d MMMM y")
        val open = PendingIntent.getActivity(
            context, r.event.key.hashCode(),
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_CALENDAR)
                .putExtra(MainActivity.EXTRA_DATE, r.eventDate.toString()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_prayer)
            .setContentTitle(context.getString(r.event.name))
            .setContentText(context.getString(if (r.dayBefore) R.string.occasion_tomorrow else R.string.occasion_today, hijri))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Ids apart from the prayer notifications (which use 0..7).
        nm.notify(10_000 + r.event.month * 100 + r.event.day, n)
    }
}

class EventAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        EventAlarms.fire(context, intent.getLongExtra("at", System.currentTimeMillis()))
    }
}
