package com.outflow.finance.feature.accounts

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.outflow.domain.model.Account
import com.outflow.domain.model.AccountType
import com.outflow.domain.model.BalanceSource
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionStatus
import com.outflow.finance.core.designsystem.BalanceHeroCard
import com.outflow.finance.core.designsystem.CategoryIconBadge
import com.outflow.finance.core.designsystem.EmptyStateCard
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowPrimaryButton
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.data.repository.AccountRepository
import com.outflow.finance.data.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToLong

data class AccountUiItem(
    val account: Account,
    val effectiveBalancePaise: Long,
    val balanceSource: BalanceSource
)

data class AccountsUiState(
    val items: List<AccountUiItem> = emptyList(),
    val consolidatedBalancePaise: Long = 0L,
    val privateMode: Boolean = false
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : ViewModel() {

    val uiState: StateFlow<AccountsUiState> = combine(
        accountRepository.observeActive(),
        transactionRepository.observeAll(),
        preferencesRepository.preferences
    ) { accounts, transactions, prefs ->
        val txByAccount = transactions
            .filter { it.transactionStatus != TransactionStatus.FAILED }
            .groupBy { it.accountId }

        val items = accounts.map { acc ->
            val txs = txByAccount[acc.id].orEmpty()
            val calculated = computeCalculatedBalance(acc, txs)
            val useReported = acc.reportedBalancePaise != null &&
                (acc.reportedBalanceAtEpochMs ?: 0L) >= acc.openingBalanceAtEpochMs
            AccountUiItem(
                account = acc,
                effectiveBalancePaise = if (useReported) acc.reportedBalancePaise!! else calculated,
                balanceSource = if (useReported) BalanceSource.REPORTED else BalanceSource.CALCULATED
            )
        }

        val consolidated = items
            .filter { it.account.includedInTotals }
            .sumOf { it.effectiveBalancePaise }

        AccountsUiState(
            items = items,
            consolidatedBalancePaise = consolidated,
            privateMode = prefs.privateMode
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccountsUiState())

    private fun computeCalculatedBalance(account: Account, txs: List<Transaction>): Long {
        var balance = account.openingBalancePaise
        for (tx in txs) {
            if (tx.occurredAtEpochMs < account.openingBalanceAtEpochMs) continue
            balance += if (tx.direction == TransactionDirection.INCOME) tx.amountPaise else -tx.amountPaise
        }
        return balance
    }

    fun togglePrivateMode() {
        viewModelScope.launch { preferencesRepository.togglePrivateMode() }
    }

    fun toggleIncludedInTotals(account: Account) {
        viewModelScope.launch {
            accountRepository.upsert(account.copy(includedInTotals = !account.includedInTotals))
        }
    }

    fun saveAccount(
        existing: Account?,
        displayName: String,
        bankName: String,
        maskedNumber: String,
        type: AccountType,
        openingRupees: Double
    ) {
        val now = clockProvider.nowMillis()
        val openingPaise = (openingRupees * 100.0).roundToLong()
        val account = existing?.copy(
            displayName = displayName.trim(),
            bankName = bankName.trim(),
            maskedAccountNumber = maskedNumber.trim(),
            accountType = type,
            openingBalancePaise = openingPaise
        ) ?: Account(
            id = "acc_${UUID.randomUUID().toString().take(8)}",
            displayName = displayName.trim(),
            bankName = bankName.trim(),
            maskedAccountNumber = maskedNumber.trim(),
            accountType = type,
            openingBalancePaise = openingPaise,
            openingBalanceAtEpochMs = now,
            colorHex = when (type) {
                AccountType.CASH -> "#11844E"
                AccountType.CREDIT_CARD -> "#9560F7"
                AccountType.WALLET -> "#3085F5"
                else -> "#FF710D"
            },
            iconKey = if (type == AccountType.CASH) "payments" else "account_balance"
        )
        viewModelScope.launch { accountRepository.upsert(account) }
    }

    fun reconcileBalance(account: Account, reconciledRupees: Double) {
        val paise = (reconciledRupees * 100.0).roundToLong()
        viewModelScope.launch {
            accountRepository.updateReportedBalance(
                accountId = account.id,
                balancePaise = paise,
                timestampMs = clockProvider.nowMillis(),
                balanceSource = BalanceSource.REPORTED
            )
        }
    }
}

@Composable
fun AccountsScreen(
    onBack: () -> Unit,
    viewModel: AccountsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors

    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var reconcilingAccount by remember { mutableStateOf<AccountUiItem?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        OutflowTopBar(
            title = "Accounts",
            onBack = onBack,
            actions = {
                IconButton(onClick = {
                    editingAccount = null
                    showAddDialog = true
                }) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add account",
                        tint = colors.accentPrimary
                    )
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
                BalanceHeroCard(
                    totalBalanceFormatted = IndianRupeeFormatter.formatPaise(state.consolidatedBalancePaise),
                    subtitle = "${state.items.count { it.account.includedInTotals }} of ${state.items.size} accounts included in total",
                    privateMode = state.privateMode,
                    onTogglePrivateMode = viewModel::togglePrivateMode
                )
            }

            if (state.items.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No accounts yet",
                        message = "Add your bank accounts, wallets, cash, or credit cards to track consolidated balances.",
                        actionLabel = "Add account",
                        onAction = { showAddDialog = true },
                        icon = Icons.Rounded.AccountBalance
                    )
                }
            } else {
                items(state.items, key = { it.account.id }) { item ->
                    AccountCard(
                        item = item,
                        privateMode = state.privateMode,
                        onToggleInclude = { viewModel.toggleIncludedInTotals(item.account) },
                        onEdit = {
                            editingAccount = item.account
                            showAddDialog = true
                        },
                        onReconcile = { reconcilingAccount = item }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AccountEditorDialog(
            existing = editingAccount,
            onDismiss = { showAddDialog = false },
            onSave = { name, bank, masked, type, opening ->
                viewModel.saveAccount(editingAccount, name, bank, masked, type, opening)
                showAddDialog = false
            }
        )
    }

    reconcilingAccount?.let { target ->
        ReconcileBalanceDialog(
            accountName = target.account.displayName,
            currentPaise = target.effectiveBalancePaise,
            onDismiss = { reconcilingAccount = null },
            onConfirm = { rupees ->
                viewModel.reconcileBalance(target.account, rupees)
                reconcilingAccount = null
            }
        )
    }
}

@Composable
private fun AccountCard(
    item: AccountUiItem,
    privateMode: Boolean,
    onToggleInclude: () -> Unit,
    onEdit: () -> Unit,
    onReconcile: () -> Unit
) {
    val colors = OutflowTheme.colors
    val acc = item.account
    val sourceLabel = if (item.balanceSource == BalanceSource.REPORTED) "Reported" else "Calculated"
    val sourceBg = if (item.balanceSource == BalanceSource.REPORTED) colors.incomeSoft else colors.accentSoft
    val sourceTint = if (item.balanceSource == BalanceSource.REPORTED) colors.income else colors.accentPrimary

    OutflowCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CategoryIconBadge(iconKey = acc.iconKey, colorHex = acc.colorHex, size = 44.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = acc.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.inkPrimary
                )
                Text(
                    text = buildString {
                        append(acc.accountType.name.replace('_', ' '))
                        if (acc.maskedAccountNumber.isNotBlank()) append(" • ${acc.maskedAccountNumber}")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary
                )
            }
            Text(
                text = IndianRupeeFormatter.formatPaise(item.effectiveBalancePaise, masked = privateMode),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.inkPrimary
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(sourceBg)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = sourceTint
                    )
                }
                TextButton(onClick = onReconcile, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reconcile", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit account",
                        tint = colors.inkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "In total",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkSecondary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Switch(checked = acc.includedInTotals, onCheckedChange = { onToggleInclude() })
            }
        }
    }
}

