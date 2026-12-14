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
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.textentry.LightTextEditResult
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

/** The repository, for screens that need nothing else. */
class AppViewModel<T>(val app: ShoppingListApp) : LightViewModel<T>()

sealed interface CategoryPick {
    /** [categoryId] null = the screen's "none" choice ("Other", "Automatic" or "None"). */
    data class Picked(val categoryId: String?) : CategoryPick
}

/**
 * Pick a category, or create one on the fly (spec 4.3): "New Category" opens the LightOS text
 * editor and picks the new category straight away. Back leaves the choice unchanged.
 */
class CategoryPickerScreen(
    sealedActivity: SealedLightActivity,
    private val currentId: String?,
    private val noneLabel: String,
    private val title: String = "Category",
) : LightScreen<CategoryPick, AppViewModel<CategoryPick>>(sealedActivity) {
    @Suppress("UNCHECKED_CAST")
    override val viewModelClass = AppViewModel::class.java as Class<AppViewModel<CategoryPick>>
    override fun createViewModel() = AppViewModel<CategoryPick>(ShoppingListApp.get(lightContext.fileShare))

    private val repo get() = viewModel.app.repo

    @Composable
    override fun Content() {
        val data by repo.data.collectAsState()
        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text(title),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                Choice(noneLabel, currentId == null) { goBack(CategoryPick.Picked(null)) }
                data.categories.forEach { c -> Choice(c.name, c.id == currentId) { goBack(CategoryPick.Picked(c.id)) } }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .lightClickable(onClickLabel = "New category", onClick = ::create)
                        .padding(vertical = ROW_PADDING.gridUnitsAsDp()),
                    horizontalArrangement = Arrangement.spacedBy(0.6f.gridUnitsAsDp()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LightIcon(icon = LightIcons.ADD, size = ICON_SIZE, contentDescription = null)
                    LightText(text = "New Category", variant = LightTextVariant.Copy)
                }
            }
        }
    }

    @Composable
    private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth().lightClickable(onClick = onClick).padding(vertical = ROW_PADDING.gridUnitsAsDp()),
            horizontalArrangement = Arrangement.spacedBy(0.6f.gridUnitsAsDp()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LightIcon(icon = if (selected) LightIcons.SELECT_ON else LightIcons.SELECT_OFF, size = ICON_SIZE, contentDescription = null)
            LightText(text = label, variant = LightTextVariant.Copy)
        }
    }

    private fun create() {
        editText(title = "New Category", text = "", singleLine = true, submitLabel = "SAVE") { result ->
            if (result is LightTextEditResult.Submitted) {
                repo.createCategory(result.text)?.let { goBack(CategoryPick.Picked(it.id)) }
            }
        }
    }

    private companion object {
        const val ICON_SIZE = 1.6f
        const val ROW_PADDING = 0.5f
    }
}
