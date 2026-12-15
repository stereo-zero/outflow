package com.outflow.finance.feature.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.outflow.domain.model.ClockProvider
import com.outflow.finance.BuildConfig
import com.outflow.finance.core.designsystem.OutflowAccentPresets
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.OutflowTopBar
import com.outflow.finance.core.designsystem.plasmaScreenReveal
import com.outflow.finance.core.designsystem.SegmentedPeriodSelector
import com.outflow.finance.core.designsystem.parseHexColor
import com.outflow.finance.core.preferences.ThemeMode
import com.outflow.finance.core.preferences.UserPreferences
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.core.security.PinHashManager
import com.outflow.finance.data.repository.TransactionRepository
import com.outflow.finance.worker.HistoricalImportRange
import com.outflow.finance.worker.HistoricalSmsImportWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val transactionRepository: TransactionRepository,
    private val pinHashManager: PinHashManager,
    private val clockProvider: ClockProvider
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    fun setUserName(name: String) = viewModelScope.launch { preferencesRepository.setUserName(name) }
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    fun setAccentColor(hex: String) = viewModelScope.launch { preferencesRepository.setAccentColorHex(hex) }
    fun setHaptics(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setHapticsEnabled(enabled) }
    fun setReducedMotion(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setReducedMotion(enabled) }
    fun setPrivateMode(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setPrivateMode(enabled) }
    fun setScreenshotProtection(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setScreenshotProtection(enabled) }
    fun setSmsTracking(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setSmsTrackingEnabled(enabled) }
    fun setNotificationTracking(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setNotificationTrackingEnabled(enabled) }
    fun setBudgetAlerts(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setBudgetAlertsEnabled(enabled) }
    fun setBiometric(enabled: Boolean) = viewModelScope.launch { preferencesRepository.setBiometricEnabled(enabled) }
    fun setAutoLockTimeout(seconds: Int) = viewModelScope.launch { preferencesRepository.setAutoLockTimeoutSeconds(seconds) }

    fun configurePin(pin: String) {
        if (pin.length != 4 || !pin.all { it.isDigit() }) return
        viewModelScope.launch {
            val hashed = pinHashManager.hashPin(pin)
            preferencesRepository.setPinCredentials(hashed.hashBase64, hashed.saltBase64)
            preferencesRepository.setAppLockEnabled(true)
        }
    }

    fun disableAppLock() {
        viewModelScope.launch {
            preferencesRepository.clearPinCredentials()
            preferencesRepository.setBiometricEnabled(false)
        }
    }

    fun triggerHistoricalImport(context: Context, range: HistoricalImportRange) {
        val now = clockProvider.nowMillis()
        val start = now - range.days * 24L * 60L * 60L * 1000L
        HistoricalSmsImportWorker.enqueue(context, start, now)
    }

    fun clearAllData() {
        viewModelScope.launch {
            transactionRepository.clearAllData(reseedDefaults = true)
        }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenGoals: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenReviewQueue: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenExport: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val colors = OutflowTheme.colors
    val context = LocalContext.current

    var showNameDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        OutflowTopBar(title = "Settings", onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = OutflowDimens.ScreenHorizontal,
                end = OutflowDimens.ScreenHorizontal,
                top = 8.dp,
                bottom = 36.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Profile & Shortcuts
            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 0, isHero = true)) {
                    SectionHeader("Profile & Tools")
                    SettingsNavRow(
                        title = "Display Name",
                        subtitle = prefs.userName.ifBlank { "Set your name" },
                        onClick = { showNameDialog = true }
                    )
                    SettingsNavRow("Accounts", "Manage banks, cash, wallets & cards", onOpenAccounts)
                    SettingsNavRow("Subscriptions", "Detected & confirmed recurring spends", onOpenSubscriptions)
                    SettingsNavRow("Savings Goals", "Track savings progress & allocations", onOpenGoals)
                    SettingsNavRow("Insights & Local Assistant", "Daily story, money leaks & forecast", onOpenInsights)
                    SettingsNavRow("Review Queue & Rules", "Merge duplicates & merchant rules", onOpenReviewQueue)
                }
            }

            // Appearance
            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 1)) {
                    SectionHeader("Appearance")
                    Spacer(modifier = Modifier.height(8.dp))
                    SegmentedPeriodSelector(
                        options = listOf("System", "Light", "Dark"),
                        selectedIndex = when (prefs.themeMode) {
                            ThemeMode.SYSTEM -> 0
                            ThemeMode.LIGHT -> 1
                            ThemeMode.DARK -> 2
                        },
                        onSelect = { idx ->
                            viewModel.setThemeMode(
                                when (idx) {
                                    1 -> ThemeMode.LIGHT
                                    2 -> ThemeMode.DARK
                                    else -> ThemeMode.SYSTEM
                                }
                            )
                        }
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Accent Color", style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutflowAccentPresets.forEach { preset ->
                            val swatch = parseHexColor(preset.hex)
                            val selected = prefs.accentColorHex.equals(preset.hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (selected) 2.5.dp else 0.dp,
                                        color = if (selected) colors.inkPrimary else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { viewModel.setAccentColor(preset.hex) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = preset.name,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingsToggleRow("Haptic Feedback", "Subtle touch feedback on keypads", prefs.hapticsEnabled, viewModel::setHaptics)
                    SettingsToggleRow("Reduced Motion", "Minimize transitions and animations", prefs.reducedMotion, viewModel::setReducedMotion)
                }
            }

            // Automatic Tracking
            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 2)) {
                    SectionHeader("Tracking & Ingestion")
                    SettingsToggleRow("Bank SMS Tracking", "Parse local bank debit/credit SMS", prefs.smsTrackingEnabled, viewModel::setSmsTracking)
                    SettingsToggleRow("UPI Notification Tracking", "GPay, PhonePe, Paytm & BHIM only", prefs.notificationTrackingEnabled, viewModel::setNotificationTracking)
                    SettingsToggleRow("Budget Threshold Alerts", "Notify at 50%, 75%, 90%, 100% & overspent", prefs.budgetAlertsEnabled, viewModel::setBudgetAlerts)
                    SettingsNavRow("Permissions Setup", "Review or grant SMS & notification access", onOpenPermissions)
                    SettingsNavRow("Import Historical SMS", "Scan past bank SMS in bounded batches", onClick = { showImportDialog = true })
                }
            }

            // Security & Privacy
            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 3)) {
                    SectionHeader("Security & Privacy")
                    SettingsToggleRow(
                        title = "App Lock (4-digit PIN)",
                        subtitle = if (prefs.appLockEnabled) "PIN configured & active" else "Require PIN on launch",
                        checked = prefs.appLockEnabled,
                        onCheckedChange = { enable ->
                            if (enable) showPinDialog = true else viewModel.disableAppLock()
                        }
                    )
                    if (prefs.appLockEnabled) {
                        SettingsToggleRow("Biometric Unlock", "Use fingerprint or face unlock", prefs.biometricEnabled, viewModel::setBiometric)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0 to "Immediate", 60 to "1 min", 300 to "5 min").forEach { (secs, label) ->
                                FilterChip(
                                    selected = prefs.autoLockTimeoutSeconds == secs,
                                    onClick = { viewModel.setAutoLockTimeout(secs) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                    SettingsToggleRow("Private Mode (Hide Amounts)", "Mask all balances & figures on screen", prefs.privateMode, viewModel::setPrivateMode)
                    SettingsToggleRow("Screenshot Protection", "Block screenshots and recents preview", prefs.screenshotProtection, viewModel::setScreenshotProtection)
                }
            }

            // Data Management
            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 4)) {
                    SectionHeader("Data Management")
                    SettingsNavRow("Export & Encrypted Backup", "CSV, PDF report, AES-GCM backup/restore", onOpenExport)
                    SettingsNavRow(
                        title = "Clear All Financial Data",
                        subtitle = "Permanently wipe local transactions & budgets",
                        titleColor = colors.expense,
                        onClick = { showClearConfirm = true }
                    )
                }
            }

            // About
            item {
                OutflowCard(modifier = Modifier.plasmaScreenReveal(order = 5)) {
                    SectionHeader("About Outflow")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Outflow v${BuildConfig.VERSION_NAME} • Local-First Personal Finance",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary
                    )
                    Text(
                        text = "Encrypted on-device with SQLCipher & Android Keystore. Zero cloud sync, zero ads.",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkMuted
                    )
                }
            }
        }
    }

    if (showNameDialog) {
        var nameInput by remember { mutableStateOf(prefs.userName) }
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("Display Name") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Your name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setUserName(nameInput)
                    showNameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPinDialog) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Set 4-Digit PIN") },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pin = it },
                    label = { Text("4-digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = pin.length == 4,
                    onClick = {
                        viewModel.configurePin(pin)
                        showPinDialog = false
                    }
                ) { Text("Enable Lock") }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Historical Bank SMS") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Select a date range. Only valid bank transaction SMS are parsed locally; raw bodies are never stored.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    HistoricalImportRange.entries.forEach { range ->
                        TextButton(
                            onClick = {
                                viewModel.triggerHistoricalImport(context, range)
                                showImportDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(range.label, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Close") }
            }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear All Data?") },
            text = {
                Text("This permanently deletes all local transactions, budgets, subscriptions, and goals. Create an encrypted backup first if you want to keep a copy.")
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAllData()
                    showClearConfirm = false
                }) { Text("Clear Everything", color = colors.expense) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = OutflowTheme.colors.inkPrimary
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = OutflowTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.inkPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    titleColor: Color = OutflowTheme.colors.inkPrimary
) {
    val colors = OutflowTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.inkMuted)
    }
}
