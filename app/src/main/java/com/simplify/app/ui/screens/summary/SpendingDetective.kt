package com.simplify.app.ui.screens.summary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.simplify.app.data.ai.*
import com.simplify.app.data.model.*
import com.simplify.app.ui.components.*
import com.simplify.app.ui.screens.ask.AskRequests
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.util.Money
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToLong

data class SpendingFinding(val end: LocalDate, val report: WeekComparison, val evidence: List<Payment>)

fun detectSpending(payments: List<Payment>, end: LocalDate, budgets: BudgetBook, catalogue: List<CategoryOptionDto>): SpendingFinding? {
    val records = payments.filter { it.kind == PaymentKind.Expense && it.time.toLocalDate() in end.minusDays(13)..end }
    if (records.isEmpty()) return null
    val comparison = requireNotNull(comparedWeek(end.minusDays(6), payments, budgets, catalogue).comparison)
    return SpendingFinding(end, comparison, records.sortedByDescending { it.time })
}

@Composable
fun DetectiveCard(finding: SpendingFinding, actions: SummaryActions) {
    val t = SimplifyTheme.type
    val c = SimplifyTheme.colors
    val report = finding.report
    val start = finding.end.minusDays(6)
    var expanded by remember(finding.end) { mutableStateOf(false) }
    var filter by remember(finding) { mutableStateOf<String?>(null) }
    val delta = ((report.current - report.previous) * 100).roundToLong()
    val both = report.payments > 0 && report.previousPayments > 0
    fun change(value: Double) = (if (value > 0) "+" else "−") + "RM " + Money.format((abs(value) * 100).roundToLong())
    ReceiptCard(Modifier.padding(top = 16.dp)) {
        Text("SPENDING DETECTIVE", style = t.meta, color = c.primary)
        Text("$start – ${finding.end}", style = t.bodySmall, color = c.textSecondary)
        Text(if (!both) "RM ${Money.format((report.current * 100).roundToLong())} recorded"
            else if (delta == 0L) "Same total as the previous 7 days"
            else "RM ${Money.format(abs(delta))} ${if (delta > 0) "more" else "less"} than the prior 7 days",
            style = t.sectionTitle, color = c.heading)
        if (!both) Text("One period has no entries. There’s too little data to explain a trend.", style = t.bodySmall)
        else {
            val driver = report.categories.firstOrNull { if (delta < 0) it.delta < 0 else it.delta > 0 }
            if (driver != null) Text("${categoryLabel(Category(driver.name))}  ${change(driver.delta)}", style = t.body)
            Text("${report.payments} ${if (report.payments == 1) "payment" else "payments"} · previously ${report.previousPayments}", style = t.bodySmall)
        }
        TextLinkButton("See changes & records", { expanded = true }, chevron = true)
    }
    if (expanded) ReceiptSheet({ expanded = false }) {
        val shown = finding.evidence.filter { filter == null || it.category.name == filter }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("Spending detective", style = t.dialogTitle)
                Text("$start – ${finding.end} · RM ${Money.format((report.current * 100).roundToLong())}", style = t.body)
                Text("${start.minusDays(7)} – ${start.minusDays(1)} · RM ${Money.format((report.previous * 100).roundToLong())}", style = t.bodySmall)
                if (both) {
                    SectionHeader("Category changes · tap to filter")
                    report.categories.filter { it.delta != 0.0 }.forEach { d ->
                        TextLinkButton("${categoryLabel(Category(d.name))}  ${change(d.delta)}", { filter = d.name })
                    }
                    SectionHeader("Merchant changes")
                    report.merchants.filter { it.delta != 0.0 }.take(3).forEach { d ->
                        Text("${d.name}  ${change(d.delta)}", style = t.bodySmall)
                    }
                }
                if (report.unusual.isNotEmpty()) {
                    SectionHeader("Unusually large payments")
                    Text("At least 3× and RM20 above the previous week’s median.", style = t.bodySmall)
                    report.unusual.forEach { Text("${it.merchant} · RM ${Money.format((it.amount * 100).roundToLong())}", style = t.body) }
                }
                if (finding.evidence.any { it.needsTypeReview }) Text("Includes payments awaiting transfer review.", color = c.destructive, style = t.bodySmall)
                SecondaryButton("Ask AI about this change", {
                    expanded = false
                    AskRequests.events.send(AiRequestBuilder.weekQuestion("Explain the change from the previous seven days. Which purchases contributed most?", start))
                    actions.openAsk()
                }, Modifier.fillMaxWidth().padding(top = 8.dp))
                SectionHeader("Records · ${shown.size}")
                if (filter != null) TextLinkButton("Show all categories", { filter = null })
            }
            items(shown, key = { it.id }) { p ->
                Column(Modifier.fillMaxWidth().clickable { expanded = false; actions.openPayment(p.id) }.padding(vertical = 6.dp)) {
                    Text("${p.merchant} · RM ${Money.format(p.amountSen)}", style = t.amountSmall)
                    Text("${p.time.toLocalDate()} · ${categoryLabel(p.category)}", style = t.bodySmall)
                }
            }
        }
    }
}
