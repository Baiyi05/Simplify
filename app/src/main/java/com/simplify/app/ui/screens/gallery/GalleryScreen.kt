package com.simplify.app.ui.screens.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.data.model.Category
import com.simplify.app.ui.components.AiAnswerCard
import com.simplify.app.ui.components.BackButton
import com.simplify.app.ui.components.BottomNavBar
import com.simplify.app.ui.components.BottomNavItem
import com.simplify.app.ui.components.BrandTopBar
import com.simplify.app.ui.components.ButtonKind
import com.simplify.app.ui.components.CategorySpendRow
import com.simplify.app.ui.components.CategoryTile
import com.simplify.app.ui.components.CheckRow
import com.simplify.app.ui.components.ChipButton
import com.simplify.app.ui.components.DayHeader
import com.simplify.app.ui.components.FeatureTile
import com.simplify.app.ui.components.HardShadowButton
import com.simplify.app.ui.components.LeaderRow
import com.simplify.app.ui.components.LinkRow
import com.simplify.app.ui.components.NoteBox
import com.simplify.app.ui.components.PlainIconButton
import com.simplify.app.ui.components.PrimaryButton
import com.simplify.app.ui.components.ReceiptCard
import com.simplify.app.ui.components.ReceiptSheet
import com.simplify.app.ui.components.ScreenScaffold
import com.simplify.app.ui.components.SearchField
import com.simplify.app.ui.components.SecondaryButton
import com.simplify.app.ui.components.SectionHeader
import com.simplify.app.ui.components.SegmentedControl
import com.simplify.app.ui.components.SelectChip
import com.simplify.app.ui.components.SimplifyTextField
import com.simplify.app.ui.components.SimplifyToast
import com.simplify.app.ui.components.SpentSummaryCard
import com.simplify.app.ui.components.SummaryStat
import com.simplify.app.ui.components.Tag
import com.simplify.app.ui.components.TagStyle
import com.simplify.app.ui.components.TextLinkButton
import com.simplify.app.ui.components.TileSize
import com.simplify.app.ui.components.ToggleRow
import com.simplify.app.ui.components.TransactionRow
import com.simplify.app.ui.components.UserBubble
import com.simplify.app.ui.components.WarningCallout
import com.simplify.app.ui.components.boldLead
import com.simplify.app.ui.components.highlightStyle
import com.simplify.app.ui.components.labelRes
import com.simplify.app.ui.theme.SimplifyTheme
import com.simplify.app.ui.theme.budgetStatus

/*
 * Step-2 review screen: every shared component on one page.
 * Temporary dev screen (hard-coded sample text) — replaced by the real NavGraph in step 3.
 */

private const val LIMIT_SEN = 120_000L // RM 1,200
private val CASES = listOf(
    "45%" to 54_000L,
    "80%" to 96_000L,
    "99.9%" to 119_880L,
    "100%" to 120_000L,
    "100.4%" to 120_480L,
    "RM 12k" to 1_248_000L,
)

private fun rm(sen: Long) = "%,d.%02d".format(sen / 100, sen % 100)

private val NAV = listOf(
    BottomNavItem("Summary", R.drawable.ic_nav_summary, R.drawable.ic_nav_summary_selected),
    BottomNavItem("Spending", R.drawable.ic_nav_spending, R.drawable.ic_nav_spending_selected),
    BottomNavItem("Add", R.drawable.ic_nav_add, R.drawable.ic_nav_add_selected),
    BottomNavItem("Ask AI", R.drawable.ic_nav_ask, R.drawable.ic_nav_ask_selected),
    BottomNavItem("Budget", R.drawable.ic_nav_budget, R.drawable.ic_nav_budget_selected),
)

