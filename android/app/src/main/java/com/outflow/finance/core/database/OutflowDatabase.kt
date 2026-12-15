package com.outflow.finance.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        TransactionSourceEntity::class,
        MerchantRuleEntity::class,
        SubscriptionEntity::class,
        SavingsGoalEntity::class,
        GoalContributionEntity::class,
        DuplicateCandidateEntity::class,
        AccountBalanceSnapshotEntity::class,
        ImportCheckpointEntity::class,
        AlertHistoryEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(OutflowConverters::class)
abstract class OutflowDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun budgetDao(): BudgetDao
    abstract fun transactionSourceDao(): TransactionSourceDao
    abstract fun merchantRuleDao(): MerchantRuleDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun duplicateCandidateDao(): DuplicateCandidateDao
    abstract fun importCheckpointDao(): ImportCheckpointDao
    abstract fun alertHistoryDao(): AlertHistoryDao

    companion object {
        const val DATABASE_NAME = "outflow_encrypted.db"
    }
}
