package com.khovakrishnapilato.pixelpaper.ui.document

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.khovakrishnapilato.pixelpaper.AppContainer
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.db.ItemEntity
import com.khovakrishnapilato.pixelpaper.data.db.PageEntity
import com.khovakrishnapilato.pixelpaper.state.Delivery
import com.khovakrishnapilato.pixelpaper.state.Message
import com.khovakrishnapilato.pixelpaper.state.UiText
import com.khovakrishnapilato.pixelpaper.ui.formatDate
import java.io.File
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Null while the first answer is on its way; [Gone] when the document is not there any more. */
sealed interface DocumentState {
    data object Gone : DocumentState

    data class Open(val item: ItemEntity, val pages: List<PageEntity>) : DocumentState
}

class DocumentViewModel(private val container: AppContainer, private val id: Long) : ViewModel() {
    private val library = container.library

    val state: StateFlow<DocumentState?> = combine(library.item(id), library.pages(id)) { item, pages ->
        if (item == null || item.deletedAt != null) DocumentState.Gone else DocumentState.Open(item, pages)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), null)

    fun rename(title: String) {
        viewModelScope.launch { library.rename(id, title) }
    }

    fun reorder(pageIds: List<Long>) {
        viewModelScope.launch { library.reorder(id, pageIds) }
    }

    fun trash() {
        val ids = listOf(id)
        viewModelScope.launch {
            library.trash(ids)
            container.messages.post(
                Message(UiText.Counted(R.plurals.moved_to_trash, 1)) { library.restore(ids) },
            )
        }
    }

    fun share(item: ItemEntity) = write(item) { Delivery.Share(listOf(it)) }

    fun save(item: ItemEntity) = write(item) { Delivery.Save(it) }

    fun print(item: ItemEntity) = write(item) { Delivery.Print(it, nameOf(item)) }

    private fun write(item: ItemEntity, deliver: (File) -> Delivery) {
        container.work.start(
            label = R.string.work_creating,
            minimumMillis = Limits.LOADING_MILLIS,
            onDone = { container.handover.offer(deliver(it)) },
        ) { report -> container.exporter.export(item, nameOf(item), report) }
    }

    private fun nameOf(item: ItemEntity): String = item.title.ifEmpty { formatDate(item.createdAt) }

    private companion object {
        const val STOP_MILLIS = 5_000L
    }
}
