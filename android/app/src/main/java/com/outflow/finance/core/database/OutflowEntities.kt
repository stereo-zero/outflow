package com.outflow.finance.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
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

@Entity(
    tableName = "accounts",
    indices = [
        Index(value = ["isArchived"]),
        Index(value = ["bankName", "maskedAccountNumber"])
    ]
)
data class AccountEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val bankName: String = "",
    val maskedAccountNumber: String = "",
    val accountType: AccountType = AccountType.SAVINGS,
    val openingBalancePaise: Long = 0L,
    val openingBalanceAtEpochMs: Long = 0L,
    val reportedBalancePaise: Long? = null,
    val reportedBalanceAtEpochMs: Long? = null,
    val currencyCode: String = "INR",
    val colorHex: String = "#FF710D",
    val iconKey: String = "account_balance",
    val includedInTotals: Boolean = true,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["categoryType", "isArchived"])
    ]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryType: CategoryType,
    val iconKey: String,
    val colorHex: String,
    val isCustom: Boolean = false,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["categoryId"]),
        Index(value = ["accountId"]),
        Index(value = ["occurredAtEpochMs"]),
        Index(value = ["normalizedMerchant"]),
        Index(value = ["referenceNumber"]),
        Index(value = ["direction", "occurredAtEpochMs"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val amountPaise: Long,
    val direction: TransactionDirection,
    val transactionType: TransactionType = TransactionType.STANDARD,
    val merchantName: String,
    val normalizedMerchant: String,
    val categoryId: String,
    val accountId: String,
    val paymentMethod: PaymentMethod = PaymentMethod.UPI,
    val occurredAtEpochMs: Long,
    val referenceNumber: String? = null,
    val reportedBalancePaise: Long? = null,
    val notes: String = "",
    val verificationStatus: VerificationStatus = VerificationStatus.VERIFIED,
    val transactionStatus: TransactionStatus = TransactionStatus.COMPLETED,
    val reflection: ExpenseReflection? = null,
    val linkedTransactionId: String? = null,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val userModified: Boolean = false
)

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["categoryId"]),
        Index(value = ["periodStartEpochMs", "periodEndEpochMs"])
    ]
)
data class BudgetEntity(
    @PrimaryKey val id: String,
    val categoryId: String? = null,
    val periodStartEpochMs: Long,
    val periodEndEpochMs: Long,
    val limitPaise: Long,
    val rolloverEnabled: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

@Entity(
    tableName = "transaction_sources",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["sourceEventFingerprint"], unique = true)
    ]
)
data class TransactionSourceEntity(
    @PrimaryKey val id: String,
    val transactionId: String,
    val sourceType: SourceType,
    val sourceIdentifier: String,
    val sourceEventFingerprint: String,
    val receivedAtEpochMs: Long,
    val extractionConfidence: Double,
    val parserVersion: String = "1.0.0"
)

@Entity(
    tableName = "merchant_rules",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["categoryId"]),
        Index(value = ["merchantPattern"], unique = true)
    ]
)
data class MerchantRuleEntity(
    @PrimaryKey val id: String,
    val merchantPattern: String,
    val normalizedMerchant: String,
    val categoryId: String,
    val priority: Int = 100,
    val createdAtEpochMs: Long = 0L
)

@Entity(
    tableName = "subscriptions",
    indices = [
        Index(value = ["isActive", "nextExpectedPaymentAtEpochMs"]),
        Index(value = ["merchantName"])
    ]
)
data class SubscriptionEntity(
    @PrimaryKey val id: String,
    val merchantName: String,
    val amountPaise: Long,
    val frequency: SubscriptionFrequency,
    val lastPaymentAtEpochMs: Long,
    val nextExpectedPaymentAtEpochMs: Long,
    val confirmationStatus: ConfirmationStatus = ConfirmationStatus.DETECTED,
    val isActive: Boolean = true
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetPaise: Long,
    val allocatedPaise: Long = 0L,
    val targetDateIso: String? = null,
    val iconKey: String = "savings",
    val colorHex: String = "#FF710D"
)

@Entity(
    tableName = "goal_contributions",
    foreignKeys = [
        ForeignKey(
            entity = SavingsGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["goalId"]),
        Index(value = ["contributedAtEpochMs"])
    ]
)
data class GoalContributionEntity(
    @PrimaryKey val id: String,
    val goalId: String,
    val amountPaise: Long,
    val contributedAtEpochMs: Long,
    val note: String = ""
)

@Entity(
    tableName = "duplicate_candidates",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["primaryTransactionId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["candidateTransactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["primaryTransactionId"]),
        Index(value = ["candidateTransactionId"]),
        Index(value = ["resolved"])
    ]
)
data class DuplicateCandidateEntity(
    @PrimaryKey val id: String,
    val primaryTransactionId: String,
    val candidateTransactionId: String,
    val confidenceScore: Double,
    val reason: String,
    val createdAtEpochMs: Long,
    val resolved: Boolean = false
)

@Entity(
    tableName = "account_balance_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["accountId", "capturedAtEpochMs"])
    ]
)
data class AccountBalanceSnapshotEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val balancePaise: Long,
    val balanceSource: BalanceSource,
    val capturedAtEpochMs: Long
)

@Entity(
    tableName = "import_checkpoints",
    indices = [
        Index(value = ["sourceType", "completed"])
    ]
)
data class ImportCheckpointEntity(
    @PrimaryKey val id: String,
    val sourceType: SourceType,
    val rangeStartEpochMs: Long,
    val rangeEndEpochMs: Long,
    val lastProcessedTimestampMs: Long,
    val lastProcessedMessageId: Long = 0L,
    val importedCount: Int = 0,
    val duplicateCount: Int = 0,
    val reviewCount: Int = 0,
    val completed: Boolean = false,
    val updatedAtEpochMs: Long
)

@Entity(
    tableName = "alert_history",
    foreignKeys = [
        ForeignKey(
            entity = BudgetEntity::class,
            parentColumns = ["id"],
            childColumns = ["budgetId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["budgetId"]),
        Index(value = ["alertKey"], unique = true)
    ]
)
data class AlertHistoryEntity(
    @PrimaryKey val id: String,
    val alertKey: String,
    val budgetId: String? = null,
    val thresholdPercent: Int,
    val triggeredAtEpochMs: Long
)
