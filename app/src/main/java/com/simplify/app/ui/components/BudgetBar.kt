package com.simplify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import com.simplify.app.R
import com.simplify.app.ui.theme.BudgetLevel
import com.simplify.app.ui.theme.BudgetStatus
import com.simplify.app.ui.motion.LocalReceiptPrint
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.ui.theme.budgetBar
import com.simplify.app.ui.theme.summaryBar

enum class BudgetBarSize { Thin, Summary }

/**
 * Budget progress bar. Colour comes from [BudgetStatus.level] — the same value the
 * label and stamp use — so bar and words always agree. No shadow (bars never get one).
 *
 * [BudgetBarSize.Thin]: 6dp, sand track (category rows): tan / mustard / red.
 * [BudgetBarSize.Summary]: 12dp, outlined in green on receipt paper (Summary total):
 * green / mustard / red.
 */
@Composable
fun BudgetBar(
    status: BudgetStatus,
    modifier: Modifier = Modifier,
    size: BudgetBarSize = BudgetBarSize.Thin,
    /** Fill length; defaults to share of budget. Summary rows pass share of spending instead. */
    fraction: Float = status.barFraction,
) {
    val colors = SimplifyTheme.colors
    val sizes = SimplifyTheme.sizes
    val description = stringResource(R.string.budget_bar_description, status.percent, stringResource(status.level.label))
    val print = LocalReceiptPrint.current
    val frame = when (size) {
        BudgetBarSize.Thin -> Modifier.height(sizes.barCategory).background(colors.barTrack)
        BudgetBarSize.Summary -> Modifier
            .height(sizes.barSummary)
            .background(colors.surface)
            .border(sizes.border, colors.border)
    }
    Box(
        modifier
            .fillMaxWidth()
            .then(frame)
            .clearAndSetSemantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(status.barFraction, 0f..1f)
            }
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .graphicsLayer { scaleX = print.grow; transformOrigin = TransformOrigin(0f, 0.5f) } // grows from 0 on Summary
                .background(if (size == BudgetBarSize.Summary) colors.summaryBar(status.level) else colors.budgetBar(status.level))
        )
    }
}

/** The status in words, e.g. "92% · NEAR LIMIT". Colour follows the bar: red only when reached/over. */
@Composable
fun BudgetStatusLabel(status: BudgetStatus, modifier: Modifier = Modifier) {
    val colors = SimplifyTheme.colors
    val warn = status.level == BudgetLevel.LimitReached || status.level == BudgetLevel.Over
    Text(
        text = "${status.percent}% · " + stringResource(status.level.label).uppercase(),
        style = SimplifyTheme.type.amountSmall,
        color = if (warn) colors.warning else colors.text,
        modifier = modifier,
    )
}
