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
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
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
import com.gauthierhien.shoppinglist.spike.AddOutcome
import com.gauthierhien.shoppinglist.spike.AddVariant
import com.gauthierhien.shoppinglist.spike.Favorite
import com.gauthierhien.shoppinglist.spike.SpikeStore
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

class AddViewModel : LightViewModel<Unit>() {
    /** Kept here so the typed text survives a trip to the category picker. */
    val field = TextFieldState()
    /** null = automatic: the matching favorite's category, else "Other". */
    val pickedCategoryId = MutableStateFlow<Int?>(null)
    val note = MutableStateFlow<String?>(null)
}

/**
 * Dedicated add screen: the field on top, the embedded LP3 keyboard always open below.
 *
 * Why not `editText(...)`: on a Light Phone, `editText` hands the whole entry to the LightOS
 * keyboard app, which only returns the text once the user submits. The tool never sees the
 * keystrokes, so nothing can be suggested while typing. The SDK's embedded keyboard
 * ([LightEmbeddedLp3Keyboard]) writes into a [TextFieldState] the tool owns, which is what makes
 * suggestions possible. Three variants (spike options on the list screen):
 * - A: up to four matching favorites under the field, updated on every key;
 * - B: the best match completes the word inline, in grey; the arrow key (or a tap) accepts it;
 * - C: every favorite listed before typing (most recent first), narrowed down as you type.
 *
 * Return (or ADD) adds what is typed and keeps the keyboard up for the next product.
 */
class AddScreen(sealedActivity: SealedLightActivity) : LightScreen<Unit, AddViewModel>(sealedActivity) {
    override val viewModelClass = AddViewModel::class.java
    override fun createViewModel() = AddViewModel()

