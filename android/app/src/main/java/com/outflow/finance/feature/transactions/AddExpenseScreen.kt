package com.outflow.finance.feature.transactions

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.Account
import com.outflow.domain.model.Category
import com.outflow.domain.model.CategoryType
import com.outflow.domain.model.ExpenseReflection
import com.outflow.domain.model.PaymentMethod
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.VerificationStatus
import com.outflow.finance.core.designsystem.AmountKeypad
import com.outflow.finance.core.designsystem.CategoryIconBadge
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowPrimaryButton
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.PlasmaTypedAmountDisplay
import com.outflow.finance.core.designsystem.SegmentedPeriodSelector
import com.outflow.finance.core.designsystem.plasmaScreenReveal
import com.outflow.finance.core.database.DatabaseSeeder
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseScreen(
    categories: List<Category>,
    accounts: List<Account>,
    currentTotalBalancePaise: Long,
    monthlyBudgetRemainingPaise: Long?,
    onSave: (Transaction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    editingTransaction: Transaction? = null
) {
    val colors = OutflowTheme.colors
    var direction by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.direction ?: TransactionDirection.EXPENSE)
    }
    var amountInput by remember(editingTransaction) {
        mutableStateOf(
            editingTransaction?.let { tx ->
                val rupees = tx.amountPaise / 100L
                val paise = tx.amountPaise % 100L
                if (paise == 0L) rupees.toString() else "$rupees.${paise.toString().padStart(2, '0')}"
            } ?: ""
        )
    }
    var merchantName by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.merchantName ?: "")
    }
    val filteredCategories = remember(categories, direction) {
        val targetType = if (direction == TransactionDirection.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
        categories.filter { !it.isArchived && it.categoryType == targetType }
    }
    var selectedCategoryId by remember(editingTransaction, direction, filteredCategories) {
        mutableStateOf(
            editingTransaction?.categoryId?.takeIf { id -> filteredCategories.any { it.id == id } }
                ?: filteredCategories.firstOrNull()?.id
                ?: if (direction == TransactionDirection.EXPENSE) "cat_food" else "cat_salary"
        )
    }
    var selectedAccountId by remember(editingTransaction, accounts) {
        mutableStateOf(
            editingTransaction?.accountId
                ?: accounts.firstOrNull { !it.isArchived }?.id
                ?: DatabaseSeeder.DEFAULT_BANK_ACCOUNT_ID
        )
    }
    var selectedMethod by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.paymentMethod ?: PaymentMethod.UPI)
    }
    var occurredAtEpochMs by remember(editingTransaction) {
        mutableLongStateOf(editingTransaction?.occurredAtEpochMs ?: System.currentTimeMillis())
    }
    var notes by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.notes ?: "")
    }
    var reflection by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.reflection)
    }
    var showDatePicker by remember { mutableStateOf(false) }

    val amountPaise = remember(amountInput) { parseAmountInputToPaise(amountInput) }
    val baseBalancePaise = currentTotalBalancePaise + (editingTransaction?.let { prev ->
        if (prev.direction == TransactionDirection.EXPENSE) prev.amountPaise else -prev.amountPaise
    } ?: 0L)
    val balanceAfterPaise = if (direction == TransactionDirection.EXPENSE) {
        baseBalancePaise - amountPaise
    } else {
        baseBalancePaise + amountPaise
    }
    val baseBudgetRemainingPaise = monthlyBudgetRemainingPaise?.plus(
        editingTransaction?.takeIf { it.direction == TransactionDirection.EXPENSE }?.amountPaise ?: 0L
    )
    val budgetAfterPaise = if (direction == TransactionDirection.EXPENSE && baseBudgetRemainingPaise != null) {
        baseBudgetRemainingPaise - amountPaise
    } else {
        null
    }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH) }
    val formattedDate = remember(occurredAtEpochMs) {
        Instant.ofEpochMilli(occurredAtEpochMs).atZone(ZoneId.systemDefault()).format(dateFormatter)
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = occurredAtEpochMs)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { pickedUtc ->
                            val zone = ZoneId.systemDefault()
                            val pickedDate = Instant.ofEpochMilli(pickedUtc).atZone(ZoneOffset.UTC).toLocalDate()
                            val existingTime = Instant.ofEpochMilli(occurredAtEpochMs).atZone(zone).toLocalTime()
                            occurredAtEpochMs = pickedDate.atTime(existingTime).atZone(zone).toInstant().toEpochMilli()
                        }
                        showDatePicker = false
                    }
                ) { Text("OK", color = colors.accentPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        OutflowTopBar(
            title = if (editingTransaction != null) "Edit transaction" else "Add transaction",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OutflowDimens.ScreenHorizontal),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SegmentedPeriodSelector(
                options = listOf("Expense", "Income"),
                selectedIndex = if (direction == TransactionDirection.EXPENSE) 0 else 1,
                onSelect = { idx ->
                    direction = if (idx == 0) TransactionDirection.EXPENSE else TransactionDirection.INCOME
                }
            )

            // Amount display + live impact callout
            OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 0, isHero = true)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (direction == TransactionDirection.EXPENSE) "Amount spent" else "Amount received",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkMuted
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val isOverLimit = direction == TransactionDirection.EXPENSE && amountPaise > 0L &&
                        (balanceAfterPaise < 0L || (budgetAfterPaise != null && budgetAfterPaise < 0L))
                    PlasmaTypedAmountDisplay(
                        rawInput = amountInput,
                        isWarning = isOverLimit,
                        activeColor = if (direction == TransactionDirection.EXPENSE) colors.inkPrimary else colors.income,
                        mutedColor = colors.inkMuted,
                        style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ImpactPill(
                            label = "Balance after: ${IndianRupeeFormatter.formatPaise(balanceAfterPaise)}",
                            isWarning = balanceAfterPaise < 0L
                        )
                        if (budgetAfterPaise != null && amountPaise > 0L) {
                            ImpactPill(
                                label = if (budgetAfterPaise >= 0L) {
                                    "Budget left: ${IndianRupeeFormatter.formatPaise(budgetAfterPaise)}"
                                } else {
                                    "Over budget by ${IndianRupeeFormatter.formatPaise(-budgetAfterPaise)}"
                                },
                                isWarning = budgetAfterPaise < 0L
                            )
                        }
                    }
                }
            }

            AmountKeypad(
                modifier = Modifier.plasmaScreenReveal(order = 1),
                onDigit = { digit ->
                    val dotIdx = amountInput.indexOf('.')
                    if (dotIdx >= 0 && amountInput.length - dotIdx > 2) return@AmountKeypad
                    if (amountInput.length >= 10) return@AmountKeypad
                    amountInput = if (amountInput == "0") digit else amountInput + digit
                },
                onDecimal = {
                    if (!amountInput.contains('.')) {
                        amountInput = if (amountInput.isEmpty()) "0." else "$amountInput."
                    }
                },
                onBackspace = {
                    if (amountInput.isNotEmpty()) {
                        amountInput = amountInput.dropLast(1)
                    }
                }
            )

            // Merchant input
            OutlinedTextField(
                value = merchantName,
                onValueChange = { merchantName = it },
                label = { Text("Merchant or title") },
                placeholder = { Text(if (direction == TransactionDirection.EXPENSE) "e.g., Swiggy, Uber, Coffee" else "e.g., Salary, Refund") },
                singleLine = true,
                shape = RoundedCornerShape(OutflowDimens.InputRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentPrimary,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.inkPrimary,
                    unfocusedTextColor = colors.inkPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Category picker
            Text(
                text = "Category",
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filteredCategories, key = { it.id }) { category ->
                    val selected = category.id == selectedCategoryId
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) colors.accentSoft else colors.surface,
                        border = BorderStroke(1.dp, if (selected) colors.accentPrimary else colors.divider),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { selectedCategoryId = category.id }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CategoryIconBadge(
                                iconKey = category.iconKey,
                                colorHex = category.colorHex,
                                size = 30.dp
                            )
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.accentPrimary else colors.inkPrimary
                            )
                        }
                    }
                }
            }

            // Account picker
            if (accounts.isNotEmpty()) {
                Text(
                    text = "Account",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(accounts.filter { !it.isArchived }, key = { it.id }) { account ->
                        val selected = account.id == selectedAccountId
                        SelectableChip(
                            text = account.displayName,
                            selected = selected,
                            onClick = { selectedAccountId = account.id }
                        )
                    }
                }
            }

            // Payment method
            Text(
                text = "Payment method",
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(
                    listOf(
                        PaymentMethod.UPI,
                        PaymentMethod.CASH,
                        PaymentMethod.DEBIT_CARD,
                        PaymentMethod.CREDIT_CARD,
                        PaymentMethod.NET_BANKING,
                        PaymentMethod.WALLET
                    )
                ) { method ->
                    SelectableChip(
                        text = method.name.replace('_', ' '),
                        selected = method == selectedMethod,
                        onClick = { selectedMethod = method }
                    )
                }
            }

            // Date row
            OutflowCard(
                onClick = { showDatePicker = true },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = formattedDate,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.inkPrimary
                        )
                    }
                    Text(
                        text = "Change",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accentPrimary
                    )
                }
            }

            // Reflection selector (for expenses)
            if (direction == TransactionDirection.EXPENSE) {
                Text(
                    text = "How did this spend feel? (optional)",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ExpenseReflection.entries) { item ->
                        SelectableChip(
                            text = item.name.lowercase().replaceFirstChar { it.uppercase() },
                            selected = reflection == item,
                            onClick = { reflection = if (reflection == item) null else item }
                        )
                    }
                }
            }

            // Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                placeholder = { Text("Add a note...") },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(OutflowDimens.InputRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentPrimary,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.inkPrimary,
                    unfocusedTextColor = colors.inkPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))
        }

        val isSaveWarning = direction == TransactionDirection.EXPENSE && amountPaise > 0L &&
            (balanceAfterPaise < 0L || (budgetAfterPaise != null && budgetAfterPaise < 0L))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background)
                .padding(horizontal = OutflowDimens.ScreenHorizontal, vertical = 12.dp)
        ) {
            OutflowPrimaryButton(
                text = when {
                    editingTransaction != null -> "Update transaction"
                    isSaveWarning && balanceAfterPaise < 0L -> "Save anyway (exceeds balance)"
                    isSaveWarning -> "Save anyway (over budget)"
                    else -> "Save transaction"
                },
                leadingIcon = Icons.Rounded.Check,
                enabled = amountPaise > 0L,
                isWarning = isSaveWarning,
                onClick = {
                    val now = System.currentTimeMillis()
                    val catName = filteredCategories.firstOrNull { it.id == selectedCategoryId }?.name ?: "Expense"
                    val finalMerchant = merchantName.trim().ifBlank { catName }
                    val tx = Transaction(
                        id = editingTransaction?.id ?: UUID.randomUUID().toString(),
                        amountPaise = amountPaise,
                        direction = direction,
                        transactionType = editingTransaction?.transactionType ?: com.outflow.domain.model.TransactionType.STANDARD,
                        merchantName = finalMerchant,
                        normalizedMerchant = finalMerchant,
                        categoryId = selectedCategoryId,
                        accountId = selectedAccountId,
                        paymentMethod = selectedMethod,
                        occurredAtEpochMs = occurredAtEpochMs,
                        referenceNumber = editingTransaction?.referenceNumber,
                        reportedBalancePaise = editingTransaction?.reportedBalancePaise,
                        notes = notes.trim(),
                        verificationStatus = if (editingTransaction != null) {
                            VerificationStatus.USER_CORRECTED
                        } else {
                            VerificationStatus.VERIFIED
                        },
                        reflection = if (direction == TransactionDirection.EXPENSE) reflection else null,
                        linkedTransactionId = editingTransaction?.linkedTransactionId,
                        createdAtEpochMs = editingTransaction?.createdAtEpochMs ?: now,
                        updatedAtEpochMs = now,
                        userModified = true
                    )
                    onSave(tx)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ImpactPill(label: String, isWarning: Boolean) {
    val colors = OutflowTheme.colors
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (isWarning) colors.expenseSoft else colors.backgroundSecondary)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = if (isWarning) colors.expense else colors.inkSecondary
        )
    }
}

@Composable
private fun SelectableChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = OutflowTheme.colors
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) colors.accentPrimary else colors.surface,
        border = BorderStroke(1.dp, if (selected) colors.accentPrimary else colors.divider),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Color.White else colors.inkPrimary,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

private fun parseAmountInputToPaise(input: String): Long {
    val clean = input.trim()
    if (clean.isEmpty()) return 0L
    val parts = clean.split('.')
    val rupees = parts.getOrNull(0)?.toLongOrNull() ?: 0L
    val paiseStr = parts.getOrNull(1)?.take(2)?.padEnd(2, '0') ?: "00"
    val paise = paiseStr.toLongOrNull() ?: 0L
    return (rupees * 100L + paise).coerceAtLeast(0L)
}
