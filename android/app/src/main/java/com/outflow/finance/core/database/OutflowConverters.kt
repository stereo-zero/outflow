package com.outflow.finance.core.database

import androidx.room.TypeConverter
import com.outflow.domain.model.AccountType
import com.outflow.domain.model.BalanceSource
import com.outflow.domain.model.CategoryType
import com.outflow.domain.model.ConfirmationStatus
import com.outflow.domain.model.ExpenseReflection
import com.outflow.domain.model.PaymentMethod
import com.outflow.domain.model.SourceType
import com.outflow.domain.model.SubscriptionFrequency
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionStatus
import com.outflow.domain.model.TransactionType
import com.outflow.domain.model.VerificationStatus

class OutflowConverters {
    @TypeConverter
    fun fromTransactionDirection(value: TransactionDirection): String = value.name

    @TypeConverter
    fun toTransactionDirection(value: String): TransactionDirection = TransactionDirection.valueOf(value)

    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter
    fun fromPaymentMethod(value: PaymentMethod): String = value.name

    @TypeConverter
    fun toPaymentMethod(value: String): PaymentMethod = PaymentMethod.valueOf(value)

    @TypeConverter
    fun fromVerificationStatus(value: VerificationStatus): String = value.name

    @TypeConverter
    fun toVerificationStatus(value: String): VerificationStatus = VerificationStatus.valueOf(value)

    @TypeConverter
    fun fromTransactionStatus(value: TransactionStatus): String = value.name

    @TypeConverter
    fun toTransactionStatus(value: String): TransactionStatus = TransactionStatus.valueOf(value)

    @TypeConverter
    fun fromExpenseReflection(value: ExpenseReflection?): String? = value?.name

    @TypeConverter
    fun toExpenseReflection(value: String?): ExpenseReflection? =
        value?.let { ExpenseReflection.valueOf(it) }

    @TypeConverter
    fun fromAccountType(value: AccountType): String = value.name

    @TypeConverter
    fun toAccountType(value: String): AccountType = AccountType.valueOf(value)

    @TypeConverter
    fun fromCategoryType(value: CategoryType): String = value.name

    @TypeConverter
    fun toCategoryType(value: String): CategoryType = CategoryType.valueOf(value)

    @TypeConverter
    fun fromSourceType(value: SourceType): String = value.name

    @TypeConverter
    fun toSourceType(value: String): SourceType = SourceType.valueOf(value)

    @TypeConverter
    fun fromSubscriptionFrequency(value: SubscriptionFrequency): String = value.name

    @TypeConverter
    fun toSubscriptionFrequency(value: String): SubscriptionFrequency = SubscriptionFrequency.valueOf(value)

    @TypeConverter
    fun fromConfirmationStatus(value: ConfirmationStatus): String = value.name

    @TypeConverter
    fun toConfirmationStatus(value: String): ConfirmationStatus = ConfirmationStatus.valueOf(value)

    @TypeConverter
    fun fromBalanceSource(value: BalanceSource): String = value.name

    @TypeConverter
    fun toBalanceSource(value: String): BalanceSource = BalanceSource.valueOf(value)
}
