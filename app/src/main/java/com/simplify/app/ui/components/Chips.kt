package com.simplify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simplify.app.data.model.Category
import com.simplify.app.ui.motion.rememberHaptics
import com.simplify.app.ui.theme.SimplifyTheme

/**
 * Pick-one chip (Spending filters, Quick-add category).
 * Unselected: sand + green border + 2dp shadow. Selected: mustard, shadow gone and
 * moved 2dp — same as pressed.
 *
 * The label keeps the same weight in both states and stays on one line; on a narrow
 * screen it steps down in size rather than wrapping ("Transpor / t").
 */
@Composable
fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    category: Category? = null,
    minHeight: Dp = SimplifyTheme.sizes.touchTarget,
    compact: Boolean = false,
) {
    val c = SimplifyTheme.colors
    val style = if (compact) SimplifyTheme.type.bodySmall else SimplifyTheme.type.buttonSecondary
    val haptics = rememberHaptics()
    Row(
        modifier
            .heightIn(min = minHeight)
            .pressableHardShadow(SimplifyTheme.shadows.small, selected = selected)
            .background(if (selected) c.accent else c.chip)
            .border(SimplifyTheme.sizes.border, c.border)
            .selectable(selected, interactionSource = null, indication = null, role = Role.RadioButton) { haptics.tick(); onClick() }
            .padding(start = 8.dp, end = if (category != null) 10.dp else 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, if (category == null) Alignment.CenterHorizontally else Alignment.Start),
    ) {
        if (category != null) {
            Icon(painterResource(categoryVisual(category).iconRes), null, Modifier.size(if (compact) 16.dp else 20.dp), tint = categoryVisual(category).colors.content)
        }
        BasicText(
            label,
            style = style.copy(color = c.heading),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        )
    }
}

enum class TagStyle { Outline, Positive, Dashed, Muted, Accent, Warning, Ink }

/** Small UPPERCASE status pill ("NOW", "DONE", "92% USED", "LIMIT REACHED"). Not tappable, no shadow. */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier, style: TagStyle = TagStyle.Outline, large: Boolean = false) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    val (fill, ink, border) = when (style) {
        TagStyle.Outline -> Triple(Color.Transparent, c.text, c.border)
        TagStyle.Positive -> Triple(Color.Transparent, c.heading, c.border) // "ON", "ADDED", "DONE"
        TagStyle.Dashed -> Triple(Color.Transparent, c.text, null)
        TagStyle.Muted -> Triple(Color.Transparent, c.textSecondary, null)
        TagStyle.Accent -> Triple(c.accent, c.onAccent, c.accent)
        TagStyle.Warning -> Triple(c.warning, c.onWarning, c.warning)
        TagStyle.Ink -> Triple(Color.Transparent, c.text, c.borderStrong)
    }
    Box(
        modifier
            .height(if (large) sz.tagLarge else sz.tag)
            .background(fill)
            .then(
                when {
                    border != null -> Modifier.border(sz.hairline, border)
                    style == TagStyle.Muted -> Modifier.dashedBorder(sz.hairline, c.textSecondary, 3.dp, 2.dp)
                    else -> Modifier.dashedBorder(sz.hairline, c.border, 3.dp, 2.dp)
                }
            )
            .padding(horizontal = if (large) 7.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.uppercase(), style = SimplifyTheme.type.tag, color = ink, maxLines = 1)
    }
}
