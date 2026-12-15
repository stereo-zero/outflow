package com.outflow.domain.dedup

import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionStatus
import com.outflow.domain.model.TransactionType
import kotlin.math.abs

data class TransferMatch(
    val debitTransactionId: String,
    val creditTransactionId: String,
    val confidence: Double,
    val reason: String
)

data class RefundMatch(
    val refundTransactionId: String,
    val originalExpenseId: String,
    val isPartialRefund: Boolean,
    val confidence: Double,
    val reason: String
)

object TransferRefundDetector {

    private const val DEFAULT_TRANSFER_WINDOW_MS = 10L * 60L * 1000L // ±10 minutes
    private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

    fun detectInternalTransfer(
        candidate: Transaction,
        existingTransactions: List<Transaction>,
        windowMs: Long = DEFAULT_TRANSFER_WINDOW_MS
    ): TransferMatch? {
        if (candidate.transactionStatus == TransactionStatus.FAILED || candidate.linkedTransactionId != null) {
            return null
        }

        val oppositeDirection = if (candidate.direction == TransactionDirection.EXPENSE) {
            TransactionDirection.INCOME
        } else {
            TransactionDirection.EXPENSE
        }

        val candidateRef = candidate.referenceNumber?.trim()?.uppercase()?.takeIf { it.length >= 6 }

        val match = existingTransactions
            .asSequence()
            .filter { other ->
                other.id != candidate.id &&
                    other.transactionStatus != TransactionStatus.FAILED &&
                    other.linkedTransactionId == null &&
                    other.direction == oppositeDirection &&
                    other.accountId != candidate.accountId &&
                    other.amountPaise == candidate.amountPaise &&
                    abs(candidate.occurredAtEpochMs - other.occurredAtEpochMs) <= windowMs
            }
            .sortedBy { abs(candidate.occurredAtEpochMs - it.occurredAtEpochMs) }
            .firstOrNull() ?: return null

        val otherRef = match.referenceNumber?.trim()?.uppercase()?.takeIf { it.length >= 6 }
        val refMatched = candidateRef != null && otherRef != null && candidateRef == otherRef

        val (debitId, creditId) = if (candidate.direction == TransactionDirection.EXPENSE) {
            candidate.id to match.id
        } else {
            match.id to candidate.id
        }

        return TransferMatch(
            debitTransactionId = debitId,
            creditTransactionId = creditId,
            confidence = if (refMatched) 0.98 else 0.90,
            reason = if (refMatched) {
                "Own-account transfer with matching reference and amount"
            } else {
                "Own-account debit/credit pair with identical amount within ${windowMs / 60000L} min"
            }
        )
    }

    fun detectRefund(
        candidate: Transaction,
        existingTransactions: List<Transaction>,
        maxLookbackDays: Long = 30L
    ): RefundMatch? {
        if (candidate.direction != TransactionDirection.INCOME ||
            candidate.transactionStatus == TransactionStatus.FAILED ||
            candidate.linkedTransactionId != null
        ) {
            return null
        }

        val isRefundHint = candidate.transactionType == TransactionType.REFUND ||
            candidate.transactionType == TransactionType.REVERSAL ||
            candidate.merchantName.contains("refund", ignoreCase = true) ||
            candidate.notes.contains("refund", ignoreCase = true)

        val maxLookbackMs = maxLookbackDays * MILLIS_PER_DAY
        val candidateRef = candidate.referenceNumber?.trim()?.uppercase()?.takeIf { it.length >= 6 }
        val candidateMerchant = candidate.normalizedMerchant.trim().lowercase()

        val candidates = existingTransactions
            .asSequence()
            .filter { expense ->
                expense.id != candidate.id &&
                    expense.direction == TransactionDirection.EXPENSE &&
                    expense.transactionStatus != TransactionStatus.FAILED &&
                    expense.transactionType != TransactionType.INTERNAL_TRANSFER &&
                    expense.linkedTransactionId == null &&
                    expense.occurredAtEpochMs <= candidate.occurredAtEpochMs &&
                    (candidate.occurredAtEpochMs - expense.occurredAtEpochMs) <= maxLookbackMs &&
                    candidate.amountPaise <= expense.amountPaise
            }
            .mapNotNull { expense ->
                val expenseRef = expense.referenceNumber?.trim()?.uppercase()?.takeIf { it.length >= 6 }
                val refMatch = candidateRef != null && expenseRef != null && candidateRef == expenseRef
                val expenseMerchant = expense.normalizedMerchant.trim().lowercase()
                val merchantMatch = candidateMerchant.isNotEmpty() &&
                    candidateMerchant != "unknown merchant" &&
                    (candidateMerchant == expenseMerchant ||
                        candidateMerchant.contains(expenseMerchant) ||
                        expenseMerchant.contains(candidateMerchant))

                when {
                    refMatch -> Triple(expense, 0.98, "Refund matched by reference number")
                    merchantMatch && candidate.amountPaise == expense.amountPaise ->
                        Triple(expense, if (isRefundHint) 0.95 else 0.85, "Exact-amount refund from $expenseMerchant")
                    merchantMatch && isRefundHint ->
                        Triple(expense, 0.88, "Partial refund from $expenseMerchant")
                    else -> null
                }
            }
            .sortedWith(
                compareByDescending<Triple<Transaction, Double, String>> { it.second }
                    .thenBy { candidate.occurredAtEpochMs - it.first.occurredAtEpochMs }
            )

        val (original, confidence, reason) = candidates.firstOrNull() ?: return null
        return RefundMatch(
            refundTransactionId = candidate.id,
            originalExpenseId = original.id,
            isPartialRefund = candidate.amountPaise < original.amountPaise,
            confidence = confidence,
            reason = reason
        )
    }
}
