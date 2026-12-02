package com.khovakrishnapilato.pixelpaper.data

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.room3.withWriteTransaction
import com.khovakrishnapilato.pixelpaper.data.db.ItemEntity
import com.khovakrishnapilato.pixelpaper.data.db.ItemKind
import com.khovakrishnapilato.pixelpaper.data.db.KindTotal
import com.khovakrishnapilato.pixelpaper.data.db.LibraryDatabase
import com.khovakrishnapilato.pixelpaper.data.db.PageEntity
import com.khovakrishnapilato.pixelpaper.data.db.TableItem
import com.khovakrishnapilato.pixelpaper.data.edit.DraftStore
import com.khovakrishnapilato.pixelpaper.data.edit.MarkStore
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.data.files.FileFormat
import com.khovakrishnapilato.pixelpaper.data.files.FileStore
import com.khovakrishnapilato.pixelpaper.data.files.ImageProbe
import com.khovakrishnapilato.pixelpaper.data.files.ImageSize
import com.khovakrishnapilato.pixelpaper.data.files.TooLargeException
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/** The file is not a photograph or a PDF the app can open. */
class UnreadableException : IOException("Unreadable file")

/**
 * The one source of truth. Screens observe it and ask it to change; nothing else writes rows or files.
 *
 * A file is shared by every row that points to it and goes away with the last one, so putting photographs in a
 * document copies nothing and throwing either away never breaks the other.
 */
