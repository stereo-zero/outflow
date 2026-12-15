package com.outflow.finance.receiver

import com.outflow.domain.dedup.CandidateTransactionContext
import com.outflow.domain.dedup.DeduplicationOutcome
import com.outflow.domain.dedup.DeterministicDeduplicator
import com.outflow.domain.dedup.ExistingTransactionRecord
import com.outflow.domain.dedup.TransferRefundDetector
import com.outflow.domain.model.AccountType
import com.outflow.domain.model.BalanceSource
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.MerchantRule
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionStatus
import com.outflow.domain.model.TransactionType
import com.outflow.domain.model.VerificationStatus
import com.outflow.domain.parser.ParsedTransaction
import com.outflow.finance.core.database.AccountBalanceSnapshotEntity
import com.outflow.finance.core.database.AccountDao
import com.outflow.finance.core.database.AccountEntity
import com.outflow.finance.core.database.DatabaseSeeder
import com.outflow.finance.core.database.DuplicateCandidateDao
import com.outflow.finance.core.database.DuplicateCandidateEntity
import com.outflow.finance.core.database.MerchantRuleDao
import com.outflow.finance.core.database.TransactionDao
import com.outflow.finance.core.database.TransactionEntity
import com.outflow.finance.core.database.TransactionSourceDao
import com.outflow.finance.core.database.TransactionSourceEntity
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface IngestionOutcome {
    data class Imported(val transactionId: String) : IngestionOutcome
    data class NeedsReview(val transactionId: String) : IngestionOutcome
    data object Duplicate : IngestionOutcome
}

