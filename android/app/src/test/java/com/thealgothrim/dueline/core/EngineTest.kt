package com.thealgothrim.dueline.core

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The web app's tests/core test files, ported, so both apps agree on what is due and when. */
class EngineTest {
  private fun ob(
      id: String = "o1",
      title: String = "Parking",
      amountType: AmountType = AmountType.FIXED,
      amount: Long? = 150000,
      handling: Handling = Handling.MANUAL,
      autoVia: AutoVia? = null,
      account: String = "",
      rec: Recurrence = Recurrence(Freq.MONTHS, 1, "2026-10-01"),
      remind: List<Int> = listOf(1, 0),
      active: Boolean = true,
      createdAt: Long = 0,
  ) = Obligation(id, title, Category.PERSON, amountType, amount, handling, Method.UPI, autoVia, account, recurrence = rec, remind = remind, active = active, createdAt = createdAt)

  private fun occ(o: Obligation, due: String, status: OccStatus? = null, paidAmount: Long? = null, paidOn: String? = null, moveTo: String? = null, amount: Long? = null, snooze: String? = null) =
      Occurrence(Timeline.occId(o.id, due), o.id, due, moveTo, amount, status, paidOn, paidAmount, snoozeUntil = snooze)

  private fun map(vararg o: Occurrence) = o.associateBy { it.id }

  private fun dates(rec: Recurrence, from: String, to: String) = Schedule.between(rec, from, to).map { it.date }

  // recurrence.test.ts

  @Test
  fun monthlyClampsAndReturns() {
    assertEquals(listOf("2026-01-31", "2026-02-28", "2026-03-31", "2026-04-30", "2026-05-31"), dates(Recurrence(Freq.MONTHS, 1, "2026-01-31"), "2026-01-01", "2026-05-31"))
    assertEquals(listOf("2026-02-28", "2026-03-31", "2026-04-30"), dates(Recurrence(Freq.MONTHS, 1, "2026-02-28", eom = true), "2026-02-01", "2026-04-30"))
    assertEquals(
        listOf("2026-11-15", "2027-02-15", "2027-05-15", "2027-08-15", "2027-11-15"),
        dates(Recurrence(Freq.MONTHS, 3, "2026-11-15"), "2026-01-01", "2027-12-31"),
    )
    assertEquals(listOf("2026-10-01"), dates(Recurrence(Freq.MONTHS, 1, "2026-10-01"), "2026-06-01", "2026-10-15"))
  }

  @Test
  fun otherFrequencies() {
    assertEquals(listOf("2026-09-01", "2026-09-29", "2026-10-27", "2026-11-24"), dates(Recurrence(Freq.DAYS, 28, "2026-09-01"), "2026-09-01", "2026-11-30"))
    val w = dates(Recurrence(Freq.WEEKS, 1, "2026-09-26"), "2026-09-20", "2026-10-12")
    assertEquals(listOf("2026-09-26", "2026-10-03", "2026-10-10"), w)
    assertTrue(w.all { Dates.weekday(it) == 6 })
    assertEquals(
        listOf("2028-02-29", "2029-02-28", "2030-02-28", "2031-02-28", "2032-02-29"),
        dates(Recurrence(Freq.YEARS, 1, "2028-02-29"), "2028-01-01", "2032-12-31"),
    )
    val once = Recurrence(Freq.ONCE, 1, "2026-10-04")
    assertEquals(listOf("2026-10-04"), dates(once, "2026-10-01", "2026-10-31"))
    assertEquals(emptyList<String>(), dates(once, "2026-10-05", "2026-10-31"))
    assertNull(Schedule.next(once, "2026-10-05"))
    assertEquals(listOf("2026-09-26", "2026-09-27", "2026-09-28"), dates(Recurrence(Freq.DAYS, 1, "2000-01-01"), "2026-09-26", "2026-09-28"))
  }

  @Test
  fun limits() {
    val emi = Recurrence(Freq.MONTHS, 1, "2026-10-05", count = 3)
    assertEquals(listOf("2026-10-05", "2026-11-05", "2026-12-05"), dates(emi, "2026-01-01", "2027-12-31"))
    assertEquals("2026-12-05", Schedule.last(emi))
    assertNull(Schedule.next(emi, "2026-12-06"))
    assertEquals(listOf("2026-10-05", "2026-11-05", "2026-12-05"), dates(Recurrence(Freq.MONTHS, 1, "2026-10-05", until = "2026-12-05"), "2026-01-01", "2027-12-31"))
    assertEquals(listOf(Schedule.Cycle("2026-09-10", 8)), Schedule.between(Recurrence(Freq.MONTHS, 1, "2026-01-10"), "2026-09-01", "2026-09-30"))
  }

