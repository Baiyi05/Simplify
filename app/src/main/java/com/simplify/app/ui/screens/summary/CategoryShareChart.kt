package com.simplify.app.ui.screens.summary

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simplify.app.data.model.*
import com.simplify.app.ui.components.*
import com.simplify.app.ui.theme.BudgetLevel
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.util.Money
import java.time.YearMonth
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot

data class SpendingSlice(val category: Category, val sen: Long)
fun spendingSlices(payments: List<Payment>, month: YearMonth): List<SpendingSlice> = payments
    .filter { it.kind == PaymentKind.Expense && it.amountSen > 0 && YearMonth.from(it.time) == month }
    .groupBy { it.category }.map { SpendingSlice(it.key, it.value.sumOf { p -> p.amountSen }) }
    .sortedWith(compareByDescending<SpendingSlice> { it.sen }.thenBy { it.category.name })

private val chartColors = listOf(
    Color(0xFF225D4C), Color(0xFFE0B044), Color(0xFF648EA0), Color(0xFFA67A50),
    Color(0xFF91748F), Color(0xFF8A9361), Color(0xFF458A83), Color(0xFFB89066),
    Color(0xFF526F91), Color(0xFF9D8050), Color(0xFFB18BA3), Color(0xFF789981),
    Color(0xFF5B8085), Color(0xFF77705B),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryShareChart(payments: List<Payment>, month: YearMonth, budgetRows: List<CategoryRowUi> = emptyList()) {
    val slices = remember(payments, month) { spendingSlices(payments, month) }
    val total = slices.sumOf { it.sen }
    var chosen by rememberSaveable(month.toString()) { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable(month.toString()) { mutableStateOf(false) }
    val selected = slices.firstOrNull { it.category.name == chosen }
    val t = SimplifyTheme.type
    val c = SimplifyTheme.colors
    val labels = slices.map { categoryLabel(it.category) }
    fun percent(sen: Long) = String.format(Locale.US, "%.1f%%", if (total == 0L) 0.0 else sen * 100.0 / total)
    fun choose(id: String) { chosen = if (chosen == id) null else id }
    ReceiptCard(Modifier.testTag("category-share-chart")) {
        Text("SHARE OF SPENDING", style = t.meta, color = c.textSecondary)
        Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(240.dp).testTag("spending-donut")
                .semantics { contentDescription = "Spending chart. " + slices.mapIndexed { i, s ->
                    "${labels[i]} RM ${Money.format(s.sen)}, ${percent(s.sen)}"
                }.joinToString(". ") }
                .pointerInput(slices, chosen) {
                    detectTapGestures { point ->
                        val radius = minOf(size.width, size.height) / 2f
                        val dx = point.x - size.width / 2f
                        val dy = point.y - size.height / 2f
                        val distance = hypot(dx, dy)
                        if (distance < radius - 40.dp.toPx() || distance > radius || total == 0L) return@detectTapGestures
                        val angle = ((atan2(dy, dx) * 180 / Math.PI + 450) % 360).toFloat()
                        var cumulative = 0f
                        slices.firstOrNull {
                            cumulative += (it.sen.toDouble() / total * 360).toFloat()
                            angle < cumulative
                        }?.let { choose(it.category.name) }
                    }
                }) {
                val stroke = 28.dp.toPx()
                val inset = stroke / 2 + 4.dp.toPx()
                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                if (total == 0L) drawArc(c.surfaceSunken, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                var start = -90f
                slices.forEachIndexed { i, slice ->
                    val sweep = (slice.sen.toDouble() / total * 360).toFloat()
                    val gap = if (slices.size == 1) 0f else minOf(2f, sweep * 0.12f)
                    val active = selected?.category == slice.category
                    drawArc(chartColors[i % chartColors.size].copy(alpha = if (selected == null || active) 1f else 0.3f),
                        start + gap / 2, sweep - gap, false, Offset(inset, inset), arcSize,
                        style = Stroke(if (active) stroke + 5.dp.toPx() else stroke))
                    start += sweep
                }
            }
            Column(Modifier.width(158.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (selected == null) "Total spent" else labels[slices.indexOf(selected)],
                    style = t.bodySmall, color = c.textSecondary, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("RM ${Money.format(selected?.sen ?: total)}", style = t.amountStrong.copy(fontSize = 22.sp),
                    color = c.heading, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("chart-selected-amount"))
                Text(if (selected == null) month.toString() else percent(selected.sen),
                    style = t.meta, color = c.textSecondary)
            }
        }
        if (slices.isEmpty()) Text("No spending recorded for this month.", style = t.bodySmall)
        else {
            Text("Tap a slice or category to explore.", style = t.bodySmall, color = c.textSecondary)
            val visible = if (expanded) slices else slices.take(6)
            FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), maxItemsInEachRow = 2,
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                visible.forEachIndexed { i, slice ->
                    val active = selected?.category == slice.category
                    Row(Modifier.weight(1f).heightIn(min = 48.dp)
                        .background(if (active) c.surfaceSunken else Color.Transparent)
                        .selectable(active, role = Role.RadioButton, onClick = { choose(slice.category.name) })
                        .padding(6.dp).testTag("chart-category-${slice.category.name}"),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(Modifier.size(10.dp).background(chartColors[i % chartColors.size]))
                        Column(Modifier.weight(1f)) {
                            Text(labels[i], style = t.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${Money.format(slice.sen)} · ${percent(slice.sen)}", style = t.meta, color = c.textSecondary)
                        }
                    }
                }
                if (visible.size % 2 == 1) Spacer(Modifier.weight(1f))
            }
            if (slices.size > 6) TextLinkButton(if (expanded) "Show fewer categories" else "All ${slices.size} categories",
                { expanded = !expanded }, Modifier.padding(top = 8.dp))
            if (selected != null) {
                val status = budgetRows.firstOrNull { it.category == selected.category }?.status
                if (status != null && status.level != BudgetLevel.OnTrack) {
                    val text = when (status.level) {
                        BudgetLevel.NearLimit -> "${status.percent}% of category budget used"
                        BudgetLevel.LimitReached -> "Category budget reached"
                        BudgetLevel.Over -> "Over category budget"
                        else -> ""
                    }
                    Text(text, style = t.bodySmall, color = if (status.level == BudgetLevel.NearLimit) c.text else c.warning,
                        modifier = Modifier.padding(top = 8.dp))
                }
                TextLinkButton("Show total", { chosen = null }, Modifier.padding(top = 6.dp))
            }
        }
    }
}
