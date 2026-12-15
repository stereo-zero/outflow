import XCTest
@testable import OutflowCore

final class OutflowCoreTests: XCTestCase {

    struct FixedClock: ClockProvider {
        let day: LocalDay
        let millis: Int64
        func nowMillis() -> Int64 { millis }
        func today() -> LocalDay { day }
        func timeZone() -> TimeZone { TimeZone(secondsFromGMT: 0)! }
    }

    func testCurrencyFormattingVectors() {
        let cases: [(Int64, String)] = [
            (0, "₹0"),
            (45_000, "₹450"),
            (45_050, "₹450.50"),
            (321_000, "₹3,210"),
            (4_268_000, "₹42,680"),
            (14_832_000, "₹1,48,320"),
            (125_000_000, "₹12,50,000"),
            (-54_000, "-₹540")
        ]
        for (paise, expected) in cases {
            XCTAssertEqual(IndianRupeeFormatter.formatPaise(paise), expected)
        }
        XCTAssertEqual(IndianRupeeFormatter.formatPaise(45_000, masked: true), "₹ ••••••")
    }

    func testSafeToSpendVectors() {
        let calc = SafeToSpendCalculator()

        // 1. Mid-month Dec 17, 2026
        let r1 = calc.calculate(monthlyBudgetPaise: 3_000_000, eligibleExpensesPaise: 1_800_000, asOfDate: LocalDay(year: 2026, month: 12, day: 17))
        XCTAssertEqual(r1.remainingBudgetPaise, 1_200_000)
        XCTAssertEqual(r1.remainingDays, 15)
        XCTAssertEqual(r1.dailyAllowancePaise, 80_000)
        XCTAssertEqual(r1.overspentPaise, 0)

        // 2. Leap year Feb 28, 2028 (2 days left)
        let r2 = calc.calculate(monthlyBudgetPaise: 1_000_000, eligibleExpensesPaise: 799_999, asOfDate: LocalDay(year: 2028, month: 2, day: 28))
        XCTAssertEqual(r2.remainingDays, 2)
        XCTAssertEqual(r2.dailyAllowancePaise, 100_000)

        // 3. Over budget
        let r3 = calc.calculate(monthlyBudgetPaise: 3_000_000, eligibleExpensesPaise: 3_450_000, asOfDate: LocalDay(year: 2026, month: 12, day: 20))
        XCTAssertEqual(r3.dailyAllowancePaise, 0)
        XCTAssertEqual(r3.overspentPaise, 450_000)

        // 4. 1-to-1 today deduction down to ₹0
        let r4 = calc.calculate(monthlyBudgetPaise: 3_000_000, eligibleExpensesPaise: 1_880_000, asOfDate: LocalDay(year: 2026, month: 12, day: 17), spentTodayPaise: 80_000)
        XCTAssertEqual(r4.todayBudgetPaise, 80_000)
        XCTAssertEqual(r4.remainingTodayPaise, 0)
        XCTAssertEqual(r4.overspentTodayPaise, 0)
    }

    func testGrossExpenseAndIncomeIndependence() {
        let now: Int64 = 1_765_800_000_000
        let txs = [
            OutflowTransaction(amountPaise: 50_000, direction: .expense, merchantName: "Swiggy", normalizedMerchant: "Swiggy", categoryId: "cat_food", accountId: "acc_1", occurredAtEpochMs: now),
            OutflowTransaction(amountPaise: 200_000, direction: .income, merchantName: "Salary", normalizedMerchant: "Salary", categoryId: "cat_salary", accountId: "acc_1", occurredAtEpochMs: now)
        ]
        XCTAssertEqual(AnalyticsCalculator.netExpensesPaise(txs), 50_000)
        XCTAssertEqual(AnalyticsCalculator.totalIncomePaise(txs), 200_000)
    }

    func testMerchantNormalizerAndClassifier() {
        XCTAssertEqual(MerchantNormalizer.normalize("SWIGGY*ORDER12345@okaxis"), "Swiggy")
        XCTAssertEqual(CategoryClassifier.classify(rawMerchant: "SWIGGY", normalizedMerchant: "Swiggy"), "cat_food")
        XCTAssertEqual(MerchantNormalizer.normalize("BLINKIT PVT LTD"), "Blinkit")
        XCTAssertEqual(CategoryClassifier.classify(rawMerchant: "BLINKIT", normalizedMerchant: "Blinkit"), "cat_groceries")
    }

    func testCsvFormulaNeutralizationAndReceiptOcr() {
        XCTAssertEqual(CsvAndReceiptEngine.escapeCsvCell("=SUM(A1:A2)"), "'=SUM(A1:A2)")
        XCTAssertEqual(CsvAndReceiptEngine.escapeCsvCell("  =CMD|' /C calc'!A0"), "'  =CMD|' /C calc'!A0")
        XCTAssertEqual(CsvAndReceiptEngine.escapeCsvCell("+1234"), "'+1234")
        XCTAssertEqual(CsvAndReceiptEngine.escapeCsvCell("Blue, Tokai"), "\"Blue, Tokai\"")

        let draft = CsvAndReceiptEngine.parseReceiptOcrText(["Paid to Swiggy", "₹450.50", "UPI Ref 412345678901"])
        XCTAssertNotNil(draft)
        XCTAssertEqual(draft?.amountPaise, 45_050)
        XCTAssertEqual(draft?.normalizedMerchant, "Swiggy")
        XCTAssertEqual(draft?.categoryId, "cat_food")
        XCTAssertEqual(draft?.referenceNumber, "412345678901")
    }
}
