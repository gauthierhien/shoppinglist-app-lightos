package com.gauthierhien.shoppinglist

import com.gauthierhien.shoppinglist.logic.AddOutcome
import com.gauthierhien.shoppinglist.logic.Favorites
import com.gauthierhien.shoppinglist.model.Category
import com.gauthierhien.shoppinglist.model.Favorite
import com.gauthierhien.shoppinglist.model.Item
import com.gauthierhien.shoppinglist.model.ShoppingData
import com.gauthierhien.shoppinglist.store.FileIo
import com.gauthierhien.shoppinglist.store.Repository
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FavoritesTest {
    private val data = ShoppingData(
        items = listOf(Item("i1", "Bread", categoryId = "c2"), Item("i2", "Basil", purchased = true)),
        categories = listOf(Category("c1", "Produce"), Category("c2", "Bakery")),
        favorites = listOf(
            Favorite("f1", "Bananas", "c1", lastUsedAt = "2026-12-01T00:00:00Z"),
            Favorite("f2", "Bagels", "c2", lastUsedAt = "2026-12-10T00:00:00Z"),
            Favorite("f3", "Bread", "c2"),
            Favorite("f4", "Baking soda"),
            Favorite("f5", "Kombucha"),
            Favorite("f6", "Basil", "c1"),
        ),
    )

    private fun names(list: List<Favorite>) = list.map { it.name }

    @Test
    fun prefixMatchesComeFirstThenRecencyAndFavoritesToBuyAreLeftOut() {
        assertEquals(listOf("Bagels", "Bananas", "Baking soda", "Basil"), names(Favorites.suggestions(data, " ba")))
        assertEquals(listOf("Kombucha"), names(Favorites.suggestions(data, "bu")))
        assertEquals(emptyList(), Favorites.suggestions(data, "  "))
        assertEquals(2, Favorites.suggestions(data, "ba", limit = 2).size)
    }

    @Test
    fun containsMatchesComeAfterPrefixMatches() {
        val d = data.copy(favorites = data.favorites + Favorite("f7", "Oat milk", lastUsedAt = "2026-12-12T00:00:00Z") + Favorite("f8", "Milk"))
        assertEquals(listOf("Milk", "Oat milk"), names(Favorites.suggestions(d, "mil")))
    }

    @Test
    fun onTheListShowsMatchingProductsToBuyOnly() {
        assertEquals(listOf("Bread"), Favorites.onTheList(data, "rea", 4).map { it.name })
        assertEquals(emptyList(), Favorites.onTheList(data, "basil", 4))
        assertEquals(emptyList(), Favorites.onTheList(data, "bread", 0))
    }

    @Test
    fun toggleCreatesWithTheProductCategoryAndRemovesByName() {
        val item = Item("x", "Coffee", categoryId = "c1")
        val on = Favorites.toggle(data, item, "f9")
        assertEquals(Favorite("f9", "Coffee", "c1"), Favorites.byName(on, "coffee"))
        assertTrue(Favorites.isFavorite(on, item))
        val off = Favorites.toggle(on, item.copy(name = "COFFEE"), "f10")
        assertNull(Favorites.byName(off, "Coffee"))
    }

    @Test
    fun renameRefusesBlankAndTakenNames() {
        assertEquals("Baguette", Favorites.find(Favorites.rename(data, "f3", "Baguette")!!, "f3")!!.name)
        assertNull(Favorites.rename(data, "f3", "bagels"))
        assertNull(Favorites.rename(data, "f3", " "))
    }

    @Test
    fun repairDropsBlankAndDuplicateNames() {
        val d = data.copy(favorites = listOf(Favorite("a", "Tea"), Favorite("b", " tea "), Favorite("c", " ")))
        assertEquals(listOf("Tea"), names(Favorites.repair(d).favorites))
    }
}

class RepositoryFavoritesTest {
    private class MapIo(val files: MutableMap<String, String> = mutableMapOf()) : FileIo {
        override fun read(path: String) = files[path]
        override fun write(path: String, text: String) { files[path] = text }
        override fun delete(path: String) { files.remove(path) }
    }

    private fun repo(io: FileIo, time: String = "2026-12-13T10:00:00Z"): Repository {
        var n = 0
        return Repository(io, clock = { Instant.parse(time) }, newId = { "id${++n}" })
    }

    @Test
    fun aFavoriteGivesItsSpellingAndCategoryAndIsMarkedUsed() {
        val io = MapIo()
        val repo = repo(io)
        val dairy = repo.createCategory("Dairy")!!
        repo.add("Oat milk", dairy.id)
        repo.toggleFavorite(repo.data.value.items[0].id)
        repo.clearPurchased()
        repo.toggle(repo.data.value.items[0].id)
        repo.clearPurchased()
        assertTrue(repo.data.value.items.isEmpty())

        assertEquals(AddOutcome.Added("Oat milk", "Dairy"), repo.add("  OAT MILK "))
        val favorite = repo.data.value.favorites.single()
        assertEquals("2026-12-13T10:00:00Z", favorite.lastUsedAt)

        val produce = repo.createCategory("Produce")!!
        repo.delete(repo.data.value.items[0].id)
        assertEquals(AddOutcome.Added("Oat milk", "Produce"), repo.add("oat milk", produce.id))

        assertEquals(favorite, repo(io).data.value.favorites.single())
    }

    @Test
    fun favoriteOffKeepsTheProductAndEditsPersist() {
        val io = MapIo()
        val repo = repo(io)
        repo.add("Tea")
        val id = repo.data.value.items[0].id
        repo.toggleFavorite(id)
        val fav = repo.data.value.favorites.single()
        assertFalse(repo.renameFavorite(fav.id, ""))
        assertTrue(repo.renameFavorite(fav.id, "Green tea"))
        repo.deleteFavorite(fav.id)
        assertTrue(repo.data.value.favorites.isEmpty())
        assertEquals("Tea", repo.find(id)!!.name)
    }
}
