package com.outflow.finance.feature.transactions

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.Account
import com.outflow.domain.model.Category
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.finance.core.designsystem.CategoryIconBadge
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowPrimaryButton
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.plasmaScreenReveal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun PaymentDetailScreen(
    transaction: Transaction,
    category: Category?,
    account: Account?,
    monthlyBudgetRemainingPaise: Long?,
    privateMode: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OutflowTheme.colors
    val isExpense = transaction.direction == TransactionDirection.EXPENSE
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH) }
    val timeFmt = remember { DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH) }
    val zoned = remember(transaction.occurredAtEpochMs) {
        Instant.ofEpochMilli(transaction.occurredAtEpochMs).atZone(ZoneId.systemDefault())
    }

    val signedAmount = remember(transaction.amountPaise, isExpense, privateMode) {
        if (privateMode) {
            IndianRupeeFormatter.MASKED_DISPLAY
        } else {
            val base = IndianRupeeFormatter.formatPaise(transaction.amountPaise)
            if (isExpense) "-$base" else "+$base"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        OutflowTopBar(
            title = "Payment details",
            onBack = onDone,
            actions = {
                IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit transaction",
                        tint = colors.inkPrimary
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete transaction",
                        tint = colors.expense
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OutflowDimens.ScreenHorizontal, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Receipt Hero
            OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 0, isHero = true)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CategoryIconBadge(
                        iconKey = category?.iconKey ?: "category",
                        colorHex = category?.colorHex ?: "#FF710D",
                        size = 64.dp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = transaction.merchantName,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = signedAmount,
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isExpense) colors.inkPrimary else colors.income
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(colors.incomeSoft)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = transaction.transactionStatus.name.lowercase().replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.income
                        )
                    }
                }
            }

            // Receipt Details
            OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 1)) {
                ReceiptDetailRow("Category", category?.name ?: "Others")
                ReceiptDivider()
                ReceiptDetailRow("Date", zoned.format(dateFmt))
                ReceiptDivider()
                ReceiptDetailRow("Time", zoned.format(timeFmt))
                ReceiptDivider()
                ReceiptDetailRow("Account", account?.displayName ?: "Primary Account")
                ReceiptDivider()
                ReceiptDetailRow("Payment method", transaction.paymentMethod.name.replace('_', ' '))
                if (!transaction.referenceNumber.isNullOrBlank()) {
                    ReceiptDivider()
                    ReceiptDetailRow("Reference", transaction.referenceNumber!!)
                }
                if (transaction.reflection != null) {
                    ReceiptDivider()
                    ReceiptDetailRow(
                        "Reflection",
                        transaction.reflection!!.name.lowercase().replaceFirstChar { it.uppercase() }
                    )
                }
                if (transaction.notes.isNotBlank()) {
                    ReceiptDivider()
                    ReceiptDetailRow("Notes", transaction.notes)
                }
            }

            // Budget impact banner
            if (isExpense && monthlyBudgetRemainingPaise != null && !privateMode) {
                val isOver = monthlyBudgetRemainingPaise < 0L
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(OutflowDimens.CardRadius))
                        .background(if (isOver) colors.expenseSoft else colors.accentSoft)
                        .padding(16.dp)
                ) {
                    Column {
                        Text(
                            text = if (isOver) "Monthly budget exceeded" else "Monthly budget impact",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isOver) colors.expense else colors.accentDeep
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isOver) {
                                "You are over your monthly budget by ${IndianRupeeFormatter.formatPaise(-monthlyBudgetRemainingPaise)}."
                            } else {
                                "You have ${IndianRupeeFormatter.formatPaise(monthlyBudgetRemainingPaise)} remaining for this month."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkPrimary
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OutflowDimens.ScreenHorizontal, vertical = 12.dp)
        ) {
            OutflowPrimaryButton(
                text = "Done",
                onClick = onDone,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ReceiptDetailRow(label: String, value: String) {
    val colors = OutflowTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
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
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = colors.inkPrimary
        )
    }
}

@Composable
private fun ReceiptDivider() {
    HorizontalDivider(color = OutflowTheme.colors.divider)
}
