package dev.sujudcounter.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sujudcounter.R
import dev.sujudcounter.calendar.CalendarKind
import dev.sujudcounter.calendar.Calendars
import dev.sujudcounter.calendar.EventType
import dev.sujudcounter.calendar.ShiaEvent
import dev.sujudcounter.calendar.ShiaEvents
import dev.sujudcounter.settings.AppSettings
import dev.sujudcounter.prayer.PrayerFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.abs

/** Event colours; always shown next to a word in the legend and the lists. */
fun eventColor(type: EventType): Color = when (type) {
    EventType.CELEBRATION -> Palette.Mint
    EventType.MOURNING -> Color(0xFFB9A6E0)
    EventType.OBSERVANCE -> Palette.Warning
}

private val CELL_HEIGHT = 58.dp

/** Iranian calendars print public holidays in red. */
val HolidayRed = Color(0xFFF07070)

private fun firstDayOfWeek(locale: Locale): DayOfWeek =
    if (locale.language == "fa") DayOfWeek.SATURDAY else WeekFields.of(locale).firstDayOfWeek

/** [date] shifted into the Hijri calendar the user follows, for formatting. */
fun Calendars.forFormat(kind: CalendarKind, date: LocalDate): LocalDate =
    if (kind == CalendarKind.HIJRI) date.plusDays(hijriOffset.toLong()) else date

/** "Rajab 1448" for the month containing [date]; plus the other calendars' span below. */
@Composable
private fun MonthTitle(cals: Calendars, kind: CalendarKind, days: List<LocalDate>, locale: Locale) {
    val title = PrayerFormat.inCalendar(kind, cals.forFormat(kind, days.first()), locale, "MMMM y")
    val other = if (kind == CalendarKind.HIJRI) CalendarKind.GREGORIAN else CalendarKind.HIJRI
    val from = PrayerFormat.inCalendar(other, cals.forFormat(other, days.first()), locale, "MMMM y")
    val to = PrayerFormat.inCalendar(other, cals.forFormat(other, days.last()), locale, "MMMM y")
    Text(title, color = Palette.Text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Text(if (from == to) from else "$from – $to", color = Palette.TextDim, fontSize = 13.sp)
}

@Composable
fun MonthCalendar(
    cals: Calendars,
    kind: CalendarKind,
    shown: LocalDate,
    selected: LocalDate,
    today: LocalDate,
    locale: Locale,
    onKind: (CalendarKind) -> Unit,
    onShow: (LocalDate) -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    val days = cals.monthDays(kind, shown)
    Card {
        // Which calendar the grid follows.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CalendarKind.entries.forEach { k ->
                FilterChip(
                    selected = k == kind, onClick = { onKind(k) },
                    label = { Text(stringResource(kindName(k))) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Palette.Teal.copy(alpha = 0.35f),
                        selectedLabelColor = Palette.Text, labelColor = Palette.TextDim,
                    ),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onShow(cals.previousMonth(kind, shown)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_month), tint = Palette.Text)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                MonthTitle(cals, kind, days, locale)
            }
            IconButton(onClick = { onShow(cals.nextMonth(kind, shown)) }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_month), tint = Palette.Text)
            }
        }

        // Weekday header.
        val first = firstDayOfWeek(locale)
        val style = if (locale.language == "fa") TextStyle.NARROW else TextStyle.SHORT
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            repeat(7) { i ->
                val dow = first.plus(i.toLong())
                Text(
                    dow.getDisplayName(style, locale), Modifier.weight(1f), textAlign = TextAlign.Center,
                    color = if (dow == DayOfWeek.FRIDAY && locale.language == "fa") HolidayRed else Palette.TextDim, fontSize = 12.sp,
                )
            }
        }

        // Day grid.
        val lead = (days.first().dayOfWeek.value - first.value + 7) % 7
        val cells: List<LocalDate?> = List(lead) { null } + days
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    if (date == null) Box(Modifier.weight(1f).height(CELL_HEIGHT))
                    else DayCell(cals, kind, date, date == selected, date == today, locale, Modifier.weight(1f)) { onSelect(date) }
                }
                repeat(7 - week.size) { Box(Modifier.weight(1f).height(CELL_HEIGHT)) }
            }
        }

        // Legend: colour always with a word.
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            LegendDot(eventColor(EventType.CELEBRATION), stringResource(R.string.legend_celebration))
            LegendDot(eventColor(EventType.MOURNING), stringResource(R.string.legend_mourning))
            LegendDot(eventColor(EventType.OBSERVANCE), stringResource(R.string.legend_observance))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(PrayerFormat.number(13, locale), color = HolidayRed, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                HGap(4)
                Text(stringResource(R.string.legend_major), color = Palette.TextDim, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun DayCell(
    cals: Calendars, kind: CalendarKind, date: LocalDate, selected: Boolean, today: Boolean,
    locale: Locale, modifier: Modifier, onClick: () -> Unit,
) {
    val events = cals.events(date)
    val major = events.any { it.major } || (date.dayOfWeek == DayOfWeek.FRIDAY && locale.language == "fa")
    // The small number is the Hijri day, or the Gregorian day in the Hijri view.
    val secondKind = if (kind == CalendarKind.HIJRI) CalendarKind.GREGORIAN else CalendarKind.HIJRI
    Column(
        modifier.height(CELL_HEIGHT).padding(2.dp).clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    selected -> Palette.Teal.copy(alpha = 0.40f)
                    today -> Palette.Teal.copy(alpha = 0.15f)
                    else -> Color.Transparent
                },
            )
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            PrayerFormat.number(cals.day(kind, date).day, locale),
            color = when {
                major -> HolidayRed
                today -> Palette.Mint
                else -> Palette.Text
            },
            fontSize = 16.sp, lineHeight = 18.sp, fontWeight = if (today || selected) FontWeight.Bold else FontWeight.Normal,
        )
        Text(PrayerFormat.number(cals.day(secondKind, date).day, locale), color = Palette.TextDim, fontSize = 10.sp, lineHeight = 12.sp)
        Gap(3)
        Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            events.map { it.type }.distinct().forEach { t ->
                Box(Modifier.size(5.dp).clip(CircleShape).background(eventColor(t)))
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        HGap(4)
        Text(label, color = Palette.TextDim, fontSize = 12.sp)
    }
}

