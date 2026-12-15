package com.outflow.finance

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

object OutflowNotificationChannels {
    const val BUDGET_ALERTS = "budget_alerts"
    const val TRANSACTIONS = "transactions"
    const val DAILY_STORY = "daily_story"
    const val REVIEW_QUEUE = "review_queue"
}

@HiltAndroidApp
class OutflowApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        initSqlCipher()
        createNotificationChannels()
    }

    private fun initSqlCipher() {
        runCatching {
            System.loadLibrary("sqlcipher")
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val channels = listOf(
            NotificationChannel(
                OutflowNotificationChannels.BUDGET_ALERTS,
                "Budget Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when monthly or category budgets cross configured thresholds"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                OutflowNotificationChannels.TRANSACTIONS,
                "Detected Transactions",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Quiet confirmations when bank SMS or UPI payments are recorded locally"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                OutflowNotificationChannels.DAILY_STORY,
                "Daily Money Story",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Daily local summary of spending and safe-to-spend allowance"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            },
            NotificationChannel(
                OutflowNotificationChannels.REVIEW_QUEUE,
                "Review Queue",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notifications when uncertain transactions or possible duplicates need review"
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
        )

        manager.createNotificationChannels(channels)
    }
}
