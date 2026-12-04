package com.simplify.app.ui.screens.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.model.AccountSettings
import com.simplify.app.data.model.Budget
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.ui.theme.BudgetStatus
import com.simplify.app.ui.theme.budgetStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import java.time.YearMonth

/** [limitSen] and [status] are null while the limit is not set. */
data class CategoryBudgetRow(val category: Category, val spentSen: Long, val limitSen: Long?, val status: BudgetStatus?)

data class BudgetUiState(
    val budget: Budget,
    val rows: List<CategoryBudgetRow>,
    val open: Category?,
    val settings: AccountSettings = AccountSettings(),
    val errors: BudgetInputErrors = BudgetInputErrors(),
)

data class BudgetInputErrors(val monthly: Boolean = false, val categories: Set<Category> = emptySet(), val persistence: Boolean = false)

/** "Budget saved. Food & mamak limit is now RM 450." with Undo. */
data class BudgetToast(val id: Long, val category: Category, val limitSen: Long, val undo: () -> Unit)

object BudgetMath {
    /** Rows in the design's order, with this month's spending. */
    fun rows(budget: Budget, payments: List<Payment>, month: YearMonth, categories: List<Category> = Category.entries): List<CategoryBudgetRow> {
        val spent = payments.filter { it.kind == com.simplify.app.data.model.PaymentKind.Expense }.filter { YearMonth.from(it.time) == month }.groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amountSen } }
        return (listOf(Category.Food, Category.Transport, Category.Shopping, Category.Toll, Category.Bills, Category.Other) + categories + spent.keys + budget.limits.keys).distinct().map { c ->
            val s = spent[c] ?: 0L
            val l = budget.limit(c)
            CategoryBudgetRow(c, s, l, l?.let { budgetStatus(s, it) })
        }
    }

    /** "Add to Other": put whatever isn't assigned yet on Other. */
    fun otherAfterAdding(budget: Budget): Long = (budget.limit(Category.Other) ?: 0L) + (budget.unassignedSen ?: 0L).coerceAtLeast(0)

    /** Field text to sen; empty = not set. Whole ringgit, as in the design. */
    fun parseRm(text: String): Long? {
        val value = text.trim().replace(Regex("(?i)^RM\\s*"), "")
        if (!Regex("(?:\\d{1,7}|\\d{1,3}(?:,\\d{3}){1,2})").matches(value)) return null
        val digits = value.replace(",", "")
        return digits.takeIf { it.length <= 7 }?.toLongOrNull()?.times(100)
    }
}

/** This month's budget. Saved per month in the account's database; edits show on Summary at once. */
class BudgetViewModel(private val repo: AccountRepository = Accounts.current) : ViewModel() {
    private val month = repo.currentMonth()

    // Design: Food starts open. A new account (no budget) starts with every row closed.
    private val open = MutableStateFlow(if (repo.budgets.value.forMonth(month).isSet) Category.Food else null)
    private val errors = MutableStateFlow(BudgetInputErrors())

    val state: StateFlow<BudgetUiState> =
        combine(combine(repo.budgets, repo.categories) { b, c -> b to c }, repo.expenses, repo.settings, open, errors) { data, p, s, o, e ->
            val (b, catalogue) = data
            val budget = b.forMonth(month)
            BudgetUiState(budget, BudgetMath.rows(budget, p, month, catalogue.filter { !it.archived }.map { Category(it.id) }), o, s, e)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial())

    private fun initial(): BudgetUiState {
        val budget = repo.budgets.value.forMonth(month)
        return BudgetUiState(budget, BudgetMath.rows(budget, repo.expenses.value, month, repo.categories.value.filter { !it.archived }.map { Category(it.id) }), open.value, repo.settings.value)
    }

    private val _toast = MutableStateFlow<BudgetToast?>(null)
    val toast: StateFlow<BudgetToast?> = _toast.asStateFlow()
    private var nextToast = 1L

    fun toggle(c: Category) { open.value = if (open.value == c) null else c }

    /** −50 / +50. From "not set", +50 sets RM 50 and −50 does nothing. */
    fun step(c: Category, deltaSen: Long) {
        val now = state.value.budget.limit(c)
        if (now == null && deltaSen < 0) return
        saveLimitChange(c) { repo.adjustLimit(month, c, deltaSen) }
    }

    /** −50 / +50 / Add to Other: saved straight away, with a toast and Undo. */
    private fun saveLimitChange(c: Category, change: suspend () -> Pair<Long, () -> Unit>) {
        errors.update { it.copy(categories = it.categories - c, persistence = false) }
        save {
            val (value, undo) = change()
            _toast.value = BudgetToast(nextToast++, c, value, undo)
        }
    }

    private fun save(change: suspend () -> Unit) {
        viewModelScope.launch {
            try { change(); errors.update { it.copy(persistence = false) } }
            catch (error: CancellationException) { throw error }
            catch (_: Exception) {
                _toast.value = null
                errors.update { it.copy(persistence = true) }
            }
        }
    }

    /** Typing in a limit field: saved quietly (no toast for every keystroke). */
    fun typeLimit(c: Category, text: String) {
        _toast.value = null
        val parsed = BudgetMath.parseRm(text)
        val invalid = text.isNotBlank() && parsed == null
        errors.update { it.copy(categories = if (invalid) it.categories + c else it.categories - c) }
        if (!invalid) save { repo.setLimitConfirmed(month, c, parsed); _toast.value = null }
    }

    /** Saving a monthly amount sets the budget (Summary stops saying NOT SET). */
    fun typeMonthly(text: String) {
        _toast.value = null
        val parsed = BudgetMath.parseRm(text)
        val invalid = text.isNotBlank() && parsed == null
        errors.update { it.copy(monthly = invalid) }
        if (!invalid) save { repo.setMonthlyConfirmed(month, parsed); _toast.value = null }
    }

    fun addToOther() = saveLimitChange(Category.Other) { repo.assignRemainingToOther(month) }

    fun setAlertAt80(on: Boolean) = save { repo.setAlertAt80Confirmed(on) }
    fun setSundaySummary(on: Boolean) = save { repo.setSundaySummaryConfirmed(on) }

    fun undo(t: BudgetToast) {
        if (_toast.value?.id != t.id) return
        _toast.value = null
        t.undo()
    }

    fun dismiss(t: BudgetToast) { if (_toast.value?.id == t.id) _toast.value = null }
    fun onLeave() { _toast.value = null }
}
