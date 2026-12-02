package com.simplify.app.data.fake

import com.simplify.app.data.model.Category
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A budget, in sen. null = not set: a new account has no monthly budget and no limits
 * until the user saves them. Room in step 4.
 */
data class Budget(
    val monthlySen: Long?,
    val limits: Map<Category, Long?>,
    val alertAt80: Boolean = true,
    val sundaySummary: Boolean = true,
) {
    val isSet: Boolean get() = monthlySen != null
    fun limit(c: Category): Long? = limits[c]
    val assignedSen: Long get() = limits.values.sumOf { it ?: 0L }
    /** > 0 not assigned yet, 0 all assigned, < 0 over the monthly budget; null while not set. */
    val unassignedSen: Long? get() = monthlySen?.let { it - assignedSen }

    companion object {
        /** The demo account's budget, as on the design's Budget board. */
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

object FakeBudgetStore {
    private val _budget = MutableStateFlow(Budget.DEMO)
    val budget: StateFlow<Budget> = _budget.asStateFlow()

    /** Changes return an undo, for the "Budget saved" toast. */
    fun setLimit(c: Category, sen: Long?): () -> Unit {
        val before = _budget.value
        _budget.update { it.copy(limits = it.limits + (c to sen?.coerceAtLeast(0))) }
        return { _budget.value = before }
    }

    fun setMonthly(sen: Long?) = _budget.update { it.copy(monthlySen = sen?.coerceAtLeast(0)) }
    fun setAlertAt80(on: Boolean) = _budget.update { it.copy(alertAt80 = on) }
    fun setSundaySummary(on: Boolean) = _budget.update { it.copy(sundaySummary = on) }

    /** The demo account's budget. */
    fun resetDemo() { _budget.value = Budget.DEMO }
    /** A new account, or after Delete all my data. */
    fun clear() { _budget.value = Budget.EMPTY }
}
