package com.simplify.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.ui.motion.rememberHaptics
import com.simplify.app.ui.theme.SimplifyTheme

/**
 * Segmented choice ("Today | Yesterday | Pick date"). Selected = mustard, bold.
 * Tabs never get a shadow.
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    val haptics = rememberHaptics()
    Row(
        modifier
            .fillMaxWidth()
            .height(sz.touchTarget)
            .border(sz.border, c.border)
            .padding(sz.border)
            .selectableGroup()
    ) {
        options.forEachIndexed { i, label ->
            val selected = i == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(if (selected) c.accent else c.surface)
                    .selectable(selected, role = Role.RadioButton) { if (!selected) haptics.tick(); onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = SimplifyTheme.type.meta.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                    color = c.text,
                )
            }
        }
    }
}

/**
 * On/off switch, 46×28. Off: sand track, green thumb. On: green track, cream thumb.
 * No shadow. Thumb slides with the motion token (snaps when animations are off).
 */
@Composable
fun Toggle(checked: Boolean, modifier: Modifier = Modifier) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    val motion = SimplifyTheme.motion
    val thumbX by animateDpAsState(if (checked) 21.dp else 3.dp, motion.standard(), label = "thumb")
    val track by animateColorAsState(if (checked) c.primary else c.surfaceSunken, motion.standard(), label = "track")
    val thumb by animateColorAsState(if (checked) c.background else c.primary, motion.standard(), label = "thumbColor")
    Box(
        modifier
            .size(sz.toggleWidth, sz.toggleHeight)
            .clip(SimplifyTheme.shapes.toggle)
            .background(track)
            .border(sz.border, c.border, SimplifyTheme.shapes.toggle)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = thumbX - sz.border)
                .size(sz.toggleThumb)
                .clip(CircleShape)
                .background(thumb)
        )
    }
}

/** A whole row that toggles: label on the left, [Toggle] on the right. */
@Composable
fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    divider: Boolean = false,
) {
    val haptics = rememberHaptics()
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = SimplifyTheme.sizes.listRowMin)
                .toggleable(checked, role = Role.Switch) { haptics.toggle(it); onCheckedChange(it) }
                .padding(vertical = SimplifyTheme.spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.lg),
        ) {
            Column(Modifier.weight(1f)) {
                Text(label, style = SimplifyTheme.type.bodyStrong, color = SimplifyTheme.colors.text)
                if (supporting != null) {
                    Text(supporting, style = SimplifyTheme.type.bodySmall, color = SimplifyTheme.colors.textSecondary)
                }
            }
            Toggle(checked)
        }
        if (divider) DashedDivider()
    }
}

/** Square 22dp checkbox with a label ("Also move 3 earlier Shopee payments"). */
@Composable
fun CheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    Row(
        modifier
            .heightIn(min = sz.touchTarget)
            .toggleable(checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.lg),
    ) {
        Box(
            Modifier
                .size(22.dp)
                .background(if (checked) c.text else c.surface)
                .border(sz.border, c.borderStrong),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), tint = c.surface)
        }
        Text(label, style = SimplifyTheme.type.bodyMedium, color = c.text)
    }
}
