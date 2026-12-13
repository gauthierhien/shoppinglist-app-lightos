package com.gauthierhien.shoppinglist.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import com.gauthierhien.shoppinglist.ShoppingListApp
import com.gauthierhien.shoppinglist.logic.Categories
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.textentry.LightTextEditResult
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter

/** One favorite: its name, its category (used when it is added), delete. */
class FavoriteScreen(sealedActivity: SealedLightActivity, private val id: String) :
    LightScreen<Unit, AppViewModel<Unit>>(sealedActivity) {
    @Suppress("UNCHECKED_CAST")
    override val viewModelClass = AppViewModel::class.java as Class<AppViewModel<Unit>>
    override fun createViewModel() = AppViewModel<Unit>(ShoppingListApp.get(lightContext.fileShare))

    private val repo get() = viewModel.app.repo

    @Composable
    override fun Content() {
        repo.data.collectAsState().value // recompose when the favorite changes
        val favorite = repo.favorite(id) ?: return

        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Favorite"),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                ValueField("Name", favorite.name, onClick = ::rename)
                ValueField("Category", repo.category(favorite.categoryId)?.name ?: Categories.OTHER, onClick = ::pickCategory)
            }
            LightBottomBar(
                items = listOf(
                    null,
                    null,
                    LightBarButton.LightIcon(icon = LightIcons.TRASH, contentDescription = "Delete", onClick = ::confirmDelete),
                ),
            )
        }
    }

    private fun rename() {
        val favorite = repo.favorite(id) ?: return
        editText(title = "Favorite", text = favorite.name, singleLine = true, submitLabel = "DONE") { result ->
            if (result is LightTextEditResult.Submitted) repo.renameFavorite(id, result.text)
        }
    }

    private fun pickCategory() {
        val favorite = repo.favorite(id) ?: return
        navigateTo({ CategoryPickerScreen(it, favorite.categoryId, noneLabel = Categories.OTHER) }) { result ->
            if (result is CategoryPick.Picked) repo.setFavoriteCategory(id, result.categoryId)
        }
    }

    private fun confirmDelete() {
        navigateTo({ ConfirmScreen(it, "Delete this favorite? It stays on the list if it is there.", "DELETE") }) { yes ->
            if (yes == true) {
                repo.deleteFavorite(id)
                goBack()
            }
        }
    }
}
