package com.gauthierhien.shoppinglist.logic

import com.gauthierhien.shoppinglist.model.Item

/** What adding a name did, for the line under the field on the add screen. */
sealed interface AddOutcome {
    data class Added(val name: String) : AddOutcome
    /** The name was among the purchased products: it is unchecked and back on the list. */
    data class Restored(val name: String) : AddOutcome
    /** The name is already among the products to buy: nothing changes. */
    data class AlreadyThere(val name: String) : AddOutcome
    /** Blank text: nothing is added. */
    data object Empty : AddOutcome

    val message: String?
        get() = when (this) {
            is Added -> "Added $name"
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
     * Adds [text] at the end of the products to buy. A name already to buy adds nothing; a
     * purchased one is unchecked and moved back to the end of the products to buy.
     */
    fun add(list: List<Item>, text: String, id: String): Pair<List<Item>, AddOutcome> {
        val name = clean(text) ?: return list to AddOutcome.Empty
        toBuy(list).firstOrNull { sameName(it.name, name) }?.let { return list to AddOutcome.AlreadyThere(it.name) }
        purchased(list).firstOrNull { sameName(it.name, name) }?.let { old ->
            val rest = list.filterNot { it.id == old.id }
            val back = old.copy(purchased = false, purchasedAt = null)
            return (toBuy(rest) + back + purchased(rest)) to AddOutcome.Restored(old.name)
        }
        return (toBuy(list) + Item(id = id, name = name) + purchased(list)) to AddOutcome.Added(name)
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
