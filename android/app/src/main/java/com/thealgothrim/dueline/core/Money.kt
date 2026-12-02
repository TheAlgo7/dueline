package com.thealgothrim.dueline.core

import java.math.BigInteger
import java.net.URI
import java.net.URLEncoder

/** Money is integer paise everywhere; rupees exist only at the edges, as src/core/money.ts. */
object Money {
  /** Indian grouping: 1,48,720. */
  private fun group(rupees: Long): String {
    val s = rupees.toString()
    if (s.length <= 3) return s
    val last3 = s.takeLast(3)
    var head = s.dropLast(3)
    val parts = ArrayList<String>()
    while (head.length > 2) {
      parts.add(0, head.takeLast(2))
      head = head.dropLast(2)
    }
    if (head.isNotEmpty()) parts.add(0, head)
    return parts.joinToString(",") + "," + last3
  }

  /** Digits only, no symbol: "1,48,720" or "799.50". */
  fun digits(p: Paise): String {
    val abs = kotlin.math.abs(p)
    val whole = group(abs / 100)
    val frac = abs % 100
    return if (frac == 0L) whole else "$whole.${frac.toString().padStart(2, '0')}"
  }

  /** "₹1,48,720" or "₹799.50"; "₹ ?" when unknown. */
  fun inr(p: Paise?): String {
    if (p == null) return "₹ ?"
    return (if (p < 0) "-" else "") + "₹" + digits(p)
  }

  /** ₹850, ₹12.4k, ₹1.2L, ₹3.4Cr. */
  fun compact(p: Paise): String {
    val r = kotlin.math.abs(p) / 100.0
    val sign = if (p < 0) "-" else ""
    return when {
      r < 1000 -> "$sign₹${Math.round(r)}"
      r < 100000 -> "$sign₹${trim(r / 1000)}k"
      r < 10000000 -> "$sign₹${trim(r / 100000)}L"
      else -> "$sign₹${trim(r / 10000000)}Cr"
    }
  }

  private fun trim(n: Double): String {
    val s = if (n >= 100) Math.round(n).toString() else String.format(java.util.Locale.US, "%.1f", n)
    return if (s.endsWith(".0")) s.dropLast(2) else s
  }

  private val AMOUNT = Regex("^(\\d+(?:\\.\\d{0,2})?)(k|l|lakh|cr)?$")

  /** "1500", "1,500", "₹ 1,500.5", "1.5k", "2L" to paise; null if not a positive amount. */
  fun parse(input: String): Paise? {
    val s = input.trim().lowercase().replace(Regex("[₹,\\s]"), "").replace(Regex("^rs\\.?"), "")
    if (s.isEmpty()) return null
    val m = AMOUNT.matchEntire(s) ?: return null
    val mult =
        when (m.groupValues[2]) {
          "k" -> 1000L
          "l", "lakh" -> 100000L
          "cr" -> 10000000L
          else -> 1L
        }
    val parts = m.groupValues[1].split(".")
    val ints = parts[0]
    val frac = (parts.getOrElse(1) { "" } + "00").take(2)
    val total = (BigInteger(ints) * BigInteger.valueOf(100) + BigInteger(frac)) * BigInteger.valueOf(mult)
    if (total.signum() <= 0 || total > BigInteger.valueOf(100_000_000_000L)) return null
    return total.toLong()
  }

  /** Paise to the plain rupee string an input field shows: "1500" or "799.5". */
  fun toInput(p: Paise?): String {
    if (p == null) return ""
    val r = p / 100
    val f = p % 100
    if (f == 0L) return r.toString()
    return "$r.${f.toString().padStart(2, '0').removeSuffix("0")}"
  }
}

/**
 * UPI handoff (NPCI linking spec), as src/core/upi.ts. Dueline never moves money: it builds the
 * standard upi://pay link and the phone's own UPI app does the rest.
 */
object Upi {
  private val VPA = Regex("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,255}@[a-zA-Z][a-zA-Z0-9.-]{1,63}$")

  fun isVpa(s: String?): Boolean = s != null && VPA.matches(s.trim())

  fun normalize(s: String): String = s.trim().replace(Regex("\\s+"), "").lowercase()

  private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

  fun link(vpa: String, name: String? = null, amount: Paise? = null, note: String? = null): String {
    val q = ArrayList<String>()
    q.add("pa=${enc(normalize(vpa))}")
    if (!name.isNullOrBlank()) q.add("pn=${enc(name.take(40))}")
    if (amount != null && amount > 0) q.add("am=${amount / 100}.${(amount % 100).toString().padStart(2, '0')}")
    q.add("cu=INR")
    if (!note.isNullOrBlank()) q.add("tn=${enc(note.take(50))}")
    return "upi://pay?" + q.joinToString("&")
  }

  /** Only http(s) links are ever opened from stored data. */
  fun safeUrl(s: String?): String? {
    if (s.isNullOrBlank()) return null
    val t = s.trim()
    val withScheme = if (Regex("^[a-z][a-z0-9+.-]*:", RegexOption.IGNORE_CASE).containsMatchIn(t)) t else "https://$t"
    return runCatching {
          val u = URI(withScheme)
          if ((u.scheme == "https" || u.scheme == "http") && !u.host.isNullOrBlank()) {
            if (u.rawPath.isNullOrEmpty()) "$withScheme/" else withScheme
          } else null
        }
        .getOrNull()
  }

  /** "claude.ai" from "https://claude.ai/settings/billing". */
  fun hostOf(url: String?): String {
    val u = safeUrl(url) ?: return ""
    return runCatching { URI(u).host.removePrefix("www.") }.getOrDefault("")
  }
}
