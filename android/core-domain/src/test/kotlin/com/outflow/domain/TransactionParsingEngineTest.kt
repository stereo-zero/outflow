package com.outflow.domain

import com.outflow.domain.model.MerchantRule
import com.outflow.domain.model.PaymentMethod
import com.outflow.domain.model.TransactionDirection
import com.outflow.domain.parser.CategoryClassifier
import com.outflow.domain.parser.MerchantNormalizer
import com.outflow.domain.parser.ParseResult
import com.outflow.domain.parser.RawNotificationInput
import com.outflow.domain.parser.RawSmsInput
import com.outflow.domain.parser.RejectionReason
import com.outflow.domain.parser.TransactionParsingEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TransactionParsingEngineTest {

    private fun locateFixture(name: String): File {
        val candidates = listOf(
            File("../../shared/test-fixtures/$name"),
            File("../shared/test-fixtures/$name"),
            File("shared/test-fixtures/$name")
        )
        return candidates.first { it.exists() }
    }

    @Test
    fun `parses all valid Indian bank SMS fixtures and separates balance from amount`() {
        val root = Json.parseToJsonElement(locateFixture("sms-fixtures.json").readText()).jsonObject
        val valid = root["validTransactions"]!!.jsonArray

        for (entry in valid) {
            val obj = entry.jsonObject
            val name = obj["name"]!!.jsonPrimitive.content
            val result = TransactionParsingEngine.parseSms(
                RawSmsInput(
                    sender = obj["sender"]!!.jsonPrimitive.content,
                    body = obj["body"]!!.jsonPrimitive.content,
                    receivedAtEpochMs = 1_765_800_000_000L
                )
            )
            assertTrue("$name should parse", result is ParseResult.Parsed)
            val parsed = (result as ParseResult.Parsed).transaction

            assertEquals("$name amount", obj["expectedAmountPaise"]!!.jsonPrimitive.long, parsed.amountPaise)
            assertEquals("$name direction", TransactionDirection.valueOf(obj["expectedDirection"]!!.jsonPrimitive.content), parsed.direction)
            assertEquals("$name merchant", obj["expectedMerchant"]!!.jsonPrimitive.content, parsed.normalizedMerchant)
            assertEquals("$name category", obj["expectedCategoryId"]!!.jsonPrimitive.content, parsed.categoryId)
            assertEquals("$name bank", obj["expectedBankName"]!!.jsonPrimitive.content, parsed.bankName)
            assertEquals("$name mask", obj["expectedMaskedAccount"]!!.jsonPrimitive.content, parsed.maskedAccountNumber)
            val expectedRef = obj["expectedReference"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content
            assertEquals("$name ref", expectedRef, parsed.referenceNumber)
            assertEquals("$name reportedBalance", obj["expectedReportedBalancePaise"]!!.jsonPrimitive.long, parsed.reportedBalancePaise)
            assertEquals("$name method", PaymentMethod.valueOf(obj["expectedPaymentMethod"]!!.jsonPrimitive.content), parsed.paymentMethod)
        }
    }

    @Test
    fun `rejects OTP login promo balance-only payment-request failed and pending SMS`() {
        val root = Json.parseToJsonElement(locateFixture("sms-fixtures.json").readText()).jsonObject
        val rejected = root["rejectedMessages"]!!.jsonArray

        for (entry in rejected) {
            val obj = entry.jsonObject
            val name = obj["name"]!!.jsonPrimitive.content
            val result = TransactionParsingEngine.parseSms(
                RawSmsInput(
                    sender = obj["sender"]!!.jsonPrimitive.content,
                    body = obj["body"]!!.jsonPrimitive.content,
                    receivedAtEpochMs = 1_765_800_000_000L
                )
            )
            assertTrue("$name should be rejected", result is ParseResult.Rejected)
            assertEquals(
                "$name reason",
                RejectionReason.valueOf(obj["expectedReason"]!!.jsonPrimitive.content),
                (result as ParseResult.Rejected).reason
            )
        }
    }

    @Test
    fun `parses valid UPI notifications and rejects invalid ones`() {
        val root = Json.parseToJsonElement(locateFixture("notification-fixtures.json").readText()).jsonObject

        for (entry in root["validNotifications"]!!.jsonArray) {
            val obj = entry.jsonObject
            val name = obj["name"]!!.jsonPrimitive.content
            val result = TransactionParsingEngine.parseNotification(
                RawNotificationInput(
                    packageName = obj["packageName"]!!.jsonPrimitive.content,
                    title = obj["title"]!!.jsonPrimitive.content,
                    text = obj["text"]!!.jsonPrimitive.content,
                    receivedAtEpochMs = 1_765_800_000_000L
                )
            )
            assertTrue("$name should parse", result is ParseResult.Parsed)
            val parsed = (result as ParseResult.Parsed).transaction
            assertEquals("$name amount", obj["expectedAmountPaise"]!!.jsonPrimitive.long, parsed.amountPaise)
            assertEquals("$name direction", TransactionDirection.valueOf(obj["expectedDirection"]!!.jsonPrimitive.content), parsed.direction)
            assertEquals("$name merchant", obj["expectedMerchant"]!!.jsonPrimitive.content, parsed.normalizedMerchant)
            assertEquals("$name category", obj["expectedCategoryId"]!!.jsonPrimitive.content, parsed.categoryId)
            assertEquals("$name ref", obj["expectedReference"]!!.jsonPrimitive.content, parsed.referenceNumber)
        }

        for (entry in root["rejectedNotifications"]!!.jsonArray) {
            val obj = entry.jsonObject
            val name = obj["name"]!!.jsonPrimitive.content
            val result = TransactionParsingEngine.parseNotification(
                RawNotificationInput(
                    packageName = obj["packageName"]!!.jsonPrimitive.content,
                    title = obj["title"]!!.jsonPrimitive.content,
                    text = obj["text"]!!.jsonPrimitive.content,
                    receivedAtEpochMs = 1_765_800_000_000L
                )
            )
            assertTrue("$name should be rejected", result is ParseResult.Rejected)
            assertEquals(
                "$name reason",
                RejectionReason.valueOf(obj["expectedReason"]!!.jsonPrimitive.content),
                (result as ParseResult.Rejected).reason
            )
        }
    }

    @Test
    fun `merchant normalizer and category classifier respect priority order`() {
        assertEquals("Swiggy", MerchantNormalizer.normalize("SWIGGY*ORDER"))
        assertEquals("Zomato", MerchantNormalizer.normalize("ZOMATO LTD"))
        assertEquals("Uber", MerchantNormalizer.normalize("UBER INDIA"))
        assertEquals("Amazon Pay", MerchantNormalizer.normalize("AMAZON PAY"))
        assertEquals("Blue Tokai", MerchantNormalizer.normalize("BLUE TOKAI"))

        // User rule overrides built-in map
        val customRule = MerchantRule(
            id = "r1",
            merchantPattern = "BLUE TOKAI",
            normalizedMerchant = "Office Coffee",
            categoryId = "cat_entertainment",
            priority = 200
        )
        assertEquals("Office Coffee", MerchantNormalizer.normalize("BLUE TOKAI", listOf(customRule)))
        assertEquals(
            "cat_entertainment",
            CategoryClassifier.classify("BLUE TOKAI", "Office Coffee", userRules = listOf(customRule))
        )

        // Exact map
        assertEquals("cat_food", CategoryClassifier.classify("SWIGGY*ORDER", "Swiggy"))
        // Keyword match
        assertEquals("cat_healthcare", CategoryClassifier.classify("CITY MEDPLUS PHARMACY", "City Medplus Pharmacy"))
        // Fallback
        assertEquals("cat_others", CategoryClassifier.classify("RAMESH ENTERPRISES", "Ramesh Enterprises"))
    }
}
