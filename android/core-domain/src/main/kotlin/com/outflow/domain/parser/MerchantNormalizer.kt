package com.outflow.domain.parser

import com.outflow.domain.model.MerchantRule

object MerchantNormalizer {

    private val canonicalAliases: List<Pair<Regex, String>> = listOf(
        Regex("""\bswiggy\s*instamart\b""", RegexOption.IGNORE_CASE) to "Swiggy Instamart",
        Regex("""\bswiggy\b""", RegexOption.IGNORE_CASE) to "Swiggy",
        Regex("""\bzomato\b""", RegexOption.IGNORE_CASE) to "Zomato",
        Regex("""\buber\b""", RegexOption.IGNORE_CASE) to "Uber",
        Regex("""\b(ola\s*cabs?|ani\s*technologies)\b""", RegexOption.IGNORE_CASE) to "Ola",
        Regex("""\brapido\b""", RegexOption.IGNORE_CASE) to "Rapido",
        Regex("""\bamazon\s*pay\b""", RegexOption.IGNORE_CASE) to "Amazon Pay",
        Regex("""\b(amazon|amzn)\b""", RegexOption.IGNORE_CASE) to "Amazon",
        Regex("""\bflipkart\b""", RegexOption.IGNORE_CASE) to "Flipkart",
        Regex("""\bmyntra\b""", RegexOption.IGNORE_CASE) to "Myntra",
        Regex("""\bnykaa\b""", RegexOption.IGNORE_CASE) to "Nykaa",
        Regex("""\bblue\s*tokai\b""", RegexOption.IGNORE_CASE) to "Blue Tokai",
        Regex("""\bstarbucks\b""", RegexOption.IGNORE_CASE) to "Starbucks",
        Regex("""\bthird\s*wave\s*coffee\b""", RegexOption.IGNORE_CASE) to "Third Wave Coffee",
        Regex("""\bdominos?\b""", RegexOption.IGNORE_CASE) to "Domino's",
        Regex("""\bmcdonald'?s?\b""", RegexOption.IGNORE_CASE) to "McDonald's",
        Regex("""\bblinkit\b""", RegexOption.IGNORE_CASE) to "Blinkit",
        Regex("""\bzepto\b""", RegexOption.IGNORE_CASE) to "Zepto",
        Regex("""\bbig\s*basket\b""", RegexOption.IGNORE_CASE) to "BigBasket",
        Regex("""\bd\s*mart\b""", RegexOption.IGNORE_CASE) to "DMart",
        Regex("""\bnetflix\b""", RegexOption.IGNORE_CASE) to "Netflix",
        Regex("""\bspotify\b""", RegexOption.IGNORE_CASE) to "Spotify",
        Regex("""\byoutube\b""", RegexOption.IGNORE_CASE) to "YouTube",
        Regex("""\bapple\.com|apple\s*services\b""", RegexOption.IGNORE_CASE) to "Apple",
        Regex("""\bgoogle\s*play\b""", RegexOption.IGNORE_CASE) to "Google Play",
        Regex("""\bhotstar|jiohotstar\b""", RegexOption.IGNORE_CASE) to "JioHotstar",
        Regex("""\bairtel\b""", RegexOption.IGNORE_CASE) to "Airtel",
        Regex("""\bjio\b""", RegexOption.IGNORE_CASE) to "Jio",
        Regex("""\b(vodafone|vi\s*india)\b""", RegexOption.IGNORE_CASE) to "Vi",
        Regex("""\bbescom\b""", RegexOption.IGNORE_CASE) to "BESCOM",
        Regex("""\btata\s*power\b""", RegexOption.IGNORE_CASE) to "Tata Power",
        Regex("""\bapollo\s*pharmacy\b""", RegexOption.IGNORE_CASE) to "Apollo Pharmacy",
        Regex("""\bpharmeasy\b""", RegexOption.IGNORE_CASE) to "PharmEasy",
        Regex("""\b1mg|tata\s*1mg\b""", RegexOption.IGNORE_CASE) to "1mg",
        Regex("""\birctc\b""", RegexOption.IGNORE_CASE) to "IRCTC",
        Regex("""\bindigo\b""", RegexOption.IGNORE_CASE) to "IndiGo",
        Regex("""\bmakemytrip\b""", RegexOption.IGNORE_CASE) to "MakeMyTrip",
        Regex("""\bbookmyshow\b""", RegexOption.IGNORE_CASE) to "BookMyShow",
        Regex("""\bzerodha\b""", RegexOption.IGNORE_CASE) to "Zerodha",
        Regex("""\bgroww\b""", RegexOption.IGNORE_CASE) to "Groww",
        Regex("""\bcred\b""", RegexOption.IGNORE_CASE) to "CRED"
    )

    private val vpaSuffixRegex = Regex("""@[a-z0-9._-]+""", RegexOption.IGNORE_CASE)
    private val orderSuffixRegex = Regex("""(\*[a-z0-9_-]+|\b(order|txn|ref|id)[#:\s-]*[a-z0-9]+\b)""", RegexOption.IGNORE_CASE)
    private val corporateSuffixRegex = Regex(
        """\b(pvt\.?\s*ltd\.?|private\s+limited|ltd\.?|limited|llp|inc\.?|india|online|payments?|services?|technologies?|tech|store)\b""",
        RegexOption.IGNORE_CASE
    )
    private val nonWordNoiseRegex = Regex("""[^A-Za-z0-9&'\s]""")
    private val multiSpaceRegex = Regex("""\s+""")

    fun normalize(
        rawMerchant: String,
        userRules: List<MerchantRule> = emptyList()
    ): String {
        val trimmed = rawMerchant.trim()
        if (trimmed.isEmpty()) return "Unknown Merchant"

        // 1. User MerchantRule override (highest priority)
        val matchedRule = findMatchingRule(trimmed, userRules)
        if (matchedRule != null && matchedRule.normalizedMerchant.isNotBlank()) {
            return matchedRule.normalizedMerchant.trim()
        }

        // 2. Canonical alias match against raw string
        for ((pattern, canonical) in canonicalAliases) {
            if (pattern.containsMatchIn(trimmed)) return canonical
        }

        // 3. Clean VPA, order codes, corporate suffixes, punctuation
        var cleaned = trimmed
            .replace(vpaSuffixRegex, " ")
            .replace(orderSuffixRegex, " ")
            .replace(nonWordNoiseRegex, " ")
            .replace(corporateSuffixRegex, " ")
            .replace(multiSpaceRegex, " ")
            .trim()

        if (cleaned.isEmpty()) {
            cleaned = trimmed
                .replace(vpaSuffixRegex, " ")
                .replace(nonWordNoiseRegex, " ")
                .replace(multiSpaceRegex, " ")
                .trim()
        }
        if (cleaned.isEmpty()) return "Unknown Merchant"

        // Re-check canonical alias after cleaning
        for ((pattern, canonical) in canonicalAliases) {
            if (pattern.containsMatchIn(cleaned)) return canonical
        }

        return cleaned.split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                if (word.length <= 3 && word.all { it.isUpperCase() }) {
                    word
                } else {
                    word.lowercase().replaceFirstChar { it.uppercaseChar() }
                }
            }
    }

    internal fun findMatchingRule(
        merchantText: String,
        userRules: List<MerchantRule>
    ): MerchantRule? {
        if (userRules.isEmpty()) return null
        val lower = merchantText.lowercase()
        return userRules
            .sortedByDescending { it.priority }
            .firstOrNull { rule ->
                val pattern = rule.merchantPattern.trim().lowercase()
                pattern.isNotEmpty() && (lower == pattern || lower.contains(pattern))
            }
    }
}
