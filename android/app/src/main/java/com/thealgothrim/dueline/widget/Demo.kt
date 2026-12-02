package com.thealgothrim.dueline.widget

import com.thealgothrim.dueline.core.AmountType
import com.thealgothrim.dueline.core.AutoVia
import com.thealgothrim.dueline.core.Category
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.Freq
import com.thealgothrim.dueline.core.Handling
import com.thealgothrim.dueline.core.Method
import com.thealgothrim.dueline.core.Obligation
import com.thealgothrim.dueline.core.Payee
import com.thealgothrim.dueline.core.Profile
import com.thealgothrim.dueline.core.Recurrence
import com.thealgothrim.dueline.data.Book

/** Generic example payments for the widget picker's previews. Never anyone's real data. */
object Demo {
  fun model(): Model {
    val tz = Dates.deviceTimeZone()
    val today = Dates.todayIn(tz)
    fun ob(id: String, title: String, c: Category, rupees: Long, inDays: Int, auto: Boolean = false, method: Method = Method.UPI, variable: Boolean = false) =
        Obligation(
            id = id, title = title, category = c, amountType = if (variable) AmountType.VARIABLE else AmountType.FIXED, amount = rupees * 100,
            handling = if (auto) Handling.AUTO else Handling.MANUAL, method = method, autoVia = if (auto) AutoVia.CARD else null,
            recurrence = Recurrence(Freq.MONTHS, 1, Dates.addDays(today, inDays)), remind = listOf(1),
        )
    val book =
        Book(
            profile = Profile(tz = tz),
            obligations =
                listOf(
                    ob("d1", "Electricity", Category.ELECTRICITY, 1840, 0, variable = true, method = Method.WEB),
                    ob("d2", "Milk", Category.OTHER, 1200, 1),
                    ob("d3", "Rent", Category.RENT, 18000, 3),
                    ob("d4", "Spotify", Category.SUBSCRIPTION, 139, 4, auto = true),
                    ob("d5", "Credit card", Category.CARD, 12460, 5, method = Method.WEB),
                    ob("d6", "Phone recharge", Category.MOBILE, 349, 9, auto = true),
                ),
            payees = listOf(Payee("p1", "Milkman"), Payee("p2", "Landlord"), Payee("p3", "Driver"), Payee("p4", "Maid")),
        )
    return Model.of(book, true)
  }
}
