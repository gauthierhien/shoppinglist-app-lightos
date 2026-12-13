package com.gauthierhien.shoppinglist.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import com.gauthierhien.shoppinglist.ShoppingListApp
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
 * One product of the list (spec 4.3): rename it, check or uncheck it, delete it. Changes apply at
 * once. Category (S2) and Favorite ON / OFF (S3) come later.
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

    private fun confirmDelete() {
        navigateTo({ ConfirmScreen(it, "Delete this product?", "DELETE") }) { yes ->
            if (yes == true) {
                repo.delete(id)
                goBack()
            }
        }
    }
}
