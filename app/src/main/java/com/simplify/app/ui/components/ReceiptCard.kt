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
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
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
        val gap = SimplifyTheme.spacing.sm
        // The value always shows in full, with at least a short leader; on narrow screens
        // the label steps down in size instead.
        Layout(
            contents = listOf(
                {
                    BasicText(
                        label, Modifier.clearAndSetSemantics { }, style = style.copy(color = c.text),
                        maxLines = 1, softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
                    )
                },
                {
                    Text(
                        ".".repeat(80), style = style, color = c.textSecondary, maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Clip, modifier = Modifier.clearAndSetSemantics { },
                    )
                },
                { Text(value, style = style, color = c.text, maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics { }) },
            ),
            modifier = Modifier.weight(1f),
        ) { (labelM, dotsM, valueM), constraints ->
            val w = constraints.maxWidth
            val g = gap.roundToPx()
            val v = valueM.first().measure(Constraints())
            val l = labelM.first().measure(Constraints(maxWidth = (w - v.width - 2 * g - MIN_LEADER.roundToPx()).coerceAtLeast(0)))
            val d = dotsM.first().measure(Constraints.fixedWidth((w - v.width - l.width - 2 * g).coerceAtLeast(0)))
            // Line the three up on one baseline.
            val base = maxOf(l[FirstBaseline], d[FirstBaseline], v[FirstBaseline])
            val yl = base - l[FirstBaseline]
            val yd = base - d[FirstBaseline]
            val yv = base - v[FirstBaseline]
            val h = maxOf(yl + l.height, yd + d.height, yv + v.height)
            layout(w, h) {
                l.place(0, yl)
                d.place(l.width + g, yd)
                v.place(w - v.width, yv)
            }
        }
    }
}

private val MIN_LEADER = 16.dp
