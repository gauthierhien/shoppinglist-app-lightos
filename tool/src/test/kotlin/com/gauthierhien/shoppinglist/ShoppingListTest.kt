package com.gauthierhien.shoppinglist

import com.gauthierhien.shoppinglist.logic.AddOutcome
import com.gauthierhien.shoppinglist.logic.ShoppingList
import com.gauthierhien.shoppinglist.model.Item
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class ShoppingListTest {
    private val now = "2026-12-13T10:00:00Z"

    private fun names(list: List<Item>) = list.map { if (it.purchased) "[x] ${it.name}" else it.name }

    private fun listOf(vararg names: String): List<Item> =
        names.mapIndexed { i, n ->
            if (n.startsWith("[x] ")) Item("p$i", n.removePrefix("[x] "), purchased = true, purchasedAt = now)
            else Item("i$i", n)
        }

    @Test
    fun cleanTrimsAndCollapsesSpaces() {
        assertEquals("Green tea", ShoppingList.clean("  Green \n  tea "))
        assertNull(ShoppingList.clean(" \n "))
    }

    @Test
    fun addGoesToTheEndOfTheProductsToBuy() {
        val (list, outcome) = ShoppingList.add(listOf("Milk", "[x] Eggs"), " Bread ", "new")
        assertEquals(kotlin.collections.listOf("Milk", "Bread", "[x] Eggs"), names(list))
        assertEquals(AddOutcome.Added("Bread"), outcome)
    }

    @Test
    fun blankAddsNothing() {
        val start = listOf("Milk")
        val (list, outcome) = ShoppingList.add(start, "   ", "new")
        assertSame(start, list)
        assertEquals(AddOutcome.Empty, outcome)
        assertNull(outcome.message)
    }

    @Test
    fun aNameAlreadyToBuyAddsNothing() {
        val start = listOf("Milk", "Bread")
        val (list, outcome) = ShoppingList.add(start, "  milk", "new")
        assertSame(start, list)
        assertEquals(AddOutcome.AlreadyThere("Milk"), outcome)
        assertEquals("Milk is already on the list", outcome.message)
    }

    @Test
    fun aPurchasedNameComesBackToTheList() {
        val (list, outcome) = ShoppingList.add(listOf("Milk", "[x] Eggs", "[x] Bread"), "EGGS", "new")
        assertEquals(kotlin.collections.listOf("Milk", "Eggs", "[x] Bread"), names(list))
        assertNull(list.first { it.name == "Eggs" }.purchasedAt)
        assertEquals(AddOutcome.Restored("Eggs"), outcome)
        assertEquals("Eggs is back on the list", outcome.message)
    }

    @Test
    fun checkingMovesToTheTopOfThePurchased() {
        val list = ShoppingList.toggle(listOf("Milk", "Bread", "[x] Eggs"), "i0", now)
        assertEquals(kotlin.collections.listOf("Bread", "[x] Milk", "[x] Eggs"), names(list))
        assertEquals(now, list[1].purchasedAt)
    }

    @Test
    fun uncheckingMovesToTheEndOfTheProductsToBuy() {
        val list = ShoppingList.toggle(listOf("Milk", "[x] Eggs", "[x] Bread"), "p2", now)
        assertEquals(kotlin.collections.listOf("Milk", "Bread", "[x] Eggs"), names(list))
        assertNull(list[1].purchasedAt)
    }

    @Test
    fun renameKeepsPlaceAndRefusesBlank() {
        val start = listOf("Milk", "Bread")
        assertEquals(kotlin.collections.listOf("Oat milk", "Bread"), names(ShoppingList.rename(start, "i0", " Oat  milk ")!!))
        assertNull(ShoppingList.rename(start, "i0", "  "))
    }

    @Test
    fun clearPurchasedKeepsTheProductsToBuy() {
        assertEquals(kotlin.collections.listOf("Milk"), names(ShoppingList.clearPurchased(listOf("Milk", "[x] Eggs", "[x] Bread"))))
    }

    @Test
    fun deleteRemovesOnlyThatProduct() {
        assertEquals(kotlin.collections.listOf("Bread"), names(ShoppingList.delete(listOf("Milk", "Bread"), "i0")))
    }
}
