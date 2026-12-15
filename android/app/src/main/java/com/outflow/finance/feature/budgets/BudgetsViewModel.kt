package com.outflow.finance.feature.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.outflow.domain.calculation.AnalyticsCalculator
import com.outflow.domain.calculation.SafeToSpendCalculator
import com.outflow.domain.model.Budget
import com.outflow.domain.model.Category
import com.outflow.domain.model.CategoryType
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.SafeToSpendResult
import com.outflow.domain.model.Transaction
import com.outflow.finance.core.preferences.UserPreferencesRepository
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
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

data class CategoryBudgetProgress(
    val budget: Budget,
    val category: Category,
    val spentPaise: Long,
    val remainingPaise: Long,
    val utilizationPercent: Int
) {
    val isOverBudget: Boolean get() = spentPaise > budget.limitPaise
}

data class BudgetsUiState(
    val privateMode: Boolean = false,
    val periodLabel: String = "",
    val overallBudget: Budget? = null,
    val safeToSpend: SafeToSpendResult = SafeToSpendResult(
        monthlyBudgetPaise = 0L,
        eligibleExpensesPaise = 0L,
        remainingBudgetPaise = 0L,
        remainingDays = 1,
        dailyAllowancePaise = 0L,
        overspentPaise = 0L,
        utilizationPercent = 0
    ),
    val categoryBudgets: List<CategoryBudgetProgress> = emptyList(),
    val expenseCategories: List<Category> = emptyList()
)

@HiltViewModel
class BudgetsViewModel @Inject constructor(
    private val budgetRepository: BudgetRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    private val safeToSpendCalculator = SafeToSpendCalculator(clockProvider)

    val uiState: StateFlow<BudgetsUiState> = combine(
        budgetRepository.observeAll(),
        transactionRepository.observeAll(),
        categoryRepository.observeAll(),
        userPreferencesRepository.preferences
    ) { budgets, transactions, categories, prefs ->
        val zone = clockProvider.zoneId()
        val today = clockProvider.today()
        val currentMonth = YearMonth.from(today)
        val nowMs = clockProvider.nowMillis()

        val monthStart = currentMonth.atDay(1)
        val monthEnd = currentMonth.atEndOfMonth()
        val fmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
        val periodLabel = "${monthStart.format(fmt)} – ${monthEnd.format(fmt)} ${currentMonth.year}"

        val monthTxs = transactions.filter { tx ->
            YearMonth.from(Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).toLocalDate()) == currentMonth
        }
        val monthExpense = AnalyticsCalculator.netExpensesPaise(monthTxs)

        val activeBudgets = budgets.filter { b ->
            b.periodStartEpochMs <= nowMs && b.periodEndEpochMs >= nowMs
        }.ifEmpty { budgets }

        val overallBudget = activeBudgets
            .filter { it.categoryId == null }
            .maxByOrNull { it.updatedAtEpochMs }

        val safeToSpend = safeToSpendCalculator.calculateForCurrentMonth(
            monthlyBudgetPaise = overallBudget?.limitPaise ?: 0L,
            transactions = transactions,
            asOfDate = today
        )

        val categoriesById = categories.associateBy { it.id }
        val spentByCategory = monthTxs
            .filter { AnalyticsCalculator.isEligibleExpense(it) }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }

        val categoryProgress = activeBudgets
            .filter { it.categoryId != null }
            .groupBy { it.categoryId!! }
            .values
            .mapNotNull { group ->
                val latest = group.maxByOrNull { it.updatedAtEpochMs } ?: return@mapNotNull null
                val cat = categoriesById[latest.categoryId] ?: return@mapNotNull null
                val spent = spentByCategory[cat.id] ?: 0L
                val pct = if (latest.limitPaise > 0L) {
                    ((spent * 100L) / latest.limitPaise).toInt().coerceAtLeast(0)
                } else {
                    0
                }
                CategoryBudgetProgress(
                    budget = latest,
                    category = cat,
                    spentPaise = spent,
                    remainingPaise = latest.limitPaise - spent,
                    utilizationPercent = pct
                )
            }
            .sortedByDescending { it.utilizationPercent }

        BudgetsUiState(
            privateMode = prefs.privateMode,
            periodLabel = periodLabel,
            overallBudget = overallBudget,
            safeToSpend = safeToSpend,
            categoryBudgets = categoryProgress,
            expenseCategories = categories.filter { !it.isArchived && it.categoryType == CategoryType.EXPENSE }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BudgetsUiState()
    )

    fun saveBudget(categoryId: String?, limitPaise: Long, existingBudgetId: String? = null) {
        if (limitPaise <= 0L) return
        viewModelScope.launch {
            val zone = clockProvider.zoneId()
            val currentMonth = YearMonth.from(clockProvider.today())
            val startMs = currentMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val endMs = currentMonth.atEndOfMonth().atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli()
            val nowMs = clockProvider.nowMillis()
            val existing = existingBudgetId ?: uiState.value.let { state ->
                if (categoryId == null) state.overallBudget?.id
                else state.categoryBudgets.firstOrNull { it.category.id == categoryId }?.budget?.id
            }
            budgetRepository.upsert(
                Budget(
                    id = existing ?: UUID.randomUUID().toString(),
                    categoryId = categoryId,
                    periodStartEpochMs = startMs,
                    periodEndEpochMs = endMs,
                    limitPaise = limitPaise,
                    createdAtEpochMs = nowMs,
                    updatedAtEpochMs = nowMs
                )
            )
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            budgetRepository.deleteById(budgetId)
        }
    }
}
