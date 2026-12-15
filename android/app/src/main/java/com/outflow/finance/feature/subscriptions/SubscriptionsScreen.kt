package com.outflow.finance.feature.subscriptions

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.outflow.domain.intelligence.SubscriptionDetector
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.ConfirmationStatus
import com.outflow.domain.model.Subscription
import com.outflow.domain.model.SubscriptionFrequency
import com.outflow.finance.core.designsystem.EmptyStateCard
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.plasmaScreenReveal
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.data.repository.SubscriptionRepository
import com.outflow.finance.data.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToLong

data class SubscriptionsUiState(
    val subscriptions: List<Subscription> = emptyList(),
    val monthlyCostPaise: Long = 0L,
    val annualCostPaise: Long = 0L,
    val privateMode: Boolean = false
)

@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val subscriptionRepository: SubscriptionRepository,
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    val uiState: StateFlow<SubscriptionsUiState> = combine(
        subscriptionRepository.observeAll(),
        preferencesRepository.preferences
    ) { subs, prefs ->
        val active = subs.filter { it.isActive && it.confirmationStatus != ConfirmationStatus.IGNORED }
        val monthly = active.sumOf { monthlyEquivalentPaise(it) }
        SubscriptionsUiState(
            subscriptions = subs,
            monthlyCostPaise = monthly,
            annualCostPaise = monthly * 12L,
            privateMode = prefs.privateMode
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SubscriptionsUiState())

    fun scanForRecurring() {
        viewModelScope.launch {
            val existingIds = subscriptionRepository.getAll().associateBy { it.id }
            val detected = SubscriptionDetector.detect(transactionRepository.getAll())
            for (sub in detected) {
                if (sub.id !in existingIds) {
                    subscriptionRepository.upsert(sub)
                }
            }
        }
    }

    fun confirm(sub: Subscription) {
        viewModelScope.launch {
            subscriptionRepository.upsert(sub.copy(confirmationStatus = ConfirmationStatus.CONFIRMED, isActive = true))
        }
    }

    fun ignore(sub: Subscription) {
        viewModelScope.launch {
            subscriptionRepository.upsert(sub.copy(confirmationStatus = ConfirmationStatus.IGNORED, isActive = false))
        }
    }

    fun delete(sub: Subscription) {
        viewModelScope.launch {
            subscriptionRepository.deleteById(sub.id)
        }
    }

    fun saveSubscription(existing: Subscription?, merchant: String, amountRupees: Double, frequency: SubscriptionFrequency) {
        val now = clockProvider.nowMillis()
        val amountPaise = (amountRupees * 100.0).roundToLong().coerceAtLeast(0L)
        val stepDays = when (frequency) {
            SubscriptionFrequency.WEEKLY -> 7L
            SubscriptionFrequency.MONTHLY -> 30L
            SubscriptionFrequency.QUARTERLY -> 90L
            SubscriptionFrequency.YEARLY -> 365L
        }
        val sub = existing?.copy(
            merchantName = merchant.trim(),
            amountPaise = amountPaise,
            frequency = frequency,
            confirmationStatus = ConfirmationStatus.CONFIRMED,
            isActive = true
        ) ?: Subscription(
            id = "sub_${UUID.randomUUID().toString().take(8)}",
            merchantName = merchant.trim(),
            amountPaise = amountPaise,
            frequency = frequency,
            lastPaymentAtEpochMs = now,
            nextExpectedPaymentAtEpochMs = now + stepDays * 24L * 60L * 60L * 1000L,
            confirmationStatus = ConfirmationStatus.CONFIRMED,
            isActive = true
        )
        viewModelScope.launch { subscriptionRepository.upsert(sub) }
    }

    private fun monthlyEquivalentPaise(sub: Subscription): Long = when (sub.frequency) {
        SubscriptionFrequency.WEEKLY -> sub.amountPaise * 4L
        SubscriptionFrequency.MONTHLY -> sub.amountPaise
        SubscriptionFrequency.QUARTERLY -> sub.amountPaise / 3L
        SubscriptionFrequency.YEARLY -> sub.amountPaise / 12L
    }
}

