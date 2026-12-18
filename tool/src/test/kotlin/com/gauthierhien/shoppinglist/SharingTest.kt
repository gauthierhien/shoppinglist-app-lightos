package com.gauthierhien.shoppinglist

import com.gauthierhien.shoppinglist.logic.Sync
import com.gauthierhien.shoppinglist.share.PutResult
import com.gauthierhien.shoppinglist.share.Relay
import com.gauthierhien.shoppinglist.share.RelayException
import com.gauthierhien.shoppinglist.share.Remote
import com.gauthierhien.shoppinglist.share.ShareCrypto
import com.gauthierhien.shoppinglist.share.ShareLink
import com.gauthierhien.shoppinglist.share.ShareState
import com.gauthierhien.shoppinglist.share.ShareStatus
import com.gauthierhien.shoppinglist.share.ShareStore
import com.gauthierhien.shoppinglist.share.Sharing
import com.gauthierhien.shoppinglist.share.SyncScheduler
import com.gauthierhien.shoppinglist.store.FileIo
import com.gauthierhien.shoppinglist.store.Repository
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking

/** The relay of relay/src/index.ts, in memory: revisions, 409 with the current copy, token check. */
class FakeRelay : Relay {
    class Stored(var rev: Int, var blob: ByteArray, val token: String)
    val lists = mutableMapOf<String, Stored>()
    /** Deleted lists: the relay answers 410 for them (relay/src/index.ts). */
    val deleted = mutableSetOf<String>()
    var requests = 0
    var offline = false

    private fun check(link: ShareLink): Stored? {
        requests++
        if (offline) throw RelayException.Offline()
        if (link.listId in deleted) throw RelayException.Stopped()
        val stored = lists[link.listId] ?: return null
        if (stored.token != link.token()) throw RelayException.Gone(403)
        return stored
    }

    override suspend fun get(link: ShareLink): Remote? = check(link)?.let { Remote(it.rev, it.blob) }

    override suspend fun put(link: ShareLink, blob: ByteArray, ifMatch: Int?): PutResult {
        val stored = check(link)
        if (ifMatch == null) {
            if (stored != null) return PutResult.Conflict(Remote(stored.rev, stored.blob))
            lists[link.listId] = Stored(1, blob, link.token())
            return PutResult.Saved(1)
        }
        stored ?: throw RelayException.Gone(404)
        if (stored.rev != ifMatch) return PutResult.Conflict(Remote(stored.rev, stored.blob))
        stored.rev++
        stored.blob = blob
        return PutResult.Saved(stored.rev)
    }

    override suspend fun delete(link: ShareLink) {
        val stored = runCatching { check(link) }.getOrElse { if (it is RelayException.Stopped) return else throw it }
        if (stored != null) {
            lists.remove(link.listId)
            deleted += link.listId
        }
    }
}

private class MemoryStore : ShareStore {
    var state: ShareState? = null
    override suspend fun load() = state
    override suspend fun save(state: ShareState) {
        this.state = state
    }
    override suspend fun clear() {
        state = null
    }
}

private class SharingPhone(name: String, relay: Relay) {
    val io = object : FileIo {
        val files = mutableMapOf<String, String>()
        override fun read(path: String) = files[path]
        override fun write(path: String, text: String) {
            files[path] = text
        }
        override fun delete(path: String) {
            files.remove(path)
        }
    }
    var now: Instant = Instant.parse("2026-12-17T10:00:00Z")
    private var n = 0
    val repo = Repository(io, clock = { now }, newId = { "$name-${++n}" })
    val store = MemoryStore()
    val sharing = Sharing(repo, relay, store, clock = { now })

    init {
        repo.onLocalChange = { runBlocking { sharing.markPending() } }
    }

    fun later() {
        now = now.plusSeconds(1)
    }

    fun names() = repo.data.value.items.map { it.name }
    fun item(name: String) = repo.data.value.items.first { it.name == name }
}

class ShareCryptoTest {
    @Test
    fun theLinkRoundTripsThroughTheQrText() {
        val link = ShareLink.create()
        val uri = link.toUri()
        assertTrue(uri.startsWith("shoppinglist://v1?id="))
        assertEquals(link, ShareLink.parse(uri))
        assertEquals(22, link.listId.length)
        assertNull(ShareLink.parse("https://example.com"))
        assertNull(ShareLink.parse("shoppinglist://v1?id=short&k=abc"))
        assertNull(ShareLink.parse("WIFI:S:home;T:WPA;P:secret;;"))
    }

