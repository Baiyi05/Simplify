package com.simplify.app.ui.screens.themepreview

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.simplify.app.ui.components.BrandTopBar
import com.simplify.app.ui.components.BudgetBar
import com.simplify.app.ui.components.BudgetBarSize
import com.simplify.app.ui.components.BudgetStatusLabel
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.Stamp
import com.simplify.app.ui.theme.HardShadow
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.ui.theme.budgetStatus
import com.simplify.app.ui.theme.hardShadow

/**
 * Step-1 review screen: every theme token on one scrolling page.
 * Temporary — replaced by the real navigation in step 3.
 */

private const val LIMIT_SEN = 120_000L // RM 1,200
private val CASES = listOf(
    "45%" to 54_000L,
    "80%" to 96_000L,
    "99.9%" to 119_880L,
    "100%" to 120_000L,
    "100.4%" to 120_480L,
    "118%" to 141_600L,
)

private fun rm(sen: Long) = "%,d.%02d".format(sen / 100, sen % 100)

@Composable
fun ThemeShowcaseScreen() {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val s = SimplifyTheme.spacing
    ScreenScaffold(
        statusBarOnGreen = true,
        topBar = {
            BrandTopBar { Text("THEME │ STEP 1", style = t.amountSmall, color = c.onHeader) }
        },
    ) {
        Column(Modifier.padding(vertical = s.xxxl), verticalArrangement = Arrangement.spacedBy(s.huge)) {
            BudgetStates()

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
                TypeRow("stat", t.stat, "357.40  1,200  6")
            }

            Section("Hard shadows (press them)") {
                Row(horizontalArrangement = Arrangement.spacedBy(s.xl)) {
                    PressDemo("PRIMARY", SimplifyTheme.shadows.large, c.primary, c.onPrimary, null, Modifier.weight(1f))
                    PressDemo("Outlined", SimplifyTheme.shadows.small, c.secondary, c.onSecondary, c.border, Modifier.weight(1f))
                    PressDemo("Chip", SimplifyTheme.shadows.small, c.chip, c.onChip, c.border, Modifier.weight(1f))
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

/** Pick a spend level; the Summary receipt, stamp, bar and label all follow one BudgetStatus. */
@Composable
private fun BudgetStates() {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    val s = SimplifyTheme.spacing
    var selected by rememberSaveable { mutableIntStateOf(2) }
    val spent = CASES[selected].second
    val status = budgetStatus(spent, LIMIT_SEN)

    Section("Budget states (tap a level)") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.md), verticalArrangement = Arrangement.spacedBy(s.md)) {
            CASES.forEachIndexed { i, (label, _) ->
                SelectChip(label, selected == i) { selected = i }
            }
        }
        Spacer(Modifier.height(s.xs))

        // Summary receipt
        Box(
            Modifier
                .fillMaxWidth()
                .hardShadow(SimplifyTheme.shadows.receipt, SimplifyTheme.shapes.receipt)
                .clip(SimplifyTheme.shapes.receipt)
                .background(c.surface)
        ) {
            Column(Modifier.padding(start = s.cardPadding, end = s.cardPadding, top = s.cardPaddingTop, bottom = s.cardPaddingBottom)) {
                Text("Spent in November", style = t.bodySmall, color = c.textSecondary)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(s.sm), modifier = Modifier.padding(top = s.xs)) {
                    Text("RM", style = t.currency, color = c.text, modifier = Modifier.padding(bottom = s.xs))
                    Text(rm(spent), style = t.amountHero, color = c.heading)
                }
                BudgetBar(status, Modifier.padding(top = s.xl), size = BudgetBarSize.Summary)
                BudgetStatusLabel(status, Modifier.padding(top = s.sm))
                Text("of RM ${rm(LIMIT_SEN)} budget", style = t.bodySmall, color = c.textSecondary)
            }
            Stamp(status.level, Modifier.align(Alignment.TopEnd).padding(end = s.xl, top = s.md))
        }

        Spacer(Modifier.height(s.md))
        // Every level at once: thin bar + words, from the same status
        CASES.forEach { (label, sen) ->
            val st = budgetStatus(sen, LIMIT_SEN)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(s.lg)) {
                Text(label, style = t.amount, color = c.textSecondary, modifier = Modifier.width(56.dp))
                BudgetBar(st, Modifier.weight(1f))
                BudgetStatusLabel(st, Modifier.width(150.dp))
            }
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

/** Selected = shadow gone, moved 2dp (same rule as pressed). */
@Composable
private fun SelectChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = SimplifyTheme.colors
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier
            .height(SimplifyTheme.sizes.touchTarget)
            .hardShadow(SimplifyTheme.shadows.small, pressed = selected || pressed, pressOffset = SimplifyTheme.shadows.pressOffset)
            .background(if (selected) c.primary else c.chip)
            .border(SimplifyTheme.sizes.border, c.border)
            .clickable(interactionSource = source, indication = null, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = SimplifyTheme.spacing.xl),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = SimplifyTheme.type.buttonChip, color = if (selected) c.onPrimary else c.onChip) }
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
    SimplifyTheme { ThemeShowcaseScreen() }
}
