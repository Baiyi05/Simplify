package com.simplify.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Step-1 review screen: every theme token on one scrolling page.
 * Temporary — replaced by the real navigation in step 3.
 */
@Composable
fun ThemeShowcase() {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val s = SimplifyTheme.spacing
    Column(
        Modifier
            .fillMaxSize()
            .background(c.background)
            .verticalScroll(rememberScrollState())
    ) {
        // Header + checker strip
        Column(
            Modifier.fillMaxWidth().background(c.header).statusBarsPadding()
                .padding(horizontal = s.screenGutter, vertical = s.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("SIMPLIFY", style = t.wordmarkHero, color = c.onHeader)
            Text("THEME │ STEP 1", style = t.kicker, color = c.onHeader)
        }
        Spacer(Modifier.height(SimplifyTheme.sizes.checkerHeight).fillMaxWidth().background(c.header.copy(alpha = 0.35f)))

        Column(Modifier.padding(s.screenGutter).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(s.xxxl)) {
            Section("Colours") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(s.md), verticalArrangement = Arrangement.spacedBy(s.md)) {
                    listOf(
                        "background" to c.background, "surface" to c.surface, "sunken" to c.surfaceSunken,
                        "primary" to c.primary, "text" to c.text, "text 2" to c.textSecondary,
                        "divider" to c.divider, "accent" to c.accent, "warning" to c.warning,
                        "destructive" to c.destructive, "budget ok" to c.budgetOk,
                    ).forEach { (name, color) -> Swatch(name, color) }
                }
            }

            Section("Categories") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(s.md), verticalArrangement = Arrangement.spacedBy(s.md)) {
                    listOf(
                        "Food" to c.food, "Transport" to c.transport, "Toll" to c.toll,
                        "Shopping" to c.shopping, "Bills" to c.bills, "Other" to c.other,
                    ).forEach { (name, cc) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                            Box(
                                Modifier.size(SimplifyTheme.sizes.tileLarge).clip(SimplifyTheme.shapes.tileLarge)
                                    .background(cc.container)
                                    .border(SimplifyTheme.sizes.border, cc.content, SimplifyTheme.shapes.tileLarge)
                            )
                            Text(name, style = t.bodyMedium, color = c.text)
                        }
                    }
                }
            }

            Section("Type") {
                TypeRow("amountHero", t.amountHero, "842.60", c.heading)
                TypeRow("screenTitle", t.screenTitle, "November 2026", c.heading)
                TypeRow("dialogTitle", t.dialogTitle, "Nothing here yet.", c.heading)
                TypeRow("sectionTitle", t.sectionTitle, "Where it went", c.heading)
                TypeRow("bodyStrong", t.bodyStrong, "Mamak Ali Corner")
                TypeRow("body", t.body, "Food & mamak")
                TypeRow("bodySmall", t.bodySmall, "We never keep your wallet ID or account numbers.", c.textSecondary)
                TypeRow("buttonPrimary", t.buttonPrimary, "CONTINUE WITH GOOGLE")
                TypeRow("label", t.label, "MONTHLY BUDGET (RM)", c.textSecondary)
                TypeRow("meta", t.meta, "24 NOV │ FOOD", c.textSecondary)
                TypeRow("amount / stat", t.stat, "357.40  1,200  6")
            }

            Section("Budget levels") {
                listOf(45, 80, 92, 100, 118).forEach { pct ->
                    val bar = budgetLevel(pct)
                    val stamp = stampLevel(pct)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(s.lg)) {
                        Text("$pct%", style = t.amount, color = c.text, modifier = Modifier.width(44.dp))
                        Box(Modifier.weight(1f).height(SimplifyTheme.sizes.barCategory).background(c.barTrack)) {
                            Box(Modifier.fillMaxWidth(pct.coerceAtMost(100) / 100f).height(SimplifyTheme.sizes.barCategory).background(c.budgetBar(bar)))
                        }
                        val sc = c.stamp(stamp)
                        Text(
                            when (stamp) { BudgetLevel.OnTrack -> "ON TRACK"; BudgetLevel.NearLimit -> "NEAR LIMIT"; BudgetLevel.Over -> "OVER BUDGET" },
                            style = t.tag, color = sc.ink,
                            modifier = Modifier.background(sc.fill).border(SimplifyTheme.sizes.hairline, sc.ink).padding(horizontal = s.sm, vertical = s.xs),
                        )
                    }
                }
            }

            Section("Hard shadows (press them)") {
                Row(horizontalArrangement = Arrangement.spacedBy(s.xl)) {
                    PressDemo("PRIMARY", SimplifyTheme.shadows.large, c.primary, c.onPrimary, null, Modifier.weight(1f))
                    PressDemo("Outlined", SimplifyTheme.shadows.small, c.secondary, c.onSecondary, c.border, Modifier.weight(1f))
                    PressDemo("Chip", SimplifyTheme.shadows.small, c.chip, c.onChip, c.border, Modifier.weight(1f))
                }
            }

            Section("Receipt card") {
                Column(
                    Modifier.fillMaxWidth()
                        .hardShadow(SimplifyTheme.shadows.receipt, SimplifyTheme.shapes.receipt)
                        .clip(SimplifyTheme.shapes.receipt)
                        .background(c.surface)
                        .padding(start = s.cardPadding, end = s.cardPadding, top = s.cardPaddingTop, bottom = s.cardPaddingBottom)
                ) {
                    Text("Spent in November", style = t.bodySmall, color = c.textSecondary)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                        Text("RM", style = t.currency, color = c.text, modifier = Modifier.padding(bottom = s.xs))
                        Text("842.60", style = t.amountHero, color = c.heading)
                    }
                    Text("Know where every ringgit goes.", style = t.tagline, color = c.heading, modifier = Modifier.padding(top = s.lg))
                }
            }

            Text(
                if (SimplifyTheme.motion.reduced) "Reduced motion: ON (animations snap)" else "Reduced motion: off",
                style = t.meta, color = c.textSecondary,
            )
            Spacer(Modifier.height(s.huge))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.md)) {
        Text(title, style = SimplifyTheme.type.sectionTitle, color = SimplifyTheme.colors.heading)
        content()
    }
}

@Composable
private fun Swatch(name: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).background(color).border(SimplifyTheme.sizes.hairline, SimplifyTheme.colors.borderStrong))
        Text(name, style = SimplifyTheme.type.navLabel, color = SimplifyTheme.colors.textSecondary)
    }
}

@Composable
private fun TypeRow(name: String, style: TextStyle, sample: String, color: Color = SimplifyTheme.colors.text) {
    Column {
        Text(name, style = SimplifyTheme.type.navLabel, color = SimplifyTheme.colors.textSecondary)
        Text(sample, style = style, color = color)
    }
}

@Composable
private fun PressDemo(label: String, shadow: HardShadow, fill: Color, ink: Color, border: Color?, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .height(SimplifyTheme.sizes.buttonSecondary)
            .hardShadow(shadow, pressed = pressed, pressOffset = SimplifyTheme.shadows.pressOffset)
            .background(fill)
            .then(if (border != null) Modifier.border(SimplifyTheme.sizes.border, border) else Modifier)
            .clickable(interactionSource = source, indication = null) {},
        contentAlignment = Alignment.Center,
    ) { Text(label, style = SimplifyTheme.type.buttonSecondary, color = ink) }
}

@Preview(showBackground = true, heightDp = 1600)
@Composable
private fun ThemeShowcasePreview() {
    SimplifyTheme { ThemeShowcase() }
}
