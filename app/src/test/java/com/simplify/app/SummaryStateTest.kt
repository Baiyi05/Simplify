package com.simplify.app

import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.demo.DemoSeed
import com.simplify.app.data.model.BudgetBook
import com.simplify.app.data.model.Category
import com.simplify.app.ui.screens.summary.CalloutUi
import com.simplify.app.ui.screens.summary.StatKind
import com.simplify.app.ui.screens.summary.SummaryStateFactory
import com.simplify.app.ui.screens.summary.SummaryUiState
import com.simplify.app.ui.theme.BudgetLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/** Summary is worked out from the demo account's payments and budgets; it must match the design's boards. */
class SummaryStateTest {
    private fun state(s: DemoScenario, month: YearMonth = DemoSeed.NOVEMBER) =
        SummaryStateFactory.build(DemoSeed.payments(s), BudgetBook(DemoSeed.budgets(s)), month, DemoSeed.TODAY)

    private fun content(s: DemoScenario, month: YearMonth = DemoSeed.NOVEMBER) = state(s, month) as SummaryUiState.Content

    @Test fun onTrack_matchesDesign() {
        val c = content(DemoScenario.OnTrack)
        assertEquals("842.60", c.amount)
        assertEquals(BudgetLevel.OnTrack, c.status.level)
        assertEquals(listOf("357.40", "1,200", "6"), c.stats.map { it.value })
        assertEquals("NOV 2026", c.headerMonth)
        assertEquals(24, c.day)
        assertEquals(30, c.daysInMonth)
        assertEquals(
            listOf(Category.Food, Category.Transport, Category.Shopping, Category.Bills, Category.Toll),
            c.rows.map { it.category },
        )
        assertEquals(listOf(78 to BudgetLevel.OnTrack, 92 to BudgetLevel.NearLimit, 100 to BudgetLevel.LimitReached,
            67 to BudgetLevel.OnTrack, 80 to BudgetLevel.NearLimit), c.rows.map { it.status.percent to it.status.level })
        // No category is 1.5× its usual in the demo data, so the note is this week's biggest payment.
        assertEquals(CalloutUi.Note("Biggest payment this week: Unifi, RM 100.00."), c.callout)
        assertEquals("16–22 NOV", c.lastWeekRange)
        assertEquals("RM 309.40", c.lastWeekAmount)
        assertEquals(listOf("November 2026", "October 2026", "September 2026"), c.months.map { it.label })
    }

    @Test fun near_matchesDesign_58Payments() {
        assertEquals(58, DemoSeed.payments(DemoScenario.NearLimit).count { YearMonth.from(it.time) == DemoSeed.NOVEMBER })
        val c = content(DemoScenario.NearLimit)
        assertEquals("1,104.00", c.amount)
        assertEquals(92, c.status.percent)
        assertEquals(BudgetLevel.NearLimit, c.status.level)
        assertEquals("96.00", c.stats[0].value)
        assertEquals(listOf(98, 98, 100, 100, 98), c.rows.take(5).map { it.status.percent })
        assertEquals(CalloutUi.Near(percent = 92, daysLeft = 6, perDayRm = "16"), c.callout)
    }

    @Test fun over_matchesDesign_64Payments() {
        assertEquals(64, DemoSeed.payments(DemoScenario.Over).count { YearMonth.from(it.time) == DemoSeed.NOVEMBER })
        val c = content(DemoScenario.Over)
        assertEquals("1,268.40", c.amount)
        assertEquals(BudgetLevel.Over, c.status.level)
        assertEquals(StatKind.Over, c.stats[0].kind)
        assertEquals("68.40", c.stats[0].value)
        val overBy = c.rows.associate { it.category to it.overByRm }
        assertEquals("36", overBy[Category.Transport])
        assertEquals("90", overBy[Category.Toll])
        assertEquals(null, overBy[Category.Shopping]) // exactly at the limit: LIMIT REACHED, not over
        assertEquals(CalloutUi.Over("68.40", 6, "Toll and food went up the most."), c.callout) // against October
    }

    @Test fun firstRun_isEmpty() {
        val s = state(DemoScenario.FirstRun) as SummaryUiState.FirstRun
        assertEquals(null, s.budget)
        assertEquals("0.00", s.amount)
    }

    @Test fun october_isCalm() {
        val c = content(DemoScenario.OnTrack, DemoSeed.OCTOBER)
        assertEquals("720.00", c.amount)
        assertEquals(60, c.status.percent)
        assertEquals(BudgetLevel.OnTrack, c.status.level)
        assertTrue(c.rows.all { it.status.percent <= 80 && it.status.level != BudgetLevel.Over })
        assertEquals("38", c.stats[2].value) // payments
    }

    @Test fun september_isInBetween() {
        val c = content(DemoScenario.OnTrack, DemoSeed.SEPTEMBER)
        assertEquals("1,008.00", c.amount)
        assertEquals(84, c.status.percent)
        assertEquals(BudgetLevel.NearLimit, c.status.level)
        assertEquals("49", c.stats[2].value)
    }

    @Test fun pastMonth_hasNoCalloutAndShowsPayments() {
        val c = content(DemoScenario.OnTrack, DemoSeed.OCTOBER)
        assertEquals("October 2026", c.monthTitle)
        assertEquals(null, c.callout)
        assertEquals(StatKind.Payments, c.stats[2].kind)
    }

    @Test fun paymentsWithoutABudget_showTheirTotal_andNotSet() {
        val s = SummaryStateFactory.build(DemoSeed.payments(DemoScenario.OnTrack), BudgetBook(), DemoSeed.NOVEMBER, DemoSeed.TODAY) as SummaryUiState.FirstRun
        assertEquals("842.60", s.amount)
        assertEquals(null, s.budget)
        assertEquals(46, s.paymentCount)
        assertEquals(46, s.payments.size)
    }

    @Test fun previousMonthWithoutBudgetUsesSelectedMonthForEveryValue() {
        val s = SummaryStateFactory.build(DemoSeed.payments(DemoScenario.OnTrack), BudgetBook(), DemoSeed.OCTOBER, DemoSeed.TODAY)
        assertEquals("OCT 2026", s.headerMonth)
        assertEquals("October 2026", s.monthTitle)
        assertEquals("October", s.monthName)
        assertEquals("720.00", (s as SummaryUiState.FirstRun).amount)
        assertEquals(38, s.paymentCount)
        assertTrue(s.payments.all { YearMonth.from(it.time) == DemoSeed.OCTOBER })
        assertTrue(s.months.any { it.month == DemoSeed.NOVEMBER })
    }

    @Test fun emptyHistoricalMonthDoesNotReuseCurrentTotalOrCount() {
        val past = DemoSeed.SEPTEMBER.minusMonths(1)
        val s = SummaryStateFactory.build(DemoSeed.payments(DemoScenario.OnTrack), BudgetBook(), past, DemoSeed.TODAY) as SummaryUiState.FirstRun
        assertEquals("August 2026", s.monthTitle)
        assertEquals("0.00", s.amount)
        assertEquals(0, s.paymentCount)
        assertTrue(s.hasOtherPayments)
        assertTrue(s.months.any { it.month == past })
    }
}
