package com.outflow.domain.parser

import com.outflow.domain.model.MerchantRule
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.model.TransactionType

object CategoryClassifier {

    private val exactMerchantCategoryMap: Map<String, String> = mapOf(
        // Food & Dining
        "swiggy" to "cat_food",
        "zomato" to "cat_food",
        "blue tokai" to "cat_food",
        "starbucks" to "cat_food",
        "third wave coffee" to "cat_food",
        "domino's" to "cat_food",
        "mcdonald's" to "cat_food",
        // Groceries
        "swiggy instamart" to "cat_groceries",
        "blinkit" to "cat_groceries",
        "zepto" to "cat_groceries",
        "bigbasket" to "cat_groceries",
        "dmart" to "cat_groceries",
        // Transport
        "uber" to "cat_transport",
        "ola" to "cat_transport",
        "rapido" to "cat_transport",
        // Shopping
        "amazon" to "cat_shopping",
        "amazon pay" to "cat_shopping",
        "flipkart" to "cat_shopping",
        "myntra" to "cat_shopping",
        "nykaa" to "cat_personal_care",
        // Subscriptions
        "netflix" to "cat_subscriptions",
        "spotify" to "cat_subscriptions",
        "youtube" to "cat_subscriptions",
        "apple" to "cat_subscriptions",
        "google play" to "cat_subscriptions",
        "jiohotstar" to "cat_subscriptions",
        // Bills & Utilities
        "airtel" to "cat_bills",
        "jio" to "cat_bills",
        "vi" to "cat_bills",
        "bescom" to "cat_bills",
        "tata power" to "cat_bills",
        "cred" to "cat_bills",
        // Healthcare
        "apollo pharmacy" to "cat_healthcare",
        "pharmeasy" to "cat_healthcare",
        "1mg" to "cat_healthcare",
        // Travel
        "irctc" to "cat_travel",
        "indigo" to "cat_travel",
        "makemytrip" to "cat_travel",
        // Entertainment
        "bookmyshow" to "cat_entertainment",
        // Investments
        "zerodha" to "cat_investments",
        "groww" to "cat_investments"
    )

    private val keywordRules: List<Pair<Regex, String>> = listOf(
        Regex("""\b(cafe|coffee|bakery|restaurant|biryani|pizza|burger|kitchen|dining|eatery|chai|tea|bistro|food|canteen)\b""", RegexOption.IGNORE_CASE) to "cat_food",
        Regex("""\b(grocery|groceries|supermarket|mart|vegetables|fruits|fresh|kirana|milk|dairy)\b""", RegexOption.IGNORE_CASE) to "cat_groceries",
        Regex("""\b(petrol|fuel|diesel|hpcl|bpcl|iocl|indian\s*oil|shell|cab|auto|metro|toll|fastag|parking|bus)\b""", RegexOption.IGNORE_CASE) to "cat_transport",
        Regex("""\b(pharmacy|medical|hospital|clinic|labs?|diagnostics?|doctor|dental|health|medplus)\b""", RegexOption.IGNORE_CASE) to "cat_healthcare",
        Regex("""\b(electric|electricity|water\s*bill|gas\s*bill|broadband|fiber|recharge|dth|postpaid|prepaid|utility|billdesk|bbps)\b""", RegexOption.IGNORE_CASE) to "cat_bills",
        Regex("""\b(cinema|pvr|inox|movie|theatre|gaming|steam|playstation|concert)\b""", RegexOption.IGNORE_CASE) to "cat_entertainment",
        Regex("""\b(flight|airlines?|hotel|resort|railways?|train|booking|oyo|airbnb|redbus)\b""", RegexOption.IGNORE_CASE) to "cat_travel",
        Regex("""\b(school|college|tuition|course|udemy|coursera|university|books?|exam)\b""", RegexOption.IGNORE_CASE) to "cat_education",
        Regex("""\b(salon|spa|barber|grooming|cosmetics|gym|fitness|cult\.?fit)\b""", RegexOption.IGNORE_CASE) to "cat_personal_care",
        Regex("""\b(mutual\s*fund|sip|nps|ppf|demat|broking|stocks?|upstox|kuvera|coin)\b""", RegexOption.IGNORE_CASE) to "cat_investments",
        Regex("""\b(subscription|membership|prime|icloud|chatgpt|openai)\b""", RegexOption.IGNORE_CASE) to "cat_subscriptions",
        Regex("""\b(mall|fashion|apparel|clothing|electronics|croma|reliance\s*digital|ikea|decathlon)\b""", RegexOption.IGNORE_CASE) to "cat_shopping"
    )

    private val incomeKeywordRules: List<Pair<Regex, String>> = listOf(
        Regex("""\b(salary|payroll|stipend|wages)\b""", RegexOption.IGNORE_CASE) to "cat_salary",
        Regex("""\b(freelance|consulting|invoice|payout)\b""", RegexOption.IGNORE_CASE) to "cat_freelance",
        Regex("""\b(interest|dividend|int\.?\s*pd)\b""", RegexOption.IGNORE_CASE) to "cat_interest",
        Regex("""\b(refund|cashback|reversal|reward)\b""", RegexOption.IGNORE_CASE) to "cat_refund"
    )

    fun classify(
        rawMerchant: String,
        normalizedMerchant: String,
        direction: TransactionDirection = TransactionDirection.EXPENSE,
        transactionType: TransactionType = TransactionType.STANDARD,
        userRules: List<MerchantRule> = emptyList()
    ): String {
        if (transactionType == TransactionType.INTERNAL_TRANSFER) return "cat_transfers"
        if (transactionType == TransactionType.REFUND ||
            transactionType == TransactionType.REVERSAL ||
            transactionType == TransactionType.CASHBACK
        ) {
            return "cat_refund"
        }

        // 1. User MerchantRule (highest priority)
        val matchedRule = MerchantNormalizer.findMatchingRule(rawMerchant, userRules)
            ?: MerchantNormalizer.findMatchingRule(normalizedMerchant, userRules)
        if (matchedRule != null && matchedRule.categoryId.isNotBlank()) {
            return matchedRule.categoryId
        }

        if (direction == TransactionDirection.INCOME) {
            val combined = "$rawMerchant $normalizedMerchant"
            for ((regex, catId) in incomeKeywordRules) {
                if (regex.containsMatchIn(combined)) return catId
            }
            return "cat_other_income"
        }

        // 2. Exact normalized merchant map
        exactMerchantCategoryMap[normalizedMerchant.lowercase()]?.let { return it }

        // 3. Keyword match
        val combined = "$rawMerchant $normalizedMerchant"
        for ((regex, catId) in keywordRules) {
            if (regex.containsMatchIn(combined)) return catId
        }

        // 4. Fallback
        return "cat_others"
    }
}
