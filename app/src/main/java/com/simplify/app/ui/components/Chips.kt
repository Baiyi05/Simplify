package com.simplify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simplify.app.data.model.Category
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.ui.theme.hardShadow

/**
 * Pick-one chip (Spending filters, Quick-add category).
 * Unselected: sand + green border + 2dp shadow. Selected: mustard, bold,
 * shadow gone and moved 2dp — same as pressed.
 */
@Composable
fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    category: Category? = null,
    minHeight: Dp = SimplifyTheme.sizes.touchTarget,
) {
    val c = SimplifyTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Row(
        modifier
            .heightIn(min = minHeight)
            .hardShadow(SimplifyTheme.shadows.small, pressed = selected || pressed, pressOffset = SimplifyTheme.shadows.pressOffset)
            .background(if (selected) c.accent else c.chip)
            .border(SimplifyTheme.sizes.border, c.border)
            .selectable(selected, interactionSource = source, indication = null, role = Role.RadioButton, onClick = onClick)
            .padding(start = 8.dp, end = if (category != null) 10.dp else 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, if (category == null) Alignment.CenterHorizontally else Alignment.Start),
    ) {
        if (category != null) {
            Icon(painterResource(category.iconRes), null, Modifier.size(20.dp), tint = category.colors.content)
        }
        Text(
            label,
            style = SimplifyTheme.type.buttonSecondary.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
            color = c.heading,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

enum class TagStyle { Outline, Dashed, Accent, Warning, Ink }

/** Small UPPERCASE status pill ("NOW", "DONE", "92% USED", "LIMIT REACHED"). Not tappable, no shadow. */
@Composable
fun Tag(text: String, modifier: Modifier = Modifier, style: TagStyle = TagStyle.Outline, large: Boolean = false) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    val (fill, ink, border) = when (style) {
        TagStyle.Outline -> Triple(Color.Transparent, c.text, c.border)
        TagStyle.Dashed -> Triple(Color.Transparent, c.text, null)
        TagStyle.Accent -> Triple(c.accent, c.onAccent, c.accent)
        TagStyle.Warning -> Triple(c.warning, c.onWarning, c.warning)
        TagStyle.Ink -> Triple(Color.Transparent, c.text, c.borderStrong)
    }
    Box(
        modifier
            .height(if (large) sz.tagLarge else sz.tag)
            .background(fill)
            .then(if (border != null) Modifier.border(sz.hairline, border) else Modifier.dashedBorder(sz.hairline, c.border, 3.dp, 2.dp))
            .padding(horizontal = if (large) 7.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.uppercase(), style = SimplifyTheme.type.tag, color = ink, maxLines = 1)
    }
}
