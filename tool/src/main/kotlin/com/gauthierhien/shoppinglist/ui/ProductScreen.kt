package com.gauthierhien.shoppinglist.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import com.gauthierhien.shoppinglist.ShoppingListApp
import com.gauthierhien.shoppinglist.logic.Categories
import com.gauthierhien.shoppinglist.logic.Favorites
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.textentry.LightTextEditResult
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter

class ProductViewModel(val app: ShoppingListApp) : LightViewModel<Unit>()

/**
 * One product of the list (spec 4.3): rename it, change its category (with "New Category" on
 * the fly), make it a favorite (ON / OFF), check or uncheck it, delete it. Changes apply at once.
 */
class ProductScreen(sealedActivity: SealedLightActivity, private val id: String) :
    LightScreen<Unit, ProductViewModel>(sealedActivity) {
    override val viewModelClass = ProductViewModel::class.java
    override fun createViewModel() = ProductViewModel(ShoppingListApp.get(lightContext.fileShare))

    private val repo get() = viewModel.app.repo

    @Composable
    override fun Content() {
        repo.data.collectAsState().value // recompose when the product changes
        val item = repo.find(id) ?: return

        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Product"),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                ValueField("Name", item.name, onClick = ::rename)
                ValueField("Category", repo.category(item.categoryId)?.name ?: Categories.OTHER, onClick = ::pickCategory)
                // Gauthier's idea, kept after the spike: a plain field, tap to switch.
                ValueField(
                    "Favorite",
                    if (Favorites.isFavorite(repo.data.value, item)) "ON" else "OFF",
                    onClick = { repo.toggleFavorite(id) },
                )
            }
            LightBottomBar(
                items = listOf(
                    LightBarButton.Text(
                        text = if (item.purchased) "UNCHECK" else "CHECK",
                        onClick = { repo.toggle(id); goBack() },
                    ),
                    null,
                    LightBarButton.LightIcon(icon = LightIcons.TRASH, contentDescription = "Delete", onClick = ::confirmDelete),
                ),
            )
        }
    }

    private fun rename() {
        val item = repo.find(id) ?: return
        editText(title = "Product", text = item.name, singleLine = true, submitLabel = "DONE") { result ->
            if (result is LightTextEditResult.Submitted) repo.rename(id, result.text)
        }
    }

    private fun pickCategory() {
        val item = repo.find(id) ?: return
        navigateTo({ CategoryPickerScreen(it, item.categoryId, noneLabel = Categories.OTHER) }) { result ->
            if (result is CategoryPick.Picked) repo.setCategory(id, result.categoryId)
        }
    }

    private fun confirmDelete() {
        navigateTo({ ConfirmScreen(it, "Delete this product?", "DELETE") }) { yes ->
            if (yes == true) {
                repo.delete(id)
                goBack()
            }
        }
    }
}