    @Test
    fun theTokenIsStableAndRevealsNothingOfTheKey() {
        val link = ShareLink.create()
        assertEquals(link.token(), ShareLink(link.listId, link.key.copyOf()).token())
        assertFalse(link.token().contains(ShareLink.b64url(link.key)))
        assertTrue(Regex("^[A-Za-z0-9_-]{43}$").matches(link.token()))
    }

    @Test
    fun aSealedListOpensOnlyWithItsKeyAndItsList() {
        val link = ShareLink.create()
        val plain = "{\"items\":[{\"name\":\"Milk\"}]}".toByteArray()
        val sealed = ShareCrypto.seal(link, plain)
        assertEquals(plain.decodeToString(), ShareCrypto.open(link, sealed).decodeToString())
        assertFalse(sealed.decodeToString(throwOnInvalidSequence = false).contains("Milk"))
        // Another key, another list id, a flipped bit: all refused.
        assertFailsWith<Exception> { ShareCrypto.open(ShareLink.create(), sealed) }
        assertFailsWith<Exception> { ShareCrypto.open(ShareLink(ShareLink.create().listId, link.key), sealed) }
        val tampered = sealed.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertFailsWith<Exception> { ShareCrypto.open(link, tampered) }
        // Two seals of the same list differ (fresh nonce).
        assertFalse(sealed.contentEquals(ShareCrypto.seal(link, plain)))
    }
}

class SharingTest {
    @Test
    fun twoPhonesPairAndSeeTheSameList() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        val b = SharingPhone("b", relay)
        a.repo.add("Milk")
        a.repo.add("Bread")
        b.repo.add("Eggs")
        b.repo.add("milk")

        val link = a.sharing.start()
        assertIs<ShareStatus.On>(a.sharing.status.value)
        b.sharing.join(ShareLink.parse(link.toUri())!!)
        a.sharing.sync()

