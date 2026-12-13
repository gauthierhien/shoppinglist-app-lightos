package com.gauthierhien.shoppinglist.spike

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

// Spike only: in-memory data, seeded with fake products. Nothing is written to disk.

data class Category(val id: Int, val name: String)

data class Item(
    val id: Int,
    val name: String,
    val categoryId: Int?,
    val purchased: Boolean = false,
    /** Order inside its part of the list: to buy (oldest first), purchased (latest first). */
    val order: Long = 0,
)

data class Favorite(val id: Int, val name: String, val categoryId: Int?, val lastUsed: Long = 0)

data class ShopState(
    val categories: List<Category>,
    val items: List<Item>,
    val favorites: List<Favorite>,
)

/** The three add-screen variants and the two ways to mark a favorite, switchable from the list. */
enum class AddVariant(val label: String) {
    SUGGESTIONS("A. Suggestions under the field"),
    INLINE("B. Inline completion"),
    BROWSE("C. Favorites before typing"),
}

enum class FavoriteVariant(val label: String) {
    DETAIL("1. From the product screen"),
    ROW("2. Star in each row"),
}

/** What adding a name did, shown as a one-line note under the field. */
sealed interface AddOutcome {
    data class Added(val name: String, val category: String?) : AddOutcome
    data class Restored(val name: String) : AddOutcome
    data class AlreadyThere(val name: String) : AddOutcome
    data object Empty : AddOutcome
}

fun String.clean(): String = trim().replace(Regex("\\s+"), " ")
fun String.sameAs(other: String): Boolean = clean().equals(other.clean(), ignoreCase = true)

object SpikeStore {
    const val OTHER = "Other"

    private var nextId = 100
    private var clock = 1L
    private fun id() = nextId++
    private fun tick() = clock++

    val addVariant = MutableStateFlow(AddVariant.SUGGESTIONS)
    val favoriteVariant = MutableStateFlow(FavoriteVariant.DETAIL)

    private val _state = MutableStateFlow(seed())
    val state: StateFlow<ShopState> = _state.asStateFlow()

    private fun seed(): ShopState {
        val produce = Category(1, "Produce")
        val dairy = Category(2, "Dairy")
        val bakery = Category(3, "Bakery")
        val household = Category(4, "Household")
        val favorites = listOf(
            "Apples" to produce, "Avocados" to produce, "Bananas" to produce, "Basil" to produce,
            "Carrots" to produce, "Lemons" to produce, "Tomatoes" to produce,
            "Milk" to dairy, "Butter" to dairy, "Yogurt" to dairy, "Mozzarella" to dairy, "Eggs" to dairy,
            "Bread" to bakery, "Bagels" to bakery, "Croissants" to bakery,
            "Paper towels" to household, "Dish soap" to household, "Batteries" to household,
            "Coffee" to null, "Pasta" to null, "Olive oil" to null, "Peanut butter" to null,
        ).mapIndexed { i, (name, cat) -> Favorite(i + 1, name, cat?.id, lastUsed = (i % 5).toLong()) }
        val items = listOf(
            Item(50, "Bananas", produce.id, order = 1),
            Item(51, "Milk", dairy.id, order = 2),
            Item(52, "Bread", bakery.id, order = 3),
            Item(53, "Coffee", null, order = 4),
            Item(54, "Birthday candles", null, order = 5),
            Item(55, "Eggs", dairy.id, purchased = true, order = 6),
            Item(56, "Dish soap", household.id, purchased = true, order = 7),
        )
        return ShopState(listOf(produce, dairy, bakery, household), items, favorites)
    }

    fun category(id: Int?): Category? = id?.let { i -> _state.value.categories.firstOrNull { it.id == i } }
    fun item(id: Int): Item? = _state.value.items.firstOrNull { it.id == id }
    fun favoriteFor(name: String): Favorite? = _state.value.favorites.firstOrNull { it.name.sameAs(name) }

