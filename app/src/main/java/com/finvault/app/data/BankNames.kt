package com.finvault.app.data

/**
 * Recognises the bank behind a transaction SMS from the text itself, so bank
 * accounts can be tracked fully automatically — no hard-coded account numbers,
 * nothing to configure, and it works for anyone's phone (shareable).
 *
 * The SMS always names the bank ("HDFC Bank", "Axis Bank", "-SBI") and the
 * account ("A/C *1181", "A/c no. XX9932"); we read both straight out of it.
 */
object BankNames {

    // keyword (lowercase) -> display name. Longer / more specific keys first so
    // e.g. "bank of baroda" wins before a bare "bob" style token.
    private val map: List<Pair<String, String>> = listOf(
        "bank of baroda" to "Bank of Baroda",
        "bank of india" to "Bank of India",
        "central bank" to "Central Bank",
        "indian bank" to "Indian Bank",
        "india post" to "IPPB",
        "au small" to "AU Bank",
        "yes bank" to "Yes Bank",
        "hdfc" to "HDFC",
        "icici" to "ICICI",
        "axis" to "Axis",
        "kotak" to "Kotak",
        "sbi" to "SBI",
        "state bank" to "SBI",
        "pnb" to "PNB",
        "punjab national" to "PNB",
        "canara" to "Canara",
        "union bank" to "Union Bank",
        "idfc" to "IDFC",
        "indusind" to "IndusInd",
        "rbl" to "RBL",
        "federal" to "Federal",
        "dccb" to "DCCB",
        "uco" to "UCO",
        "idbi" to "IDBI",
        "bandhan" to "Bandhan",
        "karnataka bank" to "Karnataka Bank",
        "south indian" to "South Indian Bank",
        "ippb" to "IPPB",
        "paytm" to "Paytm",
        "airtel" to "Airtel",
        "fino" to "Fino",
    )

    /** Returns a clean bank name found in [text], or null if none is recognised. */
    fun detect(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val lower = text.lowercase()
        return map.firstOrNull { lower.contains(it.first) }?.second
    }
}
