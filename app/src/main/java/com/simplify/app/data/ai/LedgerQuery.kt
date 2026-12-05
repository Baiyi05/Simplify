package com.simplify.app.data.ai

import androidx.annotation.Keep
import com.simplify.app.data.db.PaymentTemplateEntity
import com.simplify.app.data.model.*
import com.simplify.app.util.Money
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

@Keep data class QueryScope(
    val start: String, val end: String, val compareStart: String? = null, val compareEnd: String? = null,
    val category: String? = null, val merchant: String? = null, val days: String = "all",
    val metric: String = "spend", val selectedOnly: Boolean = false,
    val action: ActionSpec? = null,
    val actions: List<ActionSpec>? = null,
)
@Keep data class IntentInput(val question: String, val today: String, val earliest: String,
    val categories: List<CategoryOptionDto>, val previous: QueryScope?, val multi_action: Boolean = true)

// Stored only with the local chat answer. The intent endpoint receives the scope without IDs.
@Keep data class LedgerContext(val scope: QueryScope, val ids: List<Long>)
@Keep data class Change(val name: String, val current: Double, val previous: Double, val delta: Double)
@Keep data class WeekComparison(
    val current: Double, val previous: Double, val payments: Int, val previousPayments: Int,
    val categories: List<Change>, val merchants: List<Change>, val largest: List<TransactionDto>,
    val month: String, val monthSpent: Double, val budget: Double?,
    val unusual: List<TransactionDto>,
)

private fun List<Payment>.total() = sumOf { it.amountSen }
private fun Long.rm() = this / 100.0
private fun Long.money() = "RM " + Money.format(this)
private fun List<Payment>.expenses() = filter { it.kind == PaymentKind.Expense }

private fun changes(rows: List<Payment>, before: List<Payment>, key: (Payment) -> String): List<Change> {
    val a = rows.groupBy(key).mapValues { it.value.total() }
    val b = before.groupBy(key).mapValues { it.value.total() }
    return (a.keys + b.keys).map { name ->
        val current = a[name] ?: 0L
        val previous = b[name] ?: 0L
        Change(name, current.rm(), previous.rm(), (current - previous).rm())
    }.sortedByDescending { abs(it.delta) }
}

// A split purchase contributes one payment and one potential outlier.
private fun purchases(rows: List<Payment>) = rows.groupBy { it.splitGroup ?: "id-${it.id}" }.values
    .map { parts -> parts.first().copy(amountSen = parts.total(), category = if (parts.size == 1) parts.first().category else Category.Other) }
    .sortedByDescending { it.amountSen }

private fun largest(rows: List<Payment>) = purchases(rows).take(3).map(AiRequestBuilder::dto)

// High-value candidates only. Insufficient history is not evidence of an anomaly.
private fun unusual(rows: List<Payment>, previous: List<Payment>): List<TransactionDto> {
    val history = purchases(previous)
    if (history.size < 5) return emptyList()
    val median = (history[history.size / 2].amountSen + history[(history.size - 1) / 2].amountSen + 1) / 2
    return purchases(rows).filter { it.amountSen >= 3 * median && it.amountSen >= median + 2000 }
        .take(3).map(AiRequestBuilder::dto)
}

fun comparedWeek(start: LocalDate, payments: List<Payment>, budgets: BudgetBook, catalogue: List<CategoryOptionDto>): InsightsRequest {
    val end = start.plusDays(6)
    val month = YearMonth.from(end)
    val expenses = payments.expenses()
    val current = expenses.filter { it.time.toLocalDate() in start..end }
    val previous = expenses.filter { it.time.toLocalDate() in start.minusWeeks(1)..end.minusWeeks(1) }
    val spent = expenses.filter { it.time.toLocalDate() in month.atDay(1)..end }.total()
    val comparison = WeekComparison(current.total().rm(), previous.total().rm(), current.paymentCount(), previous.paymentCount(),
        changes(current, previous) { it.category.name }, changes(current, previous) { it.merchant.lowercase() }.take(10),
        largest(current), month.toString(), spent.rm(), budgets.forMonth(month).monthlySen?.rm(), unusual(current, previous))
    return InsightsRequest(start.toString(), current.sortedByDescending { it.time }.take(100).map(AiRequestBuilder::dto), catalogue, comparison)
}