  @Test
  fun describeReadsLikeAPerson() {
    assertEquals("Monthly on the 1st", Schedule.describe(Recurrence(Freq.MONTHS, 1, "2026-10-01")))
    assertEquals("Monthly on the 22nd", Schedule.describe(Recurrence(Freq.MONTHS, 1, "2026-10-22")))
    assertEquals("Monthly on the 13th", Schedule.describe(Recurrence(Freq.MONTHS, 1, "2026-10-13")))
    assertEquals("Monthly on the last day", Schedule.describe(Recurrence(Freq.MONTHS, 1, "2026-10-31", eom = true)))
    assertEquals("Every quarter on the 5th", Schedule.describe(Recurrence(Freq.MONTHS, 3, "2026-10-05")))
    assertEquals("Every 28 days", Schedule.describe(Recurrence(Freq.DAYS, 28, "2026-10-05")))
    assertEquals("Every Saturday", Schedule.describe(Recurrence(Freq.WEEKS, 1, "2026-09-26")))
    assertEquals("Yearly on 15 Mar", Schedule.describe(Recurrence(Freq.YEARS, 1, "2026-03-15")))
    assertEquals("Monthly on the 5th, 12 times", Schedule.describe(Recurrence(Freq.MONTHS, 1, "2026-10-05", count = 12)))
    assertEquals("Once", Schedule.describe(Recurrence(Freq.ONCE, 1, "2026-10-05")))
  }

  @Test
  fun zonesAndPhrases() {
    assertEquals("2026-10-01T03:30:00Z", Instant.ofEpochMilli(Dates.zonedToUtc("2026-10-01", 9, "Asia/Kolkata")).toString())
    assertEquals("2026-07-01T08:00:00Z", Instant.ofEpochMilli(Dates.zonedToUtc("2026-07-01", 9, "Europe/London")).toString())
    assertEquals("2026-12-01T09:00:00Z", Instant.ofEpochMilli(Dates.zonedToUtc("2026-12-01", 9, "Europe/London")).toString())
    val t = Instant.parse("2026-09-26T20:00:00Z").toEpochMilli()
    assertEquals("2026-09-27", Dates.todayIn("Asia/Kolkata", t))
    assertEquals("2026-09-26", Dates.todayIn("America/New_York", t))
    assertEquals("Today", Dates.relative(0))
    assertEquals("Tomorrow", Dates.relative(1))
    assertEquals("In 5 days", Dates.relative(5))
    assertEquals("3 days late", Dates.relative(-3))
  }

  // timeline.test.ts

  private val TODAY = "2026-09-26"
  private val opts = Timeline.Options(TODAY, "2026-06-01", "2026-11-10", AutopayCheck.ASK)

  @Test
  fun manualStates() {
    val parking = ob(rec = Recurrence(Freq.MONTHS, 1, "2026-08-26"))
    val items = Timeline.build(listOf(parking), emptyMap(), opts)
    assertEquals(mapOf("2026-08-26" to ItemState.OVERDUE, "2026-09-26" to ItemState.TODAY, "2026-10-26" to ItemState.UPCOMING), items.associate { it.due to it.state })
    assertEquals(-31, items[0].daysLeft)
  }

  @Test
  fun paidSkippedMoved() {
    val o = ob(rec = Recurrence(Freq.MONTHS, 1, "2026-09-20"))
    val items =
        Timeline.build(listOf(o), map(occ(o, "2026-09-20", OccStatus.PAID, 140000, "2026-09-21"), occ(o, "2026-10-20", moveTo = "2026-10-02")), opts)
    assertEquals(
        listOf(listOf("2026-09-20", "2026-09-20", ItemState.PAID, 140000L), listOf("2026-10-20", "2026-10-02", ItemState.SOON, 150000L)),
        items.map { listOf(it.originalDue, it.due, it.state, it.amount) },
    )
    val moved = Timeline.build(listOf(o), map(occ(o, "2026-11-20", moveTo = "2026-10-01")), opts.copy(to = "2026-10-15"))
    assertEquals(listOf("2026-09-20", "2026-10-01"), moved.map { it.due })
  }

