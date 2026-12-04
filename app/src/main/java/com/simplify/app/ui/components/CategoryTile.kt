package com.simplify.app.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simplify.app.data.repo.Accounts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.simplify.app.R
import com.simplify.app.data.model.Category
import com.simplify.app.ui.theme.CategoryColors
import com.simplify.app.ui.theme.SimplifyTheme

@get:DrawableRes
val Category.iconRes: Int
    get() = when (this) {
        Category.Food -> R.drawable.ic_cat_food
        Category.Transport -> R.drawable.ic_cat_transport
        Category.Toll -> R.drawable.ic_cat_toll
        Category.Shopping -> R.drawable.ic_cat_shopping
        Category.Bills -> R.drawable.ic_cat_bills
        Category.Other -> R.drawable.ic_cat_other
        else -> R.drawable.ic_cat_other
    }

@get:StringRes
val Category.labelRes: Int
    get() = when (this) {
        Category.Food -> R.string.category_food
        Category.Transport -> R.string.category_transport
        Category.Toll -> R.string.category_toll
        Category.Shopping -> R.string.category_shopping
        Category.Bills -> R.string.category_bills
        Category.Other -> R.string.category_other
        else -> R.string.category_other
    }

val Category.colors: CategoryColors
    @Composable @ReadOnlyComposable
    get() = with(SimplifyTheme.colors) {
        when (this@colors) {
            Category.Food -> food
            Category.Transport -> transport
            Category.Toll -> toll
            Category.Shopping -> shopping
            Category.Bills -> bills
            Category.Other -> other
            else -> other
        }
    }

/** Tile sizes used in the design. */
enum class TileSize(val box: Dp, val icon: Dp) {
    Widget(26.dp, 15.dp),   // home-screen widget
    Small(30.dp, 17.dp),    // Summary "Where it went"
    Medium(32.dp, 19.dp),   // Budget rows
    Feature(34.dp, 20.dp),  // Welcome "What you get"
    Large(36.dp, 21.dp),    // Spending rows
}

@Composable
private fun TileSize.shape(): Shape = when (this) {
    TileSize.Widget -> SimplifyTheme.shapes.tileWidget
    TileSize.Small -> SimplifyTheme.shapes.tileSmall
    else -> SimplifyTheme.shapes.tileLarge
}

/** Rounded icon tile with a 1.5dp border. Decoration: hidden from TalkBack. No shadow. */
@Composable
fun IconTile(
    @DrawableRes icon: Int,
    colors: CategoryColors,
    modifier: Modifier = Modifier,
    size: TileSize = TileSize.Medium,
) {
    val shape = size.shape()
    Box(
        modifier
            .size(size.box)
            .clip(shape)
            .background(colors.container)
            .border(SimplifyTheme.sizes.border, colors.content, shape)
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(size.icon), tint = colors.content)
    }
}

/** Category icon tile. The category name must be shown (or read) next to it. */
@Composable
fun CategoryTile(category: Category, modifier: Modifier = Modifier, size: TileSize = TileSize.Medium) {
    val icon = categoryVisual(category)
    IconTile(icon.iconRes, icon.colors, modifier, size)
}

@Composable
fun categoryLabel(category: Category): String {
    val repo = runCatching { Accounts.current }.getOrNull() ?: return androidx.compose.ui.res.stringResource(category.labelRes)
    val catalogue by repo.categories.collectAsStateWithLifecycle()
    return catalogue.firstOrNull { it.id == category.name }?.title ?: category.name
}

@Composable
fun categoryVisual(category: Category): Category {
    val repo = runCatching { Accounts.current }.getOrNull() ?: return category
    val catalogue by repo.categories.collectAsStateWithLifecycle()
    return catalogue.firstOrNull { it.id == category.name }?.let { Category(it.icon) } ?: category
}

/** Feature tile on Welcome: sand fill, green ink. */
@Composable
fun FeatureTile(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    val c = SimplifyTheme.colors
    IconTile(icon, CategoryColors(c.surfaceSunken, c.heading), modifier, TileSize.Feature)
}
