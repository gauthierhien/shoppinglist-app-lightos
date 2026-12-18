package com.gauthierhien.shoppinglist.ui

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
import com.thelightphone.sdk.ui.LightBottomBar
import com.thelightphone.sdk.ui.LightIcons
import com.thelightphone.sdk.ui.LightText
import com.thelightphone.sdk.ui.LightTextVariant
import com.thelightphone.sdk.ui.LightTopBar
import com.thelightphone.sdk.ui.LightTopBarCenter
import com.thelightphone.sdk.ui.gridUnitsAsDp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Settings > Sharing (spec 6.3). Off: SHOW CODE (this phone creates the share) or SCAN CODE
 * (this phone joins one) in the bottom bar. On: the state of the last sync, SHOW CODE again, STOP.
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
                        Note("The list is encrypted on the phone. The relay it goes through can't read it.")
                    }
                    is ShareStatus.On -> ValueField("Status", describe(s), onClick = null)
                }
                msg?.let { Note(it) }
            }
            // Gauthier's call: the actions live in the bottom bar, labels in caps like LightOS.
            LightBottomBar(
                items = when (val s = status) {
                    ShareStatus.Off -> listOf(
                        LightBarButton.Text(text = "SHOW CODE", contentDescription = "Show code", enabled = !working, onClick = ::showNewCode),
                        LightBarButton.Text(text = "SCAN CODE", contentDescription = "Scan code", enabled = !working, onClick = ::scan),
                    )
                    is ShareStatus.On -> if (s.problem == ShareStatus.Problem.Stopped) {
                        // The code is dead: only tidying up is left.
                        listOf(LightBarButton.Text(text = "OK", contentDescription = "Turn sharing off", enabled = !working, onClick = ::stop))
                    } else {
                        listOf(
                            LightBarButton.Text(text = "SHOW CODE", contentDescription = "Show code", enabled = !working, onClick = ::showCurrentCode),
                            LightBarButton.Text(text = "STOP", contentDescription = "Stop sharing", enabled = !working, onClick = ::confirmStop),
                        )
                    }
                },
            )
        }
    }

    private fun describe(s: ShareStatus.On): String = when {
        s.syncing -> "Syncing"
        s.problem == ShareStatus.Problem.Offline -> if (s.pending) "Offline, changes kept" else "Offline"
        s.problem == ShareStatus.Problem.Unavailable -> "Unavailable right now"
        s.problem == ShareStatus.Problem.Gone -> "Not found on the relay"
        s.problem == ShareStatus.Problem.Stopped -> "Stopped on the other phone"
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
        navigateTo({ ConfirmScreen(it, "Stop sharing on both phones? Each phone keeps its copy, and the code stops working.", "STOP") }) { yes ->
            if (yes == true) stop()
        }
    }

    private fun stop() = work("Stopping") {
        app.sharing.stop()
        message.value = null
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
                    is RelayException.Gone, is RelayException.Stopped -> "This code doesn't work any more."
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
}
