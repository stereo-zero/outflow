package com.outflow.domain.parser

import com.outflow.domain.model.MerchantRule
import com.outflow.domain.model.PaymentMethod
import com.outflow.domain.model.SourceType
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionType
import java.security.MessageDigest

data class RawSmsInput(
    val sender: String,
    val body: String,
    val receivedAtEpochMs: Long
)

data class RawNotificationInput(
    val packageName: String,
    val title: String,
    val text: String,
    val receivedAtEpochMs: Long
)

data class ParsedTransaction(
    val amountPaise: Long,
    val direction: TransactionDirection,
    val transactionType: TransactionType,
    val rawMerchant: String,
    val normalizedMerchant: String,
    val categoryId: String,
    val paymentMethod: PaymentMethod,
    val bankName: String?,
    val maskedAccountNumber: String?,
    val referenceNumber: String?,
    val reportedBalancePaise: Long?,
    val occurredAtEpochMs: Long,
    val sourceType: SourceType,
    val sourceIdentifier: String,
    val sourceEventFingerprint: String,
    val extractionConfidence: Double
)

enum class RejectionReason {
    EMPTY_MESSAGE,
    OTP_OR_AUTH,
    PROMOTIONAL,
    BALANCE_ONLY,
    PAYMENT_REQUEST,
    FAILED_TRANSACTION,
    PENDING_TRANSACTION,
    UNSUPPORTED_PACKAGE,
    NO_AMOUNT_FOUND,
    AMBIGUOUS_DIRECTION
}

sealed interface ParseResult {
    data class Parsed(val transaction: ParsedTransaction) : ParseResult
    data class Rejected(val reason: RejectionReason) : ParseResult
}

object TransactionParsingEngine {

    const val GPAY_PACKAGE = "com.google.android.apps.nbu.paisa.user"
    const val PHONEPE_PACKAGE = "com.phonepe.app"
    const val PAYTM_PACKAGE = "net.one97.paytm"
    const val BHIM_PACKAGE = "in.org.npci.upiapp"

    val supportedNotificationPackages: Set<String> = setOf(
        GPAY_PACKAGE,
        PHONEPE_PACKAGE,
        PAYTM_PACKAGE,
        BHIM_PACKAGE
    )

    private val otpRegex = Regex(
        """\b(otp|one[\s-]*time[\s-]*password|verification\s+code|login\s+(code|alert|attempt)|mpin|cvv|do\s+not\s+share|secret\s+code|auth(?:entication)?\s+code)\b""",
        RegexOption.IGNORE_CASE
    )
    private val paymentRequestRegex = Regex(
        """\b(has\s+requested|requested\s+(?:rs\.?|inr|₹|\d)|collect\s+request|pay\s+request|approve\s+to\s+pay|mandate\s+request|requesting\s+(?:rs\.?|inr|₹|\d)|payment\s+request)\b""",
        RegexOption.IGNORE_CASE
    )
    private val failedRegex = Regex(
        """\b(failed|declined|unsuccessful|could\s+not\s+be\s+processed|rejected|insufficient\s+(?:funds|balance)|timed\s*out|cancelled|canceled)\b""",
        RegexOption.IGNORE_CASE
    )
    private val pendingRegex = Regex(
        """\b(pending|is\s+processing|under\s+process|awaiting\s+confirmation|in\s+progress)\b""",
        RegexOption.IGNORE_CASE
    )
    private val promoRegex = Regex(
        """\b(pre[\s-]*approved|apply\s+now|win\s+up\s+to|flat\s+\d+%|use\s+code|cashback\s+up\s+to|emi\s+starting|upgrade\s+now|click\s+here|t&c\s*apply|instant\s+loan|personal\s+loan\s+offer|congratulations|exclusive\s+offer|special\s+offer|avail\s+now)\b""",
        RegexOption.IGNORE_CASE
    )
    private val balanceOnlyVerbRegex = Regex(
        """\b(available\s+balance\s+is|avl\.?\s*bal(?:ance)?\s+is|account\s+balance\s+is|closing\s+balance|statement\s+is\s+ready|e-statement|bill\s+is\s+due|minimum\s+due|total\s+due)\b""",
        RegexOption.IGNORE_CASE
    )

