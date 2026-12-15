package com.outflow.domain

import com.outflow.domain.dedup.CandidateTransactionContext
import com.outflow.domain.dedup.DeduplicationOutcome
import com.outflow.domain.dedup.DeterministicDeduplicator
import com.outflow.domain.dedup.ExistingTransactionRecord
import com.outflow.domain.dedup.TransferRefundDetector
import com.outflow.domain.model.SourceType
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeduplicationAndTransfersTest {

    private val baseTimeMs = 1_765_800_000_000L

    @Test
    fun `sms and upi notification pair within 3 min merges as confident duplicate`() {
        val existingTx = Transaction(
            id = "tx_sms_1",
            amountPaise = 45050L,
            direction = TransactionDirection.EXPENSE,
            merchantName = "SWIGGY*ORDER",
            normalizedMerchant = "Swiggy",
            categoryId = "cat_food",
            accountId = "acc_hdfc",
            occurredAtEpochMs = baseTimeMs,
            referenceNumber = null
        )
        val candidate = CandidateTransactionContext(
            amountPaise = 45050L,
            direction = TransactionDirection.EXPENSE,
            normalizedMerchant = "Swiggy",
            occurredAtEpochMs = baseTimeMs + 90_000L, // 1.5 min later
            referenceNumber = null,
            sourceType = SourceType.PAYMENT_NOTIFICATION,
            sourceIdentifier = "com.google.android.apps.nbu.paisa.user",
            sourceEventFingerprint = "fp_gpay_1"
        )

        val outcome = DeterministicDeduplicator.evaluate(
            candidate,
            listOf(ExistingTransactionRecord(existingTx, SourceType.BANK_SMS, "AD-HDFCBK", "fp_sms_1"))
        )
        assertTrue(outcome is DeduplicationOutcome.ConfidentDuplicate)
        assertEquals("tx_sms_1", (outcome as DeduplicationOutcome.ConfidentDuplicate).matchedTransactionId)
    }

    @Test
    fun `two identical 100 rupee payments 1 min apart from same source stay independent`() {
        val existingTx = Transaction(
            id = "tx_gpay_1",
            amountPaise = 10000L,
            direction = TransactionDirection.EXPENSE,
            merchantName = "Tea Stall",
            normalizedMerchant = "Tea Stall",
            categoryId = "cat_food",
            accountId = "acc_hdfc",
            occurredAtEpochMs = baseTimeMs,
            referenceNumber = null
        )
        val candidate = CandidateTransactionContext(
            amountPaise = 10000L,
            direction = TransactionDirection.EXPENSE,
            normalizedMerchant = "Tea Stall",
            occurredAtEpochMs = baseTimeMs + 60_000L, // 1 min later
            referenceNumber = null,
            sourceType = SourceType.PAYMENT_NOTIFICATION,
            sourceIdentifier = "com.google.android.apps.nbu.paisa.user",
            sourceEventFingerprint = "fp_gpay_2"
        )

        val outcome = DeterministicDeduplicator.evaluate(
            candidate,
            listOf(
                ExistingTransactionRecord(
                    existingTx,
                    SourceType.PAYMENT_NOTIFICATION,
                    "com.google.android.apps.nbu.paisa.user",
                    "fp_gpay_1"
                )
            )
        )
        assertEquals(DeduplicationOutcome.Independent, outcome)
    }

    @Test
    fun `different verified UTR references stay independent even within 1 min`() {
        val existingTx = Transaction(
            id = "tx_1",
            amountPaise = 50000L,
            direction = TransactionDirection.EXPENSE,
            merchantName = "Swiggy",
            normalizedMerchant = "Swiggy",
            categoryId = "cat_food",
            accountId = "acc_hdfc",
            occurredAtEpochMs = baseTimeMs,
            referenceNumber = "435011111111"
        )
        val candidate = CandidateTransactionContext(
            amountPaise = 50000L,
            direction = TransactionDirection.EXPENSE,
            normalizedMerchant = "Swiggy",
            occurredAtEpochMs = baseTimeMs + 30_000L,
            referenceNumber = "435022222222",
            sourceType = SourceType.PAYMENT_NOTIFICATION,
            sourceIdentifier = "com.google.android.apps.nbu.paisa.user",
            sourceEventFingerprint = "fp_2"
        )

        val outcome = DeterministicDeduplicator.evaluate(
            candidate,
            listOf(ExistingTransactionRecord(existingTx, SourceType.BANK_SMS, "AD-HDFCBK", "fp_1"))
        )
        assertEquals(DeduplicationOutcome.Independent, outcome)
    }

    @Test
    fun `matching UTR reference merges as confident duplicate`() {
        val existingTx = Transaction(
            id = "tx_utr_1",
            amountPaise = 50000L,
            direction = TransactionDirection.EXPENSE,
            merchantName = "Swiggy",
            normalizedMerchant = "Swiggy",
            categoryId = "cat_food",
            accountId = "acc_hdfc",
            occurredAtEpochMs = baseTimeMs,
            referenceNumber = "435099999999"
        )
        val candidate = CandidateTransactionContext(
            amountPaise = 50000L,
            direction = TransactionDirection.EXPENSE,
            normalizedMerchant = "Swiggy",
            occurredAtEpochMs = baseTimeMs + 120_000L,
            referenceNumber = "435099999999",
            sourceType = SourceType.PAYMENT_NOTIFICATION,
            sourceIdentifier = "com.phonepe.app",
            sourceEventFingerprint = "fp_phonepe"
        )

        val outcome = DeterministicDeduplicator.evaluate(
            candidate,
            listOf(ExistingTransactionRecord(existingTx, SourceType.BANK_SMS, "AD-HDFCBK", "fp_sms"))
        )
        assertTrue(outcome is DeduplicationOutcome.ConfidentDuplicate)
    }

    @Test
    fun `detects own-account internal transfer within 10 min`() {
        val debit = Transaction(
            id = "tx_debit",
            amountPaise = 1000000L,
            direction = TransactionDirection.EXPENSE,
            merchantName = "Self Transfer",
            normalizedMerchant = "Self Transfer",
            categoryId = "cat_transfers",
            accountId = "acc_hdfc",
            occurredAtEpochMs = baseTimeMs
        )
        val credit = Transaction(
            id = "tx_credit",
            amountPaise = 1000000L,
            direction = TransactionDirection.INCOME,
            merchantName = "Self Transfer",
            normalizedMerchant = "Self Transfer",
            categoryId = "cat_other_income",
            accountId = "acc_sbi",
            occurredAtEpochMs = baseTimeMs + 4L * 60_000L
        )

        val match = TransferRefundDetector.detectInternalTransfer(credit, listOf(debit))
        assertNotNull(match)
        assertEquals("tx_debit", match!!.debitTransactionId)
        assertEquals("tx_credit", match.creditTransactionId)
    }

    @Test
    fun `links refund to original expense`() {
        val original = Transaction(
            id = "tx_orig",
            amountPaise = 45000L,
            direction = TransactionDirection.EXPENSE,
            merchantName = "SWIGGY*ORDER",
            normalizedMerchant = "Swiggy",
            categoryId = "cat_food",
            accountId = "acc_hdfc",
            occurredAtEpochMs = baseTimeMs
        )
        val refund = Transaction(
            id = "tx_refund",
            amountPaise = 45000L,
            direction = TransactionDirection.INCOME,
            transactionType = TransactionType.REFUND,
            merchantName = "Swiggy Refund",
            normalizedMerchant = "Swiggy",
            categoryId = "cat_refund",
            accountId = "acc_hdfc",
            occurredAtEpochMs = baseTimeMs + 2L * 24 * 60 * 60 * 1000L
        )

        val match = TransferRefundDetector.detectRefund(refund, listOf(original))
        assertNotNull(match)
        assertEquals("tx_orig", match!!.originalExpenseId)
        assertFalse(match.isPartialRefund)
    }
}
