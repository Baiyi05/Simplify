package com.simplify.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.simplify.app.ui.motion.Motion
import com.simplify.app.ui.theme.SimplifyTheme

@Immutable
data class BottomNavItem(
    val label: String,
    @DrawableRes val icon: Int,
    @DrawableRes val selectedIcon: Int,
)

/**
 * The 5-tab bar. Paper background, green rule on top. Selected tab: green, bold,
 * heavier icon and a mustard dot. Tabs never get a shadow or a ripple.
 *
 * Motion (ui/motion): the newly selected icon does a small spring bounce and the mustard
 * dot slides to it. The bar is drawn once, over the NavHost, so this carries across tabs.
 *
 * [placeholder]: an invisible copy that screens put in their bottom slot, so their content
 * and toasts leave exactly the bar's height free.
 */
@Composable
fun BottomNavBar(
    items: List<BottomNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: Boolean = false,
) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    val motion = SimplifyTheme.motion
    val dot = remember { Animatable(selectedIndex.toFloat()) }
    if (!placeholder) {
        LaunchedEffect(selectedIndex) {
            if (motion.reduced) dot.snapTo(selectedIndex.toFloat()) else dot.animateTo(selectedIndex.toFloat(), Motion.navDot)
        }
    }
    Column(
        modifier
            .fillMaxWidth()
            .then(if (placeholder) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier)
            .background(c.surface)
            .drawBehind {
                val w = sz.border.toPx()
                drawLine(c.border, Offset(0f, w / 2), Offset(size.width, w / 2), strokeWidth = w)
            }
            .navigationBarsPadding()
            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
    ) {
        Box {
            Row(Modifier.selectableGroup()) {
                items.forEachIndexed { i, item ->
                    NavTab(item, i == selectedIndex, placeholder, { onSelect(i) }, Modifier.weight(1f))
                }
            }
            if (!placeholder) {
                // The mustard dot, in the empty slot under the selected label.
                val accent = c.accent
                val ring = c.border
                Canvas(Modifier.matchParentSize()) {
                    val r = DOT_SIZE.toPx() / 2
                    val center = Offset((dot.value + 0.5f) * size.width / items.size, size.height - r)
                    drawCircle(accent, r, center)
                    drawCircle(ring, r - sz.hairline.toPx() / 2, center, style = Stroke(sz.hairline.toPx()))
                }
            }
        }
    }
}

private val DOT_SIZE = 6.dp

@Composable
private fun NavTab(item: BottomNavItem, selected: Boolean, placeholder: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    val reduced = SimplifyTheme.motion.reduced
    val tint = if (selected) c.heading else c.textSecondary
    val bounce = remember { Animatable(1f) }
    var wasSelected by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        if (selected && !wasSelected && !reduced && !placeholder) {
            bounce.animateTo(Motion.NAV_BOUNCE_SCALE, Motion.iconPressIn)
            bounce.animateTo(1f, Motion.navBounce)
        }
        wasSelected = selected
    }
    Column(
        modifier
            .heightIn(min = 50.dp)
            .then(if (placeholder) Modifier else Modifier.selectable(selected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.Bottom),
    ) {
        Icon(
            painterResource(if (selected) item.selectedIcon else item.icon), null,
            Modifier.size(sz.navIcon).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value },
            tint = tint,
        )
        Text(item.label, style = if (selected) SimplifyTheme.type.navLabelSelected else SimplifyTheme.type.navLabel, color = tint)
        Spacer(Modifier.size(DOT_SIZE))
    }
}