/** One occasion: colour dot, name, optionally its dates, and a reminder bell when [reminderOn] is set. */
@Composable
fun EventRow(
    event: ShiaEvent, dates: String?, onClick: (() -> Unit)? = null,
    reminderOn: Boolean? = null, onToggleReminder: () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(eventColor(event.type)))
        HGap(10)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(event.name), color = if (event.major) HolidayRed else Palette.Text, fontSize = 15.sp,
                fontWeight = if (event.major) FontWeight.Bold else FontWeight.Normal,
            )
            if (dates != null) Text(dates, color = Palette.TextDim, fontSize = 13.sp)
        }
        if (reminderOn != null) {
            IconButton(onClick = onToggleReminder) {
                Icon(
                    if (reminderOn) Icons.Filled.Notifications else Icons.Filled.NotificationsNone,
                    stringResource(if (reminderOn) R.string.reminder_on else R.string.reminder_off),
                    tint = if (reminderOn) Palette.Mint else Palette.TextDim,
                )
            }
        }
    }
}

/** The month's occasions, each tappable to select its day. */
@Composable
fun MonthEvents(
    cals: Calendars, kind: CalendarKind, shown: LocalDate, locale: Locale, onSelect: (LocalDate) -> Unit,
    reminders: Set<String>, onToggleReminder: (ShiaEvent) -> Unit,
) {
    val items = cals.monthDays(kind, shown).flatMap { d -> cals.events(d).map { d to it } }
    Card {
        Text(stringResource(R.string.events_this_month), color = Palette.TextDim, fontSize = 14.sp)
        if (items.isEmpty()) {
            Text(stringResource(R.string.no_events_this_month), color = Palette.TextDim, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        }
        items.forEach { (date, event) ->
            val hijri = PrayerFormat.inCalendar(CalendarKind.HIJRI, cals.forFormat(CalendarKind.HIJRI, date), locale, "d MMMM")
            val civil = if (kind == CalendarKind.SOLAR || locale.language == "fa")
                PrayerFormat.inCalendar(CalendarKind.SOLAR, date, locale, "EEEE d MMMM")
            else PrayerFormat.inCalendar(CalendarKind.GREGORIAN, date, locale, "EEE d MMM")
            EventRow(
                event, "$hijri · $civil", onClick = { onSelect(date) },
                reminderOn = event.key in reminders, onToggleReminder = { onToggleReminder(event) },
            )
        }
    }
}

/** −/+ control for the Hijri adjustment, with its explanation. */
@Composable
fun HijriAdjustment(offset: Int, locale: Locale, onChange: (Int) -> Unit) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.hijri_adjustment), color = Palette.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = { onChange((offset - 1).coerceAtLeast(-2)) }, enabled = offset > -2) {
                Icon(Icons.Filled.Remove, stringResource(R.string.hijri_earlier), tint = Palette.Text)
            }
            val signed = (if (offset > 0) "+" else if (offset < 0) "−" else "") + PrayerFormat.number(abs(offset), locale)
            Text(pluralStringResource(R.plurals.hijri_offset_days, abs(offset), signed), color = Palette.Text, fontSize = 15.sp)
            IconButton(onClick = { onChange((offset + 1).coerceAtMost(2)) }, enabled = offset < 2) {
                Icon(Icons.Filled.Add, stringResource(R.string.hijri_later), tint = Palette.Text)
            }
        }
        Text(stringResource(R.string.hijri_adjustment_note), color = Palette.TextDim, fontSize = 13.sp)
    }
}

