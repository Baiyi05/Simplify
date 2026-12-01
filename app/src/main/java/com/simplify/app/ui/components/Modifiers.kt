package com.simplify.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simplify.app.ui.theme.SimplifyTheme

/** Square dashed outline, drawn inside the bounds (CSS `border: 1.5px dashed`). */
fun Modifier.dashedBorder(width: Dp, color: Color, dash: Dp = 4.dp, gap: Dp = 3.dp): Modifier =
    drawWithCache {
        val w = width.toPx()
        val stroke = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), gap.toPx())))
        onDrawWithContent {
            drawContent()
            drawRect(color, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = stroke)
        }
    }

enum class DividerTone { Rule, Ink }

/**
 * Dashed horizontal rule. [DividerTone.Rule] (tan) between list rows,
 * [DividerTone.Ink] inside receipts and under day headers.
 */
@Composable
fun DashedDivider(
    modifier: Modifier = Modifier,
    tone: DividerTone = DividerTone.Rule,
    thickness: Dp = SimplifyTheme.sizes.hairline,
) {
    val color = when (tone) {
        DividerTone.Rule -> SimplifyTheme.colors.divider
        DividerTone.Ink -> SimplifyTheme.colors.borderStrong
    }
    val sizes = SimplifyTheme.sizes
    Canvas(modifier.fillMaxWidth().height(thickness).clearAndSetSemantics { }) {
        val y = size.height / 2
        drawLine(
            color, Offset(0f, y), Offset(size.width, y), strokeWidth = size.height,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(sizes.dash.toPx(), sizes.dashGap.toPx())),
        )
    }
}
