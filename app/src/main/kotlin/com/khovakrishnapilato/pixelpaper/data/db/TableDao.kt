package com.khovakrishnapilato.pixelpaper.data.db

import androidx.paging.PagingSource
import androidx.room3.Dao
import androidx.room3.DaoReturnTypeConverters
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.RawQuery
import androidx.room3.RoomRawQuery
import androidx.room3.paging.PagingSourceDaoReturnTypeConverter
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import kotlinx.coroutines.flow.Flow

@Dao
@DaoReturnTypeConverters(PagingSourceDaoReturnTypeConverter::class)
interface TableDao {
    @RawQuery(observedEntities = [ItemEntity::class, PageEntity::class])
    fun feed(query: RoomRawQuery): PagingSource<Int, TableItem>

    @RawQuery(observedEntities = [ItemEntity::class])
    fun ids(query: RoomRawQuery): Flow<List<Long>>

    @Query("SELECT * FROM items WHERE id = :id")
    fun observeItem(id: Long): Flow<ItemEntity?>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun item(id: Long): ItemEntity?

    @Query("SELECT * FROM items WHERE id IN (:ids)")
    suspend fun items(ids: List<Long>): List<ItemEntity>

    @Query("SELECT * FROM pages WHERE item_id = :itemId ORDER BY position")
    fun observePages(itemId: Long): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE item_id = :itemId ORDER BY position")
    suspend fun pages(itemId: Long): List<PageEntity>

    @Query(
        """
        SELECT kind, deleted_at IS NOT NULL AS trashed, COUNT(*) AS items, SUM(size_bytes) AS bytes
        FROM items GROUP BY kind, deleted_at IS NOT NULL
        """,
    )
    fun observeTotals(): Flow<List<KindTotal>>

    @Query("SELECT COUNT(*) FROM items WHERE deleted_at IS NULL")
    fun observeCount(): Flow<Int>

    @Query(
        """
        SELECT i.id, i.kind, i.title, COALESCE(p.path, i.path) AS cover, i.created_at, i.deleted_at, i.page_count,
               i.size_bytes, COALESCE(p.recipe, i.recipe) AS recipe
        FROM items i LEFT JOIN pages p ON p.item_id = i.id AND p.position = 0
        WHERE i.deleted_at IS NULL AND i.kind != 'ALBUM'
        ORDER BY i.size_bytes DESC LIMIT :limit
        """,
    )
    fun observeLargest(limit: Int): Flow<List<TableItem>>

    @Query("SELECT id FROM items WHERE deleted_at IS NULL AND kind = 'PHOTO' ORDER BY id DESC LIMIT :limit")
    suspend fun newestPhotos(limit: Int): List<Long>

    @Query("SELECT id FROM items WHERE deleted_at IS NOT NULL")
    suspend fun trashedIds(): List<Long>

    @Query("SELECT id FROM items WHERE deleted_at IS NOT NULL AND deleted_at < :before")
    suspend fun trashedBefore(before: Long): List<Long>

    @Query("SELECT path FROM items WHERE path IS NOT NULL UNION SELECT path FROM pages")
    suspend fun allPaths(): List<String>

    @Query(
        """
        SELECT COUNT(*) FROM (
            SELECT id FROM items WHERE path = :path UNION ALL SELECT id FROM pages WHERE path = :path
        )
        """,
    )
    suspend fun references(path: String): Int

    @Insert
    suspend fun insert(item: ItemEntity): Long

    @Insert
    suspend fun insertPages(pages: List<PageEntity>)

    @Query("UPDATE items SET deleted_at = :now WHERE id IN (:ids) AND deleted_at IS NULL")
    suspend fun trash(ids: List<Long>, now: Long)

    @Query("UPDATE items SET deleted_at = NULL WHERE id IN (:ids)")
    suspend fun restore(ids: List<Long>)

    @Query("DELETE FROM items WHERE id IN (:ids)")
    suspend fun delete(ids: List<Long>)

    @Query("UPDATE items SET title = :title, updated_at = :now WHERE id = :id")
    suspend fun rename(id: Long, title: String, now: Long)

    @Query("UPDATE items SET recipe = :recipe, updated_at = :now WHERE id = :id")
    suspend fun setItemRecipe(id: Long, recipe: Recipe, now: Long)

    @Query("UPDATE pages SET recipe = :recipe WHERE id = :id")
    suspend fun setPageRecipe(id: Long, recipe: Recipe)

    @Query("SELECT recipe FROM items WHERE recipe != '' UNION SELECT recipe FROM pages WHERE recipe != ''")
    suspend fun allRecipes(): List<Recipe>

    @Query("UPDATE pages SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Int)

    @Query("DELETE FROM pages WHERE id = :id")
    suspend fun deletePage(id: Long)

    @Query(
        """
        UPDATE items SET updated_at = :now,
            page_count = (SELECT COUNT(*) FROM pages WHERE item_id = :id),
            size_bytes = (SELECT COALESCE(SUM(size_bytes), 0) FROM pages WHERE item_id = :id)
        WHERE id = :id
        """,
    )
    suspend fun refreshAlbum(id: Long, now: Long)
}
