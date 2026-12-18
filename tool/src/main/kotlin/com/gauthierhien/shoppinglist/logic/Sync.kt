package com.gauthierhien.shoppinglist.logic

import com.gauthierhien.shoppinglist.model.Category
import com.gauthierhien.shoppinglist.model.Favorite
import com.gauthierhien.shoppinglist.model.Item
import com.gauthierhien.shoppinglist.model.ShoppingData
import com.gauthierhien.shoppinglist.model.Tombstone
import java.time.Instant

/**
 * What makes the list mergeable between two phones (S6, spec section 6). Pure functions, no
 * Android, no network.
 *
 * - [stamp] dates every local change: the logic objects (ShoppingList, Categories, Favorites)
 *   stay unaware of sync, and the repository stamps the difference between two states.
 * - [merge] combines two states. Last writer wins, field by field for products (name, category,
 *   checked, position), element by element for categories and favorites, and as a whole for the
 *   order of the categories. A deletion wins over the changes made before it, and loses to the
 *   changes made after it. The result does not depend on which side is "local".
 */
object Sync {
    const val TOMBSTONE_DAYS = 30L
    private const val DAY_MS = 86_400_000L

    /** Turns a v1 file (no clocks) into a v2 one, keeping every product in its place. */
    fun migrate(data: ShoppingData): ShoppingData {
        if (data.version >= ShoppingData.VERSION) return data
        var position = 0L
        val items = data.items.map { item ->
            if (item.purchased) item.copy(stateAt = millis(item.purchasedAt) ?: 0)
            else item.copy(listedAt = ++position)
        }
        val migrated = data.copy(version = ShoppingData.VERSION, items = items)
        return migrated.copy(clock = maxOf(data.clock, highestClock(migrated)))
    }

    /** Drops the tombstones older than [TOMBSTONE_DAYS]. */
    fun purge(data: ShoppingData, now: Long): ShoppingData {
        val limit = now - TOMBSTONE_DAYS * DAY_MS
        val kept = data.deleted.filter { it.deletedAt >= limit }
        return if (kept.size == data.deleted.size) data else data.copy(deleted = kept)
    }

    /**
     * Dates what changed from [prev] to [next] (a local edit), with a hybrid clock: each change
     * gets max([now], last clock + 1). Removed elements become tombstones.
     */
    fun stamp(prev: ShoppingData, next: ShoppingData, now: Long): ShoppingData {
        var clock = maxOf(prev.clock, next.clock)
        fun tick(): Long {
            clock = maxOf(now, clock + 1)
            return clock
        }

        val oldItems = prev.items.associateBy { it.id }
        var lastListed = Long.MIN_VALUE
        val items = next.items.map { item ->
            val old = oldItems[item.id]
            var i = item
            if (old == null) {
                val t = tick()
                i = i.copy(nameAt = t, categoryAt = t, stateAt = t)
            } else {
                if (i.name != old.name) i = i.copy(nameAt = tick())
                if (i.categoryId != old.categoryId) i = i.copy(categoryAt = tick())
                if (i.purchased != old.purchased || i.purchasedAt != old.purchasedAt) i = i.copy(stateAt = tick())
            }
            // Products to buy are kept in the order of listedAt: one that moved to the end (added,
            // unchecked, moved to another category) gets a new one.
            if (!i.purchased) {
                if (old == null || old.purchased || i.listedAt <= lastListed) i = i.copy(listedAt = tick())
                lastListed = i.listedAt
            }
            i
        }

        val oldCategories = prev.categories.associateBy { it.id }
        val categories = next.categories.map { c ->
            val old = oldCategories[c.id]
            if (old == null || old.name != c.name) c.copy(updatedAt = tick()) else c
        }
        val nextIds = next.categories.map { it.id }.toSet()
        val keptBefore = prev.categories.map { it.id }.filter { it in nextIds }
        val keptAfter = next.categories.map { it.id }.filter { it in oldCategories }
        val categoriesOrderAt = if (keptBefore != keptAfter) tick() else next.categoriesOrderAt

        val oldFavorites = prev.favorites.associateBy { it.id }
        val favorites = next.favorites.map { f ->
            val old = oldFavorites[f.id]
            if (old == null || old.name != f.name || old.categoryId != f.categoryId) f.copy(updatedAt = tick()) else f
        }

        val alive = (next.items.map { it.id } + next.categories.map { it.id } + next.favorites.map { it.id }).toSet()
        val removed = (prev.items.map { it.id } + prev.categories.map { it.id } + prev.favorites.map { it.id })
            .filter { it !in alive }
        val deleted = if (removed.isEmpty()) next.deleted else {
            val t = tick()
            mergeTombstones(next.deleted, removed.map { Tombstone(it, t) })
        }

        return next.copy(
            version = ShoppingData.VERSION,
            items = items,
            categories = categories,
            favorites = favorites,
            categoriesOrderAt = categoriesOrderAt,
            deleted = deleted,
            clock = clock,
        )
    }

