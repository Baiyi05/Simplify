package com.simplify.app.ui.screens.add

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplify.app.R
import com.simplify.app.ui.components.DashedDivider
import com.simplify.app.ui.components.DividerTone
import com.simplify.app.ui.components.HelpButton
import com.simplify.app.ui.components.OptionRow
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ReceiptSheet
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.StatusRow
import com.simplify.app.ui.components.TagStyle
import com.simplify.app.ui.theme.SimplifyTheme

data class AddActions(
    val openReading: () -> Unit,
    val openQuickAdd: () -> Unit,
    val openFailed: () -> Unit,
    val openSettings: () -> Unit,
)

@Composable
fun AddRoute(actions: AddActions, bottomBar: @Composable () -> Unit, viewModel: AddViewModel = viewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    var statementSheet by rememberSaveable { mutableStateOf(false) }

    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onStatementPicked(uri)
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.onScreenshotPicked(uri)
    }
    val launchPdf = { pickPdf.launch(arrayOf("application/pdf")) }
    val launchImage = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    // One-shot: navigation from this screen's results, and pick requests from other screens.
    LaunchedEffect(viewModel) {
        viewModel.events.flow.collect {
            when (it) {
                AddEvent.OpenReading -> actions.openReading()
                AddEvent.OpenQuickAdd -> actions.openQuickAdd()
                AddEvent.OpenFailed -> actions.openFailed()
            }
        }
    }
    LaunchedEffect(Unit) {
        AddRequests.events.flow.collect {
            when (it) {
                AddRequests.Request.PickPdf -> launchPdf()
                AddRequests.Request.PickScreenshot -> launchImage()
            }
        }
    }

    ScreenScaffold(
        topBar = { ScreenHeader(stringResource(R.string.add_title)) },
        bottomBar = bottomBar,
    ) {
        SectionHeader(stringResource(R.string.add_import_from_tng), Modifier.padding(top = 12.dp))
        OptionRow(
            R.drawable.ic_doc, stringResource(R.string.add_upload), stringResource(R.string.add_upload_meta), launchPdf,
            trailing = { HelpButton(stringResource(R.string.add_how_statement), { statementSheet = true }) },
        )
        OptionRow(
            R.drawable.ic_image, stringResource(R.string.add_screenshot),
            stringResource(if (s.readingScreenshot) R.string.add_screenshot_reading else R.string.add_screenshot_meta),
            launchImage,
        )
        OptionRow(
            R.drawable.ic_pencil, stringResource(R.string.add_type_it), stringResource(R.string.add_type_it_meta), actions.openQuickAdd,
            divider = false,
        )

        SectionHeader(stringResource(R.string.add_log_as_you_pay), Modifier.padding(top = 16.dp))
        StatusRow(
            R.drawable.ic_bell, stringResource(R.string.add_autolog),
            s.autoLogStatus ?: stringResource(if (s.autoLogOn) R.string.add_on else R.string.add_off),
            s.autoLogMeta ?: stringResource(R.string.add_autolog_meta, s.caught, s.lastCaughtMinutes),
            tagStyle = if (s.autoLogOn) TagStyle.Positive else TagStyle.Muted,
            divider = true,
            action = { SecondaryButton(stringResource(R.string.add_manage), actions.openSettings) },
        )
        if (s.widgetAdded) {
            StatusRow(R.drawable.ic_widget, stringResource(R.string.add_widget), stringResource(R.string.add_added), stringResource(R.string.add_widget_meta))
        }
    }

    if (statementSheet) {
        ReceiptSheet(onDismiss = { statementSheet = false }) {
            Text(stringResource(R.string.statement_sheet_title), style = t.dialogTitle, color = c.heading)
            Column(Modifier.padding(top = 10.dp)) {
                DashedDivider(tone = DividerTone.Ink)
                listOf(R.string.statement_step_1, R.string.statement_step_2, R.string.statement_step_3, R.string.statement_step_4)
                    .forEachIndexed { i, step ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("${i + 1}", style = t.buttonStrong.copy(fontWeight = FontWeight.Bold), color = c.heading, modifier = Modifier.width(14.dp))
                            Text(stringResource(step), style = t.buttonStrong.copy(fontWeight = FontWeight.Normal), color = c.text)
                        }
                    }
                DashedDivider(tone = DividerTone.Ink)
            }
            Text(stringResource(R.string.statement_sheet_note), style = t.body, color = c.text, modifier = Modifier.padding(top = 10.dp))
            PrimaryButton(stringResource(R.string.add_upload), { statementSheet = false; launchPdf() }, Modifier.fillMaxWidth().padding(top = 18.dp))
            SecondaryButton(stringResource(R.string.action_got_it), { statementSheet = false }, Modifier.fillMaxWidth().padding(top = 8.dp), height = 46.dp)
        }
    }
}
