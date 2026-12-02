package com.simplify.app.data.model

import java.time.LocalDateTime

/** Where a payment came from (shown on Payment detail). */
enum class PaymentSource { AutoLog, Statement, Screenshot, Manual }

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
)
