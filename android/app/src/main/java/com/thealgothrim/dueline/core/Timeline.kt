package com.thealgothrim.dueline.core

/**
 * Templates + what happened = the timeline, as src/core/timeline.ts. Every screen, widget and
 * reminder reads cycles through [build], so "what needs you" has exactly one definition.
 *
 * The rule that never bends: expected is not confirmed. An AutoPay whose date has passed is
 * CONFIRM (we ask) unless the person told us to assume, or a week has gone by without an answer.
 */
object Timeline {
  /** How long an unanswered AutoPay check waits before it is assumed paid. */
  const val CONFIRM_DAYS = 7

  /** How far back an unpaid manual cycle can still surface as overdue. */
  const val OVERDUE_LOOKBACK = 120

  fun occId(obligationId: String, due: IsoDate) = "${obligationId}_${due.replace("-", "")}"

  data class Options(
      val today: IsoDate,
      val from: IsoDate,
      val to: IsoDate,
      val autopayCheck: AutopayCheck,
      /** Also settled cycles the schedule no longer produces (calendar, history). */
      val orphans: Boolean = false,
  )

  fun deriveState(ob: Obligation, occ: Occurrence?, due: IsoDate, today: IsoDate, check: AutopayCheck): Pair<ItemState, Boolean> {
    when (occ?.status) {
      OccStatus.PAID -> return ItemState.PAID to false
      OccStatus.SKIPPED -> return ItemState.SKIPPED to false
      OccStatus.AUTOPAID -> return ItemState.AUTOPAID to false
      else -> {}
    }
    val days = Dates.diffDays(today, due)
    if (ob.handling == Handling.MANUAL || occ?.status == OccStatus.FAILED) {
      return when {
        days < 0 -> ItemState.OVERDUE
        days == 0 -> ItemState.TODAY
        days <= 7 -> ItemState.SOON
        else -> ItemState.UPCOMING
      } to false
    }
    if (days >= 0) return ItemState.AUTO to false
    if (check == AutopayCheck.ASSUME || days < -CONFIRM_DAYS) return ItemState.AUTOPAID to true
    return ItemState.CONFIRM to false
  }

  private fun makeItem(ob: Obligation, originalDue: IsoDate, index: Int, occ: Occurrence?, o: Options): Item {
    val due = occ?.moveTo ?: originalDue
    val (state, assumed) = deriveState(ob, occ, due, o.today, o.autopayCheck)
    val known = occ?.amount ?: if (ob.amountType == AmountType.FIXED) ob.amount else null
    val settled = if (state == ItemState.PAID) occ?.paidAmount ?: known else known
    return Item(
        key = occId(ob.id, originalDue),
        ob = ob,
        occ = occ,
        due = due,
        originalDue = originalDue,
        amount = settled ?: ob.amount,
        estimate = settled == null && ob.amount != null && ob.amountType == AmountType.VARIABLE,
        state = state,
        daysLeft = Dates.diffDays(o.today, due),
        cycle = index + 1,
        assumed = assumed,
    )
  }

  /** Every cycle whose effective due date falls in [from, to]. */
  fun build(obligations: List<Obligation>, occs: Map<String, Occurrence>, o: Options): List<Item> {
    val out = ArrayList<Item>()
    val seen = HashSet<String>()
    val active = HashMap<String, Obligation>()
    val every = obligations.associateBy { it.id }
    for (ob in obligations) {
      if (!ob.active) continue
      active[ob.id] = ob
      for (c in Schedule.between(ob.recurrence, o.from, o.to)) {
        val key = occId(ob.id, c.date)
        val occ = occs[key]
        val eff = occ?.moveTo ?: c.date
        if (eff < o.from || eff > o.to) continue
        seen.add(key)
        out.add(makeItem(ob, c.date, c.index, occ, o))
      }
    }
    // A cycle moved into the window from outside it.
    for (occ in occs.values) {
      val moveTo = occ.moveTo ?: continue
      if (occ.id in seen) continue
      val ob = active[occ.obligationId] ?: continue
      if (moveTo < o.from || moveTo > o.to) continue
      val idx = Schedule.between(ob.recurrence, occ.due, occ.due).firstOrNull()?.index ?: continue
      seen.add(occ.id)
      out.add(makeItem(ob, occ.due, idx, occ, o))
    }
    if (o.orphans) {
      for (occ in occs.values) {
        if (occ.id in seen || occ.status == null || occ.status == OccStatus.FAILED) continue
        val ob = every[occ.obligationId] ?: continue
        val eff = occ.moveTo ?: occ.due
        if (eff < o.from || eff > o.to) continue
        val idx = Schedule.between(ob.recurrence, occ.due, occ.due).firstOrNull()?.index ?: 0
        seen.add(occ.id)
        out.add(makeItem(ob, occ.due, idx, occ, o))
      }
    }
    return out.sortedWith(ITEM_ORDER)
  }

  private val STATE_ORDER =
      mapOf(
          ItemState.OVERDUE to 0, ItemState.CONFIRM to 1, ItemState.TODAY to 2, ItemState.SOON to 3,
          ItemState.UPCOMING to 4, ItemState.AUTO to 5, ItemState.PAID to 6, ItemState.AUTOPAID to 7, ItemState.SKIPPED to 8,
      )

  val ITEM_ORDER =
      Comparator<Item> { a, b ->
        if (a.due != b.due) return@Comparator a.due.compareTo(b.due)
        val s = STATE_ORDER.getValue(a.state) - STATE_ORDER.getValue(b.state)
        if (s != 0) return@Comparator s
        val amt = (b.amount ?: 0L).compareTo(a.amount ?: 0L)
        if (amt != 0) amt else a.ob.title.compareTo(b.ob.title)
      }

