package com.simplify.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import com.simplify.app.ui.motion.Motion
import com.simplify.app.ui.motion.rememberHaptics
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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
fun Stamp(level: BudgetLevel, modifier: Modifier = Modifier, thumpToken: Int = 0) {
    val colors = SimplifyTheme.colors
    val sizes = SimplifyTheme.sizes
    val reduced = SimplifyTheme.motion.reduced
    val haptics = rememberHaptics()
    val scale = remember { Animatable(1f) }
    val tilt = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    // Thump when the budget state really changed: drops from 1.4×, lands with a tilt that
    // settles, a small shake and a haptic. Reduced motion: it simply shows the new stamp.
    LaunchedEffect(thumpToken) {
        if (thumpToken == 0 || reduced) return@LaunchedEffect
        scale.snapTo(Motion.STAMP_FROM_SCALE)
        tilt.snapTo(Motion.STAMP_TILT)
        coroutineScope {
            launch { tilt.animateTo(0f, Motion.stampSettle) }
            scale.animateTo(1f, tween(Motion.STAMP_LAND, easing = Motion.stampLandEasing))
        }
        haptics.thump()
        shake.animateTo(0f, keyframes {
            durationMillis = Motion.STAMP_SHAKE
            1f at Motion.STAMP_SHAKE * 15 / 100
            -0.8f at Motion.STAMP_SHAKE * 40 / 100
            0.5f at Motion.STAMP_SHAKE * 65 / 100
            -0.2f at Motion.STAMP_SHAKE * 85 / 100
        })
    }
    val ink = colors.stamp(level)
    val gap = colors.stampGap
    val fontScale = LocalDensity.current.fontScale
    val style = SimplifyTheme.type.stamp.let { it.copy(fontSize = (it.fontSize.value / fontScale).sp) }

    Box(
        modifier
            .size(sizes.stamp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                rotationZ = rotationFor(level) + tilt.value
                translationX = shake.value * Motion.STAMP_SHAKE_DISTANCE.toPx()
            }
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
