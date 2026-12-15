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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.finance.core.designsystem.EmptyStateCard
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.TransactionRowItem
import com.outflow.finance.core.designsystem.plasmaHeroCardMotion
import com.outflow.finance.core.designsystem.plasmaStaggeredLayer
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    onAddExpense: () -> Unit,
    onOpenTransactionDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    initialCategoryId: String? = null,
    viewModel: TransactionsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val timeFmt = remember { DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH) }

    LaunchedEffect(initialCategoryId) {
        if (initialCategoryId != null) {
            viewModel.onSelectCategory(initialCategoryId)
        }
    }

    fun handleDelete(tx: Transaction) {
        viewModel.deleteTransaction(tx)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Deleted ${tx.merchantName}",
                actionLabel = "Undo",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreTransaction(tx)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = OutflowDimens.FloatingNavBottomClearance)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            OutflowTopBar(
                title = "Transactions",
                onBack = onBack,
                actions = {
                    Box(
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(listOf(colors.accentPrimary, colors.accentSecondary))
                            )
                            .clickable(onClick = onAddExpense),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add transaction",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            )

            // Search bar
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = { Text("Search merchant, category, notes...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colors.inkMuted
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = colors.inkMuted
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(OutflowDimens.InputRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surface,
                    unfocusedContainerColor = colors.surface,
                    focusedBorderColor = colors.accentPrimary,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.inkPrimary,
                    unfocusedTextColor = colors.inkPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = OutflowDimens.ScreenHorizontal)
                    .plasmaHeroCardMotion()
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Category filter chips
            LazyRow(
                modifier = Modifier.plasmaStaggeredLayer(0.95f),
                contentPadding = PaddingValues(horizontal = OutflowDimens.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.filterChips, key = { it.categoryId ?: "all" }) { chip ->
                    val selected = chip.categoryId == state.selectedCategoryId
                    val totalText = IndianRupeeFormatter.formatPaise(
                        chip.totalPaise,
                        showPaiseIfNonZero = false,
                        masked = state.privateMode
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) colors.accentPrimary else colors.surface,
                        border = BorderStroke(1.dp, if (selected) colors.accentPrimary else colors.divider),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { viewModel.onSelectCategory(chip.categoryId) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = chip.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else colors.inkPrimary
                            )
                            Text(
                                text = totalText,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White.copy(alpha = 0.85f) else colors.inkMuted
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Date-grouped transaction list
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .plasmaStaggeredLayer(1.40f),
                contentPadding = PaddingValues(
                    start = OutflowDimens.ScreenHorizontal,
                    end = OutflowDimens.ScreenHorizontal,
                    top = 4.dp,
                    bottom = OutflowDimens.FloatingNavBottomClearance + 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (state.groupedTransactions.isEmpty()) {
                    item(key = "empty") {
                        EmptyStateCard(
                            title = if (state.searchQuery.isNotBlank()) "No matching transactions" else "No transactions yet",
                            message = if (state.searchQuery.isNotBlank()) {
                                "Try a different merchant name or clear your category filter."
                            } else {
                                "Tap + to record an expense or income."
                            },
                            actionLabel = if (state.searchQuery.isBlank()) "Add expense" else null,
                            onAction = if (state.searchQuery.isBlank()) onAddExpense else null
                        )
                    }
                } else {
                    items(state.groupedTransactions, key = { it.date.toString() }) { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = group.headerLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.inkSecondary,
                                modifier = Modifier.padding(start = 4.dp)
                            )

                            OutflowCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                                group.transactions.forEachIndexed { index, tx ->
                                    key(tx.id) {
                                        var armedForDelete by remember { mutableStateOf(false) }
                                        val dismissState = rememberSwipeToDismissBoxState(
                                            confirmValueChange = { value ->
                                                if (value == SwipeToDismissBoxValue.EndToStart) {
                                                    armedForDelete = true
                                                    true
                                                } else {
                                                    false
                                                }
                                            },
                                            positionalThreshold = { totalDistance -> totalDistance * 0.40f }
                                        )

                                        // Ensure a newly entered or Undo-restored row always starts settled without re-deleting
                                        LaunchedEffect(Unit) {
                                            if (!armedForDelete && dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
                                                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
                                            }
                                        }

                                        // Trigger delete only after a user-initiated swipe finishes settling at EndToStart
                                        LaunchedEffect(dismissState.currentValue, armedForDelete) {
                                            if (armedForDelete && dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
                                                armedForDelete = false
                                                handleDelete(tx)
                                            }
                                        }

                                        val category = state.categoriesById[tx.categoryId]
                                        val isExpense = tx.direction == TransactionDirection.EXPENSE
                                        val timeStr = Instant.ofEpochMilli(tx.occurredAtEpochMs)
                                            .atZone(ZoneId.systemDefault())
                                            .format(timeFmt)
                                        val amountStr = if (state.privateMode) {
                                            IndianRupeeFormatter.MASKED_DISPLAY
                                        } else {
                                            val base = IndianRupeeFormatter.formatPaise(tx.amountPaise)
                                            if (isExpense) "-$base" else "+$base"
                                        }

                                        SwipeToDismissBox(
                                            state = dismissState,
                                            enableDismissFromStartToEnd = false,
                                            backgroundContent = {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(colors.expenseSoft)
                                                        .padding(horizontal = 16.dp),
                                                    contentAlignment = Alignment.CenterEnd
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DeleteOutline,
                                                        contentDescription = "Delete",
                                                        tint = colors.expense
                                                    )
                                                }
                                            }
                                        ) {
                                            Box(modifier = Modifier.background(colors.surface)) {
                                                TransactionRowItem(
                                                    merchantName = tx.merchantName,
                                                    subtitle = "${category?.name ?: "Others"} · $timeStr",
                                                    amountFormatted = amountStr,
                                                    isExpense = isExpense,
                                                    categoryIconKey = category?.iconKey ?: "category",
                                                    categoryColorHex = category?.colorHex ?: "#FF710D",
                                                    onClick = { onOpenTransactionDetail(tx.id) }
                                                )
                                            }
                                        }

                                        if (index < group.transactions.lastIndex) {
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
            }
        }
    }
}
