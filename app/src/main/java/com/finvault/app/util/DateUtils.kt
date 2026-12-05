package com.finvault.app.util

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Helpers for turning calendar months into epoch-millis ranges. minSdk 26 has java.time. */
object DateUtils {
    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val ymFormat = DateTimeFormatter.ofPattern("yyyy-MM")

    fun currentYearMonth(): YearMonth = YearMonth.now(zone)

    fun monthStart(ym: YearMonth): Long =
        ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

    /** First millisecond of the following month (exclusive upper bound). */
    fun monthEndExclusive(ym: YearMonth): Long =
        ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun formatYm(ym: YearMonth): String = ym.format(ymFormat)

    fun dayOfMonth(epochMillis: Long): Int =
        Instant.ofEpochMilli(epochMillis).atZone(zone).dayOfMonth

    fun todayDayOfMonth(): Int = java.time.LocalDate.now(zone).dayOfMonth

    fun lengthOfCurrentMonth(): Int = currentYearMonth().lengthOfMonth()
}
