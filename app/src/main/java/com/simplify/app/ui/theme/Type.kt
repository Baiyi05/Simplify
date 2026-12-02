package com.simplify.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.simplify.app.R

/*
 * Three bundled families (SIL OFL, see docs/licenses):
 *  - Alfa Slab One: display, headings, big amounts (one weight; never bolded)
 *  - IBM Plex Mono: receipt voice — buttons, labels, amounts, meta lines
 *  - Work Sans:     body copy (variable font; weights picked via the wght axis)
 *
 * CSS text-transform has no Compose equivalent: styles marked UPPERCASE
 * expect the component to pass text.uppercase().
 */

val AlfaSlabOne = FontFamily(Font(R.font.alfa_slab_one, FontWeight.Normal))

val IbmPlexMono = FontFamily(
    Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_mono_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_mono_bold, FontWeight.Bold),
)

@OptIn(ExperimentalTextApi::class)
private fun workSans(weight: FontWeight) = Font(
    R.font.work_sans,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val WorkSans = FontFamily(
    workSans(FontWeight.Normal),
    workSans(FontWeight.Medium),
    workSans(FontWeight.SemiBold),
    workSans(FontWeight.Bold),
)

private const val TABULAR = "tnum"

private fun display(size: Int, lineHeight: Float, tracking: Float = 0f) = TextStyle(
    fontFamily = AlfaSlabOne,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = lineHeight.em,
    letterSpacing = tracking.em,
)

private fun mono(size: Int, weight: FontWeight, tracking: Float = 0.02f, lineHeight: Float = 1.25f) = TextStyle(
    fontFamily = IbmPlexMono,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.em,
    letterSpacing = tracking.em,
    fontFeatureSettings = TABULAR,
)

private fun body(size: Int, weight: FontWeight, lineHeight: Float) = TextStyle(
    fontFamily = WorkSans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.em,
)

/** Every text style in the design, named by role. Sizes are the design's CSS px as sp. */
@Immutable
data class SimplifyTypography(
    // Alfa Slab One
    val wordmarkHero: TextStyle = display(44, 1f, 0.05f),     // SIMPLIFY on Welcome
    val wordmark: TextStyle = display(22, 1.2f, 0.04f),       // SIMPLIFY in the top bar
    val amountHero: TextStyle = display(50, 1f).copy(fontFeatureSettings = TABULAR), // up to 7 characters (842.60)
    val amountLarge: TextStyle = display(42, 1f).copy(fontFeatureSettings = TABULAR), // 8 characters (1,104.00)
    val amountMedium: TextStyle = display(36, 1f).copy(fontFeatureSettings = TABULAR), // 9+ characters (12,480.00)
    val amountDetail: TextStyle = display(44, 1f).copy(fontFeatureSettings = TABULAR), // Payment detail
    val screenTitle: TextStyle = display(24, 1.2f),           // h1
    val dialogTitle: TextStyle = display(21, 1.25f),          // sheet + empty-state titles
    val tagline: TextStyle = display(19, 1.25f),              // "Know where every ringgit goes."
    val sectionTitle: TextStyle = display(17, 1.25f),         // h2
    val stepNumber: TextStyle = display(24, 1f),              // 01, 02 … on setup

    // Work Sans
    val bodyStrong: TextStyle = body(15, FontWeight.SemiBold, 1.4f), // row titles
    val body: TextStyle = body(15, FontWeight.Normal, 1.4f),
    val bodyMedium: TextStyle = body(14, FontWeight.Normal, 1.4f),   // toast, category names
    val bodySmall: TextStyle = body(13, FontWeight.Normal, 1.5f),    // helper + privacy copy
    val navLabel: TextStyle = body(11, FontWeight.Medium, 1.2f),
    val navLabelSelected: TextStyle = body(11, FontWeight.Bold, 1.2f),

    // IBM Plex Mono
    val buttonPrimary: TextStyle = mono(14, FontWeight.Bold, 0.06f),   // UPPERCASE
    val buttonSecondary: TextStyle = mono(13, FontWeight.SemiBold, 0f),
    val buttonChip: TextStyle = mono(13, FontWeight.Bold, 0f),
    val buttonStrong: TextStyle = mono(14, FontWeight.Bold, 0f),     // full-width destructive
    val label: TextStyle = mono(12, FontWeight.SemiBold, 0.05f),       // UPPERCASE field + stat labels
    val tag: TextStyle = mono(12, FontWeight.SemiBold, 0.06f, 1f),     // UPPERCASE flags / status pills
    val stamp: TextStyle = mono(12, FontWeight.Bold, 0f, 1.15f),       // UPPERCASE
    val meta: TextStyle = mono(13, FontWeight.Medium),                 // "24 NOV │ FOOD"
    val amount: TextStyle = mono(13, FontWeight.SemiBold),             // list amounts
    val amountStrong: TextStyle = mono(15, FontWeight.Bold),           // "−6.50"
    val amountSmall: TextStyle = mono(12, FontWeight.SemiBold),        // "92% of budget"
    val currency: TextStyle = mono(16, FontWeight.Bold),               // "RM" before amountHero
    val stat: TextStyle = mono(20, FontWeight.Bold, 0f, 1f),           // 357.40 / 1,200 / 6
    val widgetAmount: TextStyle = mono(30, FontWeight.Bold, 0f, 1f),
    val receiptHeading: TextStyle = mono(13, FontWeight.Normal, 0f),   // "WHAT YOU GET"
    val receiptLine: TextStyle = mono(13, FontWeight.Bold, 0f),        // dotted leader rows
    val kicker: TextStyle = mono(13, FontWeight.Normal, 0.18f),        // "MONEY TRACKER │ FOR TNG EWALLET"
)

/** Material 3 slots mapped onto the design, so stock components inherit the right fonts. */
internal fun SimplifyTypography.toMaterial() = Typography(
    displayLarge = amountHero,
    displayMedium = amountLarge,
    displaySmall = wordmarkHero,
    headlineLarge = screenTitle,
    headlineMedium = dialogTitle,
    headlineSmall = tagline,
    titleLarge = screenTitle,
    titleMedium = sectionTitle,
    titleSmall = bodyStrong,
    bodyLarge = body,
    bodyMedium = bodyMedium,
    bodySmall = bodySmall,
    labelLarge = buttonSecondary,
    labelMedium = label,
    labelSmall = navLabel,
)
