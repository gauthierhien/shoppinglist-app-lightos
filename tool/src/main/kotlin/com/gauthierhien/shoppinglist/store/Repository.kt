package com.gauthierhien.shoppinglist.store

import com.gauthierhien.shoppinglist.logic.AddOutcome
import com.gauthierhien.shoppinglist.logic.Categories
import com.gauthierhien.shoppinglist.logic.ShoppingList
import com.gauthierhien.shoppinglist.model.Category
import com.gauthierhien.shoppinglist.model.Item
import com.gauthierhien.shoppinglist.model.ShoppingData
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/** The few file operations the repository needs; LightFileShare on the phone, a map in tests. */
interface FileIo {
    fun read(path: String): String?
    /** Replaces the file atomically (temporary file, then rename). */
    fun write(path: String, text: String)
    fun delete(path: String)
}

/**
 * list.json under `files/shared/shoppinglist/`, visible and backed up by the Tool Manager. A file
 * that can't be read is renamed `.bad` and the tool starts empty, like To-do and Subscriptions.
 */
class Repository(
    private val io: FileIo,
    private val clock: () -> Instant = Instant::now,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val _data = MutableStateFlow(load())
    val data: StateFlow<ShoppingData> = _data.asStateFlow()

    fun find(id: String): Item? = _data.value.items.firstOrNull { it.id == id }

    fun category(id: String?): Category? = Categories.find(_data.value, id)

    /** [pickedCategoryId]: the category chosen on the add screen, null for automatic. */
    @Synchronized
    fun add(text: String, pickedCategoryId: String? = null): AddOutcome {
        val data = _data.value
        val categoryId = Categories.forNewItem(data, pickedCategoryId)
        val (next, outcome) = ShoppingList.add(
            data.items, text, newId(), categoryId,
            picked = pickedCategoryId != null,
            categoryName = { Categories.find(data, it)?.name },
        )
        commitItems(next)
        return outcome
    }

    @Synchronized
    fun setCategory(id: String, categoryId: String?) {
        commitItems(ShoppingList.setCategory(_data.value.items, id, categoryId))
    }

    /** The new category, or the existing one with that name; null when [name] is blank. */
    @Synchronized
    fun createCategory(name: String): Category? {
        val (next, category) = Categories.create(_data.value, name, newId()) ?: return null
        commit(next)
        return category
    }

    /** False when [name] is blank or taken by another category (the old name is kept). */
    @Synchronized
    fun renameCategory(id: String, name: String): Boolean {
        commit(Categories.rename(_data.value, id, name) ?: return false)
        return true
    }

    @Synchronized
    fun deleteCategory(id: String) {
        commit(Categories.delete(_data.value, id))
    }

    @Synchronized
    fun moveCategory(id: String, delta: Int) {
        commit(Categories.move(_data.value, id, delta))
    }

    @Synchronized
    fun setDefaultCategory(id: String?) {
        commit(Categories.setDefault(_data.value, id))
    }

    @Synchronized
    fun toggle(id: String) {
        commitItems(ShoppingList.toggle(_data.value.items, id, now()))
    }

    /** False when [text] is blank (the old name is kept). */
    @Synchronized
    fun rename(id: String, text: String): Boolean {
        val next = ShoppingList.rename(_data.value.items, id, text) ?: return false
        commitItems(next)
        return true
    }

    @Synchronized
    fun delete(id: String) {
        commitItems(ShoppingList.delete(_data.value.items, id))
    }

    @Synchronized
    fun clearPurchased() {
        commitItems(ShoppingList.clearPurchased(_data.value.items))
    }

    /** Rereads the file, e.g. after the Tool Manager restored a backup. */
    @Synchronized
    fun reload() {
        _data.value = load()
    }

    private fun now(): String = clock().toString()

    private fun commitItems(items: List<Item>) = commit(_data.value.copy(items = items))

    private fun commit(next: ShoppingData) {
        if (next != _data.value) {
            io.write(FILE, json.encodeToString(ShoppingData.serializer(), next))
            _data.value = next
        }
    }

    private fun load(): ShoppingData {
        val text = io.read(FILE) ?: return ShoppingData()
        return runCatching {
            val data = json.decodeFromString(ShoppingData.serializer(), text)
            // A hand-edited file may hold blank or duplicated rows: keep the first of each id.
            val items = data.items
                .mapNotNull { i -> ShoppingList.clean(i.name)?.let { i.copy(name = it) } }
                .distinctBy { it.id }
            Categories.repair(data.copy(items = ShoppingList.normalize(items)))
        }.getOrElse {
            // Keep the bytes for a human to look at, and start afresh.
            io.write("$FILE.bad", text)
            io.delete(FILE)
            ShoppingData()
        }
    }

    companion object {
        const val DIR = "shoppinglist"
        const val FILE = "$DIR/list.json"

        val json = Json {
            ignoreUnknownKeys = true
            prettyPrint = true
            explicitNulls = false
            encodeDefaults = true
        }
    }
}
