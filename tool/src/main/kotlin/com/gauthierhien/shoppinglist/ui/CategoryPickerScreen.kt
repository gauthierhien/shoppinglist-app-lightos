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
import com.gauthierhien.shoppinglist.spike.SpikeStore
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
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

sealed interface CategoryPick {
    /** [categoryId] null = the screen's "none" choice ("Other", or "Automatic" on the add screen). */
    data class Picked(val categoryId: Int?) : CategoryPick
}

/**
 * Pick a category, or create one on the fly: "New Category" opens the LightOS text editor and
 * picks the new category straight away. Back leaves the choice unchanged.
 */
class CategoryPickerScreen(
    sealedActivity: SealedLightActivity,
    private val currentId: Int?,
    private val noneLabel: String,
) : SimpleLightScreen<CategoryPick>(sealedActivity) {

    @Composable
    override fun Content() {
        val state by SpikeStore.state.collectAsState()
        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Category"),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                Choice(noneLabel, currentId == null) { goBack(CategoryPick.Picked(null)) }
                state.categories.forEach { c -> Choice(c.name, c.id == currentId) { goBack(CategoryPick.Picked(c.id)) } }
                Row(
                    modifier = Modifier.fillMaxWidth().lightClickable(onClickLabel = "New category", onClick = ::create)
                        .padding(vertical = 0.5f.gridUnitsAsDp()),
                    horizontalArrangement = Arrangement.spacedBy(0.6f.gridUnitsAsDp()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LightIcon(icon = LightIcons.ADD, size = 1.6f, contentDescription = null)
                    LightText(text = "New Category", variant = LightTextVariant.Copy)
                }
            }
        }
    }

    @Composable
    private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth().lightClickable(onClick = onClick).padding(vertical = 0.5f.gridUnitsAsDp()),
            horizontalArrangement = Arrangement.spacedBy(0.6f.gridUnitsAsDp()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LightIcon(icon = if (selected) LightIcons.SELECT_ON else LightIcons.SELECT_OFF, size = 1.6f, contentDescription = null)
            LightText(text = label, variant = LightTextVariant.Copy)
        }
    }

    private fun create() {
        editText(title = "New Category", text = "", singleLine = true, submitLabel = "SAVE") { result ->
            if (result is LightTextEditResult.Submitted) {
                SpikeStore.createCategory(result.text)?.let { goBack(CategoryPick.Picked(it.id)) }
            }
        }
    }
}
