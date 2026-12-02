package com.simplify.app.ui.screens.spending

import com.simplify.app.data.model.Category
import com.simplify.app.util.OneShotEvents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The three toasts the Spending list can show after another screen finishes. */
sealed interface SpendingToast {
    val id: Long
    val undo: () -> Unit

    /** "Saved RM 6.50 to Food & mamak." (Quick add) */
    data class Saved(override val id: Long, val amount: String, val category: Category, override val undo: () -> Unit) : SpendingToast

    /** "Saved changes to Shopee." (Payment detail) */
    data class Edited(override val id: Long, val merchant: String, override val undo: () -> Unit) : SpendingToast

    /** "11 payments imported. Sorted into 5 categories." (Review import) */
    data class Imported(override val id: Long, val count: Int, val categories: Int, override val undo: () -> Unit) : SpendingToast
}

/**
 * Hand-off from the screen that made a change to the Spending list that shows the toast.
 * One-shot: each toast is delivered to the Spending list once ([OneShotEvents]).
 */
object SpendingToasts {
    val events = OneShotEvents<SpendingToast>()
    init { com.simplify.app.data.session.AccountSessionEffects.register(events::clearPending) }
    private var nextId = 1L

    fun saved(amount: String, category: Category, undo: () -> Unit) = events.send(SpendingToast.Saved(nextId++, amount, category, undo))
    fun edited(merchant: String, undo: () -> Unit) = events.send(SpendingToast.Edited(nextId++, merchant, undo))
    fun imported(count: Int, categories: Int, undo: () -> Unit) = events.send(SpendingToast.Imported(nextId++, count, categories, undo))

    fun saved(owner: com.simplify.app.data.repo.AccountRepository, amount: String, category: Category, undo: () -> Unit) {
        if (com.simplify.app.data.repo.Accounts.isCurrent(owner)) saved(amount, category, undo)
    }
    fun edited(owner: com.simplify.app.data.repo.AccountRepository, merchant: String, undo: () -> Unit) {
        if (com.simplify.app.data.repo.Accounts.isCurrent(owner)) edited(merchant, undo)
    }
    fun imported(owner: com.simplify.app.data.repo.AccountRepository, count: Int, categories: Int, undo: () -> Unit) {
        if (com.simplify.app.data.repo.Accounts.isCurrent(owner)) imported(count, categories, undo)
    }
}

/**
 * The toast the Spending screen is showing right now. It only lives while the screen is
 * on display: [leave] (screen goes away, e.g. switching tabs) drops it, so coming back
 * never shows an old toast again.
 */
class ToastSlot {
    private val _visible = MutableStateFlow<SpendingToast?>(null)
    val visible: StateFlow<SpendingToast?> = _visible.asStateFlow()

    fun show(t: SpendingToast) { _visible.value = t }

    fun dismiss(id: Long) {
        if (_visible.value?.id == id) _visible.value = null
    }

    /** Undo runs at most once, even if Undo is tapped twice. */
    fun undo(id: Long) {
        val t = _visible.value?.takeIf { it.id == id } ?: return
        _visible.value = null
        t.undo()
    }

    fun leave() { _visible.value = null }
}
