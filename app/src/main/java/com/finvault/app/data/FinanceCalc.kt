package com.finvault.app.data

import com.finvault.app.data.entities.ObligationEntity
import com.finvault.app.data.entities.TransactionEntity
import com.finvault.app.data.model.CategorySpend
import com.finvault.app.data.model.MonthlySummary
import com.finvault.app.data.model.ObligationStatus

/** Pure, testable computations over transactions and obligations. */
object FinanceCalc {

    fun summarize(transactions: List<TransactionEntity>): MonthlySummary {
        var income = 0.0
        var expense = 0.0
        val byCat = HashMap<String, Double>()
        for (t in transactions) {
            if (t.direction == Direction.CREDIT) {
                income += t.amount
            } else {
                expense += t.amount
                byCat[t.category] = (byCat[t.category] ?: 0.0) + t.amount
            }
        }
        val breakdown = byCat.entries
            .map { CategorySpend(it.key, it.value) }
            .sortedByDescending { it.amount }
        return MonthlySummary(income = income, expense = expense, byCategory = breakdown)
    }

    fun spendByCategory(transactions: List<TransactionEntity>): Map<String, Double> {
        val byCat = HashMap<String, Double>()
        for (t in transactions) {
            if (t.direction == Direction.DEBIT) {
                byCat[t.category] = (byCat[t.category] ?: 0.0) + t.amount
            }
        }
        return byCat
    }

    /** Live status of an obligation for the given day-of-month and "yyyy-MM". */
    fun statusOf(o: ObligationEntity, todayDayOfMonth: Int, currentYm: String): ObligationStatus {
        val paid = o.lastPaidMonth == currentYm
        val days = o.dueDayOfMonth - todayDayOfMonth
        return ObligationStatus(
            obligation = o,
            paidThisMonth = paid,
            daysUntilDue = days,
            overdue = !paid && days < 0
        )
    }
}
