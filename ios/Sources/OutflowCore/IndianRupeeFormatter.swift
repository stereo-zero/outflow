import Foundation

public enum IndianRupeeFormatter {
    public static let rupeeSymbol = "\u{20B9}"
    public static let maskedDisplay = "\u{20B9} \u{2022}\u{2022}\u{2022}\u{2022}\u{2022}\u{2022}"

    public static func formatPaise(
        _ paise: Int64,
        showPaiseIfNonZero: Bool = true,
        masked: Bool = false
    ) -> String {
        if masked { return maskedDisplay }

        let negative = paise < 0
        let absPaise: UInt64 = paise == Int64.min ? UInt64(Int64.max) : UInt64(negative ? -paise : paise)
        let rupees = absPaise / 100
        let remPaise = Int(absPaise % 100)

        let groupedRupees = formatIndianGrouping(rupees)
        let prefix = negative ? "-\(rupeeSymbol)" : rupeeSymbol
        let paiseSuffix: String
        if showPaiseIfNonZero && remPaise != 0 {
            paiseSuffix = String(format: ".%02d", remPaise)
        } else {
            paiseSuffix = ""
        }
        return "\(prefix)\(groupedRupees)\(paiseSuffix)"
    }

    public static func formatIndianGrouping(_ value: UInt64) -> String {
        let digits = String(value)
        if digits.count <= 3 { return digits }

        let chars = Array(digits)
        let splitIdx = chars.count - 3
        let lastThree = String(chars[splitIdx...])
        let remaining = Array(chars[..<splitIdx])

        var result = ""
        let firstGroupLen = remaining.count % 2 == 0 ? 2 : 1
        result.append(contentsOf: remaining[0..<firstGroupLen])
        var i = firstGroupLen
        while i < remaining.count {
            result.append(",")
            result.append(contentsOf: remaining[i..<(i + 2)])
            i += 2
        }
        result.append(",")
        result.append(lastThree)
        return result
    }

    public static func formatLiveIndianAmountInput(_ rawInput: String) -> String {
        if rawInput.isEmpty { return "\(rupeeSymbol)0" }
        let parts = rawInput.split(separator: ".", maxSplits: 1, omittingEmptySubsequences: false)
        let intPart = String(parts[0])
        let fracPart = parts.count > 1 ? "." + String(parts[1]) : ""
        let digitsOnly = intPart.filter { $0.isNumber }
        let groupedInt: String
        if digitsOnly.isEmpty {
            groupedInt = "0"
        } else if digitsOnly.count <= 3 {
            groupedInt = digitsOnly
        } else {
            let chars = Array(digitsOnly)
            let last3 = String(chars[(chars.count - 3)...])
            let rest = Array(chars[..<(chars.count - 3)])
            var out = ""
            var i = rest.count % 2
            if i > 0 {
                out.append(contentsOf: rest[0..<i])
                if i < rest.count { out.append(",") }
            }
            while i < rest.count {
                out.append(contentsOf: rest[i..<(i + 2)])
                i += 2
                if i < rest.count { out.append(",") }
            }
            out.append(",")
            out.append(last3)
            groupedInt = out
        }
        return "\(rupeeSymbol)\(groupedInt)\(fracPart)"
    }

    public static func parseRupeesStringToPaise(_ input: String) -> Int64? {
        let cleaned = input
            .replacingOccurrences(of: ",", with: "")
            .replacingOccurrences(of: rupeeSymbol, with: "")
            .replacingOccurrences(of: " ", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleaned.isEmpty else { return nil }
        let parts = cleaned.split(separator: ".", maxSplits: 1, omittingEmptySubsequences: false)
        let intDigits = String(parts[0]).filter(\.isNumber)
        guard let whole = Int64(intDigits.isEmpty ? "0" : intDigits), whole >= 0 else { return nil }
        var fracPaise: Int64 = 0
        if parts.count > 1 {
            let fracDigits = String(parts[1]).filter(\.isNumber).prefix(2)
            if !fracDigits.isEmpty {
                let padded = fracDigits.count == 1 ? "\(fracDigits)0" : String(fracDigits)
                guard let f = Int64(padded), f >= 0 else { return nil }
                fracPaise = f
            }
        }
        return whole * 100 + fracPaise
    }
}
