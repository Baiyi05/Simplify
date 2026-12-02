package com.simplify.app.ui.screens.spending

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.data.model.Category
import com.simplify.app.ui.components.BottomActionBar
import com.simplify.app.ui.components.DateTimePickerDialogs
import com.simplify.app.ui.components.PickerField
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.SegmentedControl
import com.simplify.app.ui.components.SelectChip
import com.simplify.app.ui.components.SimplifyTextField
import com.simplify.app.ui.components.Tag
import com.simplify.app.ui.components.TagStyle
import com.simplify.app.ui.components.WarningCallout
import com.simplify.app.ui.components.boldLead
import com.simplify.app.ui.components.labelRes
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.util.Money
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val WHEN = DateTimeFormatter.ofPattern("EEE d MMM yyyy, h:mm a", Locale.ENGLISH)

fun formatWhen(t: LocalDateTime): String = t.format(WHEN)

@Composable
fun QuickAddRoute(onBack: () -> Unit, onSaved: () -> Unit, viewModel: QuickAddViewModel = viewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val t = SimplifyTheme.type
    val c = SimplifyTheme.colors
    var picking by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(viewModel) { viewModel.done.flow.collect { onSaved() } }

    ScreenScaffold(
        topBar = { ScreenHeader(stringResource(R.string.quick_title), onBack = onBack) },
        bottomBar = {
            BottomActionBar {
                PrimaryButton(
                    if (s.canSave) stringResource(R.string.quick_save, Money.format(s.amountSen!!))
                    else stringResource(R.string.quick_add_amount),
                    viewModel::save,
                    Modifier.weight(1f),
                    enabled = s.canSave,
                )
            }
        },
    ) {
        SimplifyTextField(
            s.text, viewModel::onText,
            Modifier.padding(top = 14.dp),
            label = stringResource(R.string.quick_say_it),
            placeholder = stringResource(R.string.quick_say_hint),
            emphasis = true,
            singleLine = false,
            minLines = 2,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
        )
        if (s.reading) {
            Text(
                stringResource(R.string.quick_reading), style = t.meta, color = c.textSecondary,
                modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (s.showAmountError) {
            WarningCallout(
                boldLead(stringResource(R.string.quick_no_amount_lead), stringResource(R.string.quick_no_amount_rest)),
                Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else if (s.readFailed) {
            WarningCallout(
                boldLead(stringResource(R.string.quick_ai_failed_lead), stringResource(R.string.quick_ai_failed_rest)),
                Modifier.padding(top = 10.dp),
            )
        }

        SectionHeader(stringResource(R.string.quick_details), Modifier.padding(top = 16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SimplifyTextField(
                s.amount, viewModel::onAmount, Modifier.weight(1f),
                label = stringResource(R.string.quick_amount),
                error = if (s.showAmountError) stringResource(R.string.quick_needed) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                labelTag = if (s.showAmountError) { { Tag(stringResource(R.string.quick_required), style = TagStyle.Warning, large = true) } } else null,
            )
            SimplifyTextField(
                s.merchant, viewModel::onMerchant, Modifier.weight(1f),
                label = stringResource(R.string.quick_merchant),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
        }

        DateBlock(
            time = s.time,
            choice = s.dateChoice,
            guessedFrom = s.guessedFrom,
            onChoice = { if (it == DateChoice.Picked) picking = true else viewModel.onDateChoice(it) },
            onOpenPicker = { picking = true },
            modifier = Modifier.padding(top = 12.dp),
        )

        SimplifyTextField(s.note, viewModel::onNote, Modifier.padding(top = 12.dp), label = stringResource(R.string.quick_note))

        SectionHeader(stringResource(R.string.quick_category), Modifier.padding(top = 16.dp))
        CategoryGrid(s.category, viewModel::onCategory)
        Spacer(Modifier.height(16.dp))
    }

    if (picking) {
        DateTimePickerDialogs(s.time, onPicked = { viewModel.onPicked(it); picking = false }, onDismiss = { picking = false })
    }
}

/** DATE label (+ CHECK when the time was guessed), Today / Yesterday / Pick date, the time, the guess note. */
@Composable
fun DateBlock(
    time: LocalDateTime,
    choice: DateChoice,
    guessedFrom: String?,
    onChoice: (DateChoice) -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = SimplifyTheme.type
    val c = SimplifyTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.quick_date).uppercase(), style = t.label, color = c.textSecondary)
            if (guessedFrom != null) Tag(stringResource(R.string.quick_check), style = TagStyle.Accent, large = true)
        }
        SegmentedControl(
            listOf(stringResource(R.string.date_today), stringResource(R.string.date_yesterday), stringResource(R.string.date_pick)),
            choice.ordinal,
            { onChoice(DateChoice.entries[it]) },
        )
        PickerField(formatWhen(time), onOpenPicker, stringResource(R.string.date_time_cd), emphasis = guessedFrom != null)
        if (guessedFrom != null) {
            Text(stringResource(R.string.quick_time_guessed, guessedFrom.uppercase()), style = t.amountSmall, color = c.text)
        }
    }
}

/** Pick-one category chips, two per row so every label fits on one line. */
@Composable
fun CategoryGrid(selected: Category, onSelect: (Category) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Category.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { cat ->
                    SelectChip(
                        stringResource(cat.labelRes), cat == selected, { onSelect(cat) },
                        Modifier.weight(1f), category = cat, minHeight = 48.dp,
                    )
                }
            }
        }
    }
}
