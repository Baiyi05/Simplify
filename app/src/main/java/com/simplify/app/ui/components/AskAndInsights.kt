package com.simplify.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.data.model.Category
import com.simplify.app.ui.motion.Motion
import com.simplify.app.ui.theme.SimplifyTheme

/**
 * Cup of kopi with two wisps of steam rising and fading (the design's `steam`
 * animation, the second wisp half a beat later). Still and visible when animations are off.
 */
@Composable
fun KopiSteam(modifier: Modifier = Modifier) {
    val steam = SimplifyTheme.colors.illustrationSteam
    val reduced = SimplifyTheme.motion.reduced
    val t by if (reduced) remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) } else
        rememberInfiniteTransition(label = "steam").animateFloat(
            0f, 1f, infiniteRepeatable(tween(Motion.STEAM_LOOP, easing = LinearEasing), RepeatMode.Restart), label = "steamT",
        )
    val wisps = remember {
        listOf(
            PathParser().parsePathString("M19 6c0 4 4 4 4 8").toPath(),
            PathParser().parsePathString("M27 4c0 4 4 4 4 8").toPath(),
        )
    }
    Image(
        painterResource(R.drawable.illus_kopi), null,
        modifier
            .clearAndSetSemantics { }
            .drawWithContent {
                drawContent()
                val s = size.width / 54f // viewBox is 54 wide
                wisps.forEachIndexed { i, path ->
                    // keyframes: 0% → opacity 0, y +4 · 50% → opacity 1 · 100% → opacity 0, y −6
                    val p = if (reduced) 0.5f else (t + i * 0.5f) % 1f
                    val alpha = if (reduced) 1f else if (p < 0.5f) p * 2 else (1 - p) * 2
                    val dy = if (reduced) 0f else 4f - 10f * p
                    scale(s, s, pivot = Offset.Zero) {
                        translate(0f, dy) { drawPath(path, steam, alpha = alpha, style = Stroke(2f, cap = StrokeCap.Round)) }
                    }
                }
            },
    )
}

/** Simplify AI is thinking: kopi, a filling bar and "Reading your 46 payments…". */
@Composable
fun AiWaitingCard(header: String, message: String, modifier: Modifier = Modifier) {
    val c = SimplifyTheme.colors
    val reduced = SimplifyTheme.motion.reduced
    val progress = remember { Animatable(if (reduced) 0.45f else 0f) }
    LaunchedEffect(reduced) {
        // Creeps towards 90 % over the usual answer time; the answer replaces this card.
        if (!reduced) progress.animateTo(0.9f, tween(Motion.AI_WAIT, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    ReceiptCard(
        modifier.semantics { liveRegion = LiveRegionMode.Polite; contentDescription = message },
        shadow = false,
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 22.dp),
    ) {
        Text(header, style = SimplifyTheme.type.amountSmall, color = c.textSecondary)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KopiSteam()
            Column(Modifier.weight(1f)) {
                ProgressBarLarge(progress.value, message, height = 10.dp)
                Text(message, style = SimplifyTheme.type.bodyMedium, color = c.text, modifier = Modifier.padding(top = 8.dp).clearAndSetSemantics { })
            }
        }
    }
}

@Immutable
data class TableRow(val label: String, val value: String)

/** Small receipt table inside an answer: ink rule on top, tan rules between rows. */
@Composable
fun AnswerTable(rows: List<TableRow>, modifier: Modifier = Modifier) {
    val c = SimplifyTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 6.dp)
            .drawBehind { drawLine(c.borderStrong, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
    ) {
        rows.forEach { r ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 28.dp)
                    .drawBehind { drawLine(c.divider, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                    .semantics(mergeDescendants = true) { },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(r.label, style = SimplifyTheme.type.bodySmall, color = c.text)
                Text(r.value, style = SimplifyTheme.type.amount, color = c.text)
            }
        }
    }
}

/**
 * The Ask AI input area: a sideways-scrolling row of suggestion chips, then the text
 * field and Send. Sits on paper with a tan rule on top. The chip row has room on the
 * right and below, so the chips' hard shadows are never clipped by the scroll edge.
 */
@Composable
fun ChatComposer(
    text: String,
    onText: (String) -> Unit,
    onSend: () -> Unit,
    sendLabel: String,
    placeholder: String,
    suggestions: List<String>,
    onSuggestion: (String) -> Unit,
    suggestionsLabel: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    pending: Boolean = false,
    onStop: () -> Unit = {},
) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    var focused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Column(
        modifier
            .fillMaxWidth()
            .background(c.surface)
            .drawBehind { drawLine(c.divider, Offset(0f, 0.5.dp.toPx()), Offset(size.width, 0.5.dp.toPx()), 1.dp.toPx()) }
            .padding(top = 8.dp, bottom = 10.dp)
    ) {
        if (suggestions.isNotEmpty()) LazyRow(
            Modifier.fillMaxWidth().semantics { contentDescription = suggestionsLabel },
            // end/bottom padding = room for the 2dp shadow, inside the scrolling area
            contentPadding = PaddingValues(start = 16.dp, end = 18.dp, top = 0.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Same look while an answer is on its way (design); taps are ignored until then.
            items(suggestions) { s -> SecondaryButton(s, { if (enabled && !pending) onSuggestion(s) }, enabled = enabled && !pending) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .drawBehind {
                drawRect(c.shadowSmall, topLeft = Offset(3.dp.toPx(), 3.dp.toPx()))
                drawRect(c.surface)
                drawRect(if (focused) c.focus else c.border, style = Stroke(if (focused) 2.dp.toPx() else 1.dp.toPx()))
            }.padding(12.dp)) {
            androidx.compose.foundation.text.BasicTextField(
                value = text, onValueChange = { onText(it.take(4000)) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 28.dp)
                    .onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = placeholder },
                textStyle = t.body.copy(color = c.text), minLines = 1, maxLines = 5,
                cursorBrush = androidx.compose.ui.graphics.SolidColor(c.caret),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences),
                decorationBox = { inner ->
                    androidx.compose.foundation.layout.Box {
                        if (text.isEmpty()) Text(placeholder, style = t.body, color = c.textSecondary)
                        inner()
                    }
                },
            )
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (pending) "Thinking…" else if (text.length > 3600) "${text.length} / 4000" else "YOUR SPENDING, EXPLAINED",
                    style = t.meta, color = c.textSecondary, modifier = Modifier.weight(1f).padding(bottom = 8.dp))
                val canClick = pending || (enabled && text.isNotBlank())
                val fill = if (pending) c.primary else if (canClick) c.accent else c.surfaceSunken
                androidx.compose.foundation.layout.Box(
                    Modifier.size(44.dp).background(fill).border(1.dp, c.border)
                        .clickable(enabled = canClick, role = androidx.compose.ui.semantics.Role.Button,
                            onClick = if (pending) onStop else onSend), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(if (pending) R.drawable.ic_stop_reply else R.drawable.ic_send_up),
                        if (pending) "Stop response" else sendLabel, Modifier.size(22.dp),
                        tint = if (pending) c.onPrimary else if (canClick) c.onAccent else c.textSecondary)
                }
            }
        }
    }
}


