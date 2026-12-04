package com.simplify.app.ui.screens.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.ui.components.BottomActionBar
import com.simplify.app.ui.components.CategoryChips
import com.simplify.app.ui.components.DashedDivider
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.Tag
import com.simplify.app.ui.components.TagStyle
import com.simplify.app.ui.components.TextLinkButton
import com.simplify.app.ui.components.TileSize
import com.simplify.app.ui.components.Toggle
import com.simplify.app.ui.components.TransactionRow
import com.simplify.app.ui.components.WarningCallout
import com.simplify.app.ui.components.boldLead
import com.simplify.app.ui.motion.rememberHaptics
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.util.Money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private fun day(d: LocalDate) = d.format(DAY).uppercase(Locale.ENGLISH)

/** Rows shown before "Show N more", as in the design. */
private const val SORTED_PREVIEW = 3

@Composable
fun ImportReviewRoute(onImported: () -> Unit, onCancel: () -> Unit, viewModel: ImportReviewViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.done.flow.collect { onImported() } }
    val haptics = rememberHaptics()
    val s = state
    if (s == null) {
        com.simplify.app.ui.components.UnavailableScreen("Import review", "This import is no longer available. Choose the statement again to continue.", onCancel)
        return
    }
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val plan = s.plan
    val cancel = { viewModel.cancel(); onCancel() }

    ScreenScaffold(
        topBar = {
            ScreenHeader(
                pluralStringResource(R.plurals.review_title, plan.total, plan.total),
                subtitle = stringResource(R.string.review_meta, plan.fileName.uppercase(Locale.ENGLISH), plan.toCheck),
                onBack = cancel,
            )
        },
        bottomBar = {
            BottomActionBar {
                SecondaryButton(stringResource(R.string.review_cancel), cancel, height = 50.dp)
                PrimaryButton(
                    if (s.missingCategory) stringResource(R.string.review_pick_first)
                    else pluralStringResource(R.plurals.review_import, s.importCount, s.importCount),
                    viewModel::import,
                    Modifier.weight(1f),
                    enabled = !s.missingCategory && !s.saving && s.importCount > 0,
                )
            }
        },
    ) {
        if (s.saveFailed) WarningCallout(androidx.compose.ui.text.AnnotatedString(stringResource(R.string.import_save_failed)))
        if (plan.toCheck > 0) {
            WarningCallout(
                boldLead(pluralStringResource(R.plurals.review_notice_lead, plan.toCheck, plan.toCheck), stringResource(R.string.review_notice_rest)),
                Modifier.padding(top = 12.dp),
            )
            SectionHeader(stringResource(R.string.review_needs_input), Modifier.padding(top = 12.dp))
        }

        plan.unclear.forEachIndexed { i, row ->
            Column(Modifier.padding(vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tag(stringResource(R.string.review_check), style = TagStyle.Accent, large = true)
                    Text(stringResource(R.string.review_unclear_meta, day(row.date)), style = t.meta, color = c.textSecondary)
                }
                Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(row.merchant, style = t.body, color = c.text)
                    Text("−" + Money.format(row.amountSen), style = t.amountStrong, color = c.text)
                }
                CategoryChips(
                    selected = s.chosen[row.key],
                    onSelect = { viewModel.choose(row.key, it) },
                    modifier = Modifier.padding(top = 8.dp),
                    groupLabel = stringResource(R.string.review_category_for, row.merchant),
                )
            }
            if (i < plan.unclear.lastIndex || plan.duplicates.isNotEmpty()) DashedDivider()
        }

        plan.duplicates.forEach { row ->
            val skip = row.key in s.skipped
            Column(Modifier.padding(vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Tag(stringResource(R.string.review_duplicate), style = TagStyle.Accent, large = true)
                    Text(stringResource(R.string.review_duplicate_meta, day(row.date)), style = t.meta, color = c.textSecondary)
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 5.dp)
                        .heightIn(min = SimplifyTheme.sizes.touchTarget)
                        .toggleable(skip, role = Role.Switch) { haptics.toggle(it); viewModel.setSkip(row.key, it) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        buildAnnotatedString {
                            append(row.merchant + " ")
                            withStyle(SpanStyle(color = c.textSecondary, fontSize = t.bodySmall.fontSize)) { append(stringResource(R.string.review_skip)) }
                        },
                        style = t.body, color = c.text, modifier = Modifier.weight(1f),
                    )
                    Toggle(skip)
                }
            }
        }

        SectionHeader(stringResource(R.string.review_sorted), Modifier.padding(top = 12.dp))
        val visible = if (s.showAll) plan.sorted else plan.sorted.take(SORTED_PREVIEW)
        visible.forEach { row ->
            TransactionRow(
                row.merchant, row.category!!, Money.format(row.amountSen),
                meta = stringResource(R.string.review_row_meta, day(row.date), com.simplify.app.ui.components.categoryLabel(row.category).uppercase(Locale.ENGLISH)), // "19 NOV │ FOOD" as in the design
                tileSize = TileSize.Feature,
            )
        }
        val hidden = plan.sorted.size - visible.size
        if (hidden > 0) TextLinkButton(stringResource(R.string.review_show_more, hidden), viewModel::showAll, chevron = true)
        Spacer(Modifier.height(12.dp))
    }
}
