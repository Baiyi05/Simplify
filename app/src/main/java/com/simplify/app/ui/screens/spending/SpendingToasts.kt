package com.simplify.app.ui.screens.spending

import com.simplify.app.data.model.Category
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

/** Hand-off from the screen that made a change to the Spending list that shows the toast. */
object SpendingToasts {
    private val _current = MutableStateFlow<SpendingToast?>(null)
    val current: StateFlow<SpendingToast?> = _current.asStateFlow()
    private var nextId = 1L

    fun saved(amount: String, category: Category, undo: () -> Unit) = post(SpendingToast.Saved(nextId++, amount, category, undo))
    fun edited(merchant: String, undo: () -> Unit) = post(SpendingToast.Edited(nextId++, merchant, undo))
    fun imported(count: Int, categories: Int, undo: () -> Unit) = post(SpendingToast.Imported(nextId++, count, categories, undo))

    fun dismiss(id: Long) {
        if (_current.value?.id == id) _current.value = null
    }

    private fun post(t: SpendingToast) {
        _current.value = t
    }
}
