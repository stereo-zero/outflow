package com.outflow.finance.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.outflow.domain.model.SourceType
import com.outflow.domain.parser.ParseResult
import com.outflow.domain.parser.RawSmsInput
import com.outflow.domain.parser.TransactionParsingEngine
import com.outflow.finance.core.preferences.UserPreferencesRepository
import com.outflow.finance.worker.BudgetAlertWorker
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Local-only SMS BroadcastReceiver.
 * Never logs or persists raw SMS message bodies.
 */
class SmsBroadcastReceiver : BroadcastReceiver() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ReceiverEntryPoint {
        fun preferencesRepository(): UserPreferencesRepository
        fun ingestionCoordinator(): TransactionIngestionCoordinator
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        // Reassemble multi-part SMS segments by originating address
        val grouped = linkedMapOf<String, Pair<StringBuilder, Long>>()
        for (sms in messages) {
            val sender = sms.displayOriginatingAddress?.trim().orEmpty()
            val bodyPart = sms.displayMessageBody.orEmpty()
            val ts = sms.timestampMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            val entry = grouped.getOrPut(sender) { StringBuilder() to ts }
            entry.first.append(bodyPart)
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val entryPoint = EntryPointAccessors.fromApplication(appContext, ReceiverEntryPoint::class.java)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                val prefs = entryPoint.preferencesRepository().getSnapshot()
                if (!prefs.smsTrackingEnabled) return@launch

                val coordinator = entryPoint.ingestionCoordinator()
                val userRules = coordinator.loadUserRules()
                var anyImported = false

                for ((sender, bodyAndTs) in grouped) {
                    val result = TransactionParsingEngine.parseSms(
                        input = RawSmsInput(
                            sender = sender,
                            body = bodyAndTs.first.toString(),
                            receivedAtEpochMs = bodyAndTs.second
                        ),
                        userRules = userRules,
                        sourceType = SourceType.BANK_SMS
                    )
                    if (result is ParseResult.Parsed) {
                        val outcome = coordinator.ingest(result.transaction)
                        if (outcome is IngestionOutcome.Imported) {
                            anyImported = true
                        }
                    }
                }

                if (anyImported && prefs.budgetAlertsEnabled) {
                    WorkManager.getInstance(appContext).enqueueUniqueWork(
                        BudgetAlertWorker.UNIQUE_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        OneTimeWorkRequestBuilder<BudgetAlertWorker>().build()
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
