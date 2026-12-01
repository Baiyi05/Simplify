package com.simplify.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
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
            .clearAndSetSemantics { }
    ) {
        // Whole pixels per square, so neighbouring squares never leave hairline seams.
        val cell = (sizes.checkerTile.toPx() / 2).roundToInt().coerceAtLeast(1).toFloat()
        drawRect(colors.checkerPaper)
        clipRect {
            val cols = ceil(size.width / cell).toInt()
            val rows = ceil(size.height / cell).toInt()
            for (row in 0 until rows) {
                for (col in 0 until cols) {
                    if ((row + col) % 2 == 1) {
                        drawRect(colors.checkerInk, Offset(col * cell, row * cell), Size(cell, cell))
                    }
                }
            }
        }
    }
}
