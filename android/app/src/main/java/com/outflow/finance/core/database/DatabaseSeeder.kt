package com.outflow.finance.core.database

import com.outflow.domain.model.AccountType
import com.outflow.domain.model.ClockProvider
import com.outflow.domain.model.DefaultCategories
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DatabaseSeeder @Inject constructor(
    private val categoryDao: CategoryDao,
    private val accountDao: AccountDao,
    private val clockProvider: ClockProvider
) {
    /**
     * Seeds default categories and baseline accounts (Primary Bank + Cash)
     * strictly on first install when the corresponding tables are empty.
     * Never inserts synthetic production transactions.
     */
    suspend fun seedIfEmpty() {
        if (categoryDao.count() == 0) {
            categoryDao.upsertAll(
                DefaultCategories.all.map { category ->
                    CategoryEntity(
                        id = category.id,
                        name = category.name,
                        categoryType = category.categoryType,
                        iconKey = category.iconKey,
                        colorHex = category.colorHex,
                        isCustom = category.isCustom,
                        isArchived = category.isArchived
                    )
                }
            )
        }

        if (accountDao.count() == 0) {
            val now = clockProvider.nowMillis()
            accountDao.upsertAll(
                listOf(
                    AccountEntity(
                        id = DEFAULT_BANK_ACCOUNT_ID,
                        displayName = "Primary Bank",
                        bankName = "",
                        maskedAccountNumber = "",
                        accountType = AccountType.SAVINGS,
                        openingBalancePaise = 0L,
                        openingBalanceAtEpochMs = now,
                        currencyCode = "INR",
                        colorHex = "#FF710D",
                        iconKey = "account_balance",
                        includedInTotals = true,
                        isArchived = false
                    ),
                    AccountEntity(
                        id = DEFAULT_CASH_ACCOUNT_ID,
                        displayName = "Cash",
                        bankName = "",
                        maskedAccountNumber = "",
                        accountType = AccountType.CASH,
                        openingBalancePaise = 0L,
                        openingBalanceAtEpochMs = now,
                        currencyCode = "INR",
                        colorHex = "#11844E",
                        iconKey = "payments",
                        includedInTotals = true,
                        isArchived = false
                    )
                )
            )
        }
    }

    companion object {
        const val DEFAULT_BANK_ACCOUNT_ID = "acc_primary_bank"
        const val DEFAULT_CASH_ACCOUNT_ID = "acc_cash"
    }
}
