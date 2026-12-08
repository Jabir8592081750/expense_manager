package com.moneytrack.app.util

import java.text.DecimalFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val moneyFmt = DecimalFormat("#,##0.00")
private val moneyFmtShort = DecimalFormat("#,##0")

fun formatMoney(amount: Double, currency: String, decimals: Boolean = true): String {
    val f = if (decimals) moneyFmt else moneyFmtShort
    val sign = if (amount < 0) "-" else ""
    return "$sign$currency ${f.format(abs(amount))}"
}

fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()

/** Noon local time so that time-zone shifts never move the date. */
fun LocalDate.toEpochMillisNoon(): Long =
    atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun LocalDate.startMillis(): Long = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

val dayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
val shortDayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")
val monthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
val shortMonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM")

/**
 * A budget period (one "month"). If the month start day is 1 it is a calendar month,
 * otherwise it runs from e.g. the 25th to the 24th of next month (salary cycle).
 */
data class Period(val start: LocalDate, val endExclusive: LocalDate) {
    val startMillis: Long get() = start.startMillis()
    val endMillis: Long get() = endExclusive.startMillis()

    fun contains(millis: Long) = millis >= startMillis && millis < endMillis

    fun label(): String =
        if (start.dayOfMonth == 1) start.format(monthFormatter)
        else "${start.format(shortDayFormatter)} – ${endExclusive.minusDays(1).format(shortDayFormatter)} ${endExclusive.minusDays(1).year}"

    fun shortLabel(): String =
        if (start.dayOfMonth == 1) start.format(shortMonthFormatter) else endExclusive.minusDays(1).format(shortMonthFormatter)

    val totalDays: Int get() = (endExclusive.toEpochDay() - start.toEpochDay()).toInt()

    companion object {
        fun forOffset(today: LocalDate, startDay: Int, offset: Int): Period {
            val base = if (today.dayOfMonth >= startDay) today.withDayOfMonth(startDay)
            else today.minusMonths(1).withDayOfMonth(startDay)
            val s = base.plusMonths(offset.toLong())
            return Period(s, s.plusMonths(1))
        }
    }
}

fun parseAmount(text: String): Double? = text.replace(",", "").trim().toDoubleOrNull()?.takeIf { it > 0 }
