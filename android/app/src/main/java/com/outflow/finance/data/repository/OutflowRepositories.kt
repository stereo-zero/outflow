package com.outflow.finance.data.repository

import androidx.room.withTransaction
import com.outflow.domain.model.Account
import com.outflow.domain.model.BalanceSource
import com.outflow.domain.model.Budget
import com.outflow.domain.model.Category
import com.outflow.domain.model.CategoryType
import com.outflow.domain.model.DuplicateCandidate
import com.outflow.domain.model.MerchantRule
import com.outflow.domain.model.SavingsGoal
import com.outflow.domain.model.Subscription
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionSource
import com.outflow.domain.model.VerificationStatus
import com.outflow.finance.core.database.AccountBalanceSnapshotEntity
import com.outflow.finance.core.database.AccountDao
import com.outflow.finance.core.database.AccountEntity
import com.outflow.finance.core.database.BudgetDao
import com.outflow.finance.core.database.BudgetEntity
import com.outflow.finance.core.database.CategoryDao
import com.outflow.finance.core.database.CategoryEntity
import com.outflow.finance.core.database.DatabaseSeeder
import com.outflow.finance.core.database.DuplicateCandidateDao
import com.outflow.finance.core.database.DuplicateCandidateEntity
import com.outflow.finance.core.database.GoalContributionEntity
import com.outflow.finance.core.database.MerchantRuleDao
import com.outflow.finance.core.database.MerchantRuleEntity
import com.outflow.finance.core.database.OutflowDatabase
import com.outflow.finance.core.database.SavingsGoalDao
import com.outflow.finance.core.database.SavingsGoalEntity
import com.outflow.finance.core.database.SubscriptionDao
import com.outflow.finance.core.database.SubscriptionEntity
import com.outflow.finance.core.database.TransactionDao
import com.outflow.finance.core.database.TransactionEntity
import com.outflow.finance.core.database.TransactionSourceDao
import com.outflow.finance.core.database.TransactionSourceEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

// ---- Entity <-> Domain Mappers ----