    private val debitVerbRegex = Regex(
        """\b(debited|debit|spent|paid|sent|withdrawn|transferred|purchase|purchased|charged|deducted|dr\.?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val creditVerbRegex = Regex(
        """\b(credited|credit|received|deposited|refunded|refund|cashback\s+credited|reversed|cr\.?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val refundVerbRegex = Regex(
        """\b(refund|refunded|reversal|reversed)\b""",
        RegexOption.IGNORE_CASE
    )
    private val cashbackVerbRegex = Regex(
        """\b(cashback)\b""",
        RegexOption.IGNORE_CASE
    )
    private val atmVerbRegex = Regex(
        """\b(atm|cash\s+withdrawn|withdrawn\s+at\s+atm)\b""",
        RegexOption.IGNORE_CASE
    )
    private val ccRepaymentRegex = Regex(
        """\b(credit\s+card\s+(?:bill|payment)|card\s+bill\s+payment|cc\s+bill)\b""",
        RegexOption.IGNORE_CASE
    )

    private const val AMOUNT_PATTERN = """(?:Rs\.?|INR|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    private val currencyAmountRegex = Regex(AMOUNT_PATTERN, RegexOption.IGNORE_CASE)

    // Matches balance/limit clauses so we extract reportedBalancePaise separately and exclude them from tx amount
    private val balanceClauseRegex = Regex(
        """(?:avl\.?\s*bal(?:ance)?|available\s+bal(?:ance)?|avail\.?\s*bal(?:ance)?|clear\s+bal(?:ance)?|updated\s+bal(?:ance)?|bal(?:ance)?|avl\.?\s*lmt|available\s+limit|credit\s+limit)\s*(?:is|:|-|of)?\s*$AMOUNT_PATTERN""",
        RegexOption.IGNORE_CASE
    )

    private val referenceRegex = Regex(
        """(?:utr(?:\s*no\.?)?|rrn|upi\s*ref(?:\s*no\.?)?|imps\s*ref(?:\s*no\.?)?|ref(?:\s*no\.?|\s*id)?|txn\s*(?:id|ref))\s*[:#-]?\s*([A-Z0-9]{8,22})""",
        RegexOption.IGNORE_CASE
    )

    private val accountMaskRegex = Regex(
        """(?:a/c|acct|account|card)\s*(?:no\.?\s*)?(?:ending\s*(?:with|in)?\s*)?(?:[xX*]{1,8})?([0-9]{4})\b""",
        RegexOption.IGNORE_CASE
    )

    private val merchantPatterns: List<Regex> = listOf(
        Regex("""(?:paid|sent|transferred|trf)\s+(?:(?:rs\.?|inr|₹)\s*[0-9,]+(?:\.[0-9]{1,2})?\s+)?to\s+([A-Za-z0-9@._&'* -]{2,48})""", RegexOption.IGNORE_CASE),
        Regex("""(?:received|credited)\s+(?:(?:rs\.?|inr|₹)\s*[0-9,]+(?:\.[0-9]{1,2})?\s+)?from\s+([A-Za-z0-9@._&'* -]{2,48})""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:at|towards|vpa)\s+([A-Za-z0-9@._&'* -]{2,48})""", RegexOption.IGNORE_CASE),
        Regex("""\binfo\s*:\s*(?:upi|imps|neft|pos)?[/\s-]*([A-Za-z0-9@._&'* -]{2,48})""", RegexOption.IGNORE_CASE),
        Regex("""\bto\s+([A-Za-z0-9@._&'* -]{2,48})""", RegexOption.IGNORE_CASE),
        Regex("""\bfrom\s+([A-Za-z0-9@._&'* -]{2,48})""", RegexOption.IGNORE_CASE)
    )

    private val merchantStopTokensRegex = Regex(
        """\b(on|via|using|ref|utr|rrn|avl|avail|available|bal|balance|if\s+not|call|upi\s*ref|for\s+a/c|from\s+a/c|in\s+a/c|not\s+you|sms)\b.*""",
        RegexOption.IGNORE_CASE
    )

    private val bankSenderMap: List<Pair<Regex, String>> = listOf(
        Regex("""hdfc""", RegexOption.IGNORE_CASE) to "HDFC Bank",
        Regex("""sbi|sbipsg|sbiinb|sbyono""", RegexOption.IGNORE_CASE) to "SBI",
        Regex("""icici""", RegexOption.IGNORE_CASE) to "ICICI Bank",
        Regex("""axis""", RegexOption.IGNORE_CASE) to "Axis Bank",
        Regex("""fedbnk|federal""", RegexOption.IGNORE_CASE) to "Federal Bank",
        Regex("""canbnk|canara""", RegexOption.IGNORE_CASE) to "Canara Bank",
        Regex("""kotak""", RegexOption.IGNORE_CASE) to "Kotak Mahindra Bank"
    )

    fun parseSms(
        input: RawSmsInput,
        userRules: List<MerchantRule> = emptyList(),
        sourceType: SourceType = SourceType.BANK_SMS
    ): ParseResult {
        val body = input.body.trim()
        if (body.isEmpty()) return ParseResult.Rejected(RejectionReason.EMPTY_MESSAGE)

        checkRejections(body)?.let { return ParseResult.Rejected(it) }

        val reportedBalancePaise = extractBalancePaise(body)
        val bodyWithoutBalances = balanceClauseRegex.replace(body, " ")

        val amountPaise = extractPrimaryAmountPaise(bodyWithoutBalances)
            ?: return ParseResult.Rejected(RejectionReason.NO_AMOUNT_FOUND)

        val direction = detectDirection(bodyWithoutBalances)
            ?: return ParseResult.Rejected(RejectionReason.AMBIGUOUS_DIRECTION)

        val txType = detectTransactionType(bodyWithoutBalances, direction)
        val paymentMethod = detectPaymentMethod(bodyWithoutBalances)
        val bankName = detectBankName(input.sender, body)
        val maskedAccount = extractMaskedAccount(body)
        val refNumber = extractReference(body)
        val rawMerchant = extractMerchant(bodyWithoutBalances, direction, bankName)
        val normalizedMerchant = MerchantNormalizer.normalize(rawMerchant, userRules)
        val categoryId = CategoryClassifier.classify(
            rawMerchant = rawMerchant,
            normalizedMerchant = normalizedMerchant,
            direction = direction,
            transactionType = txType,
            userRules = userRules
        )

        val fingerprint = computeFingerprint(
            sourceType = sourceType,
            sourceIdentifier = input.sender,
            occurredAtEpochMs = input.receivedAtEpochMs,
            amountPaise = amountPaise,
            referenceNumber = refNumber
        )

        val confidence = computeConfidence(
            hasReference = refNumber != null,
            hasBank = bankName != null,
            hasMerchant = rawMerchant != "Unknown Merchant"
        )

        return ParseResult.Parsed(
            ParsedTransaction(
                amountPaise = amountPaise,
                direction = direction,
                transactionType = txType,
                rawMerchant = rawMerchant,
                normalizedMerchant = normalizedMerchant,
                categoryId = categoryId,
                paymentMethod = paymentMethod,
                bankName = bankName,
                maskedAccountNumber = maskedAccount,
                referenceNumber = refNumber,
                reportedBalancePaise = reportedBalancePaise,
                occurredAtEpochMs = input.receivedAtEpochMs,
                sourceType = sourceType,
                sourceIdentifier = input.sender,
                sourceEventFingerprint = fingerprint,
                extractionConfidence = confidence
            )
        )
    }

    fun parseNotification(
        input: RawNotificationInput,
        userRules: List<MerchantRule> = emptyList()
    ): ParseResult {
        if (input.packageName !in supportedNotificationPackages) {
            return ParseResult.Rejected(RejectionReason.UNSUPPORTED_PACKAGE)
        }
        val combined = "${input.title.trim()} ${input.text.trim()}".trim()
        if (combined.isEmpty()) return ParseResult.Rejected(RejectionReason.EMPTY_MESSAGE)

        checkRejections(combined)?.let { return ParseResult.Rejected(it) }

        val reportedBalancePaise = extractBalancePaise(combined)
        val cleanedText = balanceClauseRegex.replace(combined, " ")

        val amountPaise = extractPrimaryAmountPaise(cleanedText)
            ?: return ParseResult.Rejected(RejectionReason.NO_AMOUNT_FOUND)

        val direction = detectDirection(cleanedText)
            ?: return ParseResult.Rejected(RejectionReason.AMBIGUOUS_DIRECTION)

        val txType = detectTransactionType(cleanedText, direction)
        val refNumber = extractReference(combined)
        val rawMerchant = extractNotificationMerchant(input.title, input.text, cleanedText, direction)
        val normalizedMerchant = MerchantNormalizer.normalize(rawMerchant, userRules)
        val categoryId = CategoryClassifier.classify(
            rawMerchant = rawMerchant,
            normalizedMerchant = normalizedMerchant,
            direction = direction,
            transactionType = txType,
            userRules = userRules
        )

        val fingerprint = computeFingerprint(
            sourceType = SourceType.PAYMENT_NOTIFICATION,
            sourceIdentifier = input.packageName,
            occurredAtEpochMs = input.receivedAtEpochMs,
            amountPaise = amountPaise,
            referenceNumber = refNumber
        )

        val confidence = computeConfidence(
            hasReference = refNumber != null,
            hasBank = true,
            hasMerchant = rawMerchant != "Unknown Merchant"
        )

        return ParseResult.Parsed(
            ParsedTransaction(
                amountPaise = amountPaise,
                direction = direction,
                transactionType = txType,
                rawMerchant = rawMerchant,
                normalizedMerchant = normalizedMerchant,
                categoryId = categoryId,
                paymentMethod = PaymentMethod.UPI,
                bankName = detectBankName("", combined),
                maskedAccountNumber = extractMaskedAccount(combined),
                referenceNumber = refNumber,
                reportedBalancePaise = reportedBalancePaise,
                occurredAtEpochMs = input.receivedAtEpochMs,
                sourceType = SourceType.PAYMENT_NOTIFICATION,
                sourceIdentifier = input.packageName,
                sourceEventFingerprint = fingerprint,
                extractionConfidence = confidence
            )
        )
    }

    internal fun parseAmountStringToPaise(rawNumber: String): Long? {
        val cleaned = rawNumber.replace(",", "").trim()
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split('.')
        if (parts.size > 2) return null
        val rupees = parts[0].toLongOrNull() ?: return null
        if (rupees < 0L) return null
        val paise = when {
            parts.size == 1 -> 0L
            parts[1].isEmpty() -> 0L
            parts[1].length == 1 -> (parts[1].toLongOrNull() ?: return null) * 10L
            parts[1].length == 2 -> parts[1].toLongOrNull() ?: return null
            else -> return null
        }
        return rupees * 100L + paise
    }

    private fun checkRejections(text: String): RejectionReason? {
        if (otpRegex.containsMatchIn(text)) return RejectionReason.OTP_OR_AUTH
        if (paymentRequestRegex.containsMatchIn(text)) return RejectionReason.PAYMENT_REQUEST
        if (failedRegex.containsMatchIn(text)) return RejectionReason.FAILED_TRANSACTION
        if (pendingRegex.containsMatchIn(text)) return RejectionReason.PENDING_TRANSACTION
        if (promoRegex.containsMatchIn(text)) return RejectionReason.PROMOTIONAL

        val hasTxVerb = debitVerbRegex.containsMatchIn(text) || creditVerbRegex.containsMatchIn(text)
        if (!hasTxVerb && (balanceOnlyVerbRegex.containsMatchIn(text) || balanceClauseRegex.containsMatchIn(text))) {
            return RejectionReason.BALANCE_ONLY
        }
        return null
    }

    private fun extractBalancePaise(text: String): Long? {
        val match = balanceClauseRegex.find(text) ?: return null
        return parseAmountStringToPaise(match.groupValues[1])
    }

    private fun extractPrimaryAmountPaise(textWithoutBalances: String): Long? {
        val match = currencyAmountRegex.find(textWithoutBalances) ?: return null
        return parseAmountStringToPaise(match.groupValues[1])?.takeIf { it > 0L }
    }

    private fun detectDirection(text: String): TransactionDirection? {
        val debitMatch = debitVerbRegex.find(text)
        val creditMatch = creditVerbRegex.find(text)
        return when {
            debitMatch != null && creditMatch == null -> TransactionDirection.EXPENSE
            creditMatch != null && debitMatch == null -> TransactionDirection.INCOME
            debitMatch != null && creditMatch != null -> {
                // Whichever verb appears first in the primary clause wins (e.g. "debited ... credited to merchant")
                if (debitMatch.range.first <= creditMatch.range.first) {
                    TransactionDirection.EXPENSE
                } else {
                    TransactionDirection.INCOME
                }
            }
            else -> null
        }
    }

    private fun detectTransactionType(text: String, direction: TransactionDirection): TransactionType = when {
        direction == TransactionDirection.INCOME && refundVerbRegex.containsMatchIn(text) -> TransactionType.REFUND
        direction == TransactionDirection.INCOME && cashbackVerbRegex.containsMatchIn(text) -> TransactionType.CASHBACK
        direction == TransactionDirection.EXPENSE && atmVerbRegex.containsMatchIn(text) -> TransactionType.ATM_WITHDRAWAL
        direction == TransactionDirection.EXPENSE && ccRepaymentRegex.containsMatchIn(text) -> TransactionType.CREDIT_CARD_REPAYMENT
        else -> TransactionType.STANDARD
    }

    private fun detectPaymentMethod(text: String): PaymentMethod = when {
        Regex("""\bupi\b|vpa|@[a-z]{2,}|\bsent\s+(?:rs\.?|inr|₹).*\bref\s+\d{12}\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> PaymentMethod.UPI
        Regex("""\bimps\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> PaymentMethod.IMPS
        Regex("""\bneft\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> PaymentMethod.NEFT
        Regex("""\brtgs\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> PaymentMethod.RTGS
        Regex("""\bcredit\s*card\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> PaymentMethod.CREDIT_CARD
        Regex("""\bdebit\s*card\b|\bpos\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> PaymentMethod.DEBIT_CARD
        atmVerbRegex.containsMatchIn(text) -> PaymentMethod.ATM
        Regex("""\bnet\s*banking\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> PaymentMethod.NET_BANKING
        Regex("""\bwallet\b""", RegexOption.IGNORE_CASE).containsMatchIn(text) -> PaymentMethod.WALLET
        else -> PaymentMethod.OTHER
    }

    private fun detectBankName(sender: String, body: String): String? {
        for ((pattern, name) in bankSenderMap) {
            if (pattern.containsMatchIn(sender)) return name
        }
        for ((pattern, name) in bankSenderMap) {
            if (pattern.containsMatchIn(body)) return name
        }
        return null
    }

    private fun extractMaskedAccount(text: String): String? {
        val match = accountMaskRegex.find(text) ?: return null
        return "XX${match.groupValues[1]}"
    }

    private fun extractReference(text: String): String? {
        val match = referenceRegex.find(text) ?: return null
        return match.groupValues[1].uppercase()
    }

    private fun extractMerchant(
        textWithoutBalances: String,
        direction: TransactionDirection,
        bankName: String?
    ): String {
        val orderedPatterns = if (direction == TransactionDirection.INCOME) {
            listOf(merchantPatterns[1], merchantPatterns[5], merchantPatterns[3], merchantPatterns[2], merchantPatterns[0], merchantPatterns[4])
        } else {
            merchantPatterns
        }
        for (pattern in orderedPatterns) {
            val match = pattern.find(textWithoutBalances) ?: continue
            val candidate = cleanMerchantCandidate(match.groupValues[1])
            if (candidate.isNotEmpty() && !candidate.equals(bankName, ignoreCase = true)) {
                return candidate
            }
        }
        return "Unknown Merchant"
    }

    private fun extractNotificationMerchant(title: String, text: String, combinedClean: String, direction: TransactionDirection): String {
        val fromCombined = extractMerchant(combinedClean, direction, null)
        if (fromCombined != "Unknown Merchant") return fromCombined

        // Fallback: often notification title is the merchant name (e.g., "Swiggy" / "Paid ₹450")
        val cleanTitle = cleanMerchantCandidate(title)
        if (cleanTitle.isNotEmpty() &&
            !Regex("""^(google\s*pay|gpay|phonepe|paytm|bhim|payment\s+(successful|sent|received)|money\s+(sent|received))$""", RegexOption.IGNORE_CASE)
                .matches(cleanTitle)
        ) {
            return cleanTitle
        }
        return "Unknown Merchant"
    }

    private fun cleanMerchantCandidate(raw: String): String {
        val truncated = raw
            .replace(merchantStopTokensRegex, "")
            .replace(Regex("""[.,;:/-]+$"""), "")
            .trim()
        // Reject if it's an account/bank reference like "A/c XX1234" or "Kotak Bank A" or purely digits
        if (truncated.isEmpty() ||
            truncated.all { it.isDigit() } ||
            Regex("""\b(a/c|acct|account|your|bank)\b""", RegexOption.IGNORE_CASE).containsMatchIn(truncated)
        ) {
            return ""
        }
        return truncated
    }

    private fun computeConfidence(hasReference: Boolean, hasBank: Boolean, hasMerchant: Boolean): Double {
        var score = 0.70
        if (hasReference) score += 0.15
        if (hasBank) score += 0.08
        if (hasMerchant) score += 0.07
        return score.coerceAtMost(0.99)
    }

    private fun computeFingerprint(
        sourceType: SourceType,
        sourceIdentifier: String,
        occurredAtEpochMs: Long,
        amountPaise: Long,
        referenceNumber: String?
    ): String {
        val payload = "${sourceType.name}|${sourceIdentifier.lowercase()}|$occurredAtEpochMs|$amountPaise|${referenceNumber.orEmpty()}"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
