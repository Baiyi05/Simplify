package com.simplify.app.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.simplify.app.ui.theme.SimplifyTheme

/** Recoverable state for restored navigation whose local record/draft is gone. */
@Composable
fun UnavailableScreen(title: String, message: String, onBack: () -> Unit) {
    ScreenScaffold(topBar = { ScreenHeader(title, onBack = onBack) }) {
        NoteBox(Modifier.fillMaxWidth().padding(top = 18.dp)) {
            Text(message, style = SimplifyTheme.type.body, color = SimplifyTheme.colors.text)
        }
        PrimaryButton("Go back", onBack, Modifier.fillMaxWidth().padding(top = 18.dp))
    }
}
