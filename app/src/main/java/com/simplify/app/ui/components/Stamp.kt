package com.simplify.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import com.simplify.app.ui.theme.BudgetLevel
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.ui.theme.stamp

/**
 * The round, rotated rubber stamp on the Summary receipt.
 *
 * Decoration only: it is hidden from TalkBack, so the screen must also say the
 * status in text (e.g. [BudgetStatusLabel]).
 *
 * Drawn like the design: 2dp ring, 3dp paper band, 1dp inner ring, words in the middle.
 * Text size is fixed (ignores the font-size setting) so the words stay inside the ring;
 * the readable status is the text label, which does scale.
 */
@Composable
fun Stamp(level: BudgetLevel, modifier: Modifier = Modifier) {
    val colors = SimplifyTheme.colors
    val sizes = SimplifyTheme.sizes
    val ink = colors.stamp(level)
    val gap = colors.stampGap
    val fontScale = LocalDensity.current.fontScale
    val style = SimplifyTheme.type.stamp.let { it.copy(fontSize = (it.fontSize.value / fontScale).sp) }

    Box(
        modifier
            .size(sizes.stamp)
            .rotate(rotationFor(level))
            .clearAndSetSemantics { }
            .drawBehind {
                val r = size.minDimension / 2
                val outer = sizes.borderHeavy.toPx()
                val band = 3.dp.toPx()
                val inner = sizes.hairline.toPx()
                drawCircle(ink.fill, r)
                drawCircle(ink.ink, r - outer / 2, style = Stroke(outer))
                drawCircle(gap, r - outer - band / 2, style = Stroke(band))
                drawCircle(ink.ink, r - outer - band - inner / 2, style = Stroke(inner))
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(level.stampText), style = style, color = ink.ink, textAlign = TextAlign.Center)
    }
}

/** Each state is stamped at a slightly different angle, as in the design. */
private fun rotationFor(level: BudgetLevel): Float = when (level) {
    BudgetLevel.OnTrack -> -10f
    BudgetLevel.NearLimit -> -8f
    BudgetLevel.LimitReached -> -11f
    BudgetLevel.Over -> -12f
}

@Preview(showBackground = true, backgroundColor = 0xFFFFFEF8)
@Composable
private fun StampPreview() {
    SimplifyTheme {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BudgetLevel.entries.forEach { Stamp(it) }
        }
    }
}
