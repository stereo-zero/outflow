package com.outflow.finance.feature.budgets

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.SafeToSpendResult
import com.outflow.finance.core.designsystem.CircularProgressRing
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowPrimaryButton
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.plasmaScreenReveal

@Composable
fun SafeToSpendScreen(
    safeToSpend: SafeToSpendResult,
    periodLabel: String,
    privateMode: Boolean,
    onBack: () -> Unit,
    onViewBudgets: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OutflowTheme.colors
    val isOverspent = safeToSpend.overspentPaise > 0L
    val isOverspentToday = safeToSpend.overspentTodayPaise > 0L
    val spentBeforeTodayPaise = (safeToSpend.eligibleExpensesPaise - safeToSpend.spentTodayPaise).coerceAtLeast(0L)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        OutflowTopBar(
            title = "Safe to spend",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OutflowDimens.ScreenHorizontal, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Dark Hero Card with Circular Progress Ring
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .plasmaScreenReveal(order = 0, isHero = true)
                    .clip(RoundedCornerShape(OutflowDimens.BalanceCardRadius))
                    .background(
                        Brush.linearGradient(listOf(colors.balanceCardStart, colors.balanceCardEnd))
                    )
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    colors.balanceCardGlow.copy(alpha = 0.36f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.92f, size.height * 0.92f),
                                radius = size.width * 0.65f
                            ),
                            radius = size.width * 0.65f,
                            center = Offset(size.width * 0.92f, size.height * 0.92f)
                        )
                    }
                    .padding(22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Safe to spend today",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = IndianRupeeFormatter.formatPaise(
                                safeToSpend.remainingTodayPaise,
                                masked = privateMode
                            ),
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Today's limit: ${
                                IndianRupeeFormatter.formatPaise(safeToSpend.todayBudgetPaise, masked = privateMode)
                            } · $periodLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }

                    CircularProgressRing(
                        progress = (safeToSpend.utilizationPercent / 100f).coerceIn(0f, 1f),
                        centerLabel = "${safeToSpend.utilizationPercent}%",
                        subLabel = "used",
                        isOverLimit = isOverspent || isOverspentToday,
                        onDark = true
                    )
                }
            }

            if (isOverspent) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(OutflowDimens.CardRadius))
                        .background(colors.expenseSoft)
                        .padding(16.dp)
                ) {
                    Column {
                        Text(
                            text = "Over monthly budget",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.expense
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "You've exceeded your monthly budget by ${
                                IndianRupeeFormatter.formatPaise(safeToSpend.overspentPaise, masked = privateMode)
                            }. Your safe daily allowance is ₹0 until the next cycle or until you adjust your budget.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkPrimary
                        )
                    }
                }
            } else if (isOverspentToday) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(OutflowDimens.CardRadius))
                        .background(colors.expenseSoft)
                        .padding(16.dp)
                ) {
                    Column {
                        Text(
                            text = "Daily limit exceeded",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.expense
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "You've spent ${
                                IndianRupeeFormatter.formatPaise(safeToSpend.overspentTodayPaise, masked = privateMode)
                            } over today's limit. Safe to spend today is ₹0, and tomorrow's limit will adjust automatically.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkPrimary
                        )
                    }
                }
            }

            // Breakdown card
            OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 1)) {
                Text(
                    text = "How it's calculated",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.inkPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))

                BreakdownRow(
                    label = "Monthly budget",
                    value = IndianRupeeFormatter.formatPaise(safeToSpend.monthlyBudgetPaise, masked = privateMode)
                )
                HorizontalDivider(color = colors.divider)
                BreakdownRow(
                    label = "Spent before today",
                    value = IndianRupeeFormatter.formatPaise(spentBeforeTodayPaise, masked = privateMode)
                )
                HorizontalDivider(color = colors.divider)
                BreakdownRow(
                    label = "Days left (including today)",
                    value = "${safeToSpend.remainingDays} ${if (safeToSpend.remainingDays == 1) "day" else "days"}"
                )
                HorizontalDivider(color = colors.divider)
                BreakdownRow(
                    label = "Today's daily limit",
                    value = IndianRupeeFormatter.formatPaise(safeToSpend.todayBudgetPaise, masked = privateMode)
                )
                HorizontalDivider(color = colors.divider)
                BreakdownRow(
                    label = "Spent today",
                    value = IndianRupeeFormatter.formatPaise(safeToSpend.spentTodayPaise, masked = privateMode),
                    highlightColor = if (isOverspentToday) colors.expense else null
                )
                HorizontalDivider(color = colors.divider)
                BreakdownRow(
                    label = "Left to spend today",
                    value = IndianRupeeFormatter.formatPaise(safeToSpend.remainingTodayPaise, masked = privateMode),
                    highlightColor = if (isOverspent || isOverspentToday) colors.expense else colors.income
                )

                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.accentSoft)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = if (privateMode) {
                            "Today's limit − Spent today = Left to spend today"
                        } else {
                            "${IndianRupeeFormatter.formatPaise(safeToSpend.todayBudgetPaise)} − ${IndianRupeeFormatter.formatPaise(safeToSpend.spentTodayPaise)} = ${IndianRupeeFormatter.formatPaise(safeToSpend.remainingTodayPaise)} left today"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.accentDeep
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .plasmaScreenReveal(order = 2)
                .padding(horizontal = OutflowDimens.ScreenHorizontal, vertical = 12.dp)
        ) {
            OutflowPrimaryButton(
                text = "View budgets",
                onClick = onViewBudgets,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun BreakdownRow(
    label: String,
    value: String,
    highlightColor: Color? = null
) {
    val colors = OutflowTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = highlightColor ?: colors.inkPrimary
        )
    }
}
