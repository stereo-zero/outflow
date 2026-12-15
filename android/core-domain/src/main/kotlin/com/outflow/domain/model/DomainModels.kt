package com.outflow.domain.model

import kotlinx.serialization.Serializable
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Serializable
enum class TransactionDirection { EXPENSE, INCOME }

@Serializable
enum class TransactionType {
    STANDARD,
    INTERNAL_TRANSFER,
    REFUND,
    REVERSAL,
    CASHBACK,
    ATM_WITHDRAWAL,
    CASH_DEPOSIT,
    CREDIT_CARD_REPAYMENT,
    FEE
}

@Serializable
enum class PaymentMethod {
    UPI, IMPS, NEFT, RTGS, DEBIT_CARD, CREDIT_CARD, ATM, NET_BANKING, CASH, WALLET, OTHER
}

@Serializable
enum class VerificationStatus { VERIFIED, AUTO_DETECTED, NEEDS_REVIEW, USER_CORRECTED }

@Serializable
enum class TransactionStatus { COMPLETED, PENDING, FAILED, REVERSED }

@Serializable
enum class ExpenseReflection { ESSENTIAL, OPTIONAL, UNNECESSARY, REGRETTED }

@Serializable
enum class AccountType { SAVINGS, CURRENT, CASH, WALLET, CREDIT_CARD, OTHER }

@Serializable
enum class CategoryType { EXPENSE, INCOME }

@Serializable
enum class SourceType { BANK_SMS, PAYMENT_NOTIFICATION, HISTORICAL_SMS, MANUAL, IMPORT }

@Serializable
enum class SubscriptionFrequency { WEEKLY, MONTHLY, QUARTERLY, YEARLY }

@Serializable
enum class ConfirmationStatus { DETECTED, CONFIRMED, IGNORED }

@Serializable
enum class BalanceSource { REPORTED, CALCULATED, ESTIMATED, UNKNOWN }

@Serializable
data class Transaction(
    val id: String,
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
    val createdAtEpochMs: Long = occurredAtEpochMs,
    val updatedAtEpochMs: Long = occurredAtEpochMs,
    val userModified: Boolean = false
) {
    init {
        require(amountPaise >= 0L) { "amountPaise must be non-negative" }
    }
}

@Serializable
data class Account(
    val id: String,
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

@Serializable
data class Category(
    val id: String,
    val name: String,
    val categoryType: CategoryType,
    val iconKey: String,
    val colorHex: String,
    val isCustom: Boolean = false,
    val isArchived: Boolean = false
)

@Serializable
data class Budget(
    val id: String,
    val categoryId: String?, // null = overall monthly budget
    val periodStartEpochMs: Long,
    val periodEndEpochMs: Long,
    val limitPaise: Long,
    val rolloverEnabled: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

@Serializable
data class TransactionSource(
    val id: String,
    val transactionId: String,
    val sourceType: SourceType,
    val sourceIdentifier: String,
    val sourceEventFingerprint: String,
    val receivedAtEpochMs: Long,
    val extractionConfidence: Double,
    val parserVersion: String = "1.0.0"
)

@Serializable
data class MerchantRule(
    val id: String,
    val merchantPattern: String,
    val normalizedMerchant: String,
    val categoryId: String,
    val priority: Int = 100,
    val createdAtEpochMs: Long = 0L
)

@Serializable
data class Subscription(
    val id: String,
    val merchantName: String,
    val amountPaise: Long,
    val frequency: SubscriptionFrequency,
    val lastPaymentAtEpochMs: Long,
    val nextExpectedPaymentAtEpochMs: Long,
    val confirmationStatus: ConfirmationStatus = ConfirmationStatus.DETECTED,
    val isActive: Boolean = true
)

@Serializable
data class SavingsGoal(
    val id: String,
    val name: String,
    val targetPaise: Long,
    val allocatedPaise: Long = 0L,
    val targetDateIso: String? = null,
    val iconKey: String = "savings",
    val colorHex: String = "#FF710D"
)

@Serializable
data class DuplicateCandidate(
    val id: String,
    val primaryTransactionId: String,
    val candidateTransactionId: String,
    val confidenceScore: Double,
    val reason: String,
    val createdAtEpochMs: Long,
    val resolved: Boolean = false
)

data class SafeToSpendResult(
    val monthlyBudgetPaise: Long,
    val eligibleExpensesPaise: Long,
    val remainingBudgetPaise: Long,
    val remainingDays: Int,
    val dailyAllowancePaise: Long,
    val overspentPaise: Long,
    val utilizationPercent: Int,
    val spentTodayPaise: Long = 0L,
    val todayBudgetPaise: Long = dailyAllowancePaise,
    val remainingTodayPaise: Long = dailyAllowancePaise,
    val overspentTodayPaise: Long = 0L
)

interface ClockProvider {
    fun nowMillis(): Long
    fun today(): LocalDate
    fun zoneId(): ZoneId
}

class SystemClockProvider(private val clock: Clock = Clock.systemDefaultZone()) : ClockProvider {
    override fun nowMillis(): Long = Instant.now(clock).toEpochMilli()
    override fun today(): LocalDate = LocalDate.now(clock)
    override fun zoneId(): ZoneId = clock.zone
}

object DefaultCategories {
    val expenseCategories: List<Category> = listOf(
        Category("cat_food", "Food & Dining", CategoryType.EXPENSE, "restaurant", "#FF710D"),
        Category("cat_transport", "Transport", CategoryType.EXPENSE, "directions_car", "#3085F5"),
        Category("cat_shopping", "Shopping", CategoryType.EXPENSE, "shopping_bag", "#9560F7"),
        Category("cat_entertainment", "Entertainment", CategoryType.EXPENSE, "play_circle", "#30B86E"),
        Category("cat_bills", "Bills & Utilities", CategoryType.EXPENSE, "receipt_long", "#F59E0B"),
        Category("cat_education", "Education", CategoryType.EXPENSE, "school", "#0EA5E9"),
        Category("cat_healthcare", "Healthcare", CategoryType.EXPENSE, "local_hospital", "#EF4444"),
        Category("cat_travel", "Travel", CategoryType.EXPENSE, "flight", "#14B8A6"),
        Category("cat_groceries", "Groceries", CategoryType.EXPENSE, "local_grocery_store", "#84CC16"),
        Category("cat_subscriptions", "Subscriptions", CategoryType.EXPENSE, "autorenew", "#8B5CF6"),
        Category("cat_personal_care", "Personal Care", CategoryType.EXPENSE, "spa", "#EC4899"),
        Category("cat_family", "Family", CategoryType.EXPENSE, "family_restroom", "#F97316"),
        Category("cat_investments", "Investments", CategoryType.EXPENSE, "trending_up", "#10B981"),
        Category("cat_transfers", "Transfers", CategoryType.EXPENSE, "swap_horiz", "#6366F1"),
        Category("cat_others", "Others", CategoryType.EXPENSE, "category", "#F76FA9")
    )

    val incomeCategories: List<Category> = listOf(
        Category("cat_salary", "Salary", CategoryType.INCOME, "payments", "#11844E"),
        Category("cat_freelance", "Freelance", CategoryType.INCOME, "work", "#0EA5E9"),
        Category("cat_refund", "Refunds & Cashback", CategoryType.INCOME, "replay", "#30B86E"),
        Category("cat_interest", "Interest & Dividends", CategoryType.INCOME, "account_balance", "#10B981"),
        Category("cat_other_income", "Other Income", CategoryType.INCOME, "add_card", "#6366F1")
    )

    val all: List<Category> = expenseCategories + incomeCategories
}
