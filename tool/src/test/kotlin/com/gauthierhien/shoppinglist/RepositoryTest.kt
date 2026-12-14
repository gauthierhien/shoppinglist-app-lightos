package com.gauthierhien.shoppinglist

import com.gauthierhien.shoppinglist.logic.AddOutcome
import com.gauthierhien.shoppinglist.store.FileIo
import com.gauthierhien.shoppinglist.store.Repository
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class MapIo(val files: MutableMap<String, String> = mutableMapOf()) : FileIo {
    var writes = 0
    override fun read(path: String) = files[path]
    override fun write(path: String, text: String) {
        writes++
        files[path] = text
    }
    override fun delete(path: String) {
        files.remove(path)
    }
}

class RepositoryTest {
    private fun repo(io: MapIo): Repository {
        var n = 0
        return Repository(io, clock = { Instant.parse("2026-12-13T10:00:00Z") }, newId = { "id${++n}" })
    }

    @Test
    fun roundTripsThroughTheFile() {
        val io = MapIo()
        val repo = repo(io)
        assertEquals(AddOutcome.Added("Milk"), repo.add("Milk"))
        repo.add("Bread")
        repo.toggle("id1")
        val text = io.files.getValue(Repository.FILE)
        assertTrue(text.contains("\"version\": 1"))

        val reopened = repo(io).data.value
        assertEquals(listOf("Bread", "Milk"), reopened.items.map { it.name })
        assertTrue(reopened.items[1].purchased)
        assertEquals("2026-12-13T10:00:00Z", reopened.items[1].purchasedAt)
    }

    @Test
    fun anUnreadableFileIsSetAsideAndTheListStartsEmpty() {
        val io = MapIo(mutableMapOf(Repository.FILE to "{ not json"))
        val repo = repo(io)
        assertTrue(repo.data.value.items.isEmpty())
        assertEquals("{ not json", io.files["${Repository.FILE}.bad"])
        assertNull(io.files[Repository.FILE])
    }

    @Test
    fun aHandEditedFileIsCleanedUp() {
        val io = MapIo(
            mutableMapOf(
                Repository.FILE to """
                    {"version":1,"items":[
                      {"id":"a","name":"Eggs","purchased":true},
                      {"id":"b","name":"  Milk "},
                      {"id":"b","name":"Milk again"},
                      {"id":"c","name":"   "}
                    ],"futureField":true}
                """.trimIndent(),
            ),
        )
        assertEquals(listOf("Milk", "Eggs"), repo(io).data.value.items.map { it.name })
    }

    @Test
    fun nothingIsWrittenWhenNothingChanges() {
        val io = MapIo()
        val repo = repo(io)
        repo.add("Milk")
        val writes = io.writes
        assertEquals(AddOutcome.AlreadyThere("Milk"), repo.add("milk"))
        assertEquals(AddOutcome.Empty, repo.add(" "))
        assertFalse(repo.rename("id1", ""))
        repo.clearPurchased()
        assertEquals(writes, io.writes)
    }

    @Test
    fun reloadPicksUpARestoredFile() {
        val io = MapIo()
        val repo = repo(io)
        repo.add("Milk")
        io.files[Repository.FILE] = """{"version":1,"items":[{"id":"z","name":"Coffee"}]}"""
        repo.reload()
        assertEquals(listOf("Coffee"), repo.data.value.items.map { it.name })
    }
}

class RepositoryCategoriesTest {
    private fun repo(io: FileIo): Repository {
        var n = 0
        return Repository(io, clock = { Instant.parse("2026-12-13T10:00:00Z") }, newId = { "id${++n}" })
    }

    @Test
    fun categoriesSurviveTheFileAndDrivePlacement() {
        val io = MapIo()
        val repo = repo(io)
        val dairy = repo.createCategory("Dairy")!!
        repo.setDefaultCategory(dairy.id)
        assertEquals(AddOutcome.Added("Milk", "Dairy"), repo.add("Milk"))
        val produce = repo.createCategory("Produce")!!
        assertEquals(AddOutcome.Added("Pears", "Produce"), repo.add("Pears", produce.id))
        repo.moveCategory(produce.id, -1)

        val reopened = repo(io).data.value
        assertEquals(listOf("Produce", "Dairy"), reopened.categories.map { it.name })
        assertEquals(dairy.id, reopened.defaultCategoryId)
        assertEquals(listOf(dairy.id, produce.id), reopened.items.map { it.categoryId })

        repo.deleteCategory(dairy.id)
        assertNull(repo.data.value.defaultCategoryId)
        assertNull(repo.find(reopened.items[0].id)!!.categoryId)
        assertFalse(repo.renameCategory(produce.id, " "))
    }
}
