package com.simplify.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.simplify.app.ui.theme.SimplifyTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * The Summary receipt "printing": [slide] (card out from under the header) and [grow]
 * (amounts counting up, bars growing), each 0..1. Outside Summary both are 1: no animation.
 * Read them in draw / layer lambdas where possible so only that redraws.
 */
@Stable
class ReceiptPrint(private val slideValue: () -> Float, private val growValue: () -> Float) {
    val slide: Float get() = slideValue()
    val grow: Float get() = growValue()

    companion object {
        val Done = ReceiptPrint({ 1f }, { 1f })
    }
}

val LocalReceiptPrint = compositionLocalOf { ReceiptPrint.Done }

/**
 * Plays the print once per [key] (Summary: the month shown): on first open and on month
 * change, never again when coming back from another tab (the played key is saved).
 * Reduced motion: never plays, everything shows at its end value.
 */
@Composable
fun rememberReceiptPrint(key: String): ReceiptPrint {
    val reduced = SimplifyTheme.motion.reduced
    var printedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val slide = remember { Animatable(1f) }
    val grow = remember { Animatable(1f) }
    // Before the effect starts, show the start state, so the end state never flashes first.
    val pending = !reduced && printedKey != key
    LaunchedEffect(key, reduced) {
        if (printedKey == key) return@LaunchedEffect
        if (reduced) { printedKey = key; return@LaunchedEffect }
        slide.snapTo(0f)
        grow.snapTo(0f)
        printedKey = key
        launch { slide.animateTo(1f, tween(Motion.PRINT, easing = Motion.easing)) }
        grow.animateTo(1f, tween(Motion.COUNT_UP, easing = Motion.easing))
    }
    return ReceiptPrint({ if (pending) 0f else slide.value }, { if (pending) 0f else grow.value })
}

/**
 * "842.60" shown at [fraction] of its value, keeping the target's decimals and thousands
 * commas. Exactly [target] at 1 (and for anything that isn't a plain number).
 */
fun countUp(target: String, fraction: Float): String {
    if (fraction >= 1f) return target
    val plain = target.replace(",", "")
    if (!Regex("""-?\d+(\.\d+)?""").matches(plain)) return target
    val decimals = plain.substringAfter('.', "").length
    val value = BigDecimal(plain).multiply(BigDecimal(fraction.coerceAtLeast(0f).toDouble())).setScale(decimals, RoundingMode.DOWN)
    val pattern = (if (target.contains(',')) "#,##0" else "0") + (if (decimals > 0) "." + "0".repeat(decimals) else "")
    return DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).format(value)
}

/**
 * List rows rising in one after another on a screen's first load. [index] = position in the
 * list; [enabled] only during the first-load window, so rows scrolled into view later, and
 * every later visit, show at once.
 */
@Composable
fun Modifier.staggerIn(index: Int, enabled: Boolean): Modifier {
    val reduced = SimplifyTheme.motion.reduced
    val p = remember { Animatable(if (enabled && !reduced) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            delay(index.coerceAtMost(Motion.STAGGER_MAX_ROWS).toLong() * Motion.STAGGER_STEP)
            p.animateTo(1f, tween(Motion.STAGGER_ROW, easing = Motion.easing))
        }
    }
    val rise = Motion.STAGGER_RISE
    return graphicsLayer {
        alpha = p.value
        translationY = (1f - p.value) * rise.toPx()
    }
}

/** True for the first-load window of a screen (saved, so it never replays on return). */
@Composable
fun rememberFirstLoadWindow(): Boolean {
    var done by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!done) {
            delay(Motion.STAGGER_WINDOW)
            done = true
        }
    }
    return !done
}