@Singleton
class TransactionIngestionCoordinator @Inject constructor(
    private val databaseSeeder: DatabaseSeeder,
    private val transactionDao: TransactionDao,
    private val transactionSourceDao: TransactionSourceDao,
    private val accountDao: AccountDao,
    private val merchantRuleDao: MerchantRuleDao,
    private val duplicateCandidateDao: DuplicateCandidateDao,
    private val clockProvider: ClockProvider
) {
    suspend fun loadUserRules(): List<MerchantRule> =
        merchantRuleDao.getAll().map { entity ->
            MerchantRule(
                id = entity.id,
                merchantPattern = entity.merchantPattern,
                normalizedMerchant = entity.normalizedMerchant,
                categoryId = entity.categoryId,
                priority = entity.priority,
                createdAtEpochMs = entity.createdAtEpochMs
            )
        }

    suspend fun ingest(parsed: ParsedTransaction): IngestionOutcome {
        databaseSeeder.seedIfEmpty()

        if (transactionDao.existsBySourceFingerprint(parsed.sourceEventFingerprint)) {
            return IngestionOutcome.Duplicate
        }

        val accountId = resolveAccountId(parsed)
        val nowMs = clockProvider.nowMillis()

        val windowMs = 15L * 60L * 1000L
        val nearbyEntities = transactionDao.getByDateRange(
            startEpochMs = parsed.occurredAtEpochMs - windowMs,
            endEpochMs = parsed.occurredAtEpochMs + windowMs
        )
        val sourcesByTx = transactionSourceDao.getAll().groupBy { it.transactionId }

        val existingRecords = nearbyEntities.flatMap { entity ->
            val domainTx = entity.toDomain()
            val txSources = sourcesByTx[entity.id].orEmpty()
            if (txSources.isEmpty()) {
                listOf(ExistingTransactionRecord(transaction = domainTx))
            } else {
                txSources.map { src ->
                    ExistingTransactionRecord(
                        transaction = domainTx,
                        sourceType = src.sourceType,
                        sourceIdentifier = src.sourceIdentifier,
                        sourceEventFingerprint = src.sourceEventFingerprint
                    )
                }
            }
        }

        val candidateContext = CandidateTransactionContext(
            amountPaise = parsed.amountPaise,
            direction = parsed.direction,
            normalizedMerchant = parsed.normalizedMerchant,
            occurredAtEpochMs = parsed.occurredAtEpochMs,
            referenceNumber = parsed.referenceNumber,
            sourceType = parsed.sourceType,
            sourceIdentifier = parsed.sourceIdentifier,
            sourceEventFingerprint = parsed.sourceEventFingerprint
        )

        return when (val outcome = DeterministicDeduplicator.evaluate(candidateContext, existingRecords)) {
            is DeduplicationOutcome.ConfidentDuplicate -> {
                transactionSourceDao.insertIgnore(
                    TransactionSourceEntity(
                        id = UUID.randomUUID().toString(),
                        transactionId = outcome.matchedTransactionId,
                        sourceType = parsed.sourceType,
                        sourceIdentifier = parsed.sourceIdentifier,
                        sourceEventFingerprint = parsed.sourceEventFingerprint,
                        receivedAtEpochMs = nowMs,
                        extractionConfidence = parsed.extractionConfidence
                    )
                )
                updateReportedBalanceIfPresent(accountId, parsed)
                IngestionOutcome.Duplicate
            }

            is DeduplicationOutcome.UncertainDuplicate -> {
                val txId = UUID.randomUUID().toString()
                val entity = parsed.toEntity(
                    id = txId,
                    accountId = accountId,
                    verificationStatus = VerificationStatus.NEEDS_REVIEW,
                    nowMs = nowMs
                )
                val source = TransactionSourceEntity(
                    id = UUID.randomUUID().toString(),
                    transactionId = txId,
                    sourceType = parsed.sourceType,
                    sourceIdentifier = parsed.sourceIdentifier,
                    sourceEventFingerprint = parsed.sourceEventFingerprint,
                    receivedAtEpochMs = nowMs,
                    extractionConfidence = parsed.extractionConfidence
                )
                val inserted = transactionDao.upsertTransactionWithSource(entity, source)
                if (!inserted) return IngestionOutcome.Duplicate

                duplicateCandidateDao.upsert(
                    DuplicateCandidateEntity(
                        id = UUID.randomUUID().toString(),
                        primaryTransactionId = outcome.matchedTransactionId,
                        candidateTransactionId = txId,
                        confidenceScore = outcome.confidence,
                        reason = outcome.reason,
                        createdAtEpochMs = nowMs,
                        resolved = false
                    )
                )
                updateReportedBalanceIfPresent(accountId, parsed)
                IngestionOutcome.NeedsReview(txId)
            }

            DeduplicationOutcome.Independent -> {
                val txId = UUID.randomUUID().toString()
                val entity = parsed.toEntity(
                    id = txId,
                    accountId = accountId,
                    verificationStatus = VerificationStatus.AUTO_DETECTED,
                    nowMs = nowMs
                )
                val source = TransactionSourceEntity(
                    id = UUID.randomUUID().toString(),
                    transactionId = txId,
                    sourceType = parsed.sourceType,
                    sourceIdentifier = parsed.sourceIdentifier,
                    sourceEventFingerprint = parsed.sourceEventFingerprint,
                    receivedAtEpochMs = nowMs,
                    extractionConfidence = parsed.extractionConfidence
                )
                val inserted = transactionDao.upsertTransactionWithSource(entity, source)
                if (!inserted) return IngestionOutcome.Duplicate

                updateReportedBalanceIfPresent(accountId, parsed)
                detectAndLinkTransferOrRefund(entity, nowMs)
                IngestionOutcome.Imported(txId)
            }
        }
    }

    private suspend fun resolveAccountId(parsed: ParsedTransaction): String {
        val accounts = accountDao.getAll().filter { !it.isArchived }
        val masked = parsed.maskedAccountNumber?.trim().orEmpty()
        val bank = parsed.bankName?.trim().orEmpty()

        if (masked.isNotEmpty()) {
            accounts.firstOrNull {
                it.maskedAccountNumber.equals(masked, ignoreCase = true)
            }?.let { return it.id }
        }
        if (bank.isNotEmpty()) {
            accounts.firstOrNull {
                it.bankName.equals(bank, ignoreCase = true) ||
                    it.displayName.contains(bank, ignoreCase = true)
            }?.let { return it.id }
        }

        if (bank.isNotEmpty() && masked.isNotEmpty()) {
            val newId = "acc_${bank.lowercase().replace(Regex("[^a-z0-9]"), "_")}_${masked.lowercase()}"
            val existing = accountDao.getById(newId)
            if (existing != null) return existing.id
            val nowMs = clockProvider.nowMillis()
            accountDao.upsert(
                AccountEntity(
                    id = newId,
                    displayName = "$bank $masked",
                    bankName = bank,
                    maskedAccountNumber = masked,
                    accountType = AccountType.SAVINGS,
                    openingBalancePaise = 0L,
                    openingBalanceAtEpochMs = nowMs,
                    reportedBalancePaise = parsed.reportedBalancePaise,
                    reportedBalanceAtEpochMs = if (parsed.reportedBalancePaise != null) parsed.occurredAtEpochMs else null,
                    currencyCode = "INR",
                    colorHex = "#3085F5",
                    iconKey = "account_balance",
                    includedInTotals = true,
                    isArchived = false
                )
            )
            return newId
        }

        return accounts.firstOrNull { it.id == DatabaseSeeder.DEFAULT_BANK_ACCOUNT_ID }?.id
            ?: accounts.firstOrNull()?.id
            ?: DatabaseSeeder.DEFAULT_BANK_ACCOUNT_ID
    }

    private suspend fun updateReportedBalanceIfPresent(accountId: String, parsed: ParsedTransaction) {
        val balance = parsed.reportedBalancePaise ?: return
        val account = accountDao.getById(accountId) ?: return
        val lastReportedAt = account.reportedBalanceAtEpochMs ?: 0L
        if (parsed.occurredAtEpochMs >= lastReportedAt) {
            accountDao.updateReportedBalance(accountId, balance, parsed.occurredAtEpochMs)
        }
        accountDao.upsertSnapshot(
            AccountBalanceSnapshotEntity(
                id = UUID.randomUUID().toString(),
                accountId = accountId,
                balancePaise = balance,
                balanceSource = BalanceSource.REPORTED,
                capturedAtEpochMs = parsed.occurredAtEpochMs
            )
        )
    }

    private suspend fun detectAndLinkTransferOrRefund(entity: TransactionEntity, nowMs: Long) {
        val domainCandidate = entity.toDomain()
        val lookback30dMs = 30L * 24L * 60L * 60L * 1000L
        val recent = transactionDao.getByDateRange(
            startEpochMs = entity.occurredAtEpochMs - lookback30dMs,
            endEpochMs = entity.occurredAtEpochMs + 10L * 60L * 1000L
        ).map { it.toDomain() }

        val transfer = TransferRefundDetector.detectInternalTransfer(domainCandidate, recent)
        if (transfer != null) {
            val otherId = if (transfer.debitTransactionId == entity.id) {
                transfer.creditTransactionId
            } else {
                transfer.debitTransactionId
            }
            val other = transactionDao.getById(otherId)
            if (other != null) {
                transactionDao.upsert(
                    entity.copy(
                        transactionType = TransactionType.INTERNAL_TRANSFER,
                        categoryId = "cat_transfers",
                        linkedTransactionId = other.id,
                        updatedAtEpochMs = nowMs
                    )
                )
                if (!other.userModified) {
                    transactionDao.upsert(
                        other.copy(
                            transactionType = TransactionType.INTERNAL_TRANSFER,
                            categoryId = "cat_transfers",
                            linkedTransactionId = entity.id,
                            updatedAtEpochMs = nowMs
                        )
                    )
                }
            }
            return
        }

        val refund = TransferRefundDetector.detectRefund(domainCandidate, recent)
        if (refund != null) {
            val original = transactionDao.getById(refund.originalExpenseId)
            if (original != null) {
                transactionDao.upsert(
                    entity.copy(
                        transactionType = TransactionType.REFUND,
                        categoryId = "cat_refund",
                        linkedTransactionId = original.id,
                        updatedAtEpochMs = nowMs
                    )
                )
                if (!original.userModified) {
                    transactionDao.upsert(
                        original.copy(
                            linkedTransactionId = entity.id,
                            updatedAtEpochMs = nowMs
                        )
                    )
                }
            }
        }
    }

    private fun ParsedTransaction.toEntity(
        id: String,
        accountId: String,
        verificationStatus: VerificationStatus,
        nowMs: Long
    ): TransactionEntity = TransactionEntity(
        id = id,
        amountPaise = amountPaise,
        direction = direction,
        transactionType = transactionType,
        merchantName = normalizedMerchant.ifBlank { rawMerchant },
        normalizedMerchant = normalizedMerchant,
        categoryId = categoryId,
        accountId = accountId,
        paymentMethod = paymentMethod,
        occurredAtEpochMs = occurredAtEpochMs,
        referenceNumber = referenceNumber,
        reportedBalancePaise = reportedBalancePaise,
        notes = "",
        verificationStatus = verificationStatus,
        transactionStatus = TransactionStatus.COMPLETED,
        reflection = null,
        linkedTransactionId = null,
        createdAtEpochMs = nowMs,
        updatedAtEpochMs = nowMs,
        userModified = false
    )

    private fun TransactionEntity.toDomain(): Transaction = Transaction(
        id = id,
        amountPaise = amountPaise,
        direction = direction,
        transactionType = transactionType,
        merchantName = merchantName,
        normalizedMerchant = normalizedMerchant,
        categoryId = categoryId,
        accountId = accountId,
        paymentMethod = paymentMethod,
        occurredAtEpochMs = occurredAtEpochMs,
        referenceNumber = referenceNumber,
        reportedBalancePaise = reportedBalancePaise,
        notes = notes,
        verificationStatus = verificationStatus,
        transactionStatus = transactionStatus,
        reflection = reflection,
        linkedTransactionId = linkedTransactionId,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        userModified = userModified
    )
}
