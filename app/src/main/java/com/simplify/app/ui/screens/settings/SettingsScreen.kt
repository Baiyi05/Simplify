package com.simplify.app.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplify.app.data.ai.AiApiProvider
import com.simplify.app.ui.components.ToggleRow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.data.demo.DemoScenario
import com.simplify.app.data.demo.DemoScenarioStore
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.theme.SimplifyTheme

class SettingsViewModel : ViewModel() {
    private val _aiOffline = MutableStateFlow(AiApiProvider.fake.alwaysFail)
    val aiOffline: StateFlow<Boolean> = _aiOffline.asStateFlow()

    fun showScenario(scenario: DemoScenario) = DemoScenarioStore.set(scenario)

    /** Demo: make every Simplify AI call fail, to show the error screens. */
    fun setAiOffline(offline: Boolean) {
        AiApiProvider.fake.alwaysFail = offline
        _aiOffline.value = offline
    }
}

/**
 * Settings. Batch A builds only the Demo data section (needed to see every Summary
 * state); account, auto-log, privacy receipt and data sections come in batch E.
 */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onScenarioShown: () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    ScreenScaffold(
        topBar = { ScreenHeader(stringResource(R.string.settings_title), onBack = onBack) },
        bottomBar = bottomBar,
    ) {
        SectionHeader(stringResource(R.string.settings_demo_data), Modifier.padding(top = 18.dp))
        Text(
            stringResource(R.string.settings_demo_hint),
            style = t.bodySmall, color = c.textSecondary,
            modifier = Modifier.padding(bottom = SimplifyTheme.spacing.md),
        )
        val options = listOf(
            DemoScenario.OnTrack to R.string.demo_on_track,
            DemoScenario.NearLimit to R.string.demo_near_limit,
            DemoScenario.Over to R.string.demo_over,
            DemoScenario.FirstRun to R.string.demo_first_run,
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (scenario, label) ->
                        SecondaryButton(
                            stringResource(label),
                            {
                                viewModel.showScenario(scenario)
                                onScenarioShown()
                            },
                            Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        val aiOffline by viewModel.aiOffline.collectAsStateWithLifecycle()
        ToggleRow(
            stringResource(R.string.demo_ai_offline), aiOffline, viewModel::setAiOffline,
            Modifier.padding(top = 12.dp),
            supporting = stringResource(R.string.demo_ai_offline_hint),
        )
        Text(
            stringResource(R.string.settings_version),
            style = t.meta, color = c.textSecondary, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
        )
    }
}
