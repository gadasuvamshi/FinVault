package com.finvault.app.data

/** Transaction direction. Stored as a plain string in the DB. */
object Direction {
    const val DEBIT = "DEBIT"   // money out
    const val CREDIT = "CREDIT" // money in
}

/** Where a transaction came from. */
object Source {
    const val SMS = "SMS"
    const val MANUAL = "MANUAL"
    const val NOTIFICATION = "NOTIFICATION"
}

/** Kinds of recurring obligation. */
object ObligationKind {
    const val RENT = "RENT"
    const val EMI = "EMI"
    const val LOAN = "LOAN"
    const val SUBSCRIPTION = "SUBSCRIPTION"
    const val OTHER = "OTHER"

    val all = listOf(RENT, EMI, LOAN, SUBSCRIPTION, OTHER)
}

/** Spending / income categories used across the app. */
object Categories {
    const val FOOD = "Food & Dining"
    const val GROCERIES = "Groceries"
    const val SHOPPING = "Shopping"
    const val TRANSPORT = "Transport"
    const val FUEL = "Fuel"
    const val BILLS = "Bills & Utilities"
    const val RENT = "Rent"
    const val EMI_LOAN = "EMI / Loan"
    const val ENTERTAINMENT = "Entertainment"
    const val HEALTH = "Health"
    const val EDUCATION = "Education"
    const val TRAVEL = "Travel"
    const val TRANSFERS = "Transfers"
    const val INCOME = "Income"
    const val INVESTMENTS = "Investments"
    const val OTHER = "Other"

    /** Categories a user normally spends in (for budgets). */
    val spending = listOf(
        FOOD, GROCERIES, SHOPPING, TRANSPORT, FUEL, BILLS, RENT, EMI_LOAN,
        ENTERTAINMENT, HEALTH, EDUCATION, TRAVEL, TRANSFERS, INVESTMENTS, OTHER
    )

    /** All categories including income. */
    val all = listOf(INCOME) + spending

    private val keywordMap: List<Pair<List<String>, String>> = listOf(
        listOf("swiggy", "zomato", "restaurant", "cafe", "dominos", "kfc", "mcdonald", "eatery", "dine") to FOOD,
        listOf("bigbasket", "grocery", "dmart", "d-mart", "reliance fresh", "more retail", "blinkit", "zepto", "instamart") to GROCERIES,
        listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "shopping", "mall", "store") to SHOPPING,
        listOf("uber", "ola", "rapido", "metro", "irctc", "bus", "cab", "auto") to TRANSPORT,
        listOf("fuel", "petrol", "diesel", "hp ", "iocl", "bpcl", "indian oil", "bharat petroleum", "shell") to FUEL,
        listOf("electricity", "water bill", "gas", "broadband", "wifi", "recharge", "airtel", "jio", "vodafone", "bescom", "bill") to BILLS,
        listOf("rent") to RENT,
        listOf("emi", "loan", "installment", "instalment") to EMI_LOAN,
        listOf("netflix", "spotify", "hotstar", "prime video", "movie", "bookmyshow", "pvr", "game") to ENTERTAINMENT,
        listOf("pharmacy", "hospital", "clinic", "apollo", "medical", "medplus", "1mg", "pharmeasy", "doctor") to HEALTH,
        listOf("school", "college", "tuition", "course", "udemy", "coursera", "fees", "exam") to EDUCATION,
        listOf("makemytrip", "goibibo", "flight", "hotel", "oyo", "airbnb", "travel", "booking.com") to TRAVEL,
        listOf("mutual fund", "sip", "zerodha", "groww", "upstox", "stock", "nifty", "invest") to INVESTMENTS,
        listOf("salary", "credited by", "interest credit", "refund", "cashback") to INCOME
    )

    /** Best-effort auto-categorisation from free text (merchant + message). */
    fun guess(text: String?, direction: String): String {
        if (direction == Direction.CREDIT) {
            // Credits are usually income/refunds unless a clearer match appears below.
            val t = text?.lowercase().orEmpty()
            for ((keys, cat) in keywordMap) {
                if (cat == INCOME && keys.any { t.contains(it) }) return INCOME
            }
            return INCOME
        }
        val t = text?.lowercase().orEmpty()
        for ((keys, cat) in keywordMap) {
            if (cat == INCOME) continue
            if (keys.any { t.contains(it) }) return cat
        }
        return OTHER
    }
}
