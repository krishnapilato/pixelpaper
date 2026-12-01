package com.khovakrishnapilato.pixelpaper.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe

/** What lies on the table. Stored by name: never rename a constant without a migration. */
enum class ItemKind { PHOTO, ALBUM, PDF }

/** A loose photograph, a gathering of photographs, or a PDF that came from elsewhere. */
@Entity(
    tableName = "items",
    indices = [
        Index("deleted_at", "created_at"),
        Index("deleted_at", "kind", "created_at"),
        Index("path"),
    ],
)
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: ItemKind,
    /** Photo or PDF file. Null for gatherings, which are only a list. */
    val path: String?,
    @ColumnInfo(defaultValue = "''") val title: String,
    @ColumnInfo(defaultValue = "''") val folder: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "page_count") val pageCount: Int = 1,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    @ColumnInfo(defaultValue = "''") val recipe: Recipe = Recipe(),
)

/** One line of a gathering: which photograph, where, and with which changes. */
@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = ItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["item_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("item_id", "position"), Index("path")],
)
data class PageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "item_id") val itemId: Long,
    val path: String,
    /** Contiguous from zero: position 0 is the cover. */
    val position: Int,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(defaultValue = "''") val recipe: Recipe = Recipe(),
)

/** The few columns a tile draws; the grid never loads a whole row. */
data class TableItem(
    val id: Long,
    val kind: ItemKind,
    val title: String,
    val cover: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long?,
    @ColumnInfo(name = "page_count") val pageCount: Int,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    val recipe: Recipe,
)

/** What one kind of item adds up to. */
data class KindTotal(val kind: ItemKind, val trashed: Boolean, val items: Int, val bytes: Long)
