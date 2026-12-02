package com.thealgothrim.dueline.core

/**
 * What to tell someone, and when, as src/core/notify.ts: a pure function of the schedule and the
 * clock. The phone adds the only state, a sent log keyed by [Notice.id], which makes every check
 * idempotent.
 *
 * Tone: calm assistant, not a collections desk. AutoPays are announced, never demanded.
 */
object Notify {
  enum class Kind { BEFORE, DUE, EVENING, LATE, AUTO, CHECK }

  enum class Action { PAY, PAID, AUTOPAID, FAILED }

  data class Notice(
      /** Dedupe key. Unique per cycle, effective due date and reminder. */
      val id: String,
      val fireAt: Long,
      val kind: Kind,
      val itemKey: String,
      val title: String,
      val body: String,
      val actions: List<Action>,
      /** Counts toward "needs you" in a digest. */
      val needsYou: Boolean,
      val amountText: String,
      val label: String,
  )

  /** Overdue nudges, in days after the due date. Then it goes quiet. */
  val LATE_STEPS = listOf(1, 3, 7, 14)

  /** A notice more than this late is dropped, not sent (phone was off, etc.). */
  const val STALE_MS = 18 * 3600_000L

  /** How early a notice may go out (the web server's hourly tick; the phone uses it as slack). */
  const val LOOKAHEAD_MS = 45 * 60_000L

  private fun amountText(it: Item): String {
    val a = it.amount ?: return "amount pending"
    return if (it.estimate) "about ${Money.inr(a)}" else Money.inr(a)
  }

  private fun cap(s: String) = s.replaceFirstChar { it.uppercase() }

  private fun viaText(ob: Obligation): String {
    if (ob.handling != Handling.AUTO) return ""
    if (ob.account.isNotBlank()) return " from ${ob.account}"
    return when (ob.autoVia) {
      AutoVia.CARD -> " on your card"
      AutoVia.UPI -> " through UPI AutoPay"
      AutoVia.BANK -> " from your bank"
      AutoVia.WALLET -> " from your wallet"
      else -> ""
    }
  }

  private fun days(n: Int) = if (n == 1) "1 day" else "$n days"

  fun plan(profile: Profile, obligations: List<Obligation>, occs: Map<String, Occurrence>, now: Long, horizon: Int = 0): List<Notice> {
    val today = Dates.todayIn(profile.tz, now)
    val maxLead = maxOf(1, obligations.flatMap { it.remind }.maxOrNull() ?: 1)
    val items =
        Timeline.build(
            obligations,
            occs,
            Timeline.Options(
                today,
                Dates.addDays(today, -minOf(Timeline.OVERDUE_LOOKBACK, 20)),
                Dates.addDays(today, maxOf(horizon, maxLead + 1)),
                profile.autopayCheck,
            ),
        )
    val out = ArrayList<Notice>()
    fun at(date: IsoDate, hour: Int) = Dates.zonedToUtc(date, hour, profile.tz)

    for (it in items) {
      if (Timeline.isDone(it.state)) continue
      val ob = it.ob
      val amt = amountText(it)
      val label = ob.title
      val snooze = it.occ?.snoozeUntil
      fun push(date: IsoDate, suffix: String, kind: Kind, fireAt: Long, title: String, body: String, actions: List<Action>, needs: Boolean) {
        if (snooze != null && date < snooze) return
        if (fireAt < ob.createdAt) return // added after this reminder's moment
        out.add(Notice("${it.key}_${it.due.replace("-", "")}_$suffix", fireAt, kind, it.key, title, body, actions, needs, amt, label))
      }
      val manual = listOf(Action.PAY, Action.PAID)

      if (ob.handling == Handling.MANUAL || it.occ?.status == OccStatus.FAILED) {
        val pending = it.amount == null || it.estimate
        for (lead in ob.remind) {
          if (lead <= 0) continue
          val date = Dates.addDays(it.due, -lead)
          push(
              date, "b$lead", Kind.BEFORE, at(date, profile.remindHour), "$label · $amt",
              (if (lead == 1) "Due tomorrow." else "Due in ${days(lead)}, ${Dates.mediumDate(it.due)}.") +
                  if (pending && ob.amountType == AmountType.VARIABLE) " Add the amount when the bill arrives." else " Pay when ready.",
              manual, true,
          )
        }
        if (0 in ob.remind) {
          push(it.due, "d0", Kind.DUE, at(it.due, profile.remindHour), "$label · $amt due today", "Needs your attention today.", manual, true)
        }
        if (profile.evening && ob.remind.isNotEmpty()) {
          push(it.due, "eve", Kind.EVENING, at(it.due, profile.eveningHour), "$label is still unpaid", "${cap(amt)} was due today.", manual, true)
        }
        if (ob.remind.isNotEmpty()) {
          for (step in LATE_STEPS) {
            val date = Dates.addDays(it.due, step)
            push(date, "l$step", Kind.LATE, at(date, profile.remindHour), "$label is ${days(step)} overdue", "${cap(amt)} is still marked unpaid.", manual, true)
          }
        }
        continue
      }

      // AutoPay: one heads-up the day before, then (if asked) one check after.
      if (ob.remind.isNotEmpty()) {
        val date = Dates.addDays(it.due, -1)
        push(date, "a1", Kind.AUTO, at(date, profile.remindHour), "$label · $amt", "Expected to AutoPay tomorrow${viaText(ob)}. Nothing to do.", emptyList(), false)
      }
      if (profile.autopayCheck == AutopayCheck.ASK) {
        val date = Dates.addDays(it.due, 1)
        push(
            date, "chk", Kind.CHECK, at(date, profile.remindHour), "Did $label go through?",
            "${cap(amt)} was due to AutoPay yesterday.", listOf(Action.AUTOPAID, Action.FAILED), false,
        )
      }
    }
    return out.sortedBy { it.fireAt }
  }

  /** The notices that should be out at `now`, before checking the sent log. */
  fun dueNow(notices: List<Notice>, now: Long, early: Long = LOOKAHEAD_MS): List<Notice> =
      notices.filter { it.fireAt <= now + early && it.fireAt > now - STALE_MS }

  data class Digest(val title: String, val body: String)

  /** Three or more at once become one digest: five buzzes at 9 am is the noise this app removes. */
  fun digest(notices: List<Notice>): Digest {
    val need = notices.filter { it.needsYou }
    val title =
        if (need.isNotEmpty()) "${need.size} ${if (need.size == 1) "payment needs" else "payments need"} you"
        else "${notices.size} AutoPays coming up"
    val base = need.ifEmpty { notices }
    val listed = base.take(3).map { "${it.label} ${it.amountText}" }
    val more = base.size - listed.size
    val autoNote = if (need.isNotEmpty() && notices.size > need.size) " ${notices.size - need.size} more on AutoPay." else ""
    return Digest(title, listed.joinToString(", ") + (if (more > 0) ", +$more more." else ".") + autoNote)
  }

  fun upcoming(notices: List<Notice>, now: Long, limit: Int = 5) = notices.filter { it.fireAt > now }.take(limit)
}
