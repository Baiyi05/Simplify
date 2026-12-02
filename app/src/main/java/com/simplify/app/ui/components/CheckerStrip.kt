package com.simplify.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.simplify.app.ui.theme.SimplifyTheme
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Green/cream checkerboard under the green header — the kopitiam floor tile.
 * Same tile as the design's repeating-conic-gradient: 6dp squares, top row starts
 * cream, so green sits top-right and bottom-left of each 12dp repeat.
 * The strip is 10dp tall, so the second row shows 4dp.
 */
@Composable
fun CheckerStrip(modifier: Modifier = Modifier) {
    val colors = SimplifyTheme.colors
    val sizes = SimplifyTheme.sizes
    Canvas(
        modifier
            .fillMaxWidth()
            .height(sizes.checkerHeight)
            .background(colors.checkerPaper) // opaque even before the first draw
            .clearAndSetSemantics { }
    ) { drawChecker(sizes.checkerTile.toPx() / 2, colors.checkerInk, colors.checkerPaper) }
}

/** Paints every square, green or cream, in whole pixels so there are no hairline seams. */
private fun DrawScope.drawChecker(cellPx: Float, ink: Color, paper: Color) {
    val cell = cellPx.roundToInt().coerceAtLeast(1).toFloat()
    clipRect {
        val cols = ceil(size.width / cell).toInt()
        val rows = ceil(size.height / cell).toInt()
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val color = if ((row + col) % 2 == 1) ink else paper
                drawRect(color, Offset(col * cell, row * cell), Size(cell, cell))
            }
        }
    }
}

/**
 * Cream panel framed by a band of checker tiles (first-run Summary).
 * Tan hairline outside, 14dp of checkerboard, then the cream inner panel.
 */
@Composable
fun CheckerPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = SimplifyTheme.colors
    val sizes = SimplifyTheme.sizes
    Column(
        modifier
            .fillMaxWidth()
            .border(sizes.hairline, colors.divider)
            .drawBehind { drawChecker(sizes.checkerTile.toPx() / 2, colors.checkerInk, colors.checkerPaper) }
            .padding(14.dp)
            .background(colors.background)
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 16.dp),
        content = content,
    )
}
