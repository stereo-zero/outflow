package com.outflow.finance.feature.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.outflow.domain.calculation.AnalyticsCalculator
import com.outflow.domain.model.Account
import com.outflow.domain.model.Category
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.data.repository.AccountRepository
import com.outflow.finance.data.repository.BudgetRepository
import com.outflow.finance.data.repository.CategoryRepository
import com.outflow.finance.data.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class CategoryFilterChipData(
    val categoryId: String?,
    val label: String,
    val totalPaise: Long
)

data class TransactionDateGroup(
    val date: LocalDate,
    val headerLabel: String,
    val transactions: List<Transaction>
)

data class TransactionsUiState(
    val searchQuery: String = "",
    val selectedCategoryId: String? = null,
    val privateMode: Boolean = false,
    val filterChips: List<CategoryFilterChipData> = emptyList(),
    val groupedTransactions: List<TransactionDateGroup> = emptyList(),
    val allTransactions: List<Transaction> = emptyList(),
    val categories: List<Category> = emptyList(),
    val categoriesById: Map<String, Category> = emptyMap(),
    val accounts: List<Account> = emptyList(),
    val accountsById: Map<String, Account> = emptyMap(),
    val totalBalancePaise: Long = 0L,
    val monthlyBudgetRemainingPaise: Long? = null
)

@HiltViewModel
class TransactionsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    private val searchQueryFlow = MutableStateFlow("")
    private val selectedCategoryFlow = MutableStateFlow<String?>(null)
    private val pendingDeletedIdsFlow = MutableStateFlow<Set<String>>(emptySet())
    private var lastDeletedTransaction: Transaction? = null

    val uiState: StateFlow<TransactionsUiState> = combine(
        combine(
            transactionRepository.observeAll(),
            pendingDeletedIdsFlow
        ) { allTxs, pendingDeleted ->
            if (pendingDeleted.isEmpty()) allTxs else allTxs.filterNot { it.id in pendingDeleted }
        },
        categoryRepository.observeAll(),
        accountRepository.observeActive(),
        budgetRepository.observeAll(),
        userPreferencesRepository.preferences,
        searchQueryFlow,
        selectedCategoryFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val transactions = values[0] as List<Transaction>
        @Suppress("UNCHECKED_CAST")
        val categories = values[1] as List<Category>
        @Suppress("UNCHECKED_CAST")
        val accounts = values[2] as List<Account>
        @Suppress("UNCHECKED_CAST")
        val budgets = values[3] as List<com.outflow.domain.model.Budget>
        val prefs = values[4] as com.outflow.finance.core.preferences.UserPreferences
        val query = values[5] as String
        val selectedCatId = values[6] as String?

        val categoriesById = categories.associateBy { it.id }
        val accountsById = accounts.associateBy { it.id }
        val zone = clockProvider.zoneId()
        val today = clockProvider.today()
        val yesterday = today.minusDays(1)
        val dateFmt = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH)

        val totalExpenses = AnalyticsCalculator.netExpensesPaise(transactions)
        val totalsByCategory = transactions
            .filter { AnalyticsCalculator.isEligibleExpense(it) }
            .groupBy { it.categoryId }
            .mapValues { (_, txs) -> txs.sumOf { it.amountPaise } }

        val chips = buildList {
            add(CategoryFilterChipData(null, "All expenses", totalExpenses))
            totalsByCategory.entries
                .sortedByDescending { it.value }
                .forEach { (catId, sum) ->
                    val name = categoriesById[catId]?.name ?: "Others"
                    add(CategoryFilterChipData(catId, name, sum))
                }
        }

        val q = query.trim().lowercase(Locale.ENGLISH)
        val filtered = transactions.filter { tx ->
            val matchesCat = selectedCatId == null || tx.categoryId == selectedCatId
            val matchesQuery = q.isEmpty() ||
                tx.merchantName.lowercase(Locale.ENGLISH).contains(q) ||
                tx.notes.lowercase(Locale.ENGLISH).contains(q) ||
                (categoriesById[tx.categoryId]?.name?.lowercase(Locale.ENGLISH)?.contains(q) == true)
            matchesCat && matchesQuery
        }.sortedByDescending { it.occurredAtEpochMs }

        val groups = filtered
            .groupBy { tx ->
                Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate()
            }
            .entries
            .sortedByDescending { it.key }
            .map { (date, list) ->
                val header = when (date) {
                    today -> "Today"
                    yesterday -> "Yesterday"
                    else -> date.format(dateFmt)
                }
                TransactionDateGroup(date = date, headerLabel = header, transactions = list)
            }

        val totalBalance = accounts
            .filter { it.includedInTotals && !it.isArchived }
            .sumOf { acc -> AnalyticsCalculator.computeAccountSummary(acc, transactions).effectiveBalancePaise }

        val currentMonth = YearMonth.from(today)
        val monthTxs = transactions.filter { tx ->
            YearMonth.from(Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate()) == currentMonth
        }
        val monthExpense = AnalyticsCalculator.netExpensesPaise(monthTxs)
        val nowMs = clockProvider.nowMillis()
        val overallBudget = budgets
            .filter { it.categoryId == null && it.periodStartEpochMs <= nowMs && it.periodEndEpochMs >= nowMs }
            .maxByOrNull { it.updatedAtEpochMs }
            ?: budgets.filter { it.categoryId == null }.maxByOrNull { it.updatedAtEpochMs }

        TransactionsUiState(
            searchQuery = query,
            selectedCategoryId = selectedCatId,
            privateMode = prefs.privateMode,
            filterChips = chips,
            groupedTransactions = groups,
            allTransactions = transactions,
            categories = categories,
            categoriesById = categoriesById,
            accounts = accounts,
            accountsById = accountsById,
            totalBalancePaise = totalBalance,
            monthlyBudgetRemainingPaise = overallBudget?.let { it.limitPaise - monthExpense }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TransactionsUiState()
    )

    fun onSearchQueryChange(query: String) {
        searchQueryFlow.value = query
    }

    fun onSelectCategory(categoryId: String?) {
        selectedCategoryFlow.value = categoryId
    }

    fun saveTransaction(transaction: Transaction) {
        viewModelScope.launch {
            transactionRepository.upsert(transaction)
        }
    }

    fun deleteTransaction(transaction: Transaction) {
        lastDeletedTransaction = transaction
        pendingDeletedIdsFlow.value = pendingDeletedIdsFlow.value + transaction.id
        viewModelScope.launch {
            transactionRepository.deleteById(transaction.id)
        }
    }

    fun restoreTransaction(transaction: Transaction) {
        if (lastDeletedTransaction?.id == transaction.id) {
            lastDeletedTransaction = null
        }
        pendingDeletedIdsFlow.value = pendingDeletedIdsFlow.value - transaction.id
        viewModelScope.launch {
            transactionRepository.upsert(transaction)
        }
    }

    fun undoDelete() {
        val tx = lastDeletedTransaction ?: return
        restoreTransaction(tx)
    }
}
