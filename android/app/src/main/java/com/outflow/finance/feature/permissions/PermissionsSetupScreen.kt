package com.outflow.finance.feature.permissions

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.outflow.finance.core.designsystem.OutflowCard
import com.outflow.finance.core.designsystem.OutflowDimens
import com.outflow.finance.core.designsystem.OutflowPrimaryButton
import com.outflow.finance.core.designsystem.OutflowSecondaryButton
import com.outflow.finance.core.designsystem.OutflowTheme
import com.outflow.finance.core.designsystem.plasmaScreenReveal

data class PermissionSetupResult(
    val smsEnabled: Boolean,
    val notificationListenerEnabled: Boolean,
    val postNotificationsEnabled: Boolean,
    val biometricEnabled: Boolean
)

@Composable
fun PermissionsSetupScreen(
    onFinish: (PermissionSetupResult) -> Unit,
    onContinueManualMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = OutflowTheme.colors

    var smsGranted by remember { mutableStateOf(hasSmsPermission(context)) }
    var notifListenerGranted by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    var postNotifGranted by remember { mutableStateOf(hasPostNotificationPermission(context)) }
    var biometricWanted by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                smsGranted = hasSmsPermission(context)
                notifListenerGranted = isNotificationListenerEnabled(context)
                postNotifGranted = hasPostNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val smsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        smsGranted = grants[Manifest.permission.READ_SMS] == true || hasSmsPermission(context)
    }

    val postNotifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        postNotifGranted = granted
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = OutflowDimens.ScreenHorizontal, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Set up automatic tracking",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.inkPrimary
            )
            Text(
                text = "Every permission is optional. Outflow processes bank & UPI alerts strictly on your device — raw messages are never stored or uploaded.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary
            )

            androidx.compose.foundation.layout.Box(modifier = Modifier.plasmaScreenReveal(order = 0, isHero = true)) {
                PermissionCard(
                    icon = Icons.Rounded.Sms,
                    title = "Bank SMS alerts",
                    whatProcessed = "Transaction debits & credits from Indian banks.",
                    whatIgnored = "OTPs, personal chats, promotions & login codes.",
                    whatStored = "Structured amount, merchant, account & date only.",
                    granted = smsGranted,
                    actionLabel = "Allow SMS",
                    onAction = {
                        smsLauncher.launch(
                            arrayOf(
                                Manifest.permission.READ_SMS,
                                Manifest.permission.RECEIVE_SMS
                            )
                        )
                    }
                )
            }

            androidx.compose.foundation.layout.Box(modifier = Modifier.plasmaScreenReveal(order = 1)) {
                PermissionCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "UPI payment notifications",
                    whatProcessed = "Completed payments from GPay, PhonePe, Paytm & BHIM.",
                    whatIgnored = "Chat messages, offers, and all other apps.",
                    whatStored = "Parsed transaction fields — never raw notification text.",
                    granted = notifListenerGranted,
                    actionLabel = "Open access settings",
                    onAction = {
                        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    }
                )
            }

            PermissionCard(
                icon = Icons.Rounded.NotificationsNone,
                title = "Budget & daily alerts",
                whatProcessed = "On-device budget thresholds (50%, 75%, 90%, 100%).",
                whatIgnored = "No marketing push notifications ever.",
                whatStored = "Alert timestamps so you aren't notified twice.",
                granted = postNotifGranted,
                actionLabel = "Allow notifications",
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        postNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        postNotifGranted = true
                    }
                }
            )

            PermissionCard(
                icon = Icons.Rounded.Fingerprint,
                title = "Biometric app lock",
                whatProcessed = "Fingerprint or face unlock via Android BiometricPrompt.",
                whatIgnored = "Outflow never reads or stores biometric templates.",
                whatStored = "Local preference toggle only.",
                granted = biometricWanted,
                actionLabel = if (biometricWanted) "Enabled" else "Enable lock",
                onAction = { biometricWanted = !biometricWanted }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = OutflowDimens.ScreenHorizontal, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutflowPrimaryButton(
                text = "Finish setup",
                onClick = {
                    onFinish(
                        PermissionSetupResult(
                            smsEnabled = smsGranted,
                            notificationListenerEnabled = notifListenerGranted,
                            postNotificationsEnabled = postNotifGranted,
                            biometricEnabled = biometricWanted
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            )
            OutflowSecondaryButton(
                text = "Use Manual Mode instead",
                onClick = onContinueManualMode,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PermissionCard(
    icon: ImageVector,
    title: String,
    whatProcessed: String,
    whatIgnored: String,
    whatStored: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    val colors = OutflowTheme.colors
    OutflowCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (granted) colors.incomeSoft else colors.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) colors.income else colors.accentPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
                modifier = Modifier.weight(1f)
            )
            if (granted) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.incomeSoft)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Enabled",
                        tint = colors.income,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "On",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.income
                    )
                }
            } else {
                TextButton(onClick = onAction) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accentPrimary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        DisclosureLine(label = "Processed", text = whatProcessed)
        DisclosureLine(label = "Ignored", text = whatIgnored)
        DisclosureLine(label = "Stored", text = whatStored)
    }
}

@Composable
private fun DisclosureLine(label: String, text: String) {
    val colors = OutflowTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    ) {
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.inkPrimary
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary
        )
    }
}

private fun hasSmsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

private fun hasPostNotificationPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

private fun isNotificationListenerEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    val pkg = context.packageName
    return enabled.split(":").any { component ->
        ComponentName.unflattenFromString(component)?.packageName == pkg
    }
}
