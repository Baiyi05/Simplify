package com.simplify.app.ui.screens.placeholder

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.simplify.app.R
import com.simplify.app.ui.components.ScreenHeader
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.theme.SimplifyTheme

/** Stand-in for screens built in a later batch of step 3. Removed once all batches land. */
@Composable
fun ComingSoonScreen(
    title: String,
    batch: String,
    bottomBar: @Composable () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    ScreenScaffold(
        topBar = { ScreenHeader(title, onBack = onBack) },
        bottomBar = bottomBar,
    ) {
        Text(
            stringResource(R.string.coming_in_batch, batch),
            style = SimplifyTheme.type.body,
            color = SimplifyTheme.colors.textSecondary,
            modifier = Modifier.padding(top = SimplifyTheme.spacing.xxxl),
        )
    }
}
