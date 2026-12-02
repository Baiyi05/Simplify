package com.simplify.app.ui.screens.spending

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
            val label = stringResource(R.string.spending_filter)
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).semantics { contentDescription = label }.selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SpendingFilter.entries.forEach { f ->
                    SelectChip(filterLabel(f), state.filter == f, { viewModel.setFilter(f) }, Modifier.weight(1f))
                }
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
                        stringResource(R.string.rm_amount, item.total),
                    )
                    is SpendingItem.Row -> TransactionRow(
                        item.merchant, item.category, item.amount,
                        onClick = { onOpenPayment(item.id) },
                        divider = !item.lastOfDay,
                    )
                }
            }
        }
    }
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
        stringResource(R.string.toast_saved_rest, stringResource(t.category.labelRes)),
    )
    is SpendingToast.Edited -> boldLead(stringResource(R.string.toast_edited_lead), stringResource(R.string.toast_edited_rest, t.merchant))
    is SpendingToast.Imported -> boldLead(
        stringResource(R.string.toast_imported_lead, t.count),
        stringResource(R.string.toast_imported_rest, t.categories),
    )
}
