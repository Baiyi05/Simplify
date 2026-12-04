package com.simplify.app

import com.simplify.app.data.demo.DemoPayments
import com.simplify.app.data.demo.DemoSeed
import com.simplify.app.data.model.Budget
import com.simplify.app.data.model.BudgetBook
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
    private val payments = DemoPayments.november + DemoPayments.earlier
    private val rows = BudgetMath.rows(Budget.DEMO, payments, DemoSeed.NOVEMBER)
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

    @Test fun budgetsCarryForward_monthByMonth() {
        val oct = Budget.DEMO.copy(monthlySen = 100_000)
        val book = BudgetBook(mapOf(DemoSeed.OCTOBER to oct, DemoSeed.NOVEMBER to Budget.DEMO))
        assertEquals(Budget.DEMO, book.forMonth(DemoSeed.NOVEMBER.plusMonths(1))) // December: November's budget
        assertEquals(oct, book.forMonth(DemoSeed.SEPTEMBER))                    // before the first: the first
        assertEquals(Budget.EMPTY, BudgetBook().forMonth(DemoSeed.NOVEMBER))
    }

    @Test fun newAccount_hasNoBudget_untilSaved() {
        val empty = Budget.EMPTY
        assertEquals(null, empty.unassignedSen)
        assertTrue(BudgetMath.rows(empty, emptyList(), DemoSeed.NOVEMBER).all { it.limitSen == null && it.status == null })
        // First-run Summary: NOT SET, then the saved amount
        val notSet = SummaryStateFactory.build(emptyList(), BudgetBook(), DemoSeed.NOVEMBER, DemoSeed.TODAY) as SummaryUiState.FirstRun
        assertEquals(null, notSet.budget)
        val saved = BudgetBook(mapOf(DemoSeed.NOVEMBER to empty.copy(monthlySen = BudgetMath.parseRm("1200"))))
        assertEquals("RM 1,200", (SummaryStateFactory.build(emptyList(), saved, DemoSeed.NOVEMBER, DemoSeed.TODAY) as SummaryUiState.FirstRun).budget)
        assertEquals(null, BudgetMath.parseRm(""))
    }

    @Test fun csv_hasOnlyKeptFields_andIsSpreadsheetSafe() {
        val p = Payment(1, "=HYPERLINK(\"x\")", 1_250, Category.Food, LocalDateTime.of(2026, 11, 3, 8, 5), note = "a, b")
        val csv = PaymentsCsv.build(listOf(p)).lines()
        assertEquals("date,merchant,amount_rm,category,note,type,category_id,split_group", csv[0])
        assertEquals("2026-11-03 08:05,\"'=HYPERLINK(\"\"x\"\")\",12.50,Food,\"a, b\",Expense,Food,", csv[1])
        assertTrue(PaymentsCsv.build(payments).lines().size == payments.size + 2) // header + rows + trailing ""
    }
}
