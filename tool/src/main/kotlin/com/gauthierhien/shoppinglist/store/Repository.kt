package com.gauthierhien.shoppinglist.store

import com.gauthierhien.shoppinglist.logic.AddOutcome
import com.gauthierhien.shoppinglist.logic.Categories
import com.gauthierhien.shoppinglist.logic.Favorites
import com.gauthierhien.shoppinglist.logic.ShoppingList
import com.gauthierhien.shoppinglist.logic.Sync
import com.gauthierhien.shoppinglist.model.Category
import com.gauthierhien.shoppinglist.model.Favorite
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

    /** Called after each local edit (not after a merge): sharing sends it to the other phone. */
    @Volatile var onLocalChange: (() -> Unit)? = null
    val data: StateFlow<ShoppingData> = _data.asStateFlow()

    fun find(id: String): Item? = _data.value.items.firstOrNull { it.id == id }

    fun category(id: String?): Category? = Categories.find(_data.value, id)

    /**
     * [pickedCategoryId]: the category chosen on the add screen, null for automatic. A name that
     * matches a favorite takes the favorite's spelling and category, and marks it as used.
     */
    @Synchronized
    fun add(text: String, pickedCategoryId: String? = null): AddOutcome {
        val data = _data.value
        val favorite = Favorites.byName(data, text)
        val categoryId = Categories.forNewItem(data, pickedCategoryId, favorite?.categoryId)
        val (items, outcome) = ShoppingList.add(
            data.items, favorite?.name ?: text, newId(), categoryId,
            picked = pickedCategoryId != null,
            categoryName = { Categories.find(data, it)?.name },
        )
        var next = data.copy(items = items)
        if (favorite != null && (outcome is AddOutcome.Added || outcome is AddOutcome.Restored)) {
            next = Favorites.markUsed(next, favorite.id, now())
        }
        commit(next)
        return outcome
    }

    fun favorite(id: String): Favorite? = Favorites.find(_data.value, id)

    /** Favorite ON / OFF from the product screen. */
    @Synchronized
    fun toggleFavorite(itemId: String) {
        val item = find(itemId) ?: return
        commit(Favorites.toggle(_data.value, item, newId()))
    }

    /** False when [name] is blank or taken by another favorite (the old name is kept). */
    @Synchronized
    fun renameFavorite(id: String, name: String): Boolean {
        commit(Favorites.rename(_data.value, id, name) ?: return false)
        return true
    }

    @Synchronized
    fun setFavoriteCategory(id: String, categoryId: String?) {
        commit(Favorites.setCategory(_data.value, id, categoryId))
    }

    @Synchronized
    fun deleteFavorite(id: String) {
        commit(Favorites.delete(_data.value, id))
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

    /**
     * Folds the other phone's state into this one (S6 merge), without dating anything: the
     * merged state is what both phones converge to. Returns the merged state.
     */
    @Synchronized
    fun mergeRemote(remote: ShoppingData): ShoppingData {
        val merged = Sync.purge(Sync.merge(_data.value, remote), clock().toEpochMilli())
        if (merged != _data.value) save(merged)
        return merged
    }

    /** Rereads the file, e.g. after the Tool Manager restored a backup. */
    @Synchronized
    fun reload() {
        _data.value = load()
    }

    private fun now(): String = clock().toString()

    private fun commitItems(items: List<Item>) = commit(_data.value.copy(items = items))

    /** A local edit: dated for the other phone (S6), then saved. */
    private fun commit(next: ShoppingData) {
        val prev = _data.value
        if (next != prev) {
            save(Sync.stamp(prev, next, clock().toEpochMilli()))
            onLocalChange?.invoke()
        }
    }

    private fun save(next: ShoppingData) {
        io.write(FILE, json.encodeToString(ShoppingData.serializer(), next))
        _data.value = next
    }

    private fun load(): ShoppingData {
        val text = io.read(FILE) ?: return ShoppingData()
        return runCatching {
            val data = json.decodeFromString(ShoppingData.serializer(), text)
            // A hand-edited file may hold blank or duplicated rows: keep the first of each id.
            val items = data.items
                .mapNotNull { i -> ShoppingList.clean(i.name)?.let { i.copy(name = it) } }
                .distinctBy { it.id }
            val repaired = Favorites.repair(Categories.repair(data.copy(items = ShoppingList.normalize(items))))
            // A v1 file (Shopping List 1.0.0) gets its sync clocks; old tombstones go.
            Sync.purge(Sync.migrate(repaired), clock().toEpochMilli())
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

        /** The same format on one line, for what goes to the relay (S8). */
        val compactJson = Json(json) { prettyPrint = false }
    }
}
