package com.thealgothrim.dueline.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Calendar-day arithmetic, as src/core/dates.ts. Due dates are days, not instants; "today" is
 * always asked of a specific timezone (the person's profile timezone, not the phone's).
 */
object Dates {
  private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
  private val MONTHS_LONG =
      listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
  private val DAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
  private val DAYS_LONG = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")

  fun toDay(iso: IsoDate): Long = LocalDate.parse(iso).toEpochDay()

  fun fromDay(n: Long): IsoDate = LocalDate.ofEpochDay(n).toString()

  fun ymd(y: Int, m: Int, d: Int): IsoDate = LocalDate.of(y, m, d).toString()

  fun y(iso: IsoDate) = iso.substring(0, 4).toInt()

  fun m(iso: IsoDate) = iso.substring(5, 7).toInt()

  fun d(iso: IsoDate) = iso.substring(8, 10).toInt()

  fun addDays(iso: IsoDate, n: Int): IsoDate = fromDay(toDay(iso) + n)

  /** b minus a, in days. */
  fun diffDays(a: IsoDate, b: IsoDate): Int = (toDay(b) - toDay(a)).toInt()

  fun daysInMonth(y: Int, m: Int): Int = java.time.YearMonth.of(y, m).lengthOfMonth()

  /** 0 = Sunday. */
  fun weekday(iso: IsoDate): Int = LocalDate.parse(iso).dayOfWeek.value % 7

  fun isValid(s: String?): Boolean {
    if (s == null || !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(s)) return false
    val mm = m(s)
    val dd = d(s)
    return mm in 1..12 && dd >= 1 && dd <= daysInMonth(y(s), mm)
  }

  fun zone(tz: String): ZoneId = runCatching { ZoneId.of(tz) }.getOrElse { ZoneId.of("Asia/Kolkata") }

  data class Zoned(val date: IsoDate, val hour: Int, val minute: Int)

  fun zoned(tz: String, at: Long = System.currentTimeMillis()): Zoned {
    val t = Instant.ofEpochMilli(at).atZone(zone(tz))
    return Zoned(t.toLocalDate().toString(), t.hour, t.minute)
  }

  fun todayIn(tz: String, at: Long = System.currentTimeMillis()): IsoDate = zoned(tz, at).date

  /** The epoch-ms instant of a local wall-clock time in a timezone. */
  fun zonedToUtc(date: IsoDate, hour: Int, tz: String, minute: Int = 0): Long =
      LocalDateTime.of(LocalDate.parse(date), java.time.LocalTime.of(hour, minute)).atZone(zone(tz)).toInstant().toEpochMilli()

  fun isValidTimeZone(tz: String) = runCatching { ZoneId.of(tz) }.isSuccess

  fun deviceTimeZone(): String = runCatching { ZoneId.systemDefault().id }.getOrDefault("Asia/Kolkata")

  fun monthName(m: Int, long: Boolean = false) = (if (long) MONTHS_LONG else MONTHS)[m - 1]

  fun dayName(wd: Int, long: Boolean = false) = (if (long) DAYS_LONG else DAYS)[wd]

  /** "4 Oct" */
  fun shortDate(iso: IsoDate) = "${d(iso)} ${MONTHS[m(iso) - 1]}"

  /** "Sat, 4 Oct" (adds the year when it differs from today's). */
  fun mediumDate(iso: IsoDate, today: IsoDate? = null): String {
    val yearPart = if (today != null && y(today) != y(iso)) " ${y(iso)}" else ""
    return "${DAYS[weekday(iso)]}, ${d(iso)} ${MONTHS[m(iso) - 1]}$yearPart"
  }

  /** "Saturday, 26 September" */
  fun longDate(iso: IsoDate) = "${DAYS_LONG[weekday(iso)]}, ${d(iso)} ${MONTHS_LONG[m(iso) - 1]}"

  /** "Today", "Tomorrow", "In 5 days", "2 days late". */
  fun relative(daysLeft: Int): String =
      when {
        daysLeft == 0 -> "Today"
        daysLeft == 1 -> "Tomorrow"
        daysLeft == -1 -> "Yesterday"
        daysLeft > 1 -> "In $daysLeft days"
        else -> "${-daysLeft} days late"
      }

  /** "9 am", "8 pm": his 12-hour, lowercase style. */
  fun hourLabel(h: Int): String {
    val suffix = if (h < 12) "am" else "pm"
    val hh = if (h % 12 == 0) 12 else h % 12
    return "$hh $suffix"
  }

  /** "2:50 pm" */
  fun timeLabel(hour: Int, minute: Int): String {
    val suffix = if (hour < 12) "am" else "pm"
    val hh = if (hour % 12 == 0) 12 else hour % 12
    return "$hh:${minute.toString().padStart(2, '0')} $suffix"
  }

  fun ordinal(n: Int): String {
    val s = n % 100
    if (s in 11..13) return "${n}th"
    return when (n % 10) {
      1 -> "${n}st"
      2 -> "${n}nd"
      3 -> "${n}rd"
      else -> "${n}th"
    }
  }
}
