package com.finvault.app.sms

import com.finvault.app.data.Categories
import com.finvault.app.data.Direction
import com.finvault.app.data.Source
import com.finvault.app.data.entities.TransactionEntity
import java.security.MessageDigest

/**
 * Turns a bank / UPI transaction SMS into a TransactionEntity.
 *
 * It is deliberately conservative: a message must contain BOTH a recognisable
 * amount AND a debit/credit word, and must not look like an OTP or a pending
 * collect-request. Anything it isn't sure about returns null and can still be
 * added manually.
 */
object SmsParser {

    private val amountRegex = Regex(
        """(?:rs|inr|₹)\.?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    // Fallback for banks (SBI, many UPI/coop banks) that state the amount WITHOUT a
    // currency marker, e.g. "A/C X1234 debited by 500.0 on ...". Anchored to a
    // transaction verb so it never grabs a reference/account number or a date.
    private val amountAfterVerbRegex = Regex(
        """(?:debited|credited|debit|credit|paid|sent|received|withdrawn|deposited|spent|transferred|trf)\s*(?:by|for|of|with|to)?\s*(?:rs|inr|₹)?\.?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val accountRegex = Regex(
        """(?:a\/c|ac|acct|account|card)\s*(?:no\.?|number)?\s*[xX*#]+\s*([0-9]{3,4})""",
        RegexOption.IGNORE_CASE
    )

    private val refRegex = Regex(
        """(?:ref(?:erence)?\s*(?:no\.?|id)?|txn\s*id|transaction\s*id|upi\s*ref(?:erence)?\s*(?:no\.?)?)[:\s]*([0-9]{6,})""",
        RegexOption.IGNORE_CASE
    )

    private val debitWords = listOf(
        "debited", "debit", "spent", "paid", "withdrawn", "purchase",
        "deducted", "sent to", "sent rs", "sent inr", "transferred to"
    )
    private val creditWords = listOf(
        "credited", "credit", "received", "deposited", "added to", "refunded", "refund"
    )
    // Phrases where the word "credit" means a credit FACILITY you just used
    // (Amazon/axio Pay Later, "availed credit", LazyPay, Simpl…) — i.e. you SPENT
    // / borrowed money, even though the SMS contains the word "credit".
    private val spendDespiteCreditWord = listOf(
        "pay later", "paylater", "availing", "availed", "avail credit",
        "lazypay", "simpl", "credit of rs", "credit of inr"
    )

    private val skipWords = listOf(
        "otp", "one time password", "requesting", "collect request",
        "requested money", "is requesting", "payment request",
        "will be debited", "has requested", "e-mandate", "verification code"
    )
    // "to <merchant>" style counterparty extraction
    private val toRegex = Regex(
        """(?:to|at|towards|in favour of)\s+([A-Za-z0-9&@.\- ]{3,40}?)(?:\s+(?:on|ref|for|a/c|upi|avl|bal|txn)|[.,\n]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val fromRegex = Regex(
        """from\s+([A-Za-z0-9&@.\- ]{3,40}?)(?:\s+(?:on|ref|for|a/c|upi|avl|bal|txn)|[.,\n]|$)""",
        RegexOption.IGNORE_CASE
    )

    fun parse(sender: String?, body: String?, timestampMillis: Long): TransactionEntity? {
        if (body.isNullOrBlank()) return null
        val lower = body.lowercase()

        // A statement / bill summary ("total amount due…") is not a spend — don't
        // log it as a transaction (its amount is a balance, not money that moved).
        if (lower.contains("total amount due") || lower.contains("minimum amount due") ||
            lower.contains("min amount due") || lower.contains("amount payable") ||
            lower.contains("statement")
        ) return null

        // Skip OTPs / pending requests unless they clearly completed a payment.
        val looksLikeSkip = skipWords.any { lower.contains(it) }
        val hasDebit = debitWords.any { lower.contains(it) }
        val hasCredit = creditWords.any { lower.contains(it) }
        if (looksLikeSkip && !(hasDebit || hasCredit)) return null
        if (lower.contains("otp") && !(hasDebit || hasCredit)) return null
        if (!hasDebit && !hasCredit) return null

        val amount = extractAmount(body) ?: return null
        if (amount <= 0.0) return null

        // "Pay Later credit availed" and similar = money you spent/borrowed, not income.
        val direction = if (spendDespiteCreditWord.any { lower.contains(it) }) {
            Direction.DEBIT
        } else {
            resolveDirection(lower, hasDebit, hasCredit)
        }

        val account = accountRegex.find(body)?.groupValues?.getOrNull(1)?.let { "xx$it" }
        val ref = refRegex.find(body)?.groupValues?.getOrNull(1)
        val merchant = extractMerchant(body, direction)
        val category = Categories.guess(merchant ?: body, direction)

        val dedupeKey = sha256(
            "$timestampMillis|$amount|$direction|${account ?: ""}|${ref ?: sender ?: ""}"
        )

        return TransactionEntity(
            amount = amount,
            direction = direction,
            category = category,
            merchant = merchant,
            account = account?.let { if (sender != null) "${bankTag(sender)} $it".trim() else it },
            source = Source.SMS,
            note = null,
            timestamp = timestampMillis,
            rawMessage = body.take(400),
            dedupeKey = dedupeKey
        )
    }

    private fun resolveDirection(lower: String, hasDebit: Boolean, hasCredit: Boolean): String {
        if (hasDebit && !hasCredit) return Direction.DEBIT
        if (hasCredit && !hasDebit) return Direction.CREDIT
        // Both present (e.g. "credited to merchant, debited from your a/c"): use the earliest verb.
        val firstDebit = debitWords.mapNotNull { idx(lower, it) }.minOrNull() ?: Int.MAX_VALUE
        val firstCredit = creditWords.mapNotNull { idx(lower, it) }.minOrNull() ?: Int.MAX_VALUE
        return if (firstDebit <= firstCredit) Direction.DEBIT else Direction.CREDIT
    }

    private fun idx(text: String, needle: String): Int? =
        text.indexOf(needle).let { if (it >= 0) it else null }

    private fun extractAmount(body: String): Double? {
        // Prefer an amount with an explicit currency marker (most reliable).
        amountRegex.find(body)?.groupValues?.getOrNull(1)
            ?.replace(",", "")?.toDoubleOrNull()?.let { return it }
        // Fallback: a number right after a transaction verb (e.g. SBI "debited by 500.0").
        amountAfterVerbRegex.find(body)?.groupValues?.getOrNull(1)
            ?.replace(",", "")?.toDoubleOrNull()?.let { return it }
        return null
    }

    private fun extractMerchant(body: String, direction: String): String? {
        val regex = if (direction == Direction.CREDIT) fromRegex else toRegex
        val m = regex.find(body)?.groupValues?.getOrNull(1)?.trim()
        if (!m.isNullOrBlank() && m.length in 3..40) {
            return m.replace(Regex("\\s+"), " ").trim().trim('.', ',', '-')
        }
        return null
    }

    /** Pull a rough bank tag out of an SMS short-code like "VM-HDFCBK" -> "HDFCBK". */
    private fun bankTag(sender: String): String {
        val parts = sender.split("-")
        val tag = parts.lastOrNull()?.filter { it.isLetter() } ?: ""
        return tag.take(8)
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