    /**
     * Combines this phone's state with the other phone's. Shared: products, categories (and
     * their order), favorites, tombstones. Kept from [local]: the default category.
     */
    fun merge(local: ShoppingData, remote: ShoppingData): ShoppingData {
        val l = migrate(local)
        val r = migrate(remote)
        val tombstones = mergeTombstones(l.deleted, r.deleted).associateBy { it.id }.toMutableMap()

        // Keeps the elements changed after their deletion; forgets the tombstones they beat.
        fun <T> survivors(elements: List<T>, id: (T) -> String, updatedAt: (T) -> Long): List<T> =
            elements.filter { e ->
                val t = tombstones[id(e)] ?: return@filter true
                if (t.deletedAt >= updatedAt(e)) false else {
                    tombstones.remove(id(e))
                    true
                }
            }

        val items = survivors(union(l.items, r.items, { it.id }, ::mergeItem), { it.id }, { it.updatedAt })
        val favorites = survivors(union(l.favorites, r.favorites, { it.id }, ::mergeFavorite), { it.id }, { it.updatedAt })

        // Categories: the order of the side that moved one last, then the ones it doesn't know.
        val orderFirst = if (wins(l.categoriesOrderAt, idsKey(l.categories), r.categoriesOrderAt, idsKey(r.categories))) l else r
        val orderSecond = if (orderFirst === l) r else l
        val merged = union(l.categories, r.categories, { it.id }, ::mergeCategory).associateBy { it.id }
        val ordered = (orderFirst.categories.map { it.id } + orderSecond.categories.map { it.id })
            .distinct()
            .mapNotNull { merged[it] }
        var categories = survivors(ordered, { it.id }, { it.updatedAt })

        // Two phones created the same category: keep the first, move the other's references.
        categories = categories.fold(emptyList()) { kept, c ->
            val same = Categories.byName(kept, c.name)
            if (same == null) kept + c else {
                tombstones[c.id] = Tombstone(c.id, c.updatedAt, into = same.id)
                kept
            }
        }
        val redirect = { id: String? -> resolve(id, tombstones) }

        var data = ShoppingData(
            items = canonicalOrder(items.map { it.copy(categoryId = redirect(it.categoryId)) }),
            categories = categories,
            favorites = favorites.map { it.copy(categoryId = redirect(it.categoryId)) }.sortedBy { it.id },
            defaultCategoryId = redirect(l.defaultCategoryId),
            categoriesOrderAt = maxOf(l.categoriesOrderAt, r.categoriesOrderAt),
            clock = maxOf(l.clock, r.clock),
        )

        // Two phones added the same product: keep the one listed first.
        val toBuyNames = mutableSetOf<String>()
        data = data.copy(
            items = data.items.filter { item ->
                if (item.purchased || toBuyNames.add(key(item.name))) true else {
                    tombstones[item.id] = Tombstone(item.id, item.updatedAt)
                    false
                }
            },
        )
        // Two phones marked the same favorite: keep the most recently changed one.
        val favoriteNames = mutableSetOf<String>()
        val keptFavorites = data.favorites
            .sortedWith(compareByDescending<Favorite> { it.updatedAt }.thenBy { it.id })
            .filter { f ->
                if (favoriteNames.add(key(f.name))) true else {
                    tombstones[f.id] = Tombstone(f.id, f.updatedAt)
                    false
                }
            }
            .map { it.id }
            .toSet()
        data = data.copy(
            favorites = data.favorites.filter { it.id in keptFavorites },
            deleted = tombstones.values.sortedBy { it.id },
        )
        // Products or favorites pointing at a category deleted on the other phone lose it.
        return Favorites.repair(Categories.repair(data))
    }

