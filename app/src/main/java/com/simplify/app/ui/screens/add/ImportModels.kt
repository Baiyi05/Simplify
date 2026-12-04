package com.simplify.app.ui.screens.add

import android.net.Uri
import com.simplify.app.data.ai.ParseStatementResponse
import com.simplify.app.data.model.Category
import com.simplify.app.data.model.Payment
import com.simplify.app.data.model.PaymentSource
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** One line read from a statement, after the privacy filter. */
data class StatementRow(
    val key: String,
    val date: LocalDate,
    val merchant: String,
    val amountSen: Long,
    /** The AI's category; null when it couldn't tell (merchant unclear). */
    val category: Category?,
)

/**
 * What Review import shows: rows that need the user (unclear merchant, already auto-logged)
 * and rows Simplify AI sorted on its own.
 */
data class ImportPlan(
    val fileName: String,
    val unclear: List<StatementRow>,
    val duplicates: List<StatementRow>,
    val sorted: List<StatementRow>,
) {
    val total: Int get() = unclear.size + duplicates.size + sorted.size
    val toCheck: Int get() = unclear.size + duplicates.size
}

object ImportPlanner {
    /**
     * Sorts the AI's answer into the three groups. A row is a duplicate when the account
     * already has a payment on the same day, for the same amount, at the same merchant.
     */
    fun plan(response: ParseStatementResponse, existing: List<Payment>, fileName: String, ruleFor: (String) -> Category? = { null }): ImportPlan {
        val unclear = response.needs_review.mapIndexed { i, r ->
            StatementRow("u$i", LocalDate.parse(r.date), Privacy.cleanMerchant(r.merchant), sen(r.amount), null)
        }
        val rows = response.transactions.mapIndexed { i, t ->
            val merchant = Privacy.cleanMerchant(t.merchant)
            StatementRow("t$i", LocalDate.parse(t.date), merchant, sen(t.amount), ruleFor(merchant) ?: runCatching { com.simplify.app.data.repo.Accounts.current.resolveCategory(t.category) }.getOrNull() ?: Category.entries.firstOrNull { it.name == t.category } ?: Category.Other)
        }
        val (dupes, fresh) = rows.partition { r ->
            existing.any { p -> p.time.toLocalDate() == r.date && p.amountSen == r.amountSen && p.merchant.equals(r.merchant, ignoreCase = true) }
        }
        return ImportPlan(fileName, unclear, dupes, fresh.sortedBy { it.date })
    }

    /**
     * The payments to save: every sorted row, every unclear row the user gave a category,
     * and duplicates only if the user turned "skip" off.
     */
    fun toPayments(plan: ImportPlan, chosen: Map<String, Category>, skipped: Set<String>): List<Payment> {
        val rows = plan.sorted.map { it to it.category!! } +
            plan.unclear.mapNotNull { r -> chosen[r.key]?.let { r to it } } +
            plan.duplicates.filterNot { it.key in skipped }.map { it to it.category!! }
        return rows.map { (r, cat) ->
            Payment(0, r.merchant, r.amountSen, cat, LocalDateTime.of(r.date, java.time.LocalTime.NOON), "", PaymentSource.Statement)
        }
    }

    private fun sen(amount: Double): Long = BigDecimal(amount.toString()).movePointRight(2).toLong()
}

/** The design's promise: never keep wallet ID or phone number. Applied to everything we store. */
object Privacy {
    private val phone = Regex("""(?:\+?6?01\d[- ]?\d{3,4}[- ]?\d{4})""")
    private val longNumber = Regex("""\b\d{10,}\b""") // wallet / account IDs

    fun cleanMerchant(raw: String): String =
        raw.replace(phone, "").replace(longNumber, "").replace(Regex("\\s{2,}"), " ").trim().ifBlank { "Payment" }
}

/** Hand-off between the import screens (Add → Reading → Review / Couldn't read). */
object ImportSession {
    init {
        com.simplify.app.data.session.AccountSessionEffects.register {
            pendingUri = null; plan = null; failedFile = ""; failedKind = Kind.Statement
        }
    }
    enum class Kind { Statement, Screenshot }

    /** Set by Add just before opening Reading. */
    var pendingUri: Uri? = null
    var plan: ImportPlan? = null
    var failedFile: String = ""
    var failedKind: Kind = Kind.Statement
}

/** One-shot prefill for Quick add (from a screenshot). Taken once, then gone. */
object QuickAddPrefill {
    init { com.simplify.app.data.session.AccountSessionEffects.register { pending = null } }
    data class Prefill(val merchant: String, val amountSen: Long?, val category: Category?, val time: LocalDateTime?,
        val note: String = "", val kind: com.simplify.app.data.model.PaymentKind = com.simplify.app.data.model.PaymentKind.Expense,
        val source: PaymentSource = PaymentSource.Screenshot)

    private var pending: Prefill? = null

    fun set(p: Prefill) { pending = p }

    fun take(): Prefill? = pending.also { pending = null }
}
