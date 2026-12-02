package com.thealgothrim.dueline.core

/**
 * When is this due? Pure date generation from a Recurrence, as src/core/recurrence.ts. Cycles are
 * computed on demand for any window, never stored ahead of time.
 */
object Schedule {
  data class Cycle(val date: IsoDate, val index: Int)

  private fun withinLimits(rec: Recurrence, index: Int, date: IsoDate): Boolean {
    if (rec.count != null && index >= rec.count) return false
    if (rec.until != null && date > rec.until) return false
    return true
  }

  fun cycleDate(rec: Recurrence, index: Int): IsoDate {
    val n = maxOf(1, rec.interval)
    return when (rec.freq) {
      Freq.ONCE -> rec.start
      Freq.DAYS -> Dates.addDays(rec.start, index * n)
      Freq.WEEKS -> Dates.addDays(rec.start, index * 7 * n)
      Freq.MONTHS -> {
        val total = Dates.m(rec.start) - 1 + index * n
        val y = Dates.y(rec.start) + Math.floorDiv(total, 12)
        val m = Math.floorMod(total, 12) + 1
        val last = Dates.daysInMonth(y, m)
        // "31st" in a 30-day month is the 30th, and February is the 28th/29th.
        val d = if (rec.eom) last else minOf(Dates.d(rec.start), last)
        Dates.ymd(y, m, d)
      }
      Freq.YEARS -> {
        val y = Dates.y(rec.start) + index * n
        val m = Dates.m(rec.start)
        Dates.ymd(y, m, minOf(Dates.d(rec.start), Dates.daysInMonth(y, m)))
      }
    }
  }

  /** A cycle index at or before the first cycle on/after `from`, cheaply. */
  private fun firstIndexNear(rec: Recurrence, from: IsoDate): Int {
    val gap = Dates.diffDays(rec.start, from)
    if (gap <= 0) return 0
    val n = maxOf(1, rec.interval)
    return when (rec.freq) {
      Freq.ONCE -> 0
      Freq.DAYS -> maxOf(0, gap / n - 1)
      Freq.WEEKS -> maxOf(0, gap / (7 * n) - 1)
      Freq.MONTHS -> maxOf(0, gap / (31 * n) - 1)
      Freq.YEARS -> maxOf(0, gap / (366 * n) - 1)
    }
  }

  /** Every cycle with from <= date <= to, in order. */
  fun between(rec: Recurrence, from: IsoDate, to: IsoDate): List<Cycle> {
    val out = ArrayList<Cycle>()
    if (to < from) return out
    if (rec.freq == Freq.ONCE) {
      if (rec.start in from..to && withinLimits(rec, 0, rec.start)) out.add(Cycle(rec.start, 0))
      return out
    }
    var i = firstIndexNear(rec, from)
    // Hard stop so a malformed rule can never spin.
    repeat(5000) {
      val date = cycleDate(rec, i)
      if (date > to) return out
      if (!withinLimits(rec, i, date)) return out
      if (date >= from) out.add(Cycle(date, i))
      i++
    }
    return out
  }

  /** The first cycle on or after `from`, or null when the schedule has ended. */
  fun next(rec: Recurrence, from: IsoDate): Cycle? {
    if (rec.freq == Freq.ONCE) return if (rec.start >= from && withinLimits(rec, 0, rec.start)) Cycle(rec.start, 0) else null
    var i = firstIndexNear(rec, from)
    repeat(5000) {
      val date = cycleDate(rec, i)
      if (!withinLimits(rec, i, date)) return null
      if (date >= from) return Cycle(date, i)
      i++
    }
    return null
  }

  /** The last cycle date, when the schedule is finite. */
  fun last(rec: Recurrence): IsoDate? {
    if (rec.freq == Freq.ONCE) return rec.start
    if (rec.count != null) return cycleDate(rec, rec.count - 1)
    if (rec.until != null) return between(rec, rec.start, rec.until).lastOrNull()?.date
    return null
  }

  /** "Every month on the 5th", "Every 28 days", "Once". */
  fun describe(rec: Recurrence): String {
    val n = maxOf(1, rec.interval)
    val d = Dates.d(rec.start)
    val tail = if (rec.count != null && rec.count > 0) ", ${rec.count} times" else ""
    return when (rec.freq) {
      Freq.ONCE -> "Once"
      Freq.DAYS -> if (n == 1) "Every day$tail" else "Every $n days$tail"
      Freq.WEEKS -> {
        val wd = Dates.dayName(Dates.weekday(rec.start), long = true)
        if (n == 1) "Every $wd$tail" else "Every $n weeks on $wd$tail"
      }
      Freq.MONTHS -> {
        val on = if (rec.eom) "the last day" else "the ${Dates.ordinal(d)}"
        when (n) {
          1 -> "Monthly on $on$tail"
          3 -> "Every quarter on $on$tail"
          6 -> "Every 6 months on $on$tail"
          else -> "Every $n months on $on$tail"
        }
      }
      Freq.YEARS -> {
        val mon = Dates.monthName(Dates.m(rec.start))
        if (n == 1) "Yearly on $d $mon$tail" else "Every $n years on $d $mon$tail"
      }
    }
  }
}