  @Test
  fun autopayExpectedAskedAssumed() {
    val netflix = ob(id = "n", title = "Netflix", handling = Handling.AUTO, autoVia = AutoVia.CARD, amount = 64900, rec = Recurrence(Freq.MONTHS, 1, "2026-08-15"))
    fun states(check: AutopayCheck, today: String) =
        Timeline.build(listOf(netflix), emptyMap(), opts.copy(today = today, autopayCheck = check)).map { "${it.due}:${it.state.name.lowercase()}${if (it.assumed) "*" else ""}" }
    assertEquals(listOf("2026-08-15:autopaid*", "2026-09-15:autopaid*", "2026-10-15:auto"), states(AutopayCheck.ASK, TODAY))
    assertEquals(listOf("2026-08-15:autopaid*", "2026-09-15:confirm", "2026-10-15:auto"), states(AutopayCheck.ASK, "2026-09-18"))
    assertEquals(listOf("2026-08-15:autopaid*", "2026-09-15:autopaid*", "2026-10-15:auto"), states(AutopayCheck.ASSUME, "2026-09-18"))
    val items = Timeline.build(listOf(netflix), map(occ(netflix, "2026-08-15", OccStatus.AUTOPAID)), opts)
    assertEquals(listOf(true, false, false), items.map { Timeline.confirmedPaid(it) })
  }

  @Test
  fun failedVariableStopped() {
    val o = ob(handling = Handling.AUTO, rec = Recurrence(Freq.ONCE, 1, "2026-09-24"))
    assertEquals(ItemState.OVERDUE, Timeline.build(listOf(o), map(occ(o, "2026-09-24", OccStatus.FAILED)), opts).single().state)
    val card = ob(id = "c", title = "HDFC", amountType = AmountType.VARIABLE, amount = 3000000, rec = Recurrence(Freq.MONTHS, 1, "2026-10-05"))
    val (a, b) = Timeline.build(listOf(card), map(occ(card, "2026-10-05", amount = 4872000)), opts)
    assertEquals(4872000L to false, a.amount to a.estimate)
    assertEquals(3000000L to true, b.amount to b.estimate)
    assertTrue(Timeline.build(listOf(ob(active = false)), emptyMap(), opts).isEmpty())
  }

  @Test
  fun summaryAndSections() {
    val items =
        Timeline.build(
            listOf(
                ob(id = "late", amount = 50000, rec = Recurrence(Freq.ONCE, 1, "2026-09-20")),
                ob(id = "jio", amount = 79900, rec = Recurrence(Freq.ONCE, 1, "2026-09-26")),
                ob(id = "park", amount = 150000, rec = Recurrence(Freq.ONCE, 1, "2026-10-01")),
                ob(id = "far", amount = 999900, rec = Recurrence(Freq.ONCE, 1, "2026-10-20")),
                ob(id = "hdfc", amountType = AmountType.VARIABLE, amount = null, rec = Recurrence(Freq.ONCE, 1, "2026-10-03")),
                ob(id = "claude", handling = Handling.AUTO, amount = 199900, rec = Recurrence(Freq.ONCE, 1, "2026-09-28")),
            ),
            emptyMap(),
            opts,
        )
    val s = Timeline.summarize(items, TODAY, 1)
    assertEquals(Timeline.Total(50000 + 79900 + 150000, 4, 0, 1), s.week)
    assertEquals(50000L, s.overdue.amount)
    assertEquals(199900L, s.auto.amount)
    assertEquals("2026-10-01", s.payday?.date)
    assertEquals(50000L + 79900 + 199900, s.payday?.total?.amount)
    assertEquals(
        listOf(
            Timeline.SectionId.OVERDUE to listOf("late"),
            Timeline.SectionId.TODAY to listOf("jio"),
            Timeline.SectionId.WEEK to listOf("claude", "park", "hdfc"),
            Timeline.SectionId.LATER to listOf("far"),
        ),
        Timeline.sections(items).map { it.id to it.items.map { i -> i.ob.id } },
    )
  }

  @Test
  fun payday() {
    assertEquals("2026-02-28", Timeline.nextPayday("2026-02-10", 31))
    assertEquals("2026-03-31", Timeline.nextPayday("2026-02-28", 31))
    assertEquals("2027-01-01", Timeline.nextPayday("2026-12-15", 1))
    assertEquals("2026-10-01", Timeline.nextPayday("2026-09-01", 1))
  }

  @Test
  fun orphans() {
    val o = ob(rec = Recurrence(Freq.MONTHS, 1, "2026-10-07"))
    val docs = map(occ(o, "2026-09-05", OccStatus.PAID, 150000))
    assertFalse("2026-09-05" in Timeline.build(listOf(o), docs, opts).map { it.due })
    assertTrue("2026-09-05:PAID" in Timeline.build(listOf(o), docs, opts.copy(orphans = true)).map { "${it.due}:${it.state}" })
    assertEquals(listOf("2026-09-05"), Timeline.build(listOf(o.copy(active = false)), docs, opts.copy(orphans = true)).map { it.due })
  }

