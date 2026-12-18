package com.gauthierhien.shoppinglist.model

import kotlinx.serialization.Serializable

/*
 * Sync clocks (S6, version 2 of the file) are epoch milliseconds from a hybrid clock: each change
 * gets max(now, highest clock seen + 1), so an edit made after seeing another phone's change always
 * wins, even when the two clocks disagree. 0 means "never changed since the v1 migration".
 */

/**
 * One product of the list, as stored in list.json (spec section 2). Instants are ISO-8601
 * strings, so the file stays readable in the Tool Manager.
 */
@Serializable
data class Item(
    val id: String,
    val name: String,
    /** null = no category ("Other" once categories exist). Used from S2 on. */
    val categoryId: String? = null,
    val purchased: Boolean = false,
    /** Set when checked, cleared when unchecked. */
    val purchasedAt: String? = null,
    /** Sync: when the product last went to the end of the products to buy (their order). */
    val listedAt: Long = 0,
    /** Sync: when [name] last changed. */
    val nameAt: Long = 0,
    /** Sync: when [categoryId] last changed. */
    val categoryAt: Long = 0,
    /** Sync: when [purchased] last changed (also the order of the purchased products). */
    val stateAt: Long = 0,
) {
    /** The element's latest change, the "updatedAt" a deletion is compared with. */
    val updatedAt: Long get() = maxOf(listedAt, nameAt, categoryAt, stateAt)
}

/** A shelf or a shop (S2). */
@Serializable
data class Category(
    val id: String,
    val name: String,
    /** Sync: when [name] last changed. */
    val updatedAt: Long = 0,
)

/** A product offered while typing (S3). */
@Serializable
data class Favorite(
    val id: String,
    val name: String,
    val categoryId: String? = null,
    val lastUsedAt: String? = null,
    /** Sync: when [name] or [categoryId] last changed. */
    val updatedAt: Long = 0,
)

/**
 * A deleted product, category or favorite (ids are UUIDs, unique across the three). Kept 30 days
 * so the other phone learns about the deletion, then purged.
 */
@Serializable
data class Tombstone(
    val id: String,
    val deletedAt: Long,
    /** A category merged into another one with the same name: references move to [into]. */
    val into: String? = null,
)

/** Everything the tool keeps, in one file. */
@Serializable
data class ShoppingData(
    val version: Int = VERSION,
    val items: List<Item> = emptyList(),
    val categories: List<Category> = emptyList(),
    val favorites: List<Favorite> = emptyList(),
    /** A setting of this phone: never shared. */
    val defaultCategoryId: String? = null,
    /** Sync: when the order of the categories last changed (a move, not a creation). */
    val categoriesOrderAt: Long = 0,
    val deleted: List<Tombstone> = emptyList(),
    /** Sync: the highest clock this phone has seen. */
    val clock: Long = 0,
) {
    companion object {
        const val VERSION = 2
    }
}
