package com.outflow.finance.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.outflow.domain.parser.ParseResult
import com.outflow.domain.parser.RawNotificationInput
import com.outflow.domain.parser.TransactionParsingEngine
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.receiver.IngestionOutcome
import com.outflow.finance.receiver.TransactionIngestionCoordinator
import com.outflow.finance.worker.BudgetAlertWorker
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Processes notifications exclusively from user-allowlisted Indian UPI/payment apps.
 * Immediately drops ongoing, group summary, and unrelated notifications without storing text.
 */
class PaymentNotificationListenerService : NotificationListenerService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ServiceEntryPoint {
        fun preferencesRepository(): UserPreferencesRepository
        fun ingestionCoordinator(): TransactionIngestionCoordinator
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg !in TransactionParsingEngine.supportedNotificationPackages) return

        val notification = sbn.notification ?: return
        if (sbn.isOngoing) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val text = bigText?.takeIf { it.isNotEmpty() }
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()

        if (title.isEmpty() && text.isEmpty()) return

        val receivedAtMs = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        val appContext = applicationContext
        val entryPoint = EntryPointAccessors.fromApplication(appContext, ServiceEntryPoint::class.java)

        serviceScope.launch {
            val prefs = entryPoint.preferencesRepository().getSnapshot()
            if (!prefs.notificationTrackingEnabled) return@launch
            if (pkg !in prefs.enabledNotificationPackages) return@launch

            val coordinator = entryPoint.ingestionCoordinator()
            val userRules = coordinator.loadUserRules()

            val result = TransactionParsingEngine.parseNotification(
                input = RawNotificationInput(
                    packageName = pkg,
                    title = title,
                    text = text,
                    receivedAtEpochMs = receivedAtMs
                ),
                userRules = userRules
            )

            if (result is ParseResult.Parsed) {
                val outcome = coordinator.ingest(result.transaction)
                if (outcome is IngestionOutcome.Imported && prefs.budgetAlertsEnabled) {
                    WorkManager.getInstance(appContext).enqueueUniqueWork(
                        BudgetAlertWorker.UNIQUE_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        OneTimeWorkRequestBuilder<BudgetAlertWorker>().build()
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
