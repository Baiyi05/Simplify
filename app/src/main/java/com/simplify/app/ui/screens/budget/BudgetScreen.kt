package com.simplify.app.ui.screens.budget

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.ui.components.BudgetBar
import com.simplify.app.ui.components.CategoryTile
import com.simplify.app.ui.components.ChipButton
import com.simplify.app.ui.components.DashedDivider
import com.simplify.app.ui.components.OneLineText
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.SimplifyTextField
import com.simplify.app.ui.components.SimplifyToast
import com.simplify.app.ui.components.Tag
import com.simplify.app.ui.components.TagStyle
import com.simplify.app.ui.components.TileSize
import com.simplify.app.ui.components.ToggleRow
import com.simplify.app.ui.components.boldLead
import com.simplify.app.ui.components.labelRes
import com.simplify.app.ui.theme.BudgetLevel
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.util.Money
import kotlinx.coroutines.delay

@Composable
fun BudgetRoute(bottomBar: @Composable () -> Unit, viewModel: BudgetViewModel = viewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val toast by viewModel.toast.collectAsStateWithLifecycle()
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val b = s.budget
    val focus = LocalFocusManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val permissions by com.simplify.app.platform.BudgetReminderRuntime.permissions.collectAsStateWithLifecycle()
    val session by com.simplify.app.data.session.SessionStore.session.collectAsStateWithLifecycle()
    val demo = session.mode == com.simplify.app.data.session.SessionMode.Demo
    val permissionRequest = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        com.simplify.app.platform.BudgetReminderRuntime.checkNow(context)
    }
    fun allowNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context,
                android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            permissionRequest.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        else try { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)) }
        catch (_: android.content.ActivityNotFoundException) { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS)) }
    }
    LaunchedEffect(Unit) { com.simplify.app.platform.BudgetReminderRuntime.init(context) }

    val a11y = LocalAccessibilityManager.current
    LaunchedEffect(toast?.id) {
        val tt = toast ?: return@LaunchedEffect
        delay(a11y?.calculateRecommendedTimeoutMillis(6_000, containsIcons = true, containsText = true, containsControls = true) ?: 6_000)
        viewModel.dismiss(tt)
    }
    DisposableEffect(viewModel) { onDispose { viewModel.onLeave() } }

    ScreenScaffold(
        topBar = { ScreenHeader(stringResource(R.string.budget_title)) },
        bottomBar = bottomBar,
        toast = {
            toast?.let { tt ->
                SimplifyToast(
                    boldLead(stringResource(R.string.budget_saved_lead), stringResource(R.string.budget_saved_rest, com.simplify.app.ui.components.categoryLabel(tt.category), Money.formatShort(tt.limitSen))),
                    onDismiss = { viewModel.dismiss(tt) },
                    onAction = { focus.clearFocus(); viewModel.undo(tt) },
                )
            }
        },
    ) {
        if (s.errors.persistence) com.simplify.app.ui.components.WarningCallout(
            androidx.compose.ui.text.AnnotatedString(stringResource(R.string.budget_save_failed)),
        )
        BudgetAmountField(
            b.monthlySen?.let { (it / 100).toString() }.orEmpty(), viewModel::typeMonthly,
            Modifier.padding(top = 12.dp),
            label = stringResource(R.string.budget_monthly),
            placeholder = stringResource(R.string.budget_monthly_hint),
            error = if (s.errors.monthly) stringResource(R.string.budget_invalid_amount) else null,
        )

        // Not assigned / all assigned / over — said in words.
        Row(
            Modifier.fillMaxWidth().heightIn(min = SimplifyTheme.sizes.touchTarget).padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val diff = b.unassignedSen
            when {
                diff == null -> Text(stringResource(R.string.budget_not_set_hint), style = t.bodySmall, color = c.textSecondary, modifier = Modifier.weight(1f))
                diff > 0 -> {
                    OneLineText(stringResource(R.string.budget_unassigned, Money.formatShort(diff)), t.amount.copy(fontWeight = t.amountStrong.fontWeight), c.text, Modifier.weight(1f))
                    ChipButton(stringResource(R.string.budget_add_to_other), { focus.clearFocus(); viewModel.addToOther() })
                }
                diff == 0L -> Tag(stringResource(R.string.budget_all_assigned, Money.formatShort(b.monthlySen ?: 0L)), style = TagStyle.Positive, large = true)
                else -> Tag(stringResource(R.string.budget_over_monthly, Money.formatShort(-diff)), style = TagStyle.Warning, large = true)
            }
        }

        SectionHeader(stringResource(R.string.budget_by_category), Modifier.padding(top = 8.dp))
        s.rows.forEachIndexed { i, row ->
            CategoryLimitRow(
                row = row,
                open = s.open == row.category,
                onToggle = { viewModel.toggle(row.category) },
                onType = { viewModel.typeLimit(row.category, it) },
                onMinus = { focus.clearFocus(); viewModel.step(row.category, -5_000) },
                onPlus = { focus.clearFocus(); viewModel.step(row.category, 5_000) },
                error = if (row.category in s.errors.categories) stringResource(R.string.budget_invalid_amount) else null,
            )
            if (i < s.rows.lastIndex) DashedDivider()
        }

        SectionHeader(stringResource(R.string.budget_notifications), Modifier.padding(top = 10.dp))
        Text(stringResource(if (demo) R.string.budget_notification_demo else R.string.budget_notification_schedule), style = t.bodySmall, color = c.textSecondary)
        ToggleRow(stringResource(R.string.budget_alert_80), s.settings.alertAt80, { on ->
            viewModel.setAlertAt80(on)
            if (on && !demo && !permissions.budget) allowNotifications()
        }, divider = true)
        ToggleRow(stringResource(R.string.budget_sunday), s.settings.sundaySummary, { on ->
            viewModel.setSundaySummary(on)
            if (on && !demo && !permissions.sunday) allowNotifications()
        })
        if (!demo && ((s.settings.alertAt80 && !permissions.budget) || (s.settings.sundaySummary && !permissions.sunday))) {
            Text(stringResource(R.string.budget_notification_blocked), style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp))
            com.simplify.app.ui.components.SecondaryButton(stringResource(R.string.budget_notification_allow), ::allowNotifications, Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** One category: tap to open its limit editor. Bar and tag follow the one budget rule. */
@Composable
private fun CategoryLimitRow(
    row: CategoryBudgetRow,
    open: Boolean,
    onToggle: () -> Unit,
    onType: (String) -> Unit,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    error: String? = null,
) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val turn by animateFloatAsState(if (open) 90f else 0f, SimplifyTheme.motion.standard(), label = "chev")
    val name = com.simplify.app.ui.components.categoryLabel(row.category)
    val flag = when (row.status?.level) {
        null, BudgetLevel.OnTrack -> null
        BudgetLevel.NearLimit -> stringResource(R.string.budget_pct_used, row.status.percent) to TagStyle.Outline
        BudgetLevel.LimitReached -> stringResource(R.string.budget_limit_reached) to TagStyle.Warning
        BudgetLevel.Over -> stringResource(R.string.budget_over) to TagStyle.Warning
    }
    Column {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = SimplifyTheme.sizes.listRowMin)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                .padding(vertical = 7.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CategoryTile(row.category, size = TileSize.Medium)
                OneLineText(name, t.bodyStrong, c.text, Modifier.weight(1f))
                if (flag != null) Tag(flag.first, style = flag.second)
                if (row.limitSen == null) Tag(stringResource(R.string.budget_no_limit), style = TagStyle.Muted)
                else Text(
                    stringResource(R.string.budget_spent_of, Money.wholeRm(row.spentSen), Money.wholeRm(row.limitSen)),
                    style = t.amount, color = c.text,
                )
                Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(16.dp).rotate(turn), tint = c.text)
            }
            row.status?.let { BudgetBar(it, Modifier.padding(top = 8.dp)) }
        }
        if (open) {
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BudgetAmountField(
                    row.limitSen?.let { (it / 100).toString() }.orEmpty(), onType, Modifier.weight(1f),
                    label = stringResource(R.string.budget_limit), emphasis = true,
                    placeholder = stringResource(R.string.budget_limit_hint),
                    error = error,
                )
                val minusCd = stringResource(R.string.budget_minus_cd)
                val plusCd = stringResource(R.string.budget_plus_cd)
                ChipButton(stringResource(R.string.budget_minus), onMinus, Modifier.semantics { contentDescription = minusCd }, enabled = row.limitSen != null)
                ChipButton(stringResource(R.string.budget_plus), onPlus, Modifier.semantics { contentDescription = plusCd })
            }
        }
    }
}

/** Update the text synchronously; Room emissions must not replace an active IME edit. */
@Composable
private fun BudgetAmountField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String,
    placeholder: String,
    error: String?,
    emphasis: Boolean = false,
) {
    var draft by rememberSaveable { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (!focused) draft = value
    }
    SimplifyTextField(
        draft, { text -> draft = text; onValueChange(text) }, modifier,
        label = label, placeholder = placeholder, error = error, emphasis = emphasis,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        inputModifier = Modifier.onFocusChanged { focused = it.isFocused },
    )
}
