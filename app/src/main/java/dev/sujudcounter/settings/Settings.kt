package dev.sujudcounter.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dev.sujudcounter.calendar.CalendarKind
import dev.sujudcounter.prayer.Prayer
import dev.sujudcounter.prayer.PrayerMethod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TextWeight { LIGHT, NORMAL, BOLD }

/** A sun calibration: at this spot the compass needed [offset] degrees added. */
data class Calibration(val latitude: Double, val longitude: Double, val offset: Double, val time: Long) {
    fun encode() = "$latitude;$longitude;$offset;$time"

    companion object {
        /** Corrections apply within this distance of where they were measured. */
        const val RADIUS_M = 150.0
        const val MAX_AGE_MS = 180L * 24 * 60 * 60 * 1000

        fun decode(s: String) = s.split(';').takeIf { it.size == 4 }?.let {
            runCatching { Calibration(it[0].toDouble(), it[1].toDouble(), it[2].toDouble(), it[3].toLong()) }.getOrNull()
        }
    }
}

data class AppSettings(
    /** Counter-screen brightness 0.05..1, or null to use the phone's own brightness. */
    val brightness: Float? = null,
    /** Scale for the big rakaat number. */
    val textScale: Float = 1f,
    val textWeight: TextWeight = TextWeight.NORMAL,
    /** 0: show completed rakaat. 1: show the rakaat you are in. */
    val startNumber: Int = 0,
    /** Stop counting after this many completed rakaat; 0 = unlimited. */
    val maxRakaat: Int = 0,
    val method: PrayerMethod = PrayerMethod.TEHRAN,
    val notify: Set<Prayer> = emptySet(),
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationTime: Long = 0,
    val calibrations: List<Calibration> = emptyList(),
    /** Days added to Umm al-Qura Hijri dates to match local moon sighting, -2..2. */
    val hijriOffset: Int = 0,
    /** The calendar the month view follows; null = by language (Solar Hijri in Farsi). */
    val calendarKind: CalendarKind? = null,
    /** Occasions to be reminded of, by [dev.sujudcounter.calendar.ShiaEvent.key]. */
    val eventReminders: Set<String> = emptySet(),
    val remindOnDay: Boolean = true,
    val remindDayBefore: Boolean = false,
    /** Reminder times, in minutes after midnight. */
    val onDayMinutes: Int = 8 * 60,
    val dayBeforeMinutes: Int = 20 * 60,
) {
    val hasLocation get() = latitude != null && longitude != null

    /** The nearest recent sun calibration around the current location, if any. */
    fun calibrationHere(now: Long = System.currentTimeMillis()): Calibration? {
        if (!hasLocation) return null
        return calibrations
            .filter { now - it.time < Calibration.MAX_AGE_MS }
            .map { it to distanceM(latitude!!, longitude!!, it.latitude, it.longitude) }
            .filter { it.second <= Calibration.RADIUS_M }
            .minByOrNull { it.second }?.first
    }
}

fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = kotlin.math.sin(dLat / 2).let { it * it } +
        kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) * kotlin.math.sin(dLon / 2).let { it * it }
    return 2 * r * kotlin.math.asin(kotlin.math.sqrt(a))
}

/** App settings in SharedPreferences, exposed as a StateFlow. One instance per process. */
class SettingsStore private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()
    val current get() = _state.value

    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_state.value)
        save(next)
        _state.value = next
    }

    private fun load() = AppSettings(
        brightness = prefs.getFloat("brightness", -1f).takeIf { it > 0 },
        textScale = prefs.getFloat("textScale", 1f),
        textWeight = enumOr(prefs.getString("textWeight", null), TextWeight.NORMAL),
        startNumber = prefs.getInt("startNumber", 0),
        maxRakaat = prefs.getInt("maxRakaat", 0),
        method = enumOr(prefs.getString("method", null), PrayerMethod.TEHRAN),
        notify = prefs.getStringSet("notify", emptySet())!!
            .mapNotNull { runCatching { Prayer.valueOf(it) }.getOrNull() }.toSet(),
        latitude = prefs.getString("lat", null)?.toDoubleOrNull(),
        longitude = prefs.getString("lon", null)?.toDoubleOrNull(),
        locationTime = prefs.getLong("locationTime", 0),
        calibrations = prefs.getString("calibrations", "")!!.split('|').mapNotNull { Calibration.decode(it) },
        hijriOffset = prefs.getInt("hijriOffset", 0).coerceIn(-2, 2),
        calendarKind = prefs.getString("calendarKind", null)?.let { n -> CalendarKind.entries.firstOrNull { it.name == n } },
        eventReminders = prefs.getStringSet("eventReminders", emptySet())!!.toSet(),
        remindOnDay = prefs.getBoolean("remindOnDay", true),
        remindDayBefore = prefs.getBoolean("remindDayBefore", false),
        onDayMinutes = prefs.getInt("onDayMinutes", 8 * 60),
        dayBeforeMinutes = prefs.getInt("dayBeforeMinutes", 20 * 60),
    )

    private fun save(s: AppSettings) = prefs.edit {
        putFloat("brightness", s.brightness ?: -1f)
        putFloat("textScale", s.textScale)
        putString("textWeight", s.textWeight.name)
        putInt("startNumber", s.startNumber)
        putInt("maxRakaat", s.maxRakaat)
        putString("method", s.method.name)
        putStringSet("notify", s.notify.map { it.name }.toSet())
        putString("lat", s.latitude?.toString())
        putString("lon", s.longitude?.toString())
        putLong("locationTime", s.locationTime)
        putString("calibrations", s.calibrations.joinToString("|") { it.encode() })
        putInt("hijriOffset", s.hijriOffset)
        putString("calendarKind", s.calendarKind?.name)
        putStringSet("eventReminders", s.eventReminders)
        putBoolean("remindOnDay", s.remindOnDay)
        putBoolean("remindDayBefore", s.remindDayBefore)
        putInt("onDayMinutes", s.onDayMinutes)
        putInt("dayBeforeMinutes", s.dayBeforeMinutes)
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default

    companion object {
        @Volatile private var instance: SettingsStore? = null
        fun get(context: Context): SettingsStore =
            instance ?: synchronized(this) { instance ?: SettingsStore(context).also { instance = it } }
    }
}
