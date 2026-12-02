package com.thealgothrim.dueline.ui.sheets

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import com.thealgothrim.dueline.core.Dates
import com.thealgothrim.dueline.core.IsoDate
import com.thealgothrim.dueline.ui.P
import com.thealgothrim.dueline.ui.ts
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private fun toMs(d: IsoDate) = LocalDate.parse(d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun fromMs(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()

/** Android's calendar picker in Dueline's colours. [max] stops future dates ("Paid on"). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePick(value: IsoDate, max: IsoDate? = null, onDismiss: () -> Unit, onPick: (IsoDate) -> Unit) {
  val state =
      rememberDatePickerState(
          initialSelectedDateMillis = if (Dates.isValid(value)) toMs(value) else null,
          selectableDates =
              object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = max == null || fromMs(utcTimeMillis) <= max
              },
      )
  val colors =
      DatePickerDefaults.colors(
          containerColor = P.bg1,
          titleContentColor = P.ink3,
          headlineContentColor = P.ink,
          weekdayContentColor = P.ink3,
          subheadContentColor = P.ink2,
          navigationContentColor = P.ink2,
          yearContentColor = P.ink2,
          currentYearContentColor = P.accent,
          selectedYearContentColor = P.accentInk,
          selectedYearContainerColor = P.accent,
          dayContentColor = P.ink,
          disabledDayContentColor = P.ink4,
          selectedDayContentColor = P.accentInk,
          selectedDayContainerColor = P.accent,
          todayContentColor = P.accent,
          todayDateBorderColor = P.accent,
          dividerColor = P.line,
      )
  DatePickerDialog(
      onDismissRequest = onDismiss,
      confirmButton = {
        TextButton({ state.selectedDateMillis?.let { onPick(fromMs(it)) } ?: onDismiss() }) { Text("Done", style = ts(15.sp, 640, P.accent)) }
      },
      dismissButton = { TextButton(onDismiss) { Text("Cancel", style = ts(15.sp, 560, P.ink2)) } },
      colors = colors,
  ) {
    DatePicker(state, colors = colors, showModeToggle = false)
  }
}
