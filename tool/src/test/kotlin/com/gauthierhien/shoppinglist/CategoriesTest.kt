package com.gauthierhien.shoppinglist

import com.gauthierhien.shoppinglist.logic.AddOutcome
import com.gauthierhien.shoppinglist.logic.Categories
import com.gauthierhien.shoppinglist.logic.Section
import com.gauthierhien.shoppinglist.logic.ShoppingList
import com.gauthierhien.shoppinglist.model.Category
import com.gauthierhien.shoppinglist.model.Favorite
import com.gauthierhien.shoppinglist.model.Item
import com.gauthierhien.shoppinglist.model.ShoppingData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class CategoriesTest {
    private val produce = Category("c1", "Produce")
    private val dairy = Category("c2", "Dairy")

    private val data = ShoppingData(
        items = listOf(
            Item("a", "Milk", categoryId = "c2"),
            Item("b", "Candles"),
            Item("c", "Bananas", categoryId = "c1"),
            Item("d", "Apples", categoryId = "c1"),
            Item("e", "Eggs", categoryId = "c2", purchased = true),
        ),
        categories = listOf(produce, dairy),
    )

    private fun titles(d: ShoppingData) = Categories.sections(d).map { s -> s.title to s.items.map { it.name } }

    @Test
    fun noCategoryMeansOnePlainSection() {
        val plain = ShoppingData(items = listOf(Item("a", "Milk"), Item("b", "Eggs", purchased = true)))
        assertEquals(listOf(Section(null, listOf(plain.items[0]))), Categories.sections(plain))
        assertEquals(emptyList(), Categories.sections(ShoppingData()))
    }

    @Test
    fun sectionsFollowTheCategoryOrderThenOther() {
        assertEquals(
            listOf("Produce" to listOf("Bananas", "Apples"), "Dairy" to listOf("Milk"), "Other" to listOf("Candles")),
            titles(data),
        )
    }

    @Test
    fun emptySectionsAreLeftOut() {
        val d = data.copy(items = data.items.filter { it.categoryId == "c1" })
        assertEquals(listOf("Produce" to listOf("Bananas", "Apples")), titles(d))
    }

    @Test
    fun createReusesAnExistingNameAndRefusesBlank() {
        val (d, created) = Categories.create(data, " Bakery ", "c3")!!
        assertEquals(Category("c3", "Bakery"), created)
        assertEquals(listOf("Produce", "Dairy", "Bakery"), d.categories.map { it.name })
        val (same, existing) = Categories.create(data, "dairy", "c4")!!
        assertSame(data, same)
        assertEquals(dairy, existing)
        assertNull(Categories.create(data, "  ", "c5"))
    }

    @Test
    fun renameRefusesBlankAndTakenNames() {
        assertEquals("Fruit", Categories.rename(data, "c1", "Fruit")!!.categories[0].name)
        assertEquals("PRODUCE", Categories.rename(data, "c1", "PRODUCE")!!.categories[0].name)
        assertNull(Categories.rename(data, "c1", "dairy"))
        assertNull(Categories.rename(data, "c1", " "))
    }

    @Test
    fun deleteMovesProductsFavoritesAndDefaultToNone() {
        val d = Categories.delete(
            data.copy(favorites = listOf(Favorite("f", "Pears", categoryId = "c1")), defaultCategoryId = "c1"),
            "c1",
        )
        assertEquals(listOf(dairy), d.categories)
        assertNull(d.items.first { it.name == "Bananas" }.categoryId)
        assertNull(d.favorites[0].categoryId)
        assertNull(d.defaultCategoryId)
        assertEquals(listOf("Dairy" to listOf("Milk"), "Other" to listOf("Candles", "Bananas", "Apples")), titles(d))
    }

    @Test
    fun moveSwapsAndStopsAtTheEnds() {
        assertEquals(listOf(dairy, produce), Categories.move(data, "c2", -1).categories)
        assertSame(data, Categories.move(data, "c1", -1))
        assertSame(data, Categories.move(data, "c2", +1))
    }

    @Test
    fun newProductsTakeThePickedThenTheDefaultCategory() {
        assertEquals("c1", Categories.forNewItem(data, "c1"))
        assertNull(Categories.forNewItem(data, null))
        val withDefault = data.copy(defaultCategoryId = "c2")
        assertEquals("c2", Categories.forNewItem(withDefault, null))
        assertEquals("c1", Categories.forNewItem(withDefault, "c1"))
        assertEquals("c2", Categories.forNewItem(withDefault, "gone"))
    }

    @Test
    fun setDefaultIgnoresUnknownCategories() {
        assertEquals("c1", Categories.setDefault(data, "c1").defaultCategoryId)
        assertNull(Categories.setDefault(data, "gone").defaultCategoryId)
    }

    @Test
    fun repairDropsDanglingAndDuplicateCategories() {
        val broken = data.copy(
            categories = listOf(produce, Category("c9", "produce"), Category("c8", " ")),
            defaultCategoryId = "c9",
        )
        val d = Categories.repair(broken)
        assertEquals(listOf(produce), d.categories)
        assertNull(d.items.first { it.name == "Milk" }.categoryId)
        assertNull(d.defaultCategoryId)
    }

    @Test
    fun addNamesTheCategoryAndARestoredProductKeepsItsOwnUnlessPicked() {
        val (list, outcome) = ShoppingList.add(data.items, "Butter", "n", "c2", categoryName = { "Dairy" })
        assertEquals(AddOutcome.Added("Butter", "Dairy"), outcome)
        assertEquals("Added Butter to Dairy", outcome.message)
        assertEquals("c2", list.first { it.name == "Butter" }.categoryId)

        val (kept, _) = ShoppingList.add(data.items, "eggs", "n", "c1")
        assertEquals("c2", kept.first { it.name == "Eggs" }.categoryId)
        val (moved, _) = ShoppingList.add(data.items, "eggs", "n", "c1", picked = true)
        assertEquals("c1", moved.first { it.name == "Eggs" }.categoryId)
    }

    @Test
    fun changingCategoryPutsTheProductAtTheEndOfItsNewSection() {
        val items = ShoppingList.setCategory(data.items, "a", "c1")
        assertEquals("Produce" to listOf("Bananas", "Apples", "Milk"), titles(data.copy(items = items))[0])
        assertSame(data.items, ShoppingList.setCategory(data.items, "a", "c2"))
    }
}
