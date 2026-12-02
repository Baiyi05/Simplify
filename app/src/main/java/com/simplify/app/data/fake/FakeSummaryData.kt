package com.simplify.app.data.fake

import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.model.Category
import java.time.LocalDate
import java.time.YearMonth

/** One category's spend against its limit for a month, in sen. */
data class CategorySpend(val category: Category, val spentSen: Long, val limitSen: Long)

/** Everything the Summary needs for one month, in sen. */
data class MonthSummary(
    val month: YearMonth,
    val budgetSen: Long,
    val categories: List<CategorySpend>,
    val payments: Int,
    /** Plain-language note from the design (later: from /insights). */
    val note: String?,
    val lastWeekRange: String?,
    val lastWeekSen: Long?,
) {
    val spentSen: Long get() = categories.sumOf { it.spentSen }
}

/**
 * Step-3 fake data, copied from the design's three Summary boards
 * (Summary, Summary near limit, Summary over budget). Replaced by Room in step 4.
 */
object FakeSummaryData {
    /** The design's "today": 24 Nov 2026 (DAY 24 / 30). */
    val today: LocalDate = LocalDate.of(2026, 11, 24)
    val currentMonth: YearMonth = YearMonth.from(today)

    const val BUDGET = 120_000L
    private val limits = mapOf(
        Category.Food to 40_000L,
        Category.Transport to 20_000L,
        Category.Shopping to 15_000L,
        Category.Toll to 12_000L,
        Category.Bills to 15_000L,
        Category.Other to 18_000L, // the RM 180 still unassigned on the Budget board
    )

    private fun month(ym: YearMonth, payments: Int, note: String?, lastWeek: Boolean, vararg spent: Pair<Category, Long>) =
        MonthSummary(
            month = ym,
            budgetSen = BUDGET,
            categories = spent.map { (c, s) -> CategorySpend(c, s, limits.getValue(c)) },
            payments = payments,
            note = note,
            lastWeekRange = if (lastWeek) "16–22 NOV" else null,
            lastWeekSen = if (lastWeek) 30_940L else null,
        )

    private val onTrack = month(
        currentMonth, 46, "Toll is 2× your usual this week.", true,
        Category.Food to 31_240, Category.Transport to 18_400, Category.Shopping to 15_000,
        Category.Bills to 10_000, Category.Toll to 9_620,
    )
    private val nearLimit = month(
        currentMonth, 58, null, true,
        Category.Food to 39_200, Category.Transport to 19_600, Category.Bills to 15_000,
        Category.Shopping to 14_800, Category.Toll to 11_800, Category.Other to 10_000,
    )
    private val over = month(
        currentMonth, 64, "Grab and toll went up the most.", true,
        Category.Food to 39_240, Category.Transport to 23_600, Category.Toll to 21_000,
        Category.Shopping to 15_000, Category.Bills to 14_000, Category.Other to 14_000,
    )

    // Earlier months for the Month picker (not in the design; fillers chosen to differ):
    // October is a calm month (60 % used, no category over 80 %); September sits in
    // between (84 %, near the limit, Bills at its limit).
    private val october = month(
        currentMonth.minusMonths(1), 38, null, false,
        Category.Food to 28_000, Category.Transport to 13_000, Category.Bills to 10_000,
        Category.Shopping to 7_500, Category.Other to 7_500, Category.Toll to 6_000,
    )
    private val september = month(
        currentMonth.minusMonths(2), 49, null, false,
        Category.Food to 35_200, Category.Other to 16_600, Category.Transport to 15_000,
        Category.Bills to 15_000, Category.Shopping to 10_000, Category.Toll to 9_000,
    )

    fun limitFor(c: Category): Long = limits.getValue(c)

    /** Months that have payments, newest first. Empty on first run. */
    fun months(scenario: DemoScenario): List<YearMonth> =
        if (scenario == DemoScenario.FirstRun) emptyList()
        else listOf(currentMonth, october.month, september.month)

    /**
     * The demo account's current month follows the Budget screen (monthly budget and
     * limits); the other demo states and past months keep their fixed numbers.
     */
    fun summary(scenario: DemoScenario, month: YearMonth, budget: Budget): MonthSummary? =
        summary(scenario, month)?.let { s ->
            if (scenario != DemoScenario.OnTrack || month != currentMonth) s
            else s.copy(
                budgetSen = budget.monthlySen ?: s.budgetSen,
                categories = s.categories.map { it.copy(limitSen = budget.limit(it.category) ?: it.limitSen) },
            )
        }

    fun summary(scenario: DemoScenario, month: YearMonth): MonthSummary? = when {
        scenario == DemoScenario.FirstRun -> null
        month == october.month -> october
        month == september.month -> september
        else -> when (scenario) {
            DemoScenario.OnTrack -> onTrack
            DemoScenario.NearLimit -> nearLimit
            DemoScenario.Over -> over
            DemoScenario.FirstRun -> null
        }
    }
}
