package com.finvault.app.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.finvault.app.backup.BackupManager
import com.finvault.app.data.BankNames
import com.finvault.app.data.Direction
import com.finvault.app.data.FinanceCalc
import com.finvault.app.data.FinanceRepository
import com.finvault.app.data.entities.AccountEntity
import com.finvault.app.data.entities.AccountKind
import com.finvault.app.data.entities.BudgetEntity
import com.finvault.app.data.entities.ObligationEntity
import com.finvault.app.data.entities.TransactionEntity
import com.finvault.app.data.model.BudgetSuggestion
import com.finvault.app.data.model.MonthlySummary
import com.finvault.app.data.model.ObligationStatus
import com.finvault.app.sms.SmsImporter
import com.finvault.app.util.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel(private val repo: FinanceRepository) : ViewModel() {

    data class BudgetRow(val category: String, val spent: Double, val limit: Double)

    /**
     * A bank you added, with its balance kept up to date from SMS.
     *  - [account] is the row you entered (name, current balance, last-4).
     *  - [fromSms] is the net of matching SMS since you set the balance
     *    (credits +, debits −); [balance] = entered balance + [fromSms].
     */
    data class BankView(val account: AccountEntity, val balance: Double, val fromSms: Double)

    private val monthLabelFmt = DateTimeFormatter.ofPattern("MMMM yyyy")
    private val month = MutableStateFlow(DateUtils.currentYearMonth())

    val monthLabel: StateFlow<String> = month
        .map { it.format(monthLabelFmt) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DateUtils.currentYearMonth().format(monthLabelFmt))

    val isCurrentMonth: StateFlow<Boolean> = month
        .map { it == YearMonth.now() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val monthTransactions: StateFlow<List<TransactionEntity>> = month
        .flatMapLatest { repo.transactionsForMonth(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val summary: StateFlow<MonthlySummary> = monthTransactions
        .map { FinanceCalc.summarize(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MonthlySummary(0.0, 0.0, emptyList()))

    val obligationStatuses: StateFlow<List<ObligationStatus>> = repo.allObligations
        .map { list ->
            val today = DateUtils.todayDayOfMonth()
            val ym = DateUtils.formatYm(DateUtils.currentYearMonth())
            list.map { FinanceCalc.statusOf(it, today, ym) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val budgets: StateFlow<List<BudgetEntity>> = repo.budgets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val budgetRows: StateFlow<List<BudgetRow>> =
        combine(monthTransactions, budgets) { txs, bs ->
            val spend = FinanceCalc.spendByCategory(txs)
            bs.map { BudgetRow(it.category, spend[it.category] ?: 0.0, it.monthlyLimit) }
                .sortedByDescending { if (it.limit > 0) it.spent / it.limit else 0.0 }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ---- Accounts: banks (money you hold) and credit lines ----
    val banks: StateFlow<List<AccountEntity>> = repo.accounts
        .map { list -> list.filter { it.kind == AccountKind.BANK } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val creditCards: StateFlow<List<AccountEntity>> = repo.accounts
        .map { list -> list.filter { it.kind == AccountKind.CREDIT } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * The banks YOU added, each with its balance kept current from your SMS.
     * Only your banks show — nothing is auto-invented. Matching is by the
     * account's last-4 (what you enter once, unambiguous); if you left last-4
     * blank it falls back to the bank name read from the SMS. We only count
     * messages received AFTER you set the balance (so the figure you typed is
     * "now" and it moves forward), and we skip credit-card / loan messages so
     * those don't touch your bank balance.
     */
    val bankViews: StateFlow<List<BankView>> =
        combine(repo.accounts, repo.allTransactions) { accts, txns ->
            accts.filter { it.kind == AccountKind.BANK }.map { b ->
                val since = b.balanceAsOf
                val last4 = b.last4
                val bankName = if (last4.isNullOrBlank()) BankNames.detect(b.name) else null
                val delta = txns.asSequence()
                    .filter { it.timestamp >= since }
                    .filter { !isCardOrLoanSms(it) }
                    .filter { tx ->
                        if (!last4.isNullOrBlank()) {
                            val a = tx.account
                            (!a.isNullOrBlank() && a.contains(last4)) || (tx.rawMessage?.contains(last4) == true)
                        } else if (bankName != null) {
                            BankNames.detect(tx.rawMessage ?: tx.account) == bankName
                        } else false
                    }
                    .sumOf { if (it.direction == Direction.CREDIT) it.amount else -it.amount }
                BankView(b, b.balance + delta, delta)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Credit-card / loan SMS move a credit line, not your bank balance — skip them here. */
    private fun isCardOrLoanSms(tx: TransactionEntity): Boolean {
        val r = (tx.rawMessage ?: "").lowercase()
        return r.contains("credit card") || r.contains("card ending") ||
            r.contains("card no") || r.contains("card xx") || r.contains("card x") ||
            r.contains(" emi") || r.contains("loan a/c") || r.contains("loan account")
    }

    private val _suggestions = MutableStateFlow<List<BudgetSuggestion>>(emptyList())
    val suggestions: StateFlow<List<BudgetSuggestion>> = _suggestions.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun postMessage(text: String) { _message.value = text }
    fun clearMessage() { _message.value = null }

    // ---- Month navigation ----
    fun nextMonth() { if (month.value < YearMonth.now()) month.value = month.value.plusMonths(1) }
    fun prevMonth() { month.value = month.value.minusMonths(1) }

    // ---- Mutations ----
    fun addTransaction(
        amount: Double, direction: String, category: String,
        merchant: String?, note: String?, timestamp: Long
    ) = viewModelScope.launch {
        repo.addManualTransaction(amount, direction, category, merchant, note, timestamp)
    }

    fun deleteTransaction(tx: TransactionEntity) = viewModelScope.launch { repo.deleteTransaction(tx) }
    fun updateTransaction(tx: TransactionEntity) = viewModelScope.launch { repo.updateTransaction(tx) }

    fun saveObligation(o: ObligationEntity) = viewModelScope.launch { repo.saveObligation(o) }
    fun markPaid(o: ObligationEntity) = viewModelScope.launch { repo.markObligationPaid(o) }
    fun deleteObligation(o: ObligationEntity) = viewModelScope.launch { repo.deleteObligation(o) }

    // ---- Accounts ----
    fun saveAccount(a: AccountEntity) = viewModelScope.launch { repo.saveAccount(a) }
    fun updateAccount(a: AccountEntity) = viewModelScope.launch { repo.updateAccount(a) }
    fun deleteAccount(a: AccountEntity) = viewModelScope.launch { repo.deleteAccount(a) }

    fun setBudget(category: String, limit: Double) = viewModelScope.launch { repo.setBudget(category, limit) }
    fun removeBudget(category: String) = viewModelScope.launch { repo.removeBudget(category) }
    fun loadSuggestions() = viewModelScope.launch { _suggestions.value = repo.suggestBudgets(3) }

    /** [days] <= 0 means import the entire SMS inbox (as far back as the phone keeps it). */
    fun importSms(context: Context, days: Int = 0) = viewModelScope.launch {
        _message.value = "Reading your SMS…"
        try {
            val since = if (days <= 0) 0L
                        else System.currentTimeMillis() - days.toLong() * 24 * 60 * 60 * 1000
            val result = SmsImporter.importInbox(context, repo, since)
            _message.value = if (result.scanned == 0) {
                "No SMS found to scan. Make sure SMS permission is allowed."
            } else {
                "Imported ${result.imported} new transactions from ${result.scanned} messages."
            }
        } catch (e: Exception) {
            _message.value = "Couldn't import SMS: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    // ---- Backup (suspend wrappers; called from Activity SAF callbacks) ----
    suspend fun exportBackup(context: Context, password: String, out: OutputStream): Int =
        BackupManager.export(context, password, out)

    suspend fun importBackup(context: Context, password: String, input: InputStream): BackupManager.ImportResult =
        BackupManager.import(context, password, input)
}

class FinanceViewModelFactory(
    private val repo: FinanceRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return FinanceViewModel(repo) as T
    }
}
