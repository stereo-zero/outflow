import Foundation

public enum MerchantNormalizer {
    private static let canonicalAliases: [(String, String)] = [
        (#"\bswiggy\s*instamart\b"#, "Swiggy Instamart"),
        (#"\bswiggy\b"#, "Swiggy"),
        (#"\bzomato\b"#, "Zomato"),
        (#"\buber\b"#, "Uber"),
        (#"\b(ola\s*cabs?|ani\s*technologies)\b"#, "Ola"),
        (#"\brapido\b"#, "Rapido"),
        (#"\bamazon\s*pay\b"#, "Amazon Pay"),
        (#"\b(amazon|amzn)\b"#, "Amazon"),
        (#"\bflipkart\b"#, "Flipkart"),
        (#"\bmyntra\b"#, "Myntra"),
        (#"\bnykaa\b"#, "Nykaa"),
        (#"\bblue\s*tokai\b"#, "Blue Tokai"),
        (#"\bstarbucks\b"#, "Starbucks"),
        (#"\bthird\s*wave\s*coffee\b"#, "Third Wave Coffee"),
        (#"\bdominos?\b"#, "Domino's"),
        (#"\bmcdonald'?s?\b"#, "McDonald's"),
        (#"\bblinkit\b"#, "Blinkit"),
        (#"\bzepto\b"#, "Zepto"),
        (#"\bbig\s*basket\b"#, "BigBasket"),
        (#"\bd\s*mart\b"#, "DMart"),
        (#"\bnetflix\b"#, "Netflix"),
        (#"\bspotify\b"#, "Spotify"),
        (#"\byoutube\b"#, "YouTube"),
        (#"\bapple\.com|apple\s*services\b"#, "Apple"),
        (#"\bgoogle\s*play\b"#, "Google Play"),
        (#"\bhotstar|jiohotstar\b"#, "JioHotstar"),
        (#"\bairtel\b"#, "Airtel"),
        (#"\bjio\b"#, "Jio"),
        (#"\b(vodafone|vi\s*india)\b"#, "Vi"),
        (#"\bbescom\b"#, "BESCOM"),
        (#"\btata\s*power\b"#, "Tata Power"),
        (#"\bapollo\s*pharmacy\b"#, "Apollo Pharmacy"),
        (#"\bpharmeasy\b"#, "PharmEasy"),
        (#"\b1mg|tata\s*1mg\b"#, "1mg"),
        (#"\birctc\b"#, "IRCTC"),
        (#"\bindigo\b"#, "IndiGo"),
        (#"\bmakemytrip\b"#, "MakeMyTrip"),
        (#"\bbookmyshow\b"#, "BookMyShow"),
        (#"\bzerodha\b"#, "Zerodha"),
        (#"\bgroww\b"#, "Groww"),
        (#"\bcred\b"#, "CRED")
    ]

    public static func normalize(
        _ rawMerchant: String,
        userRules: [MerchantRule] = []
    ) -> String {
        let trimmed = rawMerchant.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "Unknown Merchant" }

        if let rule = findMatchingRule(trimmed, userRules: userRules),
           !rule.normalizedMerchant.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return rule.normalizedMerchant.trimmingCharacters(in: .whitespacesAndNewlines)
        }

        for (pattern, canonical) in canonicalAliases {
            if matches(trimmed, pattern: pattern) { return canonical }
        }

        var cleaned = trimmed
        cleaned = replacing(cleaned, pattern: #"@[a-z0-9._-]+"#, with: " ")
        cleaned = replacing(cleaned, pattern: #"(\*[a-z0-9_-]+|\b(order|txn|ref|id)[#:\s-]*[a-z0-9]+\b)"#, with: " ")
        cleaned = replacing(cleaned, pattern: #"[^A-Za-z0-9&'\s]"#, with: " ")
        cleaned = replacing(cleaned, pattern: #"\b(pvt\.?\s*ltd\.?|private\s+limited|ltd\.?|limited|llp|inc\.?|india|online|payments?|services?|technologies?|tech|store)\b"#, with: " ")
        cleaned = replacing(cleaned, pattern: #"\s+"#, with: " ").trimmingCharacters(in: .whitespacesAndNewlines)

        if cleaned.isEmpty {
            cleaned = replacing(trimmed, pattern: #"@[a-z0-9._-]+"#, with: " ")
            cleaned = replacing(cleaned, pattern: #"[^A-Za-z0-9&'\s]"#, with: " ")
            cleaned = replacing(cleaned, pattern: #"\s+"#, with: " ").trimmingCharacters(in: .whitespacesAndNewlines)
        }
        guard !cleaned.isEmpty else { return "Unknown Merchant" }

        for (pattern, canonical) in canonicalAliases {
            if matches(cleaned, pattern: pattern) { return canonical }
        }

        return cleaned.split(separator: " ").map { word -> String in
            let s = String(word)
            if s.count <= 3 && s.allSatisfy({ $0.isUppercase }) {
                return s
            }
            return s.lowercased().prefix(1).uppercased() + s.lowercased().dropFirst()
        }.joined(separator: " ")
    }

    internal static func findMatchingRule(_ merchantText: String, userRules: [MerchantRule]) -> MerchantRule? {
        guard !userRules.isEmpty else { return nil }
        let lower = merchantText.lowercased()
        return userRules
            .sorted { $0.priority > $1.priority }
            .first { rule in
                let pattern = rule.merchantPattern.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                return !pattern.isEmpty && (lower == pattern || lower.contains(pattern))
            }
    }

    fileprivate static func matches(_ text: String, pattern: String) -> Bool {
        (try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]))
            .map { $0.firstMatch(in: text, range: NSRange(text.startIndex..., in: text)) != nil } ?? false
    }

    private static func replacing(_ text: String, pattern: String, with replacement: String) -> String {
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else { return text }
        return regex.stringByReplacingMatches(in: text, range: NSRange(text.startIndex..., in: text), withTemplate: replacement)
    }
}

public enum CategoryClassifier {
    private static let exactMerchantCategoryMap: [String: String] = [
        "swiggy": "cat_food", "zomato": "cat_food", "blue tokai": "cat_food",
        "starbucks": "cat_food", "third wave coffee": "cat_food", "domino's": "cat_food", "mcdonald's": "cat_food",
        "swiggy instamart": "cat_groceries", "blinkit": "cat_groceries", "zepto": "cat_groceries",
        "bigbasket": "cat_groceries", "dmart": "cat_groceries",
        "uber": "cat_transport", "ola": "cat_transport", "rapido": "cat_transport",
        "amazon": "cat_shopping", "amazon pay": "cat_shopping", "flipkart": "cat_shopping",
        "myntra": "cat_shopping", "nykaa": "cat_personal_care",
        "netflix": "cat_subscriptions", "spotify": "cat_subscriptions", "youtube": "cat_subscriptions",
        "apple": "cat_subscriptions", "google play": "cat_subscriptions", "jiohotstar": "cat_subscriptions",
        "airtel": "cat_bills", "jio": "cat_bills", "vi": "cat_bills",
        "bescom": "cat_bills", "tata power": "cat_bills", "cred": "cat_bills",
        "apollo pharmacy": "cat_healthcare", "pharmeasy": "cat_healthcare", "1mg": "cat_healthcare",
        "irctc": "cat_travel", "indigo": "cat_travel", "makemytrip": "cat_travel",
        "bookmyshow": "cat_entertainment",
        "zerodha": "cat_investments", "groww": "cat_investments"
    ]

    private static let keywordRules: [(String, String)] = [
        (#"\b(cafe|coffee|bakery|restaurant|biryani|pizza|burger|kitchen|dining|eatery|chai|tea|bistro|food|canteen)\b"#, "cat_food"),
        (#"\b(grocery|groceries|supermarket|mart|vegetables|fruits|fresh|kirana|milk|dairy)\b"#, "cat_groceries"),
        (#"\b(petrol|fuel|diesel|hpcl|bpcl|iocl|indian\s*oil|shell|cab|auto|metro|toll|fastag|parking|bus)\b"#, "cat_transport"),
        (#"\b(pharmacy|medical|hospital|clinic|labs?|diagnostics?|doctor|dental|health|medplus)\b"#, "cat_healthcare"),
        (#"\b(electric|electricity|water\s*bill|gas\s*bill|broadband|fiber|recharge|dth|postpaid|prepaid|utility|billdesk|bbps)\b"#, "cat_bills"),
        (#"\b(cinema|pvr|inox|movie|theatre|gaming|steam|playstation|concert)\b"#, "cat_entertainment"),
        (#"\b(flight|airlines?|hotel|resort|railways?|train|booking|oyo|airbnb|redbus)\b"#, "cat_travel"),
        (#"\b(school|college|tuition|course|udemy|coursera|university|books?|exam)\b"#, "cat_education"),
        (#"\b(salon|spa|barber|grooming|cosmetics|gym|fitness|cult\.?fit)\b"#, "cat_personal_care"),
        (#"\b(mutual\s*fund|sip|nps|ppf|demat|broking|stocks?|upstox|kuvera|coin)\b"#, "cat_investments"),
        (#"\b(subscription|membership|prime|icloud|chatgpt|openai)\b"#, "cat_subscriptions"),
        (#"\b(mall|fashion|apparel|clothing|electronics|croma|reliance\s*digital|ikea|decathlon)\b"#, "cat_shopping")
    ]

    private static let incomeKeywordRules: [(String, String)] = [
        (#"\b(salary|payroll|stipend|wages)\b"#, "cat_salary"),
        (#"\b(freelance|consulting|invoice|payout)\b"#, "cat_freelance"),
        (#"\b(interest|dividend|int\.?\s*pd)\b"#, "cat_interest"),
        (#"\b(refund|cashback|reversal|reward)\b"#, "cat_refund")
    ]

    public static func classify(
        rawMerchant: String,
        normalizedMerchant: String,
        direction: TransactionDirection = .expense,
        transactionType: TransactionType = .standard,
        userRules: [MerchantRule] = []
    ) -> String {
        if transactionType == .internalTransfer { return "cat_transfers" }
        if transactionType == .refund || transactionType == .reversal || transactionType == .cashback {
            return "cat_refund"
        }

        if let rule = MerchantNormalizer.findMatchingRule(rawMerchant, userRules: userRules)
            ?? MerchantNormalizer.findMatchingRule(normalizedMerchant, userRules: userRules),
           !rule.categoryId.isEmpty {
            return rule.categoryId
        }

        let combined = "\(rawMerchant) \(normalizedMerchant)"
        if direction == .income {
            for (pattern, catId) in incomeKeywordRules {
                if MerchantNormalizer.matches(combined, pattern: pattern) { return catId }
            }
            return "cat_other_income"
        }

        if let exact = exactMerchantCategoryMap[normalizedMerchant.lowercased()] {
            return exact
        }

        for (pattern, catId) in keywordRules {
            if MerchantNormalizer.matches(combined, pattern: pattern) { return catId }
        }
        return "cat_others"
    }
}
