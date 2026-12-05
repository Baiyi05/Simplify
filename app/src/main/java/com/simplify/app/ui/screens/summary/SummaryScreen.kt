package com.simplify.app.ui.screens.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import com.simplify.app.ui.components.TransactionRow
import com.simplify.app.util.Money
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.ui.components.BrandMeta
import com.simplify.app.ui.components.BrandTopBar
import com.simplify.app.ui.components.CheckerPanel
import com.simplify.app.ui.components.EmptySummaryCard
import com.simplify.app.ui.components.HelpButton
import com.simplify.app.ui.components.Illustration
import com.simplify.app.ui.components.LinkRow
import com.simplify.app.ui.components.PlainIconButton
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ReceiptSheet
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.SelectChip
import com.simplify.app.ui.components.SpentSummaryCard
import com.simplify.app.ui.components.SummaryStat
import com.simplify.app.ui.components.WarningCallout
import com.simplify.app.ui.components.boldLead
import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import com.simplify.app.ui.motion.LocalReceiptPrint
import com.simplify.app.ui.motion.rememberReceiptPrint
import com.simplify.app.ui.theme.SimplifyTheme
import java.time.YearMonth

/** Where the Summary tab can send the user. */
data class SummaryActions(
    val openSettings: () -> Unit,
    val openBudget: () -> Unit,
    val openAsk: () -> Unit,
    val openLastWeek: () -> Unit,
    val openAutoLogSetup: () -> Unit,
    val openImport: () -> Unit,
    val openPayment: (Long) -> Unit,
)

@Composable
fun SummaryRoute(
    actions: SummaryActions,
    bottomBar: @Composable () -> Unit,
    viewModel: SummaryViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val finding by viewModel.detective.collectAsStateWithLifecycle()
    SummaryScreen(state, actions, bottomBar, onSelectMonth = viewModel::selectMonth, finding = finding)
}