        assertEquals(setOf("Milk", "Bread", "Eggs"), a.names().toSet())
        assertEquals(Sync.shared(a.repo.data.value), Sync.shared(b.repo.data.value))
        assertEquals(3, a.names().size)
    }

    @Test
    fun theRelayOnlyEverHoldsCiphertext() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        a.repo.add("Secret sauce")
        val link = a.sharing.start()
        val stored = relay.lists.getValue(link.listId)
        val asText = stored.blob.decodeToString(throwOnInvalidSequence = false)
        assertFalse(asText.contains("Secret"))
        assertFalse(asText.contains("items"))
        assertFalse(stored.token.contains(ShareLink.b64url(link.key)))
        // Sealed with the key, it holds the list.
        assertTrue(Sharing.decode(link, stored.blob).items.any { it.name == "Secret sauce" })
    }

    @Test
    fun editsTravelBothWays() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        val b = SharingPhone("b", relay)
        val link = a.sharing.start()
        b.sharing.join(link)

        a.later(); a.repo.add("Tea")
        a.sharing.sync(pull = false)
        b.sharing.sync()
        assertEquals(listOf("Tea"), b.names())

        b.later(); b.repo.toggle(b.item("Tea").id)
        b.sharing.sync(pull = false)
        a.sharing.sync()
        assertTrue(a.item("Tea").purchased)
    }

    @Test
    fun simultaneousEditsAreMergedThroughA409() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        val b = SharingPhone("b", relay)
        a.repo.add("Milk")
        a.sharing.start()
        b.sharing.join(a.sharing.link()!!)
        a.sharing.sync()

        // Both edit before syncing: b pushes first, a gets a 409 and merges.
        a.later(); a.repo.add("Bread")
        b.later(); b.repo.rename(b.item("Milk").id, "Oat milk")
        b.sharing.sync(pull = false)
        a.sharing.sync(pull = false)
        b.sharing.sync()
        assertEquals(listOf("Oat milk", "Bread"), a.names())
        assertEquals(Sync.shared(a.repo.data.value), Sync.shared(b.repo.data.value))
        assertFalse(a.store.state!!.pending)
    }

    @Test
    fun nothingIsSentWithoutAShareOrWithoutChanges() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        a.repo.add("Milk")
        a.sharing.sync()
        a.sharing.sync(pull = false)
        assertEquals(0, relay.requests)
        assertEquals(ShareStatus.Off, a.sharing.status.value)

        a.sharing.start()
        val after = relay.requests
        a.sharing.sync(pull = false)
        assertEquals(after, relay.requests)
        a.sharing.sync()
        assertEquals(after + 1, relay.requests) // a pull that finds nothing new sends nothing back
    }

    @Test
    fun offlineChangesStayPendingAndGoLater() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        val b = SharingPhone("b", relay)
        val link = a.sharing.start()
        b.sharing.join(link)

        relay.offline = true
        a.later(); a.repo.add("Rice")
        a.sharing.sync(pull = false)
        val status = a.sharing.status.value
        assertIs<ShareStatus.On>(status)
        assertEquals(ShareStatus.Problem.Offline, status.problem)
        assertTrue(a.store.state!!.pending)
        assertEquals(listOf("Rice"), a.names())

        relay.offline = false
        a.sharing.sync(pull = false)
        assertFalse(a.store.state!!.pending)
        b.sharing.sync()
        assertEquals(listOf("Rice"), b.names())
    }

    @Test
    fun aWrongOrDeadCodeIsRefusedAndChangesNothing() = runBlocking<Unit> {
        val relay = FakeRelay()
        val b = SharingPhone("b", relay)
        b.repo.add("Eggs")
        assertFailsWith<RelayException.Gone> { b.sharing.join(ShareLink.create()) }
        assertEquals(ShareStatus.Off, b.sharing.status.value)
        assertNull(b.store.state)

        val a = SharingPhone("a", relay)
        val link = a.sharing.start()
        val forged = ShareLink(link.listId, ShareLink.create().key)
        assertFailsWith<RelayException.Gone> { b.sharing.join(forged) }
        assertEquals(listOf("Eggs"), b.names())
    }

    @Test
    fun stopEndsSharingOnBothPhonesAndEachKeepsItsCopy() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        val b = SharingPhone("b", relay)
        a.repo.add("Milk")
        val link = a.sharing.start()
        b.sharing.join(link)
        b.sharing.stop()
        assertEquals(ShareStatus.Off, b.sharing.status.value)
        assertEquals(listOf("Milk"), b.names())
        assertNull(relay.lists[link.listId])

        // B's new products stay on B, and A learns that sharing was stopped.
        b.later(); b.repo.add("Local only")
        b.sharing.sync(pull = false)
        a.later(); a.repo.add("Eggs")
        a.sharing.sync()
        val status = assertIs<ShareStatus.On>(a.sharing.status.value)
        assertEquals(ShareStatus.Problem.Stopped, status.problem)
        assertEquals(listOf("Milk", "Eggs"), a.names())
        // A never brings the list back, and goes quiet until its own STOP.
        assertNull(relay.lists[link.listId])
        val before = relay.requests
        a.sharing.sync()
        assertEquals(before, relay.requests)
        a.sharing.stop()
        assertEquals(before, relay.requests)
        assertEquals(ShareStatus.Off, a.sharing.status.value)
    }

    @Test
    fun theStoppedStateSurvivesARestart() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        val b = SharingPhone("b", relay)
        b.sharing.join(a.sharing.start())
        b.sharing.stop()
        a.sharing.sync()
        val restarted = Sharing(a.repo, relay, a.store)
        restarted.restore()
        assertEquals(ShareStatus.Problem.Stopped, assertIs<ShareStatus.On>(restarted.status.value).problem)
    }

    @Test
    fun anOldCodeCanNotJoinAfterStop() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        val c = SharingPhone("c", relay)
        val link = a.sharing.start()
        a.sharing.stop()
        assertFailsWith<RelayException.Stopped> { c.sharing.join(link) }
        assertEquals(ShareStatus.Off, c.sharing.status.value)
    }

    @Test
    fun stopNeedsTheConnectionAndKeepsSharingOtherwise() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        val link = a.sharing.start()
        relay.offline = true
        assertFailsWith<RelayException.Offline> { a.sharing.stop() }
        assertIs<ShareStatus.On>(a.sharing.status.value)
        assertEquals(link, a.sharing.link())
        relay.offline = false
        a.sharing.stop()
        assertEquals(ShareStatus.Off, a.sharing.status.value)
    }

    @Test
    fun aListTheRelayForgotIsPutBack() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        a.repo.add("Milk")
        val link = a.sharing.start()
        relay.lists.clear() // 180 days without a write
        a.sharing.sync()
        assertEquals(listOf("Milk"), Sharing.decode(link, relay.lists.getValue(link.listId).blob).items.map { it.name })
    }

    @Test
    fun theDefaultCategoryStaysOnItsPhone() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = SharingPhone("a", relay)
        val b = SharingPhone("b", relay)
        val dairy = a.repo.createCategory("Dairy")!!
        a.repo.setDefaultCategory(dairy.id)
        val link = a.sharing.start()
        b.sharing.join(link)
        assertEquals(listOf("Dairy"), b.repo.data.value.categories.map { it.name })
        assertNull(b.repo.data.value.defaultCategoryId)
        assertEquals(dairy.id, a.repo.data.value.defaultCategoryId)
    }
}

