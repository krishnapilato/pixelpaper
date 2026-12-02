package com.khovakrishnapilato.pixelpaper.ui.document

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.khovakrishnapilato.pixelpaper.AppContainer
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.Limits
import com.khovakrishnapilato.pixelpaper.data.db.ItemEntity
import com.khovakrishnapilato.pixelpaper.data.db.PageEntity
import com.khovakrishnapilato.pixelpaper.data.files.FileFormat
import com.khovakrishnapilato.pixelpaper.media.PdfPages
import com.khovakrishnapilato.pixelpaper.state.Delivery
import com.khovakrishnapilato.pixelpaper.state.Message
import com.khovakrishnapilato.pixelpaper.state.UiText
import com.khovakrishnapilato.pixelpaper.ui.formatDate
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    /**
     * The pages of a PDF as pictures in a new document, which can be edited, reordered and redacted. The PDF stays as
     * it is; text in the pages can no longer be selected.
     */
    fun openPages(item: ItemEntity, onOpened: (Long) -> Unit) {
        val path = item.path ?: return
        container.work.start(
            label = R.string.document_opening_pages,
            onDone = onOpened,
        ) { report ->
            withContext(Dispatchers.IO) {
                container.files.requireSpace(item.sizeBytes * SPACE_FACTOR)
                val pages = List(item.pageCount) { index ->
                    report(index + 1, item.pageCount)
                    ensureActive()
                    val bitmap = PdfPages.render(File(path), index, Limits.PDF_PAGE_PIXELS)
                    try {
                        container.files.newIncoming(FileFormat.JPEG.extension).also { file ->
                            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, PAGE_QUALITY, it) }
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }
                library.albumOf(pages, item.title.ifEmpty { formatDate(item.createdAt) })
            }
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
        const val PAGE_QUALITY = 95
        const val SPACE_FACTOR = 4
    }
}