    @Composable
    override fun Content() {
        val variant by SpikeStore.addVariant.collectAsState()
        val pickedId by viewModel.pickedCategoryId.collectAsState()
        val note by viewModel.note.collectAsState()
        SpikeStore.state.collectAsState().value // recompose when the list changes
        val field = viewModel.field
        val query = field.text.toString()

        val keyboard = rememberKeyboard(field) { submit(field.text.toString()) }

        // A new key clears the previous note, so it always speaks about the last action.
        LaunchedEffect(field) {
            snapshotFlow { field.text.toString() }.collect { if (it.isNotEmpty()) viewModel.note.value = null }
        }

        val completion = if (variant == AddVariant.INLINE) SpikeStore.completion(query) else null

        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Add Product"),
            )

            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 2f.gridUnitsAsDp())) {
                InputLine(query, completion?.name?.substring(query.trimStart().length.coerceAtMost(completion.name.length))) {
                    completion?.let { field.setTextAndPlaceCursorAtEnd(it.name) }
                }

                Row(Modifier.fillMaxWidth().padding(top = 0.4f.gridUnitsAsDp()), horizontalArrangement = Arrangement.SpaceBetween) {
                    LightText(
                        text = "Category: " + (SpikeStore.category(pickedId)?.name ?: "Automatic"),
                        variant = LightTextVariant.Detail,
                        lighten = true,
                        modifier = Modifier.lightClickable(onClickLabel = "Change category", onClick = ::pickCategory),
                    )
                }
                note?.let {
                    LightText(text = it, variant = LightTextVariant.Detail, modifier = Modifier.padding(top = 0.3f.gridUnitsAsDp()))
                }

                when (variant) {
                    AddVariant.SUGGESTIONS -> if (query.isNotBlank()) {
                        val list = SpikeStore.suggestions(query).take(4)
                        list.forEach { SuggestionRow(it) }
                        OnListRows(query, 4 - list.size)
                    }
                    AddVariant.INLINE -> Unit
                    AddVariant.BROWSE -> ScrollColumn(Modifier.weight(1f).padding(top = 0.3f.gridUnitsAsDp())) {
                        val list = SpikeStore.suggestions(query)
                        if (list.isEmpty() && query.isNotBlank()) {
                            LightText(text = "No favorite matches.", variant = LightTextVariant.Detail, lighten = true)
                        }
                        list.forEach { SuggestionRow(it) }
                        if (query.isNotBlank()) OnListRows(query, 3)
                    }
                }
            }

            LightEmbeddedLp3Keyboard(
                viewModel = keyboard,
                additionalBottomHeight = 5f.gridUnitsAsDp(),
                bottomBar = {
                    LightBottomBar(
                        items = listOf(
                            LightBarButton.Text(text = "DONE", onClick = { goBack() }),
                            LightBarButton.Text(text = "ADD", enabled = query.isNotBlank(), onClick = { submit(field.text.toString()) }),
                            if (variant == AddVariant.INLINE) {
                                LightBarButton.LightIcon(
                                    icon = LightIcons.ARROW_RIGHT,
                                    contentDescription = "Complete",
                                    enabled = completion != null,
                                    onClick = { completion?.let { field.setTextAndPlaceCursorAtEnd(it.name) } },
                                )
                            } else {
                                null
                            },
                        ),
                    )
                },
            )
        }
    }

    /** The typed text, then (variant B) the rest of the suggested name in grey, then the cursor. */
    @Composable
    private fun InputLine(text: String, ghost: String?, onGhostTap: () -> Unit) {
        val colors = LightThemeTokens.colors
        Column(Modifier.fillMaxWidth().padding(top = 0.5f.gridUnitsAsDp())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LightText(text = text, variant = LightTextVariant.Heading, maxLines = 1, overflow = TextOverflow.Clip)
                Box(Modifier.width(2.dp).height(1.8f.gridUnitsAsDp()).background(colors.content))
                if (!ghost.isNullOrEmpty()) {
                    LightText(
                        text = ghost,
                        variant = LightTextVariant.Heading,
                        lighten = true,
                        maxLines = 1,
                        modifier = Modifier.lightClickable(onClickLabel = "Complete", onClick = onGhostTap),
                    )
                }
            }
            Spacer(Modifier.height(0.5f.gridUnitsAsDp()))
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(colors.content))
        }
    }

    /** One favorite: tap adds it at once, with its own category unless one was picked. */
    @Composable
    private fun SuggestionRow(favorite: Favorite) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .lightClickable(onClickLabel = "Add ${favorite.name}") { submit(favorite.name) }
                .padding(vertical = 0.45f.gridUnitsAsDp()),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LightText(text = favorite.name, variant = LightTextVariant.Copy, maxLines = 1, modifier = Modifier.weight(1f))
            SpikeStore.category(favorite.categoryId)?.let {
                LightText(text = it.name, variant = LightTextVariant.Detail, lighten = true, maxLines = 1)
            }
        }
    }

    /** Products already on the list that match, greyed out: saves typing a name that would add nothing. */
    @Composable
    private fun OnListRows(query: String, max: Int) {
        if (max <= 0) return
        SpikeStore.state.value.items
            .filter { !it.purchased && it.name.contains(query.trim(), ignoreCase = true) }
            .take(max)
            .forEach {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 0.45f.gridUnitsAsDp()),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    LightText(text = it.name, variant = LightTextVariant.Copy, lighten = true, maxLines = 1, modifier = Modifier.weight(1f))
                    LightText(text = "on the list", variant = LightTextVariant.Detail, lighten = true)
                }
            }
    }

    private fun submit(text: String) {
        val outcome = SpikeStore.add(text, viewModel.pickedCategoryId.value)
        viewModel.note.value = when (outcome) {
            is AddOutcome.Added -> "Added ${outcome.name}" + (outcome.category?.let { " to $it" } ?: "")
            is AddOutcome.Restored -> "${outcome.name} is back on the list"
            is AddOutcome.AlreadyThere -> "${outcome.name} is already on the list"
            AddOutcome.Empty -> return
        }
        viewModel.field.clearText()
    }

    private fun pickCategory() {
        navigateTo({ CategoryPickerScreen(it, viewModel.pickedCategoryId.value, noneLabel = "Automatic") }) { result ->
            if (result is CategoryPick.Picked) viewModel.pickedCategoryId.value = result.categoryId
        }
    }
}

/**
 * The embedded LP3 keyboard bound to [field], set up as the SDK's own embedded editor does
 * (LightTextInputEditor.EmbeddedTextInputEditor), minus the parts the spike doesn't need.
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
            onHaptic = {}, // key haptics left out of the spike: the vibrator needs a Context, which tools may not grab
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
