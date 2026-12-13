package com.gauthierhien.shoppinglist.logic

import com.gauthierhien.shoppinglist.model.Favorite
import com.gauthierhien.shoppinglist.model.Item
import com.gauthierhien.shoppinglist.model.ShoppingData

/** The rules of the favorites and of the suggestions on the add screen (spec 3 and 4.6). Pure. */
object Favorites {
    const val MAX_SUGGESTIONS = 4

    fun byName(data: ShoppingData, name: String): Favorite? =
        data.favorites.firstOrNull { ShoppingList.sameName(it.name, name) }

    fun find(data: ShoppingData, id: String): Favorite? = data.favorites.firstOrNull { it.id == id }

    fun isFavorite(data: ShoppingData, item: Item): Boolean = byName(data, item.name) != null

    /** Alphabetical, for the Favorites screen. */
    fun sorted(data: ShoppingData): List<Favorite> = data.favorites.sortedBy { it.name.lowercase() }

    /**
     * Favorite ON / OFF on the product screen: ON creates a favorite with the product's name and
     * category, OFF removes the favorite of that name. The product itself never changes.
     */
    fun toggle(data: ShoppingData, item: Item, id: String): ShoppingData {
        val existing = byName(data, item.name)
        return if (existing != null) {
            data.copy(favorites = data.favorites.filterNot { it.id == existing.id })
        } else {
            data.copy(favorites = data.favorites + Favorite(id, item.name, item.categoryId))
        }
    }

    /** Null when [text] is blank or another favorite already has that name (the old name is kept). */
    fun rename(data: ShoppingData, id: String, text: String): ShoppingData? {
        val name = ShoppingList.clean(text) ?: return null
        val other = byName(data, name)
        if (other != null && other.id != id) return null
        return data.copy(favorites = data.favorites.map { if (it.id == id) it.copy(name = name) else it })
    }

    fun setCategory(data: ShoppingData, id: String, categoryId: String?): ShoppingData =
        data.copy(favorites = data.favorites.map { if (it.id == id) it.copy(categoryId = categoryId) else it })

    fun delete(data: ShoppingData, id: String): ShoppingData =
        data.copy(favorites = data.favorites.filterNot { it.id == id })

    /** Marks the favorite as just used, so it rises in the suggestions. */
    fun markUsed(data: ShoppingData, id: String, now: String): ShoppingData =
        data.copy(favorites = data.favorites.map { if (it.id == id) it.copy(lastUsedAt = now) else it })

    /**
     * Up to [limit] favorites for what is typed: names starting with it first, then names
     * containing it, each group by most recent use, then by name. Favorites already among the
     * products to buy are left out (adding them would do nothing).
     */
    fun suggestions(data: ShoppingData, query: String, limit: Int = MAX_SUGGESTIONS): List<Favorite> {
        val q = ShoppingList.clean(query)?.lowercase() ?: return emptyList()
        val toBuy = ShoppingList.toBuy(data.items)
        return data.favorites
            .filter { f -> f.name.lowercase().contains(q) && toBuy.none { ShoppingList.sameName(it.name, f.name) } }
            .sortedWith(
                compareBy<Favorite> { if (it.name.lowercase().startsWith(q)) 0 else 1 }
                    .thenByDescending { it.lastUsedAt ?: "" }
                    .thenBy { it.name.lowercase() },
            )
            .take(limit)
    }

    /** Products to buy matching what is typed, shown greyed "on the list" under the suggestions. */
    fun onTheList(data: ShoppingData, query: String, limit: Int): List<Item> {
        if (limit <= 0) return emptyList()
        val q = ShoppingList.clean(query)?.lowercase() ?: return emptyList()
        return ShoppingList.toBuy(data.items)
            .filter { it.name.lowercase().contains(q) }
            .sortedBy { if (it.name.lowercase().startsWith(q)) 0 else 1 }
            .take(limit)
    }

    /** A hand-edited file may hold blank or duplicated favorites: keep the first of each name. */
    fun repair(data: ShoppingData): ShoppingData =
        data.copy(
            favorites = data.favorites
                .mapNotNull { f -> ShoppingList.clean(f.name)?.let { f.copy(name = it) } }
                .distinctBy { it.id }
                .fold(emptyList()) { acc, f -> if (acc.any { ShoppingList.sameName(it.name, f.name) }) acc else acc + f },
        )
}
