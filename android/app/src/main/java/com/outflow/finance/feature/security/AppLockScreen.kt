package com.outflow.finance.feature.security

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.outflow.finance.core.designsystem.OutflowLogoMark
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.security.BiometricAuthHelper
import com.outflow.finance.core.security.PinHashManager
import com.outflow.finance.core.security.PinVerificationResult
import kotlinx.coroutines.delay

@Composable
fun AppLockScreen(
    pinHash: String,
    pinSalt: String,
    biometricEnabled: Boolean,
    pinHashManager: PinHashManager,
    biometricAuthHelper: BiometricAuthHelper,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = OutflowTheme.colors
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val haptics = LocalHapticFeedback.current

    var enteredPin by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    var lockoutMillis by remember { mutableLongStateOf(pinHashManager.remainingLockoutMillis()) }
    val canBiometric = remember(context, biometricEnabled) {
        biometricEnabled && biometricAuthHelper.canAuthenticate(context, allowDeviceCredential = true)
    }

    fun triggerBiometric() {
        val host = activity ?: return
        if (!canBiometric) return
        biometricAuthHelper.authenticate(
            activity = host,
            title = "Unlock Outflow",
            subtitle = "Verify your identity to access your finances",
            allowDeviceCredential = true,
            onSuccess = onUnlocked,
            onError = { _, msg ->
                if (msg.isNotBlank()) errorText = msg
            }
        )
    }

    LaunchedEffect(canBiometric) {
        if (canBiometric) {
            triggerBiometric()
        }
    }

    LaunchedEffect(lockoutMillis) {
        if (lockoutMillis > 0L) {
            delay(1000L)
            lockoutMillis = pinHashManager.remainingLockoutMillis()
            if (lockoutMillis == 0L) errorText = null
        }
    }

    fun submitPin(pin: String) {
        when (val result = pinHashManager.verifyPin(pin, pinHash, pinSalt)) {
            PinVerificationResult.Success -> {
                errorText = null
                onUnlocked()
            }
            is PinVerificationResult.Invalid -> {
                enteredPin = ""
                errorText = "Incorrect PIN. ${result.remainingAttemptsBeforeLockout} attempts remaining."
            }
            is PinVerificationResult.LockedOut -> {
                enteredPin = ""
                lockoutMillis = result.remainingLockoutMillis
                val secs = ((result.remainingLockoutMillis + 999L) / 1000L).coerceAtLeast(1L)
                errorText = "Too many attempts. Try again in ${secs}s."
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(modifier = Modifier.height(24.dp))
            OutflowLogoMark(size = 56.dp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Unlock Outflow",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.inkPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (lockoutMillis > 0L) {
                    "Locked for ${(lockoutMillis + 999L) / 1000L}s"
                } else {
                    "Enter your 4-digit PIN"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary
            )

            Spacer(modifier = Modifier.height(28.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(4) { index ->
                    val filled = index < enteredPin.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (filled) colors.accentPrimary else colors.backgroundSecondary)
                            .border(
                                width = 1.5.dp,
                                color = if (filled) colors.accentPrimary else colors.divider,
                                shape = CircleShape
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = errorText.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.expense,
                textAlign = TextAlign.Center,
                modifier = Modifier.height(40.dp)
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("BIO", "0", "DEL")
            )
            val isLocked = lockoutMillis > 0L

            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    row.forEach { key ->
                        val enabled = !isLocked && (key != "BIO" || canBiometric)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(60.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    if (key == "BIO" && !canBiometric) colors.background
                                    else colors.surface
                                )
                                .clickable(enabled = enabled) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    when (key) {
                                        "BIO" -> triggerBiometric()
                                        "DEL" -> {
                                            if (enteredPin.isNotEmpty()) {
                                                enteredPin = enteredPin.dropLast(1)
                                            }
                                        }
                                        else -> {
                                            if (enteredPin.length < 4) {
                                                val next = enteredPin + key
                                                enteredPin = next
                                                if (next.length == 4) {
                                                    submitPin(next)
                                                }
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            when (key) {
                                "BIO" -> if (canBiometric) {
                                    Icon(
                                        imageVector = Icons.Rounded.Fingerprint,
                                        contentDescription = "Unlock with biometrics",
                                        tint = colors.accentPrimary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                "DEL" -> Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                    contentDescription = "Delete digit",
                                    tint = colors.inkPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                else -> Text(
                                    text = key,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (enabled) colors.inkPrimary else colors.inkMuted
                                )
                            }
                        }
                    }
                }
            }

            if (canBiometric) {
                TextButton(onClick = ::triggerBiometric) {
                    Text(
                        text = "Use Biometrics",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accentPrimary
                    )
                }
            }
        }
    }
}
