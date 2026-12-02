package com.simplify.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.simplify.app.ui.theme.SimplifyTheme

/**
 * Spot illustration (a VectorDrawable converted from the design) with the design's flat
 * tan offset silhouette behind it. Decoration only: hidden from TalkBack.
 */
@Composable
fun Illustration(@DrawableRes drawable: Int, modifier: Modifier = Modifier) {
    val painter = painterResource(drawable)
    val shadow = SimplifyTheme.shadows.illustration
    Box(modifier.clearAndSetSemantics { }) {
        Image(
            painter, null,
            Modifier.offset(shadow.offset, shadow.offset),
            colorFilter = ColorFilter.tint(shadow.color),
        )
        Image(painter, null)
    }
}

/** Round "?" help button (26dp ring in a 44dp target). Icon-style: no shadow. */
@Composable
fun HelpButton(contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = SimplifyTheme.colors
    Box(
        modifier
            .size(SimplifyTheme.sizes.touchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                this.contentDescription = contentDescription
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(26.dp)
                .border(SimplifyTheme.sizes.border, c.heading, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("?", style = SimplifyTheme.type.sectionTitle.copy(fontSize = 14.sp), color = c.heading, modifier = Modifier.clearAndSetSemantics { })
        }
    }
}
