package com.simplify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.ui.theme.hardShadow

/**
 * Receipt-paper card: zigzag bottom edge and, for the big receipt cards (Summary,
 * Budget, Welcome), the green hard receipt shadow.
 * [shadow] = false for small receipts that the design draws flat (AI answers).
 * [onGreen] uses the darker shadow for cards sitting on the green header (widget).
 *
 * The shadow is drawn behind the card (no extra layer, no blur), so long lists scroll smoothly.
 */
@Composable
fun ReceiptCard(
    modifier: Modifier = Modifier,
    shadow: Boolean = true,
    onGreen: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(
        start = SimplifyTheme.spacing.cardPadding,
        end = SimplifyTheme.spacing.cardPadding,
        top = SimplifyTheme.spacing.cardPaddingTop,
        bottom = SimplifyTheme.spacing.cardPaddingBottom,
    ),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = SimplifyTheme.shapes.receipt
    val hard = if (onGreen) SimplifyTheme.shadows.receiptOnGreen else SimplifyTheme.shadows.receipt
    Column(
        modifier
            .fillMaxWidth()
            .then(if (shadow) Modifier.hardShadow(hard, shape) else Modifier)
            .clip(shape)
            .background(SimplifyTheme.colors.surface)
            .padding(contentPadding),
        content = content,
    )
}

/**
 * Bottom sheet torn off a receipt (zigzag top edge), over an ink scrim.
 * Flat, like the design (no receipt shadow). Back gesture and tapping the scrim dismiss it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = SimplifyTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = SimplifyTheme.shapes.receiptTop,
        containerColor = c.surface,
        contentColor = c.text,
        tonalElevation = 0.dp,
        scrimColor = c.scrim,
        dragHandle = null,
    ) {
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 30.dp),
            content = content,
        )
    }
}

/**
 * Receipt line with a dotted leader: "LOGS TNG PAYMENTS FOR YOU ........ AUTO".
 * Read by TalkBack as "label, value"; the dots are skipped.
 */
@Composable
fun LeaderRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    val c = SimplifyTheme.colors
    val style = SimplifyTheme.type.receiptLine
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$label, $value" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.lg),
    ) {
        leading?.invoke()
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.sm)) {
            Text(label, style = style, color = c.text, maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
            Text(
                ".".repeat(80), style = style, color = c.textSecondary, maxLines = 1, softWrap = false,
                overflow = TextOverflow.Clip, modifier = Modifier.weight(1f).clearAndSetSemantics { },
            )
            Text(value, style = style, color = c.text, maxLines = 1, modifier = Modifier.clearAndSetSemantics { })
        }
    }
}
