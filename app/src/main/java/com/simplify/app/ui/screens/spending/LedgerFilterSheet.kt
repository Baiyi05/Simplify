package com.simplify.app.ui.screens.spending

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.simplify.app.data.model.PaymentKind
import com.simplify.app.data.repo.Accounts
import com.simplify.app.ui.components.*
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.util.Money

@Composable
fun LedgerFilterSheet(initial: LedgerFilters, onDismiss: () -> Unit, onApply: (LedgerFilters) -> Unit) {
    var filters by remember { mutableStateOf(initial) }
    var min by remember { mutableStateOf(initial.minSen?.let { Money.format(it) }.orEmpty()) }
    var max by remember { mutableStateOf(initial.maxSen?.let { Money.format(it) }.orEmpty()) }
    var pick by remember { mutableStateOf<Boolean?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val options = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
    ReceiptSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Text("Find transactions", style = SimplifyTheme.type.dialogTitle)
            PickerField(filters.from?.toString() ?: "From · any date", { pick = true }, "Filter start date", Modifier.padding(top = 12.dp))
            PickerField(filters.to?.toString() ?: "To · any date", { pick = false }, "Filter end date", Modifier.padding(top = 8.dp))
            SecondaryButton("Clear dates", { filters = filters.copy(from = null, to = null) }, Modifier.padding(top = 8.dp))
            SimplifyTextField(min, { min = it }, label = "Minimum amount (RM)", keyboardOptions = options)
            SimplifyTextField(max, { max = it }, label = "Maximum amount (RM)", keyboardOptions = options)
            SecondaryButton("All transaction types", { filters = filters.copy(kind = null) }, Modifier.fillMaxWidth().padding(top = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { PaymentKind.entries.forEach { kind ->
                SelectChip(kind.name, filters.kind == kind, { filters = filters.copy(kind = kind) }, Modifier.weight(1f))
            } }
            SecondaryButton("All categories", { filters = filters.copy(category = null) }, Modifier.fillMaxWidth().padding(top = 12.dp))
            CategoryChips(filters.category, { filters = filters.copy(category = it) }, allowManage = false)
            error?.let { Text(it, color = SimplifyTheme.colors.destructive) }
            PrimaryButton("Apply filters", {
                fun amount(v: String) = if (v.trim().matches(Regex("0(?:\\.0{1,2})?"))) 0L else parseSen(v)
                val lo = amount(min); val hi = amount(max)
                val next = filters.copy(minSen = lo, maxSen = hi)
                if ((min.isNotBlank() && lo == null) || (max.isNotBlank() && hi == null)) error = "Enter valid amounts with up to two decimal places."
                else if (!next.valid()) error = "Start must be before end, and minimum must not exceed maximum."
                else onApply(next)
            }, Modifier.fillMaxWidth().padding(top = 12.dp))
            SecondaryButton("Reset all filters", { onApply(LedgerFilters()) }, Modifier.fillMaxWidth().padding(top = 8.dp))
        }
    }
    pick?.let { start -> DateOnlyPicker((if (start) filters.from else filters.to) ?: Accounts.current.today(), {
        filters = if (start) filters.copy(from = it) else filters.copy(to = it); pick = null
    }, { pick = null }) }
}