/** Which occasions to be reminded of, and when. */
@Composable
fun OccasionReminders(
    settings: AppSettings, locale: Locale, canNotify: Boolean,
    onChange: ((AppSettings) -> AppSettings) -> Unit,
    onPickTime: (dayBefore: Boolean) -> Unit,
) {
    val set = settings.eventReminders
    Card {
        Text(stringResource(R.string.occasion_reminders), color = Palette.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                R.string.reminders_none to emptySet(),
                R.string.reminders_major to ShiaEvents.majorKeys,
                R.string.reminders_all to ShiaEvents.allKeys,
            ).forEach { (label, keys) ->
                FilterChip(
                    selected = set == keys, onClick = { onChange { it.copy(eventReminders = keys) } },
                    label = { Text(stringResource(label)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Palette.Teal.copy(alpha = 0.35f),
                        selectedLabelColor = Palette.Text, labelColor = Palette.TextDim,
                    ),
                )
            }
        }
        Text(
            if (set.isEmpty()) stringResource(R.string.reminders_bell_hint)
            else pluralStringResource(R.plurals.reminders_count, set.size, PrayerFormat.number(set.size, locale)) +
                " " + stringResource(R.string.reminders_bell_hint),
            color = Palette.TextDim, fontSize = 13.sp,
        )
        ReminderTimeRow(stringResource(R.string.remind_on_day), settings.remindOnDay, settings.onDayMinutes, locale,
            onToggle = { on -> onChange { it.copy(remindOnDay = on) } }, onPickTime = { onPickTime(false) })
        ReminderTimeRow(stringResource(R.string.remind_day_before), settings.remindDayBefore, settings.dayBeforeMinutes, locale,
            onToggle = { on -> onChange { it.copy(remindDayBefore = on) } }, onPickTime = { onPickTime(true) })
        if (set.isNotEmpty() && !canNotify) {
            Text(stringResource(R.string.notifications_denied), color = Palette.Warning, fontSize = 13.sp)
        }
    }
}

@Composable
private fun ReminderTimeRow(
    label: String, on: Boolean, minutes: Int, locale: Locale, onToggle: (Boolean) -> Unit, onPickTime: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Palette.Text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(
            PrayerFormat.time(java.time.LocalTime.of(minutes / 60, minutes % 60).atDate(LocalDate.now()).atZone(java.time.ZoneId.systemDefault()), locale),
            color = if (on) Palette.Mint else Palette.TextDim, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = on, onClick = onPickTime).padding(horizontal = 10.dp, vertical = 6.dp),
        )
        Switch(checked = on, onCheckedChange = onToggle)
    }
}

fun kindName(k: CalendarKind) = when (k) {
    CalendarKind.GREGORIAN -> R.string.calendar_gregorian
    CalendarKind.HIJRI -> R.string.calendar_hijri
    CalendarKind.SOLAR -> R.string.calendar_solar
}
