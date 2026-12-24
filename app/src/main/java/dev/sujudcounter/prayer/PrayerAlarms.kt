package dev.sujudcounter.prayer

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.sujudcounter.MainActivity
import dev.sujudcounter.R
import dev.sujudcounter.settings.SettingsStore
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Prayer reminders. Only the next enabled prayer is scheduled; when it fires, the receiver
 * posts the notification and schedules the one after. Rescheduled on app start, settings
 * changes, reboot, and time or time-zone changes.
 */
object PrayerAlarms {

    private const val CHANNEL_ID = "prayer_times"
    private const val REQUEST_CODE = 1001
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_TIME = "time"

    fun canScheduleExact(context: Context) =
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    fun canNotify(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** The next enabled prayer after [now], or null. */
    fun next(context: Context, now: ZonedDateTime = ZonedDateTime.now()): Pair<Prayer, ZonedDateTime>? {
        val s = SettingsStore.get(context).current
        if (s.notify.isEmpty() || !s.hasLocation) return null
        val zone = ZoneId.systemDefault()
        for (offset in 0L..2L) {
            val day = PrayerCalculator.compute(
                LocalDate.now(zone).plusDays(offset), s.latitude!!, s.longitude!!, zone, s.method
            )
            day.times.entries
                .filter { it.key in s.notify && it.value.isAfter(now) }
                .minByOrNull { it.value }
                ?.let { return it.key to it.value }
        }
        return null
    }

    fun reschedule(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, PrayerAlarmReceiver::class.java)
        val upcoming = next(context)
        if (upcoming == null) {
            PendingIntent.getBroadcast(
                context, REQUEST_CODE, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )?.let { am.cancel(it) }
            return
        }
        val (prayer, time) = upcoming
        intent.putExtra(EXTRA_PRAYER, prayer.name).putExtra(EXTRA_TIME, time.toInstant().toEpochMilli())
        val pi = PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = time.toInstant().toEpochMilli()
        if (am.canScheduleExactAlarms()) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            // Without the exact-alarm permission Android may deliver this a few minutes late.
            am.setWindow(AlarmManager.RTC_WAKEUP, at, 60_000, pi)
        }
    }

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, context.getString(R.string.notification_channel),
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
    }

    fun notify(context: Context, prayer: Prayer, timeMillis: Long) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val name = context.getString(prayerName(prayer))
        val time = PrayerFormat.time(
            java.time.Instant.ofEpochMilli(timeMillis).atZone(ZoneId.systemDefault()),
            context.resources.configuration.locales[0]
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_PRAYER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_prayer)
            .setContentTitle(name)
            .setContentText(context.getString(R.string.notification_text, name, time))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(prayer.ordinal, n)
    }

    fun prayerName(p: Prayer) = when (p) {
        Prayer.FAJR -> R.string.prayer_fajr
        Prayer.SUNRISE -> R.string.prayer_sunrise
        Prayer.DHUHR -> R.string.prayer_dhuhr
        Prayer.ASR -> R.string.prayer_asr
        Prayer.SUNSET -> R.string.prayer_sunset
        Prayer.MAGHRIB -> R.string.prayer_maghrib
        Prayer.ISHA -> R.string.prayer_isha
        Prayer.MIDNIGHT -> R.string.prayer_midnight
    }
}

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayer = intent.getStringExtra(PrayerAlarms.EXTRA_PRAYER)
            ?.let { runCatching { Prayer.valueOf(it) }.getOrNull() }
        val time = intent.getLongExtra(PrayerAlarms.EXTRA_TIME, System.currentTimeMillis())
        if (prayer != null && prayer in SettingsStore.get(context).current.notify) {
            PrayerAlarms.notify(context, prayer, time)
        }
        PrayerAlarms.reschedule(context)
    }
}

/** Boot, time change, time-zone change, app update, exact-alarm permission change. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PrayerAlarms.reschedule(context)
        dev.sujudcounter.calendar.EventAlarms.reschedule(context)
    }
}
