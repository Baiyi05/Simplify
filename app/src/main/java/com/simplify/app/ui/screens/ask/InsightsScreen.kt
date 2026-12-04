package com.simplify.app.ui.screens.ask

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.ui.components.BottomActionBar
import com.simplify.app.ui.components.InsightRow
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.StatRow
import com.simplify.app.ui.components.SummaryStat
import com.simplify.app.ui.components.WarningCallout
import com.simplify.app.ui.components.WeekBarChart
import com.simplify.app.ui.components.boldLead
import com.simplify.app.ui.theme.SimplifyTheme

/** Last week: three numbers, day by day, and what Simplify AI noticed. */
@Composable
fun InsightsRoute(
    onBack: () -> Unit,
    onAskAboutWeek: (String) -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: InsightsViewModel = viewModel(),
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val w = s.week
    val question = viewModel.question(stringResource(R.string.week_question))

    ScreenScaffold(
        topBar = { ScreenHeader(stringResource(R.string.week_title), subtitle = w.range, onBack = onBack) },
        bottomBar = {
            Column {
                BottomActionBar(insets = false) {
                    PrimaryButton(stringResource(R.string.week_ask), { onAskAboutWeek(question) }, Modifier.weight(1f))
                }
                bottomBar()
            }
        },
    ) {
        StatRow(
            listOf(
                SummaryStat(w.spent, stringResource(R.string.week_spent)),
                SummaryStat(w.change, stringResource(R.string.week_vs)),
                SummaryStat(w.topDay, stringResource(R.string.week_top)),
            )
        )
        SectionHeader(stringResource(R.string.week_day_by_day), Modifier.padding(top = 14.dp))
        WeekBarChart(w.bars, stringResource(R.string.week_chart_cd, w.topDayName, w.topDay))

        SectionHeader(stringResource(R.string.week_noticed), Modifier.padding(top = 14.dp))
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            when {
                s.reading -> Text(stringResource(R.string.week_reading), style = SimplifyTheme.type.meta, color = SimplifyTheme.colors.textSecondary, modifier = Modifier.padding(vertical = 9.dp))
                s.failed -> WarningCallout(
                    boldLead(stringResource(R.string.ask_error_lead), stringResource(R.string.week_error_rest)),
                    actionLabel = stringResource(R.string.ask_retry),
                    onAction = viewModel::retry,
                )
                else -> s.notes!!.forEachIndexed { i, n -> InsightRow(n.category, n.text, divider = i < s.notes!!.lastIndex) }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
