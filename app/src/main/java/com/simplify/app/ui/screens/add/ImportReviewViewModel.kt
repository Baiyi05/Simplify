package com.simplify.app.ui.screens.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.data.repo.Accounts
import com.simplify.app.data.model.Category
import com.simplify.app.ui.screens.spending.SpendingToasts
import com.simplify.app.util.OneShotEvents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

data class ReviewUiState(
    val plan: ImportPlan,
    /** Categories the user chose for unclear rows, by row key. */
    val chosen: Map<String, Category> = emptyMap(),
    /** Duplicate rows to leave out (all of them, to start with). */
    val skipped: Set<String> = plan.duplicates.map { it.key }.toSet(),
    val showAll: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
) {
    val missingCategory: Boolean get() = plan.unclear.any { it.key !in chosen }
    val importCount: Int get() = ImportPlanner.toPayments(plan, chosen, skipped).size
}

/** Review import: answer the open questions, then add the payments in one go. */
class ImportReviewViewModel(private val repo: AccountRepository = Accounts.current) : ViewModel() {
    private val _state = MutableStateFlow(ImportSession.plan?.let { ReviewUiState(it) })

    /** null if there is nothing to review (e.g. the app was restarted mid-import). */
    val state: StateFlow<ReviewUiState?> = _state.asStateFlow()

    /** One-shot: imported, show Spending with the toast. */
    val done = OneShotEvents<Unit>()
    private var finished = false

    fun choose(key: String, c: Category) = _state.update { it?.copy(chosen = it.chosen + (key to c)) }
    fun setSkip(key: String, skip: Boolean) = _state.update { it?.copy(skipped = if (skip) it.skipped + key else it.skipped - key) }
    fun showAll() = _state.update { it?.copy(showAll = true) }

    fun import() {
        val s = _state.value ?: return
        if (finished || s.missingCategory || s.importCount == 0) return
        finished = true
        val payments = ImportPlanner.toPayments(s.plan, s.chosen, s.skipped)
        _state.update { it?.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            try {
                val undo = repo.addAllConfirmed(payments)
                if (!Accounts.isCurrent(repo)) return@launch
                ImportSession.plan = null
                SpendingToasts.imported(repo, payments.size, payments.map { it.category }.distinct().size, undo)
                done.send(Unit)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                finished = false
                _state.update { it?.copy(saving = false, saveFailed = true) }
            }
        }
    }

    fun cancel() {
        if (Accounts.isCurrent(repo)) ImportSession.plan = null
    }
}
