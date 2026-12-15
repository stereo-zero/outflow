package com.outflow.finance.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.Category
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.DuplicateCandidate
import com.outflow.domain.model.MerchantRule
import com.outflow.domain.model.Transaction
import com.outflow.finance.core.designsystem.EmptyStateCard
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.SegmentedPeriodSelector
import com.outflow.finance.core.designsystem.plasmaScreenReveal
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.data.repository.CategoryRepository
import com.outflow.finance.data.repository.DuplicateReviewRepository
import com.outflow.finance.data.repository.MerchantRuleRepository
import com.outflow.finance.data.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class ReviewItemUi(
    val candidate: DuplicateCandidate,
    val primary: Transaction?,
    val secondary: Transaction?
)

data class ReviewQueueUiState(
    val pendingReviews: List<ReviewItemUi> = emptyList(),
    val merchantRules: List<MerchantRule> = emptyList(),
    val categories: List<Category> = emptyList(),
    val privateMode: Boolean = false
)

@HiltViewModel
class ReviewQueueViewModel @Inject constructor(
    private val duplicateReviewRepository: DuplicateReviewRepository,
    private val transactionRepository: TransactionRepository,
    private val merchantRuleRepository: MerchantRuleRepository,
    private val categoryRepository: CategoryRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    val uiState: StateFlow<ReviewQueueUiState> = combine(
        duplicateReviewRepository.observeUnresolved(),
        transactionRepository.observeAll(),
        merchantRuleRepository.observeAll(),
        categoryRepository.observeActive(),
        preferencesRepository.preferences
    ) { candidates, txs, rules, cats, prefs ->
        val txById = txs.associateBy { it.id }
        ReviewQueueUiState(
            pendingReviews = candidates.map { c ->
                ReviewItemUi(
                    candidate = c,
                    primary = txById[c.primaryTransactionId],
                    secondary = txById[c.candidateTransactionId]
                )
            },
            merchantRules = rules,
            categories = cats,
            privateMode = prefs.privateMode
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReviewQueueUiState())

    fun merge(item: ReviewItemUi) {
        viewModelScope.launch { duplicateReviewRepository.mergeDuplicate(item.candidate.id) }
    }

    fun keepBoth(item: ReviewItemUi) {
        viewModelScope.launch { duplicateReviewRepository.keepBoth(item.candidate.id) }
    }

    fun undoAction(item: ReviewItemUi) {
        viewModelScope.launch {
            item.secondary?.let { transactionRepository.upsert(it) }
            duplicateReviewRepository.upsert(item.candidate.copy(resolved = false))
        }
    }

    fun addRule(pattern: String, normalized: String, categoryId: String) {
        viewModelScope.launch {
            merchantRuleRepository.upsert(
                MerchantRule(
                    id = "rule_${UUID.randomUUID().toString().take(8)}",
                    merchantPattern = pattern.trim(),
                    normalizedMerchant = normalized.trim(),
                    categoryId = categoryId,
                    priority = 10,
                    createdAtEpochMs = clockProvider.nowMillis()
                )
            )
        }
    }

    fun deleteRule(ruleId: String) {
        viewModelScope.launch { merchantRuleRepository.deleteById(ruleId) }
    }
}

@Composable
fun ReviewQueueScreen(
    onBack: () -> Unit,
    viewModel: ReviewQueueViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) }
    var showAddRule by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            OutflowTopBar(
                title = "Review & Rules",
                onBack = onBack,
                actions = {
                    if (selectedTab == 1) {
                        IconButton(onClick = { showAddRule = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add rule", tint = colors.accentPrimary)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            SegmentedPeriodSelector(
                options = listOf("Review (${state.pendingReviews.size})", "Merchant Rules (${state.merchantRules.size})"),
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(horizontal = OutflowDimens.ScreenHorizontal, vertical = 8.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .plasmaScreenReveal(order = 0, isHero = true),
                contentPadding = PaddingValues(
                    start = OutflowDimens.ScreenHorizontal,
                    end = OutflowDimens.ScreenHorizontal,
                    top = 8.dp,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (selectedTab == 0) {
                    if (state.pendingReviews.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "All caught up",
                                message = "No uncertain duplicates or transactions need your review.",
                                icon = Icons.Rounded.CheckCircle
                            )
                        }
                    } else {
                        items(state.pendingReviews, key = { it.candidate.id }) { item ->
                            ReviewCandidateCard(
                                item = item,
                                privateMode = state.privateMode,
                                onMerge = {
                                    viewModel.merge(item)
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = "Merged duplicate transaction",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            viewModel.undoAction(item)
                                        }
                                    }
                                },
                                onKeepBoth = {
                                    viewModel.keepBoth(item)
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = "Kept both transactions",
                                            actionLabel = "Undo",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            viewModel.undoAction(item)
                                        }
                                    }
                                }
                            )
                        }
                    }
                } else {
                    if (state.merchantRules.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No custom merchant rules",
                                message = "Create rules to automatically rename merchants and assign your preferred category.",
                                actionLabel = "Add rule",
                                onAction = { showAddRule = true }
                            )
                        }
                    } else {
                        val catMap = state.categories.associateBy { it.id }
                        items(state.merchantRules, key = { it.id }) { rule ->
                            OutflowCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${rule.merchantPattern} → ${rule.normalizedMerchant}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.inkPrimary
                                        )
                                        Text(
                                            text = "Category: ${catMap[rule.categoryId]?.name ?: rule.categoryId}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.inkSecondary
                                        )
                                    }
                                    IconButton(onClick = { viewModel.deleteRule(rule.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete rule", tint = colors.inkMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRule) {
        AddMerchantRuleDialog(
            categories = state.categories,
            onDismiss = { showAddRule = false },
            onSave = { pattern, normalized, catId ->
                viewModel.addRule(pattern, normalized, catId)
                showAddRule = false
            }
        )
    }
}

@Composable
private fun ReviewCandidateCard(
    item: ReviewItemUi,
    privateMode: Boolean,
    onMerge: () -> Unit,
    onKeepBoth: () -> Unit
) {
    val colors = OutflowTheme.colors
    OutflowCard {
        Text(
            text = "Possible Duplicate (${(item.candidate.confidenceScore * 100).toInt()}%)",
            style = MaterialTheme.typography.labelLarge,
            color = colors.warning
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(item.candidate.reason, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
        Spacer(modifier = Modifier.height(10.dp))

        item.primary?.let { tx ->
            Text(
                text = "Primary: ${tx.merchantName} • ${IndianRupeeFormatter.formatPaise(tx.amountPaise, masked = privateMode)}",
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = colors.inkPrimary
            )
        }
        item.secondary?.let { tx ->
            Text(
                text = "Candidate: ${tx.merchantName} • ${IndianRupeeFormatter.formatPaise(tx.amountPaise, masked = privateMode)}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onMerge) { Text("Merge") }
            TextButton(onClick = onKeepBoth) { Text("Keep Both") }
            TextButton(onClick = onKeepBoth) { Text("Ignore", color = colors.inkMuted) }
        }
    }
}

@Composable
private fun AddMerchantRuleDialog(
    categories: List<Category>,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var pattern by remember { mutableStateOf("") }
    var normalized by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf(categories.firstOrNull()?.id ?: "cat_others") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Merchant Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text("Match text (e.g. SWIGGY)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = normalized,
                    onValueChange = { normalized = it },
                    label = { Text("Display name (e.g. Swiggy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.labelMedium)
                LazyColumn(modifier = Modifier.height(140.dp)) {
                    items(categories) { cat ->
                        TextButton(
                            onClick = { selectedCategoryId = cat.id },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (cat.id == selectedCategoryId) "✓ ${cat.name}" else cat.name,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (pattern.isNotBlank() && normalized.isNotBlank()) {
                    onSave(pattern, normalized, selectedCategoryId)
                }
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
