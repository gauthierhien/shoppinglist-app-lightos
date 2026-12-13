package com.gauthierhien.shoppinglist.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gauthierhien.shoppinglist.ShoppingListApp
import com.gauthierhien.shoppinglist.logic.Categories
import com.gauthierhien.shoppinglist.logic.Favorites
import com.gauthierhien.shoppinglist.model.Favorite
import com.thelightphone.lp3Keyboard.ui.LayoutOptions
import com.thelightphone.lp3Keyboard.ui.viewmodel.EnQwertyLp3KeyboardViewModel
import com.thelightphone.lp3Keyboard.ui.viewmodel.Lp3KeyboardViewModel
import com.thelightphone.lp3Keyboard.ui.viewmodel.TextFieldKeyboardCallback
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.LightViewModel
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.rememberKeyboardOptions
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightThemeTokens
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.keyboard.LightEmbeddedLp3Keyboard
import com.thelightphone.sdk.ui.lightClickable
import kotlinx.coroutines.flow.MutableStateFlow

class AddViewModel(val app: ShoppingListApp) : LightViewModel<Unit>() {
    /** Kept here so the typed text survives leaving the screen and coming back (S2: category picker). */
    val field = TextFieldState()
    /** null = automatic: the default category if one is set, else none. */
    val pickedCategoryId = MutableStateFlow<String?>(null)
    /** What the last add did ("Added Milk to Dairy"), cleared by the next key. */
    val note = MutableStateFlow<String?>(null)
}

/**
 * Dedicated add screen: the field on top, the embedded LP3 keyboard always open below.
 *
 * Why not `editText(...)`: on a Light Phone, `editText` hands the whole entry to the LightOS
 * keyboard app, which only returns the text once the user submits. The tool never sees the
 * keystrokes, so nothing can be suggested while typing. The SDK's embedded keyboard
 * ([LightEmbeddedLp3Keyboard]) writes into a [TextFieldState] the tool owns, which is what makes
 * suggestions possible (variant A of the spike: favorites listed under the field).
 *
 * Return (or ADD) adds what is typed and keeps the keyboard up for the next product.
 */
class AddScreen(sealedActivity: SealedLightActivity) : LightScreen<Unit, AddViewModel>(sealedActivity) {
    override val viewModelClass = AddViewModel::class.java
    override fun createViewModel() = AddViewModel(ShoppingListApp.get(lightContext.fileShare))