data class LedgerResult(val request: AskRequest, val local: AskResponse)

class LedgerQuery(
    private val today: LocalDate, private val payments: List<Payment>, private val budgets: BudgetBook,
    private val bills: List<PaymentTemplateEntity>, private val catalogue: List<CategoryOptionDto>,
) {
    fun input(question: String, previous: LedgerContext?) = IntentInput(question, today.toString(),
        (payments.minOfOrNull { it.time.toLocalDate() }?.coerceAtMost(today) ?: today).toString(), catalogue, previous?.scope?.copy(action = null, actions = null))

    fun run(question: String, scope: QueryScope, previous: LedgerContext?): LedgerResult {
        val start = LocalDate.parse(scope.start)
        val end = LocalDate.parse(scope.end)
        val from = scope.compareStart?.let(LocalDate::parse)
        val to = scope.compareEnd?.let(LocalDate::parse)
        require(start <= end && end <= today && ((from == null && to == null) || (from != null && to != null && from <= to && to <= today)))
        require(scope.days in setOf("all", "weekday", "weekend"))
        require(scope.metric in setOf("spend", "income", "net", "saving", "months", "visits", "dayTypes", "overview"))
        require(scope.category == null || catalogue.any { it.id == scope.category })
        val selected = if (scope.selectedOnly) requireNotNull(previous).ids.toHashSet() else null
        val eligible = payments.filter { p ->
            val weekend = p.time.dayOfWeek.value >= 6
            val kind = when (scope.metric) {
                "income" -> p.kind == PaymentKind.Income
                "net", "saving" -> p.kind != PaymentKind.Transfer
                else -> p.kind == PaymentKind.Expense
            }
            kind && (selected == null || p.id in selected) &&
                (scope.category == null || p.category.name == scope.category) &&
                (scope.merchant == null || p.merchant.contains(scope.merchant, ignoreCase = true)) &&
                (scope.days == "all" || (scope.days == "weekend") == weekend)
        }
        val rows = eligible.filter { it.time.toLocalDate() in start..end }
        val before = if (from != null && to != null) eligible.filter { it.time.toLocalDate() in from..to } else emptyList()
        val context = LedgerContext(scope.copy(action = null, actions = null), (rows + before).map { it.id }.distinct())
        val month = YearMonth.from(end)
        val budget = budgets.forMonth(month)
        val monthRows = payments.expenses().filter { it.time.toLocalDate() in month.atDay(1)..end }
        val monthSpent = monthRows.total()
        val categoryTotals = monthRows.groupBy { it.category }.mapValues { it.value.total() }
        val chinese = question.any { it in '\u4e00'..'\u9fff' }
        fun tr(en: String, zh: String) = if (chinese) zh else en
        val table = mutableListOf<TableRowDto>()
        fun row(label: String, amount: Long) { table += TableRowDto(label, amount.rm()) }
        fun sum(list: List<Payment>) = list.sumOf { if (it.kind == PaymentKind.Expense && scope.metric in listOf("net","saving")) -it.amountSen else it.amountSen }
        val total = sum(rows)
        val range = "$start – $end"
        val filters = listOfNotNull(catalogue.find { it.id == scope.category }?.name, scope.merchant,
            scope.days.takeUnless { it == "all" }).joinToString(" · ")
        val facts = buildString {
            appendLine("$range $filters · ${scope.metric} · ${rows.paymentCount()} payments · ${total.money()}")
            if (from != null) {
                row(range, total)
                row("$from – $to", sum(before))
                appendLine("$from – $to: ${before.paymentCount()} payments · ${sum(before).money()} · Δ ${(total - sum(before)).money()}")
                appendLine("Unusually large (at least 3x and RM20 above comparison median, min 5 previous payments): " + unusual(rows.expenses(), before.expenses()))
                appendLine("Category changes: " + changes(rows.expenses(), before.expenses()) { it.category.name }.take(10))
                appendLine("Merchant changes: " + changes(rows.expenses(), before.expenses()) { it.merchant.lowercase() }.take(10))
            }
            when (scope.metric) {
                "months" -> {
                    appendLine("Lowest recorded months first, months without records excluded. Boundary months may be partial.")
                    rows.groupBy { YearMonth.from(it.time) }.entries.sortedBy { it.value.total() }.take(12).forEach {
                        row(it.key.toString(), it.value.total())
                    }
                }
                "visits" -> rows.groupBy { it.merchant.trim().lowercase() }.values.sortedByDescending { it.paymentCount() }.take(8).forEach {
                    row("${it.first().merchant} × ${it.paymentCount()}", it.total())
                }
                "dayTypes" -> {
                    val days = ChronoUnit.DAYS.between(start, end) + 1
                    val weekends = days / 7 * 2 + (0L until days % 7).count { start.plusDays(it).dayOfWeek.value >= 6 }
                    val (we, wd) = rows.partition { it.time.dayOfWeek.value >= 6 }
                    row(tr("Weekend", "周末") + " ($weekends)", we.total())
                    row(tr("Weekday", "平日") + " (${days - weekends})", wd.total())
                    appendLine("Weekend days=$weekends, weekdays=${days - weekends}. Daily averages in RM = " +
                        listOf(we.total() to weekends, wd.total() to days - weekends).map { (sen, n) -> if (n == 0L) null else ((sen + n / 2) / n).rm() })
                }
                "net", "saving" -> {
                    row(tr("Income recorded", "已记收入"), rows.filter { it.kind == PaymentKind.Income }.total())
                    row(tr("Expenses", "已记支出"), rows.expenses().total())
                }
                else -> if (from == null) rows.groupBy { it.category.name }.entries.sortedByDescending { it.value.total() }.take(8).forEach {
                    row(catalogue.find { c -> c.id == it.key }?.name ?: it.key, it.value.total())
                }
            }
            appendLine(table.joinToString())
            appendLine("Largest expenses in range: " + largest(rows.expenses()))
            appendLine("Pending type review included: " + rows.filter { it.needsTypeReview }.total().money())
            appendLine("Month $month through $end: spent ${monthSpent.money()}, budget ${budget.monthlySen?.money() ?: "unset"}")
        }
        val remaining = budget.monthlySen?.minus(monthSpent)
        val safety = if (scope.metric == "saving") buildString {
            val income = rows.any { it.kind == PaymentKind.Income }
            appendLine(if (income) tr("Recorded net ${total.money()}. Income may be incomplete. This is not verified savings.",
                "账面收支差额为 ${total.money()}。收入可能不完整，无法确认实际储蓄。")
                else tr("No income recorded. Savings cannot be estimated from spending alone.", "没有已记录收入，无法根据消费估算实际储蓄。"))
            if (remaining != null) {
                appendLine(tr("$month budget left: ${remaining.money()}.", "$month 预算余量为 ${remaining.money()}。"))
                if (end == today) {
                    val due = bills.filter { !it.paused && it.intervalMonths > 0 && it.kind == "Expense" &&
                        LocalDate.parse(it.nextDate) <= month.atEndOfMonth() }.sumOf { it.amountSen }
                    append(tr("Open bills due by month end: ${due.money()}. Budget after reserve: ${(remaining - due).money()}.",
                        "月底前待付账单 ${due.money()}，预留后预算余量 ${(remaining - due).money()}。"))
                }
            } else append(tr("No budget set.", "尚未设置预算。"))
        } else null
        val request = AskRequest(question, month.toString(), budget.monthlySen?.rm() ?: 0.0, monthSpent.rm(),
            if (today == end) month.lengthOfMonth() - today.dayOfMonth + 1 else 0,
            budget.limits.mapNotNull { (cat, limit) -> limit?.let { CategorySpendDto(cat.name,
                (categoryTotals[cat] ?: 0L).rm(), it.rm()) } },
            emptyList(), budget.isSet, catalogue, facts, context.ids.size)
        val fallback = buildString {
            append("$range · $filters ")
            append(if (rows.isEmpty()) tr("No matching records.", "没有匹配的记录。") else when (scope.metric) {
                "net" -> tr("Recorded income less expenses", "已记收入减支出")
                "income" -> tr("Recorded income", "已记收入")
                else -> tr("Recorded spending", "已记消费")
            } + " " + total.money())
            if (from != null) append("\n$from – $to · ${sum(before).money()} · Δ ${(total - sum(before)).money()}")
        }
        val local = AskResponse(safety ?: fallback, if (safety != null) null else total.money(),
            table.take(12), context.ids.size, context)
        return LedgerResult(request, local)
    }
}
