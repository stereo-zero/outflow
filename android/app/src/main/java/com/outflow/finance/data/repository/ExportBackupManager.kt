package com.outflow.finance.data.repository

import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.room.withTransaction
import com.outflow.domain.model.Account
import com.outflow.domain.model.Budget
import com.outflow.domain.model.Category
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.MerchantRule
import com.outflow.domain.model.SavingsGoal
import com.outflow.domain.model.Subscription
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionSource
import com.outflow.domain.model.TransactionStatus
import com.outflow.domain.model.TransactionType
import com.outflow.finance.core.database.OutflowDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Serializable
data class BackupPayloadV1(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val accounts: List<Account>,
    val categories: List<Category>,
    val transactions: List<Transaction>,
    val budgets: List<Budget>,
    val subscriptions: List<Subscription>,
    val savingsGoals: List<SavingsGoal>,
    val merchantRules: List<MerchantRule>,
    val transactionSources: List<TransactionSource> = emptyList()
)

@Serializable
data class EncryptedBackupEnvelopeV1(
    val schemaVersion: Int = 1,
    val format: String = "outflow-backup-v1",
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = BACKUP_PBKDF2_ITERATIONS,
    val cipher: String = "AES/GCM/NoPadding",
    val saltBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String
)

data class RestoreSummary(
    val accountsCount: Int,
    val categoriesCount: Int,
    val transactionsCount: Int,
    val budgetsCount: Int,
    val subscriptionsCount: Int,
    val savingsGoalsCount: Int,
    val merchantRulesCount: Int
)

private const val BACKUP_PBKDF2_ITERATIONS = 120_000
private const val BACKUP_MIN_ITERATIONS = 100_000
private const val BACKUP_MAX_ITERATIONS = 1_000_000
private const val BACKUP_MAX_BYTES = 25 * 1024 * 1024
private const val BACKUP_KEY_BITS = 256
private const val BACKUP_SALT_BYTES = 16
private const val BACKUP_IV_BYTES = 12
private const val BACKUP_GCM_TAG_BITS = 128

