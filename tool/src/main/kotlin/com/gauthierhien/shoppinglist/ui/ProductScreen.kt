package com.gauthierhien.shoppinglist.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.gauthierhien.shoppinglist.spike.FavoriteVariant
import com.gauthierhien.shoppinglist.spike.SpikeStore
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.textentry.LightTextEditResult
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
 * One product of the list: rename, change category (with "New Category" on the fly), and in
 * favorite variant 1, add it to or remove it from the favorites. Changes apply at once (spike).
 */
class ProductScreen(sealedActivity: SealedLightActivity, private val id: Int) : SimpleLightScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        SpikeStore.state.collectAsState().value
        val favoriteVariant by SpikeStore.favoriteVariant.collectAsState()
        val item = SpikeStore.item(id) ?: return
        val favorite = SpikeStore.isFavorite(item)

        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Product"),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                ValueField("Name", item.name, onClick = ::rename)
                ValueField("Category", SpikeStore.category(item.categoryId)?.name ?: SpikeStore.OTHER, onClick = ::pickCategory)
                if (favoriteVariant == FavoriteVariant.DETAIL) {
                    // Gauthier's idea: a plain field, ON / OFF, tap to switch.
                    ValueField("Favorite", if (favorite) "ON" else "OFF", onClick = { SpikeStore.toggleFavorite(id) })
                }
            }
            LightBottomBar(
                items = listOf(
                    LightBarButton.Text(
                        text = if (item.purchased) "UNCHECK" else "CHECK",
                        onClick = { SpikeStore.toggle(id); goBack() },
                    ),
                    null,
                    LightBarButton.LightIcon(icon = LightIcons.TRASH, contentDescription = "Delete", onClick = ::confirmDelete),
                ),
            )
        }
    }

    private fun rename() {
        val item = SpikeStore.item(id) ?: return
        editText(title = "Product", text = item.name, singleLine = true, submitLabel = "DONE") { result ->
            if (result is LightTextEditResult.Submitted) SpikeStore.rename(id, result.text)
        }
    }

    private fun pickCategory() {
        val item = SpikeStore.item(id) ?: return
        navigateTo({ CategoryPickerScreen(it, item.categoryId, noneLabel = SpikeStore.OTHER) }) { result ->
            if (result is CategoryPick.Picked) SpikeStore.setCategory(id, result.categoryId)
        }
    }

    private fun confirmDelete() {
        navigateTo({ ConfirmScreen(it, "Delete this product?", "DELETE") }) { yes ->
            if (yes == true) {
                SpikeStore.delete(id)
                goBack()
            }
        }
    }
}
