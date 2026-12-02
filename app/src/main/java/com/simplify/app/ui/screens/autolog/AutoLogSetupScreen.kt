package com.simplify.app.ui.screens.autolog

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import com.simplify.app.data.session.SessionStore
import com.simplify.app.data.session.SessionMode
import com.simplify.app.ui.components.WarningCallout
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.data.model.Category
import com.simplify.app.ui.components.BottomActionBar
import com.simplify.app.ui.components.Illustration
import com.simplify.app.ui.components.IllustrationLabel
import com.simplify.app.ui.components.NoteBox
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.SetupStepRow
import com.simplify.app.ui.components.StepState
import com.simplify.app.ui.components.TransactionRow
import com.simplify.app.ui.theme.SimplifyTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The five setup steps, in order. */
enum class SetupStep { NotificationAccess, Battery, TngNotifications, Widget, TryIt }

class AutoLogSetupViewModel : ViewModel() {
    private val _step = MutableStateFlow(0)

    /** Index of the current step; [SetupStep.entries].size when all are done. */
    val step: StateFlow<Int> = _step.asStateFlow()

    fun next() { _step.value = (_step.value + 1).coerceAtMost(SetupStep.entries.size) }

    /**
     * Step 5's "Send a test notification". Wired to the real notification path in step 5
     * (fake TNG notification → NotificationListenerService → parse → save → "Saved RM x").
     * Until then it completes the step with the design's example payment.
     */
    fun sendTestNotification() = next()
}

@Composable
fun AutoLogSetupRoute(onBack: () -> Unit, onDone: () -> Unit, viewModel: AutoLogSetupViewModel = viewModel()) {
    val session by SessionStore.session.collectAsStateWithLifecycle()
    if (session.mode != SessionMode.Demo) {
        ScreenScaffold(topBar = { ScreenHeader(stringResource(R.string.setup_title), onBack = onBack) }) {
            WarningCallout(AnnotatedString(stringResource(R.string.automatic_features_unavailable)))
        }
        return
    }
    val step by viewModel.step.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = SimplifyTheme.colors
    val done = step >= SetupStep.entries.size

    fun open(action: String) {
        try {
            context.startActivity(Intent(action))
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    val defs = listOf(
        Triple(R.string.setup_1_title, R.string.setup_1_desc, R.string.setup_1_action),
        Triple(R.string.setup_2_title, R.string.setup_2_desc, R.string.setup_2_action),
        Triple(R.string.setup_3_title, R.string.setup_3_desc, R.string.setup_3_action),
        Triple(R.string.setup_4_title, R.string.setup_4_desc, R.string.setup_4_action),
        Triple(R.string.setup_5_title, R.string.setup_5_desc, R.string.setup_5_action),
    )

    ScreenScaffold(
        topBar = { ScreenHeader(stringResource(R.string.setup_title), subtitle = stringResource(R.string.setup_meta), onBack = onBack) },
        bottomBar = {
            BottomActionBar {
                if (done) PrimaryButton(stringResource(R.string.setup_go_summary), onDone, Modifier.weight(1f))
                else SecondaryButton(stringResource(R.string.setup_skip), onDone, Modifier.weight(1f), height = 50.dp)
            }
        },
    ) {
        Illustration(
            R.drawable.illus_autolog,
            Modifier.padding(top = 14.dp).align(Alignment.CenterHorizontally),
            labels = listOf(IllustrationLabel("RM", x = 59f, y = 42.4f, size = 6f)), // design: 7 units of Georgia-fallback width; Alfa runs wider
        )
        Column(Modifier.padding(top = 4.dp)) {
            SetupStep.entries.forEachIndexed { i, s ->
                val (title, desc, action) = defs[i]
                val state = when {
                    i < step -> StepState.Done
                    i == step -> StepState.Now
                    else -> StepState.Waiting
                }
                SetupStepRow(
                    number = "%02d".format(i + 1),
                    title = stringResource(title),
                    description = stringResource(desc),
                    state = state,
                    statusLabel = stringResource(
                        when (state) {
                            StepState.Done -> R.string.step_done
                            StepState.Now -> R.string.step_now
                            StepState.Waiting -> R.string.step_next
                        }
                    ),
                    actionLabel = stringResource(action),
                    onAction = {
                        when (s) {
                            SetupStep.NotificationAccess -> open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            SetupStep.Battery -> open(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                            else -> Unit
                        }
                        if (s == SetupStep.TryIt) viewModel.sendTestNotification() else viewModel.next()
                    },
                    divider = i < SetupStep.entries.lastIndex,
                )
            }
        }
        if (done) {
            NoteBox(Modifier.padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(
                    stringResource(R.string.setup_it_works),
                    style = SimplifyTheme.type.amountStrong.copy(fontSize = SimplifyTheme.type.sectionTitle.fontSize),
                    color = c.text,
                )
                TransactionRow("Mamak Ali Corner", Category.Food, "6.50", meta = "24 NOV │ FOOD", divider = false, showTile = false)
            }
        }
        Text(stringResource(R.string.setup_privacy), style = SimplifyTheme.type.bodySmall, color = c.textSecondary, modifier = Modifier.padding(top = 16.dp))
        Spacer(Modifier.height(16.dp))
    }
}
