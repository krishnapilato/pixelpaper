package com.khovakrishnapilato.pixelpaper.ui.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.khovakrishnapilato.pixelpaper.AppContainer
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.Library
import com.khovakrishnapilato.pixelpaper.data.TableQuery
import com.khovakrishnapilato.pixelpaper.data.db.ItemEntity
import com.khovakrishnapilato.pixelpaper.data.db.ItemKind
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.state.Delivery
import com.khovakrishnapilato.pixelpaper.state.Message
import com.khovakrishnapilato.pixelpaper.state.UiText
import com.khovakrishnapilato.pixelpaper.ui.Place
import com.khovakrishnapilato.pixelpaper.ui.formatDate
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One photograph, wherever it lies. */
data class Shot(
    val id: Long,
    val path: String,
    val recipe: Recipe,
    /** The row behind it, when it lies on the table; a page of a document has none. */
    val item: ItemEntity?,
)

/** Where the viewer takes its photographs from. The screen does not know the difference. */
sealed interface ShotSource {
    val ids: Flow<List<Long>>

    fun shot(id: Long): Flow<Shot?>

    suspend fun setRecipe(id: Long, recipe: Recipe)
}

class TableSource(private val library: Library, query: TableQuery) : ShotSource {
    override val ids: Flow<List<Long>> = library.photoIds(query)

    override fun shot(id: Long): Flow<Shot?> = library.item(id).map { item ->
        item?.path?.let { Shot(id, it, item.recipe, item) }
    }

    override suspend fun setRecipe(id: Long, recipe: Recipe) = library.setItemRecipe(id, recipe)
}

class DocumentSource(private val library: Library, val documentId: Long) : ShotSource {
    private val pages = library.pages(documentId)

    override val ids: Flow<List<Long>> = pages.map { list -> list.map { it.id } }.distinctUntilChanged()

    override fun shot(id: Long): Flow<Shot?> = pages.map { list ->
        list.find { it.id == id }?.let { Shot(id, it.path, it.recipe, item = null) }
    }.distinctUntilChanged()

    override suspend fun setRecipe(id: Long, recipe: Recipe) = library.setPageRecipe(id, recipe)

    suspend fun adjustAll(recipe: Recipe) = library.adjustPages(documentId, recipe)
}

class ViewerViewModel(private val container: AppContainer, private val source: ShotSource) : ViewModel() {
    private val library = container.library

    /** Null until known: the pager is built once, on the right page. */
    val ids: StateFlow<List<Long>?> =
        source.ids.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), null)

    val fromTable: Boolean = source is TableSource

    fun shot(id: Long): Flow<Shot?> = source.shot(id)

    fun setRecipe(shot: Shot, recipe: Recipe) {
        if (recipe == shot.recipe) return
        viewModelScope.launch { source.setRecipe(shot.id, recipe) }
    }

    fun editorOf(shot: Shot): Place = when (source) {
        is TableSource -> Place.EditPhoto(shot.id)
        is DocumentSource -> Place.EditPage(source.documentId, shot.id)
    }

    fun rename(shot: Shot, title: String) {
        viewModelScope.launch { library.rename(shot.id, title) }
    }

    fun share(shot: Shot) = export(shot) { Delivery.Share(listOf(it)) }

    fun save(shot: Shot) = export(shot) { Delivery.Save(it) }

    fun remove(shot: Shot) {
        viewModelScope.launch {
            when (source) {
                is TableSource -> {
                    val ids = listOf(shot.id)
                    library.trash(ids)
                    container.messages.post(
                        Message(UiText.Counted(R.plurals.moved_to_trash, 1)) { library.restore(ids) },
                    )
                }

                is DocumentSource -> library.removePage(source.documentId, shot.id)
            }
        }
    }

    private fun export(shot: Shot, deliver: (File) -> Delivery) {
        val item = shot.item ?: ItemEntity(
            kind = ItemKind.PHOTO,
            path = shot.path,
            title = "",
            createdAt = System.currentTimeMillis(),
            updatedAt = 0,
            recipe = shot.recipe,
        )
        container.work.start(
            label = R.string.work_preparing,
            onDone = { container.handover.offer(deliver(it)) },
        ) { container.exporter.export(item, item.title.ifEmpty { formatDate(item.createdAt) }) }
    }

    private companion object {
        const val STOP_MILLIS = 5_000L
    }
}
