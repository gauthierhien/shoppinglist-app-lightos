package com.gauthierhien.shoppinglist.model

import kotlinx.serialization.Serializable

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
)

/** A shelf or a shop (S2). */
@Serializable
data class Category(val id: String, val name: String)

/** A product offered while typing (S3). */
@Serializable
data class Favorite(
    val id: String,
    val name: String,
    val categoryId: String? = null,
    val lastUsedAt: String? = null,
)

/** Everything the tool keeps, in one file. Categories and favorites stay empty until S2 and S3. */
@Serializable
data class ShoppingData(
    val version: Int = 1,
    val items: List<Item> = emptyList(),
    val categories: List<Category> = emptyList(),
    val favorites: List<Favorite> = emptyList(),
    val defaultCategoryId: String? = null,
)
