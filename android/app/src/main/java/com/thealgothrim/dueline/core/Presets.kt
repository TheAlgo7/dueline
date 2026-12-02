package com.thealgothrim.dueline.core

/**
 * Starting points for the add sheet, as src/core/presets.ts. A preset only pre-fills; everything
 * stays editable. Links are the services' own account pages.
 */
object Presets {
  data class Kind(
      val category: Category,
      val label: String,
      val hint: String,
      val amountType: AmountType,
      val handling: Handling,
      val method: Method,
      val autoVia: AutoVia? = null,
      val freq: Freq,
      val interval: Int,
      val remind: List<Int>,
  )

  private val V = AmountType.VARIABLE
  private val F = AmountType.FIXED
  private val M = Handling.MANUAL
  private val A = Handling.AUTO

  val KINDS =
      listOf(
          Kind(Category.CARD, "Credit card", "HDFC Regalia", V, M, Method.WEB, null, Freq.MONTHS, 1, listOf(5, 2, 0)),
          Kind(Category.RENT, "Rent", "Flat rent", F, M, Method.UPI, null, Freq.MONTHS, 1, listOf(3, 0)),
          Kind(Category.PERSON, "Someone I pay", "Maid, parking, car wash", F, M, Method.UPI, null, Freq.MONTHS, 1, listOf(1, 0)),
          Kind(Category.SUBSCRIPTION, "Subscription", "Netflix", F, A, Method.CARD, AutoVia.CARD, Freq.MONTHS, 1, listOf(1)),
          Kind(Category.MOBILE, "Mobile", "Jio postpaid", F, M, Method.WEB, null, Freq.MONTHS, 1, listOf(2, 0)),
          Kind(Category.ELECTRICITY, "Electricity", "BSES", V, M, Method.WEB, null, Freq.MONTHS, 1, listOf(3, 0)),
          Kind(Category.INTERNET, "Internet", "Home WiFi", F, M, Method.WEB, null, Freq.MONTHS, 1, listOf(2, 0)),
          Kind(Category.EMI, "EMI / loan", "Car loan", F, A, Method.BANK, AutoVia.BANK, Freq.MONTHS, 1, listOf(2)),
          Kind(Category.INSURANCE, "Insurance", "Health insurance", F, M, Method.WEB, null, Freq.YEARS, 1, listOf(15, 5, 1)),
          Kind(Category.UTILITY, "Other bill", "Water, gas, society", V, M, Method.WEB, null, Freq.MONTHS, 1, listOf(2, 0)),
          Kind(Category.TAX, "Tax", "Advance tax", V, M, Method.WEB, null, Freq.ONCE, 1, listOf(7, 2, 0)),
          Kind(Category.OTHER, "One-off", "Pay back Rohan", F, M, Method.UPI, null, Freq.ONCE, 1, listOf(1, 0)),
      )

  fun kindFor(category: Category) = KINDS.firstOrNull { it.category == category } ?: KINDS.last()

  data class Service(
      val name: String,
      val category: Category,
      val url: String,
      val handling: Handling,
      val autoVia: AutoVia?,
      val method: Method,
      val freq: Freq? = null,
  )

