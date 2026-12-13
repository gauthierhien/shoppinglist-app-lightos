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
import com.gauthierhien.shoppinglist.spike.AddVariant
import com.gauthierhien.shoppinglist.spike.FavoriteVariant
import com.gauthierhien.shoppinglist.spike.SpikeStore
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.SimpleLightScreen
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcon
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable

/** Spike only: switch between the variants to compare them. Not part of the real tool. */
class SpikeOptionsScreen(sealedActivity: SealedLightActivity) : SimpleLightScreen<Unit>(sealedActivity) {

    @Composable
    override fun Content() {
        val add by SpikeStore.addVariant.collectAsState()
        val fav by SpikeStore.favoriteVariant.collectAsState()
        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Spike Options"),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                Header("Add screen")
                AddVariant.entries.forEach { v -> Choice(v.label, v == add) { SpikeStore.addVariant.value = v } }
                Header("Favorites from the list")
                FavoriteVariant.entries.forEach { v -> Choice(v.label, v == fav) { SpikeStore.favoriteVariant.value = v } }
            }
        }
    }

    @Composable
    private fun Header(text: String) {
        LightText(text = text.uppercase(), variant = LightTextVariant.Detail, lighten = true,
            modifier = Modifier.padding(top = 1f.gridUnitsAsDp(), bottom = 0.2f.gridUnitsAsDp()))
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
}
