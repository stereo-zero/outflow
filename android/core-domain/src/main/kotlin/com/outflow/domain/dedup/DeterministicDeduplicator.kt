package com.outflow.domain.dedup

import com.outflow.domain.model.SourceType
import com.outflow.domain.model.Transaction
import com.outflow.domain.model.TransactionDirection
import kotlin.math.abs

data class CandidateTransactionContext(
    val amountPaise: Long,
    val direction: TransactionDirection,
    val normalizedMerchant: String,
    val occurredAtEpochMs: Long,
    val referenceNumber: String?,
    val sourceType: SourceType,
    val sourceIdentifier: String,
    val sourceEventFingerprint: String
)

data class ExistingTransactionRecord(
    val transaction: Transaction,
    val sourceType: SourceType? = null,
    val sourceIdentifier: String? = null,
    val sourceEventFingerprint: String? = null
)

sealed interface DeduplicationOutcome {
    data class ConfidentDuplicate(
        val matchedTransactionId: String,
        val confidence: Double,
        val reason: String
    ) : DeduplicationOutcome

    data class UncertainDuplicate(
        val matchedTransactionId: String,
        val confidence: Double,
        val reason: String
    ) : DeduplicationOutcome

    data object Independent : DeduplicationOutcome
}

object DeterministicDeduplicator {

    private const val CROSS_SOURCE_CONFIDENT_WINDOW_MS = 3L * 60L * 1000L // ±3 minutes
    private const val CROSS_SOURCE_UNCERTAIN_WINDOW_MS = 10L * 60L * 1000L // ±10 minutes

    fun evaluate(
        candidate: CandidateTransactionContext,
        existingRecords: List<ExistingTransactionRecord>
    ): DeduplicationOutcome {
        val candidateRef = normalizeRef(candidate.referenceNumber)
        var bestUncertain: DeduplicationOutcome.UncertainDuplicate? = null

        for (record in existingRecords) {
            val existing = record.transaction

            // Exact event fingerprint replay -> confident duplicate
            if (!record.sourceEventFingerprint.isNullOrBlank() &&
                record.sourceEventFingerprint == candidate.sourceEventFingerprint
            ) {
                return DeduplicationOutcome.ConfidentDuplicate(
                    matchedTransactionId = existing.id,
                    confidence = 1.0,
                    reason = "Identical source event fingerprint"
                )
            }

            if (existing.direction != candidate.direction || existing.amountPaise != candidate.amountPaise) {
                continue
            }

            val existingRef = normalizeRef(existing.referenceNumber)

            // 1. Both have verified UTR/RRN references
            if (candidateRef != null && existingRef != null) {
                if (candidateRef == existingRef) {
                    return DeduplicationOutcome.ConfidentDuplicate(
                        matchedTransactionId = existing.id,
                        confidence = 0.99,
                        reason = "Matched UTR/RRN reference $candidateRef"
                    )
                }
                // Different verified references are ALWAYS independent transactions
                continue
            }

            // 2. Identical amounts from the same source (without matching UTR) stay independent
            val isSameSource = record.sourceType != null &&
                record.sourceType == candidate.sourceType &&
                (record.sourceIdentifier.isNullOrBlank() ||
                    record.sourceIdentifier.equals(candidate.sourceIdentifier, ignoreCase = true))
            if (isSameSource) {
                continue
            }

            // 3. Cross-source matching (e.g. BANK_SMS + PAYMENT_NOTIFICATION)
            val isCrossSource = record.sourceType != null && isSmsUpiPair(candidate.sourceType, record.sourceType)
            val deltaMs = abs(candidate.occurredAtEpochMs - existing.occurredAtEpochMs)
            val merchantsCompatible = areMerchantsCompatible(candidate.normalizedMerchant, existing.normalizedMerchant)

            if (isCrossSource && deltaMs <= CROSS_SOURCE_CONFIDENT_WINDOW_MS) {
                if (merchantsCompatible) {
                    return DeduplicationOutcome.ConfidentDuplicate(
                        matchedTransactionId = existing.id,
                        confidence = 0.92,
                        reason = "Cross-source SMS+UPI pair within 3 minutes"
                    )
                } else {
                    val uncertain = DeduplicationOutcome.UncertainDuplicate(
                        matchedTransactionId = existing.id,
                        confidence = 0.65,
                        reason = "Cross-source same amount within 3 minutes with differing merchant labels"
                    )
                    if (bestUncertain == null || uncertain.confidence > bestUncertain.confidence) {
                        bestUncertain = uncertain
                    }
                }
            } else if (isCrossSource && deltaMs <= CROSS_SOURCE_UNCERTAIN_WINDOW_MS && merchantsCompatible) {
                val uncertain = DeduplicationOutcome.UncertainDuplicate(
                    matchedTransactionId = existing.id,
                    confidence = 0.60,
                    reason = "Cross-source same merchant and amount within 10 minutes"
                )
                if (bestUncertain == null || uncertain.confidence > bestUncertain.confidence) {
                    bestUncertain = uncertain
                }
            }
        }

        return bestUncertain ?: DeduplicationOutcome.Independent
    }

    private fun normalizeRef(ref: String?): String? =
        ref?.trim()?.uppercase()?.takeIf { it.length >= 6 }

    private fun isSmsUpiPair(a: SourceType, b: SourceType): Boolean {
        val smsTypes = setOf(SourceType.BANK_SMS, SourceType.HISTORICAL_SMS)
        return (a in smsTypes && b == SourceType.PAYMENT_NOTIFICATION) ||
            (b in smsTypes && a == SourceType.PAYMENT_NOTIFICATION)
    }

    private fun areMerchantsCompatible(a: String, b: String): Boolean {
        val normA = a.trim().lowercase()
        val normB = b.trim().lowercase()
        if (normA.isEmpty() || normB.isEmpty() || normA == "unknown merchant" || normB == "unknown merchant") {
            return true
        }
        return normA == normB || normA.contains(normB) || normB.contains(normA)
    }
}
