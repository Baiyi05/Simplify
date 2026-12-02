package com.simplify.app

import com.simplify.app.ui.theme.BudgetLevel
import com.simplify.app.ui.theme.budgetStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class BudgetStatusTest {
    private val limit = 120_000L // RM 1,200 in sen

    private fun check(spent: Long, level: BudgetLevel, percent: Int) {
        val s = budgetStatus(spent, limit)
        assertEquals("level for $spent", level, s.level)
        assertEquals("percent for $spent", percent, s.percent)
    }

    @Test fun underEighty_isOnTrack() = check(95_999, BudgetLevel.OnTrack, 79)
    @Test fun exactlyEighty_isNearLimit() = check(96_000, BudgetLevel.NearLimit, 80)
    @Test fun ninetyNinePointNine_isNearLimit_andShows99() = check(119_880, BudgetLevel.NearLimit, 99)
    @Test fun oneSenUnder_isNearLimit() = check(119_999, BudgetLevel.NearLimit, 99)
    @Test fun exactlyHundred_isLimitReached() = check(120_000, BudgetLevel.LimitReached, 100)
    @Test fun oneSenOver_isOver_andNeverShows100() = check(120_001, BudgetLevel.Over, 101)
    @Test fun wellOver_isOver() = check(141_600, BudgetLevel.Over, 118)

    @Test fun roundsLikeTheDesign() =
        assertEquals(99, budgetStatus(14_800, 15_000).percent) // RM 148 of 150 = 98.7 % → 99 %
    @Test fun nearLimitNeverShows100() =
        assertEquals(99, budgetStatus(149_990, 150_000).percent)
    @Test fun onTrackNeverShows80() =
        assertEquals(79, budgetStatus(119_499, 150_000).percent) // 79.67 %

    @Test fun barIsFullWhenOver() = assertEquals(1f, budgetStatus(141_600, limit).barFraction)
    @Test fun noLimit_withSpend_isOver() = assertEquals(BudgetLevel.Over, budgetStatus(100, 0).level)
    @Test fun noLimit_noSpend_isOnTrack() = assertEquals(BudgetLevel.OnTrack, budgetStatus(0, 0).level)
}