fun TransactionEntity.toDomain(): Transaction = Transaction(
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

fun Transaction.toEntity(): TransactionEntity = TransactionEntity(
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

fun AccountEntity.toDomain(): Account = Account(
    id = id,
    displayName = displayName,
    bankName = bankName,
    maskedAccountNumber = maskedAccountNumber,
    accountType = accountType,
    openingBalancePaise = openingBalancePaise,
    openingBalanceAtEpochMs = openingBalanceAtEpochMs,
    reportedBalancePaise = reportedBalancePaise,
    reportedBalanceAtEpochMs = reportedBalanceAtEpochMs,
    currencyCode = currencyCode,
    colorHex = colorHex,
    iconKey = iconKey,
    includedInTotals = includedInTotals,
    isArchived = isArchived
)

fun Account.toEntity(): AccountEntity = AccountEntity(
    id = id,
    displayName = displayName,
    bankName = bankName,
    maskedAccountNumber = maskedAccountNumber,
    accountType = accountType,
    openingBalancePaise = openingBalancePaise,
    openingBalanceAtEpochMs = openingBalanceAtEpochMs,
    reportedBalancePaise = reportedBalancePaise,
    reportedBalanceAtEpochMs = reportedBalanceAtEpochMs,
    currencyCode = currencyCode,
    colorHex = colorHex,
    iconKey = iconKey,
    includedInTotals = includedInTotals,
    isArchived = isArchived
)

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    name = name,
    categoryType = categoryType,
    iconKey = iconKey,
    colorHex = colorHex,
    isCustom = isCustom,
    isArchived = isArchived
)

fun Category.toEntity(): CategoryEntity = CategoryEntity(
    id = id,
    name = name,
    categoryType = categoryType,
    iconKey = iconKey,
    colorHex = colorHex,
    isCustom = isCustom,
    isArchived = isArchived
)

fun BudgetEntity.toDomain(): Budget = Budget(
    id = id,
    categoryId = categoryId,
    periodStartEpochMs = periodStartEpochMs,
    periodEndEpochMs = periodEndEpochMs,
    limitPaise = limitPaise,
    rolloverEnabled = rolloverEnabled,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun Budget.toEntity(): BudgetEntity = BudgetEntity(
    id = id,
    categoryId = categoryId,
    periodStartEpochMs = periodStartEpochMs,
    periodEndEpochMs = periodEndEpochMs,
    limitPaise = limitPaise,
    rolloverEnabled = rolloverEnabled,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun TransactionSourceEntity.toDomain(): TransactionSource = TransactionSource(
    id = id,
    transactionId = transactionId,
    sourceType = sourceType,
    sourceIdentifier = sourceIdentifier,
    sourceEventFingerprint = sourceEventFingerprint,
    receivedAtEpochMs = receivedAtEpochMs,
    extractionConfidence = extractionConfidence,
    parserVersion = parserVersion
)

fun TransactionSource.toEntity(): TransactionSourceEntity = TransactionSourceEntity(
    id = id,
    transactionId = transactionId,
    sourceType = sourceType,
    sourceIdentifier = sourceIdentifier,
    sourceEventFingerprint = sourceEventFingerprint,
    receivedAtEpochMs = receivedAtEpochMs,
    extractionConfidence = extractionConfidence,
    parserVersion = parserVersion
)

fun MerchantRuleEntity.toDomain(): MerchantRule = MerchantRule(
    id = id,
    merchantPattern = merchantPattern,
    normalizedMerchant = normalizedMerchant,
    categoryId = categoryId,
    priority = priority,
    createdAtEpochMs = createdAtEpochMs
)

fun MerchantRule.toEntity(): MerchantRuleEntity = MerchantRuleEntity(
    id = id,
    merchantPattern = merchantPattern,
    normalizedMerchant = normalizedMerchant,
    categoryId = categoryId,
    priority = priority,
    createdAtEpochMs = createdAtEpochMs
)

fun SubscriptionEntity.toDomain(): Subscription = Subscription(
    id = id,
    merchantName = merchantName,
    amountPaise = amountPaise,
    frequency = frequency,
    lastPaymentAtEpochMs = lastPaymentAtEpochMs,
    nextExpectedPaymentAtEpochMs = nextExpectedPaymentAtEpochMs,
    confirmationStatus = confirmationStatus,
    isActive = isActive
)

fun Subscription.toEntity(): SubscriptionEntity = SubscriptionEntity(
    id = id,
    merchantName = merchantName,
    amountPaise = amountPaise,
    frequency = frequency,
    lastPaymentAtEpochMs = lastPaymentAtEpochMs,
    nextExpectedPaymentAtEpochMs = nextExpectedPaymentAtEpochMs,
    confirmationStatus = confirmationStatus,
    isActive = isActive
)

fun SavingsGoalEntity.toDomain(): SavingsGoal = SavingsGoal(
    id = id,
    name = name,
    targetPaise = targetPaise,
    allocatedPaise = allocatedPaise,
    targetDateIso = targetDateIso,
    iconKey = iconKey,
    colorHex = colorHex
)

fun SavingsGoal.toEntity(): SavingsGoalEntity = SavingsGoalEntity(
    id = id,
    name = name,
    targetPaise = targetPaise,
    allocatedPaise = allocatedPaise,
    targetDateIso = targetDateIso,
    iconKey = iconKey,
    colorHex = colorHex
)

fun DuplicateCandidateEntity.toDomain(): DuplicateCandidate = DuplicateCandidate(
    id = id,
    primaryTransactionId = primaryTransactionId,
    candidateTransactionId = candidateTransactionId,
    confidenceScore = confidenceScore,
    reason = reason,
    createdAtEpochMs = createdAtEpochMs,
    resolved = resolved
)

fun DuplicateCandidate.toEntity(): DuplicateCandidateEntity = DuplicateCandidateEntity(
    id = id,
    primaryTransactionId = primaryTransactionId,
    candidateTransactionId = candidateTransactionId,
    confidenceScore = confidenceScore,
    reason = reason,
    createdAtEpochMs = createdAtEpochMs,
    resolved = resolved
)

// ---- Repositories ----

@Singleton
class TransactionRepository @Inject constructor(
    private val database: OutflowDatabase,
    private val transactionDao: TransactionDao,
    private val transactionSourceDao: TransactionSourceDao,
    private val databaseSeeder: DatabaseSeeder
) {
    fun observeAll(): Flow<List<Transaction>> =
        transactionDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeRecent(limit: Int = 10): Flow<List<Transaction>> =
        transactionDao.observeRecent(limit).map { list -> list.map { it.toDomain() } }

    fun observeByDateRange(startEpochMs: Long, endEpochMs: Long): Flow<List<Transaction>> =
        transactionDao.observeByDateRange(startEpochMs, endEpochMs)
            .map { list -> list.map { it.toDomain() } }

    fun observeByAccount(accountId: String): Flow<List<Transaction>> =
        transactionDao.observeByAccount(accountId).map { list -> list.map { it.toDomain() } }

    fun observeByCategory(categoryId: String): Flow<List<Transaction>> =
        transactionDao.observeByCategory(categoryId).map { list -> list.map { it.toDomain() } }

    fun observeById(id: String): Flow<Transaction?> =
        transactionDao.observeById(id).map { it?.toDomain() }

    fun searchAndFilter(
        query: String = "",
        categoryId: String? = null,
        accountId: String? = null,
        direction: TransactionDirection? = null,
        startEpochMs: Long? = null,
        endEpochMs: Long? = null
    ): Flow<List<Transaction>> =
        transactionDao.searchAndFilter(
            query = query.trim(),
            categoryId = categoryId,
            accountId = accountId,
            direction = direction,
            startEpochMs = startEpochMs,
            endEpochMs = endEpochMs
        ).map { list -> list.map { it.toDomain() } }

    suspend fun getById(id: String): Transaction? = transactionDao.getById(id)?.toDomain()

    suspend fun getAll(): List<Transaction> = transactionDao.getAll().map { it.toDomain() }

    suspend fun getByDateRange(startEpochMs: Long, endEpochMs: Long): List<Transaction> =
        transactionDao.getByDateRange(startEpochMs, endEpochMs).map { it.toDomain() }

    suspend fun getByReferenceNumber(referenceNumber: String): Transaction? =
        transactionDao.getByReferenceNumber(referenceNumber)?.toDomain()

    suspend fun upsert(transaction: Transaction) {
        transactionDao.upsert(transaction.toEntity())
    }

    suspend fun upsertAll(transactions: List<Transaction>) {
        transactionDao.upsertAll(transactions.map { it.toEntity() })
    }

    suspend fun upsertWithSource(transaction: Transaction, source: TransactionSource): Boolean =
        transactionDao.upsertTransactionWithSource(transaction.toEntity(), source.toEntity())

    suspend fun existsBySourceFingerprint(fingerprint: String): Boolean =
        transactionSourceDao.existsByFingerprint(fingerprint)

    suspend fun attachSource(source: TransactionSource): Boolean =
        transactionSourceDao.insertIgnore(source.toEntity()) != -1L

    suspend fun deleteById(id: String) {
        transactionDao.deleteById(id)
    }

    /**
     * Full privacy wipe of all financial records in the encrypted database.
     * Re-seeds baseline categories and default accounts by default so the app remains usable.
     */
    suspend fun clearAllData(reseedDefaults: Boolean = true) {
        database.withTransaction {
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
            if (reseedDefaults) {
                databaseSeeder.seedIfEmpty()
            }
        }
    }
}

@Singleton
class AccountRepository @Inject constructor(
    private val accountDao: AccountDao
) {
    fun observeActive(): Flow<List<Account>> =
        accountDao.observeActive().map { list -> list.map { it.toDomain() } }

    fun observeAll(): Flow<List<Account>> =
        accountDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<Account> = accountDao.getAll().map { it.toDomain() }

    suspend fun getById(id: String): Account? = accountDao.getById(id)?.toDomain()

    suspend fun upsert(account: Account) {
        accountDao.upsert(account.toEntity())
    }

    suspend fun updateReportedBalance(
        accountId: String,
        balancePaise: Long,
        timestampMs: Long,
        balanceSource: BalanceSource = BalanceSource.REPORTED
    ) {
        accountDao.updateReportedBalance(accountId, balancePaise, timestampMs)
        accountDao.upsertSnapshot(
            AccountBalanceSnapshotEntity(
                id = UUID.randomUUID().toString(),
                accountId = accountId,
                balancePaise = balancePaise,
                balanceSource = balanceSource,
                capturedAtEpochMs = timestampMs
            )
        )
    }

    suspend fun deleteById(id: String) {
        accountDao.deleteById(id)
    }
}

@Singleton
class CategoryRepository @Inject constructor(
    private val categoryDao: CategoryDao
) {
    fun observeActive(): Flow<List<Category>> =
        categoryDao.observeActive().map { list -> list.map { it.toDomain() } }

    fun observeAll(): Flow<List<Category>> =
        categoryDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeByType(type: CategoryType): Flow<List<Category>> =
        categoryDao.observeByType(type).map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<Category> = categoryDao.getAll().map { it.toDomain() }

    suspend fun getById(id: String): Category? = categoryDao.getById(id)?.toDomain()

    suspend fun upsert(category: Category) {
        categoryDao.upsert(category.toEntity())
    }

    suspend fun deleteById(id: String) {
        categoryDao.deleteById(id)
    }
}

@Singleton
class BudgetRepository @Inject constructor(
    private val budgetDao: BudgetDao
) {
    fun observeAll(): Flow<List<Budget>> =
        budgetDao.observeAll().map { list -> list.map { it.toDomain() } }

    fun observeForPeriod(startEpochMs: Long, endEpochMs: Long): Flow<List<Budget>> =
        budgetDao.observeForPeriod(startEpochMs, endEpochMs)
            .map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<Budget> = budgetDao.getAll().map { it.toDomain() }

    suspend fun getById(id: String): Budget? = budgetDao.getById(id)?.toDomain()

    suspend fun getActiveOverallBudget(atEpochMs: Long): Budget? =
        budgetDao.getActiveOverallBudget(atEpochMs)?.toDomain()

    suspend fun upsert(budget: Budget) {
        budgetDao.upsert(budget.toEntity())
    }

    suspend fun deleteById(id: String) {
        budgetDao.deleteById(id)
    }
}

@Singleton
class SubscriptionRepository @Inject constructor(
    private val subscriptionDao: SubscriptionDao
) {
    fun observeActive(): Flow<List<Subscription>> =
        subscriptionDao.observeActive().map { list -> list.map { it.toDomain() } }

    fun observeAll(): Flow<List<Subscription>> =
        subscriptionDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<Subscription> = subscriptionDao.getAll().map { it.toDomain() }

    suspend fun getById(id: String): Subscription? = subscriptionDao.getById(id)?.toDomain()

    suspend fun upsert(subscription: Subscription) {
        subscriptionDao.upsert(subscription.toEntity())
    }

    suspend fun deleteById(id: String) {
        subscriptionDao.deleteById(id)
    }
}

@Singleton
class SavingsGoalRepository @Inject constructor(
    private val savingsGoalDao: SavingsGoalDao
) {
    fun observeAll(): Flow<List<SavingsGoal>> =
        savingsGoalDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<SavingsGoal> = savingsGoalDao.getAll().map { it.toDomain() }

    suspend fun getById(id: String): SavingsGoal? = savingsGoalDao.getById(id)?.toDomain()

    suspend fun upsert(goal: SavingsGoal) {
        savingsGoalDao.upsert(goal.toEntity())
    }

    suspend fun allocateFunds(
        goalId: String,
        amountPaise: Long,
        contributedAtEpochMs: Long,
        note: String = ""
    ) {
        require(amountPaise > 0L) { "Allocation amount must be positive" }
        savingsGoalDao.allocateFunds(
            GoalContributionEntity(
                id = UUID.randomUUID().toString(),
                goalId = goalId,
                amountPaise = amountPaise,
                contributedAtEpochMs = contributedAtEpochMs,
                note = note
            )
        )
    }

    fun observeContributions(goalId: String): Flow<List<GoalContributionEntity>> =
        savingsGoalDao.observeContributions(goalId)

    suspend fun deleteById(id: String) {
        savingsGoalDao.deleteById(id)
    }
}

@Singleton
class MerchantRuleRepository @Inject constructor(
    private val merchantRuleDao: MerchantRuleDao
) {
    fun observeAll(): Flow<List<MerchantRule>> =
        merchantRuleDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<MerchantRule> = merchantRuleDao.getAll().map { it.toDomain() }

    suspend fun upsert(rule: MerchantRule) {
        merchantRuleDao.upsert(rule.toEntity())
    }

    suspend fun deleteById(id: String) {
        merchantRuleDao.deleteById(id)
    }
}

@Singleton
class DuplicateReviewRepository @Inject constructor(
    private val database: OutflowDatabase,
    private val duplicateCandidateDao: DuplicateCandidateDao,
    private val transactionDao: TransactionDao
) {
    fun observeUnresolved(): Flow<List<DuplicateCandidate>> =
        duplicateCandidateDao.observeUnresolved().map { list -> list.map { it.toDomain() } }

    fun observeAll(): Flow<List<DuplicateCandidate>> =
        duplicateCandidateDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getAll(): List<DuplicateCandidate> =
        duplicateCandidateDao.getAll().map { it.toDomain() }

    suspend fun upsert(candidate: DuplicateCandidate) {
        duplicateCandidateDao.upsert(candidate.toEntity())
    }

    suspend fun markResolved(id: String) {
        duplicateCandidateDao.markResolved(id)
    }

    suspend fun mergeDuplicate(candidateId: String) {
        database.withTransaction {
            val candidate = duplicateCandidateDao.getById(candidateId) ?: return@withTransaction
            duplicateCandidateDao.markResolved(candidateId)
            transactionDao.deleteById(candidate.candidateTransactionId)
        }
    }

    suspend fun keepBoth(candidateId: String) {
        database.withTransaction {
            val candidate = duplicateCandidateDao.getById(candidateId) ?: return@withTransaction
            duplicateCandidateDao.markResolved(candidateId)
            val tx = transactionDao.getById(candidate.candidateTransactionId)
            if (tx != null && tx.verificationStatus == VerificationStatus.NEEDS_REVIEW) {
                transactionDao.upsert(tx.copy(verificationStatus = VerificationStatus.VERIFIED))
            }
        }
    }

    suspend fun deleteById(id: String) {
        duplicateCandidateDao.deleteById(id)
    }
}
