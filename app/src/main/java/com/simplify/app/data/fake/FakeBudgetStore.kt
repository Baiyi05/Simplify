package com.simplify.app.data.fake

import com.simplify.app.data.model.Category
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The demo account's budget, as on the design's Budget board. In sen. Room in step 4. */
data class Budget(
    val monthlySen: Long = 120_000,
    val limits: Map<Category, Long> = DEFAULT_LIMITS,
    val alertAt80: Boolean = true,
    val sundaySummary: Boolean = true,
) {
    val assignedSen: Long get() = limits.values.sum()
    /** > 0 not assigned yet, 0 all assigned, < 0 over the monthly budget. */
    val unassignedSen: Long get() = monthlySen - assignedSen

    companion object {
        val DEFAULT_LIMITS = mapOf(
            Category.Food to 40_000L, Category.Transport to 20_000L, Category.Shopping to 15_000L,
            Category.Toll to 12_000L, Category.Bills to 15_000L, Category.Other to 0L,
        )
    }
}

object FakeBudgetStore {
    private val _budget = MutableStateFlow(Budget())
    val budget: StateFlow<Budget> = _budget.asStateFlow()

    /** Changes return an undo, for the "Budget saved" toast. */
    fun setLimit(c: Category, sen: Long): () -> Unit {
        val before = _budget.value
        _budget.update { it.copy(limits = it.limits + (c to sen.coerceAtLeast(0))) }
        return { _budget.value = before }
    }

    fun setMonthly(sen: Long) = _budget.update { it.copy(monthlySen = sen.coerceAtLeast(0)) }
    fun setAlertAt80(on: Boolean) = _budget.update { it.copy(alertAt80 = on) }
    fun setSundaySummary(on: Boolean) = _budget.update { it.copy(sundaySummary = on) }
    fun reset() { _budget.value = Budget() }
}
