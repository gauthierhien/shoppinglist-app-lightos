package com.gauthierhien.shoppinglist

import com.gauthierhien.shoppinglist.share.DataStoreShareStore
import com.gauthierhien.shoppinglist.share.HttpRelay
import com.gauthierhien.shoppinglist.share.SHARE_SYNC_JOB
import com.gauthierhien.shoppinglist.share.ShareStatus
import com.gauthierhien.shoppinglist.share.Sharing
import com.gauthierhien.shoppinglist.share.SyncScheduler
import com.gauthierhien.shoppinglist.store.FileIo
import com.gauthierhien.shoppinglist.store.Repository
import com.thelightphone.sdk.EntryPoint
import com.thelightphone.sdk.LightEntryPoint
import com.thelightphone.sdk.LightFileShare
import com.thelightphone.sdk.LightWork
import com.thelightphone.sdk.SealedLightContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.thelightphone.toolmanager.ClientLeafNode
import com.thelightphone.toolmanager.ClientToolManifest
import com.thelightphone.toolmanager.FileBrowserSpec

@EntryPoint
object ShoppingListEntryPoint : LightEntryPoint {
    /** Folder under files/shared that holds the tool's data (one segment: the Tool Manager rejects slashes). */
    const val DATA_DIR = Repository.DIR

    override fun getToolManagerManifest(): ClientToolManifest =
        ClientToolManifest(
            title = "Shopping List",
            roots = listOf(
                ClientLeafNode(
                    FileBrowserSpec(
                        label = "Shopping List",
                        path = DATA_DIR,
                        headerText = "Your shopping list. Nothing leaves the phone except through these backups.",
                    ),
                    canBeBackedUp = true,
                ),
            ),
        )

    override suspend fun onToolManagerDataUpdate() {
        ShoppingListApp.current()?.repo?.reload()
    }
}

/** LightFileShare writes through a temporary file and an atomic rename. */
private class FileShareIo(private val share: LightFileShare) : FileIo {
    override fun read(path: String): String? = share.read(path) { it.readText() }
    override fun write(path: String, text: String) = share.writeBytes(path, text.toByteArray(Charsets.UTF_8))
    override fun delete(path: String) {
        share.delete(path)
    }
}

/** The one repository of the tool, shared by every screen, and its sharing (spec 6). */
class ShoppingListApp private constructor(context: SealedLightContext) {
    val repo = Repository(FileShareIo(context.fileShare))

    /** Off by default: without a share, nothing ever goes on the network. */
    val sharing = Sharing(repo, HttpRelay(), DataStoreShareStore(context.dataStore))

    /** Work that outlives a screen (a sync started just before leaving one). */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** When the shared list talks to the relay (spec 6.4). */
    val sync = SyncScheduler(sharing, scope, retryLater = { LightWork.enqueue(context, SHARE_SYNC_JOB) })

    init {
        scope.launch { sharing.restore() }
        repo.onLocalChange = { sync.onLocalChange() }
        // While sharing, changes kept offline go out as soon as the connection is back. Any
        // change of network counts: the SDK's status can miss the moment the phone went offline.
        // onConnected does nothing unless changes are waiting.
        scope.launch {
            sharing.status.map { it is ShareStatus.On }.distinctUntilChanged().collectLatest { on ->
                if (on) {
                    context.connectivity.observeNetworkStatus()
                        .filter { it.isConnected }
                        .collect { sync.onConnected() }
                }
            }
        }
    }

    companion object {
        @Volatile private var instance: ShoppingListApp? = null

        fun current(): ShoppingListApp? = instance

        fun get(context: SealedLightContext): ShoppingListApp =
            instance ?: synchronized(this) { instance ?: ShoppingListApp(context).also { instance = it } }
    }
}
