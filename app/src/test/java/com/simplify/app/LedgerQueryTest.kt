package com.simplify.app

import com.simplify.app.data.ai.*
import com.simplify.app.data.db.PaymentTemplateEntity
import com.simplify.app.data.model.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LedgerQueryTest {
    private val today = LocalDate.parse("2026-11-24")
    private val catalogue = Category.entries.map { CategoryOptionDto(it.name, it.name) }
    private fun pay(id: Long, date: String, sen: Long, shop: String = "Cafe") =
        Payment(id, shop, sen, Category.Food, LocalDate.parse(date).atTime(12, 0))
    private val month = QueryScope("2026-11-01", today.toString(), category = "Food")
    private fun ledger(p: List<Payment>) = LedgerQuery(today, p, BudgetBook(), emptyList(), catalogue)

    @Test fun compareBothMonthsAndSelectWeekendRowsAfterRestoringHistory() {
        val q = ledger(listOf(pay(1, "2026-10-03", 12000), pay(2, "2026-10-05", 23000),
            pay(3, "2026-11-07", 16500), pay(4, "2026-11-09", 25500)))
        val first = q.run("吃饭", month, null).local
        assertEquals("RM 420.00", first.highlight)
        val stored = LocalAiCodec.answer(LocalAiCodec.encode(first))!!.context!!
        val last = stored.scope.copy(start = "2026-10-01", end = "2026-10-31", compareStart = month.start, compareEnd = month.end)
        val second = q.run("上个月呢", last, stored).local
        assertEquals(listOf(350.0, 420.0), second.table.map { it.value })
        val third = q.run("只算周末", last.copy(days = "weekend"), second.context).local
        assertEquals(listOf(120.0, 165.0), third.table.map { it.value })
        assertEquals(listOf(1L,3L), third.context!!.ids)
        assertEquals(2, q.run("这些", month.copy(start = "2026-10-01", selectedOnly = true), third.context).local.based_on)
    }

    @Test fun historyIsNotLimitedToRecentSampleAndSpendingExcludesTransfers() {
        val p = (1..501).map { pay(it.toLong(), "2026-11-07", 100) } +
            pay(502, "2026-09-01", 2300, "GrabCar") + pay(503, "2026-10-01", 2000, "Grab").copy(kind = PaymentKind.Transfer)
        val q = ledger(p)
        assertEquals(501, q.run("food", month, null).local.based_on)
        val grab = q.run("Grab", month.copy(start = "2026-09-01", merchant = "grab"), null)
        assertEquals("RM 23.00", grab.local.highlight)
        assertTrue(grab.request.recent.isEmpty())
        assertEquals(23.0, q.run("months", month.copy(start = "2026-09-01", metric = "months"), null).local.table.first().value, 0.0)
        assertEquals("Cafe × 501", q.run("visits", month.copy(metric = "visits"), null).local.table.single().label)
    }

    @Test fun savingsSeparatesBudgetFromNetAndOpenBills() {
        val p = pay(1, "2026-11-07", 60000)
        val bill = PaymentTemplateEntity("1", "Rent", "Rent", 16000, Category.Bills, "Expense", "", 1, "2026-11-26", 26)
        val q = LedgerQuery(today, listOf(p), BudgetBook(mapOf(java.time.YearMonth.from(today) to Budget(100000, emptyMap()))),
            listOf(bill, bill.copy(paused = true)), catalogue)
        val result = q.run("saving", month.copy(category = null, metric = "saving"), null).local
        assertTrue(result.answer.contains("No income"))
        assertTrue(result.answer.contains("RM 240.00"))
        val net = ledger(listOf(p, p.copy(id = 2, amountSen = 70000, kind = PaymentKind.Income)))
        assertEquals("RM 100.00", net.run("net", month.copy(metric = "net"), null).local.highlight)
    }

    @Test fun detectiveMatchesEvidenceAndIgnoresTransfersAndFutureDates() {
        val base = (1..5).map { pay(it.toLong(), "2026-11-15", 1000) }
        val rows = base + pay(6, "2026-11-22", 9000) + pay(7, "2026-11-22", 50000).copy(kind = PaymentKind.Transfer) +
            pay(8, "2026-11-25", 35000)
        val finding = com.simplify.app.ui.screens.summary.detectSpending(rows, today, BudgetBook(), catalogue)!!
        assertEquals(6, finding.evidence.size)
        assertEquals(90.0, finding.report.unusual.single().amount, 0.0)
        assertEquals(40.0, finding.report.merchants.single().delta, 0.0)
        assertEquals(1, finding.report.payments)
        assertEquals(5, finding.report.previousPayments)
    }

    @Test fun weekUsesPreviousPeriodAndCountsSplitOnce() {
        val day = pay(1, "2026-11-16", 5000)
        val result = comparedWeek(day.time.toLocalDate(), listOf(day.copy(splitGroup = "s"),
            day.copy(id = 2, splitGroup = "s", amountSen = 7000), pay(3, "2026-11-10", 8000)), BudgetBook(), catalogue).comparison!!
        assertEquals(1, result.payments)
        assertEquals(40.0, result.categories.single().delta, 0.0)
        assertEquals(120.0, result.largest.single().amount, 0.0)
        assertEquals(200.0, result.monthSpent, 0.0)
    }
}
