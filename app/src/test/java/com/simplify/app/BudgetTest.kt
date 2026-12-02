package com.simplify.app

import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.fake.Budget
import com.simplify.app.data.fake.FakePayments
import com.simplify.app.data.fake.FakeSummaryData
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.ui.screens.budget.BudgetMath
import com.simplify.app.ui.screens.summary.SummaryStateFactory
import com.simplify.app.ui.screens.summary.SummaryUiState
import com.simplify.app.ui.theme.BudgetLevel
import com.simplify.app.util.PaymentsCsv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class BudgetTest {
    private val payments = FakePayments.november + FakePayments.earlier
    private val rows = BudgetMath.rows(Budget.DEMO, payments, FakeSummaryData.currentMonth)
    private fun row(c: Category) = rows.first { it.category == c }

    @Test fun rows_followTheOneBudgetRule() {
        assertEquals(31_240L, row(Category.Food).spentSen)
        assertEquals(BudgetLevel.OnTrack, row(Category.Food).status!!.level)        // 78%
        assertEquals(BudgetLevel.NearLimit, row(Category.Transport).status!!.level)  // 92% USED
        assertEquals(92, row(Category.Transport).status!!.percent)
        assertEquals(BudgetLevel.LimitReached, row(Category.Shopping).status!!.level) // exactly 150 / 150
        assertEquals(BudgetLevel.NearLimit, row(Category.Toll).status!!.level)       // 96.20 / 120 = 80%
    }

    @Test fun addToOther_assignsWhatIsLeft() {
        val b = Budget.DEMO
        assertEquals(18_000L, b.unassignedSen)                       // RM 180 not assigned yet
        val after = b.copy(limits = b.limits + (Category.Other to BudgetMath.otherAfterAdding(b)))
        assertEquals(0L, after.unassignedSen)
        // Over the monthly budget: nothing is added
        val over = b.copy(monthlySen = 90_000)
        assertEquals(0L, BudgetMath.otherAfterAdding(over))
    }

    @Test fun summary_followsTheBudgetScreen() {
        val b = Budget.DEMO.copy(monthlySen = 150_000, limits = Budget.DEMO.limits + (Category.Food to 30_000L))
        val s = FakeSummaryData.summary(DemoScenario.OnTrack, FakeSummaryData.currentMonth, b)!!
        assertEquals(150_000L, s.budgetSen)
        assertEquals(30_000L, s.categories.first { it.category == Category.Food }.limitSen)
        // Other demo states keep their own numbers
        val near = FakeSummaryData.summary(DemoScenario.NearLimit, FakeSummaryData.currentMonth, b)!!
        assertEquals(FakeSummaryData.summary(DemoScenario.NearLimit, FakeSummaryData.currentMonth)!!.budgetSen, near.budgetSen)
    }

    @Test fun newAccount_hasNoBudget_untilSaved() {
        val empty = Budget.EMPTY
        assertEquals(null, empty.unassignedSen)
        assertTrue(BudgetMath.rows(empty, emptyList(), FakeSummaryData.currentMonth).all { it.limitSen == null && it.status == null })
        // First-run Summary: NOT SET, then the saved amount
        val month = FakeSummaryData.currentMonth
        val notSet = SummaryStateFactory.build(DemoScenario.FirstRun, month, empty) as SummaryUiState.FirstRun
        assertEquals(null, notSet.budget)
        val saved = empty.copy(monthlySen = BudgetMath.parseRm("1200"))
        assertEquals("RM 1,200", (SummaryStateFactory.build(DemoScenario.FirstRun, month, saved) as SummaryUiState.FirstRun).budget)
        assertEquals(null, BudgetMath.parseRm(""))
    }

    @Test fun csv_hasOnlyKeptFields_andIsSpreadsheetSafe() {
        val p = Payment(1, "=HYPERLINK(\"x\")", 1_250, Category.Food, LocalDateTime.of(2026, 11, 3, 8, 5), note = "a, b")
        val csv = PaymentsCsv.build(listOf(p)).lines()
        assertEquals("date,merchant,amount_rm,category,note", csv[0])
        assertEquals("2026-11-03 08:05,\"'=HYPERLINK(\"\"x\"\")\",12.50,Food,\"a, b\"", csv[1])
        assertTrue(PaymentsCsv.build(payments).lines().size == payments.size + 2) // header + rows + trailing ""
    }
}
