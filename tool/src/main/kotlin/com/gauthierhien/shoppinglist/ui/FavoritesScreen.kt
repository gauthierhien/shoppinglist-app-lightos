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
import com.gauthierhien.shoppinglist.ShoppingListApp
import com.gauthierhien.shoppinglist.logic.Categories
import com.gauthierhien.shoppinglist.logic.Favorites
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

/**
 * The favorites, by name, each with its category (spec 4.5). No batch add: a favorite is made
 * from a product's screen (Favorite: ON). Tap one to rename it, change its category or delete it.
 */
class FavoritesScreen(sealedActivity: SealedLightActivity) : LightScreen<Unit, AppViewModel<Unit>>(sealedActivity) {
    @Suppress("UNCHECKED_CAST")
    override val viewModelClass = AppViewModel::class.java as Class<AppViewModel<Unit>>
    override fun createViewModel() = AppViewModel<Unit>(ShoppingListApp.get(lightContext.fileShare))

    @Composable
    override fun Content() {
        val data by viewModel.app.repo.data.collectAsState()
        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Favorites"),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                if (data.favorites.isEmpty()) {
                    LightText(
                        text = "No favorites yet. Open a product on the list and set Favorite to ON: it will be suggested as you type.",
                        variant = LightTextVariant.Copy,
                        lighten = true,
                        modifier = Modifier.padding(top = 1f.gridUnitsAsDp()),
                    )
                }
                Favorites.sorted(data).forEach { f ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .lightClickable(onClickLabel = "Edit") { navigateTo({ FavoriteScreen(it, f.id) }) }
                            .padding(vertical = 0.5f.gridUnitsAsDp()),
                        horizontalArrangement = Arrangement.spacedBy(0.6f.gridUnitsAsDp()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LightText(text = f.name, variant = LightTextVariant.Copy, maxLines = 1, modifier = Modifier.weight(1f))
                        Categories.find(data, f.categoryId)?.let {
                            LightText(text = it.name, variant = LightTextVariant.Detail, lighten = true, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
