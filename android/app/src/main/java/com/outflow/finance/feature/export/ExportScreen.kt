package com.outflow.finance.feature.export

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.outflow.domain.model.ClockProvider
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowPrimaryButton
import com.outflow.finance.core.designsystem.OutflowSecondaryButton
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.plasmaScreenReveal
import com.outflow.finance.data.repository.ExportBackupManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import javax.inject.Inject

data class ExportUiState(
    val busy: Boolean = false,
    val statusMessage: String? = null,
    val isError: Boolean = false
)

@HiltViewModel
class ExportViewModel @Inject constructor(
    private val exportBackupManager: ExportBackupManager,
    private val clockProvider: ClockProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExportUiState())
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    fun exportCsv(context: Context, uri: Uri) {
        runAction {
            val count = context.contentResolver.openOutputStream(uri)?.use { stream ->
                exportBackupManager.exportTransactionsCsv(stream)
            } ?: error("Unable to open destination file")
            "Exported $count transactions to CSV."
        }
    }

    fun exportPdf(context: Context, uri: Uri) {
        runAction {
            val today = clockProvider.today()
            val zone = clockProvider.zoneId()
            val ym = YearMonth.from(today)
            val startMs = ym.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val endMs = ym.atEndOfMonth().atTime(23, 59, 59).atZone(zone).toInstant().toEpochMilli()
            val label = ym.format(DateTimeFormatter.ofPattern("MMMM yyyy"))
            val count = context.contentResolver.openOutputStream(uri)?.use { stream ->
                exportBackupManager.exportReportPdf(stream, label, startMs, endMs)
            } ?: error("Unable to open destination file")
            "Generated PDF report for $label ($count transactions)."
        }
    }

    fun exportEncryptedBackup(context: Context, uri: Uri, passphrase: String) {
        runAction {
            val payload = context.contentResolver.openOutputStream(uri)?.use { stream ->
                exportBackupManager.exportEncryptedBackup(passphrase, stream)
            } ?: error("Unable to open destination file")
            "Encrypted backup saved (${payload.transactions.size} transactions, ${payload.accounts.size} accounts)."
        }
    }

    fun restoreEncryptedBackup(context: Context, uri: Uri, passphrase: String) {
        runAction {
            val summary = context.contentResolver.openInputStream(uri)?.use { stream ->
                exportBackupManager.restoreEncryptedBackup(passphrase, stream)
            } ?: error("Unable to read backup file")
            "Restored ${summary.transactionsCount} transactions, ${summary.accountsCount} accounts, ${summary.budgetsCount} budgets."
        }
    }

    private fun runAction(block: suspend () -> String) {
        viewModelScope.launch {
            _uiState.value = ExportUiState(busy = true)
            runCatching { block() }
                .onSuccess { msg -> _uiState.value = ExportUiState(busy = false, statusMessage = msg, isError = false) }
                .onFailure { err ->
                    _uiState.value = ExportUiState(
                        busy = false,
                        statusMessage = err.message ?: "Operation failed",
                        isError = true
                    )
                }
        }
    }
}

@Composable
fun ExportScreen(
    onBack: () -> Unit,
    viewModel: ExportViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    val context = LocalContext.current

    var pendingBackupUri by remember { mutableStateOf<Uri?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> uri?.let { viewModel.exportCsv(context, it) } }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri -> uri?.let { viewModel.exportPdf(context, it) } }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> pendingBackupUri = uri }

    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> pendingRestoreUri = uri }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        OutflowTopBar(title = "Export & Backup", onBack = onBack)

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
            state.statusMessage?.let { msg ->
                item {
                    OutflowCard {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.isError) colors.expense else colors.income
                        )
                    }
                }
            }

            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 0, isHero = true)) {
                    Text("CSV Export", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Export all transactions to a spreadsheet-safe CSV file (formula injection neutralized).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutflowPrimaryButton(
                        text = "Export CSV",
                        enabled = !state.busy,
                        onClick = { csvLauncher.launch("outflow-transactions.csv") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 1)) {
                    Text("Monthly PDF Report", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Generate a branded offline PDF summary of this month's income, expenses, and categories.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutflowSecondaryButton(
                        text = "Export PDF Report",
                        enabled = !state.busy,
                        onClick = { pdfLauncher.launch("outflow-monthly-report.pdf") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 2)) {
                    Text("Encrypted Backup & Restore", style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Portable PBKDF2 + AES-GCM encrypted JSON v1 backup. Protected by your passphrase.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutflowPrimaryButton(
                        text = "Create Encrypted Backup",
                        enabled = !state.busy,
                        onClick = { backupLauncher.launch("outflow-backup-v1.json") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutflowSecondaryButton(
                        text = "Restore Encrypted Backup",
                        enabled = !state.busy,
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    pendingBackupUri?.let { uri ->
        PassphraseDialog(
            title = "Encrypt Backup",
            confirmLabel = "Encrypt & Save",
            onDismiss = { pendingBackupUri = null },
            onConfirm = { pass ->
                viewModel.exportEncryptedBackup(context, uri, pass)
                pendingBackupUri = null
            }
        )
    }

    pendingRestoreUri?.let { uri ->
        PassphraseDialog(
            title = "Restore Backup",
            confirmLabel = "Decrypt & Restore",
            onDismiss = { pendingRestoreUri = null },
            onConfirm = { pass ->
                viewModel.restoreEncryptedBackup(context, uri, pass)
                pendingRestoreUri = null
            }
        )
    }
}

@Composable
private fun PassphraseDialog(
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Enter a passphrase (minimum 6 characters). Outflow cannot recover lost passphrases.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = passphrase.length >= 6,
                onClick = { onConfirm(passphrase) }
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
