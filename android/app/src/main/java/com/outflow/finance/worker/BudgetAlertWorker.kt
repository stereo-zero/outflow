package com.outflow.finance.worker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.outflow.domain.calculation.AnalyticsCalculator
import com.outflow.domain.formatting.IndianRupeeFormatter
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.Transaction
import com.outflow.finance.OutflowNotificationChannels
import com.outflow.finance.R
import com.outflow.finance.core.database.AlertHistoryDao
import com.outflow.finance.core.database.AlertHistoryEntity
import com.outflow.finance.core.database.BudgetDao
import com.outflow.finance.core.database.CategoryDao
import com.outflow.finance.core.database.TransactionDao
import com.outflow.finance.core.preferences.UserPreferencesRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant
import java.util.UUID

@HiltWorker
class BudgetAlertWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val budgetDao: BudgetDao,
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
    private val alertHistoryDao: AlertHistoryDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val clockProvider: ClockProvider
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = preferencesRepository.getSnapshot()
        if (!prefs.budgetAlertsEnabled) return Result.success()

        val nowMs = clockProvider.nowMillis()
        val currentHour = Instant.ofEpochMilli(nowMs)
            .atZone(clockProvider.zoneId())
            .hour
        if (isWithinQuietHours(currentHour, prefs.quietHoursStart, prefs.quietHoursEnd)) {
            return Result.success()
        }

        val activeBudgets = budgetDao.getAll().filter {
            nowMs in it.periodStartEpochMs..it.periodEndEpochMs && it.limitPaise > 0L
        }
        if (activeBudgets.isEmpty()) return Result.success()

        val categoriesById = categoryDao.getAll().associateBy { it.id }

        for (budget in activeBudgets) {
            val txs = transactionDao.getByDateRange(budget.periodStartEpochMs, budget.periodEndEpochMs)
                .map { entity ->
                    Transaction(
                        id = entity.id,
                        amountPaise = entity.amountPaise,
                        direction = entity.direction,
                        transactionType = entity.transactionType,
                        merchantName = entity.merchantName,
                        normalizedMerchant = entity.normalizedMerchant,
                        categoryId = entity.categoryId,
                        accountId = entity.accountId,
                        paymentMethod = entity.paymentMethod,
                        occurredAtEpochMs = entity.occurredAtEpochMs,
                        referenceNumber = entity.referenceNumber,
                        reportedBalancePaise = entity.reportedBalancePaise,
                        notes = entity.notes,
                        verificationStatus = entity.verificationStatus,
                        transactionStatus = entity.transactionStatus,
                        reflection = entity.reflection,
                        linkedTransactionId = entity.linkedTransactionId,
                        createdAtEpochMs = entity.createdAtEpochMs,
                        updatedAtEpochMs = entity.updatedAtEpochMs,
                        userModified = entity.userModified
                    )
                }

            val scopedTxs = if (budget.categoryId == null) {
                txs
            } else {
                txs.filter { it.categoryId == budget.categoryId }
            }
            val spentPaise = AnalyticsCalculator.netExpensesPaise(scopedTxs)
            val percentUsed = ((spentPaise * 100L) / budget.limitPaise).toInt()
            val isOverspent = spentPaise > budget.limitPaise

            val crossedThreshold = when {
                isOverspent -> THRESHOLD_OVERSPENT
                percentUsed >= 100 -> 100
                percentUsed >= 90 -> 90
                percentUsed >= 75 -> 75
                percentUsed >= 50 -> 50
                else -> null
            } ?: continue

            val alertKey = "budget_${budget.id}_${budget.periodStartEpochMs}_$crossedThreshold"
            if (alertHistoryDao.existsByAlertKey(alertKey)) continue

            val label = budget.categoryId?.let { categoriesById[it]?.name } ?: "Monthly Budget"
            val title = if (crossedThreshold == THRESHOLD_OVERSPENT) {
                "$label overspent"
            } else {
                "$label reached $crossedThreshold%"
            }

            val body = if (prefs.privateMode) {
                "Open Outflow to review your budget status."
            } else {
                val spentFmt = IndianRupeeFormatter.formatPaise(spentPaise)
                val limitFmt = IndianRupeeFormatter.formatPaise(budget.limitPaise)
                if (crossedThreshold == THRESHOLD_OVERSPENT) {
                    "Spent $spentFmt against your $limitFmt budget."
                } else {
                    "You have used $spentFmt of your $limitFmt budget."
                }
            }

            postNotification(alertKey.hashCode(), title, body)
            alertHistoryDao.upsert(
                AlertHistoryEntity(
                    id = UUID.randomUUID().toString(),
                    alertKey = alertKey,
                    budgetId = budget.id,
                    thresholdPercent = crossedThreshold,
                    triggeredAtEpochMs = nowMs
                )
            )
        }

        return Result.success()
    }

    private fun postNotification(notificationId: Int, title: String, body: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val notification = NotificationCompat.Builder(appContext, OutflowNotificationChannels.BUDGET_ALERTS)
            .setSmallIcon(R.drawable.ic_outflow_splash)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext).notify(notificationId, notification)
        }
    }

    private fun isWithinQuietHours(hour: Int, start: Int, end: Int): Boolean =
        if (start == end) {
            false
        } else if (start < end) {
            hour in start until end
        } else {
            hour >= start || hour < end
        }

    companion object {
        const val UNIQUE_WORK_NAME = "outflow_budget_alert_check"
        private const val THRESHOLD_OVERSPENT = 101
    }
}
