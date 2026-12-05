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
     * A bank account discovered automatically from your SMS.
     *  - [name]/[last4] are read straight from the messages (no configuration).
     *  - [fromSms] is the net of every matching SMS (credits +, debits −).
     *  - [balance] = your set opening amount (if any) + [fromSms]; it keeps
     *    updating itself as new SMS arrive.
     *  - [opening] holds the stored opening row, so "set current balance" can
     *    update it; null means you haven't set one yet.
     */
    data class BankView(
        val name: String,
        val last4: String,
        val balance: Double,
        val fromSms: Double,
        val opening: AccountEntity?
    )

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
     * Bank accounts derived automatically from your SMS — no account numbers to
     * hard-code, nothing to configure, so the app is shareable. Every bank SMS
     * names the bank and the account; we group transactions by (bank, last-4)
     * and keep a running balance. A stored "opening" row (set once via "set
     * current balance") is added on top; otherwise the balance is the pure net
     * of all matching SMS.
     */
    val bankViews: StateFlow<List<BankView>> =
        combine(repo.accounts, repo.allTransactions) { accts, txns ->
            val manual = accts.filter { it.kind == AccountKind.BANK }
            // Group SMS-derived transactions by the account they name.
            val groups = LinkedHashMap<String, MutableList<TransactionEntity>>()
            val meta = HashMap<String, Pair<String, String>>() // key -> (name, last4)
            for (tx in txns) {
                val last4 = accountLast4(tx) ?: continue
                val name = BankNames.detect(tx.rawMessage ?: tx.account) ?: "Bank"
                val key = "$name|$last4"
                groups.getOrPut(key) { mutableListOf() }.add(tx)
                meta[key] = name to last4
            }
            val usedOpening = HashSet<Long>()
            val detected = groups.map { (key, list) ->
                val (name, last4) = meta.getValue(key)
                val net = list.sumOf { if (it.direction == Direction.CREDIT) it.amount else -it.amount }
                // Link a stored opening row: by last-4 first, else a by-name row
                // that has no last-4 yet (e.g. a bank you added manually before).
                val opening = manual.firstOrNull { it.last4 == last4 }
                    ?: manual.firstOrNull { it.last4.isNullOrBlank() && it.name.equals(name, true) }
                opening?.let { usedOpening.add(it.id) }
                BankView(opening?.name ?: name, last4, (opening?.balance ?: 0.0) + net, net, opening)
            }
            // Manually-added banks that no SMS matched (cash, wallets, a bank with
            // no messages yet) still show with the balance you entered.
            val manualOnly = manual.filter { it.id !in usedOpening }
                .map { BankView(it.name, it.last4 ?: "", it.balance, 0.0, it) }
            detected + manualOnly
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The account's last 4 digits, read from the parsed account tag or raw SMS. */
    private fun accountLast4(tx: TransactionEntity): String? {
        tx.account?.let { a -> Regex("(\\d{3,4})").findAll(a).lastOrNull()?.value?.let { return it } }
        tx.rawMessage?.let { r ->
            Regex("""(?:a\/c|ac|acct|account)\s*(?:no\.?|number)?\s*[xX*#]+\s*(\d{3,4})""", RegexOption.IGNORE_CASE)
                .find(r)?.groupValues?.getOrNull(1)?.let { return it }
        }
        return null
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

    /**
     * Tell the app what a detected account's balance is *right now*. We store the
     * opening as (entered − netSoFar) so the shown balance equals what you typed
     * today and then moves on its own with every new SMS. Set it once.
     */
    fun setBankBalance(bv: BankView, currentBalance: Double) = viewModelScope.launch {
        val opening = currentBalance - bv.fromSms
        val existing = bv.opening
        if (existing != null) {
            repo.updateAccount(
                existing.copy(
                    name = bv.name, kind = AccountKind.BANK,
                    last4 = bv.last4.ifBlank { null }, balance = opening
                )
            )
        } else {
            repo.saveAccount(
                AccountEntity(
                    name = bv.name, kind = AccountKind.BANK,
                    last4 = bv.last4.ifBlank { null }, balance = opening
                )
            )
        }
    }

    /** Forget a detected account's opening override (its balance reverts to the SMS net). */
    fun clearBankOpening(bv: BankView) = viewModelScope.launch {
        bv.opening?.let { repo.deleteAccount(it) }
    }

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
