package com.outflow.finance.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.TransactionDirection
import com.outflow.finance.core.designsystem.BalanceHeroCard
import com.outflow.finance.core.designsystem.EmptyStateCard
import com.outflow.finance.core.designsystem.IncomeExpenseRow
import com.outflow.finance.core.designsystem.MonthlyBarChart
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowLogoMark
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.TransactionRowItem
import com.outflow.finance.core.designsystem.plasmaHeroCardMotion
import com.outflow.finance.core.designsystem.plasmaStaggeredLayer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    onAddExpense: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenSafeToSpend: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenTransactionDetail: (String) -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    val timeFmt = remember { DateTimeFormatter.ofPattern("dd MMM, hh:mm a", Locale.ENGLISH) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = OutflowDimens.ScreenHorizontal,
            end = OutflowDimens.ScreenHorizontal,
            top = 12.dp,
            bottom = OutflowDimens.FloatingNavBottomClearance + 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(OutflowDimens.SectionGap)
    ) {
        // Header row: Logo + Add expense pill + Notifications + Profile
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutflowLogoMark(size = 34.dp, onDark = colors.isDark)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(listOf(colors.accentPrimary, colors.accentSecondary))
                            )
                            .clickable(onClick = onAddExpense)
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Add expense",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }

                    IconButton(
                        onClick = onOpenInsights,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsNone,
                                contentDescription = "Insights & alerts",
                                tint = colors.inkPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(colors.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonOutline,
                                contentDescription = "Profile & settings",
                                tint = colors.inkPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Dynamic greeting
        item(key = "greeting") {
            val nameSuffix = if (state.userName.isNotBlank()) ", ${state.userName}" else ""
            Column(modifier = Modifier.plasmaStaggeredLayer(0.55f)) {
                Text(
                    text = "${state.greeting}$nameSuffix",
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.inkPrimary
                )
                if (state.currentMonthLabel.isNotBlank()) {
                    Text(
                        text = state.currentMonthLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted
                    )
                }
            }
        }

        // Total Balance Hero Card
        item(key = "balance") {
            BalanceHeroCard(
                totalBalanceFormatted = IndianRupeeFormatter.formatPaise(
                    state.totalBalancePaise,
                    masked = state.privateMode
                ),
                subtitle = if (state.accountCount > 0) {
                    "Across ${state.accountCount} ${if (state.accountCount == 1) "account" else "accounts"} · Tap to manage"
                } else {
                    "Tap to set up your accounts"
                },
                privateMode = state.privateMode,
                onTogglePrivateMode = viewModel::togglePrivateMode,
                totalBalancePaise = state.totalBalancePaise,
                onClick = onOpenAccounts,
                modifier = Modifier.plasmaHeroCardMotion()
            )
        }

        // Income / Expenses Row
        item(key = "income_expense") {
            IncomeExpenseRow(
                incomeFormatted = IndianRupeeFormatter.formatPaise(
                    state.monthlyIncomePaise,
                    masked = state.privateMode
                ),
                expenseFormatted = IndianRupeeFormatter.formatPaise(
                    state.monthlyExpensePaise,
                    masked = state.privateMode
                ),
                onIncomeClick = onOpenTransactions,
                onExpenseClick = onOpenAnalytics,
                modifier = Modifier.plasmaStaggeredLayer(0.95f)
            )
        }

        // Monthly Spending Bar Chart Card
        item(key = "spending_chart") {
            OutflowCard(
                onClick = onOpenAnalytics,
                modifier = Modifier.plasmaStaggeredLayer(1.30f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Monthly spending",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.inkPrimary
                        )
                        Text(
                            text = "Last 14 days",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.inkMuted
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Analytics",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accentPrimary
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                MonthlyBarChart(
                    entries = state.monthlyBars,
                    masked = state.privateMode,
                    onClickChart = onOpenAnalytics
                )
            }
        }

        // Safe to Spend Card
        item(key = "safe_to_spend") {
            val sts = state.safeToSpend
            OutflowCard(
                onClick = onOpenSafeToSpend,
                modifier = Modifier.plasmaStaggeredLayer(1.60f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Safe to spend",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.inkPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        if (sts != null) {
                            val isOverToday = sts.overspentPaise > 0L || sts.overspentTodayPaise > 0L
                            Text(
                                text = "${
                                    IndianRupeeFormatter.formatPaise(
                                        sts.remainingTodayPaise,
                                        masked = state.privateMode
                                    )
                                } left today",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (isOverToday) colors.expense else colors.accentPrimary
                            )
                            Text(
                                text = when {
                                    sts.overspentPaise > 0L -> "Over monthly budget by ${
                                        IndianRupeeFormatter.formatPaise(sts.overspentPaise, masked = state.privateMode)
                                    }"
                                    sts.overspentTodayPaise > 0L -> "Over today's limit by ${
                                        IndianRupeeFormatter.formatPaise(sts.overspentTodayPaise, masked = state.privateMode)
                                    }"
                                    else -> "Daily limit: ${
                                        IndianRupeeFormatter.formatPaise(sts.todayBudgetPaise, masked = state.privateMode)
                                    } · ${sts.remainingDays} days left"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isOverToday) colors.expense else colors.inkSecondary
                            )
                        } else {
                            Text(
                                text = "Set a monthly budget to see your daily allowance",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSecondary
                            )
                        }
                    }

                    if (sts != null) {
                        val isOver = sts.overspentPaise > 0L
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isOver) colors.expenseSoft else colors.accentSoft)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${sts.utilizationPercent}% used",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isOver) colors.expense else colors.accentDeep
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open Safe to Spend",
                            tint = colors.inkMuted
                        )
                    }
                }

                if (sts != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { (sts.utilizationPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = if (sts.overspentPaise > 0L) colors.expense else colors.accentPrimary,
                        trackColor = colors.backgroundSecondary,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
        }

        // Recent Transactions Section
        item(key = "recent_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent transactions",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.inkPrimary
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenTransactions)
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "See all",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accentPrimary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        if (state.recentTransactions.isEmpty()) {
            item(key = "recent_empty") {
                EmptyStateCard(
                    title = "No transactions yet",
                    message = "Add your first expense manually or enable bank SMS / UPI tracking in Settings.",
                    actionLabel = "Add expense",
                    onAction = onAddExpense
                )
            }
        } else {
            item(key = "recent_card") {
                OutflowCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                    state.recentTransactions.forEachIndexed { index, tx ->
                        val category = state.categoriesById[tx.categoryId]
                        val isExpense = tx.direction == TransactionDirection.EXPENSE
                        val dateStr = Instant.ofEpochMilli(tx.occurredAtEpochMs)
                            .atZone(ZoneId.systemDefault())
                            .format(timeFmt)
                        val amountStr = if (state.privateMode) {
                            IndianRupeeFormatter.MASKED_DISPLAY
                        } else {
                            val formatted = IndianRupeeFormatter.formatPaise(tx.amountPaise)
                            if (isExpense) "-$formatted" else "+$formatted"
                        }

                        TransactionRowItem(
                            merchantName = tx.merchantName,
                            subtitle = "${category?.name ?: "Others"} · $dateStr",
                            amountFormatted = amountStr,
                            isExpense = isExpense,
                            categoryIconKey = category?.iconKey ?: "category",
                            categoryColorHex = category?.colorHex ?: "#FF710D",
                            onClick = { onOpenTransactionDetail(tx.id) }
                        )
                        if (index < state.recentTransactions.lastIndex) {
                            HorizontalDivider(
                                color = colors.divider,
                                modifier = Modifier.padding(start = 60.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