  fun needsYou(s: ItemState) = s == ItemState.OVERDUE || s == ItemState.TODAY || s == ItemState.SOON || s == ItemState.UPCOMING

  fun isDone(s: ItemState) = s == ItemState.PAID || s == ItemState.AUTOPAID || s == ItemState.SKIPPED

  /** Money we know left. An assumed AutoPay is off the to-do list but never counts as paid. */
  fun confirmedPaid(i: Item) = i.state == ItemState.PAID || (i.state == ItemState.AUTOPAID && !i.assumed)

  data class Total(val amount: Paise = 0, val count: Int = 0, val estimates: Int = 0, val unknown: Int = 0)

  fun total(items: List<Item>): Total {
    var amount = 0L
    var estimates = 0
    var unknown = 0
    for (it in items) {
      val a = it.amount
      if (a == null) unknown++
      else {
        amount += a
        if (it.estimate) estimates++
      }
    }
    return Total(amount, items.size, estimates, unknown)
  }

  /** The next date salary lands, strictly after today. */
  fun nextPayday(today: IsoDate, day: Int): IsoDate {
    val y = Dates.y(today)
    val m = Dates.m(today)
    fun clamp(yy: Int, mm: Int) = Dates.ymd(yy, mm, minOf(day, Dates.daysInMonth(yy, mm)))
    val thisMonth = clamp(y, m)
    if (Dates.d(thisMonth) > Dates.d(today)) return thisMonth
    return if (m == 12) clamp(y + 1, 1) else clamp(y, m + 1)
  }

  data class Payday(val date: IsoDate, val total: Total)

  data class Summary(
      /** Needs you within 7 days, overdue included. */
      val week: Total,
      val overdue: Total,
      /** AutoPays expected within 7 days. */
      val auto: Total,
      val confirm: Int,
      val payday: Payday?,
      /** Everything unsettled in the next 30 days, AutoPay included. */
      val month: Paise,
  )

  fun summarize(items: List<Item>, today: IsoDate, payday: Int?): Summary {
    val week = items.filter { needsYou(it.state) && it.daysLeft <= 7 }
    val pd =
        payday?.let { day ->
          val date = nextPayday(today, day)
          Payday(date, total(items.filter { (needsYou(it.state) || it.state == ItemState.AUTO) && it.due < date }))
        }
    return Summary(
        week = total(week),
        overdue = total(items.filter { it.state == ItemState.OVERDUE }),
        auto = total(items.filter { it.state == ItemState.AUTO && it.daysLeft <= 7 }),
        confirm = items.count { it.state == ItemState.CONFIRM },
        payday = pd,
        month = items.filter { (needsYou(it.state) || it.state == ItemState.AUTO) && it.daysLeft <= 30 }.sumOf { it.amount ?: 0L },
    )
  }

  enum class SectionId(val title: String) {
    CONFIRM("Did these go through?"),
    OVERDUE("Overdue"),
    TODAY("Today"),
    TOMORROW("Tomorrow"),
    WEEK("This week"),
    LATER("Later"),
  }

  data class Section(val id: SectionId, val items: List<Item>)

  /**
   * The Due screen's groups. Settled cycles stay visible (muted) in the group of their date so a
   * tap on "Paid" has somewhere to land; past settled ones drop off.
   */
  fun sections(items: List<Item>, today: IsoDate? = null): List<Section> {
    val groups = SectionId.entries.associateWith { ArrayList<Item>() }
    for (it in items) {
      val g =
          when {
            it.state == ItemState.CONFIRM -> SectionId.CONFIRM
            it.state == ItemState.OVERDUE -> SectionId.OVERDUE
            isDone(it.state) && it.daysLeft < 0 && today != null && it.occ?.paidOn == today -> SectionId.TODAY
            isDone(it.state) && it.daysLeft < 0 -> null
            it.daysLeft <= 0 -> SectionId.TODAY
            it.daysLeft == 1 -> SectionId.TOMORROW
            it.daysLeft <= 7 -> SectionId.WEEK
            else -> SectionId.LATER
          } ?: continue
      groups.getValue(g).add(it)
    }
    return SectionId.entries.filter { groups.getValue(it).isNotEmpty() }.map { Section(it, groups.getValue(it)) }
  }

  data class Window(val from: IsoDate, val to: IsoDate)

  fun dueWindow(today: IsoDate, ahead: Int = 45) = Window(Dates.addDays(today, -OVERDUE_LOOKBACK), Dates.addDays(today, ahead))

  /** Any single cycle by its key, including stopped obligations and far dates. */
  fun itemFor(key: String, obligations: List<Obligation>, occs: Map<String, Occurrence>, today: IsoDate, check: AutopayCheck): Item? {
    val m = Regex("^(.+)_(\\d{4})(\\d{2})(\\d{2})$").matchEntire(key) ?: return null
    val ob = obligations.firstOrNull { it.id == m.groupValues[1] } ?: return null
    val due = "${m.groupValues[2]}-${m.groupValues[3]}-${m.groupValues[4]}"
    val occ = occs[occId(ob.id, due)]
    val eff = occ?.moveTo ?: due
    val from = if (eff < due) eff else due
    val to = if (eff > due) eff else due
    return build(listOf(ob.copy(active = true)), occs, Options(today, from, to, check, orphans = true)).firstOrNull { it.key == key }
  }

  /** The next unsettled cycle of an obligation. */
  fun nextItem(ob: Obligation, occs: Map<String, Occurrence>, today: IsoDate, check: AutopayCheck): Item? =
      build(listOf(ob.copy(active = true)), occs, Options(today, Dates.addDays(today, -120), Dates.addDays(today, 800), check))
          .firstOrNull { !isDone(it.state) }
}