@Composable
fun GalleryScreen() {
    val c = SimplifyTheme.colors
    val t = SimplifyTheme.type
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }

    ScreenScaffold(
        statusBarOnGreen = true,
        topBar = {
            BrandTopBar {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("COMPONENTS │ STEP 2", style = t.amountSmall, color = c.onHeader)
                    PlainIconButton(R.drawable.ic_settings, "Settings and privacy", {}, tint = c.onHeader)
                }
            }
        },
        bottomBar = { BottomNavBar(NAV, tab, { tab = it }) },
    ) {
        Column(Modifier.padding(vertical = SimplifyTheme.spacing.xxxl), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            SummarySection()
            ButtonsSection(onOpenSheet = { sheetOpen = true })
            ChipsSection()
            InputsSection()
            RowsSection()
            ChatSection()
            TilesSection()
            Text(
                if (SimplifyTheme.motion.reduced) "Reduced motion: ON (animations snap)" else "Reduced motion: off",
                style = t.meta, color = c.textSecondary,
            )
            Spacer(Modifier.height(SimplifyTheme.spacing.huge))
        }
    }

    if (sheetOpen) {
        ReceiptSheet(onDismiss = { sheetOpen = false }) {
            Text("Get your TNG statement", style = t.dialogTitle, color = c.heading)
            Text(
                "Upload the PDF from the TNG email. Up to 1 year.",
                style = t.body, color = c.text, modifier = Modifier.padding(top = 10.dp),
            )
            PrimaryButton("Upload statement", { sheetOpen = false }, Modifier.fillMaxWidth().padding(top = 18.dp))
            SecondaryButton("Got it", { sheetOpen = false }, Modifier.fillMaxWidth().padding(top = 8.dp), height = 46.dp)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(SimplifyTheme.spacing.lg)) {
        SectionHeader(title)
        content()
    }
}

@Composable
private fun SummarySection() {
    var selected by rememberSaveable { mutableIntStateOf(3) }
    val spent = CASES[selected].second
    val status = budgetStatus(spent, LIMIT_SEN)
    val left = LIMIT_SEN - spent
    Section("Summary card (tap a level)") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CASES.forEachIndexed { i, (label, _) -> SelectChip(label, selected == i, { selected = i }) }
        }
        SpentSummaryCard(
            title = "Spent in November",
            amount = rm(spent),
            status = status,
            stats = listOf(
                if (left >= 0) SummaryStat(rm(left), "RM left") else SummaryStat(rm(-left), "RM over"),
                SummaryStat("1,200", "RM budget"),
                SummaryStat("6", "Days left"),
            ),
        )
        Column {
            CategorySpendRow(Category.Food, "312.40", budgetStatus(31_240, 40_000), 1f)
            CategorySpendRow(Category.Transport, "184.00", budgetStatus(18_400, 20_000), 0.59f)
            CategorySpendRow(Category.Shopping, "150.00", budgetStatus(15_000, 15_000), 0.48f)
            CategorySpendRow(Category.Toll, "131.20", budgetStatus(13_120, 12_000), 0.42f, divider = false)
        }
    }
}

@Composable
private fun ButtonsSection(onOpenSheet: () -> Unit) {
    Section("Buttons (press them)") {
        PrimaryButton("Continue with Google", {}, Modifier.fillMaxWidth())
        SecondaryButton("Try the demo account", {}, Modifier.fillMaxWidth(), height = 46.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton("Month", {})
            ChipButton("Add to Other", {})
            ChipButton("−50", {})
            HardShadowButton("Yes, always", {}, kind = ButtonKind.Ink)
            HardShadowButton("Delete", {}, kind = ButtonKind.DestructiveFilled)
        }
        HardShadowButton("Delete this payment", {}, Modifier.fillMaxWidth(), kind = ButtonKind.Destructive, icon = R.drawable.ic_delete)
        PrimaryButton("Add an amount to save", {}, Modifier.fillMaxWidth(), enabled = false)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton({})
            PlainIconButton(R.drawable.ic_close, "Close", {})
            TextLinkButton("See payments", {}, chevron = true)
            SecondaryButton("Open sheet", onOpenSheet)
        }
    }
}

@Composable
private fun ChipsSection() {
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var cat by rememberSaveable { mutableIntStateOf(0) }
    Section("Chips and tags") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("All", "Food", "Transport", "More").forEachIndexed { i, l ->
                SelectChip(l, filter == i, { filter = i }, Modifier.weight(1f))
            }
        }
        val cats = Category.entries
        cats.chunked(2).forEachIndexed { r, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEachIndexed { j, category ->
                    val i = r * 2 + j
                    SelectChip(
                        stringResource(category.labelRes),
                        cat == i, { cat = i }, Modifier.weight(1f), category = category, minHeight = 48.dp,
                    )
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag("Now", style = TagStyle.Accent)
            Tag("Done")
            Tag("Next", style = TagStyle.Dashed)
            Tag("92% used")
            Tag("Limit reached", style = TagStyle.Warning)
            Tag("Check", style = TagStyle.Accent, large = true)
        }
    }
}

