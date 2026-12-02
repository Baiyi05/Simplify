package com.simplify.app.data.model

import java.time.YearMonth

/**
 * One month's budget, in sen. null = not set: a new account has no monthly budget and
 * no limits until the user saves them.
 */
data class Budget(
    val monthlySen: Long?,
    val limits: Map<Category, Long?>,
) {
    val isSet: Boolean get() = monthlySen != null
    fun limit(c: Category): Long? = limits[c]
    val assignedSen: Long get() = limits.values.sumOf { it ?: 0L }
    /** > 0 not assigned yet, 0 all assigned, < 0 over the monthly budget; null while not set. */
    val unassignedSen: Long? get() = monthlySen?.let { it - assignedSen }

    companion object {
        /** The demo account's November budget, as on the design's Budget board (RM 180 not assigned). */
        val DEMO = Budget(
            monthlySen = 120_000,
            limits = mapOf(
                Category.Food to 40_000L, Category.Transport to 20_000L, Category.Shopping to 15_000L,
                Category.Toll to 12_000L, Category.Bills to 15_000L, Category.Other to 0L,
            ),
        )

        /** A new account: nothing set. */
        val EMPTY = Budget(monthlySen = null, limits = Category.entries.associateWith { null })
    }
}

/**
 * Budgets are saved per month. A month without its own budget uses the latest earlier one
 * (budgets carry forward); months before the first budget use the first one.
 */
data class BudgetBook(val months: Map<YearMonth, Budget> = emptyMap()) {
    fun forMonth(month: YearMonth): Budget =
        months[month]
            ?: months.filterKeys { it < month }.maxByOrNull { it.key }?.value
            ?: months.minByOrNull { it.key }?.value
            ?: Budget.EMPTY
}

/** Per-account switches on the Budget screen. */
data class AccountSettings(val alertAt80: Boolean = true, val sundaySummary: Boolean = true,
    val autoLogEnabled: Boolean = false, val autoLogSince: Long = 0)
