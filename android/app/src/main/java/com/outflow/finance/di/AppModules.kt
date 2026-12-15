package com.outflow.finance.di

import android.content.Context
import androidx.room.Room
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.SystemClockProvider
import com.outflow.finance.core.database.AccountDao
import com.outflow.finance.core.database.AlertHistoryDao
import com.outflow.finance.core.database.BudgetDao
import com.outflow.finance.core.database.CategoryDao
import com.outflow.finance.core.database.DuplicateCandidateDao
import com.outflow.finance.core.database.ImportCheckpointDao
import com.outflow.finance.core.database.MerchantRuleDao
import com.outflow.finance.core.database.OutflowDatabase
import com.outflow.finance.core.database.SavingsGoalDao
import com.outflow.finance.core.database.SubscriptionDao
import com.outflow.finance.core.database.TransactionDao
import com.outflow.finance.core.database.TransactionSourceDao
import com.outflow.finance.core.security.SqlCipherKeyProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModules {

    @Provides
    @Singleton
    fun provideClockProvider(): ClockProvider = SystemClockProvider()

    @Provides
    @Singleton
    fun provideOutflowDatabase(
        @ApplicationContext context: Context,
        keyProvider: SqlCipherKeyProvider
    ): OutflowDatabase {
        System.loadLibrary("sqlcipher")
        val passphrase = keyProvider.getOrCreatePassphrase()
        val factory = SupportOpenHelperFactory(passphrase)
        return Room.databaseBuilder(
            context,
            OutflowDatabase::class.java,
            OutflowDatabase.DATABASE_NAME
        )
            .openHelperFactory(factory)
            .build()
    }

    @Provides
    fun provideTransactionDao(database: OutflowDatabase): TransactionDao = database.transactionDao()

    @Provides
    fun provideAccountDao(database: OutflowDatabase): AccountDao = database.accountDao()

    @Provides
    fun provideCategoryDao(database: OutflowDatabase): CategoryDao = database.categoryDao()

    @Provides
    fun provideBudgetDao(database: OutflowDatabase): BudgetDao = database.budgetDao()

    @Provides
    fun provideTransactionSourceDao(database: OutflowDatabase): TransactionSourceDao =
        database.transactionSourceDao()

    @Provides
    fun provideMerchantRuleDao(database: OutflowDatabase): MerchantRuleDao =
        database.merchantRuleDao()

    @Provides
    fun provideSubscriptionDao(database: OutflowDatabase): SubscriptionDao =
        database.subscriptionDao()

    @Provides
    fun provideSavingsGoalDao(database: OutflowDatabase): SavingsGoalDao = database.savingsGoalDao()

    @Provides
    fun provideDuplicateCandidateDao(database: OutflowDatabase): DuplicateCandidateDao =
        database.duplicateCandidateDao()

    @Provides
    fun provideImportCheckpointDao(database: OutflowDatabase): ImportCheckpointDao =
        database.importCheckpointDao()

    @Provides
    fun provideAlertHistoryDao(database: OutflowDatabase): AlertHistoryDao =
        database.alertHistoryDao()
}