    /** Products to buy by position, then purchased ones, the last purchased first. */
    fun canonicalOrder(items: List<Item>): List<Item> {
        val (purchased, toBuy) = items.partition { it.purchased }
        return toBuy.sortedWith(compareBy<Item> { it.listedAt }.thenBy { it.id }) +
            purchased.sortedWith(compareByDescending<Item> { it.stateAt }.thenBy { it.id })
    }

    /**
     * What both phones should hold, for comparing two states: canonical order, without this
     * phone's own settings.
     */
    fun shared(data: ShoppingData): ShoppingData =
        data.copy(
            items = canonicalOrder(data.items),
            favorites = data.favorites.sortedBy { it.id },
            deleted = data.deleted.sortedBy { it.id },
            defaultCategoryId = null,
            clock = 0,
        )

    private fun mergeItem(a: Item, b: Item): Item {
        val name = if (wins(a.nameAt, a.name, b.nameAt, b.name)) a else b
        val category = if (wins(a.categoryAt, a.categoryId.orEmpty(), b.categoryAt, b.categoryId.orEmpty())) a else b
        val state = if (wins(a.stateAt, stateKey(a), b.stateAt, stateKey(b))) a else b
        return Item(
            id = a.id,
            name = name.name,
            nameAt = name.nameAt,
            categoryId = category.categoryId,
            categoryAt = category.categoryAt,
            purchased = state.purchased,
            purchasedAt = state.purchasedAt,
            stateAt = state.stateAt,
            listedAt = maxOf(a.listedAt, b.listedAt),
        )
    }

    private fun mergeCategory(a: Category, b: Category): Category =
        if (wins(a.updatedAt, a.name, b.updatedAt, b.name)) a else b

    private fun mergeFavorite(a: Favorite, b: Favorite): Favorite {
        val winner = if (wins(a.updatedAt, favoriteKey(a), b.updatedAt, favoriteKey(b))) a else b
        val lastUsed = listOfNotNull(a.lastUsedAt, b.lastUsedAt).maxByOrNull { millis(it) ?: 0 }
        return winner.copy(lastUsedAt = lastUsed)
    }

    /** True when a beats b: the later clock, or on a tie the larger value, so both phones agree. */
    private fun wins(aAt: Long, aKey: String, bAt: Long, bKey: String): Boolean =
        if (aAt != bAt) aAt > bAt else aKey >= bKey

    /** Elements of both lists, merged when both hold the same id; [a]'s order first. */
    private fun <T> union(a: List<T>, b: List<T>, id: (T) -> String, combine: (T, T) -> T): List<T> {
        val byId = b.associateBy(id)
        val seen = a.map(id).toSet()
        return a.map { e -> byId[id(e)]?.let { combine(e, it) } ?: e } + b.filter { id(it) !in seen }
    }

    /** Several phones may have deleted the same element: keep the latest deletion. */
    private fun mergeTombstones(a: List<Tombstone>, b: List<Tombstone>): List<Tombstone> =
        (a + b).groupBy { it.id }.values.map { same ->
            same.maxWith(compareBy<Tombstone> { it.deletedAt }.thenBy { it.into.orEmpty() })
        }

    /** Follows merged categories to the one that was kept. */
    private fun resolve(id: String?, tombstones: Map<String, Tombstone>): String? {
        var current = id ?: return null
        repeat(8) { current = tombstones[current]?.into ?: return current }
        return current
    }

    private fun highestClock(data: ShoppingData): Long =
        (data.items.map { it.updatedAt } + data.categories.map { it.updatedAt } +
            data.favorites.map { it.updatedAt } + data.deleted.map { it.deletedAt } +
            data.categoriesOrderAt).maxOrNull() ?: 0

    private fun key(name: String) = ShoppingList.clean(name)?.lowercase().orEmpty()
    private fun idsKey(categories: List<Category>) = categories.joinToString(",") { it.id }
    private fun stateKey(i: Item) = (if (i.purchased) "1" else "0") + i.purchasedAt.orEmpty()
    private fun favoriteKey(f: Favorite) = f.name + "\u0000" + f.categoryId.orEmpty()

    private fun millis(iso: String?): Long? = iso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
}
