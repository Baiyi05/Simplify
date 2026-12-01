package com.simplify.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.simplify.app.ui.theme.SimplifyTheme

@Immutable
data class BottomNavItem(
    val label: String,
    @DrawableRes val icon: Int,
    @DrawableRes val selectedIcon: Int,
)

/**
 * The 5-tab bar. Paper background, green rule on top. Selected tab: green, bold,
 * heavier icon and a mustard dot. Tabs never get a shadow.
 */
@Composable
fun BottomNavBar(
    items: List<BottomNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = SimplifyTheme.colors
    val sz = SimplifyTheme.sizes
    Row(
        modifier
            .fillMaxWidth()
            .background(c.surface)
            .drawBehind {
                val w = sz.border.toPx()
                drawLine(c.border, Offset(0f, w / 2), Offset(size.width, w / 2), strokeWidth = w)
            }
            .navigationBarsPadding()
            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 4.dp)
            .selectableGroup(),
    ) {
        items.forEachIndexed { i, item ->
            val selected = i == selectedIndex
            val tint = if (selected) c.heading else c.textSecondary
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 50.dp)
                    .selectable(selected, role = Role.Tab) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Icon(painterResource(if (selected) item.selectedIcon else item.icon), null, Modifier.size(sz.navIcon), tint = tint)
                Text(item.label, style = if (selected) SimplifyTheme.type.navLabelSelected else SimplifyTheme.type.navLabel, color = tint)
                if (selected) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(c.accent)
                            .border(sz.hairline, c.border, CircleShape)
                    )
                } else {
                    Spacer(Modifier.size(6.dp))
                }
            }
        }
    }
}
