package com.simplify.app.data.fake

import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Step-3 stand-in for the Room database: payments in memory, newest first.
 * Every change returns an undo action, so toasts can offer Undo. Step 4 swaps this
 * for a Room-backed repository with the same shape.
 */
object FakePaymentRepository {
    private val _payments = MutableStateFlow((FakePayments.november + FakePayments.earlier).sortedByDescending { it.time })
    val payments: StateFlow<List<Payment>> = _payments.asStateFlow()

    /** Merchant → category rules ("Always put Shopee in Shopping"). */
    private val rules = mutableMapOf<String, Category>()

    private var nextId = 10_000L

    fun get(id: Long): Payment? = _payments.value.firstOrNull { it.id == id }

    /** Settings › Delete all my data, and a fresh Google sign-in: nothing kept. */
    fun clearAll() {
        _payments.value = emptyList()
        rules.clear()
    }

    /** "Try the demo account": the 46 sample payments again. */
    fun resetDemo() {
        _payments.value = (FakePayments.november + FakePayments.earlier).sortedByDescending { it.time }
        rules.clear()
    }

    fun categoryRuleFor(merchant: String): Category? = rules[merchant.lowercase()]

    /** Other payments from the same merchant that are not already in [category]. */
    fun othersToMove(payment: Payment, category: Category): List<Payment> =
        _payments.value.filter { it.id != payment.id && it.merchant.equals(payment.merchant, ignoreCase = true) && it.category != category }

    fun add(payment: Payment): () -> Unit {
        val withId = payment.copy(id = nextId++)
        _payments.update { (it + withId).sortedByDescending { p -> p.time } }
        return { delete(withId.id) }
    }

    fun addAll(batch: List<Payment>): () -> Unit {
        val withIds = batch.map { it.copy(id = nextId++) }
        val ids = withIds.map { it.id }.toSet()
        _payments.update { (it + withIds).sortedByDescending { p -> p.time } }
        return { _payments.update { list -> list.filterNot { p -> p.id in ids } } }
    }

    fun update(payment: Payment): () -> Unit {
        val before = get(payment.id) ?: return {}
        replace(payment)
        return { replace(before) }
    }

    /** Saves a rule; optionally moves the merchant's other payments too. Returns undo. */
    fun saveRule(merchant: String, category: Category, moveEarlier: Boolean): () -> Unit {
        val previousRule = rules[merchant.lowercase()]
        rules[merchant.lowercase()] = category
        val moved = if (moveEarlier) _payments.value.filter { it.merchant.equals(merchant, ignoreCase = true) && it.category != category } else emptyList()
        moved.forEach { replace(it.copy(category = category)) }
        return {
            if (previousRule == null) rules.remove(merchant.lowercase()) else rules[merchant.lowercase()] = previousRule
            moved.forEach { replace(it) }
        }
    }

    fun delete(id: Long): () -> Unit {
        val before = get(id) ?: return {}
        _payments.update { list -> list.filterNot { it.id == id } }
        return { _payments.update { (it + before).sortedByDescending { p -> p.time } } }
    }

    private fun replace(p: Payment) = _payments.update { list -> list.map { if (it.id == p.id) p else it } }
}
