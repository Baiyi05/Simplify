package com.simplify.app.data.repo

import com.simplify.app.data.ai.LedgerEdit
import com.simplify.app.data.db.*
import com.simplify.app.data.model.*
import java.util.UUID

// Called inside one Room transaction on the account's write queue, as is the inverse.
internal suspend fun AccountDao.applyEdit(edit: LedgerEdit): suspend () -> Unit {
    val active = categories().filterNot { it.archived }.map { it.id }.toSet()
    suspend fun verify(rows: List<Payment>) {
        for (row in rows) check(payment(row.id)?.toModel() == row)
    }
    return when (edit) {
        is LedgerEdit.Batch -> {
            require(edit.edits.size in 1..5)
            val inverses = edit.edits.map { applyEdit(it) }
            suspend { inverses.asReversed().forEach { it() } }
        }
        is LedgerEdit.Move -> {
            check(edit.category.name in active)
            verify(edit.rows)
            val next = edit.rows.map { it.copy(category = edit.category) }
            upsertAll(next.map { PaymentEntity.of(it) })
            suspend { verify(next); upsertAll(edit.rows.map { PaymentEntity.of(it) }) }
        }
        is LedgerEdit.Add -> {
            check(edit.rows.all { it.category.name in active })
            val ids = insertAll(edit.rows.map { PaymentEntity.of(it, false) })
            val saved = edit.rows.zip(ids) { p, id -> p.copy(id = id) }
            suspend { verify(saved); deleteAll(ids) }
        }
        is LedgerEdit.Split -> {
            verify(listOf(edit.row))
            check(edit.parts.all { it.first.name in active } && edit.parts.sumOf { it.second } == edit.row.amountSen)
            val group = UUID.randomUUID().toString()
            val parts = edit.parts.map { (cat, amount) -> edit.row.copy(category = cat, amountSen = amount, splitGroup = group) }
            upsert(PaymentEntity.of(parts.first()))
            val ids = insertAll(parts.drop(1).map { PaymentEntity.of(it, false) })
            val saved = parts.zip(listOf(edit.row.id) + ids) { p, id -> p.copy(id = id) }
            suspend {
                verify(saved)
                check(splitParts(group).size == parts.size)
                deleteAll(ids)
                upsert(PaymentEntity.of(edit.row))
            }
        }
        is LedgerEdit.Rule -> {
            val key = edit.merchant.lowercase()
            val old = rule(key)
            check(old?.category == edit.old && edit.category.name in active)
            val next = CategoryRuleEntity(key, edit.category)
            upsertRule(next)
            suspend {
                check(rule(key) == next)
                if (old == null) deleteRule(key) else upsertRule(old)
            }
        }
        is LedgerEdit.Create -> {
            val key = edit.title.lowercase()
            check(categories().size < 100 && categories().none { it.nameKey == key })
            val created = CategoryEntity("custom_" + UUID.randomUUID(), edit.title, key, "Other")
            putCategory(created)
            suspend {
                check(categories().contains(created))
                val c = Category(created.id)
                check(payments().none { it.category == c } && rules().none { it.category == c } &&
                    templates().none { it.category == c } && limits().none { it.category == c && it.limitSen != null })
                deleteEmptyLimits(created.id)
                deleteUnusedCategory(created.id)
            }
        }
        is LedgerEdit.Bill -> {
            val p = edit.payment
            check(p.category.name in active)
            val bill = PaymentTemplateEntity(UUID.randomUUID().toString(), p.merchant, p.merchant, p.amountSen,
                p.category, p.kind.name, "", 1, edit.due.toString(), edit.due.dayOfMonth)
            check(templates().none { it.intervalMonths > 0 && it.merchant.equals(bill.merchant, true) &&
                it.amountSen == bill.amountSen && it.nextDate == bill.nextDate })
            putTemplate(bill)
            suspend { check(template(bill.id) == bill); deleteTemplate(bill.id) }
        }
        is LedgerEdit.Limit -> {
            val key = edit.month.toString()
            val old = budget(key)
            val limitsBefore = limitsFor(key)
            val b = AccountRepository.book(budgets(), limits()).forMonth(edit.month)
            check(b == edit.before)
            val updated = if (edit.category == null) b.copy(monthlySen = edit.sen) else {
                check(edit.category.name in active)
                b.copy(limits = b.limits + (edit.category to edit.sen))
            }
            val monthly = MonthBudgetEntity(key, updated.monthlySen)
            val targets = updated.limits.map { (cat, limit) -> CategoryLimitEntity(key, cat, limit) }
            upsertBudget(monthly)
            upsertLimits(targets)
            suspend {
                check(budget(key) == monthly && limitsFor(key).toSet() == targets.toSet())
                deleteLimits(key)
                deleteBudget(key)
                if (old != null) upsertBudget(old)
                upsertLimits(limitsBefore)
            }
        }
    }
}
