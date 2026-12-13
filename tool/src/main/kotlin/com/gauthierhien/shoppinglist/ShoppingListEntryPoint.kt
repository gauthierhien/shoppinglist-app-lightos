package com.gauthierhien.shoppinglist

import com.gauthierhien.shoppinglist.store.FileIo
import com.gauthierhien.shoppinglist.store.Repository
import com.thelightphone.sdk.EntryPoint
import com.thelightphone.sdk.LightEntryPoint
import com.thelightphone.sdk.LightFileShare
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

/** The one repository of the tool, shared by every screen. */
class ShoppingListApp private constructor(share: LightFileShare) {
    val repo = Repository(FileShareIo(share))

    companion object {
        @Volatile private var instance: ShoppingListApp? = null

        fun current(): ShoppingListApp? = instance

        fun get(share: LightFileShare): ShoppingListApp =
            instance ?: synchronized(this) { instance ?: ShoppingListApp(share).also { instance = it } }
    }
}
