package com.outflow.finance.worker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Telephony
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.SourceType
import com.outflow.domain.parser.ParseResult
import com.outflow.domain.parser.RawSmsInput
import com.outflow.domain.parser.TransactionParsingEngine
import com.outflow.finance.core.database.ImportCheckpointDao
import com.outflow.finance.core.database.ImportCheckpointEntity
import com.outflow.finance.receiver.IngestionOutcome
import com.outflow.finance.receiver.TransactionIngestionCoordinator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.UUID

enum class HistoricalImportRange(val label: String, val days: Long) {
    DAYS_7("Last 7 days", 7L),
    DAYS_30("Last 30 days", 30L),
    MONTHS_3("Last 3 months", 90L),
    MONTHS_6("Last 6 months", 180L),
    YEAR_1("Last 1 year", 365L)
}

@HiltWorker
class HistoricalSmsImportWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted params: WorkerParameters,
    private val importCheckpointDao: ImportCheckpointDao,
    private val ingestionCoordinator: TransactionIngestionCoordinator,
    private val clockProvider: ClockProvider
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_SMS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.failure(workDataOf(KEY_ERROR to "SMS permission not granted"))
        }

        val nowMs = clockProvider.nowMillis()
        val defaultStart = nowMs - 30L * MILLIS_PER_DAY
        val rangeStartMs = inputData.getLong(KEY_RANGE_START_MS, defaultStart)
        val rangeEndMs = inputData.getLong(KEY_RANGE_END_MS, nowMs)
        val requestedCheckpointId = inputData.getString(KEY_CHECKPOINT_ID)

        val existingCheckpoint = requestedCheckpointId?.let { importCheckpointDao.getById(it) }
            ?: importCheckpointDao.getLatestIncomplete(SourceType.HISTORICAL_SMS)
                ?.takeIf { it.rangeStartEpochMs == rangeStartMs && it.rangeEndEpochMs == rangeEndMs }

        var checkpoint = existingCheckpoint ?: ImportCheckpointEntity(
            id = UUID.randomUUID().toString(),
            sourceType = SourceType.HISTORICAL_SMS,
            rangeStartEpochMs = rangeStartMs,
            rangeEndEpochMs = rangeEndMs,
            lastProcessedTimestampMs = rangeStartMs,
            lastProcessedMessageId = 0L,
            importedCount = 0,
            duplicateCount = 0,
            reviewCount = 0,
            completed = false,
            updatedAtEpochMs = nowMs
        )
        importCheckpointDao.upsert(checkpoint)

        val userRules = ingestionCoordinator.loadUserRules()
        var imported = checkpoint.importedCount
        var duplicates = checkpoint.duplicateCount
        var review = checkpoint.reviewCount
        var cursorTs = checkpoint.lastProcessedTimestampMs
        var cursorId = checkpoint.lastProcessedMessageId

        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )

        while (!isStopped) {
            val selection =
                "(${Telephony.Sms.DATE} > ? OR (${Telephony.Sms.DATE} = ? AND ${Telephony.Sms._ID} > ?)) AND ${Telephony.Sms.DATE} <= ?"
            val selectionArgs = arrayOf(
                cursorTs.toString(),
                cursorTs.toString(),
                cursorId.toString(),
                rangeEndMs.toString()
            )
            val sortOrder = "${Telephony.Sms.DATE} ASC, ${Telephony.Sms._ID} ASC"

            val batch = mutableListOf<SmsRow>()
            appContext.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)

                while (cursor.moveToNext() && batch.size < BATCH_SIZE) {
                    batch.add(
                        SmsRow(
                            id = cursor.getLong(idIdx),
                            sender = cursor.getString(addrIdx).orEmpty(),
                            body = cursor.getString(bodyIdx).orEmpty(),
                            timestampMs = cursor.getLong(dateIdx)
                        )
                    )
                }
            }

            if (batch.isEmpty()) break

            for (row in batch) {
                val parsed = TransactionParsingEngine.parseSms(
                    input = RawSmsInput(
                        sender = row.sender,
                        body = row.body,
                        receivedAtEpochMs = row.timestampMs
                    ),
                    userRules = userRules,
                    sourceType = SourceType.HISTORICAL_SMS
                )
                if (parsed is ParseResult.Parsed) {
                    when (ingestionCoordinator.ingest(parsed.transaction)) {
                        is IngestionOutcome.Imported -> imported += 1
                        is IngestionOutcome.NeedsReview -> review += 1
                        IngestionOutcome.Duplicate -> duplicates += 1
                    }
                }
                cursorTs = row.timestampMs
                cursorId = row.id
            }

            checkpoint = checkpoint.copy(
                lastProcessedTimestampMs = cursorTs,
                lastProcessedMessageId = cursorId,
                importedCount = imported,
                duplicateCount = duplicates,
                reviewCount = review,
                updatedAtEpochMs = clockProvider.nowMillis()
            )
            importCheckpointDao.upsert(checkpoint)

            setProgress(
                workDataOf(
                    KEY_IMPORTED_COUNT to imported,
                    KEY_DUPLICATE_COUNT to duplicates,
                    KEY_REVIEW_COUNT to review
                )
            )

            if (batch.size < BATCH_SIZE) break
        }

        if (isStopped) {
            return Result.retry()
        }

        importCheckpointDao.upsert(
            checkpoint.copy(
                completed = true,
                updatedAtEpochMs = clockProvider.nowMillis()
            )
        )

        return Result.success(
            workDataOf(
                KEY_IMPORTED_COUNT to imported,
                KEY_DUPLICATE_COUNT to duplicates,
                KEY_REVIEW_COUNT to review,
                KEY_CHECKPOINT_ID to checkpoint.id
            )
        )
    }

    private data class SmsRow(
        val id: Long,
        val sender: String,
        val body: String,
        val timestampMs: Long
    )

    companion object {
        const val UNIQUE_WORK_NAME = "outflow_historical_sms_import"
        const val KEY_RANGE_START_MS = "range_start_ms"
        const val KEY_RANGE_END_MS = "range_end_ms"
        const val KEY_CHECKPOINT_ID = "checkpoint_id"
        const val KEY_IMPORTED_COUNT = "imported_count"
        const val KEY_DUPLICATE_COUNT = "duplicate_count"
        const val KEY_REVIEW_COUNT = "review_count"
        const val KEY_ERROR = "error"

        private const val BATCH_SIZE = 100
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

        fun enqueue(
            context: Context,
            rangeStartMs: Long,
            rangeEndMs: Long
        ) {
            val data: Data = workDataOf(
                KEY_RANGE_START_MS to rangeStartMs,
                KEY_RANGE_END_MS to rangeEndMs
            )
            val request = OneTimeWorkRequestBuilder<HistoricalSmsImportWorker>()
                .setInputData(data)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