@Immutable
data class DayBar(val day: String, val value: String, val fraction: Float, val top: Boolean)

/**
 * Last week, day by day: one column per day, the value above, the day below. The top
 * day is green and bold, the rest tan. Read as a single description by TalkBack.
 */
@Composable
fun WeekBarChart(bars: List<DayBar>, description: String, modifier: Modifier = Modifier, maxBarHeight: androidx.compose.ui.unit.Dp = 92.dp) {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    Row(
        modifier
            .fillMaxWidth()
            .height(146.dp)
            .drawBehind {
                val w = 1.5.dp.toPx()
                drawLine(c.border, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
            }
            .padding(bottom = 4.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        bars.forEach { b ->
            val style = t.amountSmall.copy(fontWeight = if (b.top) FontWeight.Bold else FontWeight.Medium)
            val ink = if (b.top) c.text else c.textSecondary
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OneLineText(b.value, style, ink)
                Box(Modifier.fillMaxWidth().height(maxBarHeight * b.fraction.coerceIn(0f, 1f)).background(if (b.top) c.primary else c.chartBar))
                OneLineText(b.day, style, ink)
            }
        }
    }
}

/** "What Simplify AI noticed" line: category tile and one sentence. A list row: no shadow. */
@Composable
fun InsightRow(category: Category, text: String, divider: Boolean = true) {
    Column {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CategoryTile(category, size = TileSize.Feature)
            Text(text, style = SimplifyTheme.type.bodyStrong, color = SimplifyTheme.colors.text)
        }
        if (divider) DashedDivider()
    }
}

/** Three big numbers in a row with a tan rule underneath (Last week). */
@Composable
fun StatRow(stats: List<SummaryStat>, modifier: Modifier = Modifier) {
    val c = SimplifyTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind { drawLine(c.divider, Offset(0f, size.height - 0.5.dp.toPx()), Offset(size.width, size.height - 0.5.dp.toPx()), 1.dp.toPx()) }
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        stats.forEach { StatBlock(it, Modifier.weight(1f), large = true) }
    }
}
