package com.finvault.app.data.model

import com.finvault.app.data.entities.ObligationEntity

/** Total money in a single category over some period. */
data class CategorySpend(
    val category: String,
    val amount: Double
)

/** Income / expense rollup for a month. */
data class MonthlySummary(
    val income: Double,
    val expense: Double,
    val byCategory: List<CategorySpend>
) {
    val net: Double get() = income - expense
}

/** A budget recommendation derived from past spending. */
data class BudgetSuggestion(
    val category: String,
    val suggested: Double,
    val currentLimit: Double?
)

/** A recurring obligation plus its live status for the current month. */
data class ObligationStatus(
    val obligation: ObligationEntity,
    val paidThisMonth: Boolean,
    val daysUntilDue: Int,   // negative => overdue by that many days
    val overdue: Boolean
)
