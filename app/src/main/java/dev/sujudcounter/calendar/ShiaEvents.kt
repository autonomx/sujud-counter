package dev.sujudcounter.calendar

import androidx.annotation.StringRes
import dev.sujudcounter.R

enum class EventType { CELEBRATION, MOURNING, OBSERVANCE }

/**
 * A Shia occasion on a Hijri [month] (1 = Muharram) and [day]; [ShiaEvents.LAST] is the
 * month's last day, whether it has 29 or 30. [major] marks the days that are public
 * holidays in Iran.
 */
data class ShiaEvent(
    val month: Int,
    val day: Int,
    @param:StringRes val name: Int,
    val type: EventType,
    val major: Boolean = false,
) {
    /** Stable id for saved reminder choices (one occasion per Hijri day). */
    val key: String get() = "$month-$day"
}

/**
 * Dates follow the official Iranian calendar where narrations differ. A "night" entry
 * (Qadr) sits on the day before, because the Hijri night precedes its day.
 */
object ShiaEvents {
    const val LAST = 0

    private val C = EventType.CELEBRATION
    private val M = EventType.MOURNING
    private val O = EventType.OBSERVANCE

    val all: List<ShiaEvent> = listOf(
        // Muharram
        ShiaEvent(1, 1, R.string.ev_new_year, O),
        ShiaEvent(1, 9, R.string.ev_tasua, M, major = true),
        ShiaEvent(1, 10, R.string.ev_ashura, M, major = true),
        ShiaEvent(1, 25, R.string.ev_sajjad_martyrdom, M),
        // Safar
        ShiaEvent(2, 20, R.string.ev_arbaeen, M, major = true),
        ShiaEvent(2, 28, R.string.ev_prophet_demise_hasan_martyrdom, M, major = true),
        ShiaEvent(2, LAST, R.string.ev_reza_martyrdom, M, major = true),
        // Rabi' al-Awwal
        ShiaEvent(3, 1, R.string.ev_hijra, O),
        ShiaEvent(3, 8, R.string.ev_askari_martyrdom, M, major = true),
        ShiaEvent(3, 9, R.string.ev_mahdi_imamate, C),
        ShiaEvent(3, 17, R.string.ev_prophet_sadiq_birth, C, major = true),
        // Rabi' al-Thani
        ShiaEvent(4, 8, R.string.ev_askari_birth, C),
        ShiaEvent(4, 10, R.string.ev_masumeh_demise, M),
        // Jumada al-Awwal
        ShiaEvent(5, 5, R.string.ev_zaynab_birth, C),
        ShiaEvent(5, 13, R.string.ev_fatima_martyrdom_first, M),
        // Jumada al-Thani
        ShiaEvent(6, 3, R.string.ev_fatima_martyrdom, M, major = true),
        ShiaEvent(6, 20, R.string.ev_fatima_birth, C),
        // Rajab
        ShiaEvent(7, 1, R.string.ev_baqir_birth, C),
        ShiaEvent(7, 3, R.string.ev_hadi_martyrdom, M),
        ShiaEvent(7, 10, R.string.ev_jawad_birth, C),
        ShiaEvent(7, 13, R.string.ev_ali_birth, C, major = true),
        ShiaEvent(7, 15, R.string.ev_zaynab_demise, M),
        ShiaEvent(7, 25, R.string.ev_kadhim_martyrdom, M),
        ShiaEvent(7, 27, R.string.ev_mabath, C, major = true),
        // Sha'ban
        ShiaEvent(8, 3, R.string.ev_husayn_birth, C),
        ShiaEvent(8, 4, R.string.ev_abbas_birth, C),
        ShiaEvent(8, 5, R.string.ev_sajjad_birth, C),
        ShiaEvent(8, 11, R.string.ev_ali_akbar_birth, C),
        ShiaEvent(8, 15, R.string.ev_mahdi_birth, C, major = true),
        // Ramadan
        ShiaEvent(9, 1, R.string.ev_ramadan_start, O),
        ShiaEvent(9, 15, R.string.ev_hasan_birth, C),
        ShiaEvent(9, 18, R.string.ev_qadr_night, O),
        ShiaEvent(9, 19, R.string.ev_ali_wounded, M),
        ShiaEvent(9, 20, R.string.ev_qadr_night, O),
        ShiaEvent(9, 21, R.string.ev_ali_martyrdom, M, major = true),
        ShiaEvent(9, 22, R.string.ev_qadr_night, O),
        // Shawwal
        ShiaEvent(10, 1, R.string.ev_eid_fitr, C, major = true),
        ShiaEvent(10, 2, R.string.ev_eid_fitr_holiday, O, major = true),
        ShiaEvent(10, 25, R.string.ev_sadiq_martyrdom, M, major = true),
        // Dhu al-Qa'dah
        ShiaEvent(11, 1, R.string.ev_masumeh_birth, C),
        ShiaEvent(11, 11, R.string.ev_reza_birth, C),
        ShiaEvent(11, 25, R.string.ev_dahw_al_ard, O),
        ShiaEvent(11, LAST, R.string.ev_jawad_martyrdom, M),
        // Dhu al-Hijjah
        ShiaEvent(12, 1, R.string.ev_ali_fatima_marriage, C),
        ShiaEvent(12, 7, R.string.ev_baqir_martyrdom, M),
        ShiaEvent(12, 9, R.string.ev_arafah, O),
        ShiaEvent(12, 10, R.string.ev_eid_adha, C, major = true),
        ShiaEvent(12, 15, R.string.ev_hadi_birth, C),
        ShiaEvent(12, 18, R.string.ev_eid_ghadir, C, major = true),
        ShiaEvent(12, 24, R.string.ev_mubahala, O),
    )

    val majorKeys: Set<String> get() = all.filter { it.major }.map { it.key }.toSet()
    val allKeys: Set<String> get() = all.map { it.key }.toSet()

    fun on(hijri: CalDay): List<ShiaEvent> = all.filter {
        it.month == hijri.month && (it.day == hijri.day || (it.day == LAST && hijri.day == hijri.monthLength))
    }
}
