package com.gauthierhien.shoppinglist.logic

import com.gauthierhien.shoppinglist.model.Category
import com.gauthierhien.shoppinglist.model.Item
import com.gauthierhien.shoppinglist.model.ShoppingData

/** One block of the list: a category (null: no header, or "Other") and its products to buy. */
data class Section(val title: String?, val items: List<Item>)

/** The rules of the categories (spec sections 3 and 4.3). Pure functions, no Android. */
object Categories {
    const val OTHER = "Other"

    fun find(data: ShoppingData, id: String?): Category? = id?.let { i -> data.categories.firstOrNull { it.id == i } }

    fun byName(categories: List<Category>, name: String): Category? =
        categories.firstOrNull { ShoppingList.sameName(it.name, name) }

    /**
     * The products to buy, grouped. No category yet: one section without a title. Otherwise one
     * section per category in their order, then "Other" for the rest; empty sections are left out.
     */
    fun sections(data: ShoppingData): List<Section> {
        val toBuy = ShoppingList.toBuy(data.items)
        if (data.categories.isEmpty()) return if (toBuy.isEmpty()) emptyList() else listOf(Section(null, toBuy))
        val known = data.categories.map { it.id }.toSet()
        val grouped = data.categories.map { c -> Section(c.name, toBuy.filter { it.categoryId == c.id }) } +
            Section(OTHER, toBuy.filter { it.categoryId !in known })
        return grouped.filter { it.items.isNotEmpty() }
    }

    /**
     * Adds a category at the end; a name that already exists (any case) returns that category
     * unchanged. Null when [text] is blank.
     */
    fun create(data: ShoppingData, text: String, id: String): Pair<ShoppingData, Category>? {
        val name = ShoppingList.clean(text) ?: return null
        byName(data.categories, name)?.let { return data to it }
        val category = Category(id, name)
        return data.copy(categories = data.categories + category) to category
    }

    /** Null when [text] is blank or another category already has that name (the old name is kept). */
    fun rename(data: ShoppingData, id: String, text: String): ShoppingData? {
        val name = ShoppingList.clean(text) ?: return null
        val other = byName(data.categories, name)
        if (other != null && other.id != id) return null
        return data.copy(categories = data.categories.map { if (it.id == id) it.copy(name = name) else it })
    }

    /** Its products and favorites lose their category; the default falls back to none. */
    fun delete(data: ShoppingData, id: String): ShoppingData =
        data.copy(
            categories = data.categories.filterNot { it.id == id },
            items = data.items.map { if (it.categoryId == id) it.copy(categoryId = null) else it },
            favorites = data.favorites.map { if (it.categoryId == id) it.copy(categoryId = null) else it },
            defaultCategoryId = data.defaultCategoryId.takeUnless { it == id },
        )

    /** Moves the category one place up (-1) or down (+1); nothing happens at either end. */
    fun move(data: ShoppingData, id: String, delta: Int): ShoppingData {
        val list = data.categories.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to !in list.indices) return data
        list.add(to, list.removeAt(from))
        return data.copy(categories = list)
    }

    fun setDefault(data: ShoppingData, id: String?): ShoppingData =
        data.copy(defaultCategoryId = id?.takeIf { find(data, it) != null })

    /**
     * Category for a new product: the one picked on the add screen, else the matching favorite's,
     * else the default one, else none.
     */
    fun forNewItem(data: ShoppingData, pickedId: String?, favoriteCategoryId: String? = null): String? =
        find(data, pickedId)?.id ?: find(data, favoriteCategoryId)?.id ?: find(data, data.defaultCategoryId)?.id

    /** A hand-edited file may point at categories that no longer exist: those become none. */
    fun repair(data: ShoppingData): ShoppingData {
        val categories = data.categories
            .mapNotNull { c -> ShoppingList.clean(c.name)?.let { c.copy(name = it) } }
            .distinctBy { it.id }
            .fold(emptyList<Category>()) { acc, c -> if (byName(acc, c.name) == null) acc + c else acc }
        val known = categories.map { it.id }.toSet()
        fun fix(id: String?) = id?.takeIf { it in known }
        return data.copy(
            categories = categories,
            items = data.items.map { it.copy(categoryId = fix(it.categoryId)) },
            favorites = data.favorites.map { it.copy(categoryId = fix(it.categoryId)) },
            defaultCategoryId = fix(data.defaultCategoryId),
        )
    }
}
