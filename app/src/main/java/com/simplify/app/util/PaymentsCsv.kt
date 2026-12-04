package com.simplify.app.util

import com.simplify.app.data.model.Payment
import java.time.format.DateTimeFormatter

/** Settings › Export as CSV. Only what Simplify keeps: date, merchant, amount, category, note. */
object PaymentsCsv {
    private val time = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun build(payments: List<Payment>, categoryTitle: (com.simplify.app.data.model.Category) -> String = { it.name }): String = buildString {
        append("date,merchant,amount_rm,category,note,type,category_id,split_group\n")
        payments.sortedBy { it.time }.forEach { p ->
            append(time.format(p.time)).append(',')
            append(cell(p.merchant)).append(',')
            append(String.format(java.util.Locale.US, "%d.%02d", p.amountSen / 100, p.amountSen % 100)).append(',')
            append(cell(categoryTitle(p.category))).append(',')
            append(cell(p.note)).append(',').append(p.kind.name).append(',').append(cell(p.category.name)).append(',').append(cell(p.splitGroup.orEmpty())).append('\n')
        }
    }

    /** Quotes a cell when needed; a leading = + - @ is escaped so spreadsheets don't run it as a formula. */
    fun cell(v: String): String {
        val formula = v.trimStart().firstOrNull() in setOf('=', '+', '-', '@')
        val controlPrefix = v.firstOrNull() in setOf('\t', '\r', '\n')
        val safe = if (formula || controlPrefix) "'$v" else v
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }
}
