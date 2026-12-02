package com.simplify.app.ui.screens.placeholder

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.simplify.app.R
import com.simplify.app.data.fake.FakePaymentRepository
import com.simplify.app.data.fake.FakePayments
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.screens.spending.SpendingToasts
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

/**
 * Add tab until batch C. Has one temporary button that does what finishing an import
 * will do (adds 11 October payments, shows the "imported" toast on Spending).
 */
@Composable
fun AddPlaceholder(onPreviewImport: () -> Unit, bottomBar: @Composable () -> Unit) {
    ScreenScaffold(
        topBar = { ScreenHeader(stringResource(R.string.tab_add)) },
        bottomBar = bottomBar,
    ) {
        Text(
            stringResource(R.string.coming_in_batch, "C"),
            style = SimplifyTheme.type.body,
            color = SimplifyTheme.colors.textSecondary,
            modifier = Modifier.padding(top = SimplifyTheme.spacing.xxxl),
        )
        SecondaryButton(
            stringResource(R.string.preview_import),
            {
                val batch = FakePayments.importSample()
                val undo = FakePaymentRepository.addAll(batch)
                SpendingToasts.imported(batch.size, batch.map { it.category }.distinct().size, undo)
                onPreviewImport()
            },
            Modifier.padding(top = SimplifyTheme.spacing.xxxl),
        )
    }
}
