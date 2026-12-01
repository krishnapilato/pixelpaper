package com.khovakrishnapilato.pixelpaper.ui.storage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.khovakrishnapilato.pixelpaper.AppContainer
import com.khovakrishnapilato.pixelpaper.R
import com.khovakrishnapilato.pixelpaper.data.StorageReport
import com.khovakrishnapilato.pixelpaper.data.db.TableItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class StorageViewModel(private val container: AppContainer) : ViewModel() {
    private val library = container.library
    private val files = container.files

    /** The disk does not tell when it changes: bumped after everything here that changes it. */
    private val measured = MutableStateFlow(0)

    val report: StateFlow<StorageReport?> = combine(library.totals(), measured) { totals, _ ->
        StorageReport.of(totals, files.size(files.thumbnails), files.free())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), null)

    val largest: StateFlow<List<TableItem>> = library.largest(LARGEST)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MILLIS), emptyList())

    fun clearCache() {
        container.scope.launch {
            files.clearThumbnails()
            measured.update { it + 1 }
            container.messages.post(R.string.storage_cache_cleared)
        }
    }

    fun emptyTrash() {
        container.scope.launch {
            library.emptyTrash()
            measured.update { it + 1 }
            container.messages.post(R.string.trash_emptied)
        }
    }

    private companion object {
        const val STOP_MILLIS = 5_000L
        const val LARGEST = 10
    }
}
