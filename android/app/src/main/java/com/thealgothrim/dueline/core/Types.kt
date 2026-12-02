package com.thealgothrim.dueline.core

/**
 * Dueline's data model, the same as the web app's src/core/types.ts.
 *
 * An Obligation is the template ("Parking, ₹1,500, monthly on the 1st"); its dates are computed,
 * never stored. An Occurrence exists only once something happens to one cycle (paid, skipped,
 * amount entered, moved), keyed by obligation id plus the cycle's original due date.
 *
 * Money is integer paise. Dates are calendar days ("YYYY-MM-DD") in the person's own timezone;
 * only timestamps are epoch milliseconds.
 */

typealias Paise = Long

/** A calendar day, "YYYY-MM-DD". */
typealias IsoDate = String

/** The string Firestore and the web app store for an enum value. */
interface Wire {
  val wire: String
}

inline fun <reified E> fromWire(value: Any?): E? where E : Enum<E>, E : Wire =
    enumValues<E>().firstOrNull { it.wire == value }

enum class Method(override val wire: String) : Wire { UPI("upi"), CARD("card"), BANK("bank"), CASH("cash"), WEB("web") }

enum class Handling(override val wire: String) : Wire { MANUAL("manual"), AUTO("auto") }

enum class AutoVia(override val wire: String) : Wire { CARD("card"), UPI("upi"), BANK("bank"), WALLET("wallet"), OTHER("other") }

enum class Freq(override val wire: String) : Wire { ONCE("once"), DAYS("days"), WEEKS("weeks"), MONTHS("months"), YEARS("years") }

enum class AmountType(override val wire: String) : Wire { FIXED("fixed"), VARIABLE("variable") }

enum class Category(override val wire: String) : Wire {
  CARD("card"), RENT("rent"), MOBILE("mobile"), INTERNET("internet"), ELECTRICITY("electricity"),
  UTILITY("utility"), SUBSCRIPTION("subscription"), EMI("emi"), INSURANCE("insurance"),
  PERSON("person"), TAX("tax"), OTHER("other"),
}

enum class OccStatus(override val wire: String) : Wire { PAID("paid"), SKIPPED("skipped"), AUTOPAID("autopaid"), FAILED("failed") }

enum class AutopayCheck(override val wire: String) : Wire { ASK("ask"), ASSUME("assume") }

data class Recurrence(
    val freq: Freq,
    /** Every N units. 1 = every month, 28 with days = a 28-day recharge. */
    val interval: Int,
    /** The first due date. Nothing exists before it. */
    val start: IsoDate,
    /** Monthly only: always the last day of the month. */
    val eom: Boolean = false,
    /** Last possible due date, inclusive. */
    val until: IsoDate? = null,
    /** Total number of cycles, for EMIs and instalments. */
    val count: Int? = null,
)

data class Obligation(
    val id: String,
    val title: String,
    val category: Category,
    val amountType: AmountType,
    /** The fixed amount, or for a variable bill the usual amount as an estimate. */
    val amount: Paise?,
    val handling: Handling,
    /** Route when it needs you. Ignored while handling is AUTO. */
    val method: Method,
    val autoVia: AutoVia? = null,
    /** Card or account label, e.g. "HDFC Regalia ••4821". Never a full number. */
    val account: String = "",
    val payeeId: String? = null,
    val upi: String = "",
    val payTo: String = "",
    val url: String = "",
    val recurrence: Recurrence,
    /** Remind this many days before the due date. 0 = on the day. */
    val remind: List<Int>,
    val note: String = "",
    /** False = stopped tracking. History stays, nothing new is due. */
    val active: Boolean = true,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

data class Occurrence(
    /** "${obligationId}_${YYYYMMDD of the original due date}" */
    val id: String,
    val obligationId: String,
    /** Original due date. Part of the id, never changes. */
    val due: IsoDate,
    val moveTo: IsoDate? = null,
    val amount: Paise? = null,
    val status: OccStatus? = null,
    val paidOn: IsoDate? = null,
    val paidAmount: Paise? = null,
    val ref: String = "",
    val via: String = "",
    val note: String = "",
    val snoozeUntil: IsoDate? = null,
    /** Title when it was settled, so history keeps the old name after a rename. */
    val title: String = "",
    val updatedAt: Long = 0,
)

data class Payee(
    val id: String,
    val name: String,
    val upi: String = "",
    val phone: String = "",
    val url: String = "",
    val note: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

data class Profile(
    val name: String? = null,
    /** IANA timezone, e.g. "Asia/Kolkata". */
    val tz: String = "Asia/Kolkata",
    val remindHour: Int = 9,
    val evening: Boolean = true,
    val eveningHour: Int = 20,
    val autopayCheck: AutopayCheck = AutopayCheck.ASK,
    /** Day of the month salary lands, for "due before payday". */
    val payday: Int? = null,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/**
 * Where one cycle stands, from the person's point of view.
 * OVERDUE / TODAY / SOON / UPCOMING need you; AUTO is handled; CONFIRM asks if an AutoPay went
 * through; PAID / SKIPPED / AUTOPAID are done.
 */
enum class ItemState { OVERDUE, TODAY, SOON, UPCOMING, AUTO, CONFIRM, PAID, SKIPPED, AUTOPAID }

data class Item(
    /** Occurrence id. */
    val key: String,
    val ob: Obligation,
    val occ: Occurrence?,
    /** Effective due date (moved date if moved). */
    val due: IsoDate,
    val originalDue: IsoDate,
    /** Amount for this cycle, or the estimate for a variable bill. */
    val amount: Paise?,
    /** Variable bill whose amount for this cycle is not in yet. */
    val estimate: Boolean,
    val state: ItemState,
    /** due minus today, in days. Negative means late. */
    val daysLeft: Int,
    /** 1-based cycle number, e.g. EMI 3 of 12. */
    val cycle: Int,
    /** AutoPay treated as paid without confirmation. */
    val assumed: Boolean = false,
)
