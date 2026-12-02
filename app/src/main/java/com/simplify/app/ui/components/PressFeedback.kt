package com.simplify.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.simplify.app.ui.motion.Motion
import com.simplify.app.ui.theme.HardShadow
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.ui.theme.hardShadow
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Hard shadow with a visible press, for every bordered/filled button and chip.
 *
 * `clickable` inside a scrolling screen delays its press state, so a quick tap
 * releases before "pressed" is ever drawn. Instead this watches the raw pointer:
 *  - pressed look starts on pointer down (observed without consuming, so the
 *    button's click and the screen's scroll still work),
 *  - stays at least [Motion.HOLD_AFTER_RELEASE] after release,
 *  - is dropped at once if the touch turns into a scroll,
 *  - the 2dp move and shadow fade animate over [Motion.PRESS].
 *
 * [selected] holds the pressed look (selected chips).
 */
@Composable
fun Modifier.pressableHardShadow(
    shadow: HardShadow,
    shape: Shape = RectangleShape,
    selected: Boolean = false,
    enabled: Boolean = true,
): Modifier {
    var held by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val progress by animateFloatAsState(
        targetValue = if (held || selected) 1f else 0f,
        animationSpec = SimplifyTheme.motion.standard(Motion.PRESS),
        label = "press",
    )
    val pressOffset = SimplifyTheme.shadows.pressOffset

    return this
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            var releaseJob: Job? = null
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                releaseJob?.cancel()
                held = true
                var tapped = false
                try {
                    while (true) {
                        // Final pass: sees whether the scroll container consumed the move.
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        if (event.changes.none { it.pressed }) {
                            tapped = true
                            break
                        }
                        if (event.changes.any { it.isConsumed && it.positionChange() != Offset.Zero }) break
                    }
                } finally {
                    if (tapped) {
                        releaseJob = scope.launch {
                            delay(Motion.HOLD_AFTER_RELEASE)
                            held = false
                        }
                    } else {
                        held = false
                    }
                }
            }
        }
        .hardShadow(shadow, shape, progress, pressOffset)
}
