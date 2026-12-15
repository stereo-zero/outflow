package com.outflow.finance.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.outflow.domain.calculation.AnalyticsCalculator
import com.outflow.domain.calculation.SafeToSpendCalculator
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.Account
import com.outflow.domain.model.Category
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.SafeToSpendResult
import com.outflow.domain.model.Transaction
import com.outflow.finance.core.designsystem.BarChartEntry
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.data.repository.AccountRepository
import com.outflow.finance.data.repository.BudgetRepository
import com.outflow.finance.data.repository.CategoryRepository
import com.outflow.finance.data.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class HomeUiState(
    val greeting: String = "Good morning",
    val userName: String = "",
    val privateMode: Boolean = false,
    val totalBalancePaise: Long = 0L,
    val accountCount: Int = 0,
    val monthlyIncomePaise: Long = 0L,
    val monthlyExpensePaise: Long = 0L,
    val monthlyBars: List<BarChartEntry> = emptyList(),
    val safeToSpend: SafeToSpendResult? = null,
    val hasOverallBudget: Boolean = false,
    val recentTransactions: List<Transaction> = emptyList(),
    val categoriesById: Map<String, Category> = emptyMap(),
    val accountsById: Map<String, Account> = emptyMap(),
    val currentMonthLabel: String = ""
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    private val safeToSpendCalculator = SafeToSpendCalculator(clockProvider)

    val uiState: StateFlow<HomeUiState> = combine(
        transactionRepository.observeAll(),
        accountRepository.observeActive(),
        categoryRepository.observeAll(),
        budgetRepository.observeAll(),
        userPreferencesRepository.preferences
    ) { transactions, accounts, categories, budgets, prefs ->
        val zone = clockProvider.zoneId()
        val today = clockProvider.today()
        val currentMonth = YearMonth.from(today)
        val nowMillis = clockProvider.nowMillis()
        val hour = LocalTime.now(zone).hour
        val greeting = when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }

        val includedAccounts = accounts.filter { it.includedInTotals && !it.isArchived }
        val totalBalance = includedAccounts.sumOf { acc ->
            AnalyticsCalculator.computeAccountSummary(acc, transactions).effectiveBalancePaise
        }

        val monthTxs = transactions.filter { tx ->
            YearMonth.from(Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate()) == currentMonth
        }
        val monthlyIncome = AnalyticsCalculator.totalIncomePaise(monthTxs)
        val monthlyExpense = AnalyticsCalculator.netExpensesPaise(monthTxs)

        // Last 14 days spending bars for crisp visual density
        val startDate = today.minusDays(13)
        val dailyBars = AnalyticsCalculator.computeDailyBars(transactions, startDate, today, zone)
        val dayFmt = DateTimeFormatter.ofPattern("d", Locale.ENGLISH)
        val detailFmt = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
        val chartEntries = dailyBars.map { pt ->
            BarChartEntry(
                label = pt.date.format(dayFmt),
                valuePaise = pt.expensePaise,
                isToday = pt.date == today,
                detailText = "${pt.date.format(detailFmt)} · ${IndianRupeeFormatter.formatPaise(pt.expensePaise)}"
            )
        }

        val overallBudget = budgets
            .filter { it.categoryId == null && it.periodStartEpochMs <= nowMillis && it.periodEndEpochMs >= nowMillis }
            .maxByOrNull { it.updatedAtEpochMs }
            ?: budgets.filter { it.categoryId == null }.maxByOrNull { it.updatedAtEpochMs }

        val safeToSpend = overallBudget?.let { budget ->
            safeToSpendCalculator.calculateForCurrentMonth(
                monthlyBudgetPaise = budget.limitPaise,
                transactions = transactions,
                asOfDate = today
            )
        }

        val monthLabel = currentMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))

        HomeUiState(
            greeting = greeting,
            userName = prefs.userName,
            privateMode = prefs.privateMode,
            totalBalancePaise = totalBalance,
            accountCount = includedAccounts.size,
            monthlyIncomePaise = monthlyIncome,
            monthlyExpensePaise = monthlyExpense,
            monthlyBars = chartEntries,
            safeToSpend = safeToSpend,
            hasOverallBudget = overallBudget != null,
            recentTransactions = transactions.sortedByDescending { it.occurredAtEpochMs }.take(6),
            categoriesById = categories.associateBy { it.id },
            accountsById = accounts.associateBy { it.id },
            currentMonthLabel = monthLabel
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    fun togglePrivateMode() {
        viewModelScope.launch {
            userPreferencesRepository.togglePrivateMode()
        }
    }
}
