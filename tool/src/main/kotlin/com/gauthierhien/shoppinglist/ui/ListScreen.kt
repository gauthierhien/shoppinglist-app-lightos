package com.gauthierhien.shoppinglist.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.gauthierhien.shoppinglist.spike.FavoriteVariant
import com.gauthierhien.shoppinglist.spike.Item
import com.gauthierhien.shoppinglist.spike.SpikeStore
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

/**
 * The shopping list: products to buy grouped by category (uncategorized ones under "Other" once
 * a category exists), then purchased ones, checked and struck through.
 */
@InitialScreen
class ListScreen(sealedActivity: SealedLightActivity) : SimpleLightScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val state by SpikeStore.state.collectAsState()
        val favoriteVariant by SpikeStore.favoriteVariant.collectAsState()
        val toBuy = state.items.filter { !it.purchased }
        val purchased = state.items.filter { it.purchased }.sortedByDescending { it.order }

        Scaffold {
            LightTopBar(center = LightTopBarCenter.Text("Shopping List"))

            ScrollColumn(Modifier.weight(1f)) {
                if (state.items.isEmpty()) {
                    LightText(
                        text = "Nothing to buy.",
                        variant = LightTextVariant.Copy,
                        lighten = true,
                        modifier = Modifier.padding(top = 1f.gridUnitsAsDp()),
                    )
                }
                val sections = state.categories.map { c -> c.name to toBuy.filter { it.categoryId == c.id } } +
                    (SpikeStore.OTHER to toBuy.filter { SpikeStore.category(it.categoryId) == null })
                val showHeaders = state.categories.isNotEmpty()
                sections.filter { it.second.isNotEmpty() }.forEach { (title, items) ->
                    if (showHeaders) SectionHeader(title)
                    items.sortedBy { it.order }.forEach { ItemRow(it, favoriteVariant) }
                }
                if (purchased.isNotEmpty()) {
                    SectionHeader("Purchased")
                    purchased.forEach { ItemRow(it, favoriteVariant) }
                }
                Spacer(Modifier.height(1f.gridUnitsAsDp()))
            }

            LightBottomBar(
                items = listOf(
                    if (purchased.isEmpty()) null
                    else LightBarButton.Text(text = "CLEAR", contentDescription = "Clear purchased", onClick = ::confirmClear),
                    LightBarButton.LightIcon(icon = LightIcons.SETTINGS, contentDescription = "Spike options", onClick = {
                        navigateTo({ SpikeOptionsScreen(it) })
                    }),
                    LightBarButton.LightIcon(icon = LightIcons.ADD, contentDescription = "Add", onClick = {
                        navigateTo({ AddScreen(it) })
                    }),
                ),
            )
        }
    }

    @Composable
    private fun SectionHeader(title: String) {
        LightText(
            text = title.uppercase(),
            variant = LightTextVariant.Detail,
            lighten = true,
            modifier = Modifier.padding(top = 1f.gridUnitsAsDp(), bottom = 0.2f.gridUnitsAsDp()),
        )
    }

    /** Checkbox (tap toggles), name (tap opens the product), and in variant 2 a star (tap toggles the favorite). */
    @Composable
    private fun ItemRow(item: Item, favoriteVariant: FavoriteVariant) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(0.6f.gridUnitsAsDp()),
        ) {
            Box(
                modifier = Modifier
                    .lightClickable(onClickLabel = if (item.purchased) "Uncheck" else "Check") { SpikeStore.toggle(item.id) }
                    .padding(vertical = ROW_PADDING.gridUnitsAsDp()),
            ) {
                LightIcon(
                    icon = if (item.purchased) LightIcons.SELECT_ON else LightIcons.SELECT_OFF,
                    size = ICON_SIZE,
                    contentDescription = if (item.purchased) "Purchased" else "To buy",
                )
            }
            LightText(
                text = item.name,
                variant = LightTextVariant.Copy,
                strikethrough = item.purchased,
                lighten = item.purchased,
                modifier = Modifier
                    .weight(1f)
                    .lightClickable(onClickLabel = "Edit") { navigateTo({ ProductScreen(it, item.id) }) }
                    .padding(vertical = ROW_PADDING.gridUnitsAsDp()),
            )
            if (favoriteVariant == FavoriteVariant.ROW) {
                val favorite = SpikeStore.isFavorite(item)
                Box(
                    modifier = Modifier
                        .lightClickable(onClickLabel = if (favorite) "Remove from favorites" else "Add to favorites") {
                            SpikeStore.toggleFavorite(item.id)
                        }
                        .padding(vertical = ROW_PADDING.gridUnitsAsDp()),
                ) {
                    LightIcon(
                        icon = if (favorite) LightIcons.STAR else LightIcons.STAR_OUTLINE,
                        size = ICON_SIZE,
                        contentDescription = if (favorite) "Favorite" else "Not a favorite",
                    )
                }
            }
        }
    }

    private fun confirmClear() {
        val count = SpikeStore.state.value.items.count { it.purchased }
        val question = if (count == 1) "Clear 1 purchased product?" else "Clear $count purchased products?"
        navigateTo({ ConfirmScreen(it, question, "CLEAR") }) { yes ->
            if (yes == true) SpikeStore.clearPurchased()
        }
    }

    private companion object {
        const val ICON_SIZE = 1.6f
        const val ROW_PADDING = 0.5f
    }
}
