package com.simplify.app

import com.simplify.app.data.autolog.TngNotificationParser as Parser
import org.junit.Assert.*
import org.junit.Test

class TngNotificationParserTest {
    @Test fun providedDuitNowTemplateExtractsOutgoingTransferWithoutAssumingFood() {
        val result = Parser.parse(Parser.PACKAGE, "DuitNow Transfer is successful!", "You have successfully transferred RM\n29.42 to Test Recipient.")!!
        assertEquals(2942L, result.amountSen)
        assertEquals("Test Recipient", result.merchant)
        assertTrue(result.transfer)
    }
    @Test fun purchasesAndBalancesUseOnlyThePaidAmount() {
        val result = Parser.parse(Parser.PACKAGE, "Payment successful", "You have paid RM 12.50 to Cafe. Balance RM 120.00")!!
        assertEquals(1250L, result.amountSen)
        assertEquals("Cafe", result.merchant)
        assertFalse(result.transfer)
        assertEquals(100050L, Parser.parse(Parser.PACKAGE, "Payment successful", "Payment of RM1,000.50 to Merchant was successful.")!!.amountSen)
    }
    @Test fun creditsFailuresPromotionsAndUnknownTemplatesAreNeverRecorded() {
        listOf("You received RM29.42 from Person", "You have paid RM12.50 to Cafe. Payment failed", "Top up successful RM20.00",
            "Pending: You have transferred RM10.00 to Person", "You have received cashback RM1.00", "Payment successful", "Your OTP is 123456")
            .forEach { assertNull(it, Parser.parse(Parser.PACKAGE, "TNG", it)) }
    }
    @Test fun foreignAppsAndGroupedSummariesCannotCreatePayments() {
        val body = "You paid RM12.50 to Cafe."
        assertNull(Parser.parse("com.simplify.app", "Payment successful", body))
        assertNull(Parser.parse("other.app", "TNG eWallet", body))
        assertNull(Parser.parse(Parser.PACKAGE, "Payment successful", body, true))
    }
    @Test fun invalidAmountsAndPayeeIdentifiersAreRejectedOrRemoved() {
        listOf("0.00", "-1.00", "1,2.00", "12.345", "1000000.00").forEach {
            assertNull(it, Parser.parse(Parser.PACKAGE, "Payment successful", "You paid RM$it to Cafe."))
        }
        assertNull(Parser.parse(Parser.PACKAGE, "Transfer successful", "You transferred RM10.00 to 0123456789."))
        assertEquals("Cafe", Parser.parse(Parser.PACKAGE, "Payment successful", "You paid RM10.00 to Cafe 0123456789.")!!.merchant)
    }
    @Test fun redeliveryHasSameFingerprintButSeparateTimedPaymentsRemainSeparate() {
        val expense = Parser.parse(Parser.PACKAGE, "Payment successful", "You paid RM12.50 to Cafe.")!!
        assertEquals(Parser.fingerprint("key", 1000, expense), Parser.fingerprint("key", 1000, expense))
        assertNotEquals(Parser.fingerprint("key", 1000, expense), Parser.fingerprint("key", 2000, expense))
    }
}