@Composable
fun SummaryScreen(
    state: SummaryUiState,
    actions: SummaryActions,
    bottomBar: @Composable () -> Unit,
    onSelectMonth: (YearMonth) -> Unit,
    finding: SpendingFinding? = null,
) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    var monthSheet by rememberSaveable { mutableStateOf(false) }
    var autoLogSheet by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    // A new demo state or month starts at the top, so the month title is always seen first.
    var shownKey by rememberSaveable { mutableStateOf(state.contentKey) }
    LaunchedEffect(state.contentKey) {
        if (state.contentKey != shownKey) {
            shownKey = state.contentKey
            scroll.scrollTo(0)
        }
    }

    // The receipt "prints" on first open and on month change (ui/motion).
    val print = rememberReceiptPrint(state.monthTitle)
    // The stamp thumps only when the budget state really changed for the month on show
    // (e.g. after adding a payment), not on open or month change. Saved across tab switches.
    val stampKey = (state as? SummaryUiState.Content)?.let { "${it.selectedMonth}|${it.status.level}" }
    var seenStamp by rememberSaveable { mutableStateOf<String?>(null) }
    var thumpToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(stampKey) {
        val before = seenStamp
        seenStamp = stampKey
        if (before != null && stampKey != null && before != stampKey && before.substringBefore('|') == stampKey.substringBefore('|')) thumpToken++
    }

    ScreenScaffold(
        statusBarOnGreen = true,
        topBar = {
            BrandTopBar {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandMeta(
                        pluralStringResource(R.plurals.summary_header_payment_count, state.paymentCount, state.headerMonth, state.paymentCount),
                        Modifier.weight(1f, fill = false).clickable(role = Role.Button) { monthSheet = true }.heightIn(min = 44.dp).wrapContentHeight()
                            .semantics { contentDescription = "Change month" },
                    )
                    PlainIconButton(
                        R.drawable.ic_settings, stringResource(R.string.settings_and_privacy), actions.openSettings,
                        tint = c.onHeader, modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        },
        bottomBar = bottomBar,
        scrollState = scroll,
    ) {
        CompositionLocalProvider(LocalReceiptPrint provides print) {
        // Title row. Drawn over the receipt, which prints out from under it.
        Row(
            Modifier.fillMaxWidth().zIndex(1f).background(c.background).padding(vertical = SimplifyTheme.spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(state.monthTitle, style = t.screenTitle, color = c.heading, modifier = Modifier.weight(1f)
                .clickable(role = Role.Button) { monthSheet = true }.semantics { heading() })
            SecondaryButton(stringResource(R.string.summary_month_button), { monthSheet = true })
        }

        val currentFinding = finding?.takeIf { YearMonth.from(it.end) == state.selectedMonth }
        when (state) {
            is SummaryUiState.Content -> Content(state, actions, thumpToken, currentFinding)
            is SummaryUiState.FirstRun -> {
                FirstRun(state, actions, onWhatIsAutoLog = { autoLogSheet = true })
                currentFinding?.let { DetectiveCard(it, actions) }
                if (state.payments.isNotEmpty()) {
                    SpendLog(state, actions.openPayment)
                    SectionHeader(stringResource(R.string.summary_where_it_went),
                        Modifier.padding(top = SimplifyTheme.spacing.xl),
                        trailing = { SecondaryButton(stringResource(R.string.summary_budget_button), actions.openBudget) })
                    CategoryShareChart(state.payments, state.selectedMonth)
                }
            }
        }
        }
    }

    if (monthSheet) {
        ReceiptSheet(onDismiss = { monthSheet = false }) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.month_sheet_title), style = t.dialogTitle, color = c.heading)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton("Previous", { onSelectMonth(state.selectedMonth.minusMonths(1)); monthSheet = false }, Modifier.weight(1f))
                SecondaryButton("Next", { onSelectMonth(state.selectedMonth.plusMonths(1)); monthSheet = false }, Modifier.weight(1f),
                    enabled = state.selectedMonth < state.months.maxOf { it.month })
            }
            Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.months.forEach { option ->
                    SelectChip(
                        option.label,
                        selected = option.month == state.selectedMonth,
                        onClick = {
                            onSelectMonth(option.month)
                            monthSheet = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minHeight = 48.dp,
                    )
                }
            }
            }
        }
    }

    if (autoLogSheet) {
        ReceiptSheet(onDismiss = { autoLogSheet = false }) {
            Text(stringResource(R.string.summary_what_is_autolog), style = t.dialogTitle, color = c.heading)
            Text(stringResource(R.string.autolog_sheet_p1), style = t.body, color = c.text, modifier = Modifier.padding(top = 10.dp))
            Text(stringResource(R.string.autolog_sheet_p2), style = t.body, color = c.text, modifier = Modifier.padding(top = 10.dp))
            PrimaryButton(
                stringResource(R.string.summary_turn_on_autolog),
                {
                    autoLogSheet = false
                    actions.openAutoLogSetup()
                },
                Modifier.fillMaxWidth().padding(top = 18.dp),
            )
            SecondaryButton(stringResource(R.string.action_got_it), { autoLogSheet = false }, Modifier.fillMaxWidth().padding(top = 8.dp), height = 46.dp)
        }
    }
}

@Composable
private fun Content(state: SummaryUiState.Content, actions: SummaryActions, thumpToken: Int, finding: SpendingFinding?) {
    val s = SimplifyTheme.spacing
    SpentSummaryCard(
        title = stringResource(R.string.summary_spent_in, state.monthName),
        amount = state.amount,
        status = state.status,
        stats = state.stats.map { SummaryStat(it.value, statLabel(it.kind)) },
        modifier = Modifier.printsOut(),
        thumpToken = thumpToken,
    )
    finding?.let { DetectiveCard(it, actions) }
    SpendLog(state, actions.openPayment)

    SectionHeader(
        stringResource(R.string.summary_where_it_went),
        Modifier.padding(top = s.xl),
        trailing = { SecondaryButton(stringResource(R.string.summary_budget_button), actions.openBudget) },
    )
    CategoryShareChart(state.payments, state.selectedMonth, state.rows)

    state.callout?.let { callout ->
        WarningCallout(
            calloutText(callout),
            Modifier.padding(top = s.lg),
            actionLabel = stringResource(R.string.summary_ask_button),
            onAction = actions.openAsk,
        )
    }

    if (state.lastWeekRange != null) {
        LinkRow(
            stringResource(R.string.summary_last_week),
            actions.openLastWeek,
            Modifier.padding(top = s.lg),
            meta = state.lastWeekRange,
            value = state.lastWeekAmount,
        )
    }
    Spacer(Modifier.height(s.xl))
}