  // notify.test.ts

  private val profile = Profile(tz = "Asia/Kolkata", remindHour = 9, evening = true, eveningHour = 20, autopayCheck = AutopayCheck.ASK)
  private val NOW = Instant.parse("2026-09-26T06:00:00Z").toEpochMilli()

  private fun iso(t: Long) = Instant.ofEpochMilli(t).toString().take(16)

  @Test
  fun manualReminders() {
    val parking = ob(rec = Recurrence(Freq.ONCE, 1, "2026-10-01"), remind = listOf(3, 1, 0))
    val n = Notify.plan(profile, listOf(parking), emptyMap(), NOW, 30)
    assertEquals(
        listOf(
            "BEFORE 2026-09-28T03:30", "BEFORE 2026-09-30T03:30", "DUE 2026-10-01T03:30", "EVENING 2026-10-01T14:30",
            "LATE 2026-10-02T03:30", "LATE 2026-10-04T03:30", "LATE 2026-10-08T03:30", "LATE 2026-10-15T03:30",
        ),
        n.map { "${it.kind} ${iso(it.fireAt)}" },
    )
    assertEquals(n.size, n.map { it.id }.toSet().size)
    assertEquals(n.map { it.id }, Notify.plan(profile, listOf(parking), emptyMap(), NOW + 3600_000, 30).map { it.id })
    assertEquals("o1_20261001_20261001_b3", n[0].id)
    assertEquals("Parking · ₹1,500", n[0].title)
    assertEquals("Due in 3 days, Thu, 1 Oct. Pay when ready.", n[0].body)
    assertEquals("Due tomorrow. Pay when ready.", n[1].body)
    assertEquals("Parking · ₹1,500 due today", n[2].title)
    assertEquals("Parking is 1 day overdue", n[4].title)
    assertTrue(n.none { Regex("—|PAY NOW").containsMatchIn(it.title + it.body) })
    assertTrue(Notify.plan(profile, listOf(parking), map(occ(parking, "2026-10-01", OccStatus.PAID)), NOW, 30).isEmpty())
    assertEquals(Notify.Kind.DUE, Notify.plan(profile, listOf(parking), map(occ(parking, "2026-10-01", snooze = "2026-10-01")), NOW, 30)[0].kind)
    val created = Instant.parse("2026-10-01T10:00:00Z").toEpochMilli()
    assertEquals(
        listOf(Notify.Kind.EVENING, Notify.Kind.LATE, Notify.Kind.LATE, Notify.Kind.LATE, Notify.Kind.LATE),
        Notify.plan(profile, listOf(parking.copy(createdAt = created)), emptyMap(), NOW, 30).map { it.kind },
    )
    val card = ob(title = "HDFC", amountType = AmountType.VARIABLE, amount = null, remind = listOf(2), rec = Recurrence(Freq.ONCE, 1, "2026-10-05"))
    val first = Notify.plan(profile, listOf(card), emptyMap(), NOW, 30).first()
    assertEquals("HDFC · amount pending", first.title)
    assertTrue(first.body.contains("Add the amount when the bill arrives."))
  }

  @Test
  fun autopayReminders() {
    val claude =
        ob(id = "cl", title = "Claude", handling = Handling.AUTO, autoVia = AutoVia.CARD, account = "HDFC ••4821", amount = 199900, remind = listOf(1), rec = Recurrence(Freq.ONCE, 1, "2026-09-28"))
    val n = Notify.plan(profile, listOf(claude), emptyMap(), NOW, 30)
    assertEquals(listOf("AUTO 2026-09-27T03:30", "CHECK 2026-09-29T03:30"), n.map { "${it.kind} ${iso(it.fireAt)}" })
    assertEquals("Expected to AutoPay tomorrow from HDFC ••4821. Nothing to do.", n[0].body)
    assertEquals(listOf(Notify.Action.AUTOPAID, Notify.Action.FAILED), n[1].actions)
    assertEquals(listOf(Notify.Kind.AUTO), Notify.plan(profile.copy(autopayCheck = AutopayCheck.ASSUME), listOf(claude), emptyMap(), NOW, 30).map { it.kind })
  }

