package com.finvault.app.util

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Format {
    private val inr: NumberFormat = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        maximumFractionDigits = 0
        minimumFractionDigits = 0
    }
    private val inrPaise: NumberFormat = NumberFormat.getNumberInstance(Locale("en", "IN")).apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 2
    }
    private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy")
    private val dateTimeFmt = DateTimeFormatter.ofPattern("d MMM, h:mm a")

    fun money(amount: Double): String = "₹" + inr.format(amount)

    fun moneyPrecise(amount: Double): String = "₹" + inrPaise.format(amount)

    fun date(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(dateFmt)

    fun dateTime(epochMillis: Long): String =
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(dateTimeFmt)
}
