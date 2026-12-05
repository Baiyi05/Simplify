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

    // --- Real TNG eWallet templates ---

    private fun parse(title: String, body: String) = Parser.parse(Parser.PACKAGE, title, body)

    private fun assertExpense(sen: Long, merchant: String, transfer: Boolean, title: String, body: String) {
        val r = parse(title, body)
        assertNotNull("$title / $body", r)
        assertEquals(sen, r!!.amountSen)
        assertEquals(merchant, r.merchant)
        assertEquals(transfer, r.transfer)
    }

    @Test fun duitNowPayment_isRecorded() =
        assertExpense(800, "ROIYARU SUSHI", false, "DuitNow Payment", "You have paid RM8.00 to ROIYARU SUSHI.")

    @Test fun paymentTo_deductedFromWallet_isRecorded_withoutTheReferenceNumber() {
        assertExpense(210, "VILLAGE GROCER", false, "Payment To: VILLAGE GROCER",
            "VILLAGE GROCER: RM2.10 has been deducted from your TNG eWallet. Merchant Reference No. abc00512345678")
        assertExpense(650, "7-ELEVEN MALAYSIA SDN BHD", false, "Payment To: 7-ELEVEN MALAYSIA SDN BHD",
            "7-ELEVEN MALAYSIA SDN BHD: RM6.50 has been deducted from your TNG eWallet. Merchant Reference No. 1234567890")
        assertExpense(123450, "VILLAGE GROCER", false, "Payment To: VILLAGE GROCER",
            "VILLAGE GROCER: RM1,234.50 has been deducted from your TNG eWallet. Merchant Reference No. abc00512345678")
        assertExpense(650, "VILLAGE GROCER", false, "Payment To: VILLAGE GROCER",
            "VILLAGE GROCER: RM 6.50 has been deducted from your TNG eWallet.")
    }

    @Test fun paymentTo_titleAndBodyMerchantDiffer_isNotRecorded() {
        assertNull(parse("Payment To: VILLAGE GROCER", "JAYA GROCER: RM2.10 has been deducted from your TNG eWallet. Merchant Reference No. abc00512345678"))
        // The deducted template without its "Payment To:" title is ambiguous.
        assertNull(parse("TNG eWallet", "VILLAGE GROCER: RM2.10 has been deducted from your TNG eWallet."))
    }

    @Test fun duitNowTransfer_isRecordedAsTransfer() =
        assertExpense(2942, "Test Recipient", true, "DuitNow Transfer is successful!", "You have successfully transferred RM 29.42 to Test Recipient.")

    @Test fun transferSuccessful_isRecordedAsTransfer() {
        assertExpense(1, "Test Friend", true, "Transfer Successful.", "RM 0.01 has been successfully transferred to Test Friend.")
        assertExpense(123450, "Test Friend", true, "Transfer Successful.", "RM1,234.50 has been successfully transferred to Test Friend.")
        assertExpense(650, "Test Friend", true, "Transfer Successful.", "RM6.50 has been transferred to Test Friend.")
    }

    @Test fun softHyphensAreIgnored() {
        assertExpense(210, "VILLAGE GROCER", false, "Payment To: VIL­LAGE GROCER",
            "VILLAGE GRO­CER: RM2.­10 has been de­ducted from your TNG eWallet.")
        assertExpense(1, "Test Friend", true, "Transfer Suc­cessful.", "RM 0.01 has been suc­cessfully trans­ferred to Test Friend.")
    }

    @Test fun moneyComingIn_isNeverRecorded() {
        val body = "Test Sender has transferred RM 300.01 to you. Tap here to check the transaction details."
        assertNull(parse("You've received money!", body))
        assertNull(parse("TNG eWallet", body))
        assertNull(parse("TNG eWallet", "RM 300.01 has been successfully transferred to you."))
        assertNull(parse("Transfer Successful.", "RM 300.01 has been transferred to you"))
    }

    @Test fun refundsCashbackCashInPointsAndPromotions_areNeverRecorded() {
        listOf(
            "Payment Refunded" to "Your payment of RM 7.13 has been refunded by the merchant TEST-SHOP. Transaction Reference TP0000000000000000000. For details, please check your Transaction History.",
            "You just got cashback!" to "You've received RM0.01 cashback for your transaction.",
            "You've got a RM0.01 cashback voucher!" to "Get RM0.01 cashback on your next transaction. Use it before 05 December 2026,23:59!",
            "Cash In Successful" to "You have successfully cashed in RM50.00 into your GO+ account.",
            "You've just earned 12 points!" to "You've received 12 points from your transaction! Use them now to redeem great rewards.",
            "7 points have been removed" to "When a transaction is canceled, the points you earned will be adjusted accordingly.",
            "刚充值完成？" to "Test User, 距离赢取 iPhone 18 Pro 仅差一步！立即购买 RM1 起的 …",
        ).forEach { (title, body) -> assertNull("$title / $body", parse(title, body)) }
    }

    @Test fun otherAppsCannotRecordTheseTemplates() {
        assertNull(Parser.parse("other.app", "Payment To: VILLAGE GROCER", "VILLAGE GROCER: RM2.10 has been deducted from your TNG eWallet."))
        assertNull(Parser.parse("other.app", "Transfer Successful.", "RM 0.01 has been successfully transferred to Test Friend."))
    }

    @Test fun merchantNeverKeepsReferenceNumbersOrPhoneNumbers() {
        assertEquals("Test Friend", parse("Transfer Successful.", "RM 5.00 has been successfully transferred to Test Friend 012-345 6789.")!!.merchant)
        assertEquals("SHOP", parse("DuitNow Payment", "You have paid RM8.00 to SHOP TP0000000000000000000.")!!.merchant)
        assertNull(parse("Transfer Successful.", "RM 5.00 has been successfully transferred to 0123456789."))
    }

    @Test fun paidFor_isRecorded() {
        assertExpense(1000, "Cleanpro Express Sdn Bhd", false, "Payment", "You have paid RM10.00 for Cleanpro Express Sdn Bhd.")
        assertExpense(123450, "Cleanpro Express Sdn Bhd", false, "Payment", "You have paid RM1,234.50 for Cleanpro Express Sdn Bhd.")
    }

    @Test fun transferredFor_isNotRead() =
        assertNull(parse("DuitNow Transfer is successful!", "You have successfully transferred RM 29.42 for Test Recipient."))

    @Test fun travelPass_isRecordedAsThePassInTransport() {
        assertExpense(5000, "My50 Pass", false, "Payment successful",
            "Travel Pass: You have paid RM 50.00 for your My50 Pass. View your updated pass details now.")
        assertEquals(com.simplify.app.data.model.Category.Transport, Parser.categoryFor("My50 Pass"))
        assertNull(Parser.categoryFor("Cleanpro Express Sdn Bhd"))
    }

    @Test fun tngCompanyName_isRecognisedWhateverThePunctuation() {
        val tng = parse("Payment", "You have paid RM50.00 for Touch 'n Go Sdn. Bhd.")!!
        assertEquals(5000L, tng.amountSen)
        assertTrue(Parser.isTngCompany(tng.merchant))
        listOf("Touch 'n Go Sdn. Bhd.", "TOUCH N GO SDN BHD", "Touch ’n Go", "touch-n-go sdn bhd").forEach { assertTrue(it, Parser.isTngCompany(it)) }
        listOf("My50 Pass", "Touch 'n Go Reload Kiosk", "VILLAGE GROCER").forEach { assertFalse(it, Parser.isTngCompany(it)) }
    }
}