class Library(
    private val database: LibraryDatabase,
    private val files: FileStore,
    private val marks: MarkStore,
    private val drafts: DraftStore,
    private val probe: ImageProbe,
    private val pdfPageCount: (File) -> Int,
    private val io: CoroutineDispatcher,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val dao = database.table()

    fun feed(query: TableQuery): Flow<PagingData<TableItem>> = Pager(
        config = PagingConfig(
            pageSize = Limits.PAGE_SIZE,
            initialLoadSize = Limits.PAGE_SIZE,
            prefetchDistance = Limits.PAGE_SIZE / 2,
            maxSize = Limits.MAX_LOADED,
            jumpThreshold = Limits.MAX_LOADED,
            enablePlaceholders = true,
        ),
        pagingSourceFactory = { dao.feed(query.feed()) },
    ).flow

    fun photoIds(query: TableQuery): Flow<List<Long>> = dao.ids(query.photoIds()).distinctUntilChanged()

    fun item(id: Long): Flow<ItemEntity?> = dao.observeItem(id).distinctUntilChanged()

    fun pages(itemId: Long): Flow<List<PageEntity>> = dao.observePages(itemId).distinctUntilChanged()

    fun count(): Flow<Int> = dao.observeCount().distinctUntilChanged()

    fun totals(): Flow<List<KindTotal>> = dao.observeTotals().distinctUntilChanged()

    fun largest(limit: Int): Flow<List<TableItem>> = dao.observeLargest(limit).distinctUntilChanged()

    suspend fun find(id: Long): ItemEntity? = dao.item(id)

    suspend fun newestIds(limit: Int): List<Long> = dao.newestPhotos(limit)

    suspend fun pagesOf(itemId: Long): List<PageEntity> = dao.pages(itemId)

    /** Takes ownership of [file], which must be complete and inside the app's own cache. */
    suspend fun add(file: File, title: String = ""): Long {
        try {
            val format = withContext(io) { FileFormat.of(file) } ?: throw UnreadableException()
            return if (format == FileFormat.PDF) addPdf(file, title) else addPhoto(file, title)
        } catch (failure: IOException) {
            files.delete(listOf(file.path))
            throw failure
        }
    }

    private suspend fun addPhoto(file: File, title: String): Long {
        val size = withContext(io) { probe.sizeOf(file) } ?: throw UnreadableException()
        if (size.width.toLong() * size.height > Limits.MAX_PIXELS) throw TooLargeException()
        return insert(file, ItemKind.PHOTO, title, pageCount = 1, size = size)
    }

    private suspend fun addPdf(file: File, title: String): Long {
        val pages = withContext(io) { pdfPageCount(file) }
        if (pages <= 0) throw UnreadableException()
        return insert(file, ItemKind.PDF, title, pages, ImageSize(0, 0))
    }

    private suspend fun insert(file: File, kind: ItemKind, title: String, pageCount: Int, size: ImageSize): Long {
        val bytes = file.length()
        val original = files.adopt(file)
        val now = clock.millis()
        return dao.insert(
            ItemEntity(
                kind = kind,
                path = original.path,
                title = cleanTitle(title),
                createdAt = now,
                updatedAt = now,
                pageCount = pageCount,
                sizeBytes = bytes,
                width = size.width,
                height = size.height,
            ),
        )
    }

    /** A new document from page files that are complete and inside the app's own cache; they become originals. */
    suspend fun albumOf(pages: List<File>, title: String): Long {
        val adopted = pages.map { files.adopt(it) }
        return database.withWriteTransaction {
            val now = clock.millis()
            val id = dao.insert(
                ItemEntity(
                    kind = ItemKind.ALBUM,
                    path = null,
                    title = cleanTitle(title),
                    createdAt = now,
                    updatedAt = now,
                    pageCount = adopted.size,
                    sizeBytes = adopted.sumOf { it.length() },
                ),
            )
            dao.insertPages(adopted.mapIndexed { index, file -> PageEntity(0, id, file.path, index, file.length()) })
            id
        }
    }

    /**
     * Makes a document of [ids], in that order. Photographs stay on the table; documents among them give their
     * pages. PDFs are sealed and are left out. Returns null when there is nothing to gather.
     */
    suspend fun gather(ids: List<Long>, title: String): Long? = database.withWriteTransaction {
        val byId = dao.items(ids).associateBy { it.id }
        val sheets = ids.mapNotNull(byId::get).flatMap { item ->
            when (item.kind) {
                ItemKind.PHOTO -> listOfNotNull(
                    item.path?.let { PageEntity(0, 0, it, 0, item.sizeBytes, item.recipe) },
                )

                ItemKind.ALBUM -> dao.pages(item.id)

                ItemKind.PDF -> emptyList()
            }
        }.take(Limits.MAX_PAGES)
        if (sheets.isEmpty()) return@withWriteTransaction null

        val now = clock.millis()
        val id = dao.insert(
            ItemEntity(
                kind = ItemKind.ALBUM,
                path = null,
                title = cleanTitle(title),
                createdAt = now,
                updatedAt = now,
                pageCount = sheets.size,
                sizeBytes = sheets.sumOf { it.sizeBytes },
            ),
        )
        dao.insertPages(sheets.mapIndexed { index, page -> page.copy(id = 0, itemId = id, position = index) })
        id
    }

    suspend fun rename(id: Long, title: String) = dao.rename(id, cleanTitle(title), clock.millis())

    suspend fun setItemRecipe(id: Long, recipe: Recipe) = dao.setItemRecipe(id, recipe, clock.millis())

    suspend fun setPageRecipe(id: Long, recipe: Recipe) = dao.setPageRecipe(id, recipe)

    /** Light, colour and look of [recipe] on every page; each keeps its own frame and marks. */
    suspend fun adjustPages(itemId: Long, recipe: Recipe) = database.withWriteTransaction {
        dao.pages(itemId).forEach { dao.setPageRecipe(it.id, it.recipe.withAdjustmentsOf(recipe)) }
    }

    /** The same on loose photographs; gives back what they had, to undo it. */
    suspend fun adjustPhotos(ids: List<Long>, recipe: Recipe): Map<Long, Recipe> = database.withWriteTransaction {
        val photos = dao.items(ids).filter { it.kind == ItemKind.PHOTO }
        photos.forEach { dao.setItemRecipe(it.id, it.recipe.withAdjustmentsOf(recipe), clock.millis()) }
        photos.associate { it.id to it.recipe }
    }

    /** Writes only the lines that moved. */
    suspend fun reorder(itemId: Long, pageIds: List<Long>) = database.withWriteTransaction {
        val current = dao.pages(itemId).associateBy { it.id }
        if (current.keys != pageIds.toSet()) return@withWriteTransaction
        pageIds.forEachIndexed { position, id ->
            if (current.getValue(id).position != position) dao.setPosition(id, position)
        }
        dao.refreshAlbum(itemId, clock.millis())
    }

    /** Takes one page out; the last one can not go, because a document without pages is not a document. */
    suspend fun removePage(itemId: Long, pageId: Long): Boolean {
        var removed = false
        var orphan: String? = null
        database.withWriteTransaction {
            val pages = dao.pages(itemId)
            val page = pages.find { it.id == pageId }
            if (page == null || pages.size == 1) return@withWriteTransaction
            dao.deletePage(pageId)
            pages.filter { it.position > page.position }.forEach { dao.setPosition(it.id, it.position - 1) }
            dao.refreshAlbum(itemId, clock.millis())
            removed = true
            if (dao.references(page.path) == 0) orphan = page.path
        }
        files.delete(listOfNotNull(orphan))
        return removed
    }

    suspend fun trash(ids: Collection<Long>) = ids.batched { dao.trash(it, clock.millis()) }

    suspend fun restore(ids: Collection<Long>) = ids.batched { dao.restore(it) }

    /** Rows first, then files: a crash in between leaves an orphan to sweep, never a row without its file. */
    suspend fun purge(ids: Collection<Long>) = ids.batched { batch ->
        val orphans = database.withWriteTransaction {
            val paths = dao.items(batch).flatMap { item ->
                if (item.kind == ItemKind.ALBUM) dao.pages(item.id).map { it.path } else listOfNotNull(item.path)
            }.distinct()
            dao.delete(batch)
            paths.filter { dao.references(it) == 0 }
        }
        files.delete(orphans)
    }

    suspend fun emptyTrash() = purge(dao.trashedIds())

    /** What runs once, out of the way, after the first frame. */
    suspend fun tidy() {
        val now = clock.millis()
        files.clearTransient()
        purge(dao.trashedBefore(now - Duration.ofDays(Limits.TRASH_DAYS).toMillis()))
        val olderThan = now - Duration.ofHours(1).toMillis()
        files.deleteOrphans(dao.allPaths().toHashSet(), olderThan)
        files.pruneThumbnails()
        withContext(io) {
            marks.deleteUnused(dao.allRecipes().mapNotNullTo(HashSet()) { it.marks }, olderThan)
            drafts.deleteOlderThan(now - Duration.ofDays(Limits.TRASH_DAYS).toMillis())
        }
    }

    private suspend fun Collection<Long>.batched(block: suspend (List<Long>) -> Unit) =
        chunked(BATCH).forEach { block(it) }

    companion object {
        /** Below the number of variables SQLite accepts in one statement. */
        private const val BATCH = 500

        fun cleanTitle(title: String): String = title.trim().replace(Regex("""\s+"""), " ").take(Limits.TITLE_LENGTH)
    }
}
