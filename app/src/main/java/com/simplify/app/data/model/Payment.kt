package com.simplify.app.data.model

import java.time.LocalDateTime

/** Where a payment came from (shown on Payment detail). */
enum class PaymentSource { AutoLog, Statement, Screenshot, Manual }
enum class PaymentKind { Expense, Income, Transfer }

/**
 * One payment. Only what the design says Simplify keeps: amount, merchant, time,
 * category and the user's own note. Never wallet ID, phone number or notification text.
 */
data class Payment(
    val id: Long,
    val merchant: String,
    val amountSen: Long,
    val category: Category,
    val time: LocalDateTime,
    val note: String = "",
    val source: PaymentSource = PaymentSource.AutoLog,
    val kind: PaymentKind = PaymentKind.Expense,
    val splitGroup: String? = null,
    /** An outgoing transfer notification cannot establish whether it was a purchase. */
    val needsTypeReview: Boolean = false,
)

/** Split allocations remain one payment, while unsaved records without IDs still count separately. */
fun List<Payment>.paymentCount(): Int = count { it.splitGroup == null } + mapNotNull { it.splitGroup }.distinct().size
