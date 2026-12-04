package com.simplify.app.ui.screens.spending

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.data.model.PaymentSource
import com.simplify.app.ui.components.BottomActionBar
import com.simplify.app.ui.components.ButtonKind
import com.simplify.app.ui.components.CategoryChips
import com.simplify.app.ui.components.CheckRow
import com.simplify.app.ui.components.ChipButton
import com.simplify.app.ui.components.ConfirmDialog
import com.simplify.app.ui.components.DateTimePickerDialogs
import com.simplify.app.ui.components.DisclosureRow
import com.simplify.app.ui.components.HardShadowButton
import com.simplify.app.ui.components.HeroAmount
import com.simplify.app.ui.components.OutlinedBox
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.SimplifyTextField
import com.simplify.app.ui.components.Tag
import com.simplify.app.ui.components.labelRes
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.util.Money
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val ROW_WHEN = DateTimeFormatter.ofPattern("EEE d MMM, h:mm a", Locale.ENGLISH)

@Composable
fun PaymentDetailRoute(onBack: () -> Unit, onDone: () -> Unit, viewModel: PaymentDetailViewModel = viewModel(), onQuickAdd: (() -> Unit)? = null) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.done.flow.collect { onDone() } }
    val s = state
    if (s == null) {
        com.simplify.app.ui.components.UnavailableScreen("Payment unavailable", "This payment was removed or is no longer in this account.", onBack)
        return
    }
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    var picking by rememberSaveable { mutableStateOf(false) }
    val categoryLabel = com.simplify.app.ui.components.categoryLabel(s.category)
    val source = stringResource(
        when (s.original.source) {
            PaymentSource.Statement -> R.string.detail_from_statement
            PaymentSource.AutoLog -> R.string.detail_auto
            PaymentSource.Screenshot -> R.string.detail_screenshot
            PaymentSource.Manual -> R.string.detail_manual
        }
    )

    ScreenScaffold(
        topBar = {
            ScreenHeader(
                s.original.merchant,
                subtitle = "${s.time.format(DAY).uppercase(Locale.ENGLISH)} │ ${categoryLabel.uppercase()} │ $source",
                onBack = onBack,
            )
        },
        bottomBar = {
            BottomActionBar {
                PrimaryButton(stringResource(R.string.detail_save), viewModel::save, Modifier.weight(1f), enabled = s.canSave)
            }
        },
    ) {
        if (s.saveFailed) com.simplify.app.ui.components.WarningCallout(
            androidx.compose.ui.text.AnnotatedString(stringResource(R.string.payment_save_failed)),
        )
        PaymentKindChips(s.kind, viewModel::onKind)
        if (s.original.needsTypeReview) Text("This TNG transfer may be a purchase or a move between your own accounts. Choose its type and save. Only Expense counts towards your budget.", style = t.bodySmall, color = c.textSecondary)
        SimplifyTextField(s.amount, viewModel::onAmount, Modifier.padding(top = 12.dp), label = "Amount (RM)",
            error = if (parseSen(s.amount) == null) "Enter a positive amount with up to two decimal places." else null,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
        SimplifyTextField(s.merchant, viewModel::onMerchant, Modifier.padding(top = 10.dp), label = "Merchant", error = if (s.merchant.isBlank()) "Merchant is required." else null)

        DisclosureRow(
            stringResource(R.string.detail_date), s.time.format(ROW_WHEN), s.dateOpen, viewModel::toggleDate,
            Modifier.padding(top = 8.dp),
        )
        if (s.dateOpen) {
            DateBlock(
                time = s.time, choice = s.dateChoice, guessedFrom = null,
                onChoice = { if (it == DateChoice.Picked) picking = true else viewModel.onDateChoice(it) },
                onOpenPicker = { picking = true },
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
        }

        SectionHeader(stringResource(R.string.quick_category), Modifier.padding(top = 12.dp))
        CategoryChips(s.category, viewModel::onCategory)

        if (s.askRule) {
            OutlinedBox(Modifier.padding(top = 10.dp)) {
                Text(
                    stringResource(R.string.detail_rule_question, s.original.merchant, categoryLabel),
                    style = t.bodyMedium.copy(fontWeight = FontWeight.Bold), color = c.text,
                )
                if (s.earlierCount > 0) {
                    CheckRow(
                        pluralStringResource(R.plurals.detail_rule_move, s.earlierCount, s.earlierCount, s.original.merchant, categoryLabel),
                        s.moveEarlier, viewModel::onMoveEarlier, Modifier.padding(top = 6.dp),
                    )
                }
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HardShadowButton(stringResource(R.string.detail_yes_always), { viewModel.onRule(RuleChoice.Always) }, kind = ButtonKind.Ink)
                    ChipButton(stringResource(R.string.detail_just_once), { viewModel.onRule(RuleChoice.JustOnce) })
                }
            }
        }
        if (s.ruleSaved) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Tag(stringResource(R.string.detail_rule_saved), large = true)
                Text(
                    stringResource(R.string.detail_rule_saved_text, s.original.merchant, categoryLabel) +
                        if (s.moveEarlier && s.earlierCount > 0) " " + pluralStringResource(R.plurals.detail_rule_moved, s.earlierCount, s.earlierCount) else "",
                    style = t.bodySmall, color = c.text, modifier = Modifier.weight(1f),
                )
            }
        }

        SimplifyTextField(s.note, viewModel::onNote, Modifier.padding(top = 14.dp), label = stringResource(R.string.quick_note),
            singleLine = false, maxLines = 4)
        PaymentTools(s.payment(), s.canSave, onCopy = onQuickAdd?.let { open -> {
            val p = s.payment()
            com.simplify.app.ui.screens.add.QuickAddPrefill.set(com.simplify.app.ui.screens.add.QuickAddPrefill.Prefill(
                p.merchant, p.amountSen, p.category, com.simplify.app.data.repo.Accounts.current.now(), p.note, p.kind, com.simplify.app.data.model.PaymentSource.Manual))
            open()
        } }, onSplit = if (s.payment() == s.original.copy(needsTypeReview = false)) viewModel::split else null)

        SectionHeader(stringResource(R.string.detail_danger), Modifier.padding(top = 14.dp))
        HardShadowButton(
            stringResource(R.string.detail_delete), { viewModel.askDelete(true) },
            Modifier.fillMaxWidth(), kind = ButtonKind.Destructive, icon = R.drawable.ic_delete,
        )
        Spacer(Modifier.height(16.dp))
    }

    if (picking) {
        DateTimePickerDialogs(s.time, onPicked = { viewModel.onPicked(it); picking = false }, onDismiss = { picking = false })
    }
    if (s.confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.detail_delete_title, s.original.merchant, Money.format(s.original.amountSen)),
            body = stringResource(R.string.detail_delete_body),
            confirmLabel = stringResource(R.string.detail_delete_confirm),
            dismissLabel = stringResource(R.string.detail_keep),
            onConfirm = viewModel::delete,
            onDismiss = { viewModel.askDelete(false) },
        )
    }
}
