package com.simplify.app.ui.screens.add

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.ui.components.BottomActionBar
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ProgressBarLarge
import com.simplify.app.ui.components.ReceiptSheet
import com.simplify.app.ui.components.SimplifyTextField
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.StepStatusRow
import com.simplify.app.ui.components.TehTarikIllustration
import com.simplify.app.ui.theme.SimplifyTheme
import java.util.Locale

@Composable
fun ImportReadingRoute(onReview: () -> Unit, onFailed: () -> Unit, onCancel: () -> Unit, viewModel: ImportReadingViewModel = viewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    LaunchedEffect(viewModel) {
        viewModel.events.flow.collect { if (it == ReadingEvent.Review) onReview() else onFailed() }
    }
    val shown by animateIntAsState(s.percent, SimplifyTheme.motion.standard(SimplifyTheme.motion.medium), label = "percent")
    val cancel = { viewModel.cancel(); onCancel() }

    ScreenScaffold(
        topBar = {
            ScreenHeader(
                stringResource(R.string.reading_title),
                subtitle = s.fileName.uppercase(Locale.ENGLISH) + if (s.pages > 0) " │ " + pluralStringResource(R.plurals.reading_pages, s.pages, s.pages) else "",
                onBack = cancel,
            )
        },
        bottomBar = { BottomActionBar { SecondaryButton(stringResource(R.string.reading_cancel), cancel, Modifier.weight(1f), height = 50.dp) } },
    ) {
        TehTarikIllustration(Modifier.padding(top = 18.dp).align(Alignment.CenterHorizontally))
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(stringResource(R.string.reading_finding), style = t.bodyMedium, color = c.textSecondary)
            Text("$shown%", style = t.amountLarge.copy(fontSize = t.amountLarge.fontSize * 40 / 42), color = c.heading)
        }
        ProgressBarLarge(shown / 100f, stringResource(R.string.reading_progress_cd, shown), Modifier.padding(top = 12.dp))

        SectionHeader(stringResource(R.string.reading_steps), Modifier.padding(top = 24.dp))
        val labels = listOf(
            if (s.pages > 0) pluralStringResource(R.plurals.reading_step_pages, s.pages, s.pages) else stringResource(R.string.reading_title),
            stringResource(R.string.reading_step_find),
            stringResource(R.string.reading_step_sort),
            stringResource(R.string.reading_step_privacy),
            stringResource(R.string.reading_step_delete),
        )
        androidx.compose.foundation.layout.Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            ReadStep.entries.forEach { step ->
                StepStatusRow(
                    labels[step.ordinal], s.stateOf(step),
                    stringResource(R.string.step_done), stringResource(R.string.step_now), stringResource(R.string.step_waiting),
                    divider = step != ReadStep.entries.last(),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    s.lock?.let { lock -> UnlockSheet(lock, viewModel::unlock, viewModel::onPasswordEdited, onDismiss = cancel) }
}

/**
 * "This statement is locked": the password is TNG's registered mobile number, typed any way.
 * It lives only in this sheet's memory (not saved across rotation) and goes straight to [onUnlock].
 */
@Composable
internal fun UnlockSheet(lock: LockState, onUnlock: (String) -> Unit, onEdited: () -> Unit, onDismiss: () -> Unit) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    var password by remember { mutableStateOf("") }
    val canUnlock = password.isNotBlank() && !lock.checking
    ReceiptSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        Text(stringResource(R.string.lock_title), style = t.dialogTitle, color = c.heading)
        Text(stringResource(R.string.lock_body), style = t.body, color = c.text, modifier = Modifier.padding(top = 8.dp))
        SimplifyTextField(
            password,
            { password = it; onEdited() },
            Modifier.fillMaxWidth().padding(top = 16.dp),
            label = stringResource(R.string.lock_field),
            error = if (lock.wrongPassword) stringResource(R.string.lock_wrong) else null,
            hint = stringResource(R.string.lock_hint),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onDone = { if (canUnlock) onUnlock(password) }),
        )
        PrimaryButton(
            stringResource(if (lock.checking) R.string.lock_unlocking else R.string.lock_unlock),
            { onUnlock(password) },
            Modifier.fillMaxWidth().padding(top = 18.dp),
            enabled = canUnlock,
        )
        Text(stringResource(R.string.lock_note), style = t.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 10.dp))
        }
    }
}
