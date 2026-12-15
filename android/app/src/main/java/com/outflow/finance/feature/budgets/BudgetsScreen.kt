package com.outflow.finance.feature.budgets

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.Category
import com.outflow.finance.core.designsystem.CategoryIconBadge
import com.outflow.finance.core.designsystem.EmptyStateCard
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowPrimaryButton
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.parseHexColor
import com.outflow.finance.core.designsystem.plasmaHeroCardMotion
import com.outflow.finance.core.designsystem.plasmaStaggeredLayer

private data class BudgetSheetTarget(
    val isOverall: Boolean,
    val categoryId: String? = null,
    val existingBudgetId: String? = null,
    val initialLimitPaise: Long = 0L
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetsScreen(
    onOpenSafeToSpend: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BudgetsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    var sheetTarget by remember { mutableStateOf<BudgetSheetTarget?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        OutflowTopBar(
            title = "Budgets",
            actions = {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(listOf(colors.accentPrimary, colors.accentSecondary))
                        )
                        .clickable {
                            sheetTarget = BudgetSheetTarget(
                                isOverall = false,
                                categoryId = state.expenseCategories.firstOrNull()?.id
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add category budget",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = OutflowDimens.ScreenHorizontal,
                end = OutflowDimens.ScreenHorizontal,
                top = 4.dp,
                bottom = OutflowDimens.FloatingNavBottomClearance + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(OutflowDimens.SectionGap)
        ) {
            // Dark Hero Card ("Left this month")
            item(key = "hero") {
                val sts = state.safeToSpend
                val isOver = sts.overspentPaise > 0L
                val hasBudget = state.overallBudget != null
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .plasmaHeroCardMotion()
                        .clip(RoundedCornerShape(OutflowDimens.BalanceCardRadius))
                        .background(
                            Brush.linearGradient(listOf(colors.balanceCardStart, colors.balanceCardEnd))
                        )
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        colors.balanceCardGlow.copy(alpha = 0.38f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.90f, size.height * 0.95f),
                                    radius = size.width * 0.68f
                                ),
                                radius = size.width * 0.68f,
                                center = Offset(size.width * 0.90f, size.height * 0.95f)
                            )
                        }
                        .padding(22.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isOver) "Over budget this month" else "Left this month",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            IconButton(
                                onClick = {
                                    sheetTarget = BudgetSheetTarget(
                                        isOverall = true,
                                        existingBudgetId = state.overallBudget?.id,
                                        initialLimitPaise = state.overallBudget?.limitPaise ?: 25000_00L
                                    )
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit monthly budget",
                                    tint = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Text(
                            text = if (hasBudget) {
                                IndianRupeeFormatter.formatPaise(
                                    if (isOver) sts.overspentPaise else sts.remainingBudgetPaise.coerceAtLeast(0L),
                                    masked = state.privateMode
                                )
                            } else {
                                "Not set"
                            },
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isOver) Color(0xFFFF8A80) else Color.White
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        if (hasBudget) {
                            LinearProgressIndicator(
                                progress = { (sts.utilizationPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = if (isOver) colors.expense else colors.accentPrimary,
                                trackColor = Color.White.copy(alpha = 0.16f),
                                strokeCap = StrokeCap.Round
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (hasBudget) "${sts.utilizationPercent}% used" else "Tap edit to set limit",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(onClick = onOpenSafeToSpend)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Safe to spend",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.accentSecondary
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = colors.accentSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // By category header
            item(key = "cat_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .plasmaStaggeredLayer(0.95f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "By category",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.inkPrimary
                    )
                    Text(
                        text = state.periodLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkMuted
                    )
                }
            }

            if (state.categoryBudgets.isEmpty()) {
                item(key = "cat_empty") {
                    EmptyStateCard(
                        title = "No category budgets yet",
                        message = "Set monthly limits for Food, Transport, or Shopping to get notified before you overspend.",
                        actionLabel = "Add category budget",
                        onAction = {
                            sheetTarget = BudgetSheetTarget(
                                isOverall = false,
                                categoryId = state.expenseCategories.firstOrNull()?.id
                            )
                        }
                    )
                }
            } else {
                items(state.categoryBudgets, key = { it.budget.id }) { item ->
                    Box(modifier = Modifier.plasmaStaggeredLayer(1.30f)) {
                        CategoryBudgetCard(
                            item = item,
                            privateMode = state.privateMode,
                            onClick = {
                                sheetTarget = BudgetSheetTarget(
                                    isOverall = false,
                                    categoryId = item.category.id,
                                    existingBudgetId = item.budget.id,
                                    initialLimitPaise = item.budget.limitPaise
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    val activeTarget = sheetTarget
    if (activeTarget != null) {
        BudgetEditorSheet(
            target = activeTarget,
            categories = state.expenseCategories,
            onDismiss = { sheetTarget = null },
            onSave = { catId, limitPaise ->
                viewModel.saveBudget(
                    categoryId = if (activeTarget.isOverall) null else catId,
                    limitPaise = limitPaise,
                    existingBudgetId = activeTarget.existingBudgetId
                )
                sheetTarget = null
            },
            onDelete = activeTarget.existingBudgetId?.let { id ->
                {
                    viewModel.deleteBudget(id)
                    sheetTarget = null
                }
            }
        )
    }
}

@Composable
private fun CategoryBudgetCard(
    item: CategoryBudgetProgress,
    privateMode: Boolean,
    onClick: () -> Unit
) {
    val colors = OutflowTheme.colors
    val catColor = parseHexColor(item.category.colorHex, colors.accentPrimary)
    val barColor = if (item.isOverBudget) colors.expense else catColor

    OutflowCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(
                iconKey = item.category.iconKey,
                colorHex = item.category.colorHex,
                size = 42.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.category.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary
                )
                Text(
                    text = "${IndianRupeeFormatter.formatPaise(item.spentPaise, masked = privateMode)} of ${
                        IndianRupeeFormatter.formatPaise(item.budget.limitPaise, masked = privateMode)
                    }",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (item.isOverBudget) colors.expenseSoft else colors.backgroundSecondary)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${item.utilizationPercent}%",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (item.isOverBudget) colors.expense else colors.inkPrimary
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { (item.utilizationPercent / 100f).coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = barColor,
            trackColor = colors.backgroundSecondary,
            strokeCap = StrokeCap.Round
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BudgetEditorSheet(
    target: BudgetSheetTarget,
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (String?, Long) -> Unit,
    onDelete: (() -> Unit)?
) {
    val colors = OutflowTheme.colors
    var selectedCategoryId by remember(target) {
        mutableStateOf(target.categoryId ?: categories.firstOrNull()?.id)
    }
    var amountText by remember(target) {
        mutableStateOf(
            if (target.initialLimitPaise > 0L) (target.initialLimitPaise / 100L).toString() else ""
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (target.isOverall) "Monthly overall budget" else "Category budget",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.inkPrimary
            )

            if (!target.isOverall && categories.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories, key = { it.id }) { cat ->
                        val selected = cat.id == selectedCategoryId
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) colors.accentPrimary else colors.backgroundSecondary,
                            border = BorderStroke(1.dp, if (selected) colors.accentPrimary else colors.divider),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { selectedCategoryId = cat.id }
                        ) {
                            Text(
                                text = cat.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color.White else colors.inkPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it.filter { ch -> ch.isDigit() } },
                label = { Text("Monthly limit (₹)") },
                prefix = { Text("₹ ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(OutflowDimens.InputRadius),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentPrimary,
                    unfocusedBorderColor = colors.divider,
                    focusedTextColor = colors.inkPrimary,
                    unfocusedTextColor = colors.inkPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            val limitPaise = (amountText.toLongOrNull() ?: 0L) * 100L
            OutflowPrimaryButton(
                text = "Save budget",
                enabled = limitPaise > 0L,
                onClick = { onSave(selectedCategoryId, limitPaise) },
                modifier = Modifier.fillMaxWidth()
            )

            if (onDelete != null) {
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Remove budget", color = colors.expense)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
