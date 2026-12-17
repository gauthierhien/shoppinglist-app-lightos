package com.gauthierhien.shoppinglist

import com.gauthierhien.shoppinglist.logic.Sync
import com.gauthierhien.shoppinglist.model.ShoppingData
import com.gauthierhien.shoppinglist.store.FileIo
import com.gauthierhien.shoppinglist.store.Repository
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Files : FileIo {
    val files = mutableMapOf<String, String>()
    override fun read(path: String) = files[path]
    override fun write(path: String, text: String) {
        files[path] = text
    }
    override fun delete(path: String) {
        files.remove(path)
    }
}

/** One phone: its own file, its own clock (which can be wrong), its own ids. */
private class Phone(name: String, start: Instant = Instant.parse("2026-12-17T10:00:00Z")) {
    val io = Files()
    var now: Instant = start
    private var n = 0
    val repo = Repository(io, clock = { now }, newId = { "$name-${++n}" })
    val data get() = repo.data.value

    fun later(seconds: Long = 1) {
        now = now.plusSeconds(seconds)
    }

    fun item(name: String) = data.items.first { it.name == name }
    fun names() = data.items.map { it.name }
    fun toBuy() = data.items.filterNot { it.purchased }.map { it.name }
    fun purchased() = data.items.filter { it.purchased }.map { it.name }
}

/** Both phones go through the relay: each merges the other's state, so they converge. */
private fun exchange(a: Phone, b: Phone) {
    b.repo.mergeRemote(a.data)
    a.repo.mergeRemote(b.data)
    assertEquals(Sync.shared(a.data), Sync.shared(b.data), "the two phones must hold the same list")
}

class SyncMigrationTest {
    @Test
    fun aVersion1FileKeepsEverythingAndItsOrder() {
        val phone = Phone("a")
        phone.io.files[Repository.FILE] = """
            {"version":1,"items":[
              {"id":"i1","name":"Milk","categoryId":"c1"},
              {"id":"i2","name":"Pears"},
              {"id":"i3","name":"Bread","categoryId":"c1"},
              {"id":"i4","name":"Eggs","purchased":true,"purchasedAt":"2026-12-14T09:00:00Z"},
              {"id":"i5","name":"Rice","purchased":true,"purchasedAt":"2026-12-13T18:30:00.5Z"}
            ],"categories":[{"id":"c1","name":"Dairy"},{"id":"c2","name":"Produce"}],
            "favorites":[{"id":"f1","name":"Milk","categoryId":"c1","lastUsedAt":"2026-12-14T08:00:00Z"}],
            "defaultCategoryId":"c2"}
        """.trimIndent()
        val repo = Repository(phone.io, clock = { phone.now })
        val data = repo.data.value
        assertEquals(listOf("Milk", "Pears", "Bread", "Eggs", "Rice"), data.items.map { it.name })
        assertEquals(listOf("c1", null, "c1", null, null), data.items.map { it.categoryId })
        assertEquals(listOf("Dairy", "Produce"), data.categories.map { it.name })
        assertEquals("c2", data.defaultCategoryId)
        assertEquals("2026-12-14T08:00:00Z", data.favorites.single().lastUsedAt)
        assertEquals(2, data.version)
        // The order survives a round trip through the sync order.
        assertEquals(data.items, Sync.canonicalOrder(data.items))

        repo.add("Butter")
        val reopened = Repository(phone.io, clock = { phone.now }).data.value
        assertEquals(listOf("Milk", "Pears", "Bread", "Butter", "Eggs", "Rice"), reopened.items.map { it.name })
        assertTrue(phone.io.files.getValue(Repository.FILE).contains("\"version\": 2"))
    }

    @Test
    fun aMigratedListMergesWithAnEmptyOne() {
        val a = Phone("a")
        a.io.files[Repository.FILE] = """{"version":1,"items":[{"id":"i1","name":"Milk"},{"id":"i2","name":"Tea"}]}"""
        a.repo.reload()
        val b = Phone("b")
        exchange(a, b)
        assertEquals(listOf("Milk", "Tea"), b.names())
    }
}

class SyncMergeTest {
    @Test
    fun simultaneousAddsAreAllKept() {
        val a = Phone("a")
        val b = Phone("b")
        a.repo.add("Bread")
        b.repo.add("Eggs")
        a.later(); b.later()
        a.repo.add("Milk")
        b.repo.add("milk")
        exchange(a, b)
        assertEquals(listOf("Bread", "Eggs", "Milk"), a.names())
    }