    /**
     * Adds a product. Category precedence (Gauthier, point 4): the one picked on the add screen,
     * then the matching favorite's, then none ("Other" once categories exist).
     */
    fun add(rawName: String, pickedCategoryId: Int?): AddOutcome {
        val name = rawName.clean()
        if (name.isEmpty()) return AddOutcome.Empty
        val s = _state.value
        val favorite = favoriteFor(name)
        val existing = s.items.firstOrNull { it.name.sameAs(name) }
        val outcome = when {
            existing != null && !existing.purchased -> return AddOutcome.AlreadyThere(existing.name)
            existing != null -> {
                _state.update { st ->
                    st.copy(items = st.items.map { if (it.id == existing.id) it.copy(purchased = false, order = tick()) else it })
                }
                AddOutcome.Restored(existing.name)
            }
            else -> {
                val categoryId = pickedCategoryId ?: favorite?.categoryId
                val item = Item(id(), favorite?.name ?: name, categoryId, order = tick())
                _state.update { it.copy(items = it.items + item) }
                AddOutcome.Added(item.name, category(categoryId)?.name)
            }
        }
        if (favorite != null) {
            val now = tick()
            _state.update { st -> st.copy(favorites = st.favorites.map { if (it.id == favorite.id) it.copy(lastUsed = now) else it }) }
        }
        return outcome
    }

    /**
     * Favorites matching what is typed: names starting with the query first, then names
     * containing it, most recently used first. Favorites already on the list (to buy) are left
     * out: adding them would do nothing. An empty query gives every favorite.
     */
    fun suggestions(query: String): List<Favorite> {
        val q = query.clean()
        val s = _state.value
        val onList = s.items.filter { !it.purchased }.map { it.name.lowercase() }.toSet()
        return s.favorites
            .filter { it.name.lowercase() !in onList }
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
            .sortedWith(
                compareBy<Favorite> { if (q.isEmpty() || it.name.startsWith(q, ignoreCase = true)) 0 else 1 }
                    .thenByDescending { it.lastUsed }
                    .thenBy { it.name.lowercase() },
            )
    }

    /** The best completion of what is typed (variant B): a favorite starting with it. */
    fun completion(query: String): Favorite? {
        val q = query.trimStart()
        if (q.isEmpty()) return null
        return suggestions(q).firstOrNull { it.name.startsWith(q, ignoreCase = true) && it.name.length > q.length }
    }

    fun toggle(id: Int) = _state.update { st ->
        st.copy(items = st.items.map { if (it.id == id) it.copy(purchased = !it.purchased, order = tick()) else it })
    }

    fun rename(id: Int, name: String) {
        val clean = name.clean()
        if (clean.isEmpty()) return delete(id)
        _state.update { st -> st.copy(items = st.items.map { if (it.id == id) it.copy(name = clean) else it }) }
    }

    fun setCategory(id: Int, categoryId: Int?) = _state.update { st ->
        st.copy(items = st.items.map { if (it.id == id) it.copy(categoryId = categoryId) else it })
    }

    fun delete(id: Int) = _state.update { st -> st.copy(items = st.items.filterNot { it.id == id }) }

    fun clearPurchased() = _state.update { st -> st.copy(items = st.items.filterNot { it.purchased }) }

    fun isFavorite(item: Item): Boolean = favoriteFor(item.name) != null

    /** Star / unstar a product of the list: the favorite keeps the product's current category. */
    fun toggleFavorite(itemId: Int) {
        val item = item(itemId) ?: return
        val favorite = favoriteFor(item.name)
        _state.update { st ->
            if (favorite != null) st.copy(favorites = st.favorites.filterNot { it.id == favorite.id })
            else st.copy(favorites = st.favorites + Favorite(id(), item.name, item.categoryId, lastUsed = tick()))
        }
    }

    /** Creates a category, or returns the existing one of the same name. */
    fun createCategory(rawName: String): Category? {
        val name = rawName.clean()
        if (name.isEmpty()) return null
        _state.value.categories.firstOrNull { it.name.sameAs(name) }?.let { return it }
        val category = Category(id(), name)
        _state.update { it.copy(categories = it.categories + category) }
        return category
    }
}
