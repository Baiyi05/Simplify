package com.simplify.app

import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.fake.FakeSummaryData
import com.simplify.app.data.model.Category
import com.simplify.app.ui.screens.summary.CalloutUi
import com.simplify.app.ui.screens.summary.StatKind
import com.simplify.app.ui.screens.summary.SummaryStateFactory
import com.simplify.app.ui.screens.summary.SummaryUiState
import com.simplify.app.ui.theme.BudgetLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The fake Summary states must show exactly the design's numbers. */
class SummaryStateTest {
    private fun content(s: DemoScenario) =
        SummaryStateFactory.build(s, FakeSummaryData.currentMonth) as SummaryUiState.Content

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
        assertEquals(CalloutUi.Note("Toll is 2× your usual this week."), c.callout)
        assertEquals("RM 309.40", c.lastWeekAmount)
    }

    @Test fun near_matchesDesign() {
        val c = content(DemoScenario.NearLimit)
        assertEquals("1,104.00", c.amount)
        assertEquals(92, c.status.percent)
        assertEquals(BudgetLevel.NearLimit, c.status.level)
        assertEquals("96.00", c.stats[0].value)
        assertEquals(listOf(98, 98, 100, 99, 98), c.rows.take(5).map { it.status.percent })
        assertEquals(CalloutUi.Near(percent = 92, daysLeft = 6, perDayRm = "16"), c.callout)
    }

    @Test fun over_matchesDesign() {
        val c = content(DemoScenario.Over)
        assertEquals("1,268.40", c.amount)
        assertEquals(BudgetLevel.Over, c.status.level)
        assertEquals(StatKind.Over, c.stats[0].kind)
        assertEquals("68.40", c.stats[0].value)
        val overBy = c.rows.associate { it.category to it.overByRm }
        assertEquals("36", overBy[Category.Transport])
        assertEquals("90", overBy[Category.Toll])
        assertEquals(null, overBy[Category.Shopping]) // exactly at the limit: LIMIT REACHED, not over
        assertEquals(CalloutUi.Over("68.40", 6, "Grab and toll went up the most."), c.callout)
    }

    @Test fun firstRun_isEmpty() {
        assertTrue(SummaryStateFactory.build(DemoScenario.FirstRun, FakeSummaryData.currentMonth) is SummaryUiState.FirstRun)
    }

    @Test fun october_isCalm() {
        val c = SummaryStateFactory.build(DemoScenario.OnTrack, FakeSummaryData.currentMonth.minusMonths(1)) as SummaryUiState.Content
        assertEquals(60, c.status.percent)
        assertEquals(BudgetLevel.OnTrack, c.status.level)
        assertTrue(c.rows.all { it.status.percent <= 80 && it.status.level != BudgetLevel.Over })
    }

    @Test fun september_isInBetween() {
        val c = SummaryStateFactory.build(DemoScenario.OnTrack, FakeSummaryData.currentMonth.minusMonths(2)) as SummaryUiState.Content
        assertEquals(84, c.status.percent)
        assertEquals(BudgetLevel.NearLimit, c.status.level)
    }

    @Test fun pastMonth_hasNoCalloutAndShowsPayments() {
        val c = SummaryStateFactory.build(DemoScenario.OnTrack, FakeSummaryData.currentMonth.minusMonths(1)) as SummaryUiState.Content
        assertEquals("October 2026", c.monthTitle)
        assertEquals(null, c.callout)
        assertEquals(StatKind.Payments, c.stats[2].kind)
    }
}