    @Test
    fun checkingOnBothSidesKeepsTheLaterCheck() {
        val a = Phone("a")
        val b = Phone("b")
        a.repo.add("Milk")
        exchange(a, b)
        a.later(10); b.later(20)
        a.repo.toggle(a.item("Milk").id)
        b.repo.toggle(b.item("Milk").id)
        exchange(a, b)
        assertEquals(listOf("Milk"), a.purchased())
        assertEquals("2026-12-17T10:00:20Z", a.item("Milk").purchasedAt)
    }

    @Test
    fun aCheckAndARenameOnTheOtherPhoneBothSurvive() {
        val a = Phone("a")
        val b = Phone("b")
        a.repo.add("Milk")
        exchange(a, b)
        a.later(); b.later()
        a.repo.toggle(a.item("Milk").id)
        b.repo.rename(b.item("Milk").id, "Oat milk")
        exchange(a, b)
        assertEquals(listOf("Oat milk"), a.purchased())
    }

    @Test
    fun aDeletionLosesToALaterChangeAndWinsOverAnEarlierOne() {
        val a = Phone("a")
        val b = Phone("b")
        a.repo.add("Milk")
        a.repo.add("Tea")
        exchange(a, b)

        // Milk: deleted on a, then renamed on b: the rename is later, Milk comes back renamed.
        a.later(1); a.repo.delete(a.item("Milk").id)
        b.later(2); b.repo.rename(b.item("Milk").id, "Whole milk")
        // Tea: renamed on b, then deleted on a: the deletion is later, Tea goes.
        b.later(1); b.repo.rename(b.item("Tea").id, "Green tea")
        a.later(5); a.repo.delete(a.item("Tea").id)
        exchange(a, b)
        assertEquals(listOf("Whole milk"), a.names())
    }

    @Test
    fun clearPurchasedOnOnePhone() {
        val a = Phone("a")
        val b = Phone("b")
        listOf("Milk", "Tea", "Eggs", "Rice").forEach { a.repo.add(it) }
        a.repo.toggle(a.item("Milk").id)
        a.repo.toggle(a.item("Tea").id)
        a.repo.toggle(a.item("Eggs").id)
        exchange(a, b)
        assertEquals(listOf("Eggs", "Tea", "Milk"), b.purchased())

        a.later(5); a.repo.clearPurchased()
        // b unchecked Eggs after a cleared: Eggs stays, back to the end of the list.
        b.later(10); b.repo.toggle(b.item("Eggs").id)
        exchange(a, b)
        assertEquals(listOf("Rice", "Eggs"), a.names())
        assertTrue(a.data.items.none { it.purchased })
    }

    @Test
    fun theOrderOfTheProductsFollowsTheirMoves() {
        val a = Phone("a")
        val b = Phone("b")
        listOf("Milk", "Tea", "Eggs").forEach { a.repo.add(it); a.later() }
        exchange(a, b)
        a.later(); a.repo.add("Bread")
        b.later(5); b.repo.toggle(b.item("Milk").id)
        b.later(); b.repo.toggle(b.item("Milk").id) // unchecked last: Milk goes to the end
        exchange(a, b)
        assertEquals(listOf("Tea", "Eggs", "Bread", "Milk"), a.names())
    }

    @Test
    fun theOrderOfTheCategoriesIsTheLastMoveWithNewOnesAtTheEnd() {
        val a = Phone("a")
        val b = Phone("b")
        val dairy = a.repo.createCategory("Dairy")!!
        a.repo.createCategory("Produce")
        val bakery = a.repo.createCategory("Bakery")!!
        exchange(a, b)

        a.later(); a.repo.moveCategory(bakery.id, -2)
        b.later(2); b.repo.createCategory("Frozen")
        exchange(a, b)
        assertEquals(listOf("Bakery", "Dairy", "Produce", "Frozen"), a.data.categories.map { it.name })

        // Both move: the later move wins.
        a.later(1); a.repo.moveCategory(dairy.id, -1)
        b.later(10); b.repo.moveCategory(dairy.id, 2)
        exchange(a, b)
        assertEquals(listOf("Bakery", "Produce", "Frozen", "Dairy"), a.data.categories.map { it.name })
    }

