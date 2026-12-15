package com.outflow.finance.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.outflow.domain.calculation.AnalyticsCalculator
import com.outflow.domain.calculation.SafeToSpendCalculator
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.intelligence.BalanceForecast
import com.outflow.domain.intelligence.DailyMoneyStory
import com.outflow.domain.intelligence.DailyMoneyStoryGenerator
import com.outflow.domain.intelligence.FutureBalanceEstimator
import com.outflow.domain.intelligence.LocalFinancialQueryEngine
import com.outflow.domain.intelligence.MoneyLeak
import com.outflow.domain.intelligence.MoneyLeakDetector
import com.outflow.domain.intelligence.QueryAnswer
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.ExpenseReflection
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionStatus
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.plasmaScreenReveal
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.data.repository.AccountRepository
import com.outflow.finance.data.repository.BudgetRepository
import com.outflow.finance.data.repository.CategoryRepository
import com.outflow.finance.data.repository.SubscriptionRepository
import com.outflow.finance.data.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class InsightsUiState(
    val dailyStory: DailyMoneyStory? = null,
    val moneyLeaks: List<MoneyLeak> = emptyList(),
    val forecast: BalanceForecast? = null,
    val reflectionBreakdown: Map<ExpenseReflection, Long> = emptyMap(),
    val latestAnswer: QueryAnswer? = null,
    val privateMode: Boolean = false
)

@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val budgetRepository: BudgetRepository,
    private val subscriptionRepository: SubscriptionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    private val dismissedLeaks = MutableStateFlow<Set<String>>(emptySet())
    private val queryAnswer = MutableStateFlow<QueryAnswer?>(null)

    private val storyGenerator = DailyMoneyStoryGenerator(clockProvider)
    private val safeToSpendCalculator = SafeToSpendCalculator(clockProvider)
    private val forecastEstimator = FutureBalanceEstimator(clockProvider)
    private val queryEngine = LocalFinancialQueryEngine(clockProvider)

    private var cachedSnapshot = QueryDataSnapshot()

    private data class QueryDataSnapshot(
        val transactions: List<com.outflow.domain.model.Transaction> = emptyList(),
        val subscriptions: List<com.outflow.domain.model.Subscription> = emptyList(),
        val categories: List<com.outflow.domain.model.Category> = emptyList(),
        val monthlyBudgetPaise: Long? = null
    )

    val uiState: StateFlow<InsightsUiState> = combine(
        combine(
            transactionRepository.observeAll(),
            accountRepository.observeActive(),
            budgetRepository.observeAll(),
            subscriptionRepository.observeAll(),
            categoryRepository.observeAll()
        ) { txs, accounts, budgets, subs, cats ->
            FiveTuple(txs, accounts, budgets, subs, cats)
        },
        preferencesRepository.preferences,
        dismissedLeaks,
        queryAnswer
    ) { data, prefs, dismissed, answer ->
        val nowMs = clockProvider.nowMillis()
        val overallBudget = data.budgets.firstOrNull {
            it.categoryId == null && nowMs in it.periodStartEpochMs..it.periodEndEpochMs
        }?.limitPaise

        cachedSnapshot = QueryDataSnapshot(
            transactions = data.txs,
            subscriptions = data.subs,
            categories = data.cats,
            monthlyBudgetPaise = overallBudget
        )

        val safeToSpend = safeToSpendCalculator.calculateForCurrentMonth(
            monthlyBudgetPaise = overallBudget ?: 0L,
            transactions = data.txs
        )
        val story = storyGenerator.generate(data.txs, safeToSpend)

        val window30dStart = nowMs - 30L * 24L * 60L * 60L * 1000L
        val last30d = data.txs.filter { it.occurredAtEpochMs >= window30dStart }
        val leaks = MoneyLeakDetector.detect(last30d, windowDays = 30)
            .filterNot { it.merchantName in dismissed }

        val currentBalance = data.accounts.filter { it.includedInTotals }.sumOf { acc ->
            acc.reportedBalancePaise ?: (acc.openingBalancePaise + data.txs
                .filter { it.accountId == acc.id && it.transactionStatus != TransactionStatus.FAILED && it.occurredAtEpochMs >= acc.openingBalanceAtEpochMs }
                .sumOf { if (it.direction == TransactionDirection.INCOME) it.amountPaise else -it.amountPaise })
        }

        val forecast = forecastEstimator.estimate(
            currentBalancePaise = currentBalance,
            recentTransactions = last30d,
            activeSubscriptions = data.subs,
            lookbackDays = 30
        )

        val reflections = last30d
            .filter { AnalyticsCalculator.isEligibleExpense(it) && it.reflection != null }
            .groupBy { it.reflection!! }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }

        InsightsUiState(
            dailyStory = story,
            moneyLeaks = leaks,
            forecast = forecast,
            reflectionBreakdown = reflections,
            latestAnswer = answer,
            privateMode = prefs.privateMode
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InsightsUiState())

    fun dismissLeak(merchantName: String) {
        dismissedLeaks.update { it + merchantName }
    }

    fun askQuestion(question: String) {
        if (question.isBlank()) return
        val snap = cachedSnapshot
        queryAnswer.value = queryEngine.answer(
            question = question,
            transactions = snap.transactions,
            subscriptions = snap.subscriptions,
            categories = snap.categories,
            monthlyBudgetPaise = snap.monthlyBudgetPaise
        )
    }

    private data class FiveTuple<A, B, C, D, E>(val txs: A, val accounts: B, val budgets: C, val subs: D, val cats: E)
}

