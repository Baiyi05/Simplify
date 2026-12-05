package com.simplify.app.data.ai

import androidx.annotation.Keep
import com.simplify.app.data.model.*
import com.simplify.app.data.repo.AccountRepository
import com.simplify.app.util.Money
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneOffset

@Keep data class Allocation(val category: String, val amount: Double)
@Keep data class ActionSpec(val type: String, val target: String? = null, val name: String? = null,
    val amount: Double? = null, val due: String? = null, val parts: List<Allocation> = emptyList(), val instruction: String? = null)

// Never deserialize model output directly into a database command.
sealed interface LedgerEdit {
    data class Batch(val edits: List<LedgerEdit>) : LedgerEdit
    data class Move(val rows: List<Payment>, val category: Category) : LedgerEdit
    data class Rule(val merchant: String, val category: Category, val old: Category?) : LedgerEdit
    data class Create(val title: String) : LedgerEdit
    data class Limit(val month: YearMonth, val category: Category?, val sen: Long, val before: Budget) : LedgerEdit
    data class Bill(val payment: Payment, val due: LocalDate) : LedgerEdit
    data class Split(val row: Payment, val parts: List<Pair<Category, Long>>) : LedgerEdit
    data class Add(val rows: List<Payment>) : LedgerEdit
}

data class Proposal(val edit: LedgerEdit, val description: String, val epoch: Long)

private fun Double?.sen(): Long {
    val value = requireNotNull(this)
    require(value.isFinite() && value in 0.01..999999.99)
    return BigDecimal.valueOf(value).movePointRight(2).longValueExact()
}

suspend fun AccountRepository.propose(spec: ActionSpec, ids: List<Long>, question: String, ai: AiApi): Proposal {
    val epoch = aiEpoch
    fun active(id: String?) = Category(categories.value.single { !it.archived && it.id == id }.id)
    fun name() = requireNotNull(spec.name).trim().also { require(it.length in 1..240) }
    fun describe(p: Payment) = "${p.time.toLocalDate()} · ${p.merchant} · RM ${Money.format(p.amountSen)} · ${categoryTitle(p.category)}"
    fun selected(): List<Payment> {
        require(ids.size in 1..50)
        return payments.value.filter { it.id in ids }.also { rows ->
            require(rows.size == ids.size && rows.all { it.kind == PaymentKind.Expense && it.splitGroup == null && !it.needsTypeReview })
        }
    }
    val (edit, text) = when (spec.type) {
        "categorize" -> {
            val target = active(spec.target)
            val rows = selected().filter { it.category != target }
            require(rows.isNotEmpty())
            LedgerEdit.Move(rows, target) to ("Move ${rows.size} to ${categoryTitle(target)} · RM ${Money.format(rows.sumOf { it.amountSen })}\n" + rows.joinToString("\n") { describe(it) })
        }
        "rule" -> {
            val target = active(spec.target)
            val old = categoryRuleFor(name())
            LedgerEdit.Rule(name(), target, old) to "Future exact matches for ${name()}\n${old?.let(::categoryTitle) ?: "No rule"} → ${categoryTitle(target)}"
        }
        "category" -> {
            require(name().length <= 40 && categories.value.none { it.title.equals(name(), true) })
            LedgerEdit.Create(name()) to "Create category · ${name()}"
        }
        "budget" -> {
            val target = spec.target?.let { active(it) }
            val month = currentMonth()
            val before = budgets.value.forMonth(month)
            val old = if (target == null) before.monthlySen else before.limit(target)
            val sen = spec.amount.sen()
            LedgerEdit.Limit(month, target, sen, before) to "$month · ${target?.let(::categoryTitle) ?: "Monthly budget"}\n${old?.let { "RM " + Money.format(it) } ?: "Not set"} → RM ${Money.format(sen)}\nCarries forward until changed."
        }
        "bill" -> {
            val due = LocalDate.parse(requireNotNull(spec.due))
            require(due >= today() && name().length <= 80)
            val p = Payment(0, name(), spec.amount.sen(), active(spec.target ?: "Bills"), due.atStartOfDay(), source = PaymentSource.Manual)
            LedgerEdit.Bill(p, due) to "Monthly reminder from ${describe(p)}\nNo payment recorded until you mark it paid."
        }
        "split" -> {
            val row = selected().single()
            val parts = spec.parts.map { active(it.category) to it.amount.sen() }
            require(parts.size in 2..20 && parts.sumOf { it.second } == row.amountSen)
            LedgerEdit.Split(row, parts) to ("Split ${describe(row)}\n" + parts.joinToString("\n") { "${categoryTitle(it.first)} · RM ${Money.format(it.second)}" })
        }
        "add" -> {
            val input = QuickAddRequest(spec.instruction ?: question, now().atOffset(ZoneOffset.ofHours(8)).format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                categories.value.map { CategoryOptionDto(it.id, it.title, !it.archived) })
            val items = if (ai is BatchQuickAdd) ai.drafts(input) else listOf(ai.quickAdd(input))
            require(items.size in 1..20)
            val rows = items.map { item ->
                require("amount" !in item.missing)
                val time = item.`when`?.let { OffsetDateTime.parse(it).withOffsetSameInstant(ZoneOffset.ofHours(8)).toLocalDateTime() } ?: now()
                Payment(0, item.merchant.orEmpty().ifBlank { item.note.orEmpty() }.trim().also { require(it.length in 1..240) },
                    item.amount.sen(), active(item.category ?: "Other"), time, item.note.orEmpty(), PaymentSource.Manual, PaymentKind.valueOf(item.kind))
            }
            LedgerEdit.Add(rows) to rows.joinToString("\n") { "${it.kind} · ${describe(it)} · ${it.time.toLocalTime().withNano(0)} ${it.note}" }
        }
        else -> error("Unsupported or ambiguous action")
    }
    return Proposal(edit, text, epoch)
}