    @Test
    fun theSameCategoryCreatedOnBothPhonesBecomesOne() {
        val a = Phone("a")
        val b = Phone("b")
        val dairyA = a.repo.createCategory("Dairy")!!
        a.repo.add("Milk", dairyA.id)
        val dairyB = b.repo.createCategory("dairy")!!
        b.repo.add("Yogurt", dairyB.id)
        b.repo.setDefaultCategory(dairyB.id)
        exchange(a, b)
        val dairy = a.data.categories.single()
        assertEquals(listOf(dairy.id, dairy.id), a.data.items.map { it.categoryId })
        assertEquals(dairy.id, b.data.defaultCategoryId)
        // An old copy of b (before the merge) still converges to the single category.
        a.repo.mergeRemote(b.data.copy(categories = b.data.categories + dairyB))
        assertEquals(1, a.data.categories.size)
    }

    @Test
    fun aCategoryDeletedOnOnePhoneSendsTheOtherPhonesProductsToOther() {
        val a = Phone("a")
        val b = Phone("b")
        val dairy = a.repo.createCategory("Dairy")!!
        exchange(a, b)
        a.later(); a.repo.deleteCategory(dairy.id)
        b.later(); b.repo.add("Milk", dairy.id)
        b.repo.toggleFavorite(b.item("Milk").id)
        exchange(a, b)
        assertTrue(a.data.categories.isEmpty())
        assertNull(a.item("Milk").categoryId)
        assertNull(a.data.favorites.single().categoryId)
    }

    @Test
    fun favoritesAreShared() {
        val a = Phone("a")
        val b = Phone("b")
        a.repo.add("Milk")
        a.repo.toggleFavorite(a.item("Milk").id)
        b.repo.add("milk")
        b.repo.toggleFavorite(b.item("milk").id)
        exchange(a, b)
        assertEquals(1, a.data.favorites.size)
        assertEquals(1, a.data.items.size)

        a.later(); a.repo.deleteFavorite(a.data.favorites.single().id)
        exchange(a, b)
        assertTrue(b.data.favorites.isEmpty())
    }

    @Test
    fun aPhoneWhoseClockIsLateStillWinsWithAnEditMadeAfterSeeingTheOther() {
        val a = Phone("a")
        val b = Phone("b", start = Instant.parse("2026-12-17T09:55:00Z")) // five minutes late
        a.repo.add("Milk")
        a.later(); a.repo.rename(a.item("Milk").id, "Oat milk")
        exchange(a, b)
        b.later(); b.repo.rename(b.item("Oat milk").id, "Soy milk")
        b.repo.toggle(b.item("Soy milk").id)
        exchange(a, b)
        assertEquals(listOf("Soy milk"), a.purchased())
        assertTrue(b.data.clock > a.data.items.single().nameAt - 1)
    }

    @Test
    fun mergingIsSymmetricAndIdempotent() {
        val a = Phone("a")
        val b = Phone("b")
        val dairy = a.repo.createCategory("Dairy")!!
        listOf("Milk", "Tea").forEach { a.repo.add(it, dairy.id) }
        exchange(a, b)
        a.later(); a.repo.toggle(a.item("Milk").id); a.repo.add("Bread")
        b.later(); b.repo.rename(b.item("Tea").id, "Green tea"); b.repo.createCategory("Bakery")
        val ab = Sync.merge(a.data, b.data)
        val ba = Sync.merge(b.data, a.data)
        assertEquals(Sync.shared(ab), Sync.shared(ba))
        assertEquals(Sync.shared(ab), Sync.shared(Sync.merge(ab, b.data)))
        assertEquals(Sync.shared(ab), Sync.shared(Sync.merge(ab, ab)))
    }

    @Test
    fun tombstonesArePurgedAfterThirtyDays() {
        val a = Phone("a")
        a.repo.add("Milk")
        a.repo.delete(a.item("Milk").id)
        assertEquals(1, a.data.deleted.size)
        a.later(Duration.ofDays(31).seconds)
        a.repo.add("Tea")
        val reopened = Repository(a.io, clock = { a.now }).data.value
        assertTrue(reopened.deleted.isEmpty())
        assertFalse(reopened.items.any { it.name == "Milk" })
    }

    @Test
    fun noEditMeansNoChange() {
        val a = Phone("a")
        a.repo.add("Milk")
        val before = a.data
        assertEquals(before, Sync.stamp(before, before, 0))
        assertEquals(Sync.shared(before), Sync.shared(Sync.merge(before, ShoppingData())))
    }
}
