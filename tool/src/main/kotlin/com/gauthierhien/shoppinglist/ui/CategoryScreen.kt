package com.gauthierhien.shoppinglist.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import com.gauthierhien.shoppinglist.ShoppingListApp
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.textentry.LightTextEditResult
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter

/** One category: rename it or delete it (its products move to Other). */
class CategoryScreen(sealedActivity: SealedLightActivity, private val id: String) :
    LightScreen<Unit, AppViewModel<Unit>>(sealedActivity) {
    @Suppress("UNCHECKED_CAST")
    override val viewModelClass = AppViewModel::class.java as Class<AppViewModel<Unit>>
    override fun createViewModel() = AppViewModel<Unit>(ShoppingListApp.get(lightContext.fileShare))

    private val repo get() = viewModel.app.repo

    @Composable
    override fun Content() {
        repo.data.collectAsState().value // recompose when the category changes
        val category = repo.category(id) ?: return

        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Category"),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                ValueField("Name", category.name, onClick = ::rename)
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
        val category = repo.category(id) ?: return
        editText(title = "Category", text = category.name, singleLine = true, submitLabel = "DONE") { result ->
            if (result is LightTextEditResult.Submitted) repo.renameCategory(id, result.text)
        }
    }

    private fun confirmDelete() {
        navigateTo({ ConfirmScreen(it, "Delete this category? Its products move to Other.", "DELETE") }) { yes ->
            if (yes == true) {
                repo.deleteCategory(id)
                goBack()
            }
        }
    }
}
