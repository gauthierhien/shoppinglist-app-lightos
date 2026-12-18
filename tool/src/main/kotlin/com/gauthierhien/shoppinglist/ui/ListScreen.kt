package com.gauthierhien.shoppinglist.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.gauthierhien.shoppinglist.ShoppingListApp
import com.gauthierhien.shoppinglist.logic.Categories
import com.gauthierhien.shoppinglist.logic.ShoppingList
import com.gauthierhien.shoppinglist.model.Item
import com.gauthierhien.shoppinglist.share.ShareStatus
import com.thelightphone.sdk.InitialScreen
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTheme
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

class ListViewModel(val app: ShoppingListApp) : LightViewModel<Unit>()

/**
 * The shopping list (spec 4.1): products to buy, grouped by category once one exists (the rest
 * under "Other"), then purchased ones checked and struck through.
 */
@InitialScreen
class ListScreen(sealedActivity: SealedLightActivity) : LightScreen<Unit, ListViewModel>(sealedActivity) {
    override val viewModelClass = ListViewModel::class.java
    override fun createViewModel() = ListViewModel(ShoppingListApp.get(lightContext))

    private val repo get() = viewModel.app.repo

    /** Opening the tool or coming back to it catches up with the other phone (spec 6.4). */
    override fun willShow() {
        viewModel.app.sync.onOpen()
    }

    override fun onAppPause() {
        viewModel.app.sharing.dismissStoppedNote()
    }

    @Composable
    override fun Content() {
        val data by repo.data.collectAsState()
        val share by viewModel.app.sharing.status.collectAsState()
        val stoppedElsewhere by viewModel.app.sharing.stoppedElsewhere.collectAsState()
        val toBuy = ShoppingList.toBuy(data.items)
        val purchased = ShoppingList.purchased(data.items)

        Scaffold {
            LightTopBar(center = LightTopBarCenter.Text("Shopping List"))

            ScrollColumn(Modifier.weight(1f)) {
                (if (stoppedElsewhere) "Sharing was stopped on the other phone." else shareNotice(share))?.let {
                    LightText(
                        text = it,
                        variant = LightTextVariant.Fine,
                        lighten = true,
                        modifier = Modifier.padding(top = 0.5f.gridUnitsAsDp()),
                    )
                }
                if (toBuy.isEmpty()) {
                    // The iOS draft's empty state, kept as is (point 13).
                    LightText(
                        text = "Nothing to buy.",
                        variant = LightTextVariant.Copy,
                        modifier = Modifier.padding(top = 1f.gridUnitsAsDp()),
                    )
                    LightText(text = "You are fulfilled.", variant = LightTextVariant.Copy, lighten = true)
                }
                Categories.sections(data).forEach { section ->
                    section.title?.let { SectionHeader(it) }
                    section.items.forEach { ItemRow(it) }
                }
                if (purchased.isNotEmpty()) {
                    SectionHeader("Purchased")
                    purchased.forEach { ItemRow(it) }
                }
                Spacer(Modifier.height(1f.gridUnitsAsDp()))
            }

            LightBottomBar(
                items = listOf(
                    // Gauthier's layout: gear on the left, CLEAR in the middle, + on the right.
                    LightBarButton.LightIcon(icon = LightIcons.SETTINGS, contentDescription = "Settings", onClick = {
                        navigateTo({ SettingsScreen(it) })
                    }),
                    if (purchased.isEmpty()) {
                        null
                    } else {
                        // Point 10: one tap, no confirmation, like the iOS draft.
                        LightBarButton.Text(text = "CLEAR", contentDescription = "Clear purchased", onClick = { repo.clearPurchased() })
                    },
                    LightBarButton.LightIcon(icon = LightIcons.ADD, contentDescription = "Add", onClick = {
                        navigateTo({ AddScreen(it) })
                    }),
                ),
            )
        }
    }

    @Composable
    private fun SectionHeader(title: String) {
        LightText(
            text = title.uppercase(),
            variant = LightTextVariant.Detail,
            lighten = true,
            modifier = Modifier.padding(top = 1f.gridUnitsAsDp(), bottom = 0.2f.gridUnitsAsDp()),
        )
    }

    /** Checkbox (tap toggles) and name (tap opens the product). */
    @Composable
    private fun ItemRow(item: Item) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(0.6f.gridUnitsAsDp()),
        ) {
            Box(
                modifier = Modifier
                    .lightClickable(onClickLabel = if (item.purchased) "Uncheck" else "Check") { repo.toggle(item.id) }
                    .padding(vertical = ROW_PADDING.gridUnitsAsDp()),
            ) {
                // LightIcon always takes the theme's content color: a purchased product gets the
                // secondary gray as content, so the circle matches its struck-through name.
                val colors = LightThemeTokens.colors
                LightTheme(colors = if (item.purchased) colors.copy(content = colors.contentSecondary) else colors) {
                    LightIcon(
                        icon = if (item.purchased) LightIcons.SELECT_ON else LightIcons.SELECT_OFF,
                        size = ICON_SIZE,
                        contentDescription = if (item.purchased) "Purchased" else "To buy",
                    )
                }
            }
            LightText(
                text = item.name,
                variant = LightTextVariant.Copy,
                strikethrough = item.purchased,
                lighten = item.purchased,
                modifier = Modifier
                    .weight(1f)
                    .lightClickable(onClickLabel = "Edit") { navigateTo({ ProductScreen(it, item.id) }) }
                    .padding(vertical = ROW_PADDING.gridUnitsAsDp()),
            )
        }
    }

    private companion object {
        /** One quiet line when sharing hit a problem; nothing when all is well or not sharing. */
        fun shareNotice(status: ShareStatus): String? {
            val on = status as? ShareStatus.On ?: return null
            return when (on.problem) {
                null -> null
                ShareStatus.Problem.Offline ->
                    if (on.pending) "Offline. Your changes will be shared later." else "Offline. The list may not be up to date."
                ShareStatus.Problem.Unavailable -> "Sharing is unavailable right now."
                ShareStatus.Problem.Gone -> "Sharing stopped working. See Settings."
            }
        }

        const val ICON_SIZE = 1.6f
        const val ROW_PADDING = 0.5f
    }
}