/** When the tool talks to the relay (spec 6.4), with a 50 ms debounce instead of 2 s. */
class SyncSchedulerTest {
    private class Scheduled(val phone: SharingPhone, scope: CoroutineScope) {
        var now: Instant = Instant.parse("2026-12-17T10:00:00Z")
        var retries = 0
        val sync = SyncScheduler(
            phone.sharing, scope, retryLater = { retries++ }, clock = { now }, debounceMillis = 50,
        )

        init {
            phone.repo.onLocalChange = null
        }

        fun edit(change: (Repository) -> Unit) = run {
            phone.later()
            change(phone.repo)
            sync.onLocalChange()
        }
    }

    @Test
    fun editsCloseTogetherGoInOneRequest() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = Scheduled(SharingPhone("a", relay), this)
        val b = Scheduled(SharingPhone("b", relay), this)
        val link = a.phone.sharing.start()
        b.phone.sharing.join(link)
        relay.requests = 0

        a.edit { it.add("Tea") }
        a.edit { it.add("Rice") }
        val last = a.edit { it.add("Salt") }
        last.join()
        assertEquals(1, relay.requests)

        b.sync.onOpen()!!.join()
        assertEquals(setOf("Tea", "Rice", "Salt"), b.phone.names().toSet())
        assertEquals(2, relay.requests)
    }

    @Test
    fun comingBackToTheListSoonDoesNotFetchAgain() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = Scheduled(SharingPhone("a", relay), this)
        a.phone.sharing.start()
        relay.requests = 0

        a.sync.onOpen()!!.join()
        assertNull(a.sync.onOpen())
        a.now = a.now.plusSeconds(10)
        assertNull(a.sync.onOpen())
        a.now = a.now.plusSeconds(30)
        a.sync.onOpen()!!.join()
        assertEquals(2, relay.requests)
    }

    @Test
    fun withoutSharingNothingGoesOnTheNetwork() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = Scheduled(SharingPhone("a", relay), this)
        a.edit { it.add("Tea") }.join()
        a.sync.onOpen()?.join()
        a.sync.onConnected().join()
        assertEquals(0, relay.requests)
        assertEquals(0, a.retries)
        assertEquals(ShareStatus.Off, a.phone.sharing.status.value)
    }

    @Test
    fun anOfflineEditIsSentWhenTheConnectionIsBack() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = Scheduled(SharingPhone("a", relay), this)
        val b = Scheduled(SharingPhone("b", relay), this)
        val link = a.phone.sharing.start()
        b.phone.sharing.join(link)

        relay.offline = true
        a.edit { it.add("Tea") }.join()
        val status = assertIs<ShareStatus.On>(a.phone.sharing.status.value)
        assertEquals(ShareStatus.Problem.Offline, status.problem)
        assertTrue(status.pending)
        assertEquals(1, a.retries)
        assertEquals(listOf("Tea"), a.phone.names())

        relay.offline = false
        a.sync.onConnected().join()
        assertNull(assertIs<ShareStatus.On>(a.phone.sharing.status.value).problem)
        assertFalse(a.phone.sharing.isPending())
        b.sync.onOpen()!!.join()
        assertEquals(listOf("Tea"), b.phone.names())

        // Nothing waiting any more: the connection coming back again sends nothing.
        relay.requests = 0
        a.sync.onConnected().join()
        assertEquals(0, relay.requests)
    }

    @Test
    fun theBackgroundJobAsksToRunAgainWhileOffline() = runBlocking<Unit> {
        val relay = FakeRelay()
        val a = Scheduled(SharingPhone("a", relay), this)
        a.phone.sharing.start()
        relay.offline = true
        a.edit { it.add("Tea") }.join()
        assertEquals(1, a.retries)

        // The job itself doesn't enqueue another copy of itself: it returns Retry.
        assertTrue(a.sync.run(pull = false, retry = false))
        assertEquals(1, a.retries)
        relay.offline = false
        assertFalse(a.sync.run(pull = false, retry = false))
    }
}
