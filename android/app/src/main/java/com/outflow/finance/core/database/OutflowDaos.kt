package com.outflow.finance.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.outflow.domain.model.CategoryType
import com.outflow.domain.model.SourceType
import com.outflow.domain.model.TransactionDirection
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY occurredAtEpochMs DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY occurredAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE occurredAtEpochMs >= :startEpochMs AND occurredAtEpochMs <= :endEpochMs
        ORDER BY occurredAtEpochMs DESC
        """
    )
    fun observeByDateRange(startEpochMs: Long, endEpochMs: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE accountId = :accountId ORDER BY occurredAtEpochMs DESC")
    fun observeByAccount(accountId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE categoryId = :categoryId ORDER BY occurredAtEpochMs DESC")
    fun observeByCategory(categoryId: String): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE (:query = '' OR merchantName LIKE '%' || :query || '%' OR normalizedMerchant LIKE '%' || :query || '%' OR notes LIKE '%' || :query || '%')
          AND (:categoryId IS NULL OR categoryId = :categoryId)
          AND (:accountId IS NULL OR accountId = :accountId)
          AND (:direction IS NULL OR direction = :direction)
          AND (:startEpochMs IS NULL OR occurredAtEpochMs >= :startEpochMs)
          AND (:endEpochMs IS NULL OR occurredAtEpochMs <= :endEpochMs)
        ORDER BY occurredAtEpochMs DESC
        """
    )
    fun searchAndFilter(
        query: String = "",
        categoryId: String? = null,
        accountId: String? = null,
        direction: TransactionDirection? = null,
        startEpochMs: Long? = null,
        endEpochMs: Long? = null
    ): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<TransactionEntity?>

    @Query("SELECT * FROM transactions ORDER BY occurredAtEpochMs DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query(
        """
        SELECT * FROM transactions
        WHERE occurredAtEpochMs >= :startEpochMs AND occurredAtEpochMs <= :endEpochMs
        ORDER BY occurredAtEpochMs DESC
        """
    )
    suspend fun getByDateRange(startEpochMs: Long, endEpochMs: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE referenceNumber = :referenceNumber LIMIT 1")
    suspend fun getByReferenceNumber(referenceNumber: String): TransactionEntity?

    @Upsert
    suspend fun upsert(entity: TransactionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<TransactionEntity>)

    @Query("SELECT EXISTS(SELECT 1 FROM transaction_sources WHERE sourceEventFingerprint = :fingerprint)")
    suspend fun existsBySourceFingerprint(fingerprint: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSourceIgnore(source: TransactionSourceEntity): Long

    @Transaction
    suspend fun upsertTransactionWithSource(
        transaction: TransactionEntity,
        source: TransactionSourceEntity
    ): Boolean {
        if (existsBySourceFingerprint(source.sourceEventFingerprint)) {
            return false
        }
        upsert(transaction)
        return insertSourceIgnore(source) != -1L
    }

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE isArchived = 0 ORDER BY displayName ASC")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY isArchived ASC, displayName ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY displayName ASC")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AccountEntity?

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entity: AccountEntity)

    @Upsert
    suspend fun upsertAll(entities: List<AccountEntity>)

    @Query(
        """
        UPDATE accounts
        SET reportedBalancePaise = :balancePaise, reportedBalanceAtEpochMs = :timestampMs
        WHERE id = :accountId
        """
    )
    suspend fun updateReportedBalance(accountId: String, balancePaise: Long, timestampMs: Long)

    @Upsert
    suspend fun upsertSnapshot(snapshot: AccountBalanceSnapshotEntity)

    @Query(
        """
        SELECT * FROM account_balance_snapshots
        WHERE accountId = :accountId
        ORDER BY capturedAtEpochMs DESC
        """
    )
    fun observeSnapshots(accountId: String): Flow<List<AccountBalanceSnapshotEntity>>

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM account_balance_snapshots")
    suspend fun deleteAllSnapshots()

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE isArchived = 0 ORDER BY name ASC")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY isArchived ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE categoryType = :type AND isArchived = 0 ORDER BY name ASC")
    fun observeByType(type: CategoryType): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY name ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(entity: CategoryEntity)

    @Upsert
    suspend fun upsertAll(entities: List<CategoryEntity>)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY periodStartEpochMs DESC, categoryId ASC")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Query(
        """
        SELECT * FROM budgets
        WHERE periodStartEpochMs <= :endEpochMs AND periodEndEpochMs >= :startEpochMs
        ORDER BY categoryId ASC
        """
    )
    fun observeForPeriod(startEpochMs: Long, endEpochMs: Long): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY periodStartEpochMs DESC")
    suspend fun getAll(): List<BudgetEntity>

    @Query("SELECT * FROM budgets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BudgetEntity?

    @Query(
        """
        SELECT * FROM budgets
        WHERE categoryId IS NULL AND periodStartEpochMs <= :atEpochMs AND periodEndEpochMs >= :atEpochMs
        LIMIT 1
        """
    )
    suspend fun getActiveOverallBudget(atEpochMs: Long): BudgetEntity?

    @Upsert
    suspend fun upsert(entity: BudgetEntity)

    @Upsert
    suspend fun upsertAll(entities: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface TransactionSourceDao {
    @Query("SELECT * FROM transaction_sources WHERE transactionId = :transactionId ORDER BY receivedAtEpochMs DESC")
    fun observeForTransaction(transactionId: String): Flow<List<TransactionSourceEntity>>

    @Query("SELECT * FROM transaction_sources WHERE sourceEventFingerprint = :fingerprint LIMIT 1")
    suspend fun getByFingerprint(fingerprint: String): TransactionSourceEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM transaction_sources WHERE sourceEventFingerprint = :fingerprint)")
    suspend fun existsByFingerprint(fingerprint: String): Boolean

    @Query("SELECT * FROM transaction_sources ORDER BY receivedAtEpochMs DESC")
    suspend fun getAll(): List<TransactionSourceEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: TransactionSourceEntity): Long

    @Upsert
    suspend fun upsert(entity: TransactionSourceEntity)

    @Upsert
    suspend fun upsertAll(entities: List<TransactionSourceEntity>)

    @Query("DELETE FROM transaction_sources WHERE transactionId = :transactionId")
    suspend fun deleteByTransactionId(transactionId: String)

    @Query("DELETE FROM transaction_sources")
    suspend fun deleteAll()
}