    @Composable
    override fun Content() {
        val note by viewModel.note.collectAsState()
        val pickedId by viewModel.pickedCategoryId.collectAsState()
        val data by viewModel.app.repo.data.collectAsState()
        val field = viewModel.field
        val query = field.text.toString()

        val keyboard = rememberKeyboard(field) { submit() }

        // A new key clears the previous note, so it always speaks about the last action.
        LaunchedEffect(field) {
            snapshotFlow { field.text.toString() }.collect { if (it.isNotEmpty()) viewModel.note.value = null }
        }

        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Add Product"),
            )

            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 2f.gridUnitsAsDp())) {
                InputLine(query)
                if (data.categories.isNotEmpty()) {
                    LightText(
                        text = "Category: " + (Categories.find(data, pickedId)?.name ?: "Automatic"),
                        variant = LightTextVariant.Detail,
                        lighten = true,
                        modifier = Modifier
                            .padding(top = 0.4f.gridUnitsAsDp())
                            .lightClickable(onClickLabel = "Change category", onClick = ::pickCategory),
                    )
                }
                note?.let {
                    LightText(text = it, variant = LightTextVariant.Detail, modifier = Modifier.padding(top = 0.4f.gridUnitsAsDp()))
                }
                // Variant A of the spike: matching favorites under the field, updated on every key,
                // then the matching products already to buy, greyed, so nobody types them twice.
                val suggestions = Favorites.suggestions(data, query)
                suggestions.forEach { SuggestionRow(it, Categories.find(data, it.categoryId)?.name) }
                Favorites.onTheList(data, query, Favorites.MAX_SUGGESTIONS - suggestions.size).forEach { OnListRow(it.name) }
            }

            LightEmbeddedLp3Keyboard(
                viewModel = keyboard,
                additionalBottomHeight = 5f.gridUnitsAsDp(),
                bottomBar = {
                    LightBottomBar(
                        items = listOf(
                            LightBarButton.Text(text = "DONE", onClick = { goBack() }),
                            null,
                            LightBarButton.Text(text = "ADD", enabled = query.isNotBlank(), onClick = { submit() }),
                        ),
                    )
                },
            )
        }
    }

    /** The typed text, then the cursor, over an underline. */
    @Composable
    private fun InputLine(text: String) {
        val colors = LightThemeTokens.colors
        Column(Modifier.fillMaxWidth().padding(top = 0.5f.gridUnitsAsDp())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LightText(text = text, variant = LightTextVariant.Heading, maxLines = 1, overflow = TextOverflow.Clip)
                Box(Modifier.width(2.dp).height(1.8f.gridUnitsAsDp()).background(colors.content))
            }
            Spacer(Modifier.height(0.5f.gridUnitsAsDp()))
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(colors.content))
        }
    }

    /** One favorite: tap adds it at once, with its own category unless one was picked. */
    @Composable
    private fun SuggestionRow(favorite: Favorite, category: String?) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .lightClickable(onClickLabel = "Add ${favorite.name}") { submit(favorite.name) }
                .padding(vertical = ROW_PADDING.gridUnitsAsDp()),
            horizontalArrangement = Arrangement.spacedBy(0.6f.gridUnitsAsDp()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LightText(text = favorite.name, variant = LightTextVariant.Copy, maxLines = 1, modifier = Modifier.weight(1f))
            category?.let { LightText(text = it, variant = LightTextVariant.Detail, lighten = true, maxLines = 1) }
        }
    }

    @Composable
    private fun OnListRow(name: String) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = ROW_PADDING.gridUnitsAsDp()),
            horizontalArrangement = Arrangement.spacedBy(0.6f.gridUnitsAsDp()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LightText(text = name, variant = LightTextVariant.Copy, lighten = true, maxLines = 1, modifier = Modifier.weight(1f))
            LightText(text = "on the list", variant = LightTextVariant.Detail, lighten = true)
        }
    }

    /** Adds what is typed, clears the field and keeps the keyboard up for the next product. */
    private fun submit(text: String = viewModel.field.text.toString()) {
        val outcome = viewModel.app.repo.add(text, viewModel.pickedCategoryId.value)
        val message = outcome.message ?: return
        viewModel.note.value = message
        viewModel.field.clearText()
    }

    /** The picked category stays for the next products, until changed. */
    private fun pickCategory() {
        navigateTo({ CategoryPickerScreen(it, viewModel.pickedCategoryId.value, noneLabel = "Automatic") }) { result ->
            if (result is CategoryPick.Picked) viewModel.pickedCategoryId.value = result.categoryId
        }
    }
}

private const val ROW_PADDING = 0.45f

/**
 * The embedded LP3 keyboard bound to [field], set up as the SDK's own embedded editor does
 * (LightTextInputEditor.EmbeddedTextInputEditor), minus the parts a single-line field doesn't need.
 */
@Composable
private fun rememberKeyboard(field: TextFieldState, onReturn: () -> Unit): Lp3KeyboardViewModel<*> {
    val options = rememberKeyboardOptions()
    val currentOnReturn by rememberUpdatedState(onReturn)
    val capsTarget = remember { mutableStateOf<Lp3KeyboardViewModel<*>?>(null) }
    val callback = remember(field) {
        TextFieldKeyboardCallback(
            state = field,
            singleLine = true,
            onReturn = { currentOnReturn() },
            onHaptic = {}, // no key haptics: the vibrator needs a Context, which the SDK checker forbids tools to grab
            onCapsModeChange = { caps -> capsTarget.value?.setCapsMode(caps) },
        )
    }
    val keyboard = remember(callback) {
        EnQwertyLp3KeyboardViewModel<Unit>(
            callback,
            keyboardOptionsFlow = options,
            optionsForLayout = { LayoutOptions(!it.isRootLayout) },
        ).also { capsTarget.value = it }
    }
    // covers the initial text and the field cleared after each add, which skip the callback
    LaunchedEffect(callback) {
        snapshotFlow { field.text.toString() }.collect { callback.updateCapsMode() }
    }
    return keyboard
}