@Singleton
class ExportBackupManager @Inject constructor(
    private val database: OutflowDatabase,
    private val clockProvider: ClockProvider
) {
    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /**
     * Exports transactions as RFC 4180 CSV with spreadsheet formula-injection neutralization
     * (`=`, `+`, `-`, `@`, `\t`, `\r` prefixed with `'`).
     */
    suspend fun exportTransactionsCsv(
        outputStream: OutputStream,
        startEpochMs: Long? = null,
        endEpochMs: Long? = null
    ): Int = withContext(Dispatchers.IO) {
        val transactions = if (startEpochMs != null && endEpochMs != null) {
            database.transactionDao().getByDateRange(startEpochMs, endEpochMs)
        } else {
            database.transactionDao().getAll()
        }
        val categoriesById = database.categoryDao().getAll().associateBy { it.id }
        val accountsById = database.accountDao().getAll().associateBy { it.id }
        val zone = clockProvider.zoneId()
        val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

        val sb = StringBuilder()
        sb.appendLine(
            "Date,Merchant,Category,Account,Direction,Type,Amount (INR),Payment Method,Status,Reference,Reflection,Notes"
        )
        for (tx in transactions) {
            val dateStr = Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).format(formatter)
            val categoryName = categoriesById[tx.categoryId]?.name ?: tx.categoryId
            val accountName = accountsById[tx.accountId]?.displayName ?: tx.accountId
            val row = listOf(
                dateStr,
                tx.merchantName,
                categoryName,
                accountName,
                tx.direction.name,
                tx.transactionType.name,
                formatPaiseDecimal(tx.amountPaise),
                tx.paymentMethod.name,
                tx.transactionStatus.name,
                tx.referenceNumber.orEmpty(),
                tx.reflection?.name.orEmpty(),
                tx.notes
            ).joinToString(",") { escapeCsvCell(it) }
            sb.appendLine(row)
        }
        outputStream.write(sb.toString().toByteArray(Charsets.UTF_8))
        outputStream.flush()
        transactions.size
    }

    /**
     * Generates a branded multi-page Android PdfDocument financial report completely offline.
     */
    suspend fun exportReportPdf(
        outputStream: OutputStream,
        periodLabel: String,
        startEpochMs: Long,
        endEpochMs: Long
    ): Int = withContext(Dispatchers.IO) {
        val transactions = database.transactionDao().getByDateRange(startEpochMs, endEpochMs)
        val categoriesById = database.categoryDao().getAll().associateBy { it.id }
        val zone = clockProvider.zoneId()
        val dateFormatter = DateTimeFormatter.ofPattern("dd MMM yyyy")

        var totalIncomePaise = 0L
        var totalExpensePaise = 0L
        val categoryTotals = linkedMapOf<String, Long>()

        for (tx in transactions) {
            if (tx.transactionStatus == TransactionStatus.FAILED ||
                tx.transactionType == TransactionType.INTERNAL_TRANSFER ||
                tx.transactionType == TransactionType.CREDIT_CARD_REPAYMENT
            ) {
                continue
            }
            if (tx.direction == TransactionDirection.INCOME) {
                if (tx.transactionType == TransactionType.REFUND) {
                    totalExpensePaise = (totalExpensePaise - tx.amountPaise).coerceAtLeast(0L)
                } else {
                    totalIncomePaise += tx.amountPaise
                }
            } else {
                totalExpensePaise += tx.amountPaise
                val catName = categoriesById[tx.categoryId]?.name ?: "Others"
                categoryTotals[catName] = (categoryTotals[catName] ?: 0L) + tx.amountPaise
            }
        }

        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f

        val headerBgPaint = Paint().apply { color = Color.parseColor("#1A1926") }
        val accentPaint = Paint().apply { color = Color.parseColor("#FF710D") }
        val cardBgPaint = Paint().apply { color = Color.parseColor("#F5F4F8") }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E5E4EC")
            strokeWidth = 1f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CFCED9")
            textSize = 11f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1A1926")
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B2A38")
            textSize = 10f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6E6C80")
            textSize = 9.5f
        }
        val incomePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#11844E")
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val expensePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D73434")
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas

        // Branded Header Banner
        canvas.drawRoundRect(RectF(margin, margin, pageWidth - margin, margin + 84f), 14f, 14f, headerBgPaint)
        canvas.drawRoundRect(RectF(margin, margin, margin + 8f, margin + 84f), 4f, 4f, accentPaint)
        canvas.drawText("Outflow Financial Report", margin + 22f, margin + 34f, titlePaint)
        canvas.drawText("Period: $periodLabel", margin + 22f, margin + 56f, subtitlePaint)
        val generatedDate = Instant.ofEpochMilli(clockProvider.nowMillis()).atZone(zone).format(dateFormatter)
        canvas.drawText("Generated on $generatedDate  •  Local & Private", margin + 22f, margin + 72f, subtitlePaint)

        // Summary KPI Cards
        var y = margin + 104f
        val boxGap = 12f
        val boxWidth = (pageWidth - margin * 2 - boxGap * 2) / 3f
        val boxHeight = 58f

        fun drawKpi(index: Int, label: String, value: String, valuePaint: Paint) {
            val left = margin + index * (boxWidth + boxGap)
            canvas.drawRoundRect(RectF(left, y, left + boxWidth, y + boxHeight), 10f, 10f, cardBgPaint)
            canvas.drawText(label, left + 12f, y + 20f, mutedPaint)
            canvas.drawText(value, left + 12f, y + 42f, valuePaint)
        }

        drawKpi(0, "Total Income", formatRupeePdf(totalIncomePaise), incomePaint)
        drawKpi(1, "Total Expenses", formatRupeePdf(totalExpensePaise), expensePaint)
        drawKpi(2, "Net Flow", formatRupeePdf(totalIncomePaise - totalExpensePaise), sectionPaint)

        y += boxHeight + 24f

        // Top Categories
        if (categoryTotals.isNotEmpty()) {
            canvas.drawText("Spending by Category", margin, y, sectionPaint)
            y += 14f
            val sortedCats = categoryTotals.entries.sortedByDescending { it.value }.take(8)
            for ((name, amountPaise) in sortedCats) {
                canvas.drawText(name, margin, y + 10f, bodyPaint)
                canvas.drawText(formatRupeePdf(amountPaise), pageWidth - margin - 90f, y + 10f, bodyPaint)
                y += 16f
            }
            y += 12f
        }

        // Transactions Table Header
        fun drawTableHeader() {
            canvas.drawText("Transactions", margin, y, sectionPaint)
            y += 16f
            canvas.drawText("Date", margin, y, mutedPaint)
            canvas.drawText("Merchant", margin + 75f, y, mutedPaint)
            canvas.drawText("Category", margin + 255f, y, mutedPaint)
            canvas.drawText("Method", margin + 375f, y, mutedPaint)
            canvas.drawText("Amount", pageWidth - margin - 75f, y, mutedPaint)
            y += 6f
            canvas.drawLine(margin, y, pageWidth - margin, y, dividerPaint)
            y += 14f
        }

        drawTableHeader()

        for (tx in transactions) {
            if (y > pageHeight - margin - 24f) {
                document.finishPage(page)
                pageNumber += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = margin + 12f
                drawTableHeader()
            }
            val dateStr = Instant.ofEpochMilli(tx.occurredAtEpochMs).atZone(zone).format(dateFormatter)
            val catName = (categoriesById[tx.categoryId]?.name ?: "Others").take(18)
            val merchant = tx.merchantName.take(28)
            val sign = if (tx.direction == TransactionDirection.INCOME) "+" else "-"
            val amountStr = "$sign${formatRupeePdf(tx.amountPaise)}"

            canvas.drawText(dateStr, margin, y, bodyPaint)
            canvas.drawText(merchant, margin + 75f, y, bodyPaint)
            canvas.drawText(catName, margin + 255f, y, bodyPaint)
            canvas.drawText(tx.paymentMethod.name.take(10), margin + 375f, y, bodyPaint)
            canvas.drawText(amountStr, pageWidth - margin - 75f, y, bodyPaint)
            y += 16f
        }

        document.finishPage(page)
        try {
            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }
        transactions.size
    }

    /**
     * Exports all local financial data as a portable PBKDF2WithHmacSHA256 + AES/GCM/NoPadding
     * encrypted JSON v1 envelope (compatible with future iOS restore).
     */
    suspend fun exportEncryptedBackup(
        passphrase: String,
        outputStream: OutputStream
    ): BackupPayloadV1 = withContext(Dispatchers.IO) {
        require(passphrase.length >= 6) { "Backup passphrase must be at least 6 characters" }

        val payload = BackupPayloadV1(
            schemaVersion = 1,
            exportedAtEpochMs = clockProvider.nowMillis(),
            accounts = database.accountDao().getAll().map { it.toDomain() },
            categories = database.categoryDao().getAll().map { it.toDomain() },
            transactions = database.transactionDao().getAll().map { it.toDomain() },
            budgets = database.budgetDao().getAll().map { it.toDomain() },
            subscriptions = database.subscriptionDao().getAll().map { it.toDomain() },
            savingsGoals = database.savingsGoalDao().getAll().map { it.toDomain() },
            merchantRules = database.merchantRuleDao().getAll().map { it.toDomain() },
            transactionSources = database.transactionSourceDao().getAll().map { it.toDomain() }
        )

        val plaintextBytes = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val salt = ByteArray(BACKUP_SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(BACKUP_IV_BYTES).also { SecureRandom().nextBytes(it) }
        val chars = passphrase.toCharArray()
        val keyBytes = deriveBackupKey(chars, salt, BACKUP_PBKDF2_ITERATIONS)

        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(BACKUP_GCM_TAG_BITS, iv)
            )
            val ciphertext = cipher.doFinal(plaintextBytes)
            val envelope = EncryptedBackupEnvelopeV1(
                saltBase64 = Base64.getEncoder().encodeToString(salt),
                ivBase64 = Base64.getEncoder().encodeToString(iv),
                ciphertextBase64 = Base64.getEncoder().encodeToString(ciphertext)
            )
            outputStream.write(json.encodeToString(envelope).toByteArray(Charsets.UTF_8))
            outputStream.flush()
            payload
        } finally {
            chars.fill('\u0000')
            keyBytes.fill(0)
            plaintextBytes.fill(0)
        }
    }

    /**
     * Decrypts and atomically restores a portable Outflow v1 encrypted backup.
     */
    suspend fun restoreEncryptedBackup(
        passphrase: String,
        inputStream: InputStream
    ): RestoreSummary = withContext(Dispatchers.IO) {
        val rawBytes = readBoundedBytes(inputStream, BACKUP_MAX_BYTES)
        val rawEnvelope = rawBytes.toString(Charsets.UTF_8)
        val envelope = json.decodeFromString<EncryptedBackupEnvelopeV1>(rawEnvelope)
        require(
            envelope.schemaVersion == 1 &&
                envelope.format == "outflow-backup-v1" &&
                envelope.kdf == "PBKDF2WithHmacSHA256" &&
                envelope.cipher == "AES/GCM/NoPadding" &&
                envelope.iterations in BACKUP_MIN_ITERATIONS..BACKUP_MAX_ITERATIONS
        ) {
            "Unsupported backup format or invalid cryptographic parameters"
        }

        val salt = Base64.getDecoder().decode(envelope.saltBase64)
        val iv = Base64.getDecoder().decode(envelope.ivBase64)
        val ciphertext = Base64.getDecoder().decode(envelope.ciphertextBase64)
        require(salt.size >= BACKUP_SALT_BYTES && iv.size == BACKUP_IV_BYTES && ciphertext.size >= BACKUP_GCM_TAG_BITS / 8) {
            "Malformed encrypted backup parameters"
        }
        val chars = passphrase.toCharArray()
        val keyBytes = deriveBackupKey(chars, salt, envelope.iterations)

        val payload = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(BACKUP_GCM_TAG_BITS, iv)
            )
            val plaintext = cipher.doFinal(ciphertext)
            try {
                json.decodeFromString<BackupPayloadV1>(plaintext.toString(Charsets.UTF_8))
            } finally {
                plaintext.fill(0)
            }
        } finally {
            chars.fill('\u0000')
            keyBytes.fill(0)
        }

        validateRestoredPayload(payload)

        database.withTransaction {
            // Clear existing tables in reverse FK dependency order
            database.duplicateCandidateDao().deleteAll()
            database.transactionSourceDao().deleteAll()
            database.alertHistoryDao().deleteAll()
            database.importCheckpointDao().deleteAll()
            database.savingsGoalDao().deleteAllContributions()
            database.savingsGoalDao().deleteAll()
            database.subscriptionDao().deleteAll()
            database.merchantRuleDao().deleteAll()
            database.budgetDao().deleteAll()
            database.transactionDao().deleteAll()
            database.accountDao().deleteAllSnapshots()
            database.accountDao().deleteAll()
            database.categoryDao().deleteAll()

            // Restore in topological FK order
            database.categoryDao().upsertAll(payload.categories.map { it.toEntity() })
            database.accountDao().upsertAll(payload.accounts.map { it.toEntity() })
            database.transactionDao().upsertAll(payload.transactions.map { it.toEntity() })
            database.transactionSourceDao().upsertAll(payload.transactionSources.map { it.toEntity() })
            database.budgetDao().upsertAll(payload.budgets.map { it.toEntity() })
            database.merchantRuleDao().upsertAll(payload.merchantRules.map { it.toEntity() })
            database.subscriptionDao().upsertAll(payload.subscriptions.map { it.toEntity() })
            database.savingsGoalDao().upsertAll(payload.savingsGoals.map { it.toEntity() })
        }

        RestoreSummary(
            accountsCount = payload.accounts.size,
            categoriesCount = payload.categories.size,
            transactionsCount = payload.transactions.size,
            budgetsCount = payload.budgets.size,
            subscriptionsCount = payload.subscriptions.size,
            savingsGoalsCount = payload.savingsGoals.size,
            merchantRulesCount = payload.merchantRules.size
        )
    }

    private fun deriveBackupKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, BACKUP_KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun readBoundedBytes(inputStream: InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = inputStream.read(buffer)
            if (read == -1) break
            total += read
            require(total <= maxBytes) { "Backup file exceeds maximum safe size (${maxBytes / (1024 * 1024)} MB)" }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun validateRestoredPayload(payload: BackupPayloadV1) {
        require(payload.schemaVersion == 1) { "Unsupported backup payload version" }
        require(payload.transactions.all { it.id.isNotBlank() && it.amountPaise >= 0L && it.merchantName.length <= 512 && it.notes.length <= 2048 }) {
            "Backup contains invalid transaction fields"
        }
        require(payload.budgets.all { it.id.isNotBlank() && it.limitPaise >= 0L }) {
            "Backup contains invalid budget fields"
        }
        require(payload.subscriptions.all { it.id.isNotBlank() && it.amountPaise >= 0L }) {
            "Backup contains invalid subscription fields"
        }
        require(payload.savingsGoals.all { it.id.isNotBlank() && it.targetPaise >= 0L && it.allocatedPaise >= 0L }) {
            "Backup contains invalid savings goal fields"
        }
    }

    companion object {
        private val FORMULA_PREFIXES = charArrayOf('=', '+', '-', '@', '\t', '\r')

        internal fun escapeCsvCell(raw: String): String {
            val trimmedLeading = raw.trimStart(' ')
            val hasFormulaPrefix = (trimmedLeading.isNotEmpty() && trimmedLeading[0] in FORMULA_PREFIXES) ||
                (raw.isNotEmpty() && raw[0] in FORMULA_PREFIXES)
            val neutralized = if (hasFormulaPrefix) "'$raw" else raw
            val needsQuoting = neutralized.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
            return if (needsQuoting) {
                "\"${neutralized.replace("\"", "\"\"")}\""
            } else {
                neutralized
            }
        }

        private fun formatPaiseDecimal(paise: Long): String {
            val sign = if (paise < 0L) "-" else ""
            val absPaise = abs(paise)
            val rupees = absPaise / 100L
            val rem = absPaise % 100L
            return "$sign$rupees.${rem.toString().padStart(2, '0')}"
        }

        private fun formatRupeePdf(paise: Long): String {
            val sign = if (paise < 0L) "-" else ""
            val absPaise = abs(paise)
            val rupees = absPaise / 100L
            val rem = absPaise % 100L
            val grouped = formatIndianInteger(rupees)
            return if (rem == 0L) {
                "${sign}Rs. $grouped"
            } else {
                "${sign}Rs. $grouped.${rem.toString().padStart(2, '0')}"
            }
        }

        private fun formatIndianInteger(value: Long): String {
            val s = value.toString()
            if (s.length <= 3) return s
            val lastThree = s.takeLast(3)
            val rest = s.dropLast(3)
            val groupedRest = rest.reversed().chunked(2).joinToString(",").reversed()
            return "$groupedRest,$lastThree"
        }
    }
}