@Dao
interface MerchantRuleDao {
    @Query("SELECT * FROM merchant_rules ORDER BY priority ASC, createdAtEpochMs DESC")
    fun observeAll(): Flow<List<MerchantRuleEntity>>

    @Query("SELECT * FROM merchant_rules ORDER BY priority ASC, createdAtEpochMs DESC")
    suspend fun getAll(): List<MerchantRuleEntity>

    @Query("SELECT * FROM merchant_rules WHERE merchantPattern = :pattern LIMIT 1")
    suspend fun getByPattern(pattern: String): MerchantRuleEntity?

    @Upsert
    suspend fun upsert(entity: MerchantRuleEntity)

    @Upsert
    suspend fun upsertAll(entities: List<MerchantRuleEntity>)

    @Query("DELETE FROM merchant_rules WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM merchant_rules")
    suspend fun deleteAll()
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions WHERE isActive = 1 ORDER BY nextExpectedPaymentAtEpochMs ASC")
    fun observeActive(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY isActive DESC, nextExpectedPaymentAtEpochMs ASC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY nextExpectedPaymentAtEpochMs ASC")
    suspend fun getAll(): List<SubscriptionEntity>

    @Query("SELECT * FROM subscriptions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SubscriptionEntity?

    @Upsert
    suspend fun upsert(entity: SubscriptionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SubscriptionEntity>)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM subscriptions")
    suspend fun deleteAll()
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals ORDER BY name ASC")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY name ASC")
    suspend fun getAll(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SavingsGoalEntity?

    @Upsert
    suspend fun upsert(entity: SavingsGoalEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SavingsGoalEntity>)

    @Query("UPDATE savings_goals SET allocatedPaise = allocatedPaise + :deltaPaise WHERE id = :goalId")
    suspend fun incrementAllocated(goalId: String, deltaPaise: Long)

    @Upsert
    suspend fun upsertContribution(contribution: GoalContributionEntity)

    @Upsert
    suspend fun upsertContributions(contributions: List<GoalContributionEntity>)

    @Query("SELECT * FROM goal_contributions WHERE goalId = :goalId ORDER BY contributedAtEpochMs DESC")
    fun observeContributions(goalId: String): Flow<List<GoalContributionEntity>>

    @Query("SELECT * FROM goal_contributions ORDER BY contributedAtEpochMs DESC")
    suspend fun getAllContributions(): List<GoalContributionEntity>

    @Transaction
    suspend fun allocateFunds(contribution: GoalContributionEntity) {
        upsertContribution(contribution)
        incrementAllocated(contribution.goalId, contribution.amountPaise)
    }

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM goal_contributions")
    suspend fun deleteAllContributions()

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAll()
}

@Dao
interface DuplicateCandidateDao {
    @Query("SELECT * FROM duplicate_candidates WHERE resolved = 0 ORDER BY createdAtEpochMs DESC")
    fun observeUnresolved(): Flow<List<DuplicateCandidateEntity>>

    @Query("SELECT * FROM duplicate_candidates ORDER BY resolved ASC, createdAtEpochMs DESC")
    fun observeAll(): Flow<List<DuplicateCandidateEntity>>

    @Query("SELECT * FROM duplicate_candidates ORDER BY createdAtEpochMs DESC")
    suspend fun getAll(): List<DuplicateCandidateEntity>

    @Query("SELECT * FROM duplicate_candidates WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DuplicateCandidateEntity?

    @Upsert
    suspend fun upsert(entity: DuplicateCandidateEntity)

    @Upsert
    suspend fun upsertAll(entities: List<DuplicateCandidateEntity>)

    @Query("UPDATE duplicate_candidates SET resolved = 1 WHERE id = :id")
    suspend fun markResolved(id: String)

    @Query("DELETE FROM duplicate_candidates WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM duplicate_candidates")
    suspend fun deleteAll()
}

@Dao
interface ImportCheckpointDao {
    @Query("SELECT * FROM import_checkpoints ORDER BY updatedAtEpochMs DESC")
    fun observeAll(): Flow<List<ImportCheckpointEntity>>

    @Query(
        """
        SELECT * FROM import_checkpoints
        WHERE sourceType = :sourceType AND completed = 0
        ORDER BY updatedAtEpochMs DESC
        LIMIT 1
        """
    )
    suspend fun getLatestIncomplete(sourceType: SourceType): ImportCheckpointEntity?

    @Query("SELECT * FROM import_checkpoints WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ImportCheckpointEntity?

    @Upsert
    suspend fun upsert(entity: ImportCheckpointEntity)

    @Query("DELETE FROM import_checkpoints")
    suspend fun deleteAll()
}

@Dao
interface AlertHistoryDao {
    @Query("SELECT * FROM alert_history ORDER BY triggeredAtEpochMs DESC")
    fun observeAll(): Flow<List<AlertHistoryEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM alert_history WHERE alertKey = :alertKey)")
    suspend fun existsByAlertKey(alertKey: String): Boolean

    @Query("SELECT * FROM alert_history WHERE alertKey = :alertKey LIMIT 1")
    suspend fun getByAlertKey(alertKey: String): AlertHistoryEntity?

    @Upsert
    suspend fun upsert(entity: AlertHistoryEntity)

    @Query("DELETE FROM alert_history")
    suspend fun deleteAll()
}
