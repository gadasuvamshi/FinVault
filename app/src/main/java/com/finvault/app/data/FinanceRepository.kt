package com.finvault.app.data

import com.finvault.app.data.dao.AccountDao
import com.finvault.app.data.dao.BudgetDao
import com.finvault.app.data.dao.ObligationDao
import com.finvault.app.data.dao.TransactionDao
import com.finvault.app.data.entities.AccountEntity
import com.finvault.app.data.entities.BudgetEntity
import com.finvault.app.data.entities.ObligationEntity
import com.finvault.app.data.entities.TransactionEntity
import com.finvault.app.data.model.BudgetSuggestion
import com.finvault.app.data.model.ObligationStatus
import com.finvault.app.util.DateUtils
import kotlinx.coroutines.flow.Flow
import java.time.YearMonth

class FinanceRepository(
    private val txDao: TransactionDao,
    private val obligationDao: ObligationDao,
    private val budgetDao: BudgetDao,
    private val accountDao: AccountDao
) {

    val allTransactions: Flow<List<TransactionEntity>> = txDao.observeAll()
    val allObligations: Flow<List<ObligationEntity>> = obligationDao.observeAll()
    val budgets: Flow<List<BudgetEntity>> = budgetDao.observeAll()
    val accounts: Flow<List<AccountEntity>> = accountDao.observeAll()

    fun transactionsForMonth(ym: YearMonth): Flow<List<TransactionEntity>> =
        txDao.observeBetween(DateUtils.monthStart(ym), DateUtils.monthEndExclusive(ym))

    // ---- Transactions ----

    suspend fun addManualTransaction(
        amount: Double,
        direction: String,
        category: String,
        merchant: String?,
        note: String?,
        timestamp: Long
    ): Long = txDao.insert(
        TransactionEntity(
            amount = amount,
            direction = direction,
            category = category,
            merchant = merchant,
            account = null,
            source = Source.MANUAL,
            note = note,
            timestamp = timestamp,
            rawMessage = null,
            dedupeKey = null
        )
    )

    /** Returns true if the row was newly inserted (false if it was a duplicate SMS). */
    suspend fun insertSmsTransaction(tx: TransactionEntity): Boolean {
        val key = tx.dedupeKey
        if (key != null && txDao.countByDedupe(key) > 0) return false
        val rowId = txDao.insert(tx)
        return rowId != -1L
    }

    suspend fun updateTransaction(tx: TransactionEntity) = txDao.update(tx)
    suspend fun deleteTransaction(tx: TransactionEntity) = txDao.delete(tx)
    suspend fun latestSmsTimestamp(): Long? = txDao.latestTimestampForSource(Source.SMS)

    // ---- Obligations (rent / EMI / loan / subscription) ----

    suspend fun saveObligation(o: ObligationEntity): Long = obligationDao.insert(o)
    suspend fun updateObligation(o: ObligationEntity) = obligationDao.update(o)
    suspend fun deleteObligation(o: ObligationEntity) = obligationDao.delete(o)

    /**
     * Create or refresh a bill detected from a statement SMS (Slice, Amazon Pay
     * Later, HDFC loan…). One bill per issuer: a later statement updates its
     * amount and due date instead of adding a duplicate. Returns true if a new
     * bill was created. Call only with the newest SMS per issuer.
     */
    suspend fun upsertBillFromSms(bill: com.finvault.app.sms.BillParser.DetectedBill): Boolean {
        val existing = obligationDao.getAllOnce().firstOrNull { it.name.equals(bill.issuer, ignoreCase = true) }
        return if (existing != null) {
            obligationDao.update(
                existing.copy(
                    amount = bill.amount,
                    dueDayOfMonth = bill.dueDayOfMonth,
                    active = true
                )
            )
            false
        } else {
            obligationDao.insert(
                ObligationEntity(
                    name = bill.issuer,
                    kind = bill.kind,
                    amount = bill.amount,
                    dueDayOfMonth = bill.dueDayOfMonth,
                    category = bill.category,
                    reminderDaysBefore = 3,
                    active = true,
                    note = "Auto-added from SMS"
                )
            )
            true
        }
    }

    /** Mark this month's instalment paid and log it as a transaction. */
    suspend fun markObligationPaid(o: ObligationEntity, timestamp: Long = System.currentTimeMillis()) {
        val ym = DateUtils.formatYm(DateUtils.currentYearMonth())
        val updated = o.copy(
            lastPaidMonth = ym,
            paidInstallments = o.paidInstallments?.let { it + 1 },
            principalRemaining = o.principalRemaining?.let { (it - o.amount).coerceAtLeast(0.0) }
        )
        obligationDao.update(updated)
        txDao.insert(
            TransactionEntity(
                amount = o.amount,
                direction = Direction.DEBIT,
                category = o.category,
                merchant = o.name,
                account = null,
                source = Source.MANUAL,
                note = "Paid: ${o.name}",
                timestamp = timestamp,
                dedupeKey = null
            )
        )
    }

    suspend fun obligationStatuses(): List<ObligationStatus> {
        val active = obligationDao.getActive()
        val today = DateUtils.todayDayOfMonth()
        val ym = DateUtils.formatYm(DateUtils.currentYearMonth())
        return active.map { o ->
            val paid = o.lastPaidMonth == ym
            val days = o.dueDayOfMonth - today
            ObligationStatus(
                obligation = o,
                paidThisMonth = paid,
                daysUntilDue = days,
                overdue = !paid && days < 0
            )
        }.sortedBy { it.daysUntilDue }
    }

    /** Active obligations that fall due within [withinDays] and are still unpaid. */
    suspend fun obligationsDueSoon(withinDays: Int): List<ObligationStatus> =
        obligationStatuses().filter {
            !it.paidThisMonth && (it.overdue || it.daysUntilDue in 0..withinDays)
        }

    /** Sum of this month's still-unpaid active obligations. */
    suspend fun unpaidObligationsTotal(): Double =
        obligationStatuses().filter { !it.paidThisMonth }.sumOf { it.obligation.amount }

    // ---- Accounts (banks + credit lines) ----

    suspend fun saveAccount(a: AccountEntity): Long = accountDao.insert(a)
    suspend fun updateAccount(a: AccountEntity) = accountDao.update(a)
    suspend fun deleteAccount(a: AccountEntity) = accountDao.delete(a)

    // ---- Budgets ----

    suspend fun setBudget(category: String, monthlyLimit: Double) =
        budgetDao.upsert(BudgetEntity(category, monthlyLimit))

    suspend fun removeBudget(category: String) =
        budgetDao.delete(BudgetEntity(category, 0.0))

    /**
     * Suggests a monthly limit per spending category: the average of the last
     * [months] completed months (the current, partial month is excluded).
     */
    suspend fun suggestBudgets(months: Int = 3): List<BudgetSuggestion> {
        val current = DateUtils.currentYearMonth()
        val perCategoryTotals = HashMap<String, Double>()
        val perCategoryMonthsSeen = HashMap<String, Int>()

        for (i in 1..months) {
            val ym = current.minusMonths(i.toLong())
            val txs = txDao.getBetween(DateUtils.monthStart(ym), DateUtils.monthEndExclusive(ym))
            val byCat = FinanceCalc.spendByCategory(txs)
            for ((cat, amt) in byCat) {
                perCategoryTotals[cat] = (perCategoryTotals[cat] ?: 0.0) + amt
                perCategoryMonthsSeen[cat] = (perCategoryMonthsSeen[cat] ?: 0) + 1
            }
        }

        val existing = budgetDao.getAll().associate { it.category to it.monthlyLimit }
        return perCategoryTotals.map { (cat, total) ->
            val seen = perCategoryMonthsSeen[cat] ?: 1
            val avg = total / seen
            BudgetSuggestion(
                category = cat,
                suggested = roundToNearest(avg, 50.0),
                currentLimit = existing[cat]
            )
        }.sortedByDescending { it.suggested }
    }

    private fun roundToNearest(value: Double, step: Double): Double =
        Math.round(value / step) * step
}