  val SERVICES =
      listOf(
          Service("Netflix", Category.SUBSCRIPTION, "https://www.netflix.com/account", A, AutoVia.CARD, Method.CARD),
          Service("Spotify", Category.SUBSCRIPTION, "https://www.spotify.com/account/overview/", A, AutoVia.CARD, Method.CARD),
          Service("YouTube Premium", Category.SUBSCRIPTION, "https://www.youtube.com/paid_memberships", A, AutoVia.CARD, Method.CARD),
          Service("Claude", Category.SUBSCRIPTION, "https://claude.ai/settings/billing", A, AutoVia.CARD, Method.CARD),
          Service("ChatGPT", Category.SUBSCRIPTION, "https://chatgpt.com", A, AutoVia.CARD, Method.CARD),
          Service("Google One", Category.SUBSCRIPTION, "https://one.google.com", A, AutoVia.UPI, Method.UPI),
          Service("Amazon Prime", Category.SUBSCRIPTION, "https://www.amazon.in/gp/primecentral", A, AutoVia.CARD, Method.CARD, Freq.YEARS),
          Service("Apple", Category.SUBSCRIPTION, "https://support.apple.com/billing", A, AutoVia.CARD, Method.CARD),
          Service("Disney+ Hotstar", Category.SUBSCRIPTION, "https://www.hotstar.com", A, AutoVia.UPI, Method.UPI),
          Service("Jio", Category.MOBILE, "https://www.jio.com", M, null, Method.WEB),
          Service("Airtel", Category.MOBILE, "https://www.airtel.in", M, null, Method.WEB),
          Service("Vi", Category.MOBILE, "https://www.myvi.in", M, null, Method.WEB),
          Service("GitHub", Category.SUBSCRIPTION, "https://github.com/settings/billing", A, AutoVia.CARD, Method.CARD),
          Service("Vercel", Category.SUBSCRIPTION, "https://vercel.com/account/billing", A, AutoVia.CARD, Method.CARD),
      )

  fun matchService(title: String): Service? {
    val t = title.trim().lowercase()
    if (t.length < 3) return null
    return SERVICES.firstOrNull { it.name.lowercase() == t || it.name.lowercase().startsWith(t) }
  }

  val METHOD_LABEL =
      mapOf(Method.UPI to "UPI", Method.CARD to "Card", Method.BANK to "Bank transfer", Method.CASH to "Cash", Method.WEB to "Website or app")

  val AUTO_LABEL =
      mapOf(AutoVia.CARD to "Card", AutoVia.UPI to "UPI AutoPay", AutoVia.BANK to "Bank mandate", AutoVia.WALLET to "Wallet", AutoVia.OTHER to "Other")

  fun categoryLabel(c: Category) = kindFor(c).label

  /** "HDFC Regalia ••4821" under a title of "HDFC Regalia" reads as "••4821". */
  private fun withoutTitle(account: String, title: String): String {
    val a = account.trim()
    val t = title.trim()
    if (t.isNotEmpty() && a.lowercase().startsWith(t.lowercase()) && a.length > t.length) return a.substring(t.length).trim().ifEmpty { a }
    return a
  }

  /** "UPI to Rahul", "AutoPay · HDFC ••4821", "jio.com", "Cash". */
  fun routeText(ob: Obligation): String {
    if (ob.handling == Handling.AUTO) {
      val via = ob.account.ifBlank { ob.autoVia?.let { AUTO_LABEL[it] } ?: "" }
      return if (via.isNotEmpty()) "AutoPay · $via" else "AutoPay"
    }
    return when (ob.method) {
      Method.UPI -> if (ob.payTo.isNotBlank()) "UPI to ${ob.payTo}" else if (ob.upi.isNotBlank()) "UPI · ${ob.upi}" else "UPI"
      Method.WEB -> if (ob.category == Category.CARD && ob.account.isNotBlank()) withoutTitle(ob.account, ob.title) else Upi.hostOf(ob.url).ifEmpty { "Website or app" }
      Method.CARD -> if (ob.account.isNotBlank()) "Card · ${withoutTitle(ob.account, ob.title)}" else "Card"
      Method.BANK -> if (ob.account.isNotBlank()) "Bank · ${ob.account}" else "Bank transfer"
      Method.CASH -> "Cash"
    }
  }

  /** What "Paid with" defaults to for this route. */
  fun viaFor(method: Method) =
      when (method) {
        Method.UPI -> "UPI"
        Method.CASH -> "Cash"
        Method.CARD -> "Card"
        Method.BANK -> "Bank"
        Method.WEB -> "Online"
      }
}