@Composable
fun SubscriptionsScreen(
    onBack: () -> Unit,
    viewModel: SubscriptionsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    var editingSub by remember { mutableStateOf<Subscription?>(null) }
    var deletingSub by remember { mutableStateOf<Subscription?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        OutflowTopBar(
            title = "Subscriptions",
            onBack = onBack,
            actions = {
                IconButton(onClick = viewModel::scanForRecurring) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Detect recurring", tint = colors.inkPrimary)
                }
                IconButton(onClick = {
                    editingSub = null
                    showEditor = true
                }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add subscription", tint = colors.accentPrimary)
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Monthly Recurring", style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = IndianRupeeFormatter.formatPaise(state.monthlyCostPaise, masked = state.privateMode),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.inkPrimary
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Estimated Yearly", style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = IndianRupeeFormatter.formatPaise(state.annualCostPaise, masked = state.privateMode),
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.accentPrimary
                            )
                        }
                    }
                }
            }

            if (state.subscriptions.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No recurring payments yet",
                        message = "Tap refresh to scan your transaction history for subscriptions, or add one manually.",
                        actionLabel = "Add subscription",
                        onAction = { showEditor = true },
                        icon = Icons.Rounded.Autorenew
                    )
                }
            } else {
                items(state.subscriptions, key = { it.id }) { sub ->
                    SubscriptionCard(
                        sub = sub,
                        privateMode = state.privateMode,
                        onConfirm = { viewModel.confirm(sub) },
                        onIgnore = { viewModel.ignore(sub) },
                        onEdit = {
                            editingSub = sub
                            showEditor = true
                        },
                        onDelete = { deletingSub = sub }
                    )
                }
            }
        }
    }

    if (showEditor) {
        SubscriptionEditorDialog(
            existing = editingSub,
            onDismiss = { showEditor = false },
            onSave = { merchant, amount, freq ->
                viewModel.saveSubscription(editingSub, merchant, amount, freq)
                showEditor = false
            }
        )
    }

    deletingSub?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingSub = null },
            title = { Text("Delete subscription?") },
            text = { Text("Remove \"${target.merchantName}\" from your tracked subscriptions? Your past transactions won't be affected.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(target)
                    deletingSub = null
                }) {
                    Text("Delete", color = colors.expense, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSub = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SubscriptionCard(
    sub: Subscription,
    privateMode: Boolean,
    onConfirm: () -> Unit,
    onIgnore: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = OutflowTheme.colors
    val nextDate = remember(sub.nextExpectedPaymentAtEpochMs) {
        Instant.ofEpochMilli(sub.nextExpectedPaymentAtEpochMs)
            .atZone(java.time.ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy"))
    }
    val (statusLabel, statusBg, statusTint) = when (sub.confirmationStatus) {
        ConfirmationStatus.CONFIRMED -> Triple("Confirmed", colors.incomeSoft, colors.income)
        ConfirmationStatus.DETECTED -> Triple("Detected", colors.warningSoft, colors.warning)
        ConfirmationStatus.IGNORED -> Triple("Ignored", colors.backgroundSecondary, colors.inkMuted)
    }

    OutflowCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(sub.merchantName, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(statusBg)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(statusLabel, style = MaterialTheme.typography.labelSmall, color = statusTint)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${sub.frequency.name.lowercase().replaceFirstChar { it.uppercase() }} • Next: $nextDate",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary
                )
            }
            Text(
                text = IndianRupeeFormatter.formatPaise(sub.amountPaise, masked = privateMode),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.inkPrimary
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (sub.confirmationStatus != ConfirmationStatus.CONFIRMED) {
                TextButton(onClick = onConfirm) { Text("Confirm") }
            }
            TextButton(onClick = onEdit) { Text("Edit") }
            if (sub.confirmationStatus != ConfirmationStatus.IGNORED) {
                TextButton(onClick = onIgnore) { Text("Ignore", color = colors.inkSecondary) }
            }
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onDelete) {
                Text("Delete", color = colors.expense)
            }
        }
    }
}

@Composable
private fun SubscriptionEditorDialog(
    existing: Subscription?,
    onDismiss: () -> Unit,
    onSave: (String, Double, SubscriptionFrequency) -> Unit
) {
    var merchant by remember { mutableStateOf(existing?.merchantName ?: "") }
    var amount by remember { mutableStateOf(existing?.let { (it.amountPaise / 100.0).toString() } ?: "") }
    var freq by remember { mutableStateOf(existing?.frequency ?: SubscriptionFrequency.MONTHLY) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Subscription" else "Edit Subscription") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Service / Merchant") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubscriptionFrequency.entries.take(2).forEach { option ->
                        FilterChip(
                            selected = freq == option,
                            onClick = { freq = option },
                            label = { Text(option.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubscriptionFrequency.entries.drop(2).forEach { option ->
                        FilterChip(
                            selected = freq == option,
                            onClick = { freq = option },
                            label = { Text(option.name.lowercase().replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = amount.toDoubleOrNull()
                if (merchant.isNotBlank() && parsed != null && parsed > 0.0) {
                    onSave(merchant, parsed, freq)
                }
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