@Composable
fun InsightsScreen(
    onBack: () -> Unit,
    viewModel: InsightsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    var questionText by remember { mutableStateOf("") }

    val quickPrompts = listOf(
        "How much did I spend on food?",
        "Top category this month?",
        "Active subscriptions?",
        "UPI spend this month?",
        "How much did I spend last month?"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        OutflowTopBar(title = "Insights & Assistant", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = OutflowDimens.ScreenHorizontal,
                end = OutflowDimens.ScreenHorizontal,
                top = 8.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Local Financial Assistant
            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 0, isHero = true)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Local Financial Assistant", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "100% on-device. Ask about categories, UPI spend, subscriptions, or last month.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = questionText,
                            onValueChange = { questionText = it },
                            placeholder = { Text("Ask your finances...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(onClick = {
                            viewModel.askQuestion(questionText)
                            questionText = ""
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Ask",
                                tint = colors.accentPrimary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickPrompts) { prompt ->
                            AssistChip(
                                onClick = { viewModel.askQuestion(prompt) },
                                label = { Text(prompt, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }
                    state.latestAnswer?.let { ans ->
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.accentSoft)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = if (state.privateMode) "Disable Private Mode to view financial answers." else ans.answerText,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = colors.inkPrimary
                            )
                        }
                    }
                }
            }

            // 2. Daily Money Story
            state.dailyStory?.let { story ->
                item {
                    OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 1)) {
                        Text("Daily Money Story", style = MaterialTheme.typography.labelMedium, color = colors.accentPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (state.privateMode) "Private Mode active" else story.headline,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = colors.inkPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (state.privateMode) "Amounts hidden on screen." else story.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary
                        )
                    }
                }
            }

            // 3. Future Balance Estimator
            state.forecast?.let { forecast ->
                item {
                    OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 2)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Future Balance", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.warningSoft)
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text("Estimate", style = MaterialTheme.typography.labelSmall, color = colors.warning)
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            ForecastColumn("In 7 days", forecast.estimated7DayPaise, state.privateMode)
                            ForecastColumn("End of month", forecast.estimatedEndOfMonthPaise, state.privateMode)
                            ForecastColumn("In 30 days", forecast.estimated30DayPaise, state.privateMode)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Based on 30-day average discretionary spend + upcoming subscriptions.",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkMuted
                        )
                    }
                }
            }

            // 4. Money Leak Detector
            if (state.moneyLeaks.isNotEmpty()) {
                item {
                    Text(
                        text = "Money Leak Detector",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.inkPrimary
                    )
                }
                items(state.moneyLeaks, key = { it.merchantName }) { leak ->
                    OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 3)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(leak.merchantName, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                                Text(
                                    text = "${leak.countInPeriod} small spends in 30d • ~${IndianRupeeFormatter.formatPaise(leak.projected365DayPaise, masked = state.privateMode)}/yr",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.inkSecondary
                                )
                            }
                            IconButton(onClick = { viewModel.dismissLeak(leak.merchantName) }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = colors.inkMuted)
                            }
                        }
                    }
                }
            }

            // 5. Expense Reflection Breakdown
            if (state.reflectionBreakdown.isNotEmpty()) {
                item {
                    OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 4)) {
                        Text("Expense Reflections (30d)", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                        Spacer(modifier = Modifier.height(10.dp))
                        ExpenseReflection.entries.forEach { reflection ->
                            val total = state.reflectionBreakdown[reflection] ?: 0L
                            if (total > 0L) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = reflection.name.lowercase().replaceFirstChar { it.uppercase() },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = colors.inkSecondary
                                    )
                                    Text(
                                        text = IndianRupeeFormatter.formatPaise(total, masked = state.privateMode),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.inkPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForecastColumn(label: String, paise: Long, privateMode: Boolean) {
    val colors = OutflowTheme.colors
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = IndianRupeeFormatter.formatPaise(paise, showPaiseIfNonZero = false, masked = privateMode),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (paise < 0L) colors.expense else colors.inkPrimary
        )
    }
}
