package com.finvault.app.sms

import com.finvault.app.data.Categories
import com.finvault.app.data.ObligationKind

/**
 * Detects a recurring credit-bill / statement SMS (Slice, Amazon Pay Later /
 * axio, LazyPay, Simpl, an HDFC loan EMI or credit-card statement) and turns it
 * into a bill the app can track and remind about.
 *
 * Deliberately conservative: a message must contain a clear "amount due / bill /
 * statement" signal AND an amount AND a due date, and must map to a known issuer.
 */
object BillParser {

    data class DetectedBill(
        val issuer: String,        // "Slice", "Amazon Pay Later", "HDFC Loan"…
        val amount: Double,
        val dueDayOfMonth: Int,    // 1..31
        val kind: String,          // ObligationKind.*
        val category: String,
        val timestampMillis: Long,
        val rawMessage: String
    )

    private val amountRegex = Regex(
        """(?:rs|inr|₹)\.?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    // Amount that is explicitly the statement total, preferred over any other number.
    private val totalAmountRegex = Regex(
        """(?:total amount due|total due|total amt due|amount payable|bill of|statement of|outstanding(?: amount)?|min(?:imum)? amount due)\D{0,12}(?:rs|inr|₹)\.?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    // Day-of-month after a due-DATE keyword, e.g. "due on 05-01-2026", "due date: 10/01",
    // "pay by 5th". Deliberately requires on/by/date so it never grabs the day digit
    // out of an amount like "amount due Rs 2,340".
    private val dueDayRegex = Regex(
        """(?:due\s*(?:on|by|date\s*:?)|payable\s*(?:by|on)|pay\s*(?:by|before))\s*:?\s*(\d{1,2})(?:st|nd|rd|th)?""",
        RegexOption.IGNORE_CASE
    )

    private val billSignals = listOf(
        "amount due", "total due", "total amt due", "amount payable", "min amount due",
        "minimum amount due", "statement", "bill of", "bill is generated", "bill generated",
        "bill is due", "bill due", "due on", "due by", "due date", "payable by", "pay by"
    )

    fun parse(sender: String?, body: String?, timestampMillis: Long): DetectedBill? {
        if (body.isNullOrBlank()) return null
        val lower = body.lowercase()

        if (billSignals.none { lower.contains(it) }) return null
        if (lower.contains("otp") || lower.contains("verification code")) return null

        val issuer = detectIssuer(lower) ?: return null
        val amount = extractAmount(body) ?: return null
        if (amount <= 0.0) return null
        val day = extractDueDay(body) ?: return null

        return DetectedBill(
            issuer = issuer.name,
            amount = amount,
            dueDayOfMonth = day.coerceIn(1, 31),
            kind = issuer.kind,
            category = issuer.category,
            timestampMillis = timestampMillis,
            rawMessage = body.take(400)
        )
    }

    private data class Issuer(val name: String, val kind: String, val category: String)

    private fun detectIssuer(lower: String): Issuer? = when {
        lower.contains("slice") ->
            Issuer("Slice", ObligationKind.LOAN, Categories.EMI_LOAN)
        lower.contains("pay later") || lower.contains("paylater") || lower.contains("axio") ->
            Issuer("Amazon Pay Later", ObligationKind.LOAN, Categories.EMI_LOAN)
        lower.contains("lazypay") ->
            Issuer("LazyPay", ObligationKind.LOAN, Categories.EMI_LOAN)
        lower.contains("simpl") ->
            Issuer("Simpl", ObligationKind.LOAN, Categories.EMI_LOAN)
        lower.contains("hdfc") && (lower.contains("loan") || lower.contains("emi")) ->
            Issuer("HDFC Loan", ObligationKind.EMI, Categories.EMI_LOAN)
        lower.contains("hdfc") && lower.contains("card") ->
            Issuer("HDFC Credit Card", ObligationKind.LOAN, Categories.EMI_LOAN)
        lower.contains("credit card") && lower.contains("statement") ->
            Issuer("Credit Card", ObligationKind.LOAN, Categories.EMI_LOAN)
        (lower.contains("loan") || lower.contains("emi")) && lower.contains("due") ->
            Issuer("Loan EMI", ObligationKind.EMI, Categories.EMI_LOAN)
        else -> null
    }

    private fun extractAmount(body: String): Double? {
        totalAmountRegex.find(body)?.groupValues?.getOrNull(1)
            ?.replace(",", "")?.toDoubleOrNull()?.let { return it }
        return amountRegex.find(body)?.groupValues?.getOrNull(1)
            ?.replace(",", "")?.toDoubleOrNull()
    }

    private fun extractDueDay(body: String): Int? =
        dueDayRegex.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..31 }
}
