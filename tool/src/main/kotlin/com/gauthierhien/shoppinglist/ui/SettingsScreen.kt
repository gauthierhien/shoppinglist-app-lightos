package com.gauthierhien.shoppinglist.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.gauthierhien.shoppinglist.ShoppingListApp
import com.gauthierhien.shoppinglist.share.ShareStatus
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter

/** The gear of the list: categories, favorites, and sharing with another phone. */
class SettingsScreen(sealedActivity: SealedLightActivity) : LightScreen<Unit, AppViewModel<Unit>>(sealedActivity) {
    @Suppress("UNCHECKED_CAST")
    override val viewModelClass = AppViewModel::class.java as Class<AppViewModel<Unit>>
    override fun createViewModel() = AppViewModel<Unit>(ShoppingListApp.get(lightContext))

    @Composable
    override fun Content() {
        val data by viewModel.app.repo.data.collectAsState()
        val sharing by viewModel.app.sharing.status.collectAsState()
        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Settings"),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                ValueField("Categories", count(data.categories.size), onClick = { navigateTo({ CategoriesScreen(it) }) })
                ValueField("Favorites", count(data.favorites.size), onClick = { navigateTo({ FavoritesScreen(it) }) })
                ValueField("Sharing", if (sharing is ShareStatus.Off) "Off" else "On", onClick = { navigateTo({ ShareScreen(it) }) })
            }
        }
    }

    private fun count(n: Int) = if (n == 0) "None" else n.toString()
}
