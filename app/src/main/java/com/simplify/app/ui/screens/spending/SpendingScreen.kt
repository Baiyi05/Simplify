package com.simplify.app.ui.screens.spending

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import com.simplify.app.data.model.PaymentSource
import com.simplify.app.ui.screens.add.QuickAddPrefill
import com.simplify.app.util.Money
import androidx.compose.foundation.layout.Column
import com.simplify.app.ui.components.categoryLabel
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.ui.components.DayHeader
import com.simplify.app.ui.components.LazyScreenScaffold
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.SearchField
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.SelectChip
import com.simplify.app.ui.components.SimplifyToast
import com.simplify.app.ui.components.TransactionRow
import com.simplify.app.ui.components.boldLead
import com.simplify.app.ui.components.labelRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.itemsIndexed
import com.simplify.app.ui.motion.rememberFirstLoadWindow
import com.simplify.app.ui.motion.staggerIn
import com.simplify.app.ui.theme.SimplifyTheme
import kotlinx.coroutines.delay

/** How long a toast stays up when nothing is pressed (longer with TalkBack). */
private const val TOAST_MS = 6_000L

@Composable
fun SpendingRoute(
    onOpenPayment: (Long) -> Unit,
    onQuickAdd: () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: SpendingViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    var filtersOpen by remember { mutableStateOf(false) }
    var templatesOpen by remember { mutableStateOf(false) }
    val c = SimplifyTheme.colors

    // Toasts are one-shot events: received only while this screen is on display,
    // and dropped when it leaves, so they can't replay after switching tabs.
    LaunchedEffect(viewModel) { viewModel.receiveToasts() }
    DisposableEffect(viewModel) { onDispose { viewModel.onLeave() } }

    val a11y = LocalAccessibilityManager.current
    LaunchedEffect(toast?.id) {
        val t = toast ?: return@LaunchedEffect
        delay(a11y?.calculateRecommendedTimeoutMillis(TOAST_MS, containsIcons = true, containsText = true, containsControls = true) ?: TOAST_MS)
        viewModel.dismiss(t)
    }

    // Rows rise in one after another on the first load only (saved: not on every return).
    val firstLoad = rememberFirstLoadWindow()

    LazyScreenScaffold(
        topBar = {
            ScreenHeader(stringResource(R.string.spending_title)) {
                SecondaryButton(stringResource(R.string.spending_add), onQuickAdd)
            }
        },
        bottomBar = bottomBar,
        toast = { toast?.let { t -> SimplifyToast(toastText(t), onDismiss = { viewModel.dismiss(t) }, onAction = { viewModel.undo(t) }) } },
    ) {
        item(key = "search") {
            SearchField(state.query, viewModel::setQuery, stringResource(R.string.spending_search), Modifier.padding(top = 12.dp))
        }
        item(key = "filters") {
            Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(if (state.filters == LedgerFilters()) "Filters" else "Filters · active", { filtersOpen = true }, Modifier.weight(1f))
                    SecondaryButton("Templates & bills", { templatesOpen = true }, Modifier.weight(1f))
                }
                Text("${state.count} ${if (state.count == 1) "record" else "records"} · Spent RM ${Money.format(state.expenseSen)}", style = SimplifyTheme.type.bodyStrong, modifier = Modifier.padding(top = 10.dp))
                if (state.incomeSen > 0 || state.transferSen > 0) Text("Income RM ${Money.format(state.incomeSen)} · Transfers RM ${Money.format(state.transferSen)}", style = SimplifyTheme.type.bodySmall)
            }
        }
        if (state.items.isEmpty()) {
            item(key = "empty") {
                Text(stringResource(R.string.spending_none), style = SimplifyTheme.type.body, color = c.textSecondary, modifier = Modifier.padding(top = 24.dp))
            }
        }
        itemsIndexed(state.items, key = { _, it -> it.key }) { index, item ->
            Box(Modifier.staggerIn(index, enabled = firstLoad)) {
                when (item) {
                    is SpendingItem.Day -> DayHeader(
                        "${item.date} │ ${if (item.isToday) stringResource(R.string.spending_today) else item.weekday}",
                        "Spent RM ${item.total}",
                    )
                    is SpendingItem.Row -> TransactionRow(
                        item.merchant, item.category, item.amount,
                        onClick = { onOpenPayment(item.id) },
                        kind = item.kind,
                        meta = if (item.needsTypeReview) "${categoryLabel(item.category)} · Review type" else if (item.splitPart) "${categoryLabel(item.category)} · Split part" else if (item.kind != com.simplify.app.data.model.PaymentKind.Expense) item.kind.name else null,
                        divider = !item.lastOfDay,
                    )
                }
            }
        }
    }
    if (filtersOpen) LedgerFilterSheet(state.filters, { filtersOpen = false }, { viewModel.setFilters(it); filtersOpen = false })
    if (templatesOpen) TemplatesSheet({ templatesOpen = false }, { p ->
        QuickAddPrefill.set(QuickAddPrefill.Prefill(p.merchant, p.amountSen, p.category, p.time, p.note, p.kind, PaymentSource.Manual))
        templatesOpen = false; onQuickAdd()
    })

}

@Composable
private fun filterLabel(f: SpendingFilter) = stringResource(
    when (f) {
        SpendingFilter.All -> R.string.filter_all
        SpendingFilter.Food -> R.string.filter_food
        SpendingFilter.Transport -> R.string.filter_transport
        SpendingFilter.More -> R.string.filter_more
    }
)

@Composable
private fun toastText(t: SpendingToast) = when (t) {
    is SpendingToast.Saved -> boldLead(
        stringResource(R.string.toast_saved_lead, t.amount),
        stringResource(R.string.toast_saved_rest, com.simplify.app.ui.components.categoryLabel(t.category)),
    )
    is SpendingToast.Edited -> boldLead(stringResource(R.string.toast_edited_lead), stringResource(R.string.toast_edited_rest, t.merchant))
    is SpendingToast.Imported -> boldLead(
        stringResource(R.string.toast_imported_lead, t.count),
        stringResource(R.string.toast_imported_rest, t.categories),
    )
}
