package com.gauthierhien.shoppinglist.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.gauthierhien.shoppinglist.ShoppingListApp
import com.gauthierhien.shoppinglist.logic.Categories
import com.gauthierhien.shoppinglist.model.Category
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.textentry.LightTextEditResult
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIconConfiguration
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

/**
 * Categories, kept deliberately simple (spec 4.3, point 15): the default category on top, then
 * the categories in list order. Tap one to rename or delete it; REORDER shows UP / DOWN arrows
 * on each row (no drag, no long-press); + creates one.
 */
class CategoriesScreen(sealedActivity: SealedLightActivity) :
    LightScreen<Unit, AppViewModel<Unit>>(sealedActivity) {
    @Suppress("UNCHECKED_CAST")
    override val viewModelClass = AppViewModel::class.java as Class<AppViewModel<Unit>>
    override fun createViewModel() = AppViewModel<Unit>(ShoppingListApp.get(lightContext.fileShare))

    private val repo get() = viewModel.app.repo

    @Composable
    override fun Content() {
        val data by repo.data.collectAsState()
        var reordering by remember { mutableStateOf(false) }

        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Categories"),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                ValueField(
                    "Default category",
                    Categories.find(data, data.defaultCategoryId)?.name ?: "None",
                    onClick = if (reordering) null else ::pickDefault,
                )
                if (data.categories.isEmpty()) {
                    LightText(
                        text = "No categories yet. Add one to group the list by shelf or by shop.",
                        variant = LightTextVariant.Copy,
                        lighten = true,
                        modifier = Modifier.padding(top = 1f.gridUnitsAsDp()),
                    )
                }
                Spacer(Modifier.height(0.6f.gridUnitsAsDp()))
                data.categories.forEachIndexed { index, c ->
                    CategoryRow(c, reordering, first = index == 0, last = index == data.categories.lastIndex)
                }
            }
            LightBottomBar(
                items = if (reordering) {
                    listOf(null, LightBarButton.Text(text = "DONE", onClick = { reordering = false }), null)
                } else {
                    listOf(
                        if (data.categories.size < 2) null else LightBarButton.Text(text = "REORDER", onClick = { reordering = true }),
                        null,
                        LightBarButton.LightIcon(icon = LightIcons.ADD, contentDescription = "New category", onClick = ::create),
                    )
                },
            )
        }
    }

    @Composable
    private fun CategoryRow(category: Category, reordering: Boolean, first: Boolean, last: Boolean) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.8f.gridUnitsAsDp()),
        ) {
            LightText(
                text = category.name,
                variant = LightTextVariant.Copy,
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (reordering) Modifier
                        else Modifier.lightClickable(onClickLabel = "Edit") { navigateTo({ CategoryScreen(it, category.id) }) },
                    )
                    .padding(vertical = ROW_PADDING.gridUnitsAsDp()),
            )
            if (reordering) {
                Arrow(LightIcons.UP, "Move up", enabled = !first) { repo.moveCategory(category.id, -1) }
                Arrow(LightIcons.DOWN, "Move down", enabled = !last) { repo.moveCategory(category.id, +1) }
            }
        }
    }

    @Composable
    private fun Arrow(icon: LightIconConfiguration, label: String, enabled: Boolean, onClick: () -> Unit) {
        Box(
            Modifier
                .then(if (enabled) Modifier.lightClickable(onClickLabel = label, onClick = onClick) else Modifier)
                .padding(vertical = ROW_PADDING.gridUnitsAsDp()),
        ) {
            if (enabled) LightIcon(icon = icon, size = ICON_SIZE, contentDescription = label)
            else Box(Modifier.padding(ICON_SIZE.gridUnitsAsDp() / 2))
        }
    }

    private fun pickDefault() {
        navigateTo({ CategoryPickerScreen(it, repo.data.value.defaultCategoryId, noneLabel = "None", title = "Default Category") }) { result ->
            if (result is CategoryPick.Picked) repo.setDefaultCategory(result.categoryId)
        }
    }

    private fun create() {
        editText(title = "New Category", text = "", singleLine = true, submitLabel = "SAVE") { result ->
            if (result is LightTextEditResult.Submitted) repo.createCategory(result.text)
        }
    }

    private companion object {
        const val ICON_SIZE = 1.6f
        const val ROW_PADDING = 0.5f
    }
}