@Composable
private fun InputsSection() {
    var amount by rememberSaveable { mutableStateOf("6.50") }
    var empty by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("teh tarik + roti canai 6.50 at mamak this morning") }
    var query by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableIntStateOf(0) }
    var alert by rememberSaveable { mutableStateOf(true) }
    var sunday by rememberSaveable { mutableStateOf(false) }
    var also by rememberSaveable { mutableStateOf(true) }
    Section("Inputs and toggles") {
        SimplifyTextField(note, { note = it }, label = "Say it like a text", emphasis = true, singleLine = false, minLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SimplifyTextField(amount, { amount = it }, Modifier.weight(1f), label = "Amount (RM)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            SimplifyTextField(empty, { empty = it }, Modifier.weight(1f), label = "Merchant", placeholder = "Mamak")
        }
        SimplifyTextField("", {}, label = "Amount (RM)", error = "Add an amount to save")
        SearchField(query, { query = it }, "Search merchant or note")
        SegmentedControl(listOf("Today", "Yesterday", "Pick date"), day, { day = it })
        Column {
            ToggleRow("Alert at 80%", alert, { alert = it }, divider = true)
            ToggleRow("Sunday summary", sunday, { sunday = it })
        }
        CheckRow("Also move 3 earlier Shopee payments", also, { also = it })
    }
}

@Composable
private fun RowsSection() {
    var toast by rememberSaveable { mutableStateOf(true) }
    Section("Rows, receipts, notices") {
        Column {
            DayHeader("24 NOV │ TODAY", "RM 6.50")
            TransactionRow("Mamak Ali Corner", Category.Food, "6.50", onClick = {}, divider = false)
            DayHeader("23 NOV │ MON", "RM 23.20")
            TransactionRow("Grab", Category.Transport, "14.20", onClick = {})
            TransactionRow("Parking Sunway Pyramid with a long merchant name", Category.Toll, "5.00", onClick = {}, divider = false)
        }
        LinkRow("Last week", {}, meta = "16–22 NOV", value = "RM 309.40")
        WarningCallout(boldLead("Toll is 2× your usual this week.", ""), actionLabel = "Ask", onAction = {})
        NoteBox {
            Text("It works. Saved just now:", style = SimplifyTheme.type.amountStrong.copy(fontSize = SimplifyTheme.type.sectionTitle.fontSize), color = SimplifyTheme.colors.text)
            TransactionRow("Mamak Ali Corner", Category.Food, "6.50", divider = false)
        }
        ReceiptCard {
            Text("WHAT YOU GET", style = SimplifyTheme.type.receiptHeading, color = SimplifyTheme.colors.textSecondary,
                modifier = Modifier.align(Alignment.CenterHorizontally))
            LeaderRow("LOGS TNG PAYMENTS FOR YOU", "AUTO", leading = { FeatureTile(R.drawable.ic_bell) })
            LeaderRow("BRING IN A YEAR OF HISTORY", "TNG PDF", leading = { FeatureTile(R.drawable.ic_doc) })
            LeaderRow("ASK ABOUT YOUR MONEY", "AI", leading = { FeatureTile(R.drawable.ic_chat) })
            Text("Know where every ringgit goes.", style = SimplifyTheme.type.tagline, color = SimplifyTheme.colors.heading,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp))
        }
        if (toast) {
            SimplifyToast(boldLead("Saved RM 6.50", "to Food & mamak."), onDismiss = { toast = false }, onAction = { toast = false })
        } else {
            SecondaryButton("Show toast again", { toast = true })
        }
    }
}

@Composable
private fun ChatSection() {
    val hl = highlightStyle()
    Section("Ask AI") {
        UserBubble("Can I afford a RM 150 concert ticket?")
        AiAnswerCard("09:42") {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Tight, but yes. ") }
                    append("RM 357.40 left for 6 days. You would end with ")
                    withStyle(hl) { append("about RM 17") }
                    append(".")
                },
                style = SimplifyTheme.type.body, color = SimplifyTheme.colors.text,
            )
        }
    }
}

@Composable
private fun TilesSection() {
    val c = SimplifyTheme.colors
    Section("Category tiles + palette") {
        TileSize.entries.forEach { size ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Category.entries.forEach { CategoryTile(it, size = size) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(c.background, c.surface, c.surfaceSunken, c.primary, c.text, c.textSecondary, c.divider, c.accent, c.budgetOk, c.warning, c.destructive)
                .forEach { Swatch(it) }
        }
    }
}

@Composable
private fun Swatch(color: Color) {
    Box(Modifier.size(28.dp).background(color).border(SimplifyTheme.sizes.hairline, SimplifyTheme.colors.borderStrong))
}

@Preview(showBackground = true, heightDp = 3000)
@Composable
private fun GalleryPreview() {
    SimplifyTheme { GalleryScreen() }
}
