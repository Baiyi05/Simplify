package com.simplify.app

import com.simplify.app.data.ai.AiException
import com.simplify.app.data.ai.FakeAiApi
import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.demo.DemoSeed
import com.simplify.app.data.model.Category
import com.simplify.app.ui.screens.add.ImportPlanner
import com.simplify.app.ui.screens.add.Privacy
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportTest {
    /** What the phone sends after opening the PDF: transaction lines only. */
    private val text = "18/10/2026 Success Payment Grab 16.50 120.00"
    /** The whole demo account, earlier months included: only the 18 Oct Grab ride is a duplicate. */
    private val existing = DemoSeed.payments(DemoScenario.OnTrack)

    private fun plan() = runBlocking {
        ImportPlanner.plan(FakeAiApi(delayMs = 0).parseStatement(text, "TNG_STATEMENT_OCT.pdf"), existing, "TNG_STATEMENT_OCT.pdf")
    }

    @Test fun reviewMatchesTheDesign_12Payments_2ToCheck() {
        val p = plan()
        assertEquals(12, p.total)
        assertEquals(2, p.toCheck)
        assertEquals(listOf("DUITNOW QR 88213"), p.unclear.map { it.merchant })
        assertEquals(listOf("Grab"), p.duplicates.map { it.merchant })   // already auto-logged on 18 Oct
        assertEquals(10, p.sorted.size)
        assertEquals(listOf("7-Eleven Jalan SS15", "PLUS Toll", "Shopee"), p.sorted.take(3).map { it.merchant })
    }

    @Test fun importsElevenIntoFiveCategories_whenUnclearIsSortedAndDuplicateSkipped() {
        val p = plan()
        val payments = ImportPlanner.toPayments(p, mapOf(p.unclear.single().key to Category.Food), p.duplicates.map { it.key }.toSet())
        assertEquals(11, payments.size)
        assertEquals(5, payments.map { it.category }.distinct().size)
    }

    @Test fun unclearRowWithoutCategory_isNotImported() {
        val p = plan()
        val payments = ImportPlanner.toPayments(p, emptyMap(), emptySet())
        assertTrue(payments.none { it.merchant.startsWith("DUITNOW") })
        assertEquals(11, payments.size) // 10 sorted + the duplicate, because skip was turned off
    }

    @Test(expected = AiException::class)
    fun noTransactionText_cannotBeRead() {
        runBlocking { FakeAiApi(delayMs = 0).parseStatement("  ", "notes.pdf") }
    }

    @Test fun privacy_stripsPhoneNumbersAndWalletIds() {
        assertEquals("DUITNOW QR 88213", Privacy.cleanMerchant("DUITNOW QR 88213"))
        assertEquals("Transfer to Ali", Privacy.cleanMerchant("Transfer to Ali 012-345 6789"))
        assertEquals("Reload", Privacy.cleanMerchant("Reload 1234567890123"))
        assertEquals("Payment", Privacy.cleanMerchant("0123456789"))
    }
}
