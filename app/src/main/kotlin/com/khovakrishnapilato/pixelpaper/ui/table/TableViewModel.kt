package com.khovakrishnapilato.pixelpaper.ui.table

import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.khovakrishnapilato.pixelpaper.AppContainer
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.TableFilter
import com.khovakrishnapilato.pixelpaper.data.TableQuery
import com.khovakrishnapilato.pixelpaper.data.TableSort
import com.khovakrishnapilato.pixelpaper.data.db.TableItem
import com.khovakrishnapilato.pixelpaper.data.edit.Recipe
import com.khovakrishnapilato.pixelpaper.state.Delivery
import com.khovakrishnapilato.pixelpaper.state.Message
import com.khovakrishnapilato.pixelpaper.state.Selection
import com.khovakrishnapilato.pixelpaper.state.UiText
import com.khovakrishnapilato.pixelpaper.ui.formatDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The table has four pieces of state, and each has one owner and its own readers:
 *
 * - [items], paged from the database: changes when rows change;
 * - [query], derived from the search field, the filter and the saved sort: changes when one of them does;
 * - [selection], in snapshot state: changes tile by tile;
 * - [count] and [compact]: one value each.
 *
 * None of them is copied into another, so there is nothing to keep in step.
 */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class TableViewModel(private val container: AppContainer, private val saved: SavedStateHandle) : ViewModel() {
    private val library = container.library
    private val messages = container.messages

    val search = TextFieldState(saved.get<String>(SEARCH).orEmpty())
    val filter: StateFlow<TableFilter> = saved.getStateFlow(FILTER, TableFilter.ALL)
    val selection = Selection(saved.get<Bundle>(PICKED)?.getLongArray(PICKED)?.toList().orEmpty())

    val query: StateFlow<TableQuery> = combine(
        // Typing is not a query for every letter; clearing the field is immediate.
        snapshotFlow { search.text.toString() }.debounce { if (it.isEmpty()) 0L else SEARCH_DEBOUNCE_MILLIS },
        filter,
        container.settings.values.map { it.sort }.distinctUntilChanged(),
    ) { text, filter, sort -> TableQuery(text, filter, sort) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), TableQuery())

    val items: Flow<PagingData<TableItem>> = query.flatMapLatest(library::feed).cachedIn(viewModelScope)

    /** Null until the first answer, so that an empty table is never shown by mistake. */
    val count: StateFlow<Int?> = library.count().keep(null)

    val compact: StateFlow<Boolean> = container.settings.values.map { it.compactGrid }.keep(false)

    val copied: StateFlow<Recipe?> = container.copied

    init {
        saved.setSavedStateProvider(PICKED) {
            Bundle().apply { putLongArray(PICKED, selection.ids.toLongArray()) }
        }
    }

    fun ready() {
        container.ready.value = true
    }

    fun setFilter(value: TableFilter) {
        saved[FILTER] = value
    }

    fun setSort(value: TableSort) {
        viewModelScope.launch { container.settings.setSort(value) }
    }

    fun import(uris: List<Uri>) {
        if (uris.isEmpty()) return
        container.work.start(
            label = R.string.work_importing,
            onDone = { result ->
                if (result.imported > 0) {
                    messages.post(Message(UiText.Counted(R.plurals.imported, result.imported)))
                }
                if (result.failed > 0) {
                    messages.post(Message(UiText.Counted(R.plurals.import_failed, result.failed)))
                }
            },
        ) { report -> container.importer.import(uris, report) }
    }

    /** Makes a document of what is picked, in the order it was picked. */
    fun createPdf(onCreated: (Long) -> Unit) {
        val ids = selection.ids
        container.work.start(
            label = R.string.work_creating,
            onDone = { id: Long? ->
                if (id == null) {
                    messages.post(R.string.error_sealed)
                } else {
                    selection.clear()
                    onCreated(id)
                }
            },
        ) {
            // Making the list takes no time: the wait comes first, so that cancelling leaves nothing behind.
            delay(Limits.LOADING_MILLIS)
            library.gather(ids, formatDate(System.currentTimeMillis()))
        }
    }

    fun share() {
        val ids = selection.ids
        container.work.start(
            label = R.string.work_preparing,
            onDone = { files ->
                if (files.isNotEmpty()) container.handover.offer(Delivery.Share(files))
                selection.clear()
            },
        ) { report ->
            ids.mapNotNull { library.find(it) }.mapIndexed { index, item ->
                report(index + 1, ids.size)
                container.exporter.export(item, item.title.ifEmpty { formatDate(item.createdAt) })
            }
        }
    }

    /** What was copied in the editor, on every photograph picked. */
    fun paste() {
        val recipe = container.copied.value ?: return
        val ids = selection.ids
        selection.clear()
        viewModelScope.launch {
            val before = library.adjustPhotos(ids, recipe)
            messages.post(
                Message(UiText.Plain(R.string.editor_pasted)) {
                    before.forEach { (id, old) -> library.setItemRecipe(id, old) }
                },
            )
        }
    }

    fun trash() {
        val ids = selection.ids
        selection.clear()
        viewModelScope.launch {
            library.trash(ids)
            messages.post(
                Message(UiText.Counted(R.plurals.moved_to_trash, ids.size)) { library.restore(ids) },
            )
        }
    }

    private fun <T> Flow<T>.keep(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), initial)

    private companion object {
        const val SEARCH = "search"
        const val FILTER = "filter"
        const val PICKED = "picked"
        const val SEARCH_DEBOUNCE_MILLIS = 180L

        /** Outlives a rotation, and stops the queries when the app is put away. */
        const val STOP_MILLIS = 5_000L
    }
}