  @Test
  fun ticksAndDigest() {
    val parking = ob(rec = Recurrence(Freq.ONCE, 1, "2026-10-01"), remind = listOf(1, 0))
    val notices = Notify.plan(profile, listOf(parking), emptyMap(), NOW, 30)
    val fire = notices[0].fireAt
    assertTrue(Notify.dueNow(notices, fire - Notify.LOOKAHEAD_MS - 1).isEmpty())
    assertEquals(listOf(Notify.Kind.BEFORE), Notify.dueNow(notices, fire - Notify.LOOKAHEAD_MS + 1).map { it.kind })
    assertTrue(Notify.Kind.BEFORE in Notify.dueNow(notices, fire + Notify.STALE_MS - 1).map { it.kind })
    assertFalse(Notify.Kind.BEFORE in Notify.dueNow(notices, fire + Notify.STALE_MS + 1).map { it.kind })

    val many = (1..4).map { ob(id = "p$it", title = "Bill $it", amount = it * 10000L, remind = listOf(0), rec = Recurrence(Freq.ONCE, 1, "2026-09-27")) }
    val due = Notify.dueNow(Notify.plan(profile, many, emptyMap(), NOW, 30), Instant.parse("2026-09-27T03:40:00Z").toEpochMilli())
    assertEquals(4, due.size)
    val d = Notify.digest(due)
    assertEquals("4 payments need you", d.title)
    assertEquals("Bill 4 ₹400, Bill 3 ₹300, Bill 2 ₹200, +1 more.", d.body)
    assertTrue(Notify.plan(profile, listOf(ob(remind = emptyList(), rec = Recurrence(Freq.ONCE, 1, "2026-09-20"))), emptyMap(), NOW, 30).isEmpty())
  }

  // money.test.ts

  @Test
  fun money() {
    assertEquals("₹1,48,720", Money.inr(14872000))
    assertEquals("₹799.50", Money.inr(79950))
    assertEquals("₹0", Money.inr(0))
    assertEquals("₹ ?", Money.inr(null))
    assertEquals("₹12.4k", Money.compact(1241000))
    assertEquals("₹1.2L", Money.compact(12000000))
    assertEquals(150000L, Money.parse("1500"))
    assertEquals(14872000L, Money.parse("₹ 1,48,720"))
    assertEquals(79950L, Money.parse("799.5"))
    assertEquals(10L, Money.parse("0.1"))
    assertEquals(150000L, Money.parse("1.5k"))
    assertEquals(20000000L, Money.parse("2L"))
    assertEquals(25000L, Money.parse("Rs. 250"))
    assertNull(Money.parse(""))
    assertNull(Money.parse("0"))
    assertNull(Money.parse("abc"))
    assertNull(Money.parse("12.345"))
    assertEquals("1500", Money.toInput(150000))
    assertEquals("799.5", Money.toInput(79950))
    assertEquals("799.05", Money.toInput(79905))
    assertEquals(79905L, Money.parse(Money.toInput(79905)))
    assertEquals("₹1,00,00,000", Money.inr(1000000000))
  }

  @Test
  fun upi() {
    assertEquals("upi://pay?pa=rahul%40okaxis&pn=Rahul&am=1500.00&cu=INR&tn=Parking%20Oct", Upi.link(" Rahul@OKAXIS ", "Rahul", 150000, "Parking Oct"))
    assertEquals("upi://pay?pa=a%40ybl&cu=INR", Upi.link("a@ybl"))
    assertTrue(Upi.isVpa("rahul@okaxis"))
    assertTrue(Upi.isVpa("98xxxx1234@ybl"))
    assertFalse(Upi.isVpa("rahul"))
    assertFalse(Upi.isVpa("@ybl"))
    assertEquals("https://claude.ai/settings/billing", Upi.safeUrl("claude.ai/settings/billing"))
    assertNull(Upi.safeUrl("javascript:alert(1)"))
    assertNull(Upi.safeUrl("intent://x"))
    assertEquals("netflix.com", Upi.hostOf("https://www.netflix.com/account"))
  }

  @Test
  fun marks() {
    assertEquals(Mark.Brand("Spotify", "spotify"), Marks.forObligation("Spotify Premium", null))
    assertEquals(Mark.Brand("ChatGPT", "openai"), Marks.forObligation("ChatGPT Plus", null))
    assertEquals(Mark.Everyday("Parking", "square_parking"), Marks.forObligation("Parking", null))
    assertEquals(Mark.Everyday("Milk", "milk"), Marks.forObligation("Doodh wala", null))
    assertEquals(Mark.Brand("Netflix", "netflix"), Marks.forObligation("Movies", "https://www.netflix.com/account"))
    assertEquals(Mark.Letter("Canva", "C"), Marks.forObligation("Canva Pro", null))
    assertNull(Marks.forObligation("HDFC Regalia", null))
  }
}
