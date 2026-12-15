package com.outflow.finance.feature.goals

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.SavingsGoal
import com.outflow.finance.core.designsystem.EmptyStateCard
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.plasmaScreenReveal
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.data.repository.SavingsGoalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToLong

data class GoalUiItem(
    val goal: SavingsGoal,
    val progressFraction: Float,
    val progressPercent: Int,
    val suggestedMonthlyPaise: Long?
)

data class SavingsGoalsUiState(
    val goals: List<GoalUiItem> = emptyList(),
    val totalAllocatedPaise: Long = 0L,
    val totalTargetPaise: Long = 0L,
    val privateMode: Boolean = false
)

@HiltViewModel
class SavingsGoalsViewModel @Inject constructor(
    private val savingsGoalRepository: SavingsGoalRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    val uiState: StateFlow<SavingsGoalsUiState> = combine(
        savingsGoalRepository.observeAll(),
        preferencesRepository.preferences
    ) { goals, prefs ->
        val today = clockProvider.today()
        val items = goals.map { goal ->
            val pct = if (goal.targetPaise > 0L) {
                ((goal.allocatedPaise * 100L) / goal.targetPaise).toInt().coerceIn(0, 100)
            } else {
                0
            }
            val remaining = (goal.targetPaise - goal.allocatedPaise).coerceAtLeast(0L)
            val suggestedMonthly = goal.targetDateIso?.let { iso ->
                runCatching { LocalDate.parse(iso) }.getOrNull()?.let { targetDate ->
                    val months = ChronoUnit.MONTHS.between(today, targetDate).coerceAtLeast(1L)
                    if (remaining > 0L) (remaining + months - 1L) / months else 0L
                }
            }
            GoalUiItem(
                goal = goal,
                progressFraction = (pct / 100f).coerceIn(0f, 1f),
                progressPercent = pct,
                suggestedMonthlyPaise = suggestedMonthly
            )
        }
        SavingsGoalsUiState(
            goals = items,
            totalAllocatedPaise = goals.sumOf { it.allocatedPaise },
            totalTargetPaise = goals.sumOf { it.targetPaise },
            privateMode = prefs.privateMode
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SavingsGoalsUiState())

    fun addGoal(name: String, targetRupees: Double, targetDateIso: String?) {
        val targetPaise = (targetRupees * 100.0).roundToLong().coerceAtLeast(100L)
        viewModelScope.launch {
            savingsGoalRepository.upsert(
                SavingsGoal(
                    id = "goal_${UUID.randomUUID().toString().take(8)}",
                    name = name.trim(),
                    targetPaise = targetPaise,
                    allocatedPaise = 0L,
                    targetDateIso = targetDateIso?.takeIf { it.isNotBlank() }
                )
            )
        }
    }

    /**
     * Allocates funds to a savings goal via GoalContributionEntity without creating
     * a duplicate expense transaction.
     */
    fun allocateFunds(goalId: String, amountRupees: Double, note: String) {
        val paise = (amountRupees * 100.0).roundToLong()
        if (paise <= 0L) return
        viewModelScope.launch {
            savingsGoalRepository.allocateFunds(
                goalId = goalId,
                amountPaise = paise,
                contributedAtEpochMs = clockProvider.nowMillis(),
                note = note.trim()
            )
        }
    }
}

@Composable
fun SavingsGoalsScreen(
    onBack: () -> Unit,
    viewModel: SavingsGoalsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    var showAddGoal by remember { mutableStateOf(false) }
    var allocateTarget by remember { mutableStateOf<SavingsGoal?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        OutflowTopBar(
            title = "Savings Goals",
            onBack = onBack,
            actions = {
                IconButton(onClick = { showAddGoal = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add savings goal", tint = colors.accentPrimary)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = OutflowDimens.ScreenHorizontal,
                end = OutflowDimens.ScreenHorizontal,
                top = 8.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 0, isHero = true)) {
                    Text("Total Allocated", style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = IndianRupeeFormatter.formatPaise(state.totalAllocatedPaise, masked = state.privateMode),
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.inkPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Goal allocations track savings without creating duplicate expense transactions.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkMuted
                    )
                }
            }

            if (state.goals.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No savings goals yet",
                        message = "Create a goal like Emergency Fund or Travel and allocate savings at your own pace.",
                        actionLabel = "Create goal",
                        onAction = { showAddGoal = true },
                        icon = Icons.Rounded.Savings
                    )
                }
            } else {
                items(state.goals, key = { it.goal.id }) { item ->
                    androidx.compose.foundation.layout.Box(modifier = Modifier.plasmaScreenReveal(order = 1)) {
                        GoalCard(
                            item = item,
                            privateMode = state.privateMode,
                            onAllocate = { allocateTarget = item.goal }
                        )
                    }
                }
            }
        }
    }

    if (showAddGoal) {
        AddGoalDialog(
            onDismiss = { showAddGoal = false },
            onSave = { name, target, dateIso ->
                viewModel.addGoal(name, target, dateIso)
                showAddGoal = false
            }
        )
    }

    allocateTarget?.let { goal ->
        AllocateFundsDialog(
            goalName = goal.name,
            onDismiss = { allocateTarget = null },
            onConfirm = { amount, note ->
                viewModel.allocateFunds(goal.id, amount, note)
                allocateTarget = null
            }
        )
    }
}

@Composable
private fun GoalCard(
    item: GoalUiItem,
    privateMode: Boolean,
    onAllocate: () -> Unit
) {
    val colors = OutflowTheme.colors
    val goal = item.goal
    OutflowCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(goal.name, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
            Text(
                text = "${item.progressPercent}%",
                style = MaterialTheme.typography.labelLarge,
                color = colors.accentPrimary
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { item.progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = colors.accentPrimary,
            trackColor = colors.backgroundSecondary
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "${IndianRupeeFormatter.formatPaise(goal.allocatedPaise, masked = privateMode)} of ${IndianRupeeFormatter.formatPaise(goal.targetPaise, masked = privateMode)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.inkPrimary
                )
                item.suggestedMonthlyPaise?.let { suggested ->
                    Text(
                        text = "Suggested: ${IndianRupeeFormatter.formatPaise(suggested, masked = privateMode)}/month",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary
                    )
                }
            }
            TextButton(onClick = onAllocate) {
                Text("Allocate")
            }
        }
    }
}

@Composable
private fun AddGoalDialog(
    onDismiss: () -> Unit,
    onSave: (String, Double, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Savings Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Goal Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("Target Amount (₹)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it },
                    label = { Text("Target Date YYYY-MM-DD (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = target.toDoubleOrNull()
                if (name.isNotBlank() && parsed != null && parsed > 0.0) {
                    onSave(name, parsed, dateIso)
                }
            }) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AllocateFundsDialog(
    goalName: String,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Allocate to $goalName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = amount.toDoubleOrNull()
                if (parsed != null && parsed > 0.0) {
                    onConfirm(parsed, note)
                }
            }) { Text("Allocate") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
