package com.aglowhoo.beadline.ui

import android.content.Context
import com.aglowhoo.beadline.R
import com.aglowhoo.beadline.core.AmountUnit
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

fun Context.unitName(unit: AmountUnit): String = getString(
    when (unit) {
        AmountUnit.CUP -> R.string.unit_cup
        AmountUnit.MINUTE -> R.string.unit_minute
        AmountUnit.TIME -> R.string.unit_time
        AmountUnit.PAGE -> R.string.unit_page
    },
)

/** 数と単位。語順は言語ごとに文字列で決める */
fun Context.amountOf(value: Int, unit: AmountUnit): String = getString(
    when (unit) {
        AmountUnit.CUP -> R.string.cups
        AmountUnit.MINUTE -> R.string.minutes
        AmountUnit.TIME -> R.string.times
        AmountUnit.PAGE -> R.string.pages
    },
    value,
)

fun Context.minutesText(minutes: Int): String = when {
    minutes < 60 -> getString(R.string.minutes, minutes)
    minutes % 60 == 0 -> getString(R.string.hours, minutes / 60)
    else -> getString(R.string.hours_minutes, minutes / 60, minutes % 60)
}

/** 端末の言語ではなく、画面の文言の言語で日付を書く */
fun Context.appLocale(): Locale = Locale.forLanguageTag(getString(R.string.locale_tag))

fun Context.formatDate(date: LocalDate, pattern: Int): String =
    date.format(DateTimeFormatter.ofPattern(getString(pattern), appLocale()))

fun timeText(minuteOfDay: Int): String = "%d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)
