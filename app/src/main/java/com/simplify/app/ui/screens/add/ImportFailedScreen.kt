package com.simplify.app.ui.screens.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.ui.components.BottomActionBar
import com.simplify.app.ui.components.DashedDivider
import com.simplify.app.ui.components.Illustration
import com.simplify.app.ui.components.NoteBox
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.WarningCallout
import com.simplify.app.ui.components.boldLead
import com.simplify.app.ui.theme.SimplifyTheme
import java.util.Locale

/** "Couldn't read this file" — for a statement PDF or a screenshot. Nothing was saved. */
@Composable
fun ImportFailedRoute(
    onBack: () -> Unit,
    onChooseAnotherPdf: () -> Unit,
    onTryScreenshot: () -> Unit,
    onTurnOnAutoLog: () -> Unit,
) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val shot = ImportSession.failedKind == ImportSession.Kind.Screenshot

    ScreenScaffold(
        topBar = {
            ScreenHeader(
                stringResource(R.string.failed_title),
                subtitle = ImportSession.failedFile.uppercase(Locale.ENGLISH).ifBlank { null },
                onBack = onBack,
            )
        },
        bottomBar = {
            BottomActionBar {
                SecondaryButton(stringResource(R.string.failed_another_pdf), onChooseAnotherPdf, height = 50.dp)
                PrimaryButton(stringResource(R.string.failed_try_screenshot), onTryScreenshot, Modifier.weight(1f))
            }
        },
    ) {
        Illustration(R.drawable.illus_torn_statement, Modifier.padding(top = 14.dp).align(Alignment.CenterHorizontally))
        WarningCallout(
            if (shot) boldLead(stringResource(R.string.failed_shot_lead), stringResource(R.string.failed_shot_rest))
            else boldLead(stringResource(R.string.failed_pdf_lead), stringResource(R.string.failed_pdf_rest)),
            Modifier.padding(top = 10.dp),
        )

        SectionHeader(stringResource(R.string.failed_what_you_can_do), Modifier.padding(top = 18.dp))
        Tip(stringResource(R.string.failed_tip_email), stringResource(R.string.failed_tip_email_desc))
        DashedDivider()
        Tip(stringResource(R.string.failed_tip_screens), stringResource(R.string.failed_tip_screens_desc))

        Text(
            stringResource(R.string.failed_nothing_saved),
            style = t.bodySmall.copy(fontWeight = FontWeight.Bold), color = c.text,
            modifier = Modifier.padding(top = 14.dp),
        )
        NoteBox(Modifier.padding(top = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(painterResource(R.drawable.ic_bell), null, Modifier.size(20.dp), tint = c.heading)
                Text(stringResource(R.string.failed_autolog_note), style = t.bodySmall, color = c.text, modifier = Modifier.weight(1f))
                SecondaryButton(stringResource(R.string.failed_turn_on), onTurnOnAutoLog)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Tip(title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
        Text(title, style = SimplifyTheme.type.bodyStrong.copy(fontWeight = FontWeight.Bold), color = SimplifyTheme.colors.text)
        Text(description, style = SimplifyTheme.type.bodySmall, color = SimplifyTheme.colors.textSecondary, modifier = Modifier.padding(top = 3.dp))
    }
}
