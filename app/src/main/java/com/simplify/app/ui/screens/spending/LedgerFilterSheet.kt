package com.simplify.app.ui.screens.spending

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.data.model.PaymentKind
import com.simplify.app.data.repo.Accounts
import com.simplify.app.ui.components.*
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.util.Money

/** Gap between sections, and between a section's label and its controls. */
private val SectionGap = 20.dp
private val LabelGap = 8.dp

@Composable
fun LedgerFilterSheet(initial: LedgerFilters, onDismiss: () -> Unit, onApply: (LedgerFilters) -> Unit) {
    var filters by remember { mutableStateOf(initial) }
    var min by remember { mutableStateOf(initial.minSen?.let { Money.format(it) }.orEmpty()) }
    var max by remember { mutableStateOf(initial.maxSen?.let { Money.format(it) }.orEmpty()) }
    var pick by remember { mutableStateOf<Boolean?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val options = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    fun amount(v: String) = if (v.trim().matches(Regex("0(?:\\.0{1,2})?"))) 0L else parseSen(v)
    // Inline checks while typing; Apply still runs the full validation below.
    val lo = amount(min)
    val hi = amount(max)
    val minError = if (min.isNotBlank() && lo == null) "Max 2 decimals" else null
    val maxError = when {
        max.isNotBlank() && hi == null -> "Max 2 decimals"
        lo != null && hi != null && lo > hi -> "Below min"
        else -> null
    }
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    ReceiptSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Find transactions", style = t.dialogTitle, modifier = Modifier.weight(1f).semantics { heading() })
                PlainIconButton(R.drawable.ic_close, "Close filters", onDismiss)
            }

            SheetLabel("Dates", Modifier.padding(top = SimplifyTheme.spacing.md))
            PickerField(filters.from?.toString() ?: "From · any date", { pick = true }, "Filter start date")
            PickerField(filters.to?.toString() ?: "To · any date", { pick = false }, "Filter end date", Modifier.padding(top = LabelGap))
            if (filters.from != null || filters.to != null) {
                SecondaryButton("Clear dates", { filters = filters.copy(from = null, to = null) }, Modifier.padding(top = LabelGap))
            }

            Row(Modifier.fillMaxWidth().padding(top = SectionGap), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SimplifyTextField(min, { min = it; error = null }, Modifier.weight(1f), label = "Min (RM)", placeholder = "0.00",
                    error = minError, keyboardOptions = options)
                SimplifyTextField(max, { max = it; error = null }, Modifier.weight(1f), label = "Max (RM)", placeholder = "Any",
                    error = maxError, keyboardOptions = options)
            }

            SheetLabel("Transaction type · pick one", Modifier.padding(top = SectionGap))
            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SelectChip("All", filters.kind == null, { filters = filters.copy(kind = null) }, Modifier.weight(0.8f), minHeight = 40.dp, compact = true)
                PaymentKind.entries.forEach { kind ->
                    SelectChip(kind.name, filters.kind == kind, { filters = filters.copy(kind = kind) }, Modifier.weight(1f), minHeight = 40.dp, compact = true)
                }
            }

            SheetLabel("Category · pick one", Modifier.padding(top = SectionGap))
            CategoryChips(filters.category, { filters = filters.copy(category = it) }, allowManage = false,
                groupLabel = "Category filter, pick one", onSelectAll = { filters = filters.copy(category = null) })

            error?.let { Text(it, style = t.bodySmall, color = c.destructive, modifier = Modifier.padding(top = SectionGap)) }
            PrimaryButton("Apply filters", {
                val next = filters.copy(minSen = lo, maxSen = hi)
                if ((min.isNotBlank() && lo == null) || (max.isNotBlank() && hi == null)) error = "Enter valid amounts with up to two decimal places."
                else if (!next.valid()) error = "Start must be before end, and minimum must not exceed maximum."
                else onApply(next)
            }, Modifier.fillMaxWidth().padding(top = SectionGap))
            SecondaryButton("Reset all filters", { onApply(LedgerFilters()) }, Modifier.fillMaxWidth().padding(top = LabelGap))
        }
    }
    pick?.let { start -> DateOnlyPicker((if (start) filters.from else filters.to) ?: Accounts.current.today(), {
        filters = if (start) filters.copy(from = it) else filters.copy(to = it); pick = null
    }, { pick = null }) }
}

/** Small UPPERCASE label over a group, like the text-field labels. */
@Composable
private fun SheetLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = SimplifyTheme.type.label, color = SimplifyTheme.colors.textSecondary,
        maxLines = 1, modifier = modifier.padding(bottom = LabelGap).semantics { heading() })
}