@Composable
private fun FirstRun(state: SummaryUiState.FirstRun, actions: SummaryActions, onWhatIsAutoLog: () -> Unit) {
    val c = SimplifyTheme.colors
    EmptySummaryCard(
        modifier = Modifier.printsOut(),
        title = stringResource(R.string.summary_spent_in, state.monthName),
        amount = state.amount,
        budgetLabel = stringResource(R.string.summary_budget_label),
        notSetLabel = stringResource(R.string.summary_not_set),
        budgetValue = state.budget,
        setBudgetLabel = stringResource(if (state.budget == null) R.string.summary_set_budget else R.string.summary_edit_budget),
        onSetBudget = actions.openBudget,
    )
    if (state.payments.isEmpty()) CheckerPanel(Modifier.padding(top = SimplifyTheme.spacing.xxxl, bottom = SimplifyTheme.spacing.xxxl)) {
        Illustration(R.drawable.illus_summary_empty, Modifier.align(Alignment.CenterHorizontally))
        Text(
            "No spending logged in ${state.monthName}.",
            style = SimplifyTheme.type.dialogTitle,
            color = c.heading,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp).semantics { heading() },
        )
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            PrimaryButton(stringResource(R.string.summary_turn_on_autolog), actions.openAutoLogSetup, Modifier.weight(1f))
            HelpButton(stringResource(R.string.summary_what_is_autolog), onWhatIsAutoLog)
        }
        SecondaryButton(stringResource(R.string.summary_bring_in_pdf), actions.openImport, Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@Composable
private fun SpendLog(state: SummaryUiState, onOpenPayment: (Long) -> Unit) {
    var visible by rememberSaveable(state.selectedMonth.toString()) { mutableIntStateOf(10) }
    SectionHeader("Spend log", Modifier.padding(top = SimplifyTheme.spacing.xl))
    val shown = state.payments.take(visible)
    shown.forEachIndexed { index, payment ->
        TransactionRow(payment.merchant, payment.category, Money.format(payment.amountSen),
            meta = payment.time.format(DateTimeFormatter.ofPattern("d MMM · HH:mm", Locale.ENGLISH)) + if (payment.splitGroup != null) " · Split part" else "",
            onClick = { onOpenPayment(payment.id) }, divider = index < shown.lastIndex)
    }
    if (visible < state.payments.size) SecondaryButton("Show more (${state.payments.size - visible})", { visible += 20 },
        Modifier.fillMaxWidth().padding(top = 10.dp))
    Spacer(Modifier.height(SimplifyTheme.spacing.xl))
}

/** The receipt slides down out of the slot under the header while it prints. */
@Composable
private fun Modifier.printsOut(): Modifier {
    val print = LocalReceiptPrint.current
    return graphicsLayer { translationY = -(1f - print.slide) * size.height }
}

@Composable
private fun statLabel(kind: StatKind): String = stringResource(
    when (kind) {
        StatKind.Left -> R.string.summary_stat_left
        StatKind.Over -> R.string.summary_stat_over
        StatKind.Budget -> R.string.summary_stat_budget
        StatKind.DaysLeft -> R.string.summary_stat_days_left
        StatKind.Payments -> R.string.summary_stat_payments
    }
)

@Composable
private fun calloutText(callout: CalloutUi): AnnotatedString = when (callout) {
    is CalloutUi.Note -> boldLead(callout.text)
    is CalloutUi.Near -> boldLead(
        stringResource(R.string.summary_near_lead, callout.percent),
        stringResource(R.string.summary_near_rest, callout.daysLeft, callout.perDayRm),
        separator = "",
    )
    is CalloutUi.Reached -> boldLead(
        stringResource(R.string.summary_reached_lead),
        stringResource(R.string.summary_reached_rest, callout.daysLeft),
        separator = "",
    )
    is CalloutUi.Over -> boldLead(
        stringResource(R.string.summary_over_lead, callout.overBy),
        stringResource(R.string.summary_over_rest, callout.daysLeft) + (callout.note?.let { " $it" } ?: ""),
        separator = "",
    )
}
