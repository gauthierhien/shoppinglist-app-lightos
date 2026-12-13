package com.gauthierhien.shoppinglist.logic

import com.gauthierhien.shoppinglist.model.Item

/** What adding a name did, for the line under the field on the add screen. */
sealed interface AddOutcome {
    /** [category] is the name of the product's category, null for none. */
    data class Added(val name: String, val category: String? = null) : AddOutcome
    /** The name was among the purchased products: it is unchecked and back on the list. */
    data class Restored(val name: String) : AddOutcome
    /** The name is already among the products to buy: nothing changes. */
    data class AlreadyThere(val name: String) : AddOutcome
    /** Blank text: nothing is added. */
    data object Empty : AddOutcome

    val message: String?
        get() = when (this) {
            is Added -> "Added $name" + (category?.let { " to $it" } ?: "")
            is Restored -> "$name is back on the list"
            is AlreadyThere -> "$name is already on the list"
            Empty -> null
        }
}

/**
 * The rules of the list (spec section 3). The list is always kept as products to buy first, then
 * purchased ones (the last purchased first); within each part the stored order is the display
 * order. Every function returns a new list and never touches Android.
 */
object ShoppingList {
    /** Trimmed, on one line, inner runs of spaces collapsed; null when nothing is left. */
    fun clean(text: String): String? =
        text.replace(Regex("\\s+"), " ").trim().takeIf { it.isNotEmpty() }

    /** Names match regardless of case and outer spaces. */
    fun sameName(a: String, b: String): Boolean = clean(a)?.lowercase() == clean(b)?.lowercase()

    /** Products to buy first, then purchased ones, each part keeping its order. */
    fun normalize(list: List<Item>): List<Item> {
        val (purchased, toBuy) = list.partition { it.purchased }
        return toBuy + purchased
    }

    fun toBuy(list: List<Item>): List<Item> = list.filterNot { it.purchased }

    fun purchased(list: List<Item>): List<Item> = list.filter { it.purchased }

    /**
     * Adds [text] at the end of the products to buy, in [categoryId] (null: none). A name already
     * to buy adds nothing; a purchased one is unchecked and moved back to the end of the products
     * to buy, keeping its category unless [picked] says the user chose one on the add screen.
     */
    fun add(
        list: List<Item>,
        text: String,
        id: String,
        categoryId: String? = null,
        picked: Boolean = false,
        categoryName: (String?) -> String? = { null },
    ): Pair<List<Item>, AddOutcome> {
        val name = clean(text) ?: return list to AddOutcome.Empty
        toBuy(list).firstOrNull { sameName(it.name, name) }?.let { return list to AddOutcome.AlreadyThere(it.name) }
        purchased(list).firstOrNull { sameName(it.name, name) }?.let { old ->
            val rest = list.filterNot { it.id == old.id }
            val back = old.copy(purchased = false, purchasedAt = null, categoryId = if (picked) categoryId else old.categoryId)
            return (toBuy(rest) + back + purchased(rest)) to AddOutcome.Restored(old.name)
        }
        val item = Item(id = id, name = name, categoryId = categoryId)
        return (toBuy(list) + item + purchased(list)) to AddOutcome.Added(name, categoryName(categoryId))
    }

    /** Moves the product to [categoryId] (null: none); a product to buy goes to the end of its new section. */
    fun setCategory(list: List<Item>, id: String, categoryId: String?): List<Item> {
        val item = list.firstOrNull { it.id == id } ?: return list
        if (item.categoryId == categoryId) return list
        val rest = list.filterNot { it.id == id }
        val moved = item.copy(categoryId = categoryId)
        return if (item.purchased) list.map { if (it.id == id) moved else it } else toBuy(rest) + moved + purchased(rest)
    }

    /**
     * Checking moves the product to the top of the purchased ones; unchecking moves it back to the
     * end of the products to buy.
     */
    fun toggle(list: List<Item>, id: String, now: String): List<Item> {
        val item = list.firstOrNull { it.id == id } ?: return list
        val rest = list.filterNot { it.id == id }
        return if (item.purchased) {
            toBuy(rest) + item.copy(purchased = false, purchasedAt = null) + purchased(rest)
        } else {
            toBuy(rest) + item.copy(purchased = true, purchasedAt = now) + purchased(rest)
        }
    }

    /** Replaces the name in place; a blank name is refused (null) and the old one is kept. */
    fun rename(list: List<Item>, id: String, text: String): List<Item>? {
        val name = clean(text) ?: return null
        return list.map { if (it.id == id) it.copy(name = name) else it }
    }

    fun delete(list: List<Item>, id: String): List<Item> = list.filterNot { it.id == id }

    fun clearPurchased(list: List<Item>): List<Item> = toBuy(list)
}