@Composable
private fun AccountEditorDialog(
    existing: Account?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, AccountType, Double) -> Unit
) {
    var name by remember { mutableStateOf(existing?.displayName ?: "") }
    var bank by remember { mutableStateOf(existing?.bankName ?: "") }
    var masked by remember { mutableStateOf(existing?.maskedAccountNumber ?: "") }
    var selectedType by remember { mutableStateOf(existing?.accountType ?: AccountType.SAVINGS) }
    var openingText by remember {
        mutableStateOf(
            if (existing != null) (existing.openingBalancePaise / 100.0).toString() else "0"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Account" else "Edit Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bank,
                    onValueChange = { bank = it },
                    label = { Text("Bank / Provider (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = masked,
                    onValueChange = { masked = it },
                    label = { Text("Last 4 digits (e.g. XX1234)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = openingText,
                    onValueChange = { openingText = it },
                    label = { Text("Opening Balance (₹)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        AccountType.SAVINGS,
                        AccountType.CURRENT,
                        AccountType.CASH,
                        AccountType.WALLET,
                        AccountType.CREDIT_CARD
                    ).take(3).forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.name.take(6)) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(AccountType.WALLET, AccountType.CREDIT_CARD).forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.name.replace('_', ' ')) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(name, bank, masked, selectedType, openingText.toDoubleOrNull() ?: 0.0)
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ReconcileBalanceDialog(
    accountName: String,
    currentPaise: Long,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    var input by remember { mutableStateOf((currentPaise / 100.0).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reconcile $accountName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter your actual bank statement balance. Outflow will store a reported balance snapshot.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Actual Balance (₹)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    input.toDoubleOrNull()?.let(onConfirm)
                }
            ) { Text("Update") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
