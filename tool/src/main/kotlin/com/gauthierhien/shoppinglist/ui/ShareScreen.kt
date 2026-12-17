package com.gauthierhien.shoppinglist.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.gauthierhien.shoppinglist.ShoppingListApp
import com.gauthierhien.shoppinglist.share.RelayException
import com.gauthierhien.shoppinglist.share.ShareLink
import com.gauthierhien.shoppinglist.share.ShareStatus
import com.thelightphone.sdk.LightScreen
import com.thelightphone.sdk.SealedLightActivity
import com.thelightphone.sdk.ui.LightBarButton
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import com.thelightphone.sdk.ui.lightClickable
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Settings > Sharing (spec 6.3). Off: Show Code (this phone creates the share) or Scan Code
 * (this phone joins one). On: the state of the last sync, Show Code again, Stop Sharing.
 */
class ShareScreen(sealedActivity: SealedLightActivity) : LightScreen<Unit, AppViewModel<Unit>>(sealedActivity) {
    @Suppress("UNCHECKED_CAST")
    override val viewModelClass = AppViewModel::class.java as Class<AppViewModel<Unit>>
    override fun createViewModel() = AppViewModel<Unit>(ShoppingListApp.get(lightContext))

    private val app get() = viewModel.app
    private val message = mutableStateOf<String?>(null)
    private val busy = mutableStateOf(false)

    override fun willShow() {
        // Opening the screen is a good moment to catch up with the other phone.
        app.scope.launch { app.sync.run(pull = true) }
    }

    @Composable
    override fun Content() {
        val status by app.sharing.status.collectAsState()
        val msg by message
        val working by busy
        Scaffold {
            LightTopBar(
                leftButton = LightBarButton.LightIcon(icon = LightIcons.BACK, contentDescription = "Back", onClick = { goBack() }),
                center = LightTopBarCenter.Text("Sharing"),
            )
            ScrollColumn(Modifier.weight(1f).swipeBack { goBack() }) {
                when (val s = status) {
                    ShareStatus.Off -> {
                        Paragraph("Share this list with one other Light Phone. Products, categories and favorites stay the same on both phones.")
                        Action("Show Code", enabled = !working, onClick = ::showNewCode)
                        Action("Scan Code", enabled = !working, onClick = ::scan)
                        Note("The list is encrypted on the phone. The relay it goes through can't read it.")
                    }
                    is ShareStatus.On -> {
                        ValueField("Status", describe(s), onClick = null)
                        Action("Show Code", enabled = !working, onClick = ::showCurrentCode)
                        Action("Stop Sharing", enabled = !working, onClick = ::confirmStop)
                    }
                }
                msg?.let { Note(it) }
            }
        }
    }

    private fun describe(s: ShareStatus.On): String = when {
        s.syncing -> "Syncing"
        s.problem == ShareStatus.Problem.Offline -> if (s.pending) "Offline, changes kept" else "Offline"
        s.problem == ShareStatus.Problem.Unavailable -> "Unavailable right now"
        s.problem == ShareStatus.Problem.Gone -> "Not found on the relay"
        s.lastSync != null -> "Up to date, ${time(s.lastSync)}"
        else -> "On"
    }

    private fun time(instant: Instant): String =
        DateTimeFormatter.ofPattern("h:mm a").withZone(ZoneId.systemDefault()).format(instant)

    private fun showNewCode() = work("Creating code") {
        val link = app.sharing.start()
        message.value = null
        navigateTo({ ShowCodeScreen(it, link) })
    }

    private fun showCurrentCode() {
        app.scope.launch(Dispatchers.Main) {
            val link = app.sharing.link() ?: return@launch
            navigateTo({ ShowCodeScreen(it, link) })
        }
    }

    private fun scan() {
        navigateTo({ ScanScreen(it) }) { text ->
            if (text == null) return@navigateTo
            val link = ShareLink.parse(text)
            if (link == null) {
                message.value = "This is not a Shopping List code."
                return@navigateTo
            }
            work("Joining the shared list") {
                app.sharing.join(link)
                message.value = "This list is now shared."
            }
        }
    }

    private fun confirmStop() {
        navigateTo({ ConfirmScreen(it, "Stop sharing this list? This phone keeps its copy.", "STOP") }) { yes ->
            if (yes == true) app.scope.launch { app.sharing.stop() }
        }
    }

    /** Runs a network step, with a line under the actions while it runs and if it fails. */
    private fun work(label: String, block: suspend () -> Unit) {
        busy.value = true
        message.value = "$label."
        app.scope.launch(Dispatchers.Main) {
            try {
                block()
            } catch (e: RelayException) {
                message.value = when (e) {
                    is RelayException.Offline -> "Sharing needs a connection."
                    is RelayException.Unavailable -> "Sharing is unavailable right now."
                    is RelayException.Gone -> "This code doesn't work any more."
                }
            } finally {
                busy.value = false
            }
        }
    }

    @Composable
    private fun Paragraph(text: String) {
        LightText(text = text, variant = LightTextVariant.Copy, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
    }

    @Composable
    private fun Note(text: String) {
        LightText(text = text, variant = LightTextVariant.Copy, lighten = true, modifier = Modifier.padding(vertical = 0.5f.gridUnitsAsDp()))
    }

    @Composable
    private fun Action(label: String, enabled: Boolean, onClick: () -> Unit) {
        LightText(
            text = label,
            variant = LightTextVariant.Copy,
            lighten = !enabled,
            modifier = Modifier
                .fillMaxWidth()
                .lightClickable(onClickLabel = label, onClick = { if (enabled) onClick() })
                .padding(vertical = 0.5f.gridUnitsAsDp()),
        )
    }
}
